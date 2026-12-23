package kmp.bootstrap.appkit.webrtc

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import platform.UIKit.UIView
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/*
 * The real RtcPeer for iOS. libwebrtc (the Swift `WebRTC` package, github.com/stasel/WebRTC) is simpler from Swift than through cinterop, so Swift implements
 * the two interfaces below (the `SwiftRtcPeer.swift` sample is in docs/webrtc.md) and sets them once at startup:
 *
 *     IosRtc.shared.factory = WebRtcFactory()      // the Swift class in docs/webrtc.md; the framework must export appkit-webrtc
 *
 * Kotlin uses [IosRtcPeer] like any other RtcPeer (CallSession handles the order). The interfaces use callbacks, strings and numbers so Swift can implement them.
 */

/** One RTCPeerConnection on the Swift side. Every callback is called exactly once. */
interface SwiftRtcPeer {
    /** `sdp` or `error`. */
    fun createOffer(iceRestart: Boolean, done: (sdp: String?, error: String?) -> Unit)
    fun createAnswer(done: (sdp: String?, error: String?) -> Unit)
    /** [type] is "offer" or "answer"; a null `error` = success. */
    fun setLocal(type: String, sdp: String, done: (error: String?) -> Unit)
    fun setRemote(type: String, sdp: String, done: (error: String?) -> Unit)
    fun addCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int, done: (error: String?) -> Unit)
    /** The video view: the received picture (viewer) or the camera preview (camera). */
    fun videoView(): UIView?
    fun switchCamera()
    fun close()
    /** Sends a text message on the "ctrl" DataChannel; false if the channel is not open. */
    fun send(text: String): Boolean
    /** Camera: adds 0/90/180/270 degrees to the frame rotation tag. */
    fun setRotation(degrees: Int)
    /** Camera: zoom (AVCaptureDevice.videoZoomFactor, clamped by the device); returns the applied level. */
    fun setZoom(level: Double): Double
    /** Camera: captures again with the format closest to [width]×[height] at [fps] frames per second. */
    fun setVideoQuality(width: Int, height: Int, fps: Int)
    /** Viewer: attaches/detaches the microphone to the outgoing audio track (talkback). */
    fun setTalk(on: Boolean)
    /** Camera: plays the other side's audio on the speaker. */
    fun setPlayback(on: Boolean)
    /**
     * Camera: a JPEG of the next frame, upright, long side at most [maxSide], as base64 (a string is easy for Swift);
     * null if not a camera or no frame within 3 seconds.
     */
    fun snapshot(maxSide: Int, quality: Int, done: (jpegBase64: String?) -> Unit)
    /**
     * Camera: calls [onLuma] every [intervalMs] with a [width]×[height] luma image (Y plane, 1 byte per pixel) as base64;
     * `onLuma = null` to stop. Runs on the camera thread. Named differently from `sink` in [RtcPeer.setLumaTap]: the same name with a different type
     * makes Kotlin/Native rename the ObjC label to `sink_` and a Swift class writing `sink:` no longer matches.
     */
    fun setLumaTap(width: Int, height: Int, intervalMs: Long, onLuma: ((lumaBase64: String) -> Unit)?)
    /**
     * Camera: records a silent H.264 MP4 into [path] for at most [maxMs]; [done] is called once, a null `error` = the file is usable.
     * (The callback takes a string, not a Boolean: a Boolean lambda parameter becomes KotlinBoolean in Swift.) false if
     * it cannot start.
     */
    fun startRecording(path: String, maxMs: Long, done: (error: String?) -> Unit): Boolean
    fun stopRecording()
    /**
     * The `RTCPeerConnection.statistics` report as JSON `[{"id","type","ts","values":{…}}]` (ts = timestamp_us), calling [done]
     * exactly once (null on error). Named differently from `stats` in [RtcPeer]: see [setLumaTap].
     */
    fun readStats(done: (json: String?) -> Unit)
}

/** Swift reports events back to Kotlin. */
interface SwiftRtcListener {
    fun onCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int)
    /** End of candidates. */
    fun onGatheringComplete()
    /** "new", "connecting", "connected", "disconnected", "failed", "closed". */
    fun onConnectionState(state: String)
    /** A text message received on the "ctrl" DataChannel. */
    fun onMessage(text: String)
}

interface SwiftRtcFactory {
    /**
     * [iceJson]: an array `[{"urls":[…],"username":…,"credential":…}]` (username/credential as separate fields).
     * [sendCamera]: true = send the back camera + microphone (phone as a camera); false = receive video/audio only, with the "ctrl" DataChannel.
     */
    fun create(iceJson: String, sendCamera: Boolean, listener: SwiftRtcListener): SwiftRtcPeer
}

object IosRtc {
    @kotlin.concurrent.Volatile
    var factory: SwiftRtcFactory? = null
}

