# appkit-webrtc — WebRTC call setup (the shared half)

The part of a call that **does not depend on a WebRTC library**: expiring STUN/TURN servers, SDP handling, and the offer/answer/candidate steps
with timeouts and ICE restart. Runs on every platform, fully tested on the JVM. The real Android/iOS WebRTC library plugs in through the `RtcPeer` interface.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-webrtc") }
```

## Expiring ICE servers

TURN REST (`username = "<expiry>:<id>"`, `credential = base64(HMAC-SHA1(secret, username))`): the expiry is read from the username.
`IceConfigSource` calls the server only when there is nothing yet or less than 1 hour left; concurrent callers share one request.
The username contains `:`, so **always** pass it as a separate field; URLs with `user:pass@` are refused.

<!-- snippet: webrtc-ice -->
```kotlin
// TURN credentials from the server (TURN REST): the expiry is in the username; pass them to the library as SEPARATE fields.
val source = IceConfigSource(fetch = {
    IceConfig.of(
        listOf(IceServer(listOf("stun:stun.example.com:3478"))),
        listOf(IceServer(listOf("turn:relay.example.com:3478?transport=udp", "turns:relay.example.com:443?transport=tcp"),
            username = "4102444800:session-1", credential = "base64-hmac")),
    )
})
val ice = source.get()               // calls the server only when missing or under 1 hour left
```
<!-- /snippet -->

## SDP

<!-- snippet: webrtc-sdp -->
```kotlin
require(Sdp.hasDtlsFingerprint(offerSdp))                                   // no DTLS → refuse
var sdp = Sdp.preferCodec(offerSdp, "H264") { "profile-level-id=42e01f" in it }   // the phone's hardware encoder
sdp = Sdp.limitBitrate(sdp, kbps = 1200)                                    // by plan or camera device capacity
println(Sdp.redact(sdp))                                                    // for logs: no IPs, no ufrag/pwd
```
<!-- /snippet -->

| Function | What it does |
|---|---|
| `hasDtlsFingerprint` | a non-empty `a=fingerprint:` is present (DTLS-SRTP) |
| `preferCodec(sdp, "H264") { fmtp }` | moves the codec (with its RTX payload) to the front of `m=video`; only reorders, never removes codecs |
| `limitBitrate(sdp, kbps)` | `b=AS` + `b=TIAS` after the `c=` line, replacing old values |
| `redact(sdp)` | a copy for logs: keeps `m=`, codecs, media direction, candidate types; drops IPs, ports, ufrag/pwd, fingerprints |
| `IceCandidateInfo.parse` | protocol, address, port, type (`host`/`srflx`/`relay`) of a candidate |

## Connecting a call

<!-- snippet: webrtc-call -->
```kotlin
val call = CallSession(
    CallRole.Caller, viewerPeer, signaling, scope,
    timeouts = CallTimeouts(answer = 10.seconds, ice = 20.seconds),     // these are the defaults
    beforeIceRestart = { source.invalidate(); source.get() },           // network changed mid-call: fetch new TURN first, then restart
)
call.start()
when (val s = call.state.first { it == CallState.Connected || it is CallState.Ended }) {
    CallState.Connected -> println("connected after ${call.setupTime}")
    is CallState.Ended -> println("failed: ${s.reason.code}")         // no_answer, timeout, no_path, insecure_sdp…
    else -> Unit
}
call.hangup()                                                           // tells the other side, closes the peer
```
<!-- /snippet -->

| Situation | What `CallSession` does |
|---|---|
| Caller (`Caller`) | creates the offer → sends it → waits **10 seconds** for the answer (`no_answer`) → waits **20 seconds** for ICE (`timeout`) |
| Callee (`Callee`) | waits 10 seconds for the offer (`no_offer`) → checks DTLS → answers; a new offer mid-call (ICE restart) gets a new answer |
| Own candidates | sent as soon as they exist (trickle), but only **after** our own offer/answer |
| Remote candidates arriving before the SDP | kept and added after the SDP (real libraries throw if added early) |
| Candidates from the previous attempt (after ICE restart) | ignored, never dropping the call |
| SDP without a DTLS fingerprint | not applied, sends `Bye("insecure_sdp")`, ends with `insecure_sdp` |
| `Disconnected` (flaky) | waits 3 seconds for it to heal |
| Not healed, or `Failed` (Wi-Fi ↔ 4G switch) | the caller runs `beforeIceRestart` (fresh TURN) then an ICE restart, at most twice, then `no_path` |
| `hangup()` / `Bye` from the other side | tells the other side, closes the peer; state `Ended(LocalHangup / RemoteHangup)` |

`CallEnd.code` matches the `error` field of session reports (`no_answer`, `timeout`, `no_path`, `closed`, `other`…). `setupTime` is the time to the first connection. The peer is closed before `Ended` is set.

## Implementing `RtcPeer` for a platform

`events` must be a **hot flow without replay** that emits every candidate (including the empty end-of-candidates one) and every connection-state change.
`CallSession` subscribes before calling `createOffer`, so candidates emitted inside `setLocalDescription` are not lost.
`addIceCandidate` may throw like real libraries do.

## Control channel, rotation, zoom, talkback

`RtcPeer` also has optional functions (they do nothing by default, so fake peers keep working):

| Function | Side | What it does |
|---|---|---|
| `messages` / `send(text)` | both | Text messages on the `ctrl` DataChannel (the viewer creates it, the camera accepts it). `send` returns `false` while the channel is not open: retry after `Connected`. |
| `setRotation(deg)` | camera | Adds 0/90/180/270 degrees to the frame rotation tag (RTP video-orientation): no re-encoding, receivers and the preview draw accordingly. |
| `setZoom(x)` | camera | Zoom 1–`MAX_ZOOM` (4×). Android crops the frame center on the GPU; iOS uses the device `videoZoomFactor`. Returns the applied level. |
| `setVideoQuality(w, h, fps)` | camera | Captures again with the closest format (e.g. 640×480@15 battery saver, 1280×720@30 normal). The encoder follows the new frames, no renegotiation. Android `changeCaptureFormat`; iOS stops and restarts capture. |
| `setTalk(on)` | viewer | Attaches/detaches the microphone to the outgoing audio track. Viewer offers always have `sendrecv` audio with no microphone attached, so no renegotiation is needed and the microphone opens only while talking. Ask for microphone permission first. |
| `setPlayback(on)` | both | Plays incoming audio on the speaker (off by default; on the camera the app turns it on only while an authorized viewer talks). |

The message format on `ctrl` (which commands, who may send them) is up to the app.

## Real peer: Android

`AndroidRtcPeer` on Google's libwebrtc (`io.getstream:stream-webrtc-android`, `org.webrtc` API), available when you depend on `appkit-webrtc`.

```kotlin
val rtc = AndroidRtc.get(context)                                   // once: EGL + PeerConnectionFactory
val cam = AndroidRtcPeer(rtc, ice.servers, PeerMedia.SendCamera())  // phone as a camera: back camera 1280×720@30 + microphone
val viewer = AndroidRtcPeer(rtc, ice.servers, PeerMedia.Receive())  // viewer: receive only, with the "ctrl" DataChannel
val renderer = rtc.newRenderer(context)                             // a View to draw into (AndroidView in Compose)
viewer.remoteVideo.collect { it?.addSink(renderer) }                // cam.localVideo?.addSink(…) for a preview
cam.setVideoQuality(640, 480, 24)                                   // step down when hot / on a weak network, no renegotiation
```

- `CAMERA` (and `RECORD_AUDIO` for audio) permission is required **before** building `SendCamera`.
- The camera side (the answerer) adds tracks with `addTrack`, not `addTransceiver`: when applying an offer, JSEP only matches m-lines to transceivers
  created by `addTrack`; with `addTransceiver` the answer has an `inactive` m-line and no video flows.
- The TURN REST username contains `:`, so use `setUsername`/`setPassword`, never the URL.
- **One camera for the whole app** (Android: `SharedCamera`, reference counted in `AndroidRtc`; iOS: `SharedCamera` in the Swift sample): every `SendCamera` peer shares the capturer and
  VideoTrack. Android lets only one place open the camera; opening it twice steals it from the first. Rotation/zoom/quality belong to the camera: whichever peer sets them
  applies them to every viewer.

### Snapshots, recording, stats (no-ops on fake peers / platforms without support)

```kotlin
cam.setLumaTap(64, 48, 200) { y -> detector.feed(y) }   // small luma image 5 times a second, on the camera thread (Android, iOS)
val jpeg = cam.snapshotJpeg(maxSide = 1280)             // next frame, rotated; null if none within 3 seconds (Android, iOS)
cam.startRecording("$dir/ev1.mp4", 15_000) { ok -> }    // silent H.264 MP4, 15 fps, ~1.2 Mbit/s (Android, iOS)
val s = viewer.stats()                                  // PeerStats: received video (width, height, fps, kbps, framesDecoded/Dropped, freezes,
                                                        // lossPct, jitterMs, codec), rttMs, path = direct|relay; camera side: s.sent (SendStats)
