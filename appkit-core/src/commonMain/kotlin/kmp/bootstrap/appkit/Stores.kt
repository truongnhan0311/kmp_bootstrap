package kmp.bootstrap.appkit

/**
 * Holds the session token pair. Real implementations per platform live in the app (Android: EncryptedSharedPreferences, iOS: Keychain);
 * tests/desktop use [MemoryTokenStore]. The kit never writes tokens anywhere else.
 */
interface TokenStore {
    fun access(): String?
    fun refresh(): String?
    /** Writes both at once. `refresh = null` keeps the old refresh token (the server does not rotate). */
    fun save(access: String, refresh: String?)
    fun clear()
}

class MemoryTokenStore(private var access: String? = null, private var refresh: String? = null) : TokenStore {
    override fun access() = access
    override fun refresh() = refresh
    override fun save(access: String, refresh: String?) { this.access = access; if (refresh != null) this.refresh = refresh }
    override fun clear() { access = null; refresh = null }
}

/** A small key–value store for local choices (theme, server address). Not for secrets. */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String?)
}

class MemoryKeyValueStore : KeyValueStore {
    private val map = mutableMapOf<String, String>()
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
}
