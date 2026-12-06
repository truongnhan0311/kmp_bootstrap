# appkit-webrtc — nối cuộc gọi WebRTC (phần chung)

Phần **không phụ thuộc thư viện WebRTC** của một cuộc gọi: máy chủ STUN/TURN có hạn, xử lý SDP, và các bước offer/answer/candidate
với hết giờ và ICE restart. Chạy trên mọi nền tảng, kiểm hết trên JVM. Thư viện WebRTC thật của Android/iOS gắn vào qua interface `RtcPeer`.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-webrtc") }
```

## Máy chủ ICE có hạn

TURN REST (`username = "<hết hạn>:<định danh>"`, `credential = base64(HMAC-SHA1(secret, username))`): hạn đọc được từ username.
`IceConfigSource` chỉ gọi server khi chưa có hoặc còn dưới 1 giờ; nhiều nơi gọi cùng lúc chỉ xin một lần.
Username có dấu `:` nên **luôn** đưa thành trường riêng; URL có `user:pass@` bị từ chối.

<!-- snippet: webrtc-ice -->
```kotlin
// Thông tin TURN do server cấp (TURN REST): hạn nằm trong username, đưa cho thư viện thành TRƯỜNG RIÊNG.
val source = IceConfigSource(fetch = {
    IceConfig.of(
        listOf(IceServer(listOf("stun:stun.example.com:3478"))),
        listOf(IceServer(listOf("turn:relay.example.com:3478?transport=udp", "turns:relay.example.com:443?transport=tcp"),
            username = "4102444800:session-1", credential = "base64-hmac")),
    )
})
val ice = source.get()               // chỉ gọi server khi chưa có hoặc còn dưới 1 giờ
```
<!-- /snippet -->

## SDP

<!-- snippet: webrtc-sdp -->
```kotlin
require(Sdp.hasDtlsFingerprint(offerSdp))                                   // thiếu DTLS → từ chối
var sdp = Sdp.preferCodec(offerSdp, "H264") { "profile-level-id=42e01f" in it }   // chip mã hoá của điện thoại
sdp = Sdp.limitBitrate(sdp, kbps = 1200)                                    // theo gói hoặc sức máy camera
println(Sdp.redact(sdp))                                                    // ghi log: không IP, không ufrag/pwd
```
<!-- /snippet -->

| Hàm | Làm gì |
|---|---|
| `hasDtlsFingerprint` | có `a=fingerprint:` không rỗng (DTLS-SRTP) |
| `preferCodec(sdp, "H264") { fmtp }` | đưa codec (kèm gói RTX của nó) lên đầu phần `m=video`; chỉ sắp lại, không xoá codec nào |
| `limitBitrate(sdp, kbps)` | `b=AS` + `b=TIAS` sau dòng `c=`, thay giá trị cũ |
| `redact(sdp)` | bản để ghi log: giữ `m=`, codec, hướng media, loại candidate; bỏ IP, cổng, ufrag/pwd, dấu vân tay |
| `IceCandidateInfo.parse` | giao thức, địa chỉ, cổng, loại (`host`/`srflx`/`relay`) của một candidate |

## Nối cuộc gọi

<!-- snippet: webrtc-call -->
```kotlin
val call = CallSession(
    CallRole.Caller, viewerPeer, signaling, scope,
    timeouts = CallTimeouts(answer = 10.seconds, ice = 20.seconds),     // mặc định đã đúng như vậy
    beforeIceRestart = { source.invalidate(); source.get() },           // đổi mạng giữa chừng: xin TURN mới rồi mới restart
)
call.start()
when (val s = call.state.first { it == CallState.Connected || it is CallState.Ended }) {
    CallState.Connected -> println("nối sau ${call.setupTime}")
    is CallState.Ended -> println("thất bại: ${s.reason.code}")         // no_answer, timeout, no_path, insecure_sdp…
    else -> Unit
}
call.hangup()                                                           // báo bên kia, đóng peer
```
<!-- /snippet -->

| Tình huống | `CallSession` làm |
|---|---|
| Bên gọi (`Caller`) | tạo offer → gửi → chờ answer **10 giây** (`no_answer`) → chờ ICE **20 giây** (`timeout`) |
| Bên nhận (`Callee`) | chờ offer 10 giây (`no_offer`) → kiểm DTLS → trả answer; offer mới giữa chừng (ICE restart) thì trả answer mới |
| Candidate của mình | gửi ngay khi có (trickle), nhưng chỉ **sau** offer/answer của mình |
| Candidate của bên kia đến trước SDP | giữ lại, đưa vào peer sau khi có SDP (thư viện thật ném lỗi nếu đưa sớm) |
| Candidate của lần nối trước (sau ICE restart) | bỏ qua, không làm rơi cuộc gọi |
| SDP thiếu DTLS fingerprint | không đưa vào peer, gửi `Bye("insecure_sdp")`, kết thúc `insecure_sdp` |
| `Disconnected` (chập chờn) | chờ 3 giây cho tự lành |
| Không lành, hoặc `Failed` (đổi Wi-Fi ↔ 4G) | bên gọi chạy `beforeIceRestart` (xin TURN mới) rồi ICE restart, tối đa 2 lần, hết thì `no_path` |
| `hangup()` / `Bye` từ bên kia | báo bên kia, đóng peer; trạng thái `Ended(LocalHangup / RemoteHangup)` |

`CallEnd.code` khớp trường `error` của báo cáo phiên (`no_answer`, `timeout`, `no_path`, `closed`, `other`…). `setupTime` là thời gian đến lần nối đầu.

## Cài `RtcPeer` cho một nền tảng

`events` phải là luồng **nóng không phát lại**, phát mọi candidate (kể cả candidate rỗng = hết) và mọi đổi trạng thái kết nối.
`CallSession` đăng ký nghe trước khi gọi `createOffer`, nên candidate phát ngay trong `setLocalDescription` không bị mất.
`addIceCandidate` được phép ném lỗi như thư viện thật.

## Kênh lệnh, xoay, phóng to, talkback

`RtcPeer` có thêm các hàm tuỳ chọn (mặc định không làm gì, nên peer giả vẫn dùng được):

| Hàm | Bên | Làm gì |
|---|---|---|
| `messages` / `send(text)` | cả hai | Tin văn bản trên DataChannel `ctrl` (người xem tạo kênh, camera nhận). `send` trả `false` khi kênh chưa mở: thử lại sau khi `Connected`. |
| `setRotation(deg)` | camera | Cộng 0/90/180/270 độ vào nhãn xoay của khung (RTP video-orientation): không tốn mã hoá, bên nhận và xem trước vẽ theo. |
| `setZoom(x)` | camera | Phóng to 1–`MAX_ZOOM` (4×). Android cắt giữa khung trên GPU; iOS dùng `videoZoomFactor` của máy. Trả mức đã áp dụng. |
| `setVideoQuality(w, h, fps)` | camera | Chụp lại với định dạng gần nhất (ví dụ 640×480@15 tiết kiệm pin, 1280×720@30 bình thường). Bộ mã hoá theo khung mới, không đàm phán lại. Android `changeCaptureFormat`; iOS dừng rồi chụp lại. |
| `setTalk(on)` | người xem | Gắn/tháo micro vào đường tiếng gửi đi. Offer của người xem luôn có tiếng `sendrecv` nhưng chưa gắn micro, nên không cần đàm phán lại và micro chỉ mở khi đang nói. Xin quyền micro trước. |
| `setPlayback(on)` | camera | Phát tiếng người xem nói ra loa ngoài (mặc định tắt: app chỉ bật khi người có quyền bấm nói). |

Khuôn tin trên `ctrl` (lệnh nào, ai được gửi) là việc của app.

## Peer thật: Android

`AndroidRtcPeer` trên libwebrtc của Google (`io.getstream:stream-webrtc-android`, API `org.webrtc`), có sẵn khi khai `appkit-webrtc`.

```kotlin
val rtc = AndroidRtc.get(context)                                   // một lần: EGL + PeerConnectionFactory
val cam = AndroidRtcPeer(rtc, ice.servers, PeerMedia.SendCamera())  // điện thoại làm camera: camera sau 1280×720@30 + micro
val viewer = AndroidRtcPeer(rtc, ice.servers, PeerMedia.Receive())  // người xem: chỉ nhận, có DataChannel "ctrl"
val renderer = rtc.newRenderer(context)                             // View để vẽ (AndroidView trong Compose)
viewer.remoteVideo.collect { it?.addSink(renderer) }                // cam.localVideo?.addSink(…) để xem trước
cam.setVideoQuality(640, 480, 24)                                   // hạ bậc khi nóng/mạng yếu, không cần đàm phán lại
```

- Cần quyền `CAMERA` (và `RECORD_AUDIO` nếu có tiếng) **trước** khi dựng `SendCamera`.
- Phía camera (bên trả answer) thêm track bằng `addTrack`, không bằng `addTransceiver`: khi áp offer, chuẩn JSEP chỉ ghép m-line vào transceiver
  sinh từ `addTrack`; dùng `addTransceiver` thì answer có m-line `inactive` và hình không đi.
- Username TURN REST có dấu `:` nên đưa vào `setUsername`/`setPassword`, không ghép vào URL.
- **Một camera cho cả app** (Android: `SharedCamera`, đếm tham chiếu trong `AndroidRtc`; iOS: `SharedCamera` trong mẫu Swift): mọi peer `SendCamera` dùng chung capturer và
  VideoTrack. Android chỉ cho một nơi mở camera; mở lần hai thì lần đầu bị cướp. Xoay/phóng/chất lượng là của camera, peer nào đặt
  cũng áp cho mọi người xem.

### Ảnh, ghi hình, số đo (mặc định không làm gì trên peer giả / nền tảng chưa có)

```kotlin
cam.setLumaTap(64, 48, 200) { y -> detector.feed(y) }   // ảnh độ sáng nhỏ 5 lần/giây, chạy trên luồng camera (Android, iOS)
val jpeg = cam.snapshotJpeg(maxSide = 1280)             // khung kế tiếp, đã xoay; null nếu không có trong 3 giây (Android, iOS)
cam.startRecording("$dir/ev1.mp4", 15_000) { ok -> }    // MP4 H.264 không tiếng, 15 khung/giây, ~1,2 Mbit/s (Android, iOS)
val s = viewer.stats()                                  // PeerStats: hình nhận (width, height, fps, kbps, framesDecoded/Dropped, freezes,
                                                        // lossPct, jitterMs, codec), rttMs, path = direct|relay; bên camera: s.sent (SendStats)
