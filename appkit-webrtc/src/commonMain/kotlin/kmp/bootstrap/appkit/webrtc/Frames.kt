package kmp.bootstrap.appkit.webrtc

/*
 * Phép tính thuần trên khung hình, dùng chung cho các bản RtcPeer (chụp ảnh, phát hiện chuyển động, ghi clip).
 * Không phụ thuộc thư viện nền tảng nên test được trên JVM.
 */

/** Cỡ đích giữ tỉ lệ, cạnh dài ≤ [maxSide], cả hai cạnh chẵn (bộ mã hoá YUV 4:2:0 cần) và ≥ 2. Không phóng to. */
fun fitSize(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
    require(width > 0 && height > 0 && maxSide >= 2)
    val scale = minOf(1.0, maxSide.toDouble() / maxOf(width, height))
    fun even(v: Double) = maxOf(2, (v.toInt() / 2) * 2)
    return even(width * scale) to even(height * scale)
}

/**
 * Thu nhỏ kênh độ sáng [src] (cỡ [srcW]×[srcH], mỗi hàng cách [stride] byte) về [dstW]×[dstH] bằng trung bình ô
 * (lọc nhiễu cảm biến tốt hơn lấy mẫu điểm). Kết quả hàng liền nhau.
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
 * I420 (ba mặt Y, U, V có stride riêng) → NV21 (Y rồi V,U xen kẽ), dạng mà Android `YuvImage` nén JPEG được.
 * [width], [height] phải chẵn.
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
 * Lấy khung đều đặn: [take] trả true nếu khung tại [timestampNs] cách khung đã lấy trước ≥ [intervalMs].
 * Dùng cho vòi độ sáng (5 khung/giây) và ghi clip (15 khung/giây từ camera 30).
 */
class FramePacer(private val intervalMs: Long) {
    private var last = Long.MIN_VALUE
    fun take(timestampNs: Long): Boolean {
        if (last != Long.MIN_VALUE && timestampNs - last < intervalMs * 1_000_000 - 2_000_000) return false   // chừa 2 ms cho khung đến hơi sớm
        last = timestampNs
        return true
    }
    fun reset() { last = Long.MIN_VALUE }
}

/** Thời gian tối đa chờ ảnh chụp từ nền tảng (Swift tự bỏ sau 3 giây; phần dư cho mã hoá JPEG). */
const val SNAPSHOT_WAIT_MS = 5_000L

/** Ảnh base64 từ Swift → byte JPEG; null nếu rỗng, sai base64 hoặc không mở đầu bằng dấu JPEG (FF D8). */
@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
fun decodeJpeg(base64: String?): ByteArray? {
    if (base64.isNullOrEmpty()) return null
    val b = try { kotlin.io.encoding.Base64.Default.decode(base64) } catch (e: IllegalArgumentException) { return null }
    return b.takeIf { it.size > 2 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte() }
}

/** Ảnh độ sáng base64 từ Swift → byte; null nếu sai base64 hoặc không đúng [width]×[height] byte (bỏ khung, không đoán). */
@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
fun decodeLuma(base64: String, width: Int, height: Int): ByteArray? {
    val b = try { kotlin.io.encoding.Base64.Default.decode(base64) } catch (e: IllegalArgumentException) { return null }
    return b.takeIf { width > 0 && height > 0 && it.size == width * height }
}
