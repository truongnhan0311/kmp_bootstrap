package kmp.bootstrap.appkit.mqtt

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * A half-dead connection (Recam, iPhone camera 2026-12-15): flaky Wi-Fi, packets do not flow but the network reports no error, so a SEND hangs
 * (an app publish holding the write lock) and reads wait forever. The keepalive counter used to need the write lock to send PINGREQ, so
 * it hung too: the client sat at Connected for 7.5 hours, reporting nothing, never reconnecting. Required: detect the silent broker, close, reconnect.
 */
class StuckLinkTest {
    /** First connection: CONNECT goes out, then every send hangs until the connection closes; the broker sends nothing more. Later: normal. */
    private class Link(private val stuck: Boolean, private val closeHangs: Boolean = false, private val deaf: Boolean = false) : MqttTransport {
        private val closed = CompletableDeferred<Unit>()
        private var acked = false
        private var sends = 0
        override suspend fun send(bytes: ByteArray) {
            if (stuck && sends++ >= 1) {
                // A platform send that ignores cancellation, and closing the connection does not release it either (it never returns).
                if (deaf) kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { CompletableDeferred<Unit>().await() }
                closed.await(); throw java.io.IOException("closed")
            }
        }
        override suspend fun receive(): ByteArray {
            if (!acked) { acked = true; return MqttCodec.encode(MqttPacket.ConnAck(false, 0)) }
            closed.await(); throw java.io.IOException("closed")
        }
        override suspend fun close() {
            // WebSocket (iOS, Ktor): close() sends a Close frame over the dead link and hangs forever; reads/sends exit only when cancelled.
            if (stuck && closeHangs) kotlinx.coroutines.awaitCancellation()
            closed.complete(Unit)
        }
    }

    @Test fun aStuckSendDoesNotHideADeadLink() = deadLinkIsReplaced(closeHangs = false)

    /**
     * Recam, iPhone camera 2026-12-17: after the fix above the camera still sat at Connected for 18 hours. The watchdog saw a silent broker and called
     * the WebSocket close(), and close() hung (sending a Close frame over the dead link): the watchdog got stuck and never reported an error.
     */
    @Test fun aCloseThatHangsDoesNotHideADeadLink() = deadLinkIsReplaced(closeHangs = true)

    /**
     * Recam, iPhone camera 2026-12-19, kit 0.2.3: the device link was dead for 39 hours WITHOUT even a "disconnected" line. The watchdog
     * detected it and closed the link, but the connection waited for all its child tasks to stop; a send (PINGREQ) that refused to stop kept the
     * reconnect loop at Connected forever. A dead link must reconnect at once, leaving stuck child tasks behind.
     */
    @Test fun aSendThatIgnoresCancellationDoesNotHideADeadLink() = deadLinkIsReplaced(closeHangs = true, deaf = true)

    private fun deadLinkIsReplaced(closeHangs: Boolean, deaf: Boolean = false) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val connects = AtomicInteger()
        val c = MqttClient(
            MqttOptions("cam", keepAlive = 1.seconds, backoffMin = 50.milliseconds, backoffMax = 100.milliseconds, connectTimeout = 2.seconds),
            { Link(stuck = connects.getAndIncrement() == 0, closeHangs = closeHangs, deaf = deaf) }, scope,
        )
        try {
            withTimeout(10.seconds) {
                c.start()
                c.awaitConnected()
                // The app publishes (a camera's report) just as the link dies: the send never returns and holds the write lock.
                // (deaf: the link's own PINGREQ is the send that never returns, a task of the connection itself.)
                if (!deaf) scope.launch { runCatching { c.publish("cam/out", "report", qos = 0) } }
                val w = c.state.first { it is MqttState.Waiting } as MqttState.Waiting
                assertEquals(MqttError.Kind.Timeout, w.lastError.kind, "reported as a silent broker: ${w.lastError}")
                c.awaitConnected()
                assertTrue(connects.get() >= 2, "connected again on a new link")
            }
        } finally {
            val stopped = kotlinx.coroutines.withTimeoutOrNull(5.seconds) { runCatching { c.stop() }; true }
            scope.cancel()
            assertTrue(stopped == true, "stop() returns even when close() hangs")
        }
    }
}
