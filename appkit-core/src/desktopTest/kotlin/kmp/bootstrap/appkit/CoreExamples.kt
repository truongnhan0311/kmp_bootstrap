package kmp.bootstrap.appkit

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

/**
 * RUNNABLE EXAMPLES for appkit-core. Blocks between `// region` and `// endregion` are copied verbatim into docs/core.md by
 * `tools/sync-snippets.mjs`, so the docs never drift from code that compiles and runs.
 */
@Serializable data class UiSettings(val theme: String, val fontSize: Int)

class CoreExamples {
    @Test fun language() {
        // region: core-language
        Language.current = "vi"                              // set by the app; without it the system language is used, else "en"
        val vi = Language.text(Msg.NetworkUnreachable)       // the Vietnamese text: "Không kết nối được máy chủ. …"
        Language.register("fr", mapOf(Msg.Timeout to "Délai dépassé"))   // add a language / override one message
        Language.current = "fr"
        val fr = Language.text(Msg.Timeout)                  // "Délai dépassé"
        val fallback = Language.text(Msg.NotFound)           // fr lacks this message → English
        // endregion
        assertEquals("Délai dépassé", fr); assertEquals("Not found.", fallback); assertEquals(true, vi.startsWith("Không")); Language.reset()
    }

    @Test fun storage() {
        System.setProperty("appkit.storage.dir", Files.createTempDirectory("ex").toString())
        // region: core-storage
        val storage = AppStorage("my-app")                   // Android: call AppKitAndroid.init(context) once before
        storage.prefs.putBool("dark", true)                  // plain preferences (theme, language…)
        storage.prefs.putInt("launches", 3)
        storage.prefs.putJson("settings", UiSettings.serializer(), UiSettings("dark", 14))
        val settings = storage.prefs.getJson("settings", UiSettings.serializer())   // null if missing or the stored data is corrupt
        storage.tokens.save(access = "jwt", refresh = "refresh")                  // tokens live in the device's encrypted store (Keystore/Keychain)
        // endregion
        assertEquals(UiSettings("dark", 14), settings); assertEquals("jwt", AppStorage("my-app").tokens.access()); System.clearProperty("appkit.storage.dir")
    }

    @Test fun crypto() = runBlocking {
        // region: core-crypto
        val box = AppCrypto.encryptText("secret content", password = "password")    // base64 string, safe to store/send
        val text = AppCrypto.decryptText(box, password = "password")                  // wrong password or tampered → throws CryptoError
        val key = AppCrypto.generateKey()                                            // or use a raw 32-byte key
        val bytes = AppCrypto.decrypt(AppCrypto.encrypt("abc".encodeToByteArray(), key), key)
        // endregion
        assertEquals("secret content", text); assertEquals("abc", bytes.decodeToString())
    }

    @Test fun qr() {
        // region: core-qr
        val qr = QrCode.encode("https://app.example.com/i/7FhQ2kLm")   // smallest version that fits; spare room raises error correction
        val dark = qr[0, 0]                                             // qr.size × qr.size matrix, true = dark module (no border)
        val svg = qr.toSvg(border = 4)                                  // write to a file, send to the web… (in Compose: appkit-ui QrImage)
        // endregion
        assertEquals(true, dark); assertEquals(true, svg.startsWith("<svg"))
    }

    @Test fun logExport() = runBlocking {
        val logText = "2026-11-16T10:00:00Z I/auth: login ok for an@example.com\n2026-11-16T10:00:01Z E/mqtt: broker silent"
        val since = 0L
        // region: core-log-export
        // logText = RotatingFileSink.readAll(); since/maxBytes come from the server request
        val bundle = LogExport.bundle(logText, LogExport.Options(minLevel = LogLevel.Info, sinceMillis = since, maxBytes = 5 * 1024 * 1024))
        // bundle.gzip: compressed NDJSON with emails / IPs masked (keeps /24); bundle.sha256, bundle.lines, bundle.truncated (old lines dropped if too big)
        val small = Gzip.compress("any data at all".encodeToByteArray())          // standard gzip, gunzip on the server
        // endregion
        assertEquals(2, bundle.lines); assertEquals(0x1f, small[0].toInt())
    }

