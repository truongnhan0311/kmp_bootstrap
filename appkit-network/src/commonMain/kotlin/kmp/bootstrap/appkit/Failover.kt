package kmp.bootstrap.appkit

import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Server addresses in priority order (primary, then backups). Errors BEFORE reaching the server (DNS, connection, SSL)
 * try the next address; a working address is remembered, and the primary is tried again after [retryPrimaryAfter].
 * A single address = nothing happens.
 */
class Failover(private val source: () -> List<String>, private val retryPrimaryAfter: Duration = 15.minutes) {
    /** A fixed list (the common case). */
    constructor(baseUrls: List<String>, retryPrimaryAfter: Duration = 15.minutes) : this({ baseUrls }, retryPrimaryAfter)

    @Volatile private var active = 0
    @Volatile private var switchedAt: TimeMark? = null
    @Volatile private var known: List<String> = emptyList()

    /**
     * The CURRENT address list. The source may change at runtime (apps that let users type a server address): a change forgets the working
     * address and returns to the head of the new list — the session (tokens) is unrelated to addresses, so it stays.
     */
    val baseUrls: List<String> get() {
        val list = source()
        require(list.isNotEmpty()) { "at least one base URL is required" }
        if (list != known) { known = list; active = 0; switchedAt = null }

        return list
    }

    init { baseUrls }

    fun current(): String {
        val urls = baseUrls
        val mark = switchedAt
        if (active != 0 && mark != null && mark.elapsedNow() >= retryPrimaryAfter) { active = 0; switchedAt = null }
        return urls[active.coerceAtMost(urls.lastIndex)].trimEnd('/')
    }

    /** Is the absolute `url` under one of our server addresses? Used to NEVER send tokens to third-party URLs. */
    fun owns(url: String): Boolean = baseUrls.any { val base = it.trimEnd('/'); url == base || url.startsWith("$base/") }

    fun markWorking(url: String) {
        val i = baseUrls.indexOfFirst { it.trimEnd('/') == url }
        if (i < 0 || i == active) return
        active = i
        switchedAt = if (i == 0) null else TimeSource.Monotonic.markNow()
    }

    fun next(after: String): String {
        val i = baseUrls.indexOfFirst { it.trimEnd('/') == after }
        return baseUrls[(i + 1).mod(baseUrls.size)].trimEnd('/')
    }
}

/** An error that happened BEFORE the request reached the server — resending to another address is safe for every method. */
internal fun isUnreachableError(error: Throwable): Boolean {
    var e: Throwable? = error
    var depth = 0
    while (e != null && depth < 5) {
        val name = e::class.simpleName.orEmpty()
        val message = e.message.orEmpty()
        if (UNREACHABLE_CLASSES.any { name.contains(it) }) return true
        if (UNREACHABLE_MESSAGES.any { message.contains(it, ignoreCase = true) }) return true
        e = e.cause; depth++
    }
    return false
}

internal fun isTimeoutError(error: Throwable): Boolean =
    error::class.simpleName.orEmpty().contains("Timeout") || error.message.orEmpty().contains("timed out", ignoreCase = true)

private val UNREACHABLE_CLASSES = listOf("UnknownHost", "ConnectException", "NoRouteToHost", "ConnectTimeout", "SSLException", "SSLHandshake", "SSLPeerUnverified", "UnresolvedAddress")
private val UNREACHABLE_MESSAGES = listOf("Unable to resolve host", "No address associated with hostname", "Failed to connect", "Code=-1003", "Code=-1004", "Code=-1006", "Code=-1200", "Code=-1202", "hostname could not be found", "Could not connect to the server")
