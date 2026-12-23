package kmp.bootstrap.appkit.push

import kmp.bootstrap.appkit.AppLog
import kmp.bootstrap.appkit.Endpoints
import kmp.bootstrap.appkit.AuthedClient
import kmp.bootstrap.appkit.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.random.Random

/*
 * Push notifications (FCM). The shared part is written once here; only two things are platform-specific (getting the token, showing notifications)
 * and one is backend-specific (PushContract). Lessons from apps in production are built in:
 *
 *  1. The device key is `deviceId` (the install id, kept across sign-out), NOT the FCM token — tokens change by themselves.
 *  2. Register after sign-in AND whenever the token changes; call the server only when something changed (not on every launch).
 *  3. Unregister BEFORE clearing the sign-in tokens (afterwards there is no permission to call).
 *  4. Servers should send DATA-ONLY payloads (no top-level `notification` field) — otherwise Android shows the notification by itself in
 *     the background WITHOUT calling onMessageReceived, and no app code runs (not even prefetching).
 *  5. One notification id per object id — a shared id makes new notifications OVERWRITE old ones, and PendingIntents
 *     with the same requestCode get their extras overwritten, so tapping notification A opens B.
 *  6. Notification content holds no secrets (the lock screen + Google/Apple servers can see it).
 */

/** Device info sent to the server when registering. */
data class DeviceInfo(val name: String, val model: String, val os: String, val platform: String)
expect fun platformDeviceInfo(): DeviceInfo

/** Platform token source: Android = FirebaseMessaging; iOS = Swift writes into [PushTokens] (Firebase iOS is Swift-only). */
fun interface PushTokenSource { suspend fun token(): String? }
expect fun platformPushTokenSource(): PushTokenSource

/** The current token, pushed in by the platform when Firebase issues a new one (Android `onNewToken`, iOS `didReceiveRegistrationToken`). */
object PushTokens {
    private val _token = MutableStateFlow<String?>(null)
    val token: StateFlow<String?> = _token.asStateFlow()
    /** Called from platform code when a new token arrives. */
    fun set(token: String?) { _token.value = token?.takeIf { it.isNotBlank() } }
}

/** Implemented by the platform to ask for notification permission. An interface (not a lambda) so Swift can implement it: a Unit lambda becomes `KotlinUnit` in Swift. */
interface PushPermissionRequester { fun request() }

/**
 * Asks for notification permission WHEN it is needed (after sign-in), not at launch. [PushManager.registerIfNeeded] calls [ensure] before the device
 * registers the first time. Android implements it with `AppKitPush.requestPermission(activity)`; iOS in Swift (`UNUserNotificationCenter.requestAuthorization`
 * then `registerForRemoteNotifications`). The token arrives after the call — apps should call `registerIfNeeded` again when [PushTokens.token] changes.
 */
object PushPermission {
    var requester: PushPermissionRequester? = null
    fun ensure() { runCatching { requester?.request() } }
}

/** A fixed id per app INSTALL: generated the first time, stored durably, kept across sign-out. */
class DeviceId(private val prefs: KeyValueStore, private val key: String = "push.device_id") {
    fun get(): String = prefs.get(key)?.takeIf { it.isNotBlank() } ?: run {
        val hex = "0123456789abcdef"
        buildString(32) { repeat(32) { append(hex[Random.nextInt(16)]) } }.also { prefs.put(key, it) }
    }
}

data class PushRegistration(val deviceId: String, val token: String, val device: DeviceInfo, val appVersion: String, val enabled: Boolean = true)

/** An HTTP call described as data — so PushContract does not need to know AuthedClient. */
data class PushCall(val method: String, val path: String, val body: JsonObject?)

/** The ONLY place where two backends differ: paths and bodies for register/unregister. */
interface PushContract {
    fun register(r: PushRegistration): PushCall
    fun unregister(deviceId: String): PushCall
}

/**
 * Taper's contract: `PUT {endpoints.devices} {device_id, token, platform, device_name, app_version, enabled}`,
 * unregister with `DELETE {endpoints.devices}/{device_id}`. Keyed by `(app, device_id)` on the server.
 */