```

Phép tính dùng chung (`Frames.kt`, có test JVM): `fitSize`, `scaleLuma`, `i420ToNv21`, `FramePacer`.

## Peer thật: iOS

libwebrtc dùng từ Swift (gói [`WebRTC`](https://github.com/stasel/WebRTC) qua Swift Package Manager). Kotlin có `IosRtcPeer` bọc hai
giao diện `SwiftRtcFactory`/`SwiftRtcPeer`; app chép lớp Swift dưới đây vào `iosApp` và gán lúc khởi động
`IosRtc.shared.factory = WebRtcFactory()` (tên lớp Swift không được trùng tên protocol Kotlin). Framework Kotlin phải `export("kmp.bootstrap:appkit-webrtc")` để Swift thấy protocol. Info.plist cần `NSCameraUsageDescription`, `NSMicrophoneUsageDescription`.

```swift
import UIKit
import CoreImage
import AVFoundation
import WebRTC
import ComposeApp   // framework Kotlin của app

final class WebRtcFactory: NSObject, SwiftRtcFactory {
    static let factory: RTCPeerConnectionFactory = {
        RTCInitializeSSL()
        // Tiếng ra loa ngoài (chế độ voiceChat mặc định ra loa thoại sát tai).
        let audio = RTCAudioSessionConfiguration.webRTC()
        audio.categoryOptions = [.defaultToSpeaker, .allowBluetooth]
        RTCAudioSessionConfiguration.setWebRTC(audio)
        return RTCPeerConnectionFactory(encoderFactory: RTCDefaultVideoEncoderFactory(), decoderFactory: RTCDefaultVideoDecoderFactory())
    }()
    func create(iceJson: String, sendCamera: Bool, listener: SwiftRtcListener) -> SwiftRtcPeer {
        WebRtcPeer(iceJson: iceJson, sendCamera: sendCamera, listener: listener)
    }
}

