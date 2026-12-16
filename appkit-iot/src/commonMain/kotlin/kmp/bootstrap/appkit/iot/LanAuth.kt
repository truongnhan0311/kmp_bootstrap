package kmp.bootstrap.appkit.iot

import kmp.bootstrap.appkit.AppCrypto
import kmp.bootstrap.appkit.Hex

/*
 * Xem trong mạng nhà khi KHÔNG có cloud (kiểu đường LAN của Tuya, dùng `localkey`): thiết bị và app nói chuyện thẳng qua TCP
 * trong mạng LAN. Cloud không có mặt lúc đó, nên quyền phải mang sẵn từ trước:
 *
 *   Thẻ LAN (cloud cấp cho app khi còn mạng, sống tới `exp`):
 *     key = hex(HMAC-SHA256(localkey, "lan-v1|" + devid + "|" + uid + "|" + role + "|" + exp))      exp: GIÂY Unix
 *   Thiết bị giữ `localkey` (nhận lúc kích hoạt) nên tự tính lại được `key` từ (uid, role, exp) app đưa, không cần cloud.
 *
 *   Bắt tay (hai bên chứng minh cùng biết key, không gửi key đi):
 *     thiết bị → app:  nonce_c
 *     app → thiết bị:  uid, role, exp, nonce_v, proof("viewer", nonce_c, nonce_v)
 *     thiết bị → app:  proof("camera", nonce_v, nonce_c)          (app biết mình nói với đúng thiết bị, không phải máy giả)
 *     proof(label, a, b) = hex(HMAC-SHA256(key, label + "|" + a + "|" + b))
 *   Sau đó mỗi khung mang mac = hex(HMAC-SHA256(sessionKey, dir + "|" + seq + "|" + body)), sessionKey = proof("session",
 *   nonce_c, nonce_v) giải mã hex, dir là "c2v" hoặc "v2c", seq tăng từ 0 theo từng chiều: sửa, chèn hay phát lại khung đều lộ.
 *
 * Khớp từng byte với server Go của Recam (`recam.LanKey`, vector trong IotTest và vectors_test.go).
 */
object LanAuth {
    const val VERSION = "lan-v1"

    /** Khoá của thẻ LAN cho (devid, uid, role, exp). Cloud tính khi cấp thẻ, thiết bị tính lại khi kiểm. */
    suspend fun key(localkey: String, devid: String, uid: String, role: String, exp: Long): String {
        require(localkey.isNotEmpty() && devid.isNotEmpty() && uid.isNotEmpty()) { "localkey, devid and uid must not be empty" }
        require('|' !in devid && '|' !in uid && '|' !in role) { "fields must not contain '|'" }
        return Hex.encode(AppCrypto.hmacSha256(localkey.encodeToByteArray(), "$VERSION|$devid|$uid|$role|$exp".encodeToByteArray()))
    }

    /** Bằng chứng biết [keyHex] gắn với hai nonce (thứ tự có nghĩa: của mình trước hay của bên kia trước). */
    suspend fun proof(keyHex: String, label: String, a: String, b: String): String =
        Hex.encode(AppCrypto.hmacSha256(Hex.decode(keyHex), "$label|$a|$b".encodeToByteArray()))

    /** Khoá của một kết nối: mỗi lần bắt tay một khoá mới (nonce của cả hai bên). */
    suspend fun sessionKey(keyHex: String, cameraNonce: String, viewerNonce: String): String = proof(keyHex, "session", cameraNonce, viewerNonce)

    /** Mã của một khung: [dir] `c2v` (thiết bị → app) hoặc `v2c`, [seq] đếm từ 0 theo từng chiều. */
    suspend fun frameMac(sessionKeyHex: String, dir: String, seq: Long, body: String): String =
        Hex.encode(AppCrypto.hmacSha256(Hex.decode(sessionKeyHex), "$dir|$seq|$body".encodeToByteArray()))

    /** So hai mã hex không lộ thời gian; mã hỏng là sai. */
    fun same(aHex: String, bHex: String): Boolean {
        val a = runCatching { Hex.decode(aHex) }.getOrNull() ?: return false
        val b = runCatching { Hex.decode(bHex) }.getOrNull() ?: return false
        return AppCrypto.constantTimeEquals(a, b)
    }
}
