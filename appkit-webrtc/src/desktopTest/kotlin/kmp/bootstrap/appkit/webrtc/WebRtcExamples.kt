package kmp.bootstrap.appkit.webrtc

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * RUNNABLE EXAMPLES for appkit-webrtc (fake peer and signaling). Blocks between `// region` and `// endregion` are copied into docs/webrtc.md.
 */
class WebRtcExamples {
    @Test fun iceAndSdp() = runTest {
        val offerSdp = "v=0\r\nm=video 9 UDP/TLS/RTP/SAVPF 96 102\r\nc=IN IP4 0.0.0.0\r\na=fingerprint:sha-256 AA\r\n" +
            "a=rtpmap:96 VP8/90000\r\na=rtpmap:102 H264/90000\r\na=fmtp:102 packetization-mode=1;profile-level-id=42e01f\r\n"
        // region: webrtc-ice
        // TURN credentials from the server (TURN REST): the expiry is in the username; pass them to the library as SEPARATE fields.
        val source = IceConfigSource(fetch = {
            IceConfig.of(
                listOf(IceServer(listOf("stun:stun.example.com:3478"))),
                listOf(IceServer(listOf("turn:relay.example.com:3478?transport=udp", "turns:relay.example.com:443?transport=tcp"),
                    username = "4102444800:session-1", credential = "base64-hmac")),
            )
        })
        val ice = source.get()               // calls the server only when missing or under 1 hour left
        // endregion
        // region: webrtc-sdp
        require(Sdp.hasDtlsFingerprint(offerSdp))                                   // no DTLS → refuse
        var sdp = Sdp.preferCodec(offerSdp, "H264") { "profile-level-id=42e01f" in it }   // the phone's hardware encoder
        sdp = Sdp.limitBitrate(sdp, kbps = 1200)                                    // by plan or camera device capacity
        println(Sdp.redact(sdp))                                                    // for logs: no IPs, no ufrag/pwd
        // endregion
        assertTrue(ice.hasRelay); assertTrue("m=video 9 UDP/TLS/RTP/SAVPF 102 96" in sdp); assertTrue("b=AS:1200" in sdp)
    }

    @Test fun call() = runTest {
        val net = FakeNetwork()
        val (toCamera, toViewer) = FakeSignaling.pair()
        val viewerPeer: RtcPeer = FakePeer(net)          // in an app: a real peer built with ice.servers
        val cameraPeer: RtcPeer = FakePeer(net)
        val source = IceConfigSource(fetch = { IceConfig(emptyList()) })
        CallSession(CallRole.Callee, cameraPeer, toViewer, backgroundScope).start()
        val scope = backgroundScope
        val signaling: Signaling = toCamera              // in an app: map SignalMessage ↔ your MQTT/REST messages
        // region: webrtc-call
        val call = CallSession(
            CallRole.Caller, viewerPeer, signaling, scope,
            timeouts = CallTimeouts(answer = 10.seconds, ice = 20.seconds),     // these are the defaults
            beforeIceRestart = { source.invalidate(); source.get() },           // network changed mid-call: fetch new TURN first, then restart
        )
        call.start()
        when (val s = call.state.first { it == CallState.Connected || it is CallState.Ended }) {
            CallState.Connected -> println("connected after ${call.setupTime}")
            is CallState.Ended -> println("failed: ${s.reason.code}")         // no_answer, timeout, no_path, insecure_sdp…
            else -> Unit
        }
        call.hangup()                                                           // tells the other side, closes the peer
        // endregion
        assertEquals(CallEnd.LocalHangup, (call.state.value as CallState.Ended).reason)
    }

}
