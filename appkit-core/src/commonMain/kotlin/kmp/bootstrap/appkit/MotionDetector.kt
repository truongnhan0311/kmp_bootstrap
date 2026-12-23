package kmp.bootstrap.appkit

import kotlin.math.abs

/*
 * Motion detection on a small luma image (1 byte per pixel), pure Kotlin, no image library:
 *
 *     val detector = MotionDetector(sensitivity = MotionDetector.Sensitivity.Medium)
 *     val small = MotionDetector.downscale(yPlane, width, height, rowStride)   // khung camera → 64×48
 *     if (detector.feed(small).motion) takePhoto()
 *
 * How: keep a slowly drifting "background" (moving average). Pixels far from the background are "changed". Motion is reported when the
 * changed fraction exceeds the area threshold for [confirmFrames] frames in a row. Ignored:
 *   - sensor noise (differences under the pixel threshold, or a few scattered pixels);
 *   - whole-frame brightness changes (lights on/off, camera auto-exposure): a big jump in mean brightness → the new frame becomes the background;
 *   - more than half the frame changing at once (the camera was moved): also becomes the new background;
 *   - the first [warmupFrames] frames (a freshly opened camera is still adjusting exposure).
 * Changing pixels are not blended into the background (a walking person is not "absorbed"); only after [absorbAfter] frames of constant change do they become background.
 */
class MotionDetector(
    val width: Int = 64,
    val height: Int = 48,
    val sensitivity: Sensitivity = Sensitivity.Medium,
    val warmupFrames: Int = 10,
    val confirmFrames: Int = 2,
    /** How fast the background drifts per frame (0..1). */
    private val alpha: Float = 0.05f,
    /** A pixel changed for this many frames in a row becomes background (an object put down and left). 50 frames ≈ 10 seconds at 5 fps. */
    private val absorbAfter: Int = 50,
) {
    /** [pixel]: minimum brightness difference (0..255) for a pixel to count as changed; [area]: minimum changed fraction of the frame. */
    enum class Sensitivity(val pixel: Int, val area: Double) {
        Low(40, 0.030), Medium(28, 0.015), High(18, 0.007)
    }

    /** [changed]: the changed fraction of this frame (0..1). [motion]: the motion condition is met. */
    data class Result(val motion: Boolean, val changed: Double, val reason: String)

    private val background = FloatArray(width * height)
    private val stuck = IntArray(width * height)
    private var frames = 0
    private var streak = 0
    private var bgMean = 0f

    init { require(width > 0 && height > 0 && confirmFrames >= 1) }

    /** Forget the background (e.g. the camera switched front/back): start over. */
    fun reset() { frames = 0; streak = 0 }

    fun feed(luma: ByteArray): Result {
        require(luma.size == width * height) { "frame must be ${width}x$height luma" }
        val n = luma.size
        var sum = 0L
        for (b in luma) sum += b.toInt() and 0xff
        val mean = sum.toFloat() / n

        if (frames == 0) return rebase(luma, mean, "first frame").also { frames++ }
        frames++
        // Whole-frame brightness change: the old background is no longer valid.
        if (abs(mean - bgMean) > 25f) return rebase(luma, mean, "lighting change")

        var changed = 0
        val t = sensitivity.pixel
        for (i in 0 until n) {
            val v = (luma[i].toInt() and 0xff).toFloat()
            if (abs(v - background[i]) > t) {
                if (++stuck[i] >= absorbAfter) { background[i] = v; stuck[i] = 0 } else changed++
            } else {
                stuck[i] = 0
                background[i] += alpha * (v - background[i])
            }
        }
        bgMean += alpha * (mean - bgMean)
        val fraction = changed.toDouble() / n

        if (frames <= warmupFrames) { streak = 0; return Result(false, fraction, "warming up") }
        if (fraction > 0.5) return rebase(luma, mean, "scene moved")
        streak = if (fraction >= sensitivity.area) streak + 1 else 0
        return if (streak >= confirmFrames) Result(true, fraction, "motion") else Result(false, fraction, if (streak > 0) "confirming" else "still")
    }

    private fun rebase(luma: ByteArray, mean: Float, reason: String): Result {
        for (i in luma.indices) { background[i] = (luma[i].toInt() and 0xff).toFloat(); stuck[i] = 0 }
        bgMean = mean
        streak = 0
        return Result(false, 0.0, reason)
    }

    companion object {
        /**
         * Shrinks a camera frame's Y (luma) plane to [dstW]×[dstH] with block averages (less noisy than point sampling).
         * [rowStride]: bytes per source row (may exceed [srcW]); [offset]: the plane's first byte in [src].
         */
        fun downscale(src: ByteArray, srcW: Int, srcH: Int, rowStride: Int = srcW, dstW: Int = 64, dstH: Int = 48, offset: Int = 0): ByteArray {
            val out = ByteArray(dstW * dstH)
            for (y in 0 until dstH) {
                val y0 = y * srcH / dstH; val y1 = maxOf(y0 + 1, (y + 1) * srcH / dstH)
                for (x in 0 until dstW) {
                    val x0 = x * srcW / dstW; val x1 = maxOf(x0 + 1, (x + 1) * srcW / dstW)
                    var s = 0; var c = 0
                    var yy = y0
                    while (yy < y1) {
                        val row = offset + yy * rowStride
                        var xx = x0
                        while (xx < x1) { s += src[row + xx].toInt() and 0xff; c++; xx++ }
                        yy++
                    }
                    out[y * dstW + x] = (s / c).toByte()
                }
            }
            return out
        }
    }
}
