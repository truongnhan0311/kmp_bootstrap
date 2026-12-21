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

/** Mã máy cụ thể ("iPhone15,2"; simulator: "arm64"). `UIDevice.model` chỉ trả "iPhone", không biết máy nào. */
@OptIn(ExperimentalForeignApi::class)
private fun machine(): String? = memScoped {
    val u = alloc<utsname>()
    if (uname(u.ptr) != 0) null else u.machine.toKString().takeIf { it.isNotBlank() }
}

/**
 * Firebase Messaging cho iOS chỉ có bản Swift, Kotlin/Native không gọi trực tiếp được: `AppDelegate.swift` ghi token vào
 * `PushTokens.shared.set(...)` (xem docs/push.md). Ở đây chỉ đọc lại giá trị đó.
 */
actual fun platformPushTokenSource() = PushTokenSource { PushTokens.token.value }
