package kmp.bootstrap.appkit.webrtc

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.CapturerObserver
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoFrame
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

/*
 * ONE camera for the whole app: every camera-sending peer (one per viewer, plus the preview / motion-detection peer) shares
 * this capturer and VideoTrack. Android lets only one place open the camera: opening it twice steals it from the first (the first viewer's picture freezes).
 * Reference counted: the last peer to release it turns the camera off.
 *
 * The same frame stream also feeds: rotation/zoom, the luma tap (motion detection), JPEG snapshots, MP4 recording.
 */
internal class SharedCamera(private val rtc: AndroidRtc, spec: PeerMedia.SendCamera) {
    private val capturer: CameraVideoCapturer
    private val helper: SurfaceTextureHelper
    private val source: VideoSource
    val track: VideoTrack
    internal var refs = 0

    @Volatile var rotation = 0
    @Volatile var zoom = 1f

    private class Tap(val width: Int, val height: Int, val pacer: FramePacer, val sink: (ByteArray) -> Unit)
    @Volatile private var tap: Tap? = null
    private class Shot(val maxSide: Int, val quality: Int, val result: CompletableDeferred<ByteArray?>)
    private val shots = mutableListOf<Shot>()
    @Volatile private var recorder: Mp4Recorder? = null
    private val work = Executors.newSingleThreadExecutor { r -> Thread(r, "recam-camera-work").apply { isDaemon = true } }

