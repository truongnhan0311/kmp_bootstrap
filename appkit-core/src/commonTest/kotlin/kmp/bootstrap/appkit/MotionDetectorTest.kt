package kmp.bootstrap.appkit

import kmp.bootstrap.appkit.MotionDetector.Sensitivity
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MotionDetectorTest {
    private val w = 64
    private val h = 48
    private val rnd = Random(7)

    /** A room: a textured (not flat) background + sensor noise ±[noise]; plus a bright block [box] if given. */
    private fun frame(brightness: Int = 0, noise: Int = 4, box: IntArray? = null, boxLevel: Int = 200): ByteArray =
        ByteArray(w * h) { i ->
            val x = i % w; val y = i / w
            var v = 60 + (x * 2) + (y % 8) * 5 + brightness + rnd.nextInt(-noise, noise + 1)
            if (box != null && x in box[0] until box[0] + box[2] && y in box[1] until box[1] + box[3]) v = boxLevel
            v.coerceIn(0, 255).toByte()
        }

    private fun warm(d: MotionDetector) = repeat(d.warmupFrames + 2) { assertFalse(d.feed(frame()).motion, "still room while warming up") }

    @Test fun stillRoomWithSensorNoiseIsQuiet() {
        val d = MotionDetector()
        warm(d)
        repeat(300) { assertFalse(d.feed(frame(noise = 6)).motion, "noise frame $it") }
    }

    @Test fun personWalkingAcrossIsMotion() {
        val d = MotionDetector()
        warm(d)
        // A 10×20 block (≈6.5% of the frame) walks across the room.
        val hits = (0 until 40).map { step -> d.feed(frame(box = intArrayOf(step, 14, 10, 20))).motion }
        assertTrue(hits.any { it }, "a person crossing the room is detected")
        assertFalse(hits[0], "one frame is not enough (confirmFrames = 2)")
        assertTrue(hits[1], "two frames in a row are")
    }

    @Test fun lightSwitchedOnIsNotMotion() {
        val d = MotionDetector()
        warm(d)
        val r = d.feed(frame(brightness = 60))
        assertFalse(r.motion); assertEquals("lighting change", r.reason)
        repeat(20) { assertFalse(d.feed(frame(brightness = 60)).motion, "room stays still after the light change") }
    }

    @Test fun slowAutoExposureDriftIsNotMotion() {
        val d = MotionDetector()
        warm(d)
        repeat(60) { assertFalse(d.feed(frame(brightness = it / 3)).motion, "exposure drift step $it") }
    }

    @Test fun cameraBumpedRebasesInsteadOfAlarming() {
        val d = MotionDetector()
        warm(d)
        val shifted = { ByteArray(w * h) { i -> (((i * 37) % 200) + 20).toByte() } }   // a completely different scene with about the same mean brightness
        val r = d.feed(shifted())
        assertFalse(r.motion)
        repeat(5) { assertFalse(d.feed(shifted()).motion, "new scene is the new background") }
    }

    @Test fun tinyChangeOnlyCountsAtHighSensitivity() {
        // A 3×5 block = 15 pixels ≈ 0.49% of the frame: below Medium (1.5%) and Low; High needs 0.7% → not caught either.
        // A 5×5 block = 25 pixels ≈ 0.81%: only High catches it.
        fun run(s: Sensitivity, size: Int): Boolean {
            val d = MotionDetector(sensitivity = s)
            warm(d)
            return (0 until 10).any { d.feed(frame(box = intArrayOf(20 + it, 20, size, 5))).motion }
        }
        assertFalse(run(Sensitivity.Medium, 3)); assertFalse(run(Sensitivity.High, 3))
        assertTrue(run(Sensitivity.High, 5)); assertFalse(run(Sensitivity.Medium, 5)); assertFalse(run(Sensitivity.Low, 5))
    }

    @Test fun noAlarmDuringWarmup() {
        val d = MotionDetector()
        repeat(d.warmupFrames) { assertFalse(d.feed(frame(box = intArrayOf(it * 3, 10, 12, 20))).motion, "warm-up frame $it") }
    }

    @Test fun parkedObjectBecomesBackground() {
        val d = MotionDetector()
        warm(d)
        val box = intArrayOf(30, 10, 10, 20)
        var last = true
        repeat(200) { last = d.feed(frame(box = box)).motion }
        assertFalse(last, "a bag left on the floor stops alarming after a while")
    }

    @Test fun downscaleAveragesBlocksAndHonoursStride() {
        // A 128×96 source with 130-byte rows (2 padding bytes), left half 0, right half 200.
        val src = ByteArray(130 * 96) { i -> if (i % 130 >= 64 && i % 130 < 128) 200.toByte() else 0 }
        val out = MotionDetector.downscale(src, 128, 96, rowStride = 130)
        assertEquals(64 * 48, out.size)
        assertEquals(0, out[0].toInt() and 0xff)
        assertEquals(200, out[63].toInt() and 0xff)
        assertEquals(200, out[32].toInt() and 0xff, "pixel 32 maps to source columns 64..65")
        assertEquals(0, out[31].toInt() and 0xff)
    }
}
