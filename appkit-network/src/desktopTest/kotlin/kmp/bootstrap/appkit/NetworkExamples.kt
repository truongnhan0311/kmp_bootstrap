package kmp.bootstrap.appkit

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

@Serializable data class User(val id: Int, val name: String)
@Serializable data class NewUser(val name: String)

/** RUNNABLE EXAMPLES for appkit-network (fake server via MockEngine). See the note in CoreExamples. */
class NetworkExamples {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val server = MockEngine { req ->
        when {
            req.url.encodedPath.endsWith("/auth/login") -> respond("""{"access_token":"jwt-1","refresh_token":"refresh-1"}""", HttpStatusCode.OK, json)
            req.url.encodedPath.endsWith("/users/404") -> respond("""{"message":"no such user"}""", HttpStatusCode.NotFound, json)
            req.method.value == "POST" -> respond("""{"id":7,"name":"Nhan"}""", HttpStatusCode.Created, json)
            else -> respond("""{"id":1,"name":"Nhan"}""", HttpStatusCode.OK, json)
        }
    }

    @Test fun clientBasics() { runBlocking {
        val appScope = CoroutineScope(Dispatchers.Default)   // in a real app: the Application/ViewModel scope
        System.setProperty("appkit.storage.dir", java.nio.file.Files.createTempDirectory("ex").toString())
        // region: network-setup
        // ONE place declares the paths; changing API version or backend happens only here
        val endpoints = Endpoints.taper("/api/v2", extra = mapOf("users" to "/api/v2/users"))
        AppKit.start(AppKitConfig(
            name = "my-app", baseUrls = listOf("https://api.example.com"),     // several addresses = automatic failover
            contract = PlainJsonContract(endpoints),                           // EnvelopeContract(...) cho backend {code,message,data}
            engine = server,                                                   // drop this line in a real app
        ))
        // endregion
        // region: network-login
        val r = AppKit.client.raw("POST", AppKit.endpoints.login, buildJsonObject { put("email", "a@b.c"); put("password", "secret") }, auth = false)
        check(AppKit.client.storeLogin(r))            // stores the token pair; every call now adds the JWT and refreshes it on expiry
        // endregion
        // region: network-calls
        val me: User = AppKit.client.get("/api/v2/auth/me")                              // GET → object
        val created: User = AppKit.client.post(AppKit.endpoints["users"], NewUser("Nhan")) // POST + body @Serializable
        val missing: User? = AppKit.client.getOrNull("/api/v2/users/404")                // 404 → null instead of throwing
        AppKit.client.sendNoContent("DELETE", "/api/v2/users/7")                          // no response body needed
        // endregion
        assertEquals(User(1, "Nhan"), me); assertEquals(7, created.id); assertNull(missing)
        // region: network-errors
        try {
            AppKit.client.get<User>("/api/v2/users/404")
        } catch (e: ApiError) {
            when (e.kind) {
                ErrorKind.NotFound -> println("not found: ${e.message}")       // the server's message if any, else a localized default
                ErrorKind.Timeout, ErrorKind.Network -> println("network error, try again later")
                ErrorKind.Unauthorized -> println("sign in again")
                else -> println("error ${e.status}, log id: ${e.requestId}")
            }
        }
        // endregion
        // region: network-cache
        val cached: User = AppKit.client.get("/api/v2/users/1", cache = CachePolicy(1.hours))   // no call for 1 hour; offline → cached copy
        val fresh: User = AppKit.client.get("/api/v2/users/1", cache = CachePolicy(1.hours, refresh = true)) // bypass the cache this time
        // a successful write (POST/PUT/PATCH/DELETE) clears that resource's cache; logout clears everything
        // endregion
        assertEquals(cached, fresh)
        // region: network-session
        val sessionJob = appScope.launch { AppKit.client.sessionExpired.collect { /* navigate to the sign-in screen */ } }
        AppKit.refreshSession()                      // refresh now, from anywhere; concurrent callers share one token refresh
        AppKit.client.logout()                       // revoke on the server (if possible), clear local tokens and cache
        // endregion
        sessionJob.cancel(); assertTrue(!AppKit.client.hasSession()); System.clearProperty("appkit.storage.dir")
    } }

    @Test fun uploadLogs() = runBlocking {
        val storage = MockEngine { respond("", HttpStatusCode.OK) }        // fake object storage (S3/GCS…)
        val uploadUrl = "https://bucket.example.com/logs/req-1.ndjson.gz?X-Amz-Signature=…"
        val logText = "2026-11-16T10:00:00Z I/app: started"
        // region: net-log-upload
        // The server sends a request (via push/MQTT): signed upload_url, since_ms, max_bytes.
        val bundle = LogExport.bundle(logText, LogExport.Options(sinceMillis = 0, maxBytes = 5 * 1024 * 1024))
        val result = LogUploader(storage).upload(bundle, uploadUrl)          // PUT without a token; the URL never reaches the logs
        val report = when (result) {
            is LogUploadResult.Done -> "ok ${result.sizeBytes} bytes sha256=${result.sha256}"   // include when reporting completion to the server
            is LogUploadResult.Failed -> "failed ${result.code}"                              // no_logs | upload_failed
        }
        // endregion
        assertTrue(report.startsWith("ok"))
    }
}
