package kmp.bootstrap.appkit.platform

/*
 * Authenticates the user with the DEVICE lock: face / fingerprint, else the device passcode (passcode, PIN, pattern).
 * The dialog belongs to the OS; the app never sees face, fingerprint or passcode data.
 *   Android: androidx.biometric BiometricPrompt (BIOMETRIC_WEAK | DEVICE_CREDENTIAL) — MainActivity must be a FragmentActivity.
 *   iOS:     LocalAuthentication, deviceOwnerAuthentication policy — Info.plist needs NSFaceIDUsageDescription.
 *   Desktop: none (NotAvailable).
 * Used through AppLock (app lock); call it directly to confirm a sensitive action.
 */
enum class DeviceAuthKind {
    /** The device has no screen lock: cannot authenticate, use the account password. */
    None,
    /** Device passcode only. */
    Passcode,
    /** A face or fingerprint is enrolled (the device passcode stays the fallback). */
    Biometric,
}

sealed interface DeviceAuthResult {
    data object Success : DeviceAuthResult
    /** The user cancelled, or the system did (app backgrounded, incoming call…). */
    data object Cancelled : DeviceAuthResult
    /** The device has no screen lock, or the user just removed it. */
    data object NotAvailable : DeviceAuthResult
    /** Too many failures, the OS locked it for now. The app should fall back to password sign-in. */
    data object LockedOut : DeviceAuthResult
    /** Other errors; [reason] is English, for logs. */
    data class Failed(val reason: String) : DeviceAuthResult
}

interface DeviceAuth {
    fun available(): DeviceAuthKind
    /** Shows the OS dialog with the prompt [reason] (user-facing text). */
    suspend fun authenticate(reason: String): DeviceAuthResult
}

/** The implementation for the current platform. */
expect fun deviceAuth(): DeviceAuth

/** A fake for tests and previews: returns [next], records every prompt. */
class FakeDeviceAuth(var kind: DeviceAuthKind = DeviceAuthKind.Biometric, var next: DeviceAuthResult = DeviceAuthResult.Success) : DeviceAuth {
    val prompts = mutableListOf<String>()
    override fun available() = kind
    override suspend fun authenticate(reason: String): DeviceAuthResult {
        prompts += reason
        return if (kind == DeviceAuthKind.None) DeviceAuthResult.NotAvailable else next
    }
}
