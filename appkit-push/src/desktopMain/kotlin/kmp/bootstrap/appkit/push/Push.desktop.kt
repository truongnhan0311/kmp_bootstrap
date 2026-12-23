package kmp.bootstrap.appkit.push

actual fun platformDeviceInfo() = DeviceInfo(name = System.getProperty("user.name") ?: "desktop", model = "desktop", os = System.getProperty("os.name") ?: "", platform = "desktop")

/** Desktop has no FCM: without a token PushManager does nothing. */
actual fun platformPushTokenSource() = PushTokenSource { null }
