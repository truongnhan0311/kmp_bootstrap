package kmp.bootstrap.appkit

import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSLog
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

/**
 * KHÔNG truyền tham số Kotlin vào NSLog (hàm variadic): trên iPhone thật (arm64) Kotlin/Native truyền sai,
 * NSLog đọc con trỏ rác và app crash (EXC_BAD_ACCESS trong _NSDescriptionWithStringProxyFunc) ngay lần log đầu.
 * Ghép sẵn cả câu, nhân đôi '%' để nó không còn là chỉ thị định dạng, rồi gọi NSLog không tham số.
 */
actual fun platformConsole(level: LogLevel, tag: String, message: String) { NSLog(formatSafe(consoleLine(level, tag, message))) }

actual fun platformLogDir(appName: String): Path {
    val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String
    return "$caches/logs/$appName".toPath()
}
