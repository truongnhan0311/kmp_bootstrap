package kmp.bootstrap.appkit

import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * The sign-in layer around [HttpTransport]: adds Bearer + `X-App-Id`, refreshes the access token before it expires, and when rejected refreshes
 * and RESENDS exactly once — the user never sees the error.
 *
 * Key invariant: a refresh token works only ONCE, so many concurrent 401s must go through ONE exchange
 * (a lock + comparing the access token used). If every request exchanged on its own, the server would see reuse and revoke the whole session.
 *
 * Network failure during refresh → tokens kept, retried next time. Refresh really dead → tokens cleared + [sessionExpired].
 */
class AuthedClient(
    private val transport: HttpTransport,
    private val tokens: TokenStore,
    private val contract: AuthContract,
    /** Refresh early when the access token has fewer seconds left than this; 0 = only refresh after a rejection. */
    private val refreshMarginSeconds: Long = 120,
    private val nowEpochSeconds: () -> Long = { Clock.System.now().epochSeconds },
) {
    /** Builds with an [HttpTransport] over a list of addresses (failover). */
    constructor(
        failover: Failover, tokens: TokenStore, contract: AuthContract, appId: String, engine: HttpClientEngine? = null,
        refreshMarginSeconds: Long = 120, nowEpochSeconds: () -> Long = { Clock.System.now().epochSeconds },
    ) : this(HttpTransport(failover, appId, engine), tokens, contract, refreshMarginSeconds, nowEpochSeconds)

    /** A single server address (no failover). */
    constructor(
        baseUrl: String, tokens: TokenStore, contract: AuthContract, appId: String, engine: HttpClientEngine? = null,
        refreshMarginSeconds: Long = 120, nowEpochSeconds: () -> Long = { Clock.System.now().epochSeconds },
    ) : this(HttpTransport(baseUrl, appId, engine), tokens, contract, refreshMarginSeconds, nowEpochSeconds)

    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; encodeDefaults = true }

    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** The refresh token is really dead (expired, revoked): send the user to sign-in. An event, not a state. */
    val sessionExpired: SharedFlow<Unit> = _sessionExpired.asSharedFlow()

    private val _sessionRefreshed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** A rejected request was rescued by a refresh: screens showing an error caused by the old token should retry. */
    val sessionRefreshed: SharedFlow<Unit> = _sessionRefreshed.asSharedFlow()

    private val refreshLock = Mutex()

    /** GET response cache (see Cache.kt). In memory by default; apps switch to `ResponseCache(FileCacheStore(platformCacheDir(name)))` to keep it across launches. */
    var cache: ResponseCache = ResponseCache()

    /** Stores the token pair from a sign-in/sign-up response. Returns false if the response has no tokens. */
    fun storeLogin(response: RawResponse): Boolean {
        val pair = contract.parseTokens(response.status, response.body) ?: return false
        tokens.save(pair.access, pair.refresh)
        return true
    }

    /** Sends a request. `auth=false` for sign-in/sign-up/public pages. Does not throw on HTTP codes — see [send]. */
    suspend fun raw(method: String, path: String, body: JsonObject? = null, auth: Boolean = true, timeoutMs: Long? = null, cachePolicy: CachePolicy? = null): RawResponse {
        if (method == "GET" && cachePolicy != null) return cachedGet(path, auth, timeoutMs, cachePolicy)
        val r = network(method, path, body, auth, timeoutMs)
        if (method != "GET" && r.status in 200..299) cache.prefixesToInvalidate(path).forEach { cache.invalidate(it) }

        return r
    }

    private suspend fun cachedGet(path: String, auth: Boolean, timeoutMs: Long?, policy: CachePolicy): RawResponse {
        if (!policy.refresh) cache.lookup(path, policy)?.let { AppLog.d("cache", "GET $path hit"); return RawResponse(it.status, it.body, it.requestId) }
        val fresh = try {
            network("GET", path, null, auth, timeoutMs)
        } catch (e: ApiError) {
            val stale = if (policy.staleIfError && e.isRetryable) cache.lookup(path, policy, allowStale = true) else null
            if (stale == null) throw e
            AppLog.w("cache", "GET $path failed (${e.kind}) - serving stale copy")
            return RawResponse(stale.status, stale.body, stale.requestId)
        }
        if (fresh.status in 200..299) { cache.save(path, fresh); return fresh }
        val stale = if (policy.staleIfError && ErrorKind.ofStatus(fresh.status) == ErrorKind.Server) cache.lookup(path, policy, allowStale = true) else null
        if (stale != null) { AppLog.w("cache", "GET $path -> ${fresh.status} - serving stale copy"); return RawResponse(stale.status, stale.body, stale.requestId) }

        return fresh
    }

    private suspend fun network(method: String, path: String, body: JsonObject?, auth: Boolean, timeoutMs: Long?): RawResponse {
        val useAuth = auth && !contract.isAuthPath(path) && transport.mayCarryToken(path)
        if (useAuth) refreshIfExpiring()
        val used = if (useAuth) tokens.access() else null
        val first = transport.execute(method, path, body, used, timeoutMs)
        if (!useAuth || !contract.isTokenRejected(first.status, first.body)) return first
        if (!refreshSession(used)) return first
        val retried = transport.execute(method, path, body, tokens.access(), timeoutMs)
        if (!contract.isTokenRejected(retried.status, retried.body)) _sessionRefreshed.tryEmit(Unit)

        return retried
    }

    /** Like [raw] but throws [ApiError] when the HTTP code is not 2xx, and decodes the body. */
    suspend fun <T> send(method: String, path: String, body: JsonObject? = null, auth: Boolean = true, decode: (String) -> T): T {
        val r = raw(method, path, body, auth)
        if (r.status !in 200..299) throw ApiError(r.status, errorMessageOf(r), r.requestId).logFailure(method, path)

        return decode(r.body)
    }

    /**
     * Downloads bytes (avatars, files) — adds the JWT; on 401 refreshes the session and downloads once more. HTTP errors throw [ApiError] (404 → `isNotFound`).
     * Used by `AsyncAvatar` / `AsyncImage` in appkit-ui.
     */
    suspend fun getBytes(path: String, auth: Boolean = true): ByteArray {
        val auth = auth && transport.mayCarryToken(path) // third-party URL: no token
        val used = if (auth) tokens.access() else null
        var (status, bytes) = transport.executeBytes(path, used)
        if (auth && status == 401 && refreshSession(used)) { val retried = transport.executeBytes(path, tokens.access()); status = retried.first; bytes = retried.second }
        if (status !in 200..299) throw ApiError(status, ErrorKind.ofStatus(status).defaultMessage()).logFailure("GET", path)

        return bytes
    }

    /**
     * Downloads a file with headers (file name, type) — adds the JWT; when rejected refreshes and downloads once more. HTTP error codes do NOT throw (like [raw]):
     * read the server's error with `errorMessageOf(RawResponse(r.status, r.text(), r.requestId))`.
     */
    suspend fun download(path: String, auth: Boolean = true, timeoutMs: Long? = null): FileResponse {
        val auth = auth && transport.mayCarryToken(path) // third-party URL: no token
        val used = if (auth) tokens.access() else null
        val first = transport.download(path, used, timeoutMs)
        if (!auth || first.status in 200..299 || !contract.isTokenRejected(first.status, first.text())) return first
        if (!refreshSession(used)) return first

        return transport.download(path, tokens.access(), timeoutMs)
    }

    /** Sends a `multipart/form-data` form — adds the JWT; when rejected refreshes and sends once more (like [raw]). */
    suspend fun upload(method: String, path: String, parts: List<FormPart>, auth: Boolean = true, timeoutMs: Long? = null): RawResponse {
        val auth = auth && transport.mayCarryToken(path)
        val used = if (auth) tokens.access() else null
        val first = transport.upload(method, path, parts, used, timeoutMs)
        if (!auth || !contract.isTokenRejected(first.status, first.body)) return first
        if (!refreshSession(used)) return first

        return transport.upload(method, path, parts, tokens.access(), timeoutMs)
    }

    /** A readable error message from an error response, per the backend contract. */
    fun errorMessageOf(r: RawResponse): String = contract.errorMessage(r.status, r.body) ?: ErrorKind.ofStatus(r.status).defaultMessage()

    /**
     * Forgotten password, step 1: ask the server to email a reset code to [email] (path `Endpoints.passwordForgot`, no token).
     * A well-behaved server answers 2xx even when the email has no account (never revealing who has one): always say "if the email has an account, a code was sent".
     * Does not throw on HTTP codes (like [raw]); read the error with [errorMessageOf].
     */
    suspend fun requestPasswordReset(email: String): RawResponse =
        raw("POST", contract.endpoints.requirePasswordForgot(), contract.passwordForgotBody(email.trim()), auth = false)

    /**
     * Forgotten password, step 2: set [newPassword] with the emailed [code]. On success the server should revoke every old session;
     * if the response carries a token pair the kit stores it (the user goes straight in), otherwise the app returns to sign-in.
     */
    suspend fun resetPassword(email: String, code: String, newPassword: String): RawResponse {
        val r = raw("POST", contract.endpoints.requirePasswordReset(), contract.passwordResetBody(email.trim(), code.trim(), newPassword), auth = false)
        if (r.status in 200..299) { cache.clear(); if (!storeLogin(r)) tokens.clear() }
        return r
    }

    /** Only clears local tokens and cache (no server call) — when the session is really dead. */
    suspend fun logoutLocal() { tokens.clear(); cache.clear() }

    /** Revokes the session on the server, then clears local tokens. Network errors never block signing out on the device. */
    suspend fun logout(all: Boolean = false) {
        try {
            raw("POST", contract.logoutPath, contract.logoutBody(tokens.refresh(), all))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // best-effort
        } finally {
            tokens.clear()
            cache.clear() // the signed-out user's data must not stay on the device
        }
    }

    /**
     * Refreshes the session NOW, from anywhere (app start, back from the background, before a long task…). Safe to call concurrently:
     * it shares the lock with requests refreshing on their own, so the refresh token is still exchanged only once.
     * Returns true if a valid session exists afterwards; false with no session, a network failure, or a dead session.
     */
    suspend fun refreshNow(): Boolean {
        if (tokens.refresh() == null) return false
        return refreshSession(tokens.access())
    }

    /** A token pair exists on the device (not necessarily still valid). */
    fun hasSession(): Boolean = tokens.access() != null && tokens.refresh() != null

    private suspend fun refreshIfExpiring() {
        if (refreshMarginSeconds <= 0 || tokens.refresh() == null) return
        val access = tokens.access() ?: return
        val left = Jwt.secondsLeft(access, nowEpochSeconds()) ?: return
        if (left < refreshMarginSeconds) refreshSession(access)
    }

    private suspend fun refreshSession(usedAccess: String?): Boolean = refreshLock.withLock {
        if (tokens.access() != usedAccess) return@withLock true // another request just exchanged it
        val stored = tokens.refresh() ?: return@withLock false
        val r = try {
            transport.execute("POST", contract.refreshPath, contract.refreshBody(stored), null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return@withLock false // network failure: keep the tokens
        }
        val pair = contract.parseTokens(r.status, r.body)
        when {
            pair != null -> { tokens.save(pair.access, pair.refresh); AppLog.i("auth", "session refreshed"); true }
            contract.isRefreshDead(r.status, r.body) -> { AppLog.w("auth", "refresh token is dead (HTTP ${r.status}) - sign-in required"); tokens.clear(); cache.clear(); _sessionExpired.tryEmit(Unit); false }
            else -> false
        }
    }
}
