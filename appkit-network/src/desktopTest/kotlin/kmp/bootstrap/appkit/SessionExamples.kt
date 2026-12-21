package kmp.bootstrap.appkit

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Serializable data class UserProfile(val name: String, val email: String)

/** RUNNABLE EXAMPLES for Session (fake server). See the note in CoreExamples. */
class SessionExamples {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @Test fun sessionLifecycle() = runBlocking {
        val server = MockEngine { req ->
            when {
                req.url.encodedPath.endsWith("/login") -> respond("""{"access_token":"jwt","refresh_token":"ref"}""", HttpStatusCode.OK, json)
                req.url.encodedPath.endsWith("/me") -> respond("""{"name":"Nhan","email":"nhan@example.com"}""", HttpStatusCode.OK, json)
                else -> respond("{}", HttpStatusCode.OK, json)
            }
        }
        val client = AuthedClient("https://api.example.com", MemoryTokenStore(), PlainJsonContract(Endpoints.taper()), "my-app", server)
        val prefs = MemoryKeyValueStore()
        // region: session-setup
        val session = Session(client, loadUser = { client.get<UserProfile>("/api/v2/auth/me") },
            userSerializer = UserProfile.serializer(), prefs = prefs)        // serializer + prefs: opening the app offline still signs in with the stored user
        session.onSignedIn = { user -> AppLog.i("session", "signed in as ${user.email}") }   // sync settings, register for push…
        session.restore()                                                // on app start: Loading → SignedOut or SignedIn(user)
        // trong Compose:  val state by session.state.collectAsState()
        //   Loading → splash · SignedOut → sign-in screen · SignedIn(user) → app
        // endregion
        // region: session-login
        val response = client.raw("POST", Endpoints.taper().login, buildJsonObject { put("email", "nhan@example.com"); put("password", "secret") }, auth = false)
        val ok = session.signIn(response)                                // stores tokens then loads the user; false on a wrong password (no throw)
        if (!ok) println(client.errorMessageOf(response))                // user-facing error: the server's message or a localized default
        // endregion
        assertTrue(ok); assertEquals("Nhan", session.user?.name)
        // region: session-logout
        session.signOut(beforeLogout = { /* cleanup that needs the token: push.unregister() … */ })   // errors during cleanup never block sign-out
        // endregion
        assertEquals(SessionState.SignedOut, session.state.value)
    }

    @Test fun passwordReset() = runBlocking {
        val server = MockEngine { req ->
            when {
                req.url.encodedPath.endsWith("/forgot") -> respond("", HttpStatusCode.NoContent)
                else -> respond("""{"access_token":"jwt2","refresh_token":"ref2"}""", HttpStatusCode.OK, json)
            }
        }
        // region: password-reset
        val endpoints = Endpoints.taper().copy(passwordForgot = "/api/v2/auth/password/forgot", passwordReset = "/api/v2/auth/password/reset")
        val client = AuthedClient("https://api.example.com", MemoryTokenStore(), PlainJsonContract(endpoints), "my-app", server)
        // Step 1: always 2xx (the server never reveals whether the email has an account): just say "if an account exists, a code was sent".
        val sent = client.requestPasswordReset("nhan@example.com")
        // Step 2: emailed code + new password. If the response has tokens the kit stores them (straight into the app), else back to sign-in.
        val reset = client.resetPassword("nhan@example.com", "123456", "new-password-1")
        if (reset.status !in 200..299) println(client.errorMessageOf(reset))   // "wrong or expired code"… the server's message
        // Ready-made screen (appkit-ui, en/vi/zh/es):
        //   PasswordResetPage(sendCode = { e -> client.requestPasswordReset(e).let { if (it.status in 200..299) null else client.errorMessageOf(it) } },
        //       reset = { e, c, p -> client.resetPassword(e, c, p).let { if (it.status in 200..299) null else client.errorMessageOf(it) } },
        //       onDone = { … back to sign-in … }, onBack = { … })
        // endregion
        assertEquals(204, sent.status); assertEquals(200, reset.status); assertTrue(client.hasSession())
    }
}