    init {
        val enumerator = Camera2Enumerator(rtc.context)
        val name = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) == spec.front } ?: enumerator.deviceNames.firstOrNull()
            ?: error("no camera on this device")
        capturer = enumerator.createCapturer(name, null)
        helper = SurfaceTextureHelper.create("recam-capture", rtc.egl.eglBaseContext)
        source = rtc.factory.createVideoSource(false)
        capturer.initialize(helper, rtc.context, Adjust(source.capturerObserver))
        capturer.startCapture(spec.width, spec.height, spec.fps)
        track = rtc.factory.createVideoTrack("video0", source)
    }

    fun switchCamera() { capturer.switchCamera(null) }
    fun setQuality(width: Int, height: Int, fps: Int) { capturer.changeCaptureFormat(width, height, fps) }

    fun setLumaTap(width: Int, height: Int, intervalMs: Long, sink: ((ByteArray) -> Unit)?) {
        tap = sink?.let { Tap(width, height, FramePacer(intervalMs), it) }
    }

    suspend fun snapshot(maxSide: Int, quality: Int): ByteArray? {
        val d = CompletableDeferred<ByteArray?>()
        synchronized(shots) { shots += Shot(maxSide, quality, d) }
        return d.await()
    }

    fun startRecording(path: String, maxMs: Long, onDone: (Boolean) -> Unit): Boolean = synchronized(this) {
        if (recorder != null) return false
        recorder = Mp4Recorder(File(path), maxMs, rotation) { ok -> synchronized(this) { recorder = null }; onDone(ok) }
        true
    }

    fun stopRecording() { recorder?.stop() }

    fun dispose() {
        runCatching { capturer.stopCapture() }
        recorder?.stop()
        synchronized(shots) { shots.forEach { it.result.complete(null) }; shots.clear() }
        capturer.dispose(); track.dispose(); source.dispose(); helper.dispose()
        work.shutdown()
    }

    /** Rotates (changes the tag) and zooms (crops the center, scales back, on the GPU) every frame; then lets the taps see the adjusted frame. */
    private inner class Adjust(private val next: CapturerObserver) : CapturerObserver {
        override fun onCapturerStarted(success: Boolean) = next.onCapturerStarted(success)
        override fun onCapturerStopped() = next.onCapturerStopped()
        override fun onFrameCaptured(frame: VideoFrame) {
            val z = zoom; val r = rotation
            if (z <= 1f && r == 0) { next.onFrameCaptured(frame); taps(frame); return }
            val buf = frame.buffer
            val out = if (z > 1f) {
                val w = buf.width; val h = buf.height
                val cw = (w / z).toInt() and 1.inv(); val ch = (h / z).toInt() and 1.inv()
                buf.cropAndScale((w - cw) / 2, (h - ch) / 2, cw, ch, w, h)
            } else buf.also { it.retain() }
            val adjusted = VideoFrame(out, (frame.rotation + r) % 360, frame.timestampNs)
            try { next.onFrameCaptured(adjusted); taps(adjusted) } finally { adjusted.release() }
        }
    }

    /** Runs on the camera thread (texture frames are only readable here): heavy work (compression) goes to the [work] thread. */
    private fun taps(frame: VideoFrame) {
        val buf = frame.buffer
        tap?.let { t ->
            if (t.pacer.take(frame.timestampNs)) runCatching {
                val small = buf.cropAndScale(0, 0, buf.width, buf.height, t.width, t.height)
                val i420 = small.toI420(); small.release()
                try {
                    val y = ByteArray(i420!!.strideY * (t.height - 1) + t.width)
                    i420.dataY.duplicate().get(y)
                    t.sink(scaleLuma(y, t.width, t.height, i420.strideY, t.width, t.height))
                } finally { i420?.release() }
            }
        }
        val pending = synchronized(shots) { if (shots.isEmpty()) emptyList() else shots.toList().also { shots.clear() } }
        if (pending.isNotEmpty()) {
            val maxSide = pending.maxOf { it.maxSide }
            val (w, h) = fitSize(buf.width, buf.height, maxSide)
            val nv21 = runCatching { buf.cropAndScale(0, 0, buf.width, buf.height, w, h).let { s -> s.toI420().also { s.release() } }?.let { toNv21(it, w, h) } }.getOrNull()
            val rot = frame.rotation
            work.execute {
                for (s in pending) s.result.complete(nv21?.let { runCatching { jpeg(it, w, h, rot, s.quality) }.getOrNull() })
            }
        }
        recorder?.let { rec ->
            if (rec.wants(frame.timestampNs)) {
                val (w, h) = fitSize(buf.width, buf.height, 1280)
                val i420 = runCatching { buf.cropAndScale(0, 0, buf.width, buf.height, w, h).let { s -> s.toI420().also { s.release() } } }.getOrNull()
                if (i420 != null) rec.offer(i420, frame.timestampNs)
            }
        }
    }

    private fun toNv21(b: VideoFrame.I420Buffer, w: Int, h: Int): ByteArray = try {
        fun plane(buf: java.nio.ByteBuffer, stride: Int, rows: Int, width: Int) = ByteArray(stride * (rows - 1) + width).also { buf.duplicate().get(it) }
        i420ToNv21(w, h, plane(b.dataY, b.strideY, h, w), b.strideY, plane(b.dataU, b.strideU, h / 2, w / 2), b.strideU,
            plane(b.dataV, b.strideV, h / 2, w / 2), b.strideV)
    } finally { b.release() }

    private fun jpeg(nv21: ByteArray, w: Int, h: Int, rotation: Int, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        YuvImage(nv21, ImageFormat.NV21, w, h, null).compressToJpeg(Rect(0, 0, w, h), quality, out)
        if (rotation % 360 == 0) return out.toByteArray()
        val bmp = BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size())
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        return ByteArrayOutputStream().also { rotated.compress(Bitmap.CompressFormat.JPEG, quality, it); bmp.recycle(); rotated.recycle() }.toByteArray()
    }
}

/**
 * Records H.264 MP4 (no audio) from I420 frames, 15 fps, ~1.2 Mbit/s (15 seconds ≈ 2.3 MB). Encoding runs on its own thread; the queue
 * is short and drops frames when full (never slowing the camera thread). [onDone] is called exactly once.
 */
