package kmp.bootstrap.appkit.webrtc

import android.content.Context
import android.media.AudioManager
import java.nio.ByteBuffer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.MediaConstraints
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import org.webrtc.IceCandidate as RtcIce
import org.webrtc.SessionDescription as RtcSdp

/*
 * The real RtcPeer for Android, on Google's libwebrtc (io.getstream:stream-webrtc-android, org.webrtc API).
 *
 *     val rtc = AndroidRtc.get(context)                                    // once for the whole app (EGL + factory)
 *     val cam = AndroidRtcPeer(rtc, ice, PeerMedia.SendCamera())          // phone as a camera: sends video + audio
 *     val view = AndroidRtcPeer(rtc, ice, PeerMedia.Receive())            // viewer: receive only
 *     view.remoteVideo.collect { track -> track?.addSink(renderer) }      // renderer = rtc.newRenderer(context)
 *
 * Needs CAMERA (+ RECORD_AUDIO for audio) permission before building SendCamera. Unified Plan; the caller creates the "ctrl" DataChannel
 * so the SDP has an application section (Recam PROTOCOL). Hardware encoding when the device has it (DefaultVideoEncoderFactory).
 */

/** A peer's media. */
sealed interface PeerMedia {
    /** Sends the camera (back camera by default, since old phones are set up facing the room) and microphone; receives nothing. */
    data class SendCamera(val front: Boolean = false, val width: Int = 1280, val height: Int = 720, val fps: Int = 30, val audio: Boolean = true) : PeerMedia
    /** Receives video (and audio) only. The caller (viewer) also creates the "ctrl" DataChannel. */
    data class Receive(val audio: Boolean = true) : PeerMedia
}

/** Shared EGL + PeerConnectionFactory (created once, kept for the app's lifetime). */
class AndroidRtc private constructor(val context: Context) {
    val egl: EglBase = EglBase.create()
    val factory: PeerConnectionFactory

    init {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .setAudioDeviceModule(JavaAudioDeviceModule.builder(context).createAudioDeviceModule())
            .createPeerConnectionFactory()
    }

    private var speakers = 0
    private var savedMode = AudioManager.MODE_NORMAL

    /** Routes audio to the loudspeaker (communication mode, speakerphone) while at least one peer needs it; restores it afterwards. */
    @Synchronized
    fun speaker(on: Boolean) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        speakers = (speakers + if (on) 1 else -1).coerceAtLeast(0)
        if (on && speakers == 1) {
            savedMode = am.mode
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION") am.isSpeakerphoneOn = true
        } else if (!on && speakers == 0) {
            @Suppress("DEPRECATION") am.isSpeakerphoneOn = false
            am.mode = savedMode
        }
    }

    private var camera: SharedCamera? = null

    /** Takes the shared camera (opening it if needed). Every [acquireCamera] needs one [releaseCamera]. */
    @Synchronized
    internal fun acquireCamera(spec: PeerMedia.SendCamera): SharedCamera =
        (camera ?: SharedCamera(this, spec).also { camera = it }).also { it.refs++ }

    @Synchronized
    internal fun releaseCamera(cam: SharedCamera) {
        if (camera !== cam) return
        if (--cam.refs <= 0) { camera = null; cam.dispose() }
    }

    /** A video View. Attach with `track.addSink(renderer)`; call `renderer.release()` when done. */
    fun newRenderer(context: Context): SurfaceViewRenderer = SurfaceViewRenderer(context).apply {
        init(egl.eglBaseContext, null)
        setEnableHardwareScaler(true)
    }

    companion object {
        @Volatile private var instance: AndroidRtc? = null
        fun get(context: Context): AndroidRtc = instance ?: synchronized(this) { instance ?: AndroidRtc(context.applicationContext).also { instance = it } }
    }
}

class AndroidRtcPeer(private val rtc: AndroidRtc, ice: List<IceServer>, private val media: PeerMedia) : RtcPeer {
    private val _events = MutableSharedFlow<PeerEvent>(extraBufferCapacity = 128)
    override val events: Flow<PeerEvent> = _events

    private val _remoteVideo = MutableStateFlow<VideoTrack?>(null)
    /** The received video (viewer). */
    val remoteVideo: StateFlow<VideoTrack?> = _remoteVideo.asStateFlow()
    /** This device's own camera video (the preview on the "Camera running" screen). */
    var localVideo: VideoTrack? = null; private set

