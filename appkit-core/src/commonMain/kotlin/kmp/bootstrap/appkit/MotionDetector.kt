package kmp.bootstrap.appkit

import kotlin.math.abs

/*
 * Phát hiện chuyển động trên ảnh độ sáng (luma, 1 byte/điểm) thu nhỏ, thuần Kotlin, không cần thư viện ảnh:
 *
 *     val detector = MotionDetector(sensitivity = MotionDetector.Sensitivity.Medium)
 *     val small = MotionDetector.downscale(yPlane, width, height, rowStride)   // khung camera → 64×48
 *     if (detector.feed(small).motion) chụpẢnh()
 *
 * Cách làm: giữ một "nền" trôi chậm (trung bình động). Điểm ảnh lệch khỏi nền quá ngưỡng là "đổi". Có chuyển động khi tỉ lệ
 * điểm đổi vượt ngưỡng diện tích trong [confirmFrames] khung liên tiếp. Bỏ qua:
 *   - nhiễu cảm biến (lệch nhỏ hơn ngưỡng điểm ảnh, hoặc vài điểm lẻ);
 *   - đổi sáng toàn khung (bật/tắt đèn, camera tự cân sáng): độ sáng trung bình nhảy mạnh → lấy khung mới làm nền;
 *   - quá nửa khung đổi cùng lúc (camera bị xê dịch): cũng lấy làm nền mới;
 *   - [warmupFrames] khung đầu (camera vừa mở còn tự chỉnh sáng).
 * Điểm đang đổi không được trộn vào nền (không "nuốt" người đang đi); đổi liên tục quá [absorbAfter] khung thì mới nhận làm nền.
 */
class MotionDetector(
    val width: Int = 64,
    val height: Int = 48,
    val sensitivity: Sensitivity = Sensitivity.Medium,
    val warmupFrames: Int = 10,
    val confirmFrames: Int = 2,
    /** Tốc độ trôi của nền mỗi khung (0..1). */
    private val alpha: Float = 0.05f,
    /** Điểm đổi liên tục chừng này khung thì nhận làm nền (vật đặt xuống rồi để yên). 50 khung ≈ 10 giây ở 5 khung/giây. */
    private val absorbAfter: Int = 50,
) {
    /** [pixel]: độ lệch độ sáng tối thiểu (0..255) để coi một điểm là đổi; [area]: tỉ lệ điểm đổi tối thiểu của khung. */
    enum class Sensitivity(val pixel: Int, val area: Double) {
        Low(40, 0.030), Medium(28, 0.015), High(18, 0.007)
    }

    /** [changed]: tỉ lệ điểm đổi của khung này (0..1). [motion]: đủ điều kiện báo chuyển động. */
    data class Result(val motion: Boolean, val changed: Double, val reason: String)

    private val background = FloatArray(width * height)
    private val stuck = IntArray(width * height)
    private var frames = 0
    private var streak = 0
    private var bgMean = 0f

    init { require(width > 0 && height > 0 && confirmFrames >= 1) }

    /** Quên nền (vd camera vừa đổi trước/sau): coi như vừa bắt đầu. */
    fun reset() { frames = 0; streak = 0 }

    fun feed(luma: ByteArray): Result {
        require(luma.size == width * height) { "frame must be ${width}x$height luma" }
        val n = luma.size
        var sum = 0L
        for (b in luma) sum += b.toInt() and 0xff
        val mean = sum.toFloat() / n

        if (frames == 0) return rebase(luma, mean, "first frame").also { frames++ }
        frames++
        // Đổi sáng toàn khung: nền cũ không còn đúng.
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
         * Thu nhỏ mặt phẳng Y (luma) của khung camera về [dstW]×[dstH] bằng trung bình ô (đỡ nhiễu hơn lấy mẫu điểm).
         * [rowStride]: số byte mỗi hàng của nguồn (có thể lớn hơn [srcW]); [offset]: byte đầu của mặt phẳng trong [src].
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
