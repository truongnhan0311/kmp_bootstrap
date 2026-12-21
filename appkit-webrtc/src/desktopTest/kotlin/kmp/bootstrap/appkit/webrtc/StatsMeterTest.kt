package kmp.bootstrap.appkit.webrtc

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StatsMeterTest {
    private fun e(id: String, type: String, ts: Double, vararg v: Pair<String, Any?>) = StatEntry(id, type, ts, v.toMap())

    private fun viewer(ts: Double, bytes: Long, lost: Long = 5) = listOf(
        e("IT01V", "inbound-rtp", ts, "kind" to "video", "bytesReceived" to bytes, "frameWidth" to 1280L, "frameHeight" to 720L,
            "framesPerSecond" to 29.0, "framesDecoded" to 900L, "framesDropped" to 3L, "freezeCount" to 1L,
            "packetsReceived" to 995L, "packetsLost" to lost, "jitter" to 0.012, "codecId" to "C1"),
        e("IT01A", "inbound-rtp", ts, "kind" to "audio", "bytesReceived" to 99_999L),
        e("C1", "codec", ts, "mimeType" to "video/H264"),
        e("T", "transport", ts, "selectedCandidatePairId" to "P2"),
        e("P1", "candidate-pair", ts, "nominated" to true, "state" to "succeeded", "currentRoundTripTime" to 0.5,
            "localCandidateId" to "L1", "remoteCandidateId" to "R1"),
        e("P2", "candidate-pair", ts, "nominated" to true, "state" to "succeeded", "currentRoundTripTime" to 0.045,
            "localCandidateId" to "L2", "remoteCandidateId" to "R2"),
        e("L2", "local-candidate", ts, "candidateType" to "host"),
        e("R2", "remote-candidate", ts, "candidateType" to "relay"),
    )

    @Test fun readsTheReceivedVideoAndTheSelectedPair() {
        val m = StatsMeter()
        val first = m.read(viewer(1_000.0, 100_000))!!
        assertEquals(0, first.kbps, "first read has no rate yet")
        val s = m.read(viewer(2_000.0, 225_000))!!
        assertEquals(1000, s.kbps, "125 kB in 1 s = 1000 kbps (video bytes only, not audio)")
        assertEquals(1280 to 720, s.width to s.height)
        assertEquals(29.0, s.fps)
        assertEquals(45, s.rttMs, "the transport's selected pair, not the first nominated one")
        assertEquals("relay", s.path)
        assertEquals("H264", s.codec)
        assertEquals(900L to 3L, s.framesDecoded to s.framesDropped)
        assertEquals(1, s.freezes)
        assertEquals(12, s.jitterMs)
        assertEquals(0.5, s.lossPct)
        assertNull(s.sent)
    }

    @Test fun readsWhatTheCameraSends() {
        val m = StatsMeter()
        fun cam(ts: Double, bytes: Long) = listOf(
            e("OT1", "outbound-rtp", ts, "kind" to "video", "bytesSent" to bytes, "frameWidth" to 640L, "frameHeight" to 480L,
                "framesPerSecond" to 15.0, "framesSent" to 450L, "qualityLimitationReason" to "cpu"),
            e("P", "candidate-pair", ts, "nominated" to true, "state" to "succeeded", "currentRoundTripTime" to 0.02,
                "localCandidateId" to "L", "remoteCandidateId" to "R"),
            e("L", "local-candidate", ts, "candidateType" to "host"), e("R", "remote-candidate", ts, "candidateType" to "srflx"),
        )
        m.read(cam(0.0, 0))
        val s = m.read(cam(500.0, 31_250))!!
        assertEquals(SendStats(640, 480, 15.0, 500, 450, "cpu"), s.sent)
        assertEquals("direct", s.path)
        assertEquals(0 to 0, s.width to s.height, "nothing received")
    }

    @Test fun nothingBeforeMediaFlows() {
        assertNull(StatsMeter().read(listOf(e("T", "transport", 0.0))))
    }

    @Test fun parsesTheSwiftJson() {
        val json = """[{"id":"IT","type":"inbound-rtp","ts":2000000,"values":{"kind":"video","frameWidth":640,"framesPerSecond":15,"bytesReceived":10}},
            {"id":"P","type":"candidate-pair","ts":2000000,"values":{"nominated":true,"state":"succeeded","currentRoundTripTime":0.03}}]"""
        val entries = StatsMeter.parseJson(json)
        assertEquals(2, entries.size)
        assertEquals(2000.0, entries[0].timestampMs, "ts is in microseconds")
        assertEquals(true, entries[1].values["nominated"])
        val s = StatsMeter().read(entries)!!
        assertEquals(640, s.width); assertEquals(15.0, s.fps); assertEquals(30, s.rttMs); assertEquals("direct", s.path)
        assertEquals(emptyList(), StatsMeter.parseJson("not json"))
    }
}
