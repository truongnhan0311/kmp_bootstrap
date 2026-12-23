package kmp.bootstrap.appkit.webrtc

/*
 * Pure frame math shared by the RtcPeer implementations (snapshots, motion detection, clip recording).
 * No platform library dependency, so it is testable on the JVM.
 */

/** Target size keeping the aspect ratio, long side ≤ [maxSide], both sides even (YUV 4:2:0 encoders need it) and ≥ 2. Never upscales. */
fun fitSize(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
    require(width > 0 && height > 0 && maxSide >= 2)
    val scale = minOf(1.0, maxSide.toDouble() / maxOf(width, height))
    fun even(v: Double) = maxOf(2, (v.toInt() / 2) * 2)
    return even(width * scale) to even(height * scale)
}

/**
 * Shrinks the luma plane [src] ([srcW]×[srcH], rows [stride] bytes apart) to [dstW]×[dstH] with block averages
 * (filters sensor noise better than point sampling). Rows in the result are packed.
 */
fun scaleLuma(src: ByteArray, srcW: Int, srcH: Int, stride: Int, dstW: Int, dstH: Int): ByteArray {
    require(stride >= srcW && src.size >= stride * (srcH - 1) + srcW && dstW in 1..srcW && dstH in 1..srcH)
    val out = ByteArray(dstW * dstH)
    for (dy in 0 until dstH) {
        val y0 = dy * srcH / dstH; val y1 = maxOf(y0 + 1, (dy + 1) * srcH / dstH)
        for (dx in 0 until dstW) {
            val x0 = dx * srcW / dstW; val x1 = maxOf(x0 + 1, (dx + 1) * srcW / dstW)
            var sum = 0
            for (y in y0 until y1) {
                val row = y * stride
                for (x in x0 until x1) sum += src[row + x].toInt() and 0xff
            }
            out[dy * dstW + dx] = (sum / ((y1 - y0) * (x1 - x0))).toByte()
        }
    }
    return out
}

/**
 * I420 (three planes Y, U, V with their own strides) → NV21 (Y then interleaved V,U), the form Android `YuvImage` can compress to JPEG.
 * [width] and [height] must be even.
 */
fun i420ToNv21(
    width: Int, height: Int,
    y: ByteArray, yStride: Int, u: ByteArray, uStride: Int, v: ByteArray, vStride: Int,
): ByteArray {
    require(width % 2 == 0 && height % 2 == 0)
    val out = ByteArray(width * height * 3 / 2)
    for (r in 0 until height) y.copyInto(out, r * width, r * yStride, r * yStride + width)
    var o = width * height
    for (r in 0 until height / 2) {
        for (c in 0 until width / 2) {
            out[o++] = v[r * vStride + c]
            out[o++] = u[r * uStride + c]
        }
    }
    return out
}

/**
 * Takes frames at a steady rate: [take] returns true if the frame at [timestampNs] is ≥ [intervalMs] after the last frame taken.
 * Used for the luma tap (5 fps) and clip recording (15 fps from a 30 fps camera).
 */
class FramePacer(private val intervalMs: Long) {
    private var last = Long.MIN_VALUE
    fun take(timestampNs: Long): Boolean {
        if (last != Long.MIN_VALUE && timestampNs - last < intervalMs * 1_000_000 - 2_000_000) return false   // 2 ms slack for frames arriving slightly early
        last = timestampNs
        return true
    }
    fun reset() { last = Long.MIN_VALUE }
}

/** The longest wait for a platform snapshot (Swift gives up after 3 seconds; the rest is for JPEG encoding). */
const val SNAPSHOT_WAIT_MS = 5_000L

/** A base64 image from Swift → JPEG bytes; null if empty, bad base64, or not starting with the JPEG marker (FF D8). */
@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
fun decodeJpeg(base64: String?): ByteArray? {
    if (base64.isNullOrEmpty()) return null
    val b = try { kotlin.io.encoding.Base64.Default.decode(base64) } catch (e: IllegalArgumentException) { return null }
    return b.takeIf { it.size > 2 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte() }
}

/** A base64 luma image from Swift → bytes; null if bad base64 or not exactly [width]×[height] bytes (frame dropped, never guessed). */
@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
fun decodeLuma(base64: String, width: Int, height: Int): ByteArray? {
    val b = try { kotlin.io.encoding.Base64.Default.decode(base64) } catch (e: IllegalArgumentException) { return null }
    return b.takeIf { width > 0 && height > 0 && it.size == width * height }
}
