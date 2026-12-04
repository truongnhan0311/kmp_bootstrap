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
 * Gom sự kiện (số đo, sự kiện sản phẩm…) để gửi theo lô, không chặn chỗ gọi:
 * - [add] chỉ xếp vào hàng (an toàn từ mọi luồng, kể cả iOS); hàng đầy [maxQueued] thì bỏ sự kiện CŨ NHẤT và đếm [dropped].
 * - [flush] gửi từng lô ≤ [maxBatch] tới khi hết hàng; [send] trả false (mất mạng, 5xx…) thì giữ nguyên lô để lần sau gửi lại.
 *   Hai lần flush không bao giờ chạy chồng nhau.
 * - [start] tự flush mỗi [interval], và ngay khi hàng đủ một lô.
 * Ném lỗi trong [send] được coi như false (giữ lại lô).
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

    /** Số sự kiện đang chờ gửi. */
    val pending: Int get() = queue.value.size

    /** Số sự kiện đã bỏ vì hàng đầy (không gửi được lâu). */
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

    /** Gửi hết hàng theo lô. Trả về số sự kiện đã gửi được; dừng ở lô đầu tiên gửi hỏng. */
    suspend fun flush(): Int = flushing.withLock {
        var sent = 0
        while (true) {
            val batch = queue.value.take(maxBatch)
            if (batch.isEmpty()) return sent
            val ok = try { send(batch) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { false }
            if (!ok) return sent
            // Chỉ bỏ đúng các phần tử vừa gửi: trong lúc gửi có thể có sự kiện mới vào cuối, hoặc phần đầu bị bỏ vì hàng đầy.
            queue.update { q -> if (q.size >= batch.size && q.subList(0, batch.size) == batch) q.drop(batch.size) else q.filterNot { it in batch } }
            sent += batch.size
        }
        @Suppress("UNREACHABLE_CODE") sent
    }

    /** Lấy hết hàng ra (vd lưu lại khi app sắp tắt). */
    fun drain(): List<T> = queue.getAndUpdate { emptyList() }

    /** Tự flush mỗi [interval] và ngay khi đủ một lô. Huỷ Job trả về để dừng. */
    fun start(scope: CoroutineScope, interval: Duration = 60.seconds): Job = scope.launch {
        launch { full.collect { if (it > 0 && pending >= maxBatch) flush() } }
        while (isActive) { delay(interval); flush() }
    }
}
