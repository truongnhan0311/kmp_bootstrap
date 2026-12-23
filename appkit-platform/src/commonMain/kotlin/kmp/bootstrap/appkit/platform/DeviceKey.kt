package kmp.bootstrap.appkit.platform

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/*
 * A sign-in key inside the device security chip (Android Keystore, iOS Secure Enclave), ECDSA P-256, passkey style.
 * The private key NEVER leaves the device and signs only after the user passes the OS prompt (face / fingerprint, and the device passcode
 * if [allowPasscode]). The server keeps only the public key. Changing faces / fingerprints in the device settings automatically
 * invalidates a biometrics-only key ([DeviceKeyStore.ERROR_INVALIDATED]): the app turns the feature off, the user turns it on again after a password sign-in.
 *
 * Format shared with the server (test vectors on both sides):
 *   public key = base64 of SPKI DER (Android getEncoded) or the 65-byte point 0x04‖X‖Y (iOS SecKeyCopyExternalRepresentation)
 *   signature  = base64 of ECDSA SHA-256 in ASN.1 DER over the [message] string encoded as UTF-8
 *
 * The interface uses callbacks (not suspend) so Swift can implement it on iOS; Kotlin calls [signAwait].
 */
interface DeviceKeyStore {
    /** The device has a suitable authentication method: strong biometrics, or (with [allowPasscode]) the device passcode too. */
    fun isAvailable(allowPasscode: Boolean): Boolean

    fun hasKey(alias: String): Boolean

    /** Creates (replaces) key pair [alias]; returns the base64 public key, null on error. Shows no prompt. */
    fun createKey(alias: String, allowPasscode: Boolean): String?

    /**
     * Shows the OS prompt ([reason]) and signs [message]. [callback] is called exactly once, on the main thread:
     * (base64 signature, null) or (null, [ERROR_CANCELLED] / [ERROR_INVALIDATED] / [ERROR_LOCKED_OUT] / [ERROR_FAILED]).
     */
    fun sign(alias: String, message: String, reason: String, allowPasscode: Boolean, callback: (signature: String?, error: String?) -> Unit)

    fun deleteKey(alias: String)

    companion object {
        const val ERROR_CANCELLED = "cancelled"
        const val ERROR_INVALIDATED = "invalidated"
        const val ERROR_LOCKED_OUT = "locked_out"
        const val ERROR_FAILED = "failed"
    }
}

/** The store of the current platform; null when there is none (desktop, or iOS before Swift sets `IosDeviceKeys.store`). */
expect fun deviceKeyStore(): DeviceKeyStore?

sealed interface DeviceKeySignResult {
    data class Success(val signature: String) : DeviceKeySignResult
    data object Cancelled : DeviceKeySignResult
    /** The key is no longer usable (face / fingerprint changed, deleted): must be turned on again. */
    data object Invalidated : DeviceKeySignResult
    /** Too many failures, the OS locked it for now. */
    data object LockedOut : DeviceKeySignResult
    data object Failed : DeviceKeySignResult
}

/** [DeviceKeyStore.sign] as a suspend function. */
suspend fun DeviceKeyStore.signAwait(alias: String, message: String, reason: String, allowPasscode: Boolean): DeviceKeySignResult =
    suspendCancellableCoroutine { cont ->
        sign(alias, message, reason, allowPasscode) { signature, error ->
            if (!cont.isActive) return@sign
            cont.resume(
                when {
                    signature != null -> DeviceKeySignResult.Success(signature)
                    error == DeviceKeyStore.ERROR_CANCELLED -> DeviceKeySignResult.Cancelled
                    error == DeviceKeyStore.ERROR_INVALIDATED -> DeviceKeySignResult.Invalidated
                    error == DeviceKeyStore.ERROR_LOCKED_OUT -> DeviceKeySignResult.LockedOut
                    else -> DeviceKeySignResult.Failed
                },
            )
        }
    }

/**
 * A fake for tests and previews: no real crypto; the "signature" is `fake-sig:<alias>:<message>`.
 * Set [next] to fake a cancelled prompt / invalidated key…
 */
class FakeDeviceKeyStore(var availableBiometric: Boolean = true, var availablePasscode: Boolean = true) : DeviceKeyStore {
    val keys = mutableMapOf<String, String>()
    val prompts = mutableListOf<String>()
    /** null = signing succeeds; or one of the ERROR_* codes. */
    var next: String? = null
    private var counter = 0

    override fun isAvailable(allowPasscode: Boolean) = availableBiometric || (allowPasscode && availablePasscode)
    override fun hasKey(alias: String) = alias in keys
    override fun createKey(alias: String, allowPasscode: Boolean): String? {
        if (!isAvailable(allowPasscode)) return null
        return "fake-pub-${++counter}".also { keys[alias] = it }
    }

    override fun sign(alias: String, message: String, reason: String, allowPasscode: Boolean, callback: (String?, String?) -> Unit) {
        prompts += reason
        val error = next ?: if (alias !in keys) DeviceKeyStore.ERROR_INVALIDATED else null
        if (error != null) callback(null, error) else callback("fake-sig:$alias:$message", null)
    }

    override fun deleteKey(alias: String) { keys.remove(alias) }
}
