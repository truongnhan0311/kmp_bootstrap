package kmp.bootstrap.appkit.webrtc

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * One entry of a `getStats()` report (W3C webrtc-stats). Every platform converts its report into this form
 * (Android `RTCStatsReport`, iOS `RTCStatisticsReport` via JSON, webrtc-java) to share [StatsMeter].
 * [values]: numbers (Number), strings, booleans.
 */
data class StatEntry(val id: String, val type: String, val timestampMs: Double, val values: Map<String, Any?>) {
    fun num(k: String): Number? = values[k] as? Number
    fun str(k: String): String? = values[k] as? String
}

/**
 * Sent video stats (camera side). [limitation]: why the encoder is lowering quality: `none`, `cpu`, `bandwidth`, `other`
 * (empty if the platform does not report it).
 */
data class SendStats(val width: Int, val height: Int, val fps: Double, val kbps: Int, val framesSent: Long, val limitation: String)

/**
 * Turns successive getStats reports of ONE peer into [PeerStats]. Keeps the previous byte counts to compute bitrates, so one object
 * per peer; the first read has `kbps = 0`.
 */
class StatsMeter {
    private var inBytes = -1L
    private var inAt = 0.0
    private var outBytes = -1L
    private var outAt = 0.0

    fun read(entries: List<StatEntry>): PeerStats? {
        val byId = entries.associateBy { it.id }
        fun StatEntry.isVideo() = (str("kind") ?: str("mediaType")) == "video"
        val inbound = entries.firstOrNull { it.type == "inbound-rtp" && it.isVideo() }
        val outbound = entries.filter { it.type == "outbound-rtp" && it.isVideo() }.maxByOrNull { it.num("bytesSent")?.toLong() ?: 0L }
        if (inbound == null && outbound == null) return null

        val pair = entries.firstOrNull { it.type == "transport" }?.str("selectedCandidatePairId")?.let(byId::get)
            ?: entries.firstOrNull { it.type == "candidate-pair" && it.values["nominated"] == true && it.str("state") == "succeeded" }
        val relay = pair != null && listOf("localCandidateId", "remoteCandidateId")
            .any { k -> pair.str(k)?.let(byId::get)?.str("candidateType") == "relay" }

        val inKbps = inbound?.let { e ->
            val bytes = e.num("bytesReceived")?.toLong() ?: 0L
            rate(bytes, e.timestampMs, inBytes, inAt).also { inBytes = bytes; inAt = e.timestampMs }
        } ?: 0
        val sent = outbound?.let { e ->
            val bytes = e.num("bytesSent")?.toLong() ?: 0L
            val kbps = rate(bytes, e.timestampMs, outBytes, outAt).also { outBytes = bytes; outAt = e.timestampMs }
            SendStats(
                width = e.num("frameWidth")?.toInt() ?: 0, height = e.num("frameHeight")?.toInt() ?: 0,
                fps = e.num("framesPerSecond")?.toDouble() ?: 0.0, kbps = kbps,
                framesSent = e.num("framesSent")?.toLong() ?: e.num("framesEncoded")?.toLong() ?: 0L,
                limitation = e.str("qualityLimitationReason") ?: "",
            )
        }
        return PeerStats(
            width = inbound?.num("frameWidth")?.toInt() ?: 0,
            height = inbound?.num("frameHeight")?.toInt() ?: 0,
            fps = inbound?.num("framesPerSecond")?.toDouble() ?: 0.0,
            kbps = inKbps,
            rttMs = pair?.num("currentRoundTripTime")?.toDouble()?.let { (it * 1000).toInt() },
            path = if (pair == null) "" else if (relay) "relay" else "direct",
            framesDecoded = inbound?.num("framesDecoded")?.toLong() ?: 0L,
            framesDropped = inbound?.num("framesDropped")?.toLong() ?: 0L,
            freezes = inbound?.num("freezeCount")?.toInt() ?: 0,
            packetsReceived = inbound?.num("packetsReceived")?.toLong() ?: 0L,
            packetsLost = inbound?.num("packetsLost")?.toLong()?.coerceAtLeast(0) ?: 0L,
            jitterMs = inbound?.num("jitter")?.toDouble()?.let { (it * 1000).toInt() },
            codec = inbound?.str("codecId")?.let(byId::get)?.str("mimeType")?.substringAfter('/') ?: "",
            sent = sent,
        )
    }

    private fun rate(bytes: Long, atMs: Double, lastBytes: Long, lastAt: Double): Int =
        if (lastBytes >= 0 && atMs > lastAt && bytes >= lastBytes) ((bytes - lastBytes) * 8 / (atMs - lastAt)).toInt() else 0

    companion object {
        /**
         * A JSON report `[{"id","type","ts" (microseconds),"values":{…}}]` (what the Swift sample sends) → [StatEntry].
         * Broken input → an empty list.
         */
        fun parseJson(json: String): List<StatEntry> = runCatching {
            Json.parseToJsonElement(json).jsonArray.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val id = (o["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                val type = (o["type"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                val ts = (o["ts"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
                val values = (o["values"] as? JsonObject)?.mapValues { (_, v) -> (v as? JsonPrimitive)?.value() } ?: emptyMap()
                StatEntry(id, type, ts / 1000, values)
            }
        }.getOrDefault(emptyList())

        private fun JsonPrimitive.value(): Any? = when {
            isString -> content
            booleanOrNull != null -> booleanOrNull
            else -> doubleOrNull
        }
    }
}

/** The longest wait for a stats report (a closing peer may never call back). */
const val STATS_WAIT_MS = 3_000L
