package kmp.bootstrap.appkit

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class EventBatcherTest {
    @Test fun sendsInBatchesInOrder() = runTest {
        val got = mutableListOf<List<Int>>()
        val b = EventBatcher<Int>(maxBatch = 3, maxQueued = 10) { got += it; true }
        (1..7).forEach(b::add)
        assertEquals(7, b.flush())
        assertEquals(listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7)), got)
        assertEquals(0, b.pending)
        assertEquals(0, b.flush())
    }

    @Test fun failedBatchIsKeptAndRetried() = runTest {
        var up = false
        val got = mutableListOf<Int>()
        val b = EventBatcher<Int>(maxBatch = 2, maxQueued = 10) { if (!up) error("offline"); got += it; true }
        (1..3).forEach(b::add)
        assertEquals(0, b.flush())
        assertEquals(3, b.pending)
        up = true
        assertEquals(3, b.flush())
        assertEquals(listOf(1, 2, 3), got)
    }

    @Test fun fullQueueDropsOldest() = runTest {
        val got = mutableListOf<Int>()
        val b = EventBatcher<Int>(maxBatch = 2, maxQueued = 4) { got += it; true }
        (1..6).forEach(b::add)
        assertEquals(2, b.dropped)
        b.flush()
        assertEquals(listOf(3, 4, 5, 6), got)
    }

    @Test fun eventsAddedWhileSendingAreNotLost() = runTest {
        val gate = CompletableDeferred<Unit>()
        val got = mutableListOf<Int>()
        val b = EventBatcher<Int>(maxBatch = 2, maxQueued = 10) { gate.await(); got += it; true }
        b.add(1); b.add(2)
        val f = async { b.flush() }
        runCurrent()
        b.add(3)                     // arrives while batch [1, 2] is being sent
        gate.complete(Unit)
        assertEquals(3, f.await())
        assertEquals(listOf(1, 2, 3), got)
    }

    @Test fun startFlushesOnTimerAndWhenFull() = runTest {
        val got = mutableListOf<List<Int>>()
        val b = EventBatcher<Int>(maxBatch = 3, maxQueued = 10) { got += it; true }
        val job = b.start(this, 60.seconds)
        b.add(1)
        advanceTimeBy(59.seconds); runCurrent()
        assertEquals(0, got.size, "not before the interval")
        advanceTimeBy(2.seconds); runCurrent()
        assertEquals(listOf(listOf(1)), got)
        b.add(2); b.add(3); b.add(4); runCurrent()
        assertEquals(listOf(2, 3, 4), got.last(), "a full batch goes out at once")
        job.cancel()
    }
}
