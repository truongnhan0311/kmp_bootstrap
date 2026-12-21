package kmp.bootstrap.appkit

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kmp.bootstrap.appkit.push.DevicesPushContract
import kmp.bootstrap.appkit.push.PushManager
import kmp.bootstrap.appkit.push.PushMessage
import kmp.bootstrap.appkit.push.PushNavigation
import kmp.bootstrap.appkit.push.PushTokenSource
import kmp.bootstrap.appkit.push.PushTokens
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RUNNABLE EXAMPLES for appkit-push (fake server; fake FCM token). See the note in CoreExamples. */
class PushExamples {
    @Test fun register() = runBlocking {
        val prefs = MemoryKeyValueStore()
        val client = AuthedClient("https://api.example.com", MemoryTokenStore("jwt", "refresh"), PlainJsonContract(Endpoints.taper()), "my-app",
            MockEngine { respond("{}", HttpStatusCode.OK) })
        // region: push-register
        val push = PushManager(client, prefs, DevicesPushContract(Endpoints.taper()), appVersion = "1.0",
            tokenSource = PushTokenSource { "fcm-token" })     // real app: drop this argument, the kit gets the platform FCM token
        val ok = push.registerIfNeeded(userKey = "user-1")      // after sign-in and on every launch; calls the server only when token/user changed
        push.unregister()                                       // BEFORE signing out (no permission afterwards)
        // endregion
        assertTrue(ok); PushTokens.set(null)   // the token is global state: reset it so other tests are unaffected
    }

    @Test fun navigation() {
        // region: push-navigation
        // the platform calls this when a notification is tapped (Android: AppKitPush.handleIntent, iOS: AppDelegate); the app observes and navigates
        PushNavigation.request(PushMessage.fromData(mapOf("type" to "activity", "uuid" to "abc")))
        val target = PushNavigation.target.value        // trong Compose: val target by PushNavigation.target.collectAsState()
        PushNavigation.consumed()                       // clear after navigating so a rotation does not navigate again
        // endregion
        assertEquals("activity", target?.type); assertEquals("abc", target?.id)
    }
}
