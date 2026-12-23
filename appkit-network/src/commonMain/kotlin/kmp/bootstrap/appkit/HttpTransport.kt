package kmp.bootstrap.appkit

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlin.time.TimeSource

internal fun isAbsoluteUrl(path: String) = path.startsWith("http://") || path.startsWith("https://")

data class RawResponse(val status: Int, val body: String, val requestId: String?)

/**
 * A (binary) file download response with the headers needed for its name/type. Like [RawResponse], HTTP error codes do NOT throw — the layer above decides
 * (the server's error body is usually JSON: read it with [text]).
 */
class FileResponse(val status: Int, val bytes: ByteArray, val contentType: String?, val contentDisposition: String?, val requestId: String?) {
    /** The body as text — for reading the server's error when the HTTP code is not 2xx. */
    fun text(): String = bytes.decodeToString()

    /** The file name in `Content-Disposition: attachment; filename="…"`, NOT sanitized (it comes from the server — do not trust it when writing to disk). */
    val filename: String? get() = Regex("filename=\"([^\"]+)\"").find(contentDisposition.orEmpty())?.groupValues?.get(1)
}

/** One part of a `multipart/form-data` form (image/file upload). */
class FormPart(val name: String, val bytes: ByteArray, val filename: String? = null, val contentType: String? = null)

/**
 * The plain REQUEST layer: backup hosts, the `X-App-Id` header, timeouts, logging. It knows nothing about sign-in/tokens.
 * Use it directly for public APIs; [AuthedClient] wraps it to add the session. The two layers are composed,
 * not inherited: to add another layer (cache, request signing, timing…) wrap [HttpTransport] like [AuthedClient] does,
 * without changing either class.
 */
