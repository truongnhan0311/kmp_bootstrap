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

/** An open connection to the broker: sends bytes, receives byte chunks (not necessarily whole packets). Broken or closed → throws. */
interface MqttTransport {
    suspend fun send(bytes: ByteArray)
    suspend fun receive(): ByteArray
    suspend fun close()
}

/** Opens a new connection; the client calls it on every reconnect. */
fun interface MqttConnector {
    suspend fun connect(): MqttTransport
}

/**
 * MQTT over WebSocket (`ws://` or `wss://`) with the `mqtt` subprotocol the standard requires. Runs on every platform with a Ktor engine
 * (desktop CIO, Android OkHttp, iOS Darwin); TLS by the engine. Port 443 is blocked by office/hotel networks less often than 1883/8883.
 * Pass your own [client] to set the engine, a proxy or certificates; it must install the [WebSockets] plugin.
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
            when (val frame = session.incoming.receive()) {   // channel closed → ClosedReceiveChannelException
                is Frame.Binary -> return frame.readBytes()
                is Frame.Close -> throw MqttProtocolException("websocket closed by server")
                is Frame.Text -> throw MqttProtocolException("text frame on an MQTT websocket")
                else -> Unit   // ping/pong handled by Ktor
            }
        }
    }

    /**
     * Closes politely (a Close frame) if possible, then CANCELS the session: on a dead link session.close() waits forever to send the Close frame, and
     * only cancelling releases pending reads/sends (a Recam iPhone camera sat at Connected for 18 hours, 2026-12-17).
     */
    override suspend fun close() {
        withTimeoutOrNull(500.milliseconds) { runCatching { session.close() } }
        session.cancel()
    }
}

/**
 * One packet is fully written before the next, PER connection. A write lock shared by all connections once let a send stuck on
 * an old dead connection (the lock was never released) block the new connection too: the client reconnected but could send nothing.
 */
internal class SerialTransport(private val inner: MqttTransport) : MqttTransport {
    private val writing = kotlinx.coroutines.sync.Mutex()
    override suspend fun send(bytes: ByteArray) = writing.withLock { inner.send(bytes) }
    override suspend fun receive(): ByteArray = inner.receive()
    override suspend fun close() = inner.close()
}
