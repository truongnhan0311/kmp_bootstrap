package kmp.bootstrap.appkit.webrtc

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import platform.UIKit.UIView
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/*
 * RtcPeer thật cho iOS. libwebrtc (gói Swift `WebRTC`, github.com/stasel/WebRTC) dùng từ Swift gọn hơn cinterop, nên Swift cài
 * hai giao diện dưới đây (mẫu `SwiftRtcPeer.swift` ở docs/webrtc.md) và gán một lần lúc khởi động:
 *
 *     IosRtc.shared.factory = WebRtcFactory()      // lớp Swift trong docs/webrtc.md; framework phải export appkit-webrtc
 *
 * Kotlin dùng [IosRtcPeer] như mọi RtcPeer khác (CallSession lo thứ tự). Giao diện dùng callback, chuỗi và số để Swift cài được.
 */

/** Một RTCPeerConnection phía Swift. Mọi callback gọi đúng một lần. */
interface SwiftRtcPeer {
    /** `sdp` hoặc `error`. */
    fun createOffer(iceRestart: Boolean, done: (sdp: String?, error: String?) -> Unit)
    fun createAnswer(done: (sdp: String?, error: String?) -> Unit)
    /** [type] là "offer" hoặc "answer"; `error` null = thành công. */
    fun setLocal(type: String, sdp: String, done: (error: String?) -> Unit)
    fun setRemote(type: String, sdp: String, done: (error: String?) -> Unit)
    fun addCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int, done: (error: String?) -> Unit)
    /** Khung vẽ hình: hình nhận được (người xem) hoặc xem trước camera (camera). */
    fun videoView(): UIView?
    fun switchCamera()
    fun close()
    /** Gửi tin văn bản trên DataChannel "ctrl"; false nếu kênh chưa mở. */
    fun send(text: String): Boolean
    /** Camera: cộng thêm góc xoay 0/90/180/270 vào nhãn xoay của khung. */
    fun setRotation(degrees: Int)
    /** Camera: phóng to (AVCaptureDevice.videoZoomFactor, kẹp theo máy); trả mức đã áp dụng. */
    fun setZoom(level: Double): Double
    /** Camera: chụp lại với định dạng gần [width]×[height] nhất, [fps] khung/giây. */
    fun setVideoQuality(width: Int, height: Int, fps: Int)
    /** Người xem: gắn/tháo micro vào đường tiếng gửi đi (talkback). */
    fun setTalk(on: Boolean)
    /** Camera: phát tiếng bên kia gửi sang ra loa. */
    fun setPlayback(on: Boolean)
    /**
     * Camera: JPEG của khung kế tiếp, đã xoay thẳng, cạnh dài tối đa [maxSide], dạng base64 (chuỗi cho Swift dễ cài);
     * null nếu không phải camera hoặc không có khung trong 3 giây.
     */
    fun snapshot(maxSide: Int, quality: Int, done: (jpegBase64: String?) -> Unit)
    /**
     * Camera: gọi [onLuma] mỗi [intervalMs] với ảnh độ sáng [width]×[height] (kênh Y, 1 byte mỗi điểm) dạng base64;
     * `onLuma = null` để thôi. Chạy trên luồng camera. Tên khác `sink` của [RtcPeer.setLumaTap]: trùng tên mà khác kiểu
     * thì Kotlin/Native đổi nhãn ObjC thành `sink_` và lớp Swift viết `sink:` không khớp.
     */
    fun setLumaTap(width: Int, height: Int, intervalMs: Long, onLuma: ((lumaBase64: String) -> Unit)?)
    /**
     * Camera: ghi MP4 H.264 không tiếng vào [path] tối đa [maxMs]; [done] gọi một lần, `error` null = file dùng được.
     * (Callback nhận chuỗi chứ không Boolean: tham số Boolean của lambda xuất sang Swift thành KotlinBoolean.) false nếu
     * không bắt đầu được.
     */
    fun startRecording(path: String, maxMs: Long, done: (error: String?) -> Unit): Boolean
    fun stopRecording()
    /**
     * Báo cáo `RTCPeerConnection.statistics` dạng JSON `[{"id","type","ts","values":{…}}]` (ts = timestamp_us), gọi [done]
     * đúng một lần (null nếu lỗi). Tên khác `stats` của [RtcPeer]: xem [setLumaTap].
     */
    fun readStats(done: (json: String?) -> Unit)
}

/** Swift báo sự kiện về Kotlin. */
interface SwiftRtcListener {
    fun onCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int)
    /** Hết candidate. */
    fun onGatheringComplete()
    /** "new", "connecting", "connected", "disconnected", "failed", "closed". */
    fun onConnectionState(state: String)
    /** Tin văn bản nhận trên DataChannel "ctrl". */
    fun onMessage(text: String)
}

interface SwiftRtcFactory {
    /**
     * [iceJson]: mảng `[{"urls":[…],"username":…,"credential":…}]` (username/credential là trường riêng).
     * [sendCamera]: true = gửi camera sau + micro (điện thoại làm camera); false = chỉ nhận hình/tiếng, có DataChannel "ctrl".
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
