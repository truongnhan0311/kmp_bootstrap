package kmp.bootstrap.appkit.webrtc

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/*
 * STUN/TURN servers for one call. "TURN REST" style TURN credentials (RFC 7635 / coturn use-auth-secret):
 *   username   = "<expiry, Unix seconds>:<id>"     credential = base64(HMAC-SHA1(secret, username))
 * The expiry is in the username, so the app can read it without a separate server field. The username contains ':', so it MUST be passed
 * to the ICE library as a separate field, never in a URL like `turn:user:pass@host` (the library would split it wrongly).
 */
data class IceServer(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null,
    /** Expiry from the server (Unix milliseconds). When missing it is read from a TURN REST username. */
    val expiresAtMillis: Long? = null,
) {
    init {
        require(urls.isNotEmpty()) { "ice server needs at least one url" }
        urls.forEach { u ->
            require(u.startsWith("stun:") || u.startsWith("turn:") || u.startsWith("turns:")) { "ice url must start with stun:, turn: or turns: ($u)" }
            require('@' !in u) { "credentials must not be embedded in the url; use username/credential" }
        }
        if (urls.any { it.startsWith("turn") }) require(!username.isNullOrEmpty() && !credential.isNullOrEmpty()) { "turn server needs username and credential" }
    }

    /** Expiry (Unix milliseconds): the server's, or read from the TURN REST username; `null` if it never expires (STUN). */
    val expiresAt: Long? get() = expiresAtMillis ?: username?.let { turnRestExpiry(it) }

    val isTurn: Boolean get() = urls.any { it.startsWith("turn") }

    companion object {
        /** "1763366400:session-1" → 1763366400000. A username not in TURN REST form → `null`. */
        fun turnRestExpiry(username: String): Long? = username.substringBefore(':', "").toLongOrNull()?.times(1000)
    }
}

class IceConfig(val servers: List<IceServer>) {
    /** The earliest expiry among the servers (Unix milliseconds), `null` if none expires. */
    val expiresAt: Long? get() = servers.mapNotNull { it.expiresAt }.minOrNull()

    val hasRelay: Boolean get() = servers.any { it.isTurn }

    /** Still usable for at least [margin]? Long calls must re-fetch BEFORE expiry, because relays check again on every allocation refresh. */
    fun isFresh(nowMillis: Long = Clock.System.now().toEpochMilliseconds(), margin: Duration = 1.hours): Boolean =
        expiresAt?.let { nowMillis + margin.inWholeMilliseconds < it } ?: true

    companion object {
        /** Merges several lists (e.g. shared STUN + UDP relay + TCP/TLS relay), dropping duplicates, keeping order. */
        fun of(vararg lists: List<IceServer>) = IceConfig(lists.flatMap { it }.distinct())
    }
}

/**
 * Holds an [IceConfig] and re-fetches only when it is about to expire (or after [invalidate]). Concurrent [get] callers share one fetch.
 * Use it before creating a call and before every ICE restart.
 */
class IceConfigSource(
    private val fetch: suspend () -> IceConfig,
    private val margin: Duration = 1.hours,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val lock = Mutex()
    private var cached: IceConfig? = null

    suspend fun get(): IceConfig = lock.withLock {
        cached?.takeIf { it.isFresh(nowMillis(), margin) } ?: fetch().also { cached = it }
    }

    suspend fun invalidate() = lock.withLock { cached = null }
}
