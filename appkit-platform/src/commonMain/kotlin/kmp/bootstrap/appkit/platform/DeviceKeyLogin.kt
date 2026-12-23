package kmp.bootstrap.appkit.platform

import kmp.bootstrap.appkit.KeyValueStore
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.Msg
import kotlinx.coroutines.CancellationException

/*
 * Signing in with face / fingerprint / device passcode, confirmed by the server (unlike AppLock, which only unlocks on the device):
 *
 *     val login = DeviceKeyLogin(deviceKeyStore(), backend, AppKit.storage.prefs, deviceId = { installId })
 *     login.enable(userId, "Ann's iPhone", "ios")      // after a password sign-in, on the Account screen
 *     login.lastUser                                    // sign-in screen: if set, show a "Sign in with Face ID" button
 *     when (val r = login.login(userId)) { is Success -> store r.session; Disabled -> back to password; ... }
 *     login.disable(userId)                             // turn off; the server revokes this device's key
 *
 * One key per account on the device (several accounts on one device → several keys).
 * When the server answers "key not registered" (revoked) → the backend throws [DeviceKeyNotRegistered]: the kit deletes the key on the device and returns [Outcome.Disabled].
 */

/** The server side; apps implement it with their HTTP client. [S] is the session (token pair) the server returns on sign-in. */
interface DeviceKeyBackend<S> {
    /** Signed in: stores the public key for (account, [deviceId]). Sending again replaces the old key. */
    suspend fun register(deviceId: String, publicKey: String, name: String, platform: String)
    /** No sign-in needed: asks for a challenge (short-lived, single use). */
    suspend fun challenge(userId: String, deviceId: String): String
    /** Exchanges challenge + signature for a session. */
    suspend fun login(challenge: String, signature: String): S
    /** Signed in: revokes the key of [deviceId]. */
    suspend fun unregister(deviceId: String)
}

/** The server says this device is not enabled or was revoked (Recam: `401 device_key_not_registered`). */
class DeviceKeyNotRegistered(message: String = "device key not registered") : Exception(message)

class DeviceKeyLogin<S>(
    private val store: DeviceKeyStore?,
    private val backend: DeviceKeyBackend<S>,
    private val prefs: KeyValueStore,
    private val deviceId: () -> String,
    /** Allows the device passcode when biometrics are missing / not wanted. iOS `.userPresence`; Android 11+ `DEVICE_CREDENTIAL`. */
    val allowPasscode: Boolean = true,
    private val prefix: String = "appkit.devicekey.",
) {
    sealed interface Outcome<out S> {
        data class Success<S>(val session: S) : Outcome<S>
        /** The user cancelled: stay on the sign-in screen. */
        data object Cancelled : Outcome<Nothing>
        /** No longer enabled for this account (revoked by the server, faces / fingerprints changed): sign in with the password and turn it on again. */
        data object Disabled : Outcome<Nothing>
        /** The device has no authentication method, or it is not enabled on this device. */
        data object Unavailable : Outcome<Nothing>
        /** Too many failures: use the password. */
        data object LockedOut : Outcome<Nothing>
        /** Network / server error; [cause] for logs, can be retried. */
        data class Error(val cause: Throwable?) : Outcome<Nothing>
    }

    fun alias(userId: String) = "$prefix$userId"

    /** The device has a suitable authentication method (to show a "Sign in with Face ID" switch). */
    fun available(): Boolean = runCatching { store?.isAvailable(allowPasscode) == true }.getOrDefault(false)

    /** Enabled for [userId] on this device. */
    fun enabledFor(userId: String): Boolean =
        prefs.get(flag(userId)) == "1" && runCatching { store?.hasKey(alias(userId)) == true }.getOrDefault(false)

    /** The account enabled most recently on this device (the sign-in screen shows a button for it). null if none is enabled. */
    val lastUser: String? get() = prefs.get(lastKey)?.takeIf { enabledFor(it) }

    /** Enables it for [userId] (signed in). Server errors are rethrown and the device key is deleted. false if the device has no support. */
    suspend fun enable(userId: String, name: String, platform: String): Boolean {
        val s = store ?: return false
        if (!available()) return false
        val a = alias(userId)
        val pub = s.createKey(a, allowPasscode) ?: return false
        try {
            backend.register(deviceId(), pub, name, platform)
        } catch (e: Throwable) {
            s.deleteKey(a)
            throw e
        }
        prefs.put(flag(userId), "1")
        prefs.put(lastKey, userId)
        return true
    }

    /** Signs [userId] in through the OS prompt. */
    suspend fun login(userId: String, reason: String = Language.text(Msg.UnlockPrompt)): Outcome<S> {
        val s = store ?: return Outcome.Unavailable
        if (!enabledFor(userId)) return Outcome.Unavailable
        val a = alias(userId)
        val challenge = try {
            backend.challenge(userId, deviceId())
        } catch (e: DeviceKeyNotRegistered) {
            forget(userId); return Outcome.Disabled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return Outcome.Error(e)
        }
        val signature = when (val r = s.signAwait(a, challenge, reason, allowPasscode)) {
            is DeviceKeySignResult.Success -> r.signature
            DeviceKeySignResult.Cancelled -> return Outcome.Cancelled
            DeviceKeySignResult.LockedOut -> return Outcome.LockedOut
            DeviceKeySignResult.Invalidated -> { forget(userId); return Outcome.Disabled }
            DeviceKeySignResult.Failed -> return Outcome.Error(null)
        }
        return try {
            Outcome.Success(backend.login(challenge, signature))
        } catch (e: DeviceKeyNotRegistered) {
            forget(userId); Outcome.Disabled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Outcome.Error(e)
        }
    }

    /** Disables it for [userId]: deletes the device key, then tells the server if [signedIn] (network errors ignored: the key is gone and can no longer sign). */
    suspend fun disable(userId: String, signedIn: Boolean = true) {
        forget(userId)
        if (!signedIn) return
        try {
            backend.unregister(deviceId())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
        }
    }

    /** Device side only (e.g. the server already revoked it). */
    fun forget(userId: String) {
        runCatching { store?.deleteKey(alias(userId)) }
        prefs.put(flag(userId), null)
        if (prefs.get(lastKey) == userId) prefs.put(lastKey, null)
    }

    private fun flag(userId: String) = "${prefix}enabled.$userId"
    private val lastKey get() = "${prefix}last_user"
}
