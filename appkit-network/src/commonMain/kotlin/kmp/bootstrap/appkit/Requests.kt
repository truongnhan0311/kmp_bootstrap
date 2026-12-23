package kmp.bootstrap.appkit

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer

/*
 * Short API calls returning DECODED OBJECTS; every failure is an [ApiError] with a `kind` (Network, Timeout, NotFound, Invalid, Server, Parse…):
 *
 *     val me: User = client.get("/api/me")
 *     val created: Item = client.post("/api/items", buildJsonObject { put("name", "x") })
 *     val maybe: Item? = client.getOrNull("/api/items/9")          // 404 → null, other errors still throw
 *     client.delete("/api/items/9")                                  // no response body needed
 *
 * Sending data: pass a `@Serializable` object as the body — converted to JSON, JWT attached, session refreshed when expired:
 *
 *     val created: Item = client.post("/api/items", NewItem(name = "x"))          // POST   + body
 *     val updated: Item = client.put("/api/items/9", Item(9, "y"))                 // PUT    + body (replace)
 *     val patched: Item = client.patch("/api/items/9", Rename(name = "z"))         // PATCH  + body (partial update)
 *     client.delete("/api/items/9")                                                // DELETE
 *     client.sendNoContent("POST", "/api/items/9/archive")                         // when no response data is needed
 *
 * A 2xx response with malformed JSON → ApiError(kind = Parse) (never a raw decoding crash).
 */

suspend inline fun <reified T> AuthedClient.get(path: String, auth: Boolean = true, cache: CachePolicy? = null): T = request("GET", path, null, auth, serializer<T>(), cache)
suspend inline fun <reified T> AuthedClient.post(path: String, body: JsonObject? = null, auth: Boolean = true): T = request("POST", path, body, auth, serializer<T>())
suspend inline fun <reified T> AuthedClient.put(path: String, body: JsonObject? = null, auth: Boolean = true): T = request("PUT", path, body, auth, serializer<T>())
suspend inline fun <reified T> AuthedClient.patch(path: String, body: JsonObject? = null, auth: Boolean = true): T = request("PATCH", path, body, auth, serializer<T>())
suspend fun AuthedClient.delete(path: String, auth: Boolean = true) { requestUnit("DELETE", path, null, auth) }

// ---- the body is a @Serializable object (no hand-built JsonObject) ----

suspend inline fun <reified T, reified B> AuthedClient.post(path: String, body: B, auth: Boolean = true): T = request("POST", path, encodeBody(body, serializer<B>()), auth, serializer<T>())
suspend inline fun <reified T, reified B> AuthedClient.put(path: String, body: B, auth: Boolean = true): T = request("PUT", path, encodeBody(body, serializer<B>()), auth, serializer<T>())
suspend inline fun <reified T, reified B> AuthedClient.patch(path: String, body: B, auth: Boolean = true): T = request("PATCH", path, encodeBody(body, serializer<B>()), auth, serializer<T>())

/** Sends without needing response data (delete, archive, toggle…); 2xx is done, anything else throws [ApiError]. The body is optional. */
suspend fun AuthedClient.sendNoContent(method: String, path: String, body: JsonObject? = null, auth: Boolean = true) { requestUnit(method, path, body, auth) }

fun <B> AuthedClient.encodeBody(body: B, serializer: KSerializer<B>): JsonObject {
    val element = try { json.encodeToJsonElement(serializer, body) } catch (e: Exception) { throw ApiError(0, Language.text(Msg.BodyEncodeFailed), null, ErrorKind.Other, e).logFailure("-", "encode") }
    return element as? JsonObject ?: throw ApiError(0, Language.text(Msg.BodyNotObject), null, ErrorKind.Other).logFailure("-", "encode")
}

/** Like [get] but a 404 returns null — for data that "may not exist yet" (not an incident). Other errors still throw. */
suspend inline fun <reified T> AuthedClient.getOrNull(path: String, auth: Boolean = true, cache: CachePolicy? = null): T? =
    try { get<T>(path, auth, cache) } catch (e: ApiError) { if (e.isNotFound) null else throw e }

/** Executes and decodes; used by the functions above (public so inline functions can call it). */
suspend fun <T> AuthedClient.request(method: String, path: String, body: JsonObject?, auth: Boolean, serializer: KSerializer<T>, cache: CachePolicy? = null): T {
    val r = raw(method, path, body, auth, cachePolicy = cache)
    throwIfFailed(r, method, path)
    return try {
        json.decodeFromString(serializer, r.body)
    } catch (e: Exception) {
        throw ApiError(r.status, Language.text(Msg.Parse), r.requestId, ErrorKind.Parse, e).logFailure(method, path)
    }
}

suspend fun AuthedClient.requestUnit(method: String, path: String, body: JsonObject?, auth: Boolean) {
    throwIfFailed(raw(method, path, body, auth), method, path)
}

private fun AuthedClient.throwIfFailed(r: RawResponse, method: String, path: String) {
    if (r.status !in 200..299) throw ApiError(r.status, errorMessageOf(r), r.requestId).logFailure(method, path)
}
