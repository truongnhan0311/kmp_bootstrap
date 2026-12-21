package kmp.bootstrap.appkit

import kmp.bootstrap.appkit.platform.AppLock
import kmp.bootstrap.appkit.platform.DeviceAuth
import kmp.bootstrap.appkit.platform.DeviceAuthKind
import kmp.bootstrap.appkit.platform.DeviceKeyBackend
import kmp.bootstrap.appkit.platform.DeviceKeyLogin
import kmp.bootstrap.appkit.platform.FakeDeviceKeyStore
import kmp.bootstrap.appkit.platform.FakeDeviceAuth
import kmp.bootstrap.appkit.platform.FakePlatformServices
import kmp.bootstrap.appkit.platform.PlatformServices
import kmp.bootstrap.appkit.platform.openLink
import kmp.bootstrap.appkit.platform.platformServices
import kmp.bootstrap.appkit.platform.shareOrCopy
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RUNNABLE EXAMPLES for appkit-platform. See the note in CoreExamples. */
class PlatformExamples {
    // region: platform-screen
    // The screen only knows the interface — Android, iOS, desktop or a fake behave the same.
    suspend fun shareAndAvatar(platform: PlatformServices, shareUrl: String): String? {
        platform.shareOrCopy("Check out my workout: $shareUrl")     // share sheet; copies when sharing is unavailable
        platform.openLink("https://example.com/help")               // only http/https/mailto/tel — anything else is refused
        val image = platform.pickImage() ?: return null            // null if the user cancels
        return "${image.filename} (${image.bytes.size} byte, ${image.contentType})"     // upload image.bytes as multipart
    }
    // endregion

    @Test fun withTheFake() = runBlocking {
        // region: platform-fake
        val fake = FakePlatformServices(timezone = "Asia/Ho_Chi_Minh", shareWorks = false)   // in tests: records calls, never touches the OS
        fake.nextImage = kmp.bootstrap.appkit.platform.PickedImage(byteArrayOf(1, 2, 3), "avatar.png", "image/png")
        val result = shareAndAvatar(fake, "https://app.example.com/s/abc")
        // endregion
        assertEquals("avatar.png (3 byte, image/png)", result); assertEquals(listOf("Check out my workout: https://app.example.com/s/abc"), fake.copied)
        assertEquals(listOf("https://example.com/help"), fake.openedUrls)
    }

    @Test fun realDesktopServicesExposeTheTimezone() {
        // region: platform-real
        val platform = platformServices()          // Android: call AppKitAndroid.init(context) and AppKitPlatform.attach(this) in MainActivity first
        val zone = platform.timezoneId()           // "Asia/Ho_Chi_Minh" — split days in the user's time zone
        // endregion
        assertTrue(zone.isNotBlank())
    }

    @Test fun appLock() = runBlocking {
        val prefs = MemoryKeyValueStore()
        val auth: DeviceAuth = FakeDeviceAuth()                      // trong app: deviceAuth()
        // region: platform-applock
        val lock = AppLock(auth, prefs)                              // trong app: AppLock(deviceAuth(), storage.prefs)
        if (auth.available() != DeviceAuthKind.None) lock.enable()   // the "Unlock with Face ID" switch; asks to authenticate once
        val screen = when (lock.state.value) {
            AppLock.State.Off, AppLock.State.Unlocked -> "app"
            AppLock.State.Locked -> "unlock"                         // a button calls lock.unlock()
            AppLock.State.NeedsPassword -> "login"                   // after signing in: lock.passwordLoginSucceeded()
        }
        lock.onBackground()                                          // app lifecycle (ON_STOP / sceneDidEnterBackground)
        lock.onForeground()                                          // after 5 minutes it becomes Locked
        // endregion
        assertEquals("app", screen)
    }

    // region: platform-devicekey-backend
    // Server side (Recam PROTOCOL.md 3.5), written with the app's HTTP client. 401 device_key_not_registered → throw DeviceKeyNotRegistered.
    class RecamDeviceKeys(private val http: Map<String, (Map<String, String>) -> Map<String, String>>) : DeviceKeyBackend<String> {
        override suspend fun register(deviceId: String, publicKey: String, name: String, platform: String) {
            http.getValue("POST /v1/auth/device-keys")(mapOf("device_id" to deviceId, "public_key" to publicKey, "name" to name, "platform" to platform))
        }
        override suspend fun challenge(userId: String, deviceId: String) =
            http.getValue("POST /v1/auth/device-challenge")(mapOf("user_id" to userId, "device_id" to deviceId)).getValue("challenge")
        override suspend fun login(challenge: String, signature: String) =
            http.getValue("POST /v1/auth/device-login")(mapOf("challenge" to challenge, "signature" to signature)).getValue("refresh_token")
        override suspend fun unregister(deviceId: String) { http.getValue("DELETE /v1/auth/device-keys/{id}")(mapOf("device_id" to deviceId)) }
    }
    // endregion

    @Test fun deviceKeyLogin() = runBlocking {
        val keys = mutableMapOf<String, String>()
        val fakeHttp = mapOf<String, (Map<String, String>) -> Map<String, String>>(
            "POST /v1/auth/device-keys" to { b -> keys[b.getValue("device_id")] = b.getValue("public_key"); emptyMap() },
            "POST /v1/auth/device-challenge" to { b -> mapOf("challenge" to "ch-" + b.getValue("device_id")) },
            "POST /v1/auth/device-login" to { _ -> mapOf("refresh_token" to "r1") },
            "DELETE /v1/auth/device-keys/{id}" to { b -> keys.remove(b.getValue("device_id")); emptyMap() },
        )
        val store = FakeDeviceKeyStore()
        val prefs = MemoryKeyValueStore()
        val backend = RecamDeviceKeys(fakeHttp)
        val userId = "7"
        // region: platform-devicekey
        val login = DeviceKeyLogin(store, backend, prefs, deviceId = { "install-1" })   // in an app: deviceKeyStore(), storage.prefs, install id
        if (login.available()) login.enable(userId, "Ann's iPhone", "ios")              // switch on the Account screen (signed in)
        val who = login.lastUser                                                        // sign-in screen: if set, show "Sign in with Face ID"
        val screen = when (val r = login.login(who ?: userId, reason = "Sign in to the app")) {
            is DeviceKeyLogin.Outcome.Success -> "home"                                 // store r.session as after /auth/login
            DeviceKeyLogin.Outcome.Cancelled -> "login"                                 // stay; the user can tap again
            DeviceKeyLogin.Outcome.Disabled, DeviceKeyLogin.Outcome.LockedOut,
            DeviceKeyLogin.Outcome.Unavailable -> "password"                            // fall back to password; Disabled: say "turn it on again in Account"
            is DeviceKeyLogin.Outcome.Error -> "retry"                                  // network error
        }
        // endregion
        assertEquals("home", screen)
        assertEquals("fake-pub-1", keys["install-1"])
        login.disable(userId)
        assertTrue(keys.isEmpty())
    }
}