internal class Mp4Recorder(private val file: File, private val maxMs: Long, private val rotation: Int, private val onDone: (Boolean) -> Unit) {
    private val pacer = FramePacer(66)
    private val thread = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "recam-recorder").apply { isDaemon = true } }
    private val queued = AtomicInteger(0)
    @Volatile private var stopping = false
    private var finished = false
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var trackIndex = -1
    private var frames = 0
    private var firstNs = -1L
    private var width = 0; private var height = 0

    init {
        // The camera stopped sending frames (device asleep, camera switched): still finishes on time.
        thread.schedule({ stopping = true; finish(frames > 0) }, maxMs + 1500, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    fun wants(timestampNs: Long): Boolean = !stopping && queued.get() < 4 && pacer.take(timestampNs)

    fun offer(frame: VideoFrame.I420Buffer, timestampNs: Long) {
        queued.incrementAndGet()
        thread.execute {
            try {
                if (!stopping && !finished) encode(frame, timestampNs)
            } catch (e: Throwable) {
                finish(false)
            } finally { frame.release(); queued.decrementAndGet() }
        }
    }

    fun stop() {
        if (stopping) return
        stopping = true
        thread.execute { finish(frames > 0) }
    }

    private fun encode(b: VideoFrame.I420Buffer, ts: Long) {
        if (firstNs < 0) {
            firstNs = ts; width = b.width; height = b.height
            val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 1_200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 15)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply { configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); start() }
            file.parentFile?.mkdirs()
            muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).apply { setOrientationHint(rotation) }
        }
        if (b.width != width || b.height != height) return   // quality changed midway: drop frames of another size
        val ptsUs = (ts - firstNs) / 1000
        if (ptsUs > maxMs * 1000) { stopping = true; finish(frames > 0); return }
        val c = codec!!
        val idx = c.dequeueInputBuffer(20_000)
        if (idx >= 0) {
            val img = c.getInputImage(idx)!!
            val planes = img.planes
            copyPlane(b.dataY, b.strideY, width, height, planes[0])
            copyPlane(b.dataU, b.strideU, width / 2, height / 2, planes[1])
            copyPlane(b.dataV, b.strideV, width / 2, height / 2, planes[2])
            c.queueInputBuffer(idx, 0, width * height * 3 / 2, ptsUs, 0)
            frames++
        }
        drain(false)
    }

    private fun copyPlane(src: java.nio.ByteBuffer, stride: Int, w: Int, h: Int, dst: android.media.Image.Plane) {
        val out = dst.buffer; val ps = dst.pixelStride; val rs = dst.rowStride
        val s = src.duplicate()
        val row = ByteArray(w)
        for (y in 0 until h) {
            s.position(y * stride); s.get(row, 0, w)
            if (ps == 1) { out.position(y * rs); out.put(row, 0, w) }
            else for (x in 0 until w) out.put(y * rs + x * ps, row[x])
        }
    }

    private fun drain(end: Boolean) {
        val c = codec ?: return
        val info = MediaCodec.BufferInfo()
        var waits = 0
        while (true) {
            val idx = c.dequeueOutputBuffer(info, if (end) 20_000 else 0)
            when {
                idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end || ++waits > 100) return else continue
                idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { trackIndex = muxer!!.addTrack(c.outputFormat); muxer!!.start() }
                idx >= 0 -> {
                    val data = c.getOutputBuffer(idx)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && trackIndex >= 0) { data.position(info.offset); data.limit(info.offset + info.size); muxer!!.writeSampleData(trackIndex, data, info) }
                    c.releaseOutputBuffer(idx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    private fun finish(ok: Boolean) {
        if (finished) return
        finished = true
        var good = ok
        runCatching {
            codec?.let { c ->
                val idx = c.dequeueInputBuffer(50_000)
                if (idx >= 0) { c.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); drain(true) }
            }
        }.onFailure { good = false }
        runCatching { codec?.stop(); codec?.release() }
        runCatching { if (trackIndex >= 0) muxer?.stop() }.onFailure { good = false }
        runCatching { muxer?.release() }
        if (trackIndex < 0) good = false
        if (!good) file.delete()
        thread.shutdown()
        onDone(good)
    }
}
