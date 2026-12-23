package kmp.bootstrap.appkit

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class TokenPair(val access: String, val refresh: String?)

/**
 * The ONLY place where two backends differ: refresh/logout paths, request bodies, how tokens are read from responses, and what counts
 * as "token rejected". The mechanism (single-flight, retry, session-expired event) lives in [AuthedClient] and is shared.
 */
interface AuthContract {
    /** API paths — declared ONCE in [Endpoints]; the contract only reads them. */
    val endpoints: Endpoints
    val refreshPath: String get() = endpoints.refresh
    val logoutPath: String get() = endpoints.logout
    fun refreshBody(refreshToken: String): JsonObject
    fun logoutBody(refreshToken: String?, all: Boolean): JsonObject
    /** Reads the token pair from a sign-in/sign-up/refresh response; null if it is not a successful response. */
    fun parseTokens(status: Int, body: String): TokenPair?
    /** Does this response say "access token expired/revoked" (worth refreshing and resending)? */
    fun isTokenRejected(status: Int, body: String): Boolean
    /** Does the refresh response say the refresh token is really dead (sign in again), as opposed to a transient error? */
    fun isRefreshDead(status: Int, body: String): Boolean
    /** The error message written by the SERVER in an error response; null if none (the kit then uses a localized default). */
    fun errorMessage(status: Int, body: String): String?
    /** Body of the "forgot password" request (step 1). Default `{email}`; override for other field names. */
    fun passwordForgotBody(email: String): JsonObject = buildJsonObject { put("email", email) }
    /** Body of the "reset password" request (step 2). Default `{email, code, password}`. */
    fun passwordResetBody(email: String, code: String, newPassword: String): JsonObject =
        buildJsonObject { put("email", email); put("code", code); put("password", newPassword) }
    /** Sign-in/sign-up/refresh/logout paths that never trigger a refresh (no loops) — matched against [Endpoints], never guessed from names. */
    fun isAuthPath(path: String): Boolean = path.substringBefore('?') in endpoints.authPaths
}

private fun JsonObject.str(vararg keys: String): String? =
    keys.firstNotNullOfOrNull { k -> (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotEmpty() } }

private fun parseObject(body: String): JsonObject? = try {
    kotlinx.serialization.json.Json.parseToJsonElement(body) as? JsonObject
} catch (e: Exception) { null }

/**
 * Taper style: flat JSON `{access_token|token, refresh_token}`, errors are HTTP 401/4xx with `{message, code}`.
 * `code:"refresh_invalid"` or a 401 on refresh = the session is dead.
 */
class PlainJsonContract(override val endpoints: Endpoints) : AuthContract {
    override fun refreshBody(refreshToken: String) = buildJsonObject { put("refresh_token", refreshToken) }
    override fun logoutBody(refreshToken: String?, all: Boolean) = buildJsonObject { put("refresh_token", refreshToken ?: ""); put("all", all) }

    override fun parseTokens(status: Int, body: String): TokenPair? {
        if (status !in 200..299) return null
        val obj = parseObject(body) ?: return null
        val access = obj.str("access_token", "token") ?: return null
        return TokenPair(access, obj.str("refresh_token"))
    }

    override fun isTokenRejected(status: Int, body: String) = status == 401
    override fun isRefreshDead(status: Int, body: String) = status == 401
    override fun errorMessage(status: Int, body: String) = parseObject(body)?.str("message", "error")
}

/**
 * Envelope style: a `{code, message, data}` envelope (HTTP usually still 200), success when `code == 200` with the tokens in
 * `data`. Expired token: `code == 401` or a message like `Token_Revoked`.
 */
class EnvelopeContract(
    override val endpoints: Endpoints,
    /** Extra fields added to the refresh/logout body (e.g. `app`, `platform`). */
    private val extra: Map<String, String> = emptyMap(),
) : AuthContract {
    override fun refreshBody(refreshToken: String) = buildJsonObject { put("refresh_token", refreshToken); extra.forEach { (k, v) -> put(k, v) } }
    override fun logoutBody(refreshToken: String?, all: Boolean) = buildJsonObject { put("refresh_token", refreshToken ?: ""); extra.forEach { (k, v) -> put(k, v) } }

    private fun code(obj: JsonObject?) = obj?.get("code")?.jsonPrimitive?.intOrNull

    override fun parseTokens(status: Int, body: String): TokenPair? {
        val obj = parseObject(body) ?: return null
        if (code(obj) != 200) return null
        val data = obj["data"] as? JsonObject ?: return null
        val access = data.str("token", "access_token") ?: return null
        return TokenPair(access, data.str("refresh_token"))
    }

    override fun isTokenRejected(status: Int, body: String): Boolean {
        if (status == 401) return true
        val obj = parseObject(body) ?: return false
        val message = (obj["message"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        return isTokenRevokedMessage(message) || (code(obj) == 401 && message.contains("token", ignoreCase = true))
    }

    override fun isRefreshDead(status: Int, body: String): Boolean {
        if (status == 401) return true
        val obj = parseObject(body) ?: return false
        return code(obj) != null && code(obj) != 200 // the server clearly refused (unlike network/5xx errors)
            && status < 500
    }

    override fun errorMessage(status: Int, body: String) = (parseObject(body)?.get("message") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}

/** A message saying the token was revoked/expired ("Token_Revoked", "token expired"…). */
fun isTokenRevokedMessage(message: String): Boolean {
    val m = message.trim().lowercase()
    if (m.isBlank()) return false
    return m == "token_revoked" || (m.contains("token") && (m.contains("revok") || m.contains("expired")))
}