/// Một camera cho cả app (như `SharedCamera` của Android): mọi peer gửi camera dùng chung capturer và nguồn video, nên phát hiện
/// chuyển động chạy song song với người xem. Xoay/phóng/chất lượng là của camera, peer nào đặt cũng áp cho mọi người xem.
/// Mỗi khung: cộng góc xoay vào nhãn (bên nhận vẽ theo, không tốn mã hoá), trao cho người chờ chụp, bộ lấy độ sáng, bộ ghi clip.
final class SharedCamera: NSObject, RTCVideoCapturerDelegate {
    static let shared = SharedCamera()
    let source: RTCVideoSource = WebRtcFactory.factory.videoSource()
    private lazy var cap = RTCCameraVideoCapturer(delegate: self)   // tên khác hàm delegate `capturer(_:didCapture:)`
    private let lock = NSLock()
    private var users = 0
    private var device: AVCaptureDevice?
    private var zoom: CGFloat = 1
    private var useFront = false
    private var want = (width: Int32(1280), height: Int32(720), fps: 30)
    private var waiting: [(RTCVideoFrame) -> Void] = []
    private var luma: LumaTap?
    private var recorder: ClipRecorder?
    var rotation = 0

    var running: Bool { lock.lock(); defer { lock.unlock() }; return users > 0 }

    func acquire() {
        lock.lock(); users += 1; let first = users == 1; lock.unlock()
        if first { start() }
    }
    /// Peer cuối cùng trả thì tắt camera, thôi lấy độ sáng và kết thúc clip đang ghi.
    func release() {
        lock.lock(); users = max(0, users - 1); let last = users == 0
        let rec = last ? recorder : nil
        if last { luma = nil }
        lock.unlock()
        guard last else { return }
        rec?.stop()
        cap.stopCapture()
    }

