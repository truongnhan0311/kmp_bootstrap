package kmp.bootstrap.appkit

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * A cache for ANYWHERE (no HTTP involved): keeps values by key, expiring after [ttl], at most [maxEntries] (when full the least recently used goes).
 *
 *     val profiles = TtlCache<String, Profile>(ttl = 1.hours)
 *     val p = profiles.getOrLoad(userId) { api.fetchProfile(userId) }     // no new call within 1 hour
 *     profiles.put(userId, updated)                                        // set by hand
 *     profiles.remove(userId); profiles.clear()
 *
 * `getOrLoad` is safe with concurrent callers: one key runs ONE load and the others wait for the same result
 * (no N identical requests). Load errors are never cached; with [staleIfError] an expired value is returned instead of throwing.
 */
class TtlCache<K : Any, V : Any>(
    private val ttl: Duration = 1.hours,
    private val maxEntries: Int = 200,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private class Item<V>(val value: V, val expiresAt: Long)

    private val items = LinkedHashMap<K, Item<V>>()
    private val loading = HashMap<K, CompletableDeferred<V>>()
    private val lock = Mutex()

    /** The value if still fresh, or null. */
    suspend fun get(key: K): V? = lock.withLock { fresh(key) }

    suspend fun put(key: K, value: V, ttl: Duration = this.ttl) = lock.withLock { store(key, value, ttl) }

    suspend fun remove(key: K) = lock.withLock { items.remove(key); Unit }
    suspend fun clear() = lock.withLock { items.clear() }
    /** Removes every entry matching the predicate (e.g. keys starting with a prefix). */
    suspend fun removeIf(predicate: (K) -> Boolean) = lock.withLock { items.keys.filter(predicate).forEach { items.remove(it) } }
    suspend fun size(): Int = lock.withLock { items.values.count { it.expiresAt > now() } }

    /**
     * Fresh → returned at once; otherwise runs [loader] (once for all callers of the key), stores and returns it.
     * [staleIfError]: if the loader fails (except cancellation) and an expired value exists → that value is returned.
     */
    suspend fun getOrLoad(key: K, ttl: Duration = this.ttl, staleIfError: Boolean = false, loader: suspend () -> V): V {
        while (true) {
            var mine: CompletableDeferred<V>? = null
            var waitFor: CompletableDeferred<V>? = null
            val stale: V?
            lock.withLock {
                fresh(key)?.let { return it }
                stale = items[key]?.value
                val running = loading[key]
                if (running != null) waitFor = running else { mine = CompletableDeferred<V>().also { loading[key] = it } }
            }
            val w = waitFor
            if (w != null) {
                try { return w.await() } catch (e: CancellationException) {
                    if (!currentCoroutineContextActive()) throw e
                    continue // the loader was cancelled → retry, this time we load
                }
            }
            val d = mine!!
            try {
                val v = loader()
                lock.withLock { store(key, v, ttl); loading.remove(key) }
                d.complete(v)
                return v
            } catch (e: CancellationException) {
                lock.withLock { loading.remove(key) }; d.cancel(e); throw e
            } catch (e: Throwable) {
                lock.withLock { loading.remove(key) }; d.completeExceptionally(e)
                if (staleIfError && stale != null) return stale
                throw e
            }
        }
    }

    /** The value if fresh. Expired entries are KEPT (so [staleIfError] can use them) until the cache is full or they are overwritten. */
    private fun fresh(key: K): V? {
        val item = items[key] ?: return null
        if (item.expiresAt <= now()) return null
        items.remove(key); items[key] = item // move to the end = just used
        return item.value
    }

    private fun store(key: K, value: V, ttl: Duration) {
        items.remove(key); items[key] = Item(value, now() + ttl.inWholeMilliseconds)
        if (items.size > maxEntries) items.entries.removeAll { it.value.expiresAt <= now() } // full: drop expired entries first
        while (items.size > maxEntries) items.remove(items.keys.first())
    }
}

private suspend fun currentCoroutineContextActive(): Boolean = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]?.isActive ?: true
