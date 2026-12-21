package kmp.bootstrap.appkit.iot

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * RUNNABLE EXAMPLES for appkit-iot. Blocks between `// region` and `// endregion` are copied verbatim into docs/iot.md by `tools/sync-snippets.mjs`.
 */
class IotExamples {
    @Test fun deviceRequest() = runBlocking {
        val seckey = "s3cr3t-key-0001"
        val body = """{"dps":{"103":3}}"""
        // region: iot-sign
        // devid + seckey come from activation; keep them in AppStorage.secrets, NEVER in prefs.
        val signer = DeviceSigner(seckey)
        val headers = signer.headers("dev123", "PUT", "/v1/devices/dev123/info", body.encodeToByteArray())
        // → X-Devid, X-Time, X-Sign: add to the request (path without the query string)
        val mqttPassword = MqttDeviceAuth.password(seckey, "dev123")   // MQTT username is the devid; make a new one for every connect
        // endregion
        assertEquals(setOf("X-Devid", "X-Time", "X-Sign"), headers.keys); assertTrue(mqttPassword.contains(':'))
    }

    @Test fun envelopes() {
        val received = """{"header":{"v":1,"id":"m1","from":"api","to":"dev123","type":"video.start","ts":1763280000000},"msg":{}}"""
        // region: iot-envelope
        val dedupe = DuplicateFilter()                                  // QoS 1 may deliver a message twice
        when (val r = EnvelopeCodec.decode(received)) {                 // never throws on unknown data
            is EnvelopeResult.Ok -> if (dedupe.firstSeen(r.envelope.header.id)) handle(r.envelope)
            is EnvelopeResult.Invalid -> println("drop: ${r.reason}")  // English reason, for logs
        }
        val reply = Envelope.of(type = "dp.report", from = "dev123", to = "api", msg = buildJsonObject { put("ok", true) })
        val text = EnvelopeCodec.encode(reply)                          // send over MQTT / DataChannel
        // endregion
        assertEquals(1, handled); assertTrue(text.startsWith("{\"header\":{\"v\":1,"))
    }

    private var handled = 0
    private fun handle(e: Envelope) { handled++; assertEquals("video.start", e.header.type) }

    @Test fun pairing() {
        // region: iot-pairing
        val shown = PairingCode.Default.format("K7Q2M9XA")               // "K7Q2 M9XA" to show large on screen
        val typed = PairingCode.Default.normalize(" k7q2-m9xa ")        // "K7Q2M9XA"; null if malformed → tell the user at once, skip the server
        // endregion
        assertEquals("K7Q2 M9XA", shown); assertEquals("K7Q2M9XA", typed)
    }

    @Test fun dataPoints() {
        val report = buildJsonObject { put("101", true); put("103", 3); put("999", 1) }
        // region: iot-dps
        val schema = DpSchema(listOf(                                   // the DP list belongs to the app
            DpSpec("101", "torch", DpType.Bool),
            DpSpec("103", "max_viewers", DpType.Integer(1, 10)),
            DpSpec("104", "battery", DpType.Integer(0, 100), writable = false),
        ))
        val state = schema.validate(report)                             // reports: unknown DPs are ignored, wrong types are errors
        val command = schema.command("torch" to true, "max_viewers" to 3)   // commands: type, range and read-only checks → {"101":true,"103":3}
        // endregion
        assertIs<DpResult.Ok>(state); assertEquals(buildJsonObject { put("101", true); put("103", 3) }, command)
    }
}