    private func start() {
        guard let device = RTCCameraVideoCapturer.captureDevices().first(where: { $0.position == (useFront ? .front : .back) })
                ?? RTCCameraVideoCapturer.captureDevices().first else { return }
        let w = want.width
        let format = RTCCameraVideoCapturer.supportedFormats(for: device)
            .min(by: { abs(CMVideoFormatDescriptionGetDimensions($0.formatDescription).width - w) < abs(CMVideoFormatDescriptionGetDimensions($1.formatDescription).width - w) })
        guard let fmt = format else { return }
        self.device = device
        cap.startCapture(with: device, format: fmt, fps: want.fps) { [weak self] _ in
            guard let self = self else { return }
            DispatchQueue.main.async { _ = self.applyZoom(self.zoom) }
        }
    }
    private func restart() { cap.stopCapture { [weak self] in DispatchQueue.main.async { if self?.running == true { self?.start() } } } }

    func switchCamera() { useFront.toggle(); restart() }
    func setVideoQuality(width: Int32, height: Int32, fps: Int32) {
        DispatchQueue.main.async { self.want = (width, height, Int(fps)); if self.running { self.restart() } }
    }
    func applyZoom(_ factor: CGFloat) -> CGFloat {
        zoom = factor
        guard let d = device, (try? d.lockForConfiguration()) != nil else { return factor }
        let z = max(1, min(factor, d.activeFormat.videoMaxZoomFactor))
        d.videoZoomFactor = z
        d.unlockForConfiguration()
        return z
    }

    /// Gọi [take] với khung kế tiếp (nhãn xoay đã cộng), trên luồng camera.
    func grab(_ take: @escaping (RTCVideoFrame) -> Void) { lock.lock(); waiting.append(take); lock.unlock() }
    /// Đặt (hoặc thôi, `tap` = nil) bộ lấy độ sáng; [owner] = peer đặt, để peer đóng chỉ gỡ bộ của chính nó.
    func setLuma(_ tap: LumaTap?) { lock.lock(); luma = tap; lock.unlock() }
    func clearLuma(owner: AnyObject) { lock.lock(); if luma?.owner === owner { luma = nil }; lock.unlock() }
    func startRecording(path: String, maxMs: Int64, done: @escaping (String?) -> Void) -> Bool {
        lock.lock(); defer { lock.unlock() }
        guard users > 0, recorder == nil else { return false }
        let rec = ClipRecorder(path: path, maxMs: maxMs) { [weak self] me, err in
            if let self = self { self.lock.lock(); if self.recorder === me { self.recorder = nil }; self.lock.unlock() }
            done(err)
        }
        recorder = rec
        return true
    }
    func stopRecording() { lock.lock(); let r = recorder; lock.unlock(); r?.stop() }

    func capturer(_ capturer: RTCVideoCapturer, didCapture frame: RTCVideoFrame) {
        var out = frame
        if rotation != 0 {
            let r = RTCVideoRotation(rawValue: (frame.rotation.rawValue + rotation) % 360) ?? frame.rotation
            out = RTCVideoFrame(buffer: frame.buffer, rotation: r, timeStampNs: frame.timeStampNs)
        }
        lock.lock(); let takers = waiting; waiting.removeAll(); let tap = luma; let rec = recorder; lock.unlock()
        takers.forEach { $0(out) }
        tap?.offer(out)
        rec?.offer(out)
        source.capturer(capturer, didCapture: out)
    }
}

/// Ảnh độ sáng nhỏ cho phát hiện chuyển động: trung bình từng ô của mặt phẳng Y (camera ra NV12), mỗi [intervalNs].
final class LumaTap {
    let owner: AnyObject
    private let width: Int, height: Int, intervalNs: Int64
    private let sink: (String) -> Void
    private var last = Int64.min
    init(owner: AnyObject, width: Int, height: Int, intervalMs: Int64, sink: @escaping (String) -> Void) {
        self.owner = owner; self.width = width; self.height = height; self.intervalNs = intervalMs * 1_000_000; self.sink = sink
    }
    func offer(_ f: RTCVideoFrame) {
        if last != Int64.min && f.timeStampNs - last < intervalNs - 2_000_000 { return }   // chừa 2 ms cho khung đến hơi sớm
        last = f.timeStampNs
        guard let buf = f.buffer as? RTCCVPixelBuffer, let y = lumaOf(buf.pixelBuffer, width, height) else { return }
        sink(y.base64EncodedString())
    }
}

