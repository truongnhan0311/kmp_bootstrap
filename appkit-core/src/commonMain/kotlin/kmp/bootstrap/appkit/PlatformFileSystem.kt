package kmp.bootstrap.appkit

import okio.FileSystem

/**
 * The device file system (okio `FileSystem.SYSTEM`). okio declares `SYSTEM` per platform only, not in common code, so
 * `commonMain` code uses this value: otherwise building the kit as a library (compiling commonMain metadata) fails.
 */
expect val platformFileSystem: FileSystem
