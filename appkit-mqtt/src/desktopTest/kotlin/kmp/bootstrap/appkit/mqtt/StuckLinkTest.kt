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
 * Kết nối chết nửa vời (Recam, iPhone camera 2026-12-15): Wi-Fi chập, gói không đi mà mạng không báo lỗi, nên LỆNH GỬI treo
 * (publish của app đang giữ khoá ghi) và lệnh đọc chờ mãi. Trước đây bộ đếm keepalive cũng phải lấy khoá ghi để gửi PINGREQ nên
 * kẹt theo: client đứng ở Connected 7,5 giờ, không báo gì, không nối lại. Phải: phát hiện broker im lặng, đóng, nối lại.
 */
class StuckLinkTest {
    /** Lần nối đầu: CONNECT đi được, sau đó mọi lệnh gửi treo tới khi kết nối bị đóng; broker không gửi gì nữa. Lần sau: bình thường. */
    private class Link(private val stuck: Boolean, private val closeHangs: Boolean = false, private val deaf: Boolean = false) : MqttTransport {
        private val closed = CompletableDeferred<Unit>()
        private var acked = false
        private var sends = 0
        override suspend fun send(bytes: ByteArray) {
            if (stuck && sends++ >= 1) {
                // Lệnh gửi của nền tảng không nghe lệnh huỷ, đóng kết nối cũng không gỡ được (nó không bao giờ trả về).
                if (deaf) kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { CompletableDeferred<Unit>().await() }
                closed.await(); throw java.io.IOException("closed")
            }
        }
        override suspend fun receive(): ByteArray {
            if (!acked) { acked = true; return MqttCodec.encode(MqttPacket.ConnAck(false, 0)) }
            closed.await(); throw java.io.IOException("closed")
        }
        override suspend fun close() {
            // WebSocket (iOS, Ktor): close() gửi khung Close qua chính kết nối chết nên treo mãi; đọc/gửi chỉ thoát khi bị huỷ.
            if (stuck && closeHangs) kotlinx.coroutines.awaitCancellation()
            closed.complete(Unit)
        }
    }

    @Test fun aStuckSendDoesNotHideADeadLink() = deadLinkIsReplaced(closeHangs = false)

    /**
     * Recam, iPhone camera 2026-12-17: sau bản sửa trên, camera vẫn đứng ở Connected 18 giờ. Bộ canh thấy broker im lặng rồi gọi
     * close() của WebSocket, và close() treo (gửi khung Close qua kết nối chết): bộ canh kẹt luôn, không bao giờ báo lỗi.
     */
    @Test fun aCloseThatHangsDoesNotHideADeadLink() = deadLinkIsReplaced(closeHangs = true)

    /**
     * Recam, iPhone camera 2026-12-19, kit 0.2.3: kết nối thiết bị chết 39 giờ mà KHÔNG có cả dòng "disconnected". Bộ canh phát
     * hiện và đóng kết nối, nhưng lần nối chờ mọi việc con của nó dừng hẳn; một lệnh gửi (PINGREQ) không chịu dừng làm vòng nối
     * lại đứng mãi ở Connected. Phát hiện kết nối chết thì nối lại ngay, bỏ mặc việc con đang kẹt.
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