func lumaOf(_ pb: CVPixelBuffer, _ w: Int, _ h: Int) -> Data? {
    guard CVPixelBufferIsPlanar(pb), w > 0, h > 0 else { return nil }
    CVPixelBufferLockBaseAddress(pb, .readOnly)
    defer { CVPixelBufferUnlockBaseAddress(pb, .readOnly) }
    guard let base = CVPixelBufferGetBaseAddressOfPlane(pb, 0) else { return nil }
    let sw = CVPixelBufferGetWidthOfPlane(pb, 0), sh = CVPixelBufferGetHeightOfPlane(pb, 0)
    let stride = CVPixelBufferGetBytesPerRowOfPlane(pb, 0)
    guard sw >= w, sh >= h else { return nil }
    let src = base.assumingMemoryBound(to: UInt8.self)
    var out = [UInt8](repeating: 0, count: w * h)
    for dy in 0..<h {
        let y0 = dy * sh / h, y1 = max(y0 + 1, (dy + 1) * sh / h)
        for dx in 0..<w {
            let x0 = dx * sw / w, x1 = max(x0 + 1, (dx + 1) * sw / w)
            var sum = 0
            for yy in y0..<y1 { let row = src + yy * stride; for xx in x0..<x1 { sum += Int(row[xx]) } }
            out[dy * w + dx] = UInt8(sum / ((y1 - y0) * (x1 - x0)))
        }
    }
    return Data(out)
}

/// Clip sự kiện: MP4 H.264 không tiếng, 15 khung/giây, ~1,2 Mbit/s, cạnh dài ≤ 1280, góc xoay ghi vào track (không xoay điểm ảnh).
/// Ghi ra file tạm rồi đổi tên thành [path] khi xong. `end(_, nil)` = file dùng được.
final class ClipRecorder {
    private let dest: URL, tmp: URL
    private let maxNs: Int64
    private let end: (ClipRecorder, String?) -> Void
    private let q = DispatchQueue(label: "recam.clip")
    private var writer: AVAssetWriter?
    private var input: AVAssetWriterInput?
    private var adaptor: AVAssetWriterInputPixelBufferAdaptor?
    private var start = Int64(0), last = Int64.min, lastPts = Int64(0), frames = 0, finished = false

    /// [end] gọi đúng một lần, kèm chính bộ ghi (để chủ của nó biết bộ nào vừa xong).
    init(path: String, maxMs: Int64, end: @escaping (ClipRecorder, String?) -> Void) {
        dest = URL(fileURLWithPath: path)
        tmp = URL(fileURLWithPath: path + ".tmp.mp4")   // AVAssetWriter cần đuôi .mp4
        maxNs = maxMs * 1_000_000
        self.end = end
        q.asyncAfter(deadline: .now() + .milliseconds(Int(maxMs) + 3000)) { self.finish(self.frames > 0 ? nil : "no frames") }  // camera ngừng giữa chừng
    }

    /// Luồng camera: chọn khung theo nhịp 15/giây, việc ghi đẩy sang hàng đợi riêng.
    func offer(_ f: RTCVideoFrame) {
        if last != Int64.min && f.timeStampNs - last < 66_000_000 - 2_000_000 { return }
        last = f.timeStampNs
        guard let buf = f.buffer as? RTCCVPixelBuffer else { return }
        let pb = buf.pixelBuffer, ts = f.timeStampNs, rot = f.rotation
        q.async { self.append(pb, ts, rot) }
    }
    func stop() { q.async { self.finish(self.frames > 0 ? nil : "no frames") } }

    private func append(_ pb: CVPixelBuffer, _ ts: Int64, _ rot: RTCVideoRotation) {
        if finished { return }
        if writer == nil {
            guard open(pb, rot) else { finish("writer failed"); return }
            start = ts
        }
        let pts = ts - start
        if pts >= maxNs { finish(nil); return }
        guard let inp = input, let ad = adaptor, inp.isReadyForMoreMediaData else { return }
        if ad.append(pb, withPresentationTime: CMTime(value: pts, timescale: 1_000_000_000)) { frames += 1; lastPts = pts }
    }

    private func open(_ pb: CVPixelBuffer, _ rot: RTCVideoRotation) -> Bool {
        let sw = CVPixelBufferGetWidth(pb), sh = CVPixelBufferGetHeight(pb)
        let k = min(1.0, 1280.0 / Double(max(sw, sh)))
        let w = max(2, Int(Double(sw) * k) / 2 * 2), h = max(2, Int(Double(sh) * k) / 2 * 2)
        try? FileManager.default.removeItem(at: tmp)
        guard let wr = try? AVAssetWriter(outputURL: tmp, fileType: .mp4) else { return false }
        let settings: [String: Any] = [
            AVVideoCodecKey: AVVideoCodecType.h264, AVVideoWidthKey: w, AVVideoHeightKey: h,
            AVVideoScalingModeKey: AVVideoScalingModeResizeAspect,
            AVVideoCompressionPropertiesKey: [AVVideoAverageBitRateKey: 1_200_000, AVVideoExpectedSourceFrameRateKey: 15,
                                              AVVideoMaxKeyFrameIntervalKey: 30],
        ]
        let inp = AVAssetWriterInput(mediaType: .video, outputSettings: settings)
        inp.expectsMediaDataInRealTime = true
        inp.transform = CGAffineTransform(rotationAngle: CGFloat(rot.rawValue) * .pi / 180)
        guard wr.canAdd(inp) else { return false }
        wr.add(inp)
        let ad = AVAssetWriterInputPixelBufferAdaptor(assetWriterInput: inp, sourcePixelBufferAttributes: nil)
        guard wr.startWriting() else { return false }
        wr.startSession(atSourceTime: .zero)
        writer = wr; input = inp; adaptor = ad
        return true
    }

