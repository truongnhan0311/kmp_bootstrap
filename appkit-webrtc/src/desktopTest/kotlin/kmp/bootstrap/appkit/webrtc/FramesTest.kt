package kmp.bootstrap.appkit.webrtc

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class FramesTest {
    @Test fun fitSizeKeepsAspectEvenAndNeverUpscales() {
        assertEquals(1280 to 720, fitSize(1920, 1080, 1280))
        assertEquals(640 to 480, fitSize(640, 480, 1280), "no upscale")
        assertEquals(480 to 640, fitSize(960, 1280, 640), "portrait")
        assertEquals(64 to 48, fitSize(640, 480, 64))
        assertEquals(100 to 2, fitSize(1001, 3, 100), "never below 2, always even")
        val (w, h) = fitSize(1279, 721, 1000)
        assertEquals(0, w % 2); assertEquals(0, h % 2)
        assertFailsWith<IllegalArgumentException> { fitSize(0, 10, 10) }
    }

    @Test fun scaleLumaAveragesBoxesAndHonoursStride() {
        // 4×2 with stride 6 (2 padding bytes that must be ignored, set to 255).
        val src = byteArrayOf(10, 20, 30, 40, -1, -1, 50, 60, 70, (200).toByte(), -1, -1)
        val out = scaleLuma(src, 4, 2, 6, 2, 1)
        assertEquals(listOf((10 + 20 + 50 + 60) / 4, (30 + 40 + 70 + 200) / 4), out.map { it.toInt() and 0xff })
        assertContentEquals(byteArrayOf(10, 20, 30, 40), scaleLuma(src, 4, 1, 6, 4, 1), "same size = copy without padding")
    }

    @Test fun i420ToNv21InterleavesVThenU() {
        val y = ByteArray(4 * 2 + 2) { it.toByte() }   // 4×2, stride 5
        val u = byteArrayOf(100, 101, 0)                // 2×1, stride 3
        val v = byteArrayOf(-56, -55)                   // 200, 201; stride 2
        val out = i420ToNv21(4, 2, y, 5, u, 3, v, 2)
        assertContentEquals(byteArrayOf(0, 1, 2, 3, 5, 6, 7, 8, -56, 100, -55, 101), out)
        assertFailsWith<IllegalArgumentException> { i420ToNv21(3, 2, y, 5, u, 3, v, 2) }
    }

    @Test fun pacerTakesOneFramePerInterval() {
        val p = FramePacer(200)
        val ms = 1_000_000L
        val taken = (0 until 30).map { i -> p.take(i * 33 * ms) }   // 30 fps for ~1 s
        assertEquals(5, taken.count { it }, "≈5 frames/s")
        assertTrue(taken[0])
        assertTrue(p.take(10_000 * ms)); assertFalse(p.take(10_100 * ms))
        p.reset(); assertTrue(p.take(10_100 * ms))
        val q = FramePacer(66)   // 15 of 30 fps: every other frame even with jitter
        assertEquals(15, (0 until 30).count { i -> q.take(i * 33_333_333L + (if (i % 3 == 0) 1_000_000L else 0L)) })
    }

    @Test fun mediaExtrasDefaultToNothing() = runTest {
        val peer = object : RtcPeer {
            override val events = kotlinx.coroutines.flow.emptyFlow<PeerEvent>()
            override suspend fun createOffer(iceRestart: Boolean) = error("unused")
            override suspend fun createAnswer() = error("unused")
            override suspend fun setLocalDescription(description: SessionDescription) = Unit
            override suspend fun setRemoteDescription(description: SessionDescription) = Unit
            override suspend fun addIceCandidate(candidate: IceCandidate) = Unit
            override fun close() = Unit
        }
        assertNull(peer.snapshotJpeg())
        assertNull(peer.stats())
        assertFalse(peer.startRecording("/tmp/x.mp4", 1000) { error("never called") })
        peer.setLumaTap(64, 48, 200) { error("never called") }
    }

    @Test fun decodeJpegAcceptsOnlyJpegBase64() {
        // FF D8 FF E0 = JPEG file start; base64 written by hand so the function under test is not used to build it.
        assertContentEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()), decodeJpeg("/9j/4A=="))
        assertNull(decodeJpeg(null))
        assertNull(decodeJpeg(""))
        assertNull(decodeJpeg("not base64!"))
        assertNull(decodeJpeg("iVBORw=="))     // PNG, not JPEG
        assertNull(decodeJpeg("/9g="))         // only 2 bytes
    }

    @Test fun decodeLumaNeedsExactSize() {
        // "AAEC/w==" = 00 01 02 FF (written by hand).
        assertContentEquals(byteArrayOf(0, 1, 2, -1), decodeLuma("AAEC/w==", 2, 2))
        assertNull(decodeLuma("AAEC/w==", 3, 2))   // missing bytes
        assertNull(decodeLuma("AAEC/w==", 1, 2))   // extra bytes
        assertNull(decodeLuma("AAEC/w==", 0, 4))
        assertNull(decodeLuma("AAEC/w==", -2, -2))  // product = 4 but negative sides
        assertNull(decodeLuma("not base64!", 2, 2))
    }
}
