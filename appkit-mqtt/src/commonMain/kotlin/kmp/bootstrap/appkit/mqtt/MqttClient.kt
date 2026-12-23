package kmp.bootstrap.appkit.mqtt

import kmp.bootstrap.appkit.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** The longest wait for a connection to close (see `shut`). */
private val CLOSE_LIMIT = 1.seconds

/*
 * An MQTT 3.1.1 client that keeps itself connected:
 *   - start() and leave it: network drops, broker restarts, expired passwords… all reconnect, backing off 1s, 2s, 4s… up to 30s (±20%).
 *   - The password is a FUNCTION, called on EVERY connect (Tuya-style device passwords expire in 5 minutes; session tickets are single use).
 *   - subscribe(filter) returns a Flow: subscribed at the broker while someone listens, resubscribed after reconnect, unsubscribed when listening stops.
 *   - QoS 1 publish suspends until the broker acknowledges; if the link drops midway it is resent (DUP flag) after reconnecting → "at least once".
 *     Receivers must de-duplicate (appkit-iot DuplicateFilter).
 *   - stop() sends DISCONNECT, so the broker does NOT publish the Last Will; a real network loss makes it publish.
 * No QoS 2, no session kept between connections (cleanSession = true is the default and the tested mode).
 */
data class MqttOptions(
    val clientId: String,
    val username: String? = null,
    /** Called on every connect. Never logged. */
    val password: (suspend () -> String?)? = null,
    val keepAlive: Duration = 30.seconds,
    val cleanSession: Boolean = true,
    val will: MqttWill? = null,
    val connectTimeout: Duration = 10.seconds,
    val backoffMin: Duration = 1.seconds,
    val backoffMax: Duration = 30.seconds,
) {
    init {
        require(clientId.isNotEmpty() && clientId.encodeToByteArray().size <= 65535) { "clientId must not be empty" }
        require(keepAlive >= 1.seconds && keepAlive.inWholeSeconds <= 65535) { "keepAlive must be 1..65535 seconds" }
        require(backoffMin > Duration.ZERO && backoffMax >= backoffMin) { "need 0 < backoffMin <= backoffMax" }
    }
}

class MqttMessage(val topic: String, val payload: ByteArray, val qos: Int, val retain: Boolean, val dup: Boolean) {
    val text: String get() = payload.decodeToString()
    override fun toString() = "MqttMessage($topic, ${payload.size} bytes, qos=$qos, retain=$retain)"
}

/** Why the connection failed. [code] is the CONNACK code when the broker refused (4 = bad user/password, 5 = not authorized). */
class MqttError(val kind: Kind, message: String, val code: Int? = null) : Exception(message) {
    enum class Kind { Network, Refused, Protocol, Timeout }
    val badCredentials: Boolean get() = kind == Kind.Refused && (code == 4 || code == 5)
}

/** publish/stop called after the client stopped, or a QoS 0 publish while disconnected. */
class MqttNotConnectedException(message: String) : Exception(message)

sealed interface MqttState {
    data object Idle : MqttState
    data class Connecting(val attempt: Int) : MqttState
    data object Connected : MqttState
    /** Waiting to reconnect after [lastError]; [attempt] consecutive failures. */
    data class Waiting(val attempt: Int, val retryIn: Duration, val lastError: MqttError) : MqttState
    data object Stopped : MqttState
}

