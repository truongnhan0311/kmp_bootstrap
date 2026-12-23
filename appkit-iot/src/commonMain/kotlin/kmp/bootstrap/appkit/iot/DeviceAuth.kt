package kmp.bootstrap.appkit.iot

import kmp.bootstrap.appkit.AppCrypto
import kmp.bootstrap.appkit.Hex
import kotlinx.datetime.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/*
 * DEVICE authentication with the cloud, Tuya style: after activation the device keeps `devid` + `seckey` (its own secret, kept in
 * AppStorage.secrets) and signs every request with HMAC-SHA256 instead of holding a JWT.
 *
 *   Request signature = hex(HMAC-SHA256(seckey, METHOD + "\n" + PATH + "\n" + X-Time + "\n" + hex(SHA-256(body))))
 *   X-Time            = Unix milliseconds as a string; the server rejects more than maxSkew (5 minutes by default) of skew → replay protection.
 *   MQTT password     = ts + ":" + hex(HMAC-SHA256(seckey, devid + ":" + ts)), ts in Unix SECONDS; at most 300 seconds of skew.
 *
 * Both formulas match Recam's Go server byte for byte (the tests use vectors generated from the Go code).
 * PATH is the path WITHOUT the query string, exactly as the server sees it. An empty body (GET) hashes as an empty array.
 */

/** Signature check result. [Ok] is the only accepted case. */
enum class SignCheck { Ok, BadSignature, ClockSkew, Malformed }

/** Header names carrying the signature. Change them if the server uses other names. */
data class SignHeaders(val device: String = "X-Devid", val time: String = "X-Time", val signature: String = "X-Sign")

class DeviceSigner(
    private val seckey: String,
    val names: SignHeaders = SignHeaders(),
    val maxSkew: Duration = 5.minutes,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    init { require(seckey.isNotEmpty()) { "seckey must not be empty" } }

    /** Lowercase hex signature for a request. [method] is case-insensitive. */
    suspend fun signature(method: String, path: String, timeMillis: Long, body: ByteArray = ByteArray(0)): String {
        require(path.startsWith("/") && '?' !in path) { "path must start with '/' and must not contain a query string" }
        val canonical = method.uppercase() + "\n" + path + "\n" + timeMillis + "\n" + Hex.encode(AppCrypto.sha256(body))
        return Hex.encode(AppCrypto.hmacSha256(seckey.encodeToByteArray(), canonical.encodeToByteArray()))
    }

    /** The three headers to add to a device request (`X-Devid`, `X-Time`, `X-Sign`), signed now. */
    suspend fun headers(devid: String, method: String, path: String, body: ByteArray = ByteArray(0)): Map<String, String> {
        val t = nowMillis()
        return mapOf(names.device to devid, names.time to t.toString(), names.signature to signature(method, path, t, body))
    }

    /** Verifies a request (server side, or tests). Upper/lower case signatures accepted; constant-time comparison. */
    suspend fun verify(method: String, path: String, timeHeader: String, body: ByteArray, sig: String): SignCheck {
        val t = timeHeader.toLongOrNull() ?: return SignCheck.Malformed
        if ((nowMillis() - t).let { if (it < 0) -it else it } > maxSkew.inWholeMilliseconds) return SignCheck.ClockSkew
        val got = runCatching { Hex.decode(sig) }.getOrNull() ?: return SignCheck.Malformed
        val want = Hex.decode(signature(method, path, t, body))
        return if (AppCrypto.constantTimeEquals(want, got)) SignCheck.Ok else SignCheck.BadSignature
    }
}

/** The device MQTT password: the username is `devid`, the password comes from this function and lives [MqttDeviceAuth.MAX_SKEW]. */
object MqttDeviceAuth {
    val MAX_SKEW: Duration = 300.seconds

    suspend fun password(seckey: String, devid: String, epochSeconds: Long = Clock.System.now().epochSeconds): String {
        require(seckey.isNotEmpty() && devid.isNotEmpty()) { "seckey and devid must not be empty" }
        val mac = AppCrypto.hmacSha256(seckey.encodeToByteArray(), "$devid:$epochSeconds".encodeToByteArray())
        return "$epochSeconds:" + Hex.encode(mac)
    }

    suspend fun verify(
        seckey: String, devid: String, password: String,
        nowSeconds: Long = Clock.System.now().epochSeconds, maxSkew: Duration = MAX_SKEW,
    ): SignCheck {
        val ts = password.substringBefore(':', "").toLongOrNull() ?: return SignCheck.Malformed
        if ((nowSeconds - ts).let { if (it < 0) -it else it } > maxSkew.inWholeSeconds) return SignCheck.ClockSkew
        val want = password(seckey, devid, ts).encodeToByteArray()
        return if (AppCrypto.constantTimeEquals(want, password.encodeToByteArray())) SignCheck.Ok else SignCheck.BadSignature
    }
}
