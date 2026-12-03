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

/** VÍ DỤ CHẠY ĐƯỢC của Session (server giả). Xem ghi chú ở CoreExamples. */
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
            userSerializer = UserProfile.serializer(), prefs = prefs)        // có serializer + prefs: mở app lúc mất mạng vẫn vào được bằng người dùng đã lưu
        session.onSignedIn = { user -> AppLog.i("session", "signed in as ${user.email}") }   // đồng bộ cài đặt, đăng ký thiết bị nhận thông báo…
        session.restore()                                                // lúc mở app: Loading → SignedOut hoặc SignedIn(user)
        // trong Compose:  val state by session.state.collectAsState()
        //   Loading → màn chờ · SignedOut → màn đăng nhập · SignedIn(user) → app
        // endregion
        // region: session-login
        val response = client.raw("POST", Endpoints.taper().login, buildJsonObject { put("email", "nhan@example.com"); put("password", "secret") }, auth = false)
        val ok = session.signIn(response)                                // lưu token rồi tải người dùng; false nếu sai mật khẩu (không ném lỗi)
        if (!ok) println(client.errorMessageOf(response))                // câu báo lỗi cho người dùng: lời của server, hoặc câu mặc định theo ngôn ngữ
        // endregion
        assertTrue(ok); assertEquals("Nhan", session.user?.name)
        // region: session-logout
        session.signOut(beforeLogout = { /* việc dọn khi còn token: push.unregister() … */ })   // lỗi trong việc dọn không chặn đăng xuất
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
        // Bước 1: luôn 2xx (server không cho biết email có tài khoản hay không): app chỉ nói "nếu có tài khoản, mã đã được gửi".
        val sent = client.requestPasswordReset("nhan@example.com")
        // Bước 2: mã trong email + mật khẩu mới. Phản hồi có token thì kit lưu luôn (vào app ngay), không thì về màn đăng nhập.
        val reset = client.resetPassword("nhan@example.com", "123456", "new-password-1")
        if (reset.status !in 200..299) println(client.errorMessageOf(reset))   // "mã sai hoặc hết hạn"… lời của server
        // Màn hình dựng sẵn (appkit-ui, đủ en/vi/zh/es):
        //   PasswordResetPage(sendCode = { e -> client.requestPasswordReset(e).let { if (it.status in 200..299) null else client.errorMessageOf(it) } },
        //       reset = { e, c, p -> client.resetPassword(e, c, p).let { if (it.status in 200..299) null else client.errorMessageOf(it) } },
        //       onDone = { … về màn đăng nhập … }, onBack = { … })
        // endregion
        assertEquals(204, sent.status); assertEquals(200, reset.status); assertTrue(client.hasSession())
    }
}
