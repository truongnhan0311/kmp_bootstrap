package kmp.bootstrap.appkit.webrtc

import kmp.bootstrap.appkit.AppLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

// ---------------------------------------------------------------- what the real WebRTC library must implement (Android, iOS)

enum class SdpType { Offer, Answer }

data class SessionDescription(val type: SdpType, val sdp: String)

/** One ICE candidate. An empty [candidate] = the other side finished gathering ("end-of-candidates"). */
data class IceCandidate(val candidate: String, val sdpMid: String? = null, val sdpMLineIndex: Int? = null) {
    val isEnd: Boolean get() = candidate.isEmpty()
}

enum class PeerState { New, Connecting, Connected, Disconnected, Failed, Closed }

sealed interface PeerEvent {
    data class LocalCandidate(val candidate: IceCandidate) : PeerEvent
    data class StateChanged(val state: PeerState) : PeerEvent
}

/**
 * One RTCPeerConnection, thinly wrapped. Implemented with each platform's WebRTC library. [events] must be a HOT flow (no replay)
 * emitting candidates as soon as they exist (trickle) and every connection-state change. [CallSession] handles the call order.
 */
interface RtcPeer {
    val events: Flow<PeerEvent>
    suspend fun createOffer(iceRestart: Boolean = false): SessionDescription
    suspend fun createAnswer(): SessionDescription
    suspend fun setLocalDescription(description: SessionDescription)
    suspend fun setRemoteDescription(description: SessionDescription)
    /** Real libraries throw when called before [setRemoteDescription]; [CallSession] keeps early candidates. */
    suspend fun addIceCandidate(candidate: IceCandidate)
    fun close()

    // ---- Control channel and media controls. They do nothing by default: fake peers, or platforms without support, still work.

    /** Text messages received on the "ctrl" DataChannel (the caller creates it, the answerer accepts it). A HOT flow. */
    val messages: Flow<String> get() = emptyFlow()

    /** Sends a text message on "ctrl". `false` if the channel is not open (or missing). */
    fun send(text: String): Boolean = false

    /**
     * Camera side: rotates the picture 0/90/180/270 degrees (phone upright, sideways, upside down). Only the frame rotation tag changes
     * (RTP video-orientation), so no re-encoding; receivers and the preview draw accordingly.
     */
    fun setRotation(degrees: Int) {}

    /** Camera side: zooms into the frame center (1 = none). Returns the applied level (clamped to the device's ability). */
    fun setZoom(factor: Float): Float = 1f

    /**
     * Camera side: changes resolution and frame rate while running (the device picks the closest format, e.g. 640×480@15 to
     * save battery, 1280×720@30 normally). The encoder follows the new frames, so no renegotiation is needed.
     */
    fun setVideoQuality(width: Int, height: Int, fps: Int) {}

    /**
     * Receiving side (viewer): talks to the other side (talkback, push to talk). The microphone opens only when [on] = true: the offer always has
     * an outgoing audio track with no microphone attached, so no renegotiation is needed. Needs microphone permission first.
     */
    fun setTalk(on: Boolean) {}

    /** Plays the other side's audio on the loudspeaker. Off by default. */
    fun setPlayback(on: Boolean) {}

    // ---- Snapshots, recording, stats (motion detection, photos, event clips, viewing info). Not available by default.

    /**
     * Camera side: calls [sink] with a [width]×[height] luma image (Y plane, 1 byte per pixel, rows packed) every [intervalMs].
     * `sink = null` to stop. [sink] runs on the camera thread: keep it fast (e.g. feed a MotionDetector and return).
     */
    fun setLumaTap(width: Int, height: Int, intervalMs: Long, sink: ((ByteArray) -> Unit)?) {}

    /** Camera side: a JPEG of the next frame, long side ≤ [maxSide], rotated per [setRotation]. null if unavailable. */
    suspend fun snapshotJpeg(maxSide: Int = 1280, quality: Int = 85): ByteArray? = null

    /**
     * Camera side: records camera frames as MP4 (H.264, no audio) into [path] for at most [maxMs] (or until [stopRecording]).
     * [onDone] is called once: true if the file is usable. Returns false if it cannot start (already recording, or the platform has no support).
     */
    fun startRecording(path: String, maxMs: Long, onDone: (Boolean) -> Unit): Boolean = false

    fun stopRecording() {}

    /** Connection stats: received video and (camera side) sent video; see [PeerStats]. null before any video. */
    suspend fun stats(): PeerStats? = null
}

