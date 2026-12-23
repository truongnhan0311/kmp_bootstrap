package kmp.bootstrap.appkit

import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSLog
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

/**
 * NEVER pass Kotlin arguments to NSLog (a variadic function): on real iPhones (arm64) Kotlin/Native passes them wrongly,
 * NSLog reads garbage pointers and the app crashes (EXC_BAD_ACCESS in _NSDescriptionWithStringProxyFunc) at the first log line.
 * Build the whole sentence first, double every '%' so it is no longer a format directive, then call NSLog without arguments.
 */
actual fun platformConsole(level: LogLevel, tag: String, message: String) { NSLog(formatSafe(consoleLine(level, tag, message))) }

actual fun platformLogDir(appName: String): Path {
    val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String
    return "$caches/logs/$appName".toPath()
}