```

Shared math (`Frames.kt`, JVM-tested): `fitSize`, `scaleLuma`, `i420ToNv21`, `FramePacer`.

## Real peer: iOS

libwebrtc is used from Swift (the [`WebRTC`](https://github.com/stasel/WebRTC) package via Swift Package Manager). Kotlin has `IosRtcPeer` wrapping two
interfaces, `SwiftRtcFactory`/`SwiftRtcPeer`; the app copies the Swift classes below into `iosApp` and sets at startup
`IosRtc.shared.factory = WebRtcFactory()` (Swift class names must not clash with the Kotlin protocol names). The Kotlin framework must `export("kmp.bootstrap:appkit-webrtc")` so Swift sees the protocols. Info.plist needs `NSCameraUsageDescription`, `NSMicrophoneUsageDescription`.

```swift
import UIKit
import CoreImage
import AVFoundation
import WebRTC
import ComposeApp   // the app's Kotlin framework

final class WebRtcFactory: NSObject, SwiftRtcFactory {
    static let factory: RTCPeerConnectionFactory = {
        RTCInitializeSSL()
        // Audio to the loudspeaker (voiceChat mode defaults to the earpiece).
        let audio = RTCAudioSessionConfiguration.webRTC()
        audio.categoryOptions = [.defaultToSpeaker, .allowBluetooth]
        RTCAudioSessionConfiguration.setWebRTC(audio)
        return RTCPeerConnectionFactory(encoderFactory: RTCDefaultVideoEncoderFactory(), decoderFactory: RTCDefaultVideoDecoderFactory())
    }()
    func create(iceJson: String, sendCamera: Bool, listener: SwiftRtcListener) -> SwiftRtcPeer {
        WebRtcPeer(iceJson: iceJson, sendCamera: sendCamera, listener: listener)
    }
}

