package kmp.bootstrap.appkit.push

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import platform.UIKit.UIDevice
import platform.posix.uname
import platform.posix.utsname

actual fun platformDeviceInfo(): DeviceInfo {
    val d = UIDevice.currentDevice
    return DeviceInfo(name = d.name, model = machine() ?: d.model, os = "${d.systemName()} ${d.systemVersion}", platform = "ios")
}

/** The exact device model ("iPhone15,2"; simulator: "arm64"). `UIDevice.model` only says "iPhone", not which one. */
@OptIn(ExperimentalForeignApi::class)
private fun machine(): String? = memScoped {
    val u = alloc<utsname>()
    if (uname(u.ptr) != 0) null else u.machine.toKString().takeIf { it.isNotBlank() }
}

/**
 * Firebase Messaging for iOS is Swift-only and Kotlin/Native cannot call it directly: `AppDelegate.swift` writes the token into
 * `PushTokens.shared.set(...)` (see docs/push.md). Here we only read it back.
 */
actual fun platformPushTokenSource() = PushTokenSource { PushTokens.token.value }