class HttpTransport(
    private val failover: Failover,
    private val appId: String,
    engine: HttpClientEngine? = null,
    /** Automatic retries for GET requests with transient errors (0 = off). */
    private val getRetries: Int = 1,
    private val backoffMs: Long = 400,
    private val requestTimeoutMs: Long = 30_000,
) {
    constructor(baseUrl: String, appId: String, engine: HttpClientEngine? = null, getRetries: Int = 1, backoffMs: Long = 400, requestTimeoutMs: Long = 30_000) :
        this(Failover(listOf(baseUrl)), appId, engine, getRetries, backoffMs, requestTimeoutMs)

    private val http: HttpClient = if (engine != null) HttpClient(engine) { configure() } else HttpClient { configure() }

    private fun HttpClientConfig<*>.configure() {
        expectSuccess = false
        install(HttpTimeout) { requestTimeoutMillis = requestTimeoutMs; connectTimeoutMillis = 15_000 }
        defaultRequest { header("X-App-Id", appId) }
    }

    /**
     * Sends a request. Does three things for you:
     *  1. Server unreachable → try the backup addresses.
     *  2. READ (GET) requests hitting a timeout / 5xx / 429 → retried up to [getRetries] times with growing pauses. WRITES are never retried automatically
     *     (the server may already have it — a retry would write twice).
     *  3. Remaining network/timeout errors throw [ApiError] with `kind` Network / Timeout (never raw engine exceptions).
     * Responses with an HTTP code (even 404/500) do NOT throw here — a [RawResponse] is returned for the layer above to decide.
     */
    suspend fun execute(method: String, path: String, body: JsonObject? = null, bearer: String? = null, timeoutMs: Long? = null): RawResponse {
        var attempt = 0
        while (true) {
            val outcome = runCatchingNetwork(method, path) { once(method, path, body, bearer, timeoutMs) }
            val retry = method == "GET" && attempt < getRetries && (outcome.isFailure && (outcome.exceptionOrNull() as? ApiError)?.isRetryable == true ||
                outcome.getOrNull()?.status.let { it == 429 || (it != null && it in 500..599) })
            if (!retry) return outcome.getOrThrow()
            attempt++
            AppLog.w("http", "$method $path retry #$attempt")
            delay(backoffMs * attempt)
        }
    }

    /** Relative paths are appended to the server address; absolute URLs (avatars from the server…) are used as is. */
    private fun target(base: String, path: String) = if (isAbsoluteUrl(path)) path else base + path

    /** May a request to `path` carry a token? Relative paths and URLs on our servers: yes. Third-party URLs: NEVER. */
    fun mayCarryToken(path: String): Boolean = !isAbsoluteUrl(path) || failover.owns(path)

    /** Downloads a response body as bytes (images, files) — same failover and error classification as [execute]; no retries. Returns (HTTP code, bytes). */
    suspend fun executeBytes(path: String, bearer: String? = null): Pair<Int, ByteArray> {
        val outcome = runCatchingNetwork("GET", path) {
            val base = failover.current()
            val response = http.request { url(target(base, path)); if (bearer != null) header(HttpHeaders.Authorization, "Bearer $bearer") }
            failover.markWorking(base)
            response.status.value to response.readRawBytes()
        }
        return outcome.getOrThrow()
    }

    /** Downloads a file with headers (file name, type) — same failover and error classification as [execute]; no retries. */
    suspend fun download(path: String, bearer: String? = null, timeoutMs: Long? = null): FileResponse =
        runCatchingNetwork("GET", path) {
            val base = failover.current()
            val response = http.request {
                url(target(base, path))
                if (timeoutMs != null) timeout { requestTimeoutMillis = timeoutMs }
                if (bearer != null) header(HttpHeaders.Authorization, "Bearer $bearer")
            }
            failover.markWorking(base)
            FileResponse(
                response.status.value, response.readRawBytes(), response.headers[HttpHeaders.ContentType]?.substringBefore(';')?.trim(),
                response.headers[HttpHeaders.ContentDisposition], response.headers["X-Request-Id"],
            )
        }.getOrThrow()

    /** Sends a `multipart/form-data` form (image upload…). No retries (a write); returns a [RawResponse] like [execute]. */
    suspend fun upload(method: String, path: String, parts: List<FormPart>, bearer: String? = null, timeoutMs: Long? = null): RawResponse =
        runCatchingNetwork(method, path) {
            val base = failover.current()
            val response = http.request {
                this.method = HttpMethod.parse(method)
                url(target(base, path))
                if (timeoutMs != null) timeout { requestTimeoutMillis = timeoutMs }
                header(HttpHeaders.Accept, "application/json")
                if (bearer != null) header(HttpHeaders.Authorization, "Bearer $bearer")
                setBody(MultiPartFormDataContent(formData {
                    parts.forEach { p ->
                        append(p.name, p.bytes, Headers.build {
                            p.contentType?.let { append(HttpHeaders.ContentType, it) }
                            p.filename?.let { append(HttpHeaders.ContentDisposition, "filename=\"$it\"") }
                        })
                    }
                }))
            }
            failover.markWorking(base)
            RawResponse(response.status.value, response.bodyAsText(), response.headers["X-Request-Id"])
        }.getOrThrow()

    private suspend fun <T> runCatchingNetwork(method: String, path: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiError) {
        Result.failure(e)
    } catch (e: Throwable) {
        Result.failure((if (isTimeoutError(e)) ApiError(0, Language.text(Msg.Timeout), kind = ErrorKind.Timeout, cause = e) else ApiError(0, Language.text(Msg.NetworkUnreachable), kind = ErrorKind.Network, cause = e)).logFailure(method, path))
    }

    private suspend fun once(method: String, path: String, body: JsonObject?, bearer: String?, timeoutMs: Long?): RawResponse {
        val first = failover.current()
        return try {
            send1(first, method, path, body, bearer, timeoutMs).also { failover.markWorking(first) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val next = failover.next(first)
            if (!(isUnreachableError(e) || (method == "GET" && isTimeoutError(e))) || next == first) throw e
            send1(next, method, path, body, bearer, timeoutMs).also { failover.markWorking(next) }
        }
    }

    private suspend fun send1(base: String, method: String, path: String, body: JsonObject?, bearer: String?, timeoutMs: Long?): RawResponse {
        val started = TimeSource.Monotonic.markNow()
        val response = http.request {
            this.method = HttpMethod.parse(method)
            url(target(base, path))
            if (timeoutMs != null) timeout { requestTimeoutMillis = timeoutMs }
            header(HttpHeaders.Accept, "application/json")
            if (bearer != null) header(HttpHeaders.Authorization, "Bearer $bearer")
            if (body != null) { contentType(ContentType.Application.Json); setBody(body.toString()) }
        }
        val requestId = response.headers["X-Request-Id"]
        AppLog.d("http", "$method $path -> ${response.status.value} (${started.elapsedNow().inWholeMilliseconds} ms)" + (requestId?.let { " req=$it" } ?: ""))

        return RawResponse(response.status.value, response.bodyAsText(), requestId)
    }
}
