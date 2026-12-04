package kmp.bootstrap.appkit

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

/**
 * VÍ DỤ CHẠY ĐƯỢC của appkit-core. Các đoạn giữa `// region` và `// endregion` được `tools/sync-snippets.mjs` chép nguyên văn vào docs/core.md,
 * nên tài liệu không bao giờ lệch khỏi code đã biên dịch và đã chạy.
 */
@Serializable data class UiSettings(val theme: String, val fontSize: Int)

class CoreExamples {
    @Test fun language() {
        // region: core-language
        Language.current = "vi"                              // app đặt; bỏ dòng này thì theo ngôn ngữ hệ thống, không có thì "en"
        val vi = Language.text(Msg.NetworkUnreachable)       // "Không kết nối được máy chủ. …"
        Language.register("fr", mapOf(Msg.Timeout to "Délai dépassé"))   // thêm ngôn ngữ / ghi đè một câu
        Language.current = "fr"
        val fr = Language.text(Msg.Timeout)                  // "Délai dépassé"
        val fallback = Language.text(Msg.NotFound)           // fr chưa có câu này → tiếng Anh
        // endregion
        assertEquals("Délai dépassé", fr); assertEquals("Not found.", fallback); assertEquals(true, vi.startsWith("Không")); Language.reset()
    }

    @Test fun storage() {
        System.setProperty("appkit.storage.dir", Files.createTempDirectory("ex").toString())
        // region: core-storage
        val storage = AppStorage("my-app")                   // Android: gọi AppKitAndroid.init(context) một lần trước đó
        storage.prefs.putBool("dark", true)                  // lựa chọn thường (giao diện, ngôn ngữ…)
        storage.prefs.putInt("launches", 3)
        storage.prefs.putJson("settings", UiSettings.serializer(), UiSettings("dark", 14))
        val settings = storage.prefs.getJson("settings", UiSettings.serializer())   // null nếu chưa có hoặc dữ liệu cũ hỏng
        storage.tokens.save(access = "jwt", refresh = "refresh")                  // token nằm ở nơi mã hoá của máy (Keystore/Keychain)
        // endregion
        assertEquals(UiSettings("dark", 14), settings); assertEquals("jwt", AppStorage("my-app").tokens.access()); System.clearProperty("appkit.storage.dir")
    }

    @Test fun crypto() = runBlocking {
        // region: core-crypto
        val box = AppCrypto.encryptText("nội dung bí mật", password = "mật khẩu")    // chuỗi base64, lưu/gửi được
        val text = AppCrypto.decryptText(box, password = "mật khẩu")                 // sai mật khẩu hoặc bị sửa → ném CryptoError
        val key = AppCrypto.generateKey()                                            // hoặc dùng khoá 32 byte thô
        val bytes = AppCrypto.decrypt(AppCrypto.encrypt("abc".encodeToByteArray(), key), key)
        // endregion
        assertEquals("nội dung bí mật", text); assertEquals("abc", bytes.decodeToString())
    }

    @Test fun qr() {
        // region: core-qr
        val qr = QrCode.encode("https://app.example.com/i/7FhQ2kLm")   // phiên bản nhỏ nhất vừa; còn chỗ thì nâng mức sửa lỗi
        val dark = qr[0, 0]                                             // ma trận qr.size × qr.size, true = ô đen (chưa có viền)
        val svg = qr.toSvg(border = 4)                                  // ghi ra file, gửi web… (trong Compose: QrImage của appkit-ui)
        // endregion
        assertEquals(true, dark); assertEquals(true, svg.startsWith("<svg"))
    }

    @Test fun logExport() = runBlocking {
        val logText = "2026-11-16T10:00:00Z I/auth: login ok for an@example.com\n2026-11-16T10:00:01Z E/mqtt: broker silent"
        val since = 0L
        // region: core-log-export
        // logText = RotatingFileSink.readAll(); since/maxBytes lấy từ yêu cầu của máy chủ
        val bundle = LogExport.bundle(logText, LogExport.Options(minLevel = LogLevel.Info, sinceMillis = since, maxBytes = 5 * 1024 * 1024))
        // bundle.gzip: NDJSON đã nén, đã che email / IP (giữ /24); bundle.sha256, bundle.lines, bundle.truncated (bỏ dòng cũ nếu quá lớn)
        val small = Gzip.compress("bất kỳ dữ liệu nào".encodeToByteArray())       // gzip chuẩn, mở bằng gunzip ở máy chủ
        // endregion
        assertEquals(2, bundle.lines); assertEquals(0x1f, small[0].toInt())
    }

