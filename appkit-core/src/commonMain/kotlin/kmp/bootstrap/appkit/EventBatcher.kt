package kmp.bootstrap.appkit

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Batches events (metrics, product events…) for upload without blocking the caller:
 * - [add] only queues (safe from any thread, iOS included); a full queue ([maxQueued]) drops the OLDEST event and counts [dropped].
 * - [flush] sends batches of ≤ [maxBatch] until the queue is empty; when [send] returns false (offline, 5xx…) the batch is kept for later.
 *   Two flushes never overlap.
 * - [start] flushes every [interval], and as soon as a batch is full.
 * A throw inside [send] counts as false (the batch is kept).
 */
class EventBatcher<T>(
    private val maxBatch: Int = 50,
    private val maxQueued: Int = 500,
    private val send: suspend (List<T>) -> Boolean,
) {
    init { require(maxBatch in 1..maxQueued) { "need 1 <= maxBatch <= maxQueued" } }

    private val queue = MutableStateFlow<List<T>>(emptyList())
    private val _dropped = MutableStateFlow(0)
    private val flushing = Mutex()
    private val full = MutableStateFlow(0)

    /** Events waiting to be sent. */
    val pending: Int get() = queue.value.size

    /** Events dropped because the queue was full (could not send for a long time). */
    val dropped: Int get() = _dropped.value

    fun add(event: T) {
        var over = 0
        queue.update { q ->
            val next = q + event
            over = (next.size - maxQueued).coerceAtLeast(0)
            if (over > 0) next.drop(over) else next
        }
        if (over > 0) _dropped.update { it + over }
        if (queue.value.size >= maxBatch) full.update { it + 1 }
    }

    /** Sends the whole queue in batches. Returns the number of events sent; stops at the first failed batch. */
    suspend fun flush(): Int = flushing.withLock {
        var sent = 0
        while (true) {
            val batch = queue.value.take(maxBatch)
            if (batch.isEmpty()) return sent
            val ok = try { send(batch) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { false }
            if (!ok) return sent
            // Remove exactly the elements just sent: new events may have arrived at the end, or the head may have been dropped when full.
            queue.update { q -> if (q.size >= batch.size && q.subList(0, batch.size) == batch) q.drop(batch.size) else q.filterNot { it in batch } }
            sent += batch.size
        }
        @Suppress("UNREACHABLE_CODE") sent
    }

    /** Takes everything out of the queue (e.g. to store it when the app is about to close). */
    fun drain(): List<T> = queue.getAndUpdate { emptyList() }

    /** Flushes every [interval] and as soon as a batch is full. Cancel the returned Job to stop. */
    fun start(scope: CoroutineScope, interval: Duration = 60.seconds): Job = scope.launch {
        launch { full.collect { if (it > 0 && pending >= maxBatch) flush() } }
        while (isActive) { delay(interval); flush() }
    }
}