/**
 * A snapshot of connection stats. RECEIVED video: [width]×[height], [fps], [kbps] (since the previous [RtcPeer.stats] call, 0 the first time),
 * [framesDecoded], [framesDropped], [freezes] (number of freezes), [packetsLost]/[packetsReceived], [jitterMs], [codec] ("H264", "VP8"…).
 * The candidate pair in use: [rttMs] (round trip), [path] "direct" (including LAN), "relay" (through TURN) or "" if unknown.
 * SENT video (camera side): [sent]. A send-only side has zero receive numbers.
 */
data class PeerStats(
    val width: Int, val height: Int, val fps: Double, val kbps: Int, val rttMs: Int?, val path: String,
    val framesDecoded: Long = 0, val framesDropped: Long = 0, val freezes: Int = 0,
    val packetsLost: Long = 0, val packetsReceived: Long = 0, val jitterMs: Int? = null, val codec: String = "",
    val sent: SendStats? = null,
) {
    /** Packet loss (%) since the session started. */
    val lossPct: Double get() = if (packetsLost + packetsReceived == 0L) 0.0 else packetsLost * 100.0 / (packetsLost + packetsReceived)
}

/** The maximum zoom [RtcPeer.setZoom] accepts: cropping the center beyond 4× breaks the picture. */
const val MAX_ZOOM = 4f

/** Snaps an angle to 0/90/180/270. */
fun normalizeRotation(degrees: Int): Int = ((degrees % 360 + 360) % 360) / 90 * 90

// ---------------------------------------------------------------- signaling channel (MQTT, WebSocket, REST… chosen by the app)

sealed interface SignalMessage {
    data class Description(val description: SessionDescription) : SignalMessage
    data class Candidate(val candidate: IceCandidate) : SignalMessage
    /** The other side ended; [reason] is a short code (e.g. "insecure_sdp", "hangup"). */
    data class Bye(val reason: String) : SignalMessage
}

/** The signaling path of ONE call. The app maps it to its own message format (e.g. the header+msg envelope of appkit-iot). */
interface Signaling {
    val incoming: Flow<SignalMessage>
    suspend fun send(message: SignalMessage)
}

// ---------------------------------------------------------------- call setup steps

enum class CallRole {
    /** The side creating the offer (viewer). Also handles ICE restarts. */
    Caller,
    /** The side answering (camera). */
    Callee,
}

/** Why the call ended. [code] matches the `error` field of session reports. */
enum class CallEnd(val code: String) {
    NoOffer("no_offer"), NoAnswer("no_answer"), IceTimeout("timeout"), NoPath("no_path"),
    InsecureSdp("insecure_sdp"), RemoteHangup("closed"), LocalHangup("closed"), Error("other"),
}

sealed interface CallState {
    data object Idle : CallState
    /** Exchanging offer/answer. */
    data object Signaling : CallState
    /** Answer received, waiting for ICE to connect. */
    data object Connecting : CallState
    data object Connected : CallState
    /** Connection lost, retrying (caller: ICE restart number [attempt]). */
    data class Reconnecting(val attempt: Int) : CallState
    data class Ended(val reason: CallEnd, val detail: String? = null) : CallState
}

data class CallTimeouts(
    /** Offer sent → answer received (and for the answerer: waiting for the first offer). */
    val answer: Duration = 10.seconds,
    /** Answer received → ICE `Connected`. */
    val ice: Duration = 20.seconds,
    /** `Disconnected` usually heals by itself (short signal changes); wait this long before an ICE restart. `Failed` restarts at once. */
    val disconnectedGrace: Duration = 3.seconds,
    /** Consecutive ICE restarts before giving up (`NoPath`). */
    val maxRestarts: Int = 2,
)

/**
 * The steps to connect ONE call, in exactly the order WebRTC requires, shared by every platform:
 *  - Caller: create offer → send → wait for the answer ([CallTimeouts.answer]) → wait for ICE ([CallTimeouts.ice]).
 *    A drop during the call: wait [CallTimeouts.disconnectedGrace], call [beforeIceRestart] (e.g. fetch new TURN), create an `iceRestart` offer.
 *  - Answerer: wait for the offer → check DTLS → answer; a new offer mid-call (ICE restart) gets a new answer.
 *  - Trickle: candidates are sent as soon as they exist, but only AFTER our own description went out; candidates arriving before the other side's description are kept.
 *  - SDP without a DTLS fingerprint is refused (sends Bye "insecure_sdp").
 */