class DevicesPushContract(private val endpoints: Endpoints) : PushContract {
    private val base get() = endpoints.requireDevices()
    override fun register(r: PushRegistration) = PushCall("PUT", base, buildJsonObject {
        put("device_id", JsonPrimitive(r.deviceId)); put("token", JsonPrimitive(r.token))
        put("platform", JsonPrimitive(r.device.platform)); put("device_name", JsonPrimitive(r.device.name))
        put("app_version", JsonPrimitive(r.appVersion)); put("enabled", JsonPrimitive(r.enabled))
    })
    override fun unregister(deviceId: String) = PushCall("DELETE", "$base/$deviceId", null)
}

/**
 * A "single POST" contract: `POST {endpoints.devices}` with `{token, device_name, device_model, os, version, platform, app_name, app_version,
 * build_number, app, device_id}`; there is no separate removal endpoint (the server unregisters when `/logout` receives `device_id`), so `unregister` is a no-op.
 */
class PostPushContract(private val endpoints: Endpoints, private val appKey: String, private val appName: String, private val buildNumber: String = "") : PushContract {
    override fun register(r: PushRegistration) = PushCall("POST", endpoints.requireDevices(), buildJsonObject {
        fun s(k: String, v: String) = put(k, JsonPrimitive(v))
        s("token", r.token); s("device_name", r.device.name); s("device_model", r.device.model); s("os", r.device.os); s("version", r.device.os)
        s("platform", r.device.platform); s("app_name", appName); s("app_version", r.appVersion); s("build_number", buildNumber); s("app", appKey); s("device_id", r.deviceId)
    })
    override fun unregister(deviceId: String) = PushCall("", "", null)
}

/**
 * Registers the device with the server when needed. Usage:
 *     val push = PushManager(AppKit.client, AppKit.storage.prefs, DevicesPushContract(), appVersion = "1.0")
 *     push.registerIfNeeded()      // after sign-in, and on every launch (no server call if nothing changed)
 *     push.unregister()            // BEFORE signing out
 */
class PushManager(
    private val client: AuthedClient,
    private val prefs: KeyValueStore,
    private val contract: PushContract,
    private val appVersion: String,
    private val tokenSource: PushTokenSource = platformPushTokenSource(),
    private val device: () -> DeviceInfo = ::platformDeviceInfo,
    /**
     * The install's build number (Android versionCode, iOS CFBundleVersion). Part of the comparison key: installing a new build registers again ONCE,
     * so the server knows which build the device runs. Without it a fixed `appVersion` (e.g. "0.1.0") made new builds send nothing (a real Recam bug).
     */
    private val buildNumber: () -> String = { "" },
) {
    private val deviceId = DeviceId(prefs)

    /** Registers if there is a token and the token/user differs from the last registration. True if the server accepted it (or no resend was needed). */
    suspend fun registerIfNeeded(userKey: String = ""): Boolean {
        if (prefs.get(KEY_REGISTERED) == null) PushPermission.ensure()   // first time: ask for permission (never again once registered)
        val token = PushTokens.token.value ?: tokenSource.token()?.also { PushTokens.set(it) } ?: return false
        val fingerprint = "$userKey|$token|$appVersion|${buildNumber()}"
        if (prefs.get(KEY_REGISTERED) == fingerprint) return true
        val call = contract.register(PushRegistration(deviceId.get(), token, device(), appVersion))
        val ok = send(call)
        if (ok) prefs.put(KEY_REGISTERED, fingerprint)
        return ok
    }

    /** Removes the device from notifications — call BEFORE clearing the sign-in tokens. Network errors never block sign-out. */
    suspend fun unregister() {
        prefs.put(KEY_REGISTERED, null)
        val call = contract.unregister(deviceId.get())
        if (call.method.isNotEmpty()) send(call)
    }

    fun deviceId(): String = deviceId.get()

    private suspend fun send(call: PushCall): Boolean = try {
        val r = client.raw(call.method, call.path, call.body)
        (r.status in 200..299).also { if (!it) AppLog.w("push", "server rejected push registration (HTTP ${r.status})") }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        AppLog.w("push", "push registration failed", e); false
    }

    private companion object { const val KEY_REGISTERED = "push.registered" }
}
