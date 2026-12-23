package kmp.bootstrap.appkit.platform

/**
 * Secure Enclave + Face ID / Touch ID / passcode written in Swift (Security and LocalAuthentication are shorter and safer from Swift
 * than through CFDictionary cinterop). The app sets it once at startup, before using DeviceKeyLogin:
 *
 *     IosDeviceKeys.shared.store = SecureEnclaveDeviceKeyStore()
 *
 * The `SecureEnclaveDeviceKeyStore.swift` sample is in docs/platform.md, section "Signing in with face / fingerprint / device passcode".
 */
object IosDeviceKeys {
    @kotlin.concurrent.Volatile
    var store: DeviceKeyStore? = null
}

actual fun deviceKeyStore(): DeviceKeyStore? = IosDeviceKeys.store