    @Test fun hmac() = runBlocking {
        // region: core-hmac
        val sig = Hex.encode(AppCrypto.hmacSha256("shared key".encodeToByteArray(), "GET\n/v1/me".encodeToByteArray()))   // lowercase hex like the Go server
        val ok = AppCrypto.constantTimeEquals(Hex.decode(sig), AppCrypto.hmacSha256("shared key".encodeToByteArray(), "GET\n/v1/me".encodeToByteArray()))
        val code = AppCrypto.randomString(8, "ABCDEFGHJKLMNPQRSTUVWXYZ23456789")     // readable code, no 0/O/1/I
        // endregion
        assertEquals(64, sig.length); assertEquals(true, ok); assertEquals(8, code.length)
    }

    @Test fun ttlCache() = runBlocking {
        // region: core-ttlcache
        val profiles = TtlCache<String, String>(ttl = 1.hours)
        var loads = 0
        val a = profiles.getOrLoad("user-1") { loads++; "Ann" }      // runs the loader
        val b = profiles.getOrLoad("user-1") { loads++; "not run" }    // still fresh → not called again
        profiles.remove("user-1")                                     // remove by hand; clear() removes all
        // endregion
        assertEquals(1, loads); assertEquals("Ann", a); assertEquals("Ann", b)
    }

    @Test fun logAndRedaction() = runBlocking {
        val dir = okio.fakefilesystem.FakeFileSystem()
        // region: core-log
        val file = RotatingFileSink(platformLogDir("my-app"), maxBytes = 1_000_000, keepFiles = 5)   // rotating, keeps 15 days
        AppLog.install(ConsoleSink(), file)
        AppLog.setContext("plat" to "android", "ver" to "1.2.0")       // fields shared by every line (once at startup)
        AppLog.putContext("mode", "viewer")                            // change one shared field when app state changes
        AppLog.i("auth", "signed in", "uid" to 42)                     // FIXED English message, variables go into fields
        AppLog.w("sync", "slow response", "dur_ms" to 5200)
        // file: {"ts":"…Z","level":"info","src":"app","comp":"auth","msg":"signed in","plat":"android","ver":"1.2.0","mode":"viewer","uid":42}
        val safe = Redactor.redact("password=hunter2 token=eyJhbGciOiJIUzI1NiJ9.payload.SIGNATURE12345")
        // → password=[redacted] token=[redacted…yload.SIGNATURE12345]   (passwords fully hidden, tokens keep the last 20 chars for lookup)
        // endregion
        assertEquals("password=[redacted] token=[redacted…yload.SIGNATURE12345]", safe); AppLog.install(); AppLog.setContext(); dir.checkNoOpenFiles()
    }

    @Test fun timers() = runBlocking {
        val seen = mutableListOf<String>()
        // region: core-timers
        val timers = AppTimers()
        timers.after(50.milliseconds) { seen += "once" }                             // runs once after 50 ms
        val poll = timers.every(40.milliseconds, immediately = true) { seen += "tick" } // repeats, never overlapping
        val search = Debouncer(timers.scope, 60.milliseconds)
        search.submit { seen += "a" }; search.submit { seen += "ab" }                // only the last one runs, after 60 ms of quiet
        kotlinx.coroutines.delay(200)
        poll.cancel(); timers.cancelAll()
        // endregion
        assertEquals(true, "once" in seen && "ab" in seen && "a" !in seen && seen.count { it == "tick" } >= 2)
    }

    @Test fun eventBatcher() = runBlocking {
        val server = mutableListOf<List<String>>()
        var online = false
        // region: core-event-batcher
        val events = EventBatcher<String>(maxBatch = 50, maxQueued = 500) { batch ->
            if (!online) return@EventBatcher false        // false (or a throw) = keep the batch, retry later
            server += batch; true                          // real app: POST the batch, true on 2xx
        }
        events.add("app_open"); events.add("view_start")   // non-blocking, call from anywhere
        events.flush()                                     // offline: 2 events still pending
        online = true
        events.flush()                                     // sends [app_open, view_start]
        // App: val job = events.start(scope, 60.seconds)  // sends every 60 s and as soon as a batch is full; call flush() when backgrounded
        // endregion
        assertEquals(listOf(listOf("app_open", "view_start")), server); assertEquals(0, events.pending)
    }
}
