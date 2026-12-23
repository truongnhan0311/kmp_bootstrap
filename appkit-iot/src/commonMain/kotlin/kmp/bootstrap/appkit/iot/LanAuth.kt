package kmp.bootstrap.appkit.iot

import kmp.bootstrap.appkit.AppCrypto
import kmp.bootstrap.appkit.Hex

/*
 * Watching on the home network WITHOUT the cloud (like Tuya's LAN path, using `localkey`): device and app talk directly over TCP
 * on the LAN. The cloud is not there at that moment, so permission must be carried in advance:
 *
 *   LAN ticket (issued by the cloud to the app while online, valid until `exp`):
 *     key = hex(HMAC-SHA256(localkey, "lan-v1|" + devid + "|" + uid + "|" + role + "|" + exp))      exp: Unix SECONDS
 *   The device holds `localkey` (received at activation), so it recomputes `key` from the (uid, role, exp) the app sends, without the cloud.
 *
 *   Handshake (both sides prove they know the key without sending it):
 *     device → app:  nonce_c
 *     app → device:  uid, role, exp, nonce_v, proof("viewer", nonce_c, nonce_v)
 *     device → app:  proof("camera", nonce_v, nonce_c)          (the app knows it talks to the real device, not an impostor)
 *     proof(label, a, b) = hex(HMAC-SHA256(key, label + "|" + a + "|" + b))
 *   Then every frame carries mac = hex(HMAC-SHA256(sessionKey, dir + "|" + seq + "|" + body)), sessionKey = proof("session",
 *   nonce_c, nonce_v) hex-decoded, dir is "c2v" or "v2c", seq counts from 0 per direction: modified, inserted or replayed frames all show.
 *
 * Matches Recam's Go server byte for byte (`recam.LanKey`, vectors in IotTest and vectors_test.go).
 */
object LanAuth {
    const val VERSION = "lan-v1"

    /** The LAN ticket key for (devid, uid, role, exp). The cloud computes it when issuing, the device recomputes it when checking. */
    suspend fun key(localkey: String, devid: String, uid: String, role: String, exp: Long): String {
        require(localkey.isNotEmpty() && devid.isNotEmpty() && uid.isNotEmpty()) { "localkey, devid and uid must not be empty" }
        require('|' !in devid && '|' !in uid && '|' !in role) { "fields must not contain '|'" }
        return Hex.encode(AppCrypto.hmacSha256(localkey.encodeToByteArray(), "$VERSION|$devid|$uid|$role|$exp".encodeToByteArray()))
    }

    /** Proof of knowing [keyHex] bound to two nonces (order matters: ours first or theirs first). */
    suspend fun proof(keyHex: String, label: String, a: String, b: String): String =
        Hex.encode(AppCrypto.hmacSha256(Hex.decode(keyHex), "$label|$a|$b".encodeToByteArray()))

    /** The key of one connection: a new key per handshake (both sides' nonces). */
    suspend fun sessionKey(keyHex: String, cameraNonce: String, viewerNonce: String): String = proof(keyHex, "session", cameraNonce, viewerNonce)

    /** The MAC of a frame: [dir] `c2v` (device → app) or `v2c`, [seq] counting from 0 per direction. */
    suspend fun frameMac(sessionKeyHex: String, dir: String, seq: Long, body: String): String =
        Hex.encode(AppCrypto.hmacSha256(Hex.decode(sessionKeyHex), "$dir|$seq|$body".encodeToByteArray()))

    /** Compares two hex MACs in constant time; a malformed MAC is wrong. */
    fun same(aHex: String, bHex: String): Boolean {
        val a = runCatching { Hex.decode(aHex) }.getOrNull() ?: return false
        val b = runCatching { Hex.decode(bHex) }.getOrNull() ?: return false
        return AppCrypto.constantTimeEquals(a, b)
    }
}