    private func done(_ error: String?) { end(self, error) }

    /// Chạy trên [q]; chỉ lần gọi đầu có tác dụng.
    private func finish(_ error: String?) {
        if finished { return }
        finished = true
        guard let wr = writer, error == nil, frames > 0 else {
            writer?.cancelWriting(); try? FileManager.default.removeItem(at: tmp)
            done(error ?? "no frames"); return
        }
        input?.markAsFinished()
        wr.endSession(atSourceTime: CMTime(value: lastPts, timescale: 1_000_000_000))
        wr.finishWriting { [self] in
            guard wr.status == .completed else { try? FileManager.default.removeItem(at: tmp); done(wr.error?.localizedDescription ?? "write failed"); return }
            do {
                try? FileManager.default.removeItem(at: dest)
                try FileManager.default.moveItem(at: tmp, to: dest)
                done(nil)
            } catch { done(error.localizedDescription) }
        }
    }
}

/// Khung camera → JPEG đã xoay thẳng, cạnh dài tối đa [maxSide]. nil nếu khung không phải CVPixelBuffer.
func jpegOf(_ frame: RTCVideoFrame, maxSide: Int, quality: Int) -> Data? {
    guard let buf = frame.buffer as? RTCCVPixelBuffer else { return nil }
    let turn: CGImagePropertyOrientation
    switch frame.rotation.rawValue { case 90: turn = .right; case 180: turn = .down; case 270: turn = .left; default: turn = .up }
    var img = CIImage(cvPixelBuffer: buf.pixelBuffer).oriented(turn)
    let side = max(img.extent.width, img.extent.height)
    if side > CGFloat(maxSide), maxSide > 0 {
        let k = CGFloat(maxSide) / side
        img = img.transformed(by: CGAffineTransform(scaleX: k, y: k))
    }
    guard let cg = jpegContext.createCGImage(img, from: img.extent.integral) else { return nil }
    return UIImage(cgImage: cg).jpegData(compressionQuality: CGFloat(max(1, min(quality, 100))) / 100)
}
private let jpegContext = CIContext()

final class WebRtcPeer: NSObject, SwiftRtcPeer, RTCPeerConnectionDelegate, RTCDataChannelDelegate {
    private let listener: SwiftRtcListener
    private var pc: RTCPeerConnection!
    private var camera: SharedCamera?   // peer gửi camera: giữ một lượt dùng camera chung tới close()
    private var localTrack: RTCVideoTrack?
    private var remoteTrack: RTCVideoTrack?
    private var remoteAudio: RTCAudioTrack?
    private var playback = false
    private var ctrl: RTCDataChannel?
    private var talkTx: RTCRtpTransceiver?
    private var talkTrack: RTCAudioTrack?
    private lazy var view: RTCMTLVideoView = { let v = RTCMTLVideoView(); v.videoContentMode = .scaleAspectFit; v.backgroundColor = .black; return v }()

