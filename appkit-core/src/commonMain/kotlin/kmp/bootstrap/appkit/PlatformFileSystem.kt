package kmp.bootstrap.appkit

import okio.FileSystem

/**
 * Hệ thống file của máy (okio `FileSystem.SYSTEM`). okio chỉ khai báo `SYSTEM` cho từng nền, không ở phần chung, nên mã
 * `commonMain` dùng biến này: dựng kit thành thư viện (biên dịch metadata của commonMain) mới qua được.
 */
expect val platformFileSystem: FileSystem
