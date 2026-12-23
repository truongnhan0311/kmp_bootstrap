package kmp.bootstrap.appkit

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.ByteArrayInputStream
import java.util.zip.CRC32
import java.util.zip.GZIPInputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Gzip is checked with Java's GZIPInputStream (an independent decompressor that also checks the trailing CRC-32 and length). */
class GzipTest {
    private fun gunzip(b: ByteArray) = GZIPInputStream(ByteArrayInputStream(b)).readAllBytes()

    @Test fun roundTripsEverythingThroughJavasGunzip() {
        val rnd = Random(7)
        val cases = listOf(
            ByteArray(0), byteArrayOf(65), "aaa".encodeToByteArray(), ByteArray(1000) { 'x'.code.toByte() },
            ByteArray(100_000) { rnd.nextInt(256).toByte() },                                // incompressible
            ByteArray(300_000) { "abcab"[it % 5].code.toByte() },                              // repeating, short distances
            ByteArray(200_000) { i -> if (i % 40_000 < 20_000) (i % 251).toByte() else ((i - 20_000) % 251).toByte() },   // far matches
            (1..3000).joinToString("\n") { "2026-11-16T10:00:${it % 60}Z I/mqtt: connected as dev$it to 203.0.113.${it % 255}" }.encodeToByteArray(),
            "Tiếng Việt có dấu 👶 ".repeat(500).encodeToByteArray(),   // multi-byte UTF-8 on purpose
        )
        for (c in cases) assertContentEquals(c, gunzip(Gzip.compress(c)), "length ${c.size}")
        repeat(200) { val c = ByteArray(rnd.nextInt(0, 3000)) { rnd.nextInt(4).toByte() }; assertContentEquals(c, gunzip(Gzip.compress(c))) }
    }

    @Test fun everyMatchLengthAndDistanceCode() {
        // Every length 3..258 (29 length codes + extra bits) and the boundary distances of the 30 distance codes.
        val rnd = Random(11)
        for (len in 3..258) {
            val chunk = ByteArray(len) { rnd.nextInt(256).toByte() }
            val c = chunk + byteArrayOf(1, 2, 3, 4, 5) + chunk + byteArrayOf(9)
            assertContentEquals(c, gunzip(Gzip.compress(c)), "length $len")
        }
        val dists = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 12, 13, 16, 17, 24, 25, 32, 33, 48, 49, 64, 65, 96, 97, 128, 129, 192, 193, 256, 257, 384, 385, 512, 513, 768,
            769, 1024, 1025, 1536, 1537, 2048, 2049, 3072, 3073, 4096, 4097, 6144, 6145, 8192, 8193, 12288, 12289, 16384, 16385, 24576, 24577, 32768)
        for (d in dists) {
            val head = ByteArray(d) { rnd.nextInt(256).toByte() }
            val c = ByteArray(d + 8) { head[it % d] }                    // the last 8 bytes repeat exactly at distance d
            assertContentEquals(c, gunzip(Gzip.compress(c)), "distance $d")
        }
    }

    @Test fun compressesLogTextAndCrcMatchesJava() {
        val log = (1..5000).joinToString("\n") { "2026-11-16T10:${it % 60}:00Z I/webrtc: viewer ice restart $it, state=Connected" }.encodeToByteArray()
        val gz = Gzip.compress(log)
        assertTrue(gz.size * 4 < log.size, "logs must shrink at least 4× (got ${log.size} → ${gz.size})")
        val crc = CRC32().apply { update(log) }.value.toInt()
        assertEquals(crc, Gzip.crc32(log))
        assertEquals(0x1f, gz[0].toInt() and 0xff); assertEquals(0x8b, gz[1].toInt() and 0xff)
    }
}