class CallSession(
    private val role: CallRole,
    private val peer: RtcPeer,
    private val signaling: Signaling,
    private val scope: CoroutineScope,
    private val timeouts: CallTimeouts = CallTimeouts(),
    private val beforeIceRestart: suspend () -> Unit = {},
    private val name: String = "call",
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    private val _state = MutableStateFlow<CallState>(CallState.Idle)
    val state: StateFlow<CallState> = _state.asStateFlow()

    /** Time from [start] to the first `Connected`; `null` if never connected. */
    var setupTime: Duration? = null
        private set

    private val lock = Mutex()
    private val peerState = MutableStateFlow(PeerState.New)
    private var remoteSet = false
    private var localSent = false
    private val pendingRemote = mutableListOf<IceCandidate>()
    private val pendingLocal = mutableListOf<IceCandidate>()
    private var awaitingAnswer: CompletableDeferred<Unit>? = null
    private val firstOffer = CompletableDeferred<Unit>()
    private var job: Job? = null
    private var started = timeSource.markNow()

    fun start(): Job {
        job?.let { return it }
        started = timeSource.markNow()
        return scope.launch {
            try {
                coroutineScope {
                    // UNDISPATCHED: subscribe NOW, before createOffer/setLocalDescription. The event flow is hot:
                    // candidates emitted before anyone listens are lost for good and the call never connects.
                    launch(start = CoroutineStart.UNDISPATCHED) { peer.events.collect { onPeerEvent(it) } }
                    launch(start = CoroutineStart.UNDISPATCHED) { signaling.incoming.collect { onSignal(it) } }
                    if (role == CallRole.Caller) runCaller() else runCallee()
                }
            } catch (e: EndCall) {
                finish(e.reason, e.detail)
            } catch (e: kotlinx.coroutines.CancellationException) {
                finish(CallEnd.LocalHangup, null)
                throw e
            } catch (e: Throwable) {
                AppLog.w("webrtc", "$name failed: ${e::class.simpleName}: ${e.message}")
                finish(CallEnd.Error, e.message)
            }
        }.also { job = it }
    }

    /** Deliberate end: tells the other side (if possible), then closes. */
    suspend fun hangup(reason: String = "hangup") {
        if (_state.value is CallState.Ended) return
        runCatching { signaling.send(SignalMessage.Bye(reason)) }
        finish(CallEnd.LocalHangup, reason)
        job?.cancel()
    }

    // ---------------------------------------------------------------- caller

    private suspend fun runCaller() {
        _state.value = CallState.Signaling
        negotiate(iceRestart = false) ?: throw EndCall(CallEnd.NoAnswer)
        _state.value = CallState.Connecting
        if (!awaitConnected()) throw EndCall(CallEnd.IceTimeout)
        markConnected()
        var restarts = 0
        while (true) {
            val bad = peerState.first { it == PeerState.Disconnected || it == PeerState.Failed }
            if (bad == PeerState.Disconnected) {
                val recovered = withTimeoutOrNull(timeouts.disconnectedGrace) { peerState.first { it == PeerState.Connected } } != null
                if (recovered) continue
            }
            while (true) {
                if (restarts >= timeouts.maxRestarts) throw EndCall(CallEnd.NoPath, "gave up after $restarts ice restarts")
                restarts++
                _state.value = CallState.Reconnecting(restarts)
                AppLog.i("webrtc", "$name ice restart $restarts")
                beforeIceRestart()
                if (negotiate(iceRestart = true) != null && awaitConnected()) break
            }
            restarts = 0
            _state.value = CallState.Connected
        }
    }

    /** Creates + sends the offer, waits for the answer. `null` on timeout. */
    private suspend fun negotiate(iceRestart: Boolean): Unit? {
        val answered = CompletableDeferred<Unit>()
        val offer = peer.createOffer(iceRestart)
        if (!Sdp.hasDtlsFingerprint(offer.sdp)) throw EndCall(CallEnd.InsecureSdp, "local offer has no dtls fingerprint")
        lock.withLock { localSent = false; remoteSet = false; pendingRemote.clear(); awaitingAnswer = answered }
        peer.setLocalDescription(offer)
        signaling.send(SignalMessage.Description(offer))
        flushLocal()
        return withTimeoutOrNull(timeouts.answer) { answered.await() }
    }

    // ---------------------------------------------------------------- answerer

    private suspend fun runCallee() {
        _state.value = CallState.Signaling
        withTimeoutOrNull(timeouts.answer) { firstOffer.await() } ?: throw EndCall(CallEnd.NoOffer)
        _state.value = CallState.Connecting
        if (!awaitConnected()) throw EndCall(CallEnd.IceTimeout)
        markConnected()
        while (true) {   // the answerer never restarts by itself: it waits for the caller's new offer and gives up after too long
            peerState.first { it == PeerState.Disconnected || it == PeerState.Failed }
            _state.value = CallState.Reconnecting(0)
            val window = timeouts.disconnectedGrace + (timeouts.answer + timeouts.ice) * (timeouts.maxRestarts + 1)
            withTimeoutOrNull(window) { peerState.first { it == PeerState.Connected } } ?: throw EndCall(CallEnd.NoPath)
            _state.value = CallState.Connected
        }
    }

    private suspend fun answerOffer(offer: SessionDescription) {
        if (!Sdp.hasDtlsFingerprint(offer.sdp)) {
            runCatching { signaling.send(SignalMessage.Bye("insecure_sdp")) }
            throw EndCall(CallEnd.InsecureSdp, "remote offer has no dtls fingerprint")
        }
        peer.setRemoteDescription(offer)
        val early = lock.withLock { remoteSet = true; localSent = false; pendingRemote.toList().also { pendingRemote.clear() } }
        early.forEach { addRemote(it) }
        val answer = peer.createAnswer()
        peer.setLocalDescription(answer)
        signaling.send(SignalMessage.Description(answer))
        flushLocal()
        firstOffer.complete(Unit)
    }

    // ---------------------------------------------------------------- chung

    private suspend fun onSignal(m: SignalMessage) {
        when (m) {
            is SignalMessage.Bye -> throw EndCall(CallEnd.RemoteHangup, m.reason)
            is SignalMessage.Candidate -> {
                val now = lock.withLock { if (remoteSet) true else { pendingRemote += m.candidate; false } }
                if (now) addRemote(m.candidate)
            }
            is SignalMessage.Description -> when {
                role == CallRole.Callee && m.description.type == SdpType.Offer -> answerOffer(m.description)
                role == CallRole.Caller && m.description.type == SdpType.Answer -> {
                    val waiting = lock.withLock { awaitingAnswer } ?: return   // a stray answer (already timed out): ignore
                    if (!Sdp.hasDtlsFingerprint(m.description.sdp)) {
                        runCatching { signaling.send(SignalMessage.Bye("insecure_sdp")) }
                        throw EndCall(CallEnd.InsecureSdp, "remote answer has no dtls fingerprint")
                    }
                    peer.setRemoteDescription(m.description)
                    val early = lock.withLock { remoteSet = true; awaitingAnswer = null; pendingRemote.toList().also { pendingRemote.clear() } }
                    early.forEach { addRemote(it) }
                    waiting.complete(Unit)
                }
                else -> AppLog.w("webrtc", "$name ignored ${m.description.type} as $role")
            }
        }
    }

    private suspend fun onPeerEvent(e: PeerEvent) {
        when (e) {
            is PeerEvent.StateChanged -> peerState.value = e.state
            is PeerEvent.LocalCandidate -> {
                val now = lock.withLock { if (localSent) true else { pendingLocal += e.candidate; false } }
                if (now) signaling.send(SignalMessage.Candidate(e.candidate))
            }
        }
    }

    /** Broken candidates, or ones from a previous attempt (ICE restart) rejected by the library: ignored, never dropping the call. */
    private suspend fun addRemote(c: IceCandidate) {
        runCatching { peer.addIceCandidate(c) }.onFailure { AppLog.w("webrtc", "$name dropped remote candidate: ${it.message}") }
    }

    /** Our description went out: send the held candidates, and send directly from now on. */
    private suspend fun flushLocal() {
        val held = lock.withLock { localSent = true; pendingLocal.toList().also { pendingLocal.clear() } }
        held.forEach { signaling.send(SignalMessage.Candidate(it)) }
    }

    private suspend fun awaitConnected(): Boolean =
        withTimeoutOrNull(timeouts.ice) { peerState.first { it == PeerState.Connected } } != null

    private fun markConnected() {
        if (setupTime == null) setupTime = started.elapsedNow()
        _state.value = CallState.Connected
    }

    private suspend fun finish(reason: CallEnd, detail: String?) {
        if (_state.value is CallState.Ended) return
        // Close the peer BEFORE reporting Ended: whoever sees Ended (reopening the camera for a preview, a new session…) must find camera/microphone released.
        withContext(NonCancellable) { runCatching { peer.close() } }
        if (_state.value is CallState.Ended) return
        _state.value = CallState.Ended(reason, detail)
        AppLog.i("webrtc", "$name ended: ${reason.code}${detail?.let { " ($it)" } ?: ""}")
    }

    private class EndCall(val reason: CallEnd, val detail: String? = null) : Exception(reason.code)
}