    @Test fun hmac() = runBlocking {
        // region: core-hmac
        val sig = Hex.encode(AppCrypto.hmacSha256("khoá chung".encodeToByteArray(), "GET\n/v1/me".encodeToByteArray()))   // hex chữ thường như server Go
        val ok = AppCrypto.constantTimeEquals(Hex.decode(sig), AppCrypto.hmacSha256("khoá chung".encodeToByteArray(), "GET\n/v1/me".encodeToByteArray()))
        val code = AppCrypto.randomString(8, "ABCDEFGHJKLMNPQRSTUVWXYZ23456789")     // mã dễ đọc, không có 0/O/1/I
        // endregion
        assertEquals(64, sig.length); assertEquals(true, ok); assertEquals(8, code.length)
    }

    @Test fun ttlCache() = runBlocking {
        // region: core-ttlcache
        val profiles = TtlCache<String, String>(ttl = 1.hours)
        var loads = 0
        val a = profiles.getOrLoad("user-1") { loads++; "Nhan" }     // chạy loader
        val b = profiles.getOrLoad("user-1") { loads++; "không chạy" } // còn hạn → không gọi lại
        profiles.remove("user-1")                                     // xoá tay; clear() xoá hết
        // endregion
        assertEquals(1, loads); assertEquals("Nhan", a); assertEquals("Nhan", b)
    }

    @Test fun logAndRedaction() = runBlocking {
        val dir = okio.fakefilesystem.FakeFileSystem()
        // region: core-log
        val file = RotatingFileSink(platformLogDir("my-app"), maxBytes = 1_000_000, keepFiles = 5)   // xoay vòng, giữ 15 ngày
        AppLog.install(ConsoleSink(), file)
        AppLog.setContext("plat" to "android", "ver" to "1.2.0")       // trường chung của mọi dòng (một lần lúc khởi động)
        AppLog.putContext("mode", "viewer")                            // đổi một trường chung khi trạng thái app đổi
        AppLog.i("auth", "signed in", "uid" to 42)                     // msg tiếng Anh CỐ ĐỊNH, biến để thành trường
        AppLog.w("sync", "slow response", "dur_ms" to 5200)
        // file: {"ts":"…Z","level":"info","src":"app","comp":"auth","msg":"signed in","plat":"android","ver":"1.2.0","mode":"viewer","uid":42}
        val safe = Redactor.redact("password=hunter2 token=eyJhbGciOiJIUzI1NiJ9.payload.SIGNATURE12345")
        // → password=[redacted] token=[redacted…yload.SIGNATURE12345]   (mật khẩu che hẳn, token giữ 20 ký tự cuối để tra)
        // endregion
        assertEquals("password=[redacted] token=[redacted…yload.SIGNATURE12345]", safe); AppLog.install(); AppLog.setContext(); dir.checkNoOpenFiles()
    }

    @Test fun timers() = runBlocking {
        val seen = mutableListOf<String>()
        // region: core-timers
        val timers = AppTimers()
        timers.after(50.milliseconds) { seen += "một lần" }                         // chạy một lần sau 50 ms
        val poll = timers.every(40.milliseconds, immediately = true) { seen += "lặp" } // lặp, không bao giờ chồng lên nhau
        val search = Debouncer(timers.scope, 60.milliseconds)
        search.submit { seen += "a" }; search.submit { seen += "ab" }                // chỉ lần cuối chạy, sau khi im 60 ms
        kotlinx.coroutines.delay(200)
        poll.cancel(); timers.cancelAll()
        // endregion
        assertEquals(true, "một lần" in seen && "ab" in seen && "a" !in seen && seen.count { it == "lặp" } >= 2)
    }

    @Test fun eventBatcher() = runBlocking {
        val server = mutableListOf<List<String>>()
        var online = false
        // region: core-event-batcher
        val events = EventBatcher<String>(maxBatch = 50, maxQueued = 500) { batch ->
            if (!online) return@EventBatcher false        // false (hoặc ném lỗi) = giữ lô, lần sau gửi lại
            server += batch; true                          // thật: POST lô lên server, true khi 2xx
        }
        events.add("app_open"); events.add("view_start")   // không chặn, gọi từ đâu cũng được
        events.flush()                                     // mất mạng: còn 2 sự kiện chờ
        online = true
        events.flush()                                     // gửi [app_open, view_start]
        // App: val job = events.start(scope, 60.seconds)  // tự gửi mỗi 60 giây và ngay khi đủ một lô; về nền thì gọi flush()
        // endregion
        assertEquals(listOf(listOf("app_open", "view_start")), server); assertEquals(0, events.pending)
    }
}
