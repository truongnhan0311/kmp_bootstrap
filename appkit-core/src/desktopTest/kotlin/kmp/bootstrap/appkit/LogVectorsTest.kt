package kmp.bootstrap.appkit

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Test vectors of the log line format (docs/log-vectors.json): the app's Go server copies this file and must match byte for byte.
 * Expected lines were produced by an independent reference implementation (not by this Kotlin code).
 */
class LogVectorsTest {
    private val cases = Json.parseToJsonElement(File("../docs/log-vectors.json").readText()).jsonObject["cases"]!!.jsonArray

    private fun scalar(e: JsonElement): Any? = when {
        e is JsonNull -> null
        e is JsonPrimitive && e.isString -> e.content
        e is JsonPrimitive && e.booleanOrNull != null -> e.booleanOrNull
        e is JsonPrimitive && (e.content.contains('.') || e.content.contains('e', true)) -> e.content.toDouble()
        else -> e.jsonPrimitive.long
    }
    private fun pairs(e: JsonElement?) = (e as JsonArray).map { val p = it.jsonArray; p[0].jsonPrimitive.content to scalar(p[1]) }

    @Test fun everyVectorEncodesByteForByte() {
        assertTrue(cases.size >= 8)
        for (c in cases) {
            val o = c.jsonObject; val e = o["event"] as JsonObject
            val event = LogEvent(
                e["ts_ms"]!!.jsonPrimitive.long, LogLevel.entries.first { it.wire == e["level"]!!.jsonPrimitive.content },
                e["src"]!!.jsonPrimitive.content, e["comp"]!!.jsonPrimitive.content, e["msg"]!!.jsonPrimitive.content,
                pairs(e["context"]), pairs(e["fields"]), (e["err"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
            )
            assertEquals(o["line"]!!.jsonPrimitive.content, LogLine.encode(event), o["name"]!!.jsonPrimitive.content)
            Json.parseToJsonElement(LogLine.encode(event))   // and it is valid JSON
        }
    }
}
