package kmp.bootstrap.appkit.iot

import kotlinx.datetime.Clock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/*
 * Tuya-style message envelope for control channels (MQTT, DataChannel): a fixed `header` for routing and de-duplication,
 * and a free-form JSON `msg` per `type`. Field names match the Go server exactly (`sessionid`, `trace_id`, `security_level`);
 * null fields are omitted, like Go's `omitempty`.
 *
 *   {"header":{"v":1,"id":"m1","from":"api","to":"dev123","sessionid":"s1","type":"offer","ts":1763280000000},"msg":{...}}
 */
@Serializable
data class EnvelopeHeader(
    val v: Int = 1,
    val id: String? = null,
    val from: String,
    val to: String,
    @SerialName("sessionid") val sessionId: String? = null,
    val type: String,
    @SerialName("trace_id") val traceId: String? = null,
    /** Unix milliseconds when sent. */
    val ts: Long,
    @SerialName("security_level") val securityLevel: Int? = null,
)

@Serializable
data class Envelope(val header: EnvelopeHeader, val msg: JsonObject = JsonObject(emptyMap())) {
    companion object {
        /** Creates a new message with `ts` = now. */
        fun of(type: String, from: String, to: String, msg: JsonObject = JsonObject(emptyMap()), id: String? = null, sessionId: String? = null, traceId: String? = null) =
            Envelope(EnvelopeHeader(id = id, from = from, to = to, sessionId = sessionId, type = type, traceId = traceId, ts = Clock.System.now().toEpochMilliseconds()), msg)
    }
}

/** The result of reading a message: [Ok] or [Invalid] with a reason (English, for logs). Never throws on unknown data. */
sealed interface EnvelopeResult {
    data class Ok(val envelope: Envelope) : EnvelopeResult
    data class Invalid(val reason: String) : EnvelopeResult
}

object EnvelopeCodec {
    /** Messages longer than this are rejected before parsing (protection against huge payloads). */
    const val MAX_BYTES = 64 * 1024

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

    fun encode(envelope: Envelope): String = json.encodeToString(Envelope.serializer(), envelope)

    /** Reads and checks: supported version, non-empty `from`/`to`/`type`, positive `ts`, size ≤ [maxBytes]. */
    fun decode(text: String, supportedVersions: Set<Int> = setOf(1), maxBytes: Int = MAX_BYTES): EnvelopeResult {
        if (text.length > maxBytes) return EnvelopeResult.Invalid("message larger than $maxBytes bytes")
        val e = try { json.decodeFromString(Envelope.serializer(), text) } catch (ex: Exception) {
            return EnvelopeResult.Invalid("not an envelope: ${ex::class.simpleName}")
        }
        val h = e.header
        return when {
            h.v !in supportedVersions -> EnvelopeResult.Invalid("unsupported version ${h.v}")
            h.from.isBlank() || h.to.isBlank() -> EnvelopeResult.Invalid("missing from/to")
            h.type.isBlank() -> EnvelopeResult.Invalid("missing type")
            h.ts <= 0 -> EnvelopeResult.Invalid("missing ts")
            else -> EnvelopeResult.Ok(e)
        }
    }
}

/**
 * Drops duplicate messages (MQTT QoS 1 may deliver one twice): [firstSeen] returns `true` the first time an `id` is seen,
 * `false` if it was seen within [ttl]. Keeps at most [capacity] ids, forgetting the oldest when full. Messages without an id are always `true`.
 */
class DuplicateFilter(
    private val capacity: Int = 1024,
    private val ttl: Duration = 10.minutes,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val seen = LinkedHashMap<String, Long>()

    fun firstSeen(id: String?): Boolean {
        if (id.isNullOrEmpty()) return true
        val now = nowMillis()
        val cutoff = now - ttl.inWholeMilliseconds
        val it = seen.entries.iterator()
        while (it.hasNext()) { if (it.next().value < cutoff) it.remove() else break }   // insertion order = time order
        if (seen.containsKey(id)) return false
        seen[id] = now
        if (seen.size > capacity) seen.remove(seen.keys.first())
        return true
    }
}