class IosRtcPeer(ice: List<IceServer>, sendCamera: Boolean) : RtcPeer {
    private val _events = MutableSharedFlow<PeerEvent>(extraBufferCapacity = 128)
    override val events: Flow<PeerEvent> = _events

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 64)
    override val messages: Flow<String> = _messages

    val swift: SwiftRtcPeer = (IosRtc.factory ?: error("IosRtc.shared.factory is not set (see docs/webrtc.md)"))
        .create(iceJson(ice), sendCamera, object : SwiftRtcListener {
            override fun onCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int) {
                _events.tryEmit(PeerEvent.LocalCandidate(IceCandidate(candidate, sdpMid, sdpMLineIndex)))
            }
            override fun onGatheringComplete() { _events.tryEmit(PeerEvent.LocalCandidate(IceCandidate(""))) }
            override fun onMessage(text: String) { _messages.tryEmit(text) }
            override fun onConnectionState(state: String) {
                _events.tryEmit(PeerEvent.StateChanged(when (state) {
                    "connecting" -> PeerState.Connecting
                    "connected" -> PeerState.Connected
                    "disconnected" -> PeerState.Disconnected
                    "failed" -> PeerState.Failed
                    "closed" -> PeerState.Closed
                    else -> PeerState.New
                }))
            }
        })

    override suspend fun createOffer(iceRestart: Boolean) = sdp(SdpType.Offer) { swift.createOffer(iceRestart, it) }
    override suspend fun createAnswer() = sdp(SdpType.Answer) { swift.createAnswer(it) }
    override suspend fun setLocalDescription(description: SessionDescription) = unit { swift.setLocal(description.type.wire, description.sdp, it) }
    override suspend fun setRemoteDescription(description: SessionDescription) = unit { swift.setRemote(description.type.wire, description.sdp, it) }
    override suspend fun addIceCandidate(candidate: IceCandidate) {
        if (candidate.isEnd) return
        unit { swift.addCandidate(candidate.candidate, candidate.sdpMid, candidate.sdpMLineIndex ?: 0, it) }
    }
    override fun close() = swift.close()
    override fun send(text: String): Boolean = swift.send(text)
    override fun setRotation(degrees: Int) = swift.setRotation(normalizeRotation(degrees))
    override fun setZoom(factor: Float): Float = swift.setZoom(factor.coerceIn(1f, MAX_ZOOM).toDouble()).toFloat()
    override fun setVideoQuality(width: Int, height: Int, fps: Int) = swift.setVideoQuality(width, height, fps)
    override fun setTalk(on: Boolean) = swift.setTalk(on)
    override fun setPlayback(on: Boolean) = swift.setPlayback(on)
    override suspend fun snapshotJpeg(maxSide: Int, quality: Int): ByteArray? = withTimeoutOrNull(SNAPSHOT_WAIT_MS) {
        suspendCancellableCoroutine { c -> swift.snapshot(maxSide, quality) { b64 -> if (c.isActive) c.resume(decodeJpeg(b64)) } }
    }
    override fun setLumaTap(width: Int, height: Int, intervalMs: Long, sink: ((ByteArray) -> Unit)?) =
        swift.setLumaTap(width, height, intervalMs, sink?.let { s -> { b64: String -> decodeLuma(b64, width, height)?.let(s) } })
    override fun startRecording(path: String, maxMs: Long, onDone: (Boolean) -> Unit): Boolean =
        swift.startRecording(path, maxMs) { error -> onDone(error == null) }
    override fun stopRecording() = swift.stopRecording()
    private val meter = StatsMeter()
    override suspend fun stats(): PeerStats? = withTimeoutOrNull(STATS_WAIT_MS) {
        suspendCancellableCoroutine<String?> { c -> swift.readStats { json -> if (c.isActive) c.resume(json) } }
    }?.let { json -> meter.read(StatsMeter.parseJson(json)) }

    private suspend fun sdp(type: SdpType, call: ((String?, String?) -> Unit) -> Unit): SessionDescription = suspendCancellableCoroutine { c ->
        call { sdp, error -> if (c.isActive) { if (sdp != null) c.resume(SessionDescription(type, sdp)) else c.resumeWithException(IllegalStateException(error ?: "sdp")) } }
    }

    private suspend fun unit(call: ((String?) -> Unit) -> Unit): Unit = suspendCancellableCoroutine { c ->
        call { error -> if (c.isActive) { if (error == null) c.resume(Unit) else c.resumeWithException(IllegalStateException(error)) } }
    }

    private val SdpType.wire get() = if (this == SdpType.Offer) "offer" else "answer"

    private fun iceJson(ice: List<IceServer>): String = ice.joinToString(",", "[", "]") { s ->
        buildString {
            append("{\"urls\":").append(s.urls.joinToString(",", "[", "]") { q(it) })
            s.username?.let { append(",\"username\":").append(q(it)) }
            s.credential?.let { append(",\"credential\":").append(q(it)) }
            append('}')
        }
    }

    private fun q(v: String) = "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