    private var camera: SharedCamera? = null
    private var audio: AudioTrack? = null
    @Volatile private var ctrl: DataChannel? = null
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 64)
    override val messages: Flow<String> = _messages
    private var talkTx: RtpTransceiver? = null
    private var talkSource: AudioSource? = null
    private var talkTrack: AudioTrack? = null
    @Volatile private var remoteAudio: AudioTrack? = null
    @Volatile private var playback = false
    @Volatile private var closed = false
    @Volatile private var ownsTap = false
    private val meter = StatsMeter()

    private val pc: PeerConnection

    init {
        val servers = ice.map { s ->
            PeerConnection.IceServer.builder(s.urls).apply {
                s.username?.let { setUsername(it) }   // a separate field: the TURN REST username contains ':'
                s.credential?.let { setPassword(it) }
            }.createIceServer()
        }
        val config = PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }
        pc = rtc.factory.createPeerConnection(config, Observer()) ?: error("createPeerConnection failed")
        when (media) {
            is PeerMedia.SendCamera -> startCamera(media)
            is PeerMedia.Receive -> {
                pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY))
                // Audio: SEND_RECV without a microphone (talkback attaches it later with setTalk, no renegotiation; the microphone stays closed until then).
                if (media.audio) talkTx = pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                    RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV))
                watch(pc.createDataChannel("ctrl", DataChannel.Init().apply { ordered = true }))
            }
        }
    }

    private fun startCamera(m: PeerMedia.SendCamera) {
        // One camera shared by every peer (Android lets only one place open it); rotation/zoom/quality belong to the camera, not the peer.
        val cam = rtc.acquireCamera(m)
        camera = cam
        val video = cam.track
        localVideo = video
        // addTrack, NOT addTransceiver: the camera is the answerer, and when applying the other side's offer only transceivers created by addTrack
        // are matched to the offer's m-lines (per JSEP). Offer recvonly ∩ sendrecv → answer sendonly.
        pc.addTrack(video, listOf("cam"))
        if (m.audio) {
            val track = rtc.factory.createAudioTrack("audio0", rtc.factory.createAudioSource(MediaConstraints()))
            audio = track
            pc.addTrack(track, listOf("cam"))
        }
    }

    /** Switches between front/back cameras (SendCamera only). */
    fun switchCamera() { camera?.switchCamera() }

    /** Lowers/raises the sending quality (PROTOCOL tiers T1–T3) without renegotiation. */
    override fun setVideoQuality(width: Int, height: Int, fps: Int) { camera?.setQuality(width, height, fps) }

    override fun setRotation(degrees: Int) { camera?.rotation = normalizeRotation(degrees) }

    override fun setZoom(factor: Float): Float = factor.coerceIn(1f, MAX_ZOOM).also { camera?.zoom = it }

    override fun setLumaTap(width: Int, height: Int, intervalMs: Long, sink: ((ByteArray) -> Unit)?) {
        val c = camera ?: return
        if (closed) return
        c.setLumaTap(width, height, intervalMs, sink)
        ownsTap = sink != null
    }

    override suspend fun snapshotJpeg(maxSide: Int, quality: Int): ByteArray? =
        camera?.takeIf { !closed }?.let { kotlinx.coroutines.withTimeoutOrNull(3000) { it.snapshot(maxSide, quality) } }

    override fun startRecording(path: String, maxMs: Long, onDone: (Boolean) -> Unit): Boolean =
        camera?.takeIf { !closed }?.startRecording(path, maxMs, onDone) ?: false

    override fun stopRecording() { camera?.stopRecording() }

    override suspend fun stats(): PeerStats? {
        if (closed) return null
        val report = suspendCancellableCoroutine<org.webrtc.RTCStatsReport> { cont -> pc.getStats { if (cont.isActive) cont.resume(it) } }
        return meter.read(report.statsMap.values.map { StatEntry(it.id, it.type, it.timestampUs / 1000, it.members) })
    }

    override fun setTalk(on: Boolean) {
        val tx = talkTx ?: return
        if (closed) return
        if (on) {
            val t = talkTrack ?: rtc.factory.createAudioTrack("talk0", rtc.factory.createAudioSource(MediaConstraints()).also { talkSource = it })
                .also { talkTrack = it }
            tx.sender.setTrack(t, false)
        } else {
            tx.sender.setTrack(null, false)   // the microphone closes when nothing is sent
        }
    }

    override fun setPlayback(on: Boolean) {
        if (playback == on) return
        playback = on
        remoteAudio?.setEnabled(on)
        rtc.speaker(on)
    }

    override fun send(text: String): Boolean {
        val dc = ctrl ?: return false
        if (closed || dc.state() != DataChannel.State.OPEN) return false
        return dc.send(DataChannel.Buffer(ByteBuffer.wrap(text.encodeToByteArray()), false))
    }

    private fun watch(dc: DataChannel) {
        ctrl = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previous: Long) = Unit
            override fun onStateChange() = Unit
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (buffer.binary) return
                val bytes = ByteArray(buffer.data.remaining()).also { buffer.data.get(it) }
                _messages.tryEmit(bytes.decodeToString())
            }
        })
    }

    /** Mutes/unmutes the camera side's audio. */
    fun setAudioEnabled(on: Boolean) { audio?.setEnabled(on) }

    override suspend fun createOffer(iceRestart: Boolean): SessionDescription {
        val c = MediaConstraints().apply { if (iceRestart) mandatory += MediaConstraints.KeyValuePair("IceRestart", "true") }
        return create { pc.createOffer(it, c) }
    }

    override suspend fun createAnswer(): SessionDescription = create { pc.createAnswer(it, MediaConstraints()) }

    override suspend fun setLocalDescription(description: SessionDescription) = set { pc.setLocalDescription(it, description.toRtc()) }

    override suspend fun setRemoteDescription(description: SessionDescription) = set { pc.setRemoteDescription(it, description.toRtc()) }

    override suspend fun addIceCandidate(candidate: IceCandidate) {
        if (candidate.isEnd) return
        val ok = pc.addIceCandidate(RtcIce(candidate.sdpMid ?: "0", candidate.sdpMLineIndex ?: 0, candidate.candidate))
        check(ok) { "candidate rejected" }
    }

    override fun close() {
        if (closed) return
        closed = true
        if (playback) { playback = false; rtc.speaker(false) }
        ctrl?.let { runCatching { it.unregisterObserver() }; it.dispose() }
        pc.dispose()   // releases the transceivers and their track references (the shared camera track lives until releaseCamera)
        camera?.let { c -> if (ownsTap) c.setLumaTap(0, 0, 0, null); rtc.releaseCamera(c) }   // AFTER pc.dispose: the last peer turns the camera off
        talkTrack?.dispose(); talkSource?.dispose()   // talkback was attached with setTrack(…, false): the peer does not own it
        _remoteVideo.value = null
        _events.tryEmit(PeerEvent.StateChanged(PeerState.Closed))
    }

    private suspend fun create(call: (SdpObserver) -> Unit): SessionDescription = suspendCancellableCoroutine { cont ->
        call(object : SdpObserver {
            override fun onCreateSuccess(sdp: RtcSdp) { if (cont.isActive) cont.resume(sdp.toKit()) }
            override fun onCreateFailure(error: String?) { if (cont.isActive) cont.resumeWithException(IllegalStateException("create sdp: $error")) }
            override fun onSetSuccess() = Unit
            override fun onSetFailure(error: String?) = Unit
        })
    }

    private suspend fun set(call: (SdpObserver) -> Unit): Unit = suspendCancellableCoroutine { cont ->
        call(object : SdpObserver {
            override fun onCreateSuccess(sdp: RtcSdp?) = Unit
            override fun onCreateFailure(error: String?) = Unit
            override fun onSetSuccess() { if (cont.isActive) cont.resume(Unit) }
            override fun onSetFailure(error: String?) { if (cont.isActive) cont.resumeWithException(IllegalStateException("set sdp: $error")) }
        })
    }

    private inner class Observer : PeerConnection.Observer {
        override fun onIceCandidate(c: RtcIce) { _events.tryEmit(PeerEvent.LocalCandidate(IceCandidate(c.sdp, c.sdpMid, c.sdpMLineIndex))) }
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
            if (state == PeerConnection.IceGatheringState.COMPLETE) _events.tryEmit(PeerEvent.LocalCandidate(IceCandidate("")))
        }
        override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {
            if (closed) return
            _events.tryEmit(PeerEvent.StateChanged(when (state) {
                PeerConnection.PeerConnectionState.NEW -> PeerState.New
                PeerConnection.PeerConnectionState.CONNECTING -> PeerState.Connecting
                PeerConnection.PeerConnectionState.CONNECTED -> PeerState.Connected
                PeerConnection.PeerConnectionState.DISCONNECTED -> PeerState.Disconnected
                PeerConnection.PeerConnectionState.FAILED -> PeerState.Failed
                PeerConnection.PeerConnectionState.CLOSED -> PeerState.Closed
            }))
        }
        override fun onTrack(transceiver: RtpTransceiver) {
            (transceiver.receiver.track() as? VideoTrack)?.let { _remoteVideo.value = it }
            // Incoming audio (talkback): played only after setPlayback(true).
            (transceiver.receiver.track() as? AudioTrack)?.let { remoteAudio = it; it.setEnabled(playback) }
        }
        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<out RtcIce>) = Unit
        override fun onAddStream(stream: org.webrtc.MediaStream) = Unit
        override fun onRemoveStream(stream: org.webrtc.MediaStream) = Unit
        override fun onDataChannel(channel: DataChannel) { if (ctrl == null && channel.label() == "ctrl") watch(channel) }
        override fun onRenegotiationNeeded() = Unit
        override fun onAddTrack(receiver: RtpReceiver, streams: Array<out org.webrtc.MediaStream>) = Unit
    }
}

private fun SessionDescription.toRtc() = RtcSdp(if (type == SdpType.Offer) RtcSdp.Type.OFFER else RtcSdp.Type.ANSWER, sdp)
private fun RtcSdp.toKit() = SessionDescription(if (type == RtcSdp.Type.OFFER) SdpType.Offer else SdpType.Answer, description)
