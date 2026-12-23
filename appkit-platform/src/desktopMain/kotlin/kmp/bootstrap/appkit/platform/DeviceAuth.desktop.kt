package kmp.bootstrap.appkit.platform

/** Desktop has no common biometric lock: always NotAvailable (AppLock falls back to the password). */
actual fun deviceAuth(): DeviceAuth = object : DeviceAuth {
    override fun available() = DeviceAuthKind.None
    override suspend fun authenticate(reason: String) = DeviceAuthResult.NotAvailable
}