class MqttClient(
    private val options: MqttOptions,
    private val connector: MqttConnector,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val random: Random = Random.Default,
) {
    private val _state = MutableStateFlow<MqttState>(MqttState.Idle)
    val state: StateFlow<MqttState> = _state.asStateFlow()

    private val incoming = MutableSharedFlow<MqttMessage>(extraBufferCapacity = 256)
    private val lock = Mutex()                      // guards the tables below
    private var transport: MqttTransport? = null   // fully connected (after CONNACK): used for sending
    private var opening: MqttTransport? = null     // opening/waiting for CONNACK: only so stop() can close it
    private val subscriptions = LinkedHashMap<String, Sub>()
    private val pending = LinkedHashMap<Int, Pending>()
    private var nextId = 0
    private var loop: Job? = null
    private var stopped = false

    private class Sub(val qos: Int, var listeners: Int)
    private class Pending(val packet: MqttPacket.Publish, val done: CompletableDeferred<Unit>)

    /** Starts connecting (and reconnecting). Calling it again is harmless. */
    fun start() {
        if (loop != null) return
        loop = scope.launch { run() }
    }

    /** Deliberate disconnect: sends DISCONNECT (the broker does not publish the Last Will), cancels pending publishes. The client cannot be reused. */
    suspend fun stop() {
        stopped = true
        val (t, half) = lock.withLock { transport to opening }
        if (t != null) {
            // Time-limited: on a half-dead connection another send may hold the write lock forever (stop() used to hang with it).
            runCatching { withTimeoutOrNull(1.seconds) { t.send(MqttCodec.encode(MqttPacket.Disconnect)) } }
            t.shut()   // a blocking read (TCP) only exits when the connection closes; cancelling the coroutine is not enough
        }
        half?.shut()   // waiting for CONNACK: close it now instead of waiting for connectTimeout
        loop?.cancel(); loop?.join()
        lock.withLock {
            pending.values.forEach { it.done.completeExceptionally(MqttNotConnectedException("client stopped")) }
            pending.clear()
        }
        _state.value = MqttState.Stopped
    }

    /** Waits until connected (or [timeout] → TimeoutCancellationException). */
    suspend fun awaitConnected(timeout: Duration = 30.seconds) {
        withTimeout(timeout) { state.first { it == MqttState.Connected || it == MqttState.Stopped } }
        if (state.value == MqttState.Stopped) throw MqttNotConnectedException("client stopped")
    }

    /**
     * QoS 0: sent at once if connected, otherwise throws [MqttNotConnectedException].
     * QoS 1: suspends until the broker acknowledges, across reconnects; cancelling the caller stops waiting (the message may already be out).
     */
    suspend fun publish(topic: String, payload: ByteArray, qos: Int = 1, retain: Boolean = false) {
        require(qos in 0..1) { "qos must be 0 or 1" }
        require(topic.isNotEmpty() && '+' !in topic && '#' !in topic) { "topic must not be empty or contain wildcards" }
        if (stopped) throw MqttNotConnectedException("client stopped")
        if (qos == 0) {
            val t = lock.withLock { transport } ?: throw MqttNotConnectedException("not connected")
            t.send(MqttCodec.encode(MqttPacket.Publish(topic, payload, 0, retain)))
            return
        }
        val (entry, t) = lock.withLock {
            val id = newId()
            Pending(MqttPacket.Publish(topic, payload, 1, retain, false, id), CompletableDeferred()).also { pending[id] = it } to transport
        }
        if (t != null) runCatching { t.send(MqttCodec.encode(entry.packet)) }   // on error: resent after reconnecting
        try {
            entry.done.await()
        } finally {
            lock.withLock { pending.remove(entry.packet.packetId) }
        }
    }

    suspend fun publish(topic: String, text: String, qos: Int = 1, retain: Boolean = false) =
        publish(topic, text.encodeToByteArray(), qos, retain)

    /**
     * Incoming messages matching [filter]. Subscribed at the broker when the Flow starts being collected, unsubscribed when the last collector stops.
     * Several listeners on the same filter share one subscription.
     */
    fun subscribe(filter: String, qos: Int = 1): Flow<MqttMessage> {
        require(MqttTopic.isValidFilter(filter)) { "invalid topic filter: $filter" }
        require(qos in 0..1) { "qos must be 0 or 1" }
        return incoming
            .onSubscription { addListener(filter, qos) }
            .onCompletion { withContext(NonCancellable) { removeListener(filter) } }
            .filter { MqttTopic.matches(filter, it.topic) }
    }

    // ---------------------------------------------------------------- internals

    private fun newId(): Int { nextId = nextId % 65535 + 1; while (pending.containsKey(nextId)) nextId = nextId % 65535 + 1; return nextId }

    private suspend fun addListener(filter: String, qos: Int) {
        val t = lock.withLock {
            val s = subscriptions[filter]
            if (s != null) { s.listeners++; return }
            subscriptions[filter] = Sub(qos, 1)
            transport?.let { it to newId() }
        } ?: return
        runCatching { t.first.send(MqttCodec.encode(MqttPacket.Subscribe(t.second, listOf(filter to qos)))) }
    }

    private suspend fun removeListener(filter: String) {
        val t = lock.withLock {
            val s = subscriptions[filter] ?: return
            if (--s.listeners > 0) return
            subscriptions.remove(filter)
            transport?.let { it to newId() }
        } ?: return
        runCatching { t.first.send(MqttCodec.encode(MqttPacket.Unsubscribe(t.second, listOf(filter)))) }
    }

    private suspend fun run() {
        var failures = 0
        while (!stopped) {
            _state.value = MqttState.Connecting(failures)
            val error: MqttError = try {
                session { failures = 0 }
                MqttError(MqttError.Kind.Network, "connection closed")
            } catch (e: CancellationException) {
                throw e
            } catch (e: MqttError) {
                e
            } catch (e: MqttProtocolException) {
                MqttError(MqttError.Kind.Protocol, e.message ?: "protocol error")
            } catch (e: Throwable) {
                MqttError(MqttError.Kind.Network, e.message ?: e::class.simpleName ?: "network error")
            }
            if (stopped) break
            failures++
            val wait = backoff(failures)
            AppLog.w("mqtt", "disconnected (${error.kind}${error.code?.let { " code=$it" } ?: ""}): ${error.message}; retry in $wait")
            _state.value = MqttState.Waiting(failures, wait, error)
            delay(wait)
        }
    }

    /** One connection: open, CONNECT, resubscribe, resend pending QoS 1, then read until it breaks. */
    private suspend fun session(onConnected: () -> Unit) {
        val t = try {
            SerialTransport(withTimeout(options.connectTimeout) { connector.connect() })
        } catch (e: CancellationException) {
            if (stopped) throw e
            throw MqttError(MqttError.Kind.Timeout, "connect timed out")
        }
        val decoder = MqttCodec.Decoder()
        try {
            lock.withLock { opening = t }
            if (stopped) throw CancellationException("client stopped")
            val connect = MqttPacket.Connect(
                options.clientId, options.username, options.password?.invoke(),
                options.keepAlive.inWholeSeconds.toInt(), options.cleanSession, options.will,
            )
            t.send(MqttCodec.encode(connect))
            val ack = closingAfter(t, options.connectTimeout, "no CONNACK") { readPacket(t, decoder) }
            if (ack !is MqttPacket.ConnAck) throw MqttError(MqttError.Kind.Protocol, "expected CONNACK, got $ack")
            if (ack.returnCode != 0) throw MqttError(MqttError.Kind.Refused, "connection refused", ack.returnCode)

            val (subs, resend) = lock.withLock {
                transport = t
                subscriptions.map { (f, s) -> f to s.qos } to pending.values.map { it.packet.copy(dup = true) }
            }
            if (subs.isNotEmpty()) t.send(MqttCodec.encode(MqttPacket.Subscribe(lock.withLock { newId() }, subs)))
            resend.forEach { t.send(MqttCodec.encode(it)) }
            onConnected()
            _state.value = MqttState.Connected
            AppLog.i("mqtt", "connected as ${options.clientId}")

            val clock = TimeSource.Monotonic
            var lastIn = clock.markNow()
            var lastOut = clock.markNow()
            // The connection ends when ONE of the tasks below fails; the reconnect loop does NOT wait for the others to stop. A platform send
            // may ignore cancellation (Recam iPhone camera 2026-12-19, kit 0.2.3: the watchdog had closed the link but the connection
            // waited forever on a stuck PINGREQ, sitting at Connected for 39 hours without even a "disconnected" line). Stuck tasks are cancelled and left behind.
            val ended = CompletableDeferred<Throwable>()
            val tasks = Job()
            val conn = CoroutineScope(currentCoroutineContext().minusKey(Job) + tasks)
            val step = (options.keepAlive / 4).coerceAtLeast(100.milliseconds)
            // A SEPARATE silence watchdog that never takes the write lock: a half-dead connection makes sends hang (an app publish holding
            // the lock, or the PINGREQ itself). Closing the connection releases sends/reads that obey; those that do not are left behind (above).
            conn.launch {
                while (true) {
                    delay(step)
                    if (lastIn.elapsedNow() > options.keepAlive * 1.5) {
                        ended.complete(MqttError(MqttError.Kind.Timeout, "broker silent for ${options.keepAlive * 1.5}"))
                        t.shut()
                        return@launch
                    }
                }
            }
            conn.launch {
                try {
                    while (true) {
                        delay(step)
                        if (lastOut.elapsedNow() >= options.keepAlive) {
                            lastOut = clock.markNow()
                            t.send(MqttCodec.encode(MqttPacket.PingReq))
                        }
                    }
                } catch (e: Throwable) {
                    ended.complete(lost(e))
                }
            }
            conn.launch {
                try {
                    while (true) {
                        val p = readPacket(t, decoder)
                        lastIn = clock.markNow()
                        handle(t, p)
                    }
                } catch (e: Throwable) {
                    ended.complete(lost(e))
                }
            }
            val cause = try {
                ended.await()
            } finally {
                tasks.cancel()
                // No join: a task that refuses to stop would hold this connection forever. Only logged, to learn whether it happens on real devices.
                scope.launch {
                    if (withTimeoutOrNull(5.seconds) { tasks.join() } == null) AppLog.w("mqtt", "tasks of a closed connection still running after 5s (${options.clientId})")
                }
            }
            throw cause
        } finally {
            withContext(NonCancellable) {
                lock.withLock { if (transport === t) transport = null; if (opening === t) opening = null }
                t.shut()
            }
        }
    }

    /**
     * A task failure inside a connection. A cancellation arriving BEFORE the connection ends comes from the link (Ktor cancels a dead WebSocket session),
     * not from someone stopping the client: turn it into a network error, otherwise the reconnect loop thinks it was cancelled and stops for good.
     */
    private fun lost(e: Throwable): Throwable =
        if (e is CancellationException) MqttError(MqttError.Kind.Network, "connection cancelled: ${e.message}") else e

    /**
     * A time-limited close that never hangs the caller: a WebSocket close() sends a Close frame over the dead link and waits forever.
     * The silence watchdog used to get stuck here and never report an error (a Recam iPhone camera sat at Connected for 18 hours, 2026-12-17).
     */
    private suspend fun MqttTransport.shut() {
        withContext(NonCancellable) { withTimeoutOrNull(CLOSE_LIMIT) { runCatching { close() } } }
    }

    /** Like withTimeout but CLOSES the connection on timeout: a blocking read (TCP socket) cannot be cancelled any other way. */
    private suspend fun <T> closingAfter(t: MqttTransport, limit: Duration, what: String, block: suspend () -> T): T = coroutineScope {
        var fired = false
        val watchdog = launch {
            delay(limit); fired = true; t.shut()
            throw MqttError(MqttError.Kind.Timeout, what)   // close() did not release the read (dead WebSocket): cancel the whole block
        }
        try {
            block()
        } catch (e: Throwable) {
            if (fired && e !is CancellationException) throw MqttError(MqttError.Kind.Timeout, what)
            throw e
        } finally {
            watchdog.cancel()
        }
    }

    private suspend fun readPacket(t: MqttTransport, decoder: MqttCodec.Decoder): MqttPacket {
        while (true) {
            decoder.next()?.let { return it }
            decoder.feed(t.receive())
        }
    }

    private suspend fun handle(t: MqttTransport, p: MqttPacket) {
        when (p) {
            is MqttPacket.Publish -> {
                incoming.emit(MqttMessage(p.topic, p.payload, p.qos, p.retain, p.dup))
                if (p.qos == 1) t.send(MqttCodec.encode(MqttPacket.PubAck(p.packetId!!)))
            }
            is MqttPacket.PubAck -> lock.withLock { pending[p.packetId]?.done?.complete(Unit) }
            is MqttPacket.SubAck -> if (p.returnCodes.any { it == 0x80 }) AppLog.w("mqtt", "broker refused a subscription (packet ${p.packetId})")
            is MqttPacket.UnsubAck, MqttPacket.PingResp -> Unit
            else -> throw MqttError(MqttError.Kind.Protocol, "unexpected packet from broker: $p")
        }
    }

    private fun backoff(failures: Int): Duration {
        val base = options.backoffMin * (1 shl (failures - 1).coerceAtMost(16)).toDouble()
        val capped = if (base > options.backoffMax) options.backoffMax else base
        return capped * (0.8 + random.nextDouble() * 0.4)
    }
}