class LogExportTest {
    private val log = listOf(
        "2026-11-16T10:00:03Z D/mqtt: ping",
        "2026-11-16T10:00:01Z I/auth: login ok for an@example.com from 203.0.113.77",
        "garbage line without format",
        "2026-11-16T10:00:02Z W/webrtc: relay 2001:db8:85a3:8d3:1319:8a2e:370:7348 slow",
        "2026-11-16T09:00:00Z E/old: before the window",
        "2026-11-16T10:00:04Z E/mqtt: disconnected: broker silent",
        """{"ts":"2026-11-16T10:00:05.250Z","level":"info","src":"app","comp":"webrtc","msg":"session ended","peer":"198.51.100.20"}""",
        """{"ts":"2026-11-16T10:00:06.000Z","level":"debug","src":"app","comp":"webrtc","msg":"stats"}""",
        """{"broken json""",
    ).joinToString("\n")
    private val since = kotlinx.datetime.Instant.parse("2026-11-16T09:30:00Z").toEpochMilliseconds()

    @Test fun filtersSortsAndScrubs() {
        val lines = LogExport.ndjson(log, LogExport.Options(minLevel = LogLevel.Info, sinceMillis = since))
        val objs = lines.map { Json.parseToJsonElement(it).jsonObject }
        assertEquals(listOf("auth", "webrtc", "mqtt", "webrtc"), objs.map { it["comp"]!!.jsonPrimitive.content }, "by time; debug, old and broken lines dropped")
        assertEquals(listOf("info", "warn", "error", "info"), objs.map { it["level"]!!.jsonPrimitive.content })
        assertEquals("2026-11-16T10:00:01.000Z", objs[0]["ts"]!!.jsonPrimitive.content, "old-format lines converted to the new format")
        assertEquals("""{"ts":"2026-11-16T10:00:01.000Z","level":"info","src":"app","comp":"auth","msg":"login ok for [email] from 203.0.113.x"}""", lines[0])
        assertEquals("""{"ts":"2026-11-16T10:00:05.250Z","level":"info","src":"app","comp":"webrtc","msg":"session ended","peer":"198.51.100.x"}""", lines[3], "JSON lines kept, only addresses masked")
        val text = lines.joinToString("\n")
        listOf("an@example.com", "203.0.113.77", "8a2e:370:7348").forEach { assertFalse(it in text, "leaked $it") }
        assertTrue("[email]" in text && "203.0.113.x" in text && "2001:db8:85a3::x" in text)
    }

    @Test fun scrubLeavesNonAddressesAlone() {
        assertEquals("version 1.2.3.400 build", LogExport.scrub("version 1.2.3.400 build"), "numbers > 255 are not IPs")
        assertEquals("10.0.0.x:3478", LogExport.scrub("10.0.0.2:3478"))
    }

    @Test fun bundleIsGzipOfNdjsonAndKeepsNewestWhenTooLarge() = runTest {
        val all = LogExport.bundle(log, LogExport.Options(minLevel = LogLevel.Debug))
        val text = GZIPInputStream(ByteArrayInputStream(all.gzip)).readAllBytes().decodeToString()
        assertEquals(7, all.lines); assertEquals(7, text.lines().filter { it.isNotEmpty() }.size); assertFalse(all.truncated)
        assertEquals(Hex.encode(java.security.MessageDigest.getInstance("SHA-256").digest(all.gzip)), all.sha256, "sha256 of exactly the uploaded file")
        val lastTwo = text.lines().filter { it.isNotEmpty() }.takeLast(2).sumOf { it.encodeToByteArray().size + 1 }
        val small = LogExport.bundle(log, LogExport.Options(minLevel = LogLevel.Debug, maxBytes = lastTwo))
        assertTrue(small.truncated); assertEquals(2, small.lines)
        val kept = GZIPInputStream(ByteArrayInputStream(small.gzip)).readAllBytes().decodeToString()
        assertTrue("session ended" in kept && "stats" in kept && "disconnected" !in kept, "keeps the 2 NEWEST lines")
        val none = LogExport.bundle("", LogExport.Options())
        assertEquals(0, none.lines)
    }
}