/// One camera for the whole app (like Android's `SharedCamera`): every sending peer shares the capturer and video source, so motion
/// detection runs alongside viewers. Rotation/zoom/quality belong to the camera; whichever peer sets them applies them to every viewer.
/// Each frame: adds the rotation to its tag (receivers draw accordingly, no re-encoding), then feeds snapshot waiters, the luma tap and the clip recorder.
final class SharedCamera: NSObject, RTCVideoCapturerDelegate {
    static let shared = SharedCamera()
    let source: RTCVideoSource = WebRtcFactory.factory.videoSource()
    private lazy var cap = RTCCameraVideoCapturer(delegate: self)   // named differently from the delegate method `capturer(_:didCapture:)`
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
    /// When the last peer releases it: camera off, luma tap removed, any recording finished.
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

    /// Calls [take] with the next frame (rotation tag applied), on the camera thread.
    func grab(_ take: @escaping (RTCVideoFrame) -> Void) { lock.lock(); waiting.append(take); lock.unlock() }
    /// Sets (or clears, `tap` = nil) the luma tap; [owner] = the peer that set it, so a closing peer only removes its own.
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

/// Small luma image for motion detection: block averages of the Y plane (the camera outputs NV12), every [intervalNs].
final class LumaTap {
    let owner: AnyObject
    private let width: Int, height: Int, intervalNs: Int64
    private let sink: (String) -> Void
    private var last = Int64.min
    init(owner: AnyObject, width: Int, height: Int, intervalMs: Int64, sink: @escaping (String) -> Void) {
        self.owner = owner; self.width = width; self.height = height; self.intervalNs = intervalMs * 1_000_000; self.sink = sink
    }
    func offer(_ f: RTCVideoFrame) {
        if last != Int64.min && f.timeStampNs - last < intervalNs - 2_000_000 { return }   // 2 ms slack for frames arriving slightly early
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

/// Event clip: silent H.264 MP4, 15 fps, ~1.2 Mbit/s, long side ≤ 1280, rotation stored in the track (pixels are not rotated).
/// Written to a temp file and renamed to [path] when done. `end(_, nil)` = the file is usable.
final class ClipRecorder {
    private let dest: URL, tmp: URL
    private let maxNs: Int64
    private let end: (ClipRecorder, String?) -> Void
    private let q = DispatchQueue(label: "recam.clip")
    private var writer: AVAssetWriter?
    private var input: AVAssetWriterInput?
    private var adaptor: AVAssetWriterInputPixelBufferAdaptor?
    private var start = Int64(0), last = Int64.min, lastPts = Int64(0), frames = 0, finished = false

    /// [end] is called exactly once, with the recorder itself (so its owner knows which one finished).
    init(path: String, maxMs: Int64, end: @escaping (ClipRecorder, String?) -> Void) {
        dest = URL(fileURLWithPath: path)
        tmp = URL(fileURLWithPath: path + ".tmp.mp4")   // AVAssetWriter needs a .mp4 extension
        maxNs = maxMs * 1_000_000
        self.end = end
        q.asyncAfter(deadline: .now() + .milliseconds(Int(maxMs) + 3000)) { self.finish(self.frames > 0 ? nil : "no frames") }  // the camera stopped midway
    }

    /// Camera thread: picks frames at 15/s and hands writing to its own queue.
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

    /// Runs on [q]; only the first call has an effect.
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

/// Camera frame → upright JPEG, long side at most [maxSide]. nil if the frame is not a CVPixelBuffer.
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
    private var camera: SharedCamera?   // camera peer: holds one use of the shared camera until close()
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
        config.iceServers = items.map {   // username/credential as separate fields (the TURN REST username contains ':')
            RTCIceServer(urlStrings: $0["urls"] as? [String] ?? [], username: $0["username"] as? String, credential: $0["credential"] as? String)
        }
        pc = f.peerConnection(with: config, constraints: RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil), delegate: self)
        if sendCamera {
            let cam = SharedCamera.shared
            camera = cam
            cam.acquire()
            let track = f.videoTrack(with: cam.source, trackId: "video0")
            localTrack = track
            pc.add(track, streamIds: ["cam"])          // addTrack: the answerer side (see Android)
            pc.add(f.audioTrack(with: f.audioSource(with: nil), trackId: "audio0"), streamIds: ["cam"])
            track.add(view)
        } else {
            let recv = RTCRtpTransceiverInit(); recv.direction = .recvOnly
            pc.addTransceiver(of: .video, init: recv)
            // Audio: sendRecv without a microphone; setTalk attaches/detaches it (no renegotiation, the microphone stays closed until attached).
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
        if let cam = camera {   // AFTER pc.close; the last peer turns the camera off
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
            tx.sender.track = nil   // the microphone closes when nothing is sent
        }
    }
    func setPlayback(on: Bool) { playback = on; remoteAudio?.isEnabled = on }
    /// Camera: base64 JPEG of the next frame, rotated; nil if not a camera or no frame within 3 seconds.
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
    /// Camera: small base64 luma image for motion detection; `sink` = nil to stop.
    func setLumaTap(width: Int32, height: Int32, intervalMs: Int64, onLuma sink: ((String) -> Void)?) {
        guard let cam = camera else { return }
        if let sink = sink {
            cam.setLuma(LumaTap(owner: self, width: Int(width), height: Int(height), intervalMs: intervalMs, sink: sink))
        } else {
            cam.clearLuma(owner: self)
        }
    }
    /// Camera: records an event clip; `done(nil)` = the file is usable. false if not a camera, the camera is not running, or already recording.
    func startRecording(path: String, maxMs: Int64, done: @escaping (String?) -> Void) -> Bool {
        camera?.startRecording(path: path, maxMs: maxMs, done: done) ?? false
    }
    func stopRecording() { camera?.stopRecording() }
    /// The getStats report as JSON for Kotlin (StatsMeter.parseJson): [{"id","type","ts","values":{…}}].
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
        // Incoming audio: played only after setPlayback(true), on both sides (viewers use the speaker button; off by default).
        if let audio = t.receiver.track as? RTCAudioTrack { remoteAudio = audio; audio.isEnabled = playback }
    }
    func peerConnection(_ pc: RTCPeerConnection, didChange s: RTCSignalingState) {}
    func peerConnection(_ pc: RTCPeerConnection, didAdd s: RTCMediaStream) {}
    func peerConnection(_ pc: RTCPeerConnection, didRemove s: RTCMediaStream) {}
    func peerConnectionShouldNegotiate(_ pc: RTCPeerConnection) {}
    func peerConnection(_ pc: RTCPeerConnection, didChange s: RTCIceConnectionState) {}
    func peerConnection(_ pc: RTCPeerConnection, didRemove c: [RTCIceCandidate]) {}
    func peerConnection(_ pc: RTCPeerConnection, didOpen dc: RTCDataChannel) {
        // The camera accepts the "ctrl" channel created by the viewer.
        if ctrl == nil, dc.label == "ctrl" { ctrl = dc; dc.delegate = self }
    }
}
```

In Compose (iosMain), draw with `UIKitView(factory = { peer.swift.videoView()!! })` (set `UIKitInteropProperties(isInteractive = false)` for a view that only draws, or it swallows taps).

## Verified / not verified

- **JVM, on every change:** every row of the tables above, with a fake peer following real RTCPeerConnection rules and a fake signaling channel that can reorder or delay;
  virtual time, so the 10–20 second limits are measured to the millisecond. SDP helpers tested on Chrome-style offers.
- **Android:** `AndroidRtcPeer`, `SharedCamera`, `Mp4Recorder` in production in the Recam app (camera and viewer).
- **Real libwebrtc on the JVM (in the Recam app, `RealMediaTest`, webrtc-java 0.14.0):** built like the Android peer, video through a real Recam server to a viewer, both direct and forced through TURN. Switching the sender to `addTransceiver` still says "Connected" but delivers no frames: tried.
- **iOS:** `IosRtcPeer` and the sample Swift classes in production in the Recam app (TestFlight builds).
