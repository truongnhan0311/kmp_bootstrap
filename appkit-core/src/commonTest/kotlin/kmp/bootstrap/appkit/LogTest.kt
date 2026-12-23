package kmp.bootstrap.appkit

import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LogTest {
    private val dir = "/logs".toPath()

    @Test fun passwordsAndTokensNeverReachTheFile() = runTest {
        val fs = FakeFileSystem()
        val sink = RotatingFileSink(dir, fs = fs)
        sink.write(LogLevel.Info, "auth", """login {"email":"a@b.c","password":"hunter2","refresh_token":"abcDEF123"} Authorization: Bearer eyJhbGciOi.payload.sig""", null)
        sink.flush()
        val text = sink.readAll()
        assertFalse(text.contains("hunter2")); assertFalse(text.contains("abcDEF123")); assertFalse(text.contains("eyJhbGciOi"))
        assertTrue(text.contains("a@b.c")) // masks secrets only, not everything (logs are for debugging)
        assertTrue(text.contains("[redacted]"))
    }

    @Test fun fileLinesAreOneJsonObjectWithContextFieldsAndFixedKeyOrder() = runTest {
        val fs = FakeFileSystem()
        val sink = RotatingFileSink(dir, fs = fs, now = { 1764817200120 })
        AppLog.install(sink); AppLog.setContext("plat" to "android", "ver" to "1.0")
        AppLog.putContext("mode", "viewer"); AppLog.putContext("ver", "1.1"); AppLog.putContext("plat", null)
        AppLog.i("webrtc", "session ended", "sid" to "s1", "dur_s" to 310)
        AppLog.w("mqtt", "connect failed", RuntimeException("down"))
        sink.flush(); AppLog.install(); AppLog.setContext()
        assertEquals(
            """{"ts":"2025-12-04T03:00:00.120Z","level":"info","src":"app","comp":"webrtc","msg":"session ended","ver":"1.1","mode":"viewer","sid":"s1","dur_s":310}""" + "\n" +
            """{"ts":"2025-12-04T03:00:00.120Z","level":"warn","src":"app","comp":"mqtt","msg":"connect failed","ver":"1.1","mode":"viewer","err":"RuntimeException: down"}""" + "\n",
            sink.readAll())
    }

    @Test fun oldStyleSinksStillGetReadableText() {
        val seen = mutableListOf<String>()
        AppLog.install(object : LogSink { override fun write(level: LogLevel, tag: String, message: String, error: Throwable?) { seen += "$tag|$message" } })
        AppLog.i("auth", "login", "uid" to 7, "token" to "x".repeat(45))
        AppLog.install()
        assertEquals(listOf("auth|login uid=7 token=[redacted…${"x".repeat(20)}]"), seen)
    }

    @Test fun longTokensKeepTwentyTrailingCharsForTracingButPasswordsNeverDo() {
        val token = "eyJhbGciOiJIUzI1NiJ9.payload.SIGNATURE12345"   // 43 characters
        val out = Redactor.redact("""refresh_token=$token password=hunter2-correct-horse Authorization: Bearer $token""")
        assertTrue(out.contains("[redacted…yload.SIGNATURE12345]"), out)
        assertFalse(out.contains("I1NiJ9."), "only the last 20 characters, no more")
        assertFalse(out.contains("horse") || out.contains("hunter"), "passwords fully masked, no tail left")
        assertTrue(out.contains("password=[redacted]"))
    }

    @Test fun secretsUnderFortyCharsAreFullyHiddenSoAtLeastTwentyStayHidden() {
        val out = Redactor.redact("""{"token":"abcdefgh","refresh_token":"abc1234567890123456789012345678901234ZZ"}""")  // 8 and 39 characters
        assertFalse(out.contains("defgh") || out.contains("ZZ\""), out)
        assertEquals("""{"token":"[redacted]","refresh_token":"[redacted]"}""", out)
        val forty = "0123456789012345678901234567890123456789"
        assertEquals("[redacted…${forty.takeLast(20)}]", Redactor.mask(forty))
    }

    @Test fun rotatesWhenTooBigAndKeepsOnlyTheConfiguredNumberOfFiles() = runTest {
        val fs = FakeFileSystem()
        val sink = RotatingFileSink(dir, maxBytes = 200, keepFiles = 3, maxAgeMillis = null, fs = fs)
        repeat(60) { sink.write(LogLevel.Info, "t", "line no $it ${"x".repeat(30)}", null) }
        sink.flush()
        val files = fs.list(dir).map { it.name }.sorted()
        assertEquals(listOf("app.log", "app.log.1", "app.log.2", "app.log.3"), files, "only 3 old files + the current one are kept")
        assertTrue(fs.metadata(dir / "app.log").size!! < 400)
        assertTrue(sink.readAll().contains("line no 59"), "the newest line is still there")
        assertFalse(sink.readAll().contains("line no 0 "), "the oldest line was deleted by rotation")
    }

    @Test fun oldRotatedFilesAreDeletedByAge() = runTest {
        val day = 24L * 3600 * 1000
        var now = 1_000_000_000_000L
        val clock = object : kotlinx.datetime.Clock { override fun now() = kotlinx.datetime.Instant.fromEpochMilliseconds(now) }
        val fs = FakeFileSystem(clock)
        val sink = RotatingFileSink(dir, maxBytes = 100, keepFiles = 3, maxAgeMillis = 15 * day, fs = fs, now = { now })
        repeat(10) { sink.write(LogLevel.Info, "t", "x".repeat(50), null) }
        sink.flush()
        assertTrue(fs.exists(dir / "app.log.1"))
        now += 16 * day          // rotated files older than 15 days
        sink.write(LogLevel.Info, "t", "new", null); sink.flush()
        assertTrue(fs.list(dir).none { it.name.startsWith("app.log.") && fs.metadata(it).lastModifiedAtMillis!! < now - 15 * day }, "no file older than 15 days is left")
    }

    @Test fun aBrokenSinkNeverBreaksTheApp() {
        AppLog.install(object : LogSink { override fun write(level: LogLevel, tag: String, message: String, error: Throwable?) = error("broken") })
        AppLog.i("x", "still runs") // does not throw
        AppLog.install()
    }

    @Test fun minLevelFilters() {
        val seen = mutableListOf<String>()
        AppLog.install(object : LogSink { override fun write(level: LogLevel, tag: String, message: String, error: Throwable?) { seen += message } })
        AppLog.minLevel = LogLevel.Warn
        AppLog.d("t", "d"); AppLog.w("t", "w")
        AppLog.minLevel = LogLevel.Debug; AppLog.install()
        assertEquals(listOf("w"), seen)
    }

    // iOS logs to the console through NSLog(format string): a stray '%' in a URL/message makes NSLog read a missing argument and crash.
    @Test fun consoleLineIsSafeAsAFormatString() {
        val line = consoleLine(LogLevel.Debug, "http", "GET /a%20b?x=%@&p=100% -> 200")
        assertEquals("D/http: GET /a%20b?x=%@&p=100% -> 200", line)
        val safe = formatSafe(line)
        assertEquals("D/http: GET /a%%20b?x=%%@&p=100%% -> 200", safe)
        // Every '%' comes in pairs: no format directive is left.
        assertEquals(0, Regex("%%").replace(safe, "").count { it == '%' })
    }
}
