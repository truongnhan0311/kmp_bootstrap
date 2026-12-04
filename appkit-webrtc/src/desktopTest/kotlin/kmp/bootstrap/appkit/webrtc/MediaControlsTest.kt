package kmp.bootstrap.appkit.webrtc

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MediaControlsTest {
    @Test
    fun rotationIsClampedToQuarterTurns() {
        assertEquals(listOf(0, 90, 180, 270, 0, 270, 90, 0),
            listOf(0, 90, 180, 270, 360, -90, 100, 45).map(::normalizeRotation))
    }

    @Test
    fun aPeerWithoutControlsStillWorks() {
        val p = object : RtcPeer {
            override val events = kotlinx.coroutines.flow.emptyFlow<PeerEvent>()
            override suspend fun createOffer(iceRestart: Boolean) = error("unused")
            override suspend fun createAnswer() = error("unused")
            override suspend fun setLocalDescription(description: SessionDescription) = Unit
            override suspend fun setRemoteDescription(description: SessionDescription) = Unit
            override suspend fun addIceCandidate(candidate: IceCandidate) = Unit
            override fun close() = Unit
        }
        assertFalse(p.send("x"))
        assertEquals(1f, p.setZoom(3f))
        p.setRotation(90); p.setTalk(true); p.setPlayback(true); p.setVideoQuality(640, 480, 15)
    }
}
