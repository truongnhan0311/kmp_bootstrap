package kmp.bootstrap.appkit

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/*
 * Local storage, ONE call for every platform:
 *
 *     val storage = AppStorage("my-app")          // Android: call AppKitAndroid.init(context) once before
 *     storage.prefs.putBool("dark", true)          // plain preferences (theme, language, server address)
 *     storage.tokens                               // TokenStore for AuthedClient — in the device's encrypted store
 *
 * `prefs` is NOT for secrets. Tokens and anything sensitive only go through `secrets` (Android: EncryptedSharedPreferences,
 * iOS: Keychain, desktop: an owner-only file — not encrypted, for local runs).
 */

/** The real store per platform for plain preferences (SharedPreferences / NSUserDefaults / file). */
expect fun platformPrefs(name: String): KeyValueStore

/** The secret store per platform (Keystore / Keychain / 0600 file). Same interface, different protection. */
expect fun platformSecrets(name: String): KeyValueStore

/** The single entry point to an app's storage. `name` separates data between apps sharing the kit. */
class AppStorage(name: String) {
    val prefs: KeyValueStore = platformPrefs(name)
    val secrets: KeyValueStore = platformSecrets(name)
    /** The session token pair, kept in `secrets`. Pass it straight to `AuthedClient`. */
    val tokens: TokenStore = StoreTokenStore(secrets)
}

/** A TokenStore on top of any KeyValueStore — platform agnostic. */
class StoreTokenStore(private val store: KeyValueStore, private val prefix: String = "auth.") : TokenStore {
    override fun access() = store.get(prefix + "access")
    override fun refresh() = store.get(prefix + "refresh")
    override fun save(access: String, refresh: String?) {
        store.put(prefix + "access", access)
        if (refresh != null) store.put(prefix + "refresh", refresh)
    }
    override fun clear() { store.put(prefix + "access", null); store.put(prefix + "refresh", null) }
}

// ---- shortcuts for common types (KeyValueStore stores strings only) ----

fun KeyValueStore.getBool(key: String, default: Boolean = false): Boolean = get(key)?.let { it == "1" } ?: default
fun KeyValueStore.putBool(key: String, value: Boolean) = put(key, if (value) "1" else "0")
fun KeyValueStore.getInt(key: String, default: Int = 0): Int = get(key)?.toIntOrNull() ?: default
fun KeyValueStore.putInt(key: String, value: Int) = put(key, value.toString())

/** Reads an object stored as JSON; corrupt/missing returns null (never throws because of old data). */
fun <T> KeyValueStore.getJson(key: String, serializer: KSerializer<T>, json: Json = Json { ignoreUnknownKeys = true }): T? =
    get(key)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

fun <T> KeyValueStore.putJson(key: String, serializer: KSerializer<T>, value: T?, json: Json = Json { ignoreUnknownKeys = true }) =
    put(key, value?.let { json.encodeToString(serializer, it) })

/** A server address changeable at runtime (dev sign-in screen), remembered across launches. */
class StoredServerUrl(private val prefs: KeyValueStore, private val default: String, private val key: String = "server_url") {
    fun get(): String = prefs.get(key)?.takeIf { it.isNotBlank() } ?: default
    fun set(url: String) = prefs.put(key, normaliseServerUrl(url).ifEmpty { null })
}

/** Trims whitespace and a trailing `/`; without a scheme it is treated as https. */
fun normaliseServerUrl(raw: String): String {
    var url = raw.trim().trimEnd('/')
    if (url.isNotEmpty() && !url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
    return url
}