    init(iceJson: String, sendCamera: Bool, listener: SwiftRtcListener) {
        self.listener = listener
        super.init()
        let f = WebRtcFactory.factory
        let config = RTCConfiguration()
        config.sdpSemantics = .unifiedPlan
        config.continualGatheringPolicy = .gatherContinually
        config.bundlePolicy = .maxBundle
        config.rtcpMuxPolicy = .require
        let items = (try? JSONSerialization.jsonObject(with: Data(iceJson.utf8))) as? [[String: Any]] ?? []
        config.iceServers = items.map {   // username/credential là trường riêng (username TURN REST có dấu ':')
            RTCIceServer(urlStrings: $0["urls"] as? [String] ?? [], username: $0["username"] as? String, credential: $0["credential"] as? String)
        }
        pc = f.peerConnection(with: config, constraints: RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil), delegate: self)
        if sendCamera {
            let cam = SharedCamera.shared
            camera = cam
            cam.acquire()
            let track = f.videoTrack(with: cam.source, trackId: "video0")
            localTrack = track
            pc.add(track, streamIds: ["cam"])          // addTrack: bên trả answer (xem phần Android)
            pc.add(f.audioTrack(with: f.audioSource(with: nil), trackId: "audio0"), streamIds: ["cam"])
            track.add(view)
        } else {
            let recv = RTCRtpTransceiverInit(); recv.direction = .recvOnly
            pc.addTransceiver(of: .video, init: recv)
            // Tiếng: sendRecv nhưng chưa gắn micro; setTalk gắn/tháo (không đàm phán lại, chưa gắn thì micro không mở).
            let talk = RTCRtpTransceiverInit(); talk.direction = .sendRecv
            talkTx = pc.addTransceiver(of: .audio, init: talk)
            let dc = RTCDataChannelConfiguration(); dc.isOrdered = true
            ctrl = pc.dataChannel(forLabel: "ctrl", configuration: dc)
            ctrl?.delegate = self
        }
    }

    private func sdpType(_ t: String) -> RTCSdpType { t == "offer" ? .offer : .answer }

    func createOffer(iceRestart: Bool, done: @escaping (String?, String?) -> Void) {
        let c = RTCMediaConstraints(mandatoryConstraints: iceRestart ? ["IceRestart": "true"] : nil, optionalConstraints: nil)
        pc.offer(for: c) { sdp, err in done(sdp?.sdp, err?.localizedDescription ?? (sdp == nil ? "offer failed" : nil)) }
    }
    func createAnswer(done: @escaping (String?, String?) -> Void) {
        pc.answer(for: RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil)) { sdp, err in
            done(sdp?.sdp, err?.localizedDescription ?? (sdp == nil ? "answer failed" : nil))
        }
    }
    func setLocal(type: String, sdp: String, done: @escaping (String?) -> Void) {
        pc.setLocalDescription(RTCSessionDescription(type: sdpType(type), sdp: sdp)) { done($0?.localizedDescription) }
    }
    func setRemote(type: String, sdp: String, done: @escaping (String?) -> Void) {
        pc.setRemoteDescription(RTCSessionDescription(type: sdpType(type), sdp: sdp)) { done($0?.localizedDescription) }
    }
    func addCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int32, done: @escaping (String?) -> Void) {
        pc.add(RTCIceCandidate(sdp: candidate, sdpMLineIndex: sdpMLineIndex, sdpMid: sdpMid)) { done($0?.localizedDescription) }
    }
    func videoView() -> UIView? { view }
    func switchCamera() { camera?.switchCamera() }
    func close() {
        ctrl?.close(); pc.close()
        if let cam = camera {   // SAU pc.close; peer cuối cùng tắt camera
            camera = nil
            localTrack?.remove(view)
            cam.clearLuma(owner: self)
            cam.release()
        }
    }

    func send(text: String) -> Bool {
        guard let dc = ctrl, dc.readyState == .open else { return false }
        return dc.sendData(RTCDataBuffer(data: Data(text.utf8), isBinary: false))
    }
    func setRotation(degrees: Int32) { camera?.rotation = Int(degrees) }
    func setVideoQuality(width: Int32, height: Int32, fps: Int32) { camera?.setVideoQuality(width: width, height: height, fps: fps) }
    func setZoom(level: Double) -> Double {
        guard let cam = camera else { return level }
        if Thread.isMainThread { return Double(cam.applyZoom(CGFloat(level))) }
        return DispatchQueue.main.sync { Double(cam.applyZoom(CGFloat(level))) }
    }
    func setTalk(on: Bool) {
        guard let tx = talkTx else { return }
        if on {
            let t = talkTrack ?? WebRtcFactory.factory.audioTrack(with: WebRtcFactory.factory.audioSource(with: nil), trackId: "talk0")
            talkTrack = t
            tx.sender.track = t
        } else {
            tx.sender.track = nil   // micro đóng khi không còn gì gửi
        }
    }
    func setPlayback(on: Bool) { playback = on; remoteAudio?.isEnabled = on }
    /// Camera: JPEG (base64) của khung kế tiếp, đã xoay; nil nếu không phải camera hoặc không có khung trong 3 giây.
    func snapshot(maxSide: Int32, quality: Int32, done: @escaping (String?) -> Void) {
        guard let cam = camera, cam.running else { done(nil); return }
        let lock = NSLock()
        var sent = false
        let once: (String?) -> Void = { v in
            lock.lock(); let first = !sent; sent = true; lock.unlock()
            if first { done(v) }
        }
        cam.grab { frame in
            DispatchQueue.global(qos: .userInitiated).async {
                once(jpegOf(frame, maxSide: Int(maxSide), quality: Int(quality))?.base64EncodedString())
            }
        }
        DispatchQueue.global().asyncAfter(deadline: .now() + 3) { once(nil) }
    }
    /// Camera: ảnh độ sáng nhỏ (base64) cho phát hiện chuyển động; `sink` = nil để thôi.
    func setLumaTap(width: Int32, height: Int32, intervalMs: Int64, onLuma sink: ((String) -> Void)?) {
        guard let cam = camera else { return }
        if let sink = sink {
            cam.setLuma(LumaTap(owner: self, width: Int(width), height: Int(height), intervalMs: intervalMs, sink: sink))
        } else {
            cam.clearLuma(owner: self)
        }
    }
    /// Camera: ghi clip sự kiện; `done(nil)` = file dùng được. false nếu không phải camera, camera chưa chạy hay đang ghi.
    func startRecording(path: String, maxMs: Int64, done: @escaping (String?) -> Void) -> Bool {
        camera?.startRecording(path: path, maxMs: maxMs, done: done) ?? false
    }
    func stopRecording() { camera?.stopRecording() }
    /// Báo cáo số đo (getStats) dạng JSON cho Kotlin (StatsMeter.parseJson): [{"id","type","ts","values":{…}}].
    func readStats(done: @escaping (String?) -> Void) {
        pc.statistics { report in
            var out: [[String: Any]] = []
            for (id, s) in report.statistics {
                var values: [String: Any] = [:]
                for (k, v) in s.values where v is NSNumber || v is NSString { values[k] = v }
                out.append(["id": id, "type": s.type, "ts": s.timestamp_us, "values": values])
            }
            let data = try? JSONSerialization.data(withJSONObject: out)
            done(data.flatMap { String(data: $0, encoding: .utf8) })
        }
    }

    // RTCDataChannelDelegate
    func dataChannelDidChangeState(_ dc: RTCDataChannel) {}
    func dataChannel(_ dc: RTCDataChannel, didReceiveMessageWith buffer: RTCDataBuffer) {
        if !buffer.isBinary, let text = String(data: buffer.data, encoding: .utf8) { listener.onMessage(text: text) }
    }

    // RTCPeerConnectionDelegate
    func peerConnection(_ pc: RTCPeerConnection, didGenerate c: RTCIceCandidate) {
        listener.onCandidate(candidate: c.sdp, sdpMid: c.sdpMid, sdpMLineIndex: c.sdpMLineIndex)
    }
    func peerConnection(_ pc: RTCPeerConnection, didChange s: RTCIceGatheringState) { if s == .complete { listener.onGatheringComplete() } }
    func peerConnection(_ pc: RTCPeerConnection, didChange s: RTCPeerConnectionState) {
        let names: [RTCPeerConnectionState: String] = [.new: "new", .connecting: "connecting", .connected: "connected",
                                                        .disconnected: "disconnected", .failed: "failed", .closed: "closed"]
        listener.onConnectionState(state: names[s] ?? "new")
    }
    func peerConnection(_ pc: RTCPeerConnection, didStartReceivingOn t: RTCRtpTransceiver) {
        if let track = t.receiver.track as? RTCVideoTrack { DispatchQueue.main.async { self.remoteTrack = track; track.add(self.view) } }
        // Tiếng bên kia gửi sang: chỉ phát khi setPlayback(true), cả hai phía (người xem bật bằng nút loa; mặc định tắt).
        if let audio = t.receiver.track as? RTCAudioTrack { remoteAudio = audio; audio.isEnabled = playback }
    }
    func peerConnection(_ pc: RTCPeerConnection, didChange s: RTCSignalingState) {}
    func peerConnection(_ pc: RTCPeerConnection, didAdd s: RTCMediaStream) {}
    func peerConnection(_ pc: RTCPeerConnection, didRemove s: RTCMediaStream) {}
    func peerConnectionShouldNegotiate(_ pc: RTCPeerConnection) {}
    func peerConnection(_ pc: RTCPeerConnection, didChange s: RTCIceConnectionState) {}
    func peerConnection(_ pc: RTCPeerConnection, didRemove c: [RTCIceCandidate]) {}
    func peerConnection(_ pc: RTCPeerConnection, didOpen dc: RTCDataChannel) {
        // Camera nhận kênh "ctrl" do người xem tạo.
        if ctrl == nil, dc.label == "ctrl" { ctrl = dc; dc.delegate = self }
    }
}
```

Trong Compose (iosMain), vẽ bằng `UIKitView(factory = { peer.swift.videoView()!! })`.

## Đã kiểm / chưa kiểm

- **JVM, mỗi lần đổi code:** mọi hàng trong bảng trên, bằng peer giả theo luật của RTCPeerConnection thật và kênh báo hiệu giả có thể đảo thứ tự hay chậm;
  thời gian ảo nên các hạn 10–20 giây được đo đúng từng mili-giây. SDP thử trên offer dạng Chrome.
- **Android:** `AndroidRtcPeer`, `SharedCamera`, `Mp4Recorder` biên dịch được (SDK 36); **chưa chạy trên máy thật** (ghi MP4 và JPEG chưa thử trên máy) (máy dựng không có KVM để chạy emulator).
- **libwebrtc thật trên JVM (trong app Recam, `RealMediaTest`, webrtc-java 0.14.0):** cùng cách dựng như peer Android, video qua server Recam thật tới bên xem, cả đường trực tiếp lẫn ép qua TURN. Đổi bên gửi sang `addTransceiver` thì vẫn "Connected" nhưng không có khung hình: đã thử.
- **iOS:** `IosRtcPeer` và lớp Swift mẫu **chưa biên dịch** (cần Mac/Xcode).
