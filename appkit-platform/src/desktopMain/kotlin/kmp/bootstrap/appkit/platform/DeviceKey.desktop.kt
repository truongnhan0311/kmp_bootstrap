package kmp.bootstrap.appkit.platform

/** Desktop has no common security chip: device-key sign-in is unsupported (use the password). */
actual fun deviceKeyStore(): DeviceKeyStore? = null
