package kmp.bootstrap.appkit.mqtt

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readBytes
import kotlinx.coroutines.cancel
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

/** Một kết nối đã mở tới broker: gửi byte, nhận từng mẩu byte (không nhất thiết trọn gói). Hỏng hay bị đóng → ném lỗi. */
interface MqttTransport {
    suspend fun send(bytes: ByteArray)
    suspend fun receive(): ByteArray
    suspend fun close()
}

/** Mở một kết nối mới; client gọi lại mỗi lần nối lại. */
fun interface MqttConnector {
    suspend fun connect(): MqttTransport
}

/**
 * MQTT qua WebSocket (`ws://` hoặc `wss://`), subprotocol `mqtt` như chuẩn yêu cầu. Chạy trên mọi nền tảng có engine Ktor
 * (desktop CIO, Android OkHttp, iOS Darwin); TLS do engine lo. Cổng 443 ít bị mạng công ty/khách sạn chặn hơn 1883/8883.
 * Truyền [client] riêng nếu muốn đặt engine, proxy hay chứng chỉ; nó phải cài plugin [WebSockets].
 */
class WebSocketConnector(
    private val url: String,
    private val client: HttpClient = HttpClient { install(WebSockets) },
) : MqttConnector {
    init { require(url.startsWith("ws://") || url.startsWith("wss://")) { "url must start with ws:// or wss://" } }

    override suspend fun connect(): MqttTransport {
        val session = client.webSocketSession(url) { header("Sec-WebSocket-Protocol", "mqtt") }
        return WebSocketTransport(session)
    }
}

private class WebSocketTransport(private val session: DefaultClientWebSocketSession) : MqttTransport {
    override suspend fun send(bytes: ByteArray) = session.send(Frame.Binary(true, bytes))

    override suspend fun receive(): ByteArray {
        while (true) {
            when (val frame = session.incoming.receive()) {   // kênh đóng → ClosedReceiveChannelException
                is Frame.Binary -> return frame.readBytes()
                is Frame.Close -> throw MqttProtocolException("websocket closed by server")
                is Frame.Text -> throw MqttProtocolException("text frame on an MQTT websocket")
                else -> Unit   // ping/pong do Ktor xử lý
            }
        }
    }

    /**
     * Đóng nhã nhặn (khung Close) nếu kịp, rồi HUỶ phiên: trên kết nối chết, session.close() chờ gửi khung Close mãi mãi, và
     * chỉ huỷ mới gỡ được lệnh đọc/gửi đang chờ (camera iPhone của Recam đứng ở Connected 18 giờ, 2026-12-17).
     */
    override suspend fun close() {
        withTimeoutOrNull(500.milliseconds) { runCatching { session.close() } }
        session.cancel()
    }
}

/**
 * Một gói ghi xong mới ghi gói khác, RIÊNG cho từng kết nối. Khoá ghi chung cho mọi kết nối từng làm một lệnh gửi treo trên
 * kết nối cũ đã chết (khoá không bao giờ được trả) chặn luôn kết nối mới: client nối lại được mà không gửi được gì.
 */
internal class SerialTransport(private val inner: MqttTransport) : MqttTransport {
    private val writing = kotlinx.coroutines.sync.Mutex()
    override suspend fun send(bytes: ByteArray) = writing.withLock { inner.send(bytes) }
    override suspend fun receive(): ByteArray = inner.receive()
    override suspend fun close() = inner.close()
}
