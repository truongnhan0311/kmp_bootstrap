package kmp.bootstrap.appkit

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/*
 * GET response cache, ENABLED PER CALL (off by default — nobody gets surprised by stale data):
 *
 *     client.get<Profile>("/api/me", cache = CachePolicy(ttl = 1.hours))      // no server call within 1 hour
 *     client.get<Feed>("/api/feed", cache = CachePolicy.minutes(5))
 *     client.get<Profile>("/api/me", cache = CachePolicy(1.hours, refresh = true))   // bypass the cache this time, then store the new copy
 *
 * Rules:
 *  - Only successful GETs (2xx) are cached. Errors never are.
 *  - `staleIfError` (on by default): expired + server error/offline → the stale copy instead of an error — the app works offline.
 *  - One partition per user (`cache.scope = userId`): switching accounts never shows the previous user's data.
 *  - A successful write (POST/PUT/PATCH/DELETE) clears that resource's cache (see [ResponseCache.prefixesToInvalidate]).
 *  - Sign-out or session end wipes the cache of every user.
 */
data class CachePolicy(val ttl: Duration, val staleIfError: Boolean = true, val refresh: Boolean = false) {
    companion object {
        fun minutes(n: Int) = CachePolicy(Duration.parse("${n}m"))
        fun hours(n: Int) = CachePolicy(n.hours)
    }
}

@Serializable
data class CacheEntry(val key: String, val path: String, val status: Int, val body: String, val requestId: String?, val storedAtMs: Long)

/** The real store. [MemoryCacheStore] (gone when the app closes) or [FileCacheStore] (survives relaunch). */
interface CacheStore {
    suspend fun get(key: String): CacheEntry?
    suspend fun put(entry: CacheEntry)
    suspend fun remove(key: String)
    suspend fun all(): List<CacheEntry>
    suspend fun clear()
}

/** In memory, at most [maxEntries] entries; when full the least recently used goes (LRU). */
class MemoryCacheStore(private val maxEntries: Int = 200) : CacheStore {
    private val map = LinkedHashMap<String, CacheEntry>()
    private val lock = Mutex()
    override suspend fun get(key: String) = lock.withLock { map.remove(key)?.also { map[key] = it } }
    override suspend fun put(entry: CacheEntry) = lock.withLock {
        map.remove(entry.key); map[entry.key] = entry
        while (map.size > maxEntries) map.remove(map.keys.first())
        Unit
    }
    override suspend fun remove(key: String) = lock.withLock { map.remove(key); Unit }
    override suspend fun all() = lock.withLock { map.values.toList() }
    override suspend fun clear() = lock.withLock { map.clear() }
}

/** One JSON file per entry in [dir] (see [platformCacheDir]); survives relaunch. Corrupt files are skipped, never crashing the app. */
class FileCacheStore(private val dir: Path, private val fs: FileSystem = platformFileSystem, private val maxEntries: Int = 500) : CacheStore {
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    init { fs.createDirectories(dir) }

    private suspend fun fileOf(key: String): Path = dir / (AppCrypto.sha256(key.encodeToByteArray()).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') } + ".json")

    private fun read(f: Path): CacheEntry? = runCatching { json.decodeFromString(CacheEntry.serializer(), fs.source(f).buffer().use { it.readUtf8() }) }.getOrNull()

    override suspend fun get(key: String) = lock.withLock { fileOf(key).takeIf { fs.exists(it) }?.let(::read) }
    override suspend fun put(entry: CacheEntry) {
        val f = fileOf(entry.key)
        lock.withLock {
            fs.sink(f).buffer().use { it.writeUtf8(json.encodeToString(CacheEntry.serializer(), entry)) }
            val files = fs.list(dir)
            if (files.size > maxEntries) files.sortedBy { fs.metadataOrNull(it)?.lastModifiedAtMillis ?: 0L }.take(files.size - maxEntries).forEach { fs.delete(it) }
        }
    }
    override suspend fun remove(key: String) { val f = fileOf(key); lock.withLock { if (fs.exists(f)) fs.delete(f) } }
    override suspend fun all() = lock.withLock { fs.list(dir).mapNotNull(::read) }
    override suspend fun clear() = lock.withLock { fs.list(dir).forEach { fs.delete(it) } }
}

/** Cache folder per platform (Android: cacheDir · iOS: Library/Caches · desktop: ~/.appkit/cache). The OS may clean it. */
expect fun platformCacheDir(appName: String): Path

class ResponseCache(
    private val store: CacheStore = MemoryCacheStore(),
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    /** A partition per user — set `cache.scope = user.id` after sign-in. */
    var scope: String = ""

    private fun keyOf(path: String) = "$scope|GET|$path"

    /** The cached copy if fresh (or, with [allowStale], even if expired). */
    suspend fun lookup(path: String, policy: CachePolicy, allowStale: Boolean = false): CacheEntry? {
        val e = store.get(keyOf(path)) ?: return null
        val fresh = now() - e.storedAtMs < policy.ttl.inWholeMilliseconds
        return if (fresh || allowStale) e else null
    }

    suspend fun save(path: String, r: RawResponse) {
        if (r.status !in 200..299 || r.body.length > MAX_BODY) return
        store.put(CacheEntry(keyOf(path), path, r.status, r.body, r.requestId, now()))
    }

    /** Removes every entry of the current user whose path starts with [prefix]. */
    suspend fun invalidate(prefix: String) = store.all().filter { it.key.startsWith("$scope|GET|") && it.path.startsWith(prefix) }.forEach { store.remove(it.key) }

    /** Wipes the cache of EVERY user (sign-out / session end). */
    suspend fun clear() = store.clear()

    /**
     * Writing to `/api/items/9/archive` clears the cache of `/api/items` (list and details): the path up to the first segment that looks like
     * an ID (all digits, or a UUID/long hex string). Without an ID that exact path is cleared. For anything else call [invalidate] by hand.
     */
    fun prefixesToInvalidate(writePath: String): List<String> {
        val path = writePath.substringBefore('?')
        val segments = path.split('/').filter { it.isNotEmpty() }
        val cut = segments.indexOfFirst { it.all(Char::isDigit) || (it.length >= 16 && it.all { c -> c.isLetterOrDigit() || c == '-' }) }
        val root = if (cut > 0) segments.take(cut) else segments
        return listOf("/" + root.joinToString("/"))
    }

    private companion object { const val MAX_BODY = 1_000_000 }
}
