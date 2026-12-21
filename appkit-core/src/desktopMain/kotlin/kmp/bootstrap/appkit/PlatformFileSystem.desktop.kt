package kmp.bootstrap.appkit

import okio.FileSystem

actual val platformFileSystem: FileSystem get() = FileSystem.SYSTEM
