package kmp.bootstrap.appkit

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration

/*
 * In-process timers (run while the app is open) — "timer" in two lines:
 *
 *     val timers = AppTimers()
 *     timers.after(5.seconds) { showHint() }                          // once
 *     val poll = timers.every(15.minutes, immediately = true) { sync() }   // repeating, never overlapping
 *     poll.cancel()
 *     val search = Debouncer(timers.scope, 300.milliseconds); search.submit { query(text) }   // called 300 ms after typing stops
 *
 * Work that must run WHEN THE APP IS CLOSED (reminders, notifications) belongs to appkit-reminder, not here.
 * Errors inside a block are only logged and the timer keeps running (one failed sync does not kill the loop).
 */
class TimerHandle internal constructor(private val job: Job) {
    val isActive: Boolean get() = job.isActive
    fun cancel() = job.cancel()
}

class AppTimers(val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)) {
    /** Runs [block] once after [delay]. */
    fun after(delay: Duration, block: suspend () -> Unit): TimerHandle = TimerHandle(scope.launch {
        delay(delay); runSafely("after", block)
    })

    /**
     * Runs [block] every [interval]. The next run starts only AFTER the previous one ends (no overlap), so a block slower than the period
     * does not pile up work. [immediately] = run once right away, then wait.
     */
    fun every(interval: Duration, immediately: Boolean = false, block: suspend () -> Unit): TimerHandle {
        require(interval.isPositive()) { "interval must be positive" }
        return TimerHandle(scope.launch {
            if (immediately) runSafely("every", block)
            while (true) { delay(interval); runSafely("every", block) }
        })
    }

    private suspend fun runSafely(what: String, block: suspend () -> Unit) {
        try { block() } catch (e: CancellationException) { throw e } catch (e: Throwable) { AppLog.w("timer", "$what task failed", e) }
    }

    /** Cancels every timer created by this object (when a screen closes/the app exits). */
    fun cancelAll() { scope.coroutineContext[Job]?.children?.forEach { it.cancel() } }
}

/** Collapses a burst of calls into ONE, after [delay] of quiet (search box, draft autosave). A new call cancels the pending one. */
class Debouncer(private val scope: CoroutineScope, private val delay: Duration) {
    private var pending: Job? = null
    fun submit(block: suspend () -> Unit) {
        pending?.cancel()
        pending = scope.launch { delay(delay); try { block() } catch (e: CancellationException) { throw e } catch (e: Throwable) { AppLog.w("timer", "debounced task failed", e) } }
    }
    fun cancel() { pending?.cancel(); pending = null }
}
