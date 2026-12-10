package kmp.bootstrap.appkit

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

/*
 * Log dùng ở bất kỳ đâu:   AppLog.i("auth", "session refreshed", "uid" to 42)
 * Bật một lần lúc khởi động:  AppLog.install(ConsoleSink(), RotatingFileSink(platformLogDir("my-app")))
 *                             AppLog.setContext("plat" to "android", "ver" to "1.2.0")   // trường chung của mọi dòng
 * Chuẩn dòng log (docs/logging.md): MỘT ĐỐI TƯỢNG JSON MỘT DÒNG, khoá theo thứ tự `ts level src comp msg`, rồi trường chung,
 * rồi trường của sự kiện, cuối cùng `err`. `msg` là câu TIẾNG ANH CỐ ĐỊNH (không ghép biến vào): biến để thành trường riêng,
 * để đếm/lọc được theo `msg`. Server (Go) của app theo đúng chuẩn này; vector khoá ở docs/log-vectors.json.
 * File log tự xoay vòng (xem RotatingFileSink) nên không bao giờ phình vô hạn trên máy người dùng.
 */

enum class LogLevel(val label: String) {
    Debug("D"), Info("I"), Warn("W"), Error("E");
    /** Tên trong dòng JSON: `debug`, `info`, `warn`, `error`. */
    val wire: String get() = name.lowercase()
}

/**
 * Một sự kiện log. [src] là nguồn (`app` hoặc `server`), [context] là trường chung (nền tảng, phiên bản…),
 * [fields] là trường riêng của sự kiện, [err] là "Kiểu: thông điệp" của lỗi đi kèm.
 */
data class LogEvent(
    val tsMillis: Long,
    val level: LogLevel,
    val src: String,
    val comp: String,
    val msg: String,
    val context: List<Pair<String, Any?>> = emptyList(),
    val fields: List<Pair<String, Any?>> = emptyList(),
    val err: String? = null,
)

interface LogSink {
    fun write(level: LogLevel, tag: String, message: String, error: Throwable?)

    /** Sink cũ chỉ nhận chuỗi: trường được nối sau thông điệp dạng `k=v`. Sink mới (file JSON) ghi đè hàm này. */
    fun write(event: LogEvent) = write(event.level, event.comp, LogLine.human(event), null)
}

object AppLog {
    private var sinks: List<LogSink> = emptyList()
    var minLevel: LogLevel = LogLevel.Debug

    /** Nguồn ghi vào khoá `src` của mọi dòng: `app` cho app, server dùng `server`. */
    var src: String = "app"

    /** Trường chung của mọi dòng (đặt lại toàn bộ). Ví dụ: `"plat" to "android", "ver" to "1.2.0", "mode" to "viewer"`. */
    var context: List<Pair<String, Any?>> = emptyList()
        private set

    fun setContext(vararg fields: Pair<String, Any?>) { context = fields.toList() }

    /** Đặt/đổi MỘT trường chung (giữ thứ tự cũ); giá trị `null` thì bỏ trường đó. */
    fun putContext(key: String, value: Any?) {
        val rest = context.filter { it.first != key }
        context = if (value == null) rest else if (rest.size == context.size) rest + (key to value) else context.map { if (it.first == key) key to value else it }
    }

    fun install(vararg sinks: LogSink) { this.sinks = sinks.toList() }

    fun d(comp: String, msg: String, vararg fields: Pair<String, Any?>) = log(LogLevel.Debug, comp, msg, fields.toList(), null)
    fun i(comp: String, msg: String, vararg fields: Pair<String, Any?>) = log(LogLevel.Info, comp, msg, fields.toList(), null)
    fun w(comp: String, msg: String, error: Throwable?) = log(LogLevel.Warn, comp, msg, emptyList(), error)
    fun w(comp: String, msg: String, vararg fields: Pair<String, Any?>, error: Throwable? = null) = log(LogLevel.Warn, comp, msg, fields.toList(), error)
    fun e(comp: String, msg: String, error: Throwable?) = log(LogLevel.Error, comp, msg, emptyList(), error)
    fun e(comp: String, msg: String, vararg fields: Pair<String, Any?>, error: Throwable? = null) = log(LogLevel.Error, comp, msg, fields.toList(), error)

    fun log(level: LogLevel, tag: String, message: String, error: Throwable?) = log(level, tag, message, emptyList(), error)

    fun log(level: LogLevel, comp: String, msg: String, fields: List<Pair<String, Any?>>, error: Throwable?) {
        if (level.ordinal < minLevel.ordinal) return
        val event = LogEvent(Clock.System.now().toEpochMilliseconds(), level, src, comp, msg, context, fields,
            error?.let { "${it::class.simpleName}: ${it.message}" })
        sinks.forEach { runCatching { it.write(event) } } // log hỏng không bao giờ làm app hỏng
    }
}

/**
 * Mã hoá MỘT dòng log theo chuẩn (docs/logging.md). Hàm thuần, server Go làm y hệt (kiểm bằng docs/log-vectors.json).
 *
 * - `ts`: UTC, luôn đủ 3 chữ số mili-giây (`2026-12-04T03:00:00.120Z`).
 * - Khoá dành riêng `ts level src comp msg err` không bị trường khác ghi đè (trường trùng tên bị bỏ); trường sự kiện
 *   trùng tên với trường chung thì trường sự kiện thắng (trường chung đó bỏ).
 * - Che theo TÊN khoá (không phân biệt hoa thường): chứa `password`/`passwd` → `[redacted]`; chứa `token`, `secret`,
 *   `api_key`, `authorization` → [Redactor.mask] (giữ 20 ký tự cuối khi đủ dài; `Bearer ` đầu giá trị được giữ).
 *   Mọi giá trị chuỗi khác (cả `msg`, `err`) đi qua [Redactor.redact] (bắt `token=…`, `Bearer …` trong câu tự do).
 * - Giá trị: chuỗi, số nguyên, `true/false`, `null`; số thực nguyên vẹn in như số nguyên (`1.0` → `1`), nên dùng số nguyên
 *   (ms, kbps) để hai bên in giống nhau. Kiểu khác in bằng `toString()` thành chuỗi.
 * - Chuỗi JSON chỉ thoát `"`, `\`, ký tự điều khiển (`\n \r \t \b \f`, còn lại `\u00xx`); chữ có dấu giữ nguyên UTF-8.
 */
object LogLine {
    val RESERVED = setOf("ts", "level", "src", "comp", "msg", "err")

    fun encode(e: LogEvent, redact: (String) -> String = Redactor::redact): String = buildString {
        append("{\"ts\":"); str(this, timestamp(e.tsMillis))
        append(",\"level\":"); str(this, e.level.wire)
        append(",\"src\":"); str(this, e.src)
        append(",\"comp\":"); str(this, e.comp)
        append(",\"msg\":"); str(this, redact(e.msg))
        val eventKeys = e.fields.map { it.first }.toSet()
        val seen = HashSet<String>()
        for ((k, v) in e.context.filter { it.first !in eventKeys } + e.fields) {
            if (k in RESERVED || !seen.add(k)) continue
            append(','); str(this, k); append(':'); value(this, k, v, redact)
        }
        if (e.err != null) { append(",\"err\":"); str(this, redact(e.err)) }
        append('}')
    }

    /** Dạng đọc bằng mắt cho console: `msg k=v k2=v2 | err` (đã che như dòng JSON). */
    fun human(e: LogEvent, redact: (String) -> String = Redactor::redact): String = buildString {
        append(redact(e.msg))
        for ((k, v) in e.fields) { append(' ').append(k).append('='); append(masked(k, v, redact)?.toString() ?: "null") }
        if (e.err != null) append(" | ").append(redact(e.err))
    }

    /** `2026-12-04T03:00:00.120Z`: UTC, đủ 3 chữ số mili-giây (Instant.toString bỏ phần lẻ khi bằng 0). */
    fun timestamp(ms: Long): String {
        val t = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.UTC)
        fun p(n: Int, w: Int = 2) = n.toString().padStart(w, '0')
        return "${p(t.year, 4)}-${p(t.monthNumber)}-${p(t.dayOfMonth)}T${p(t.hour)}:${p(t.minute)}:${p(t.second)}.${p(t.nanosecond / 1_000_000, 3)}Z"
    }

    private fun masked(key: String, v: Any?, redact: (String) -> String): Any? {
        val k = key.lowercase()
        return when {
            k.contains("password") || k.contains("passwd") -> "[redacted]"
            SECRET_KEYS.any { k.contains(it) } && v != null -> {
                val s = v.toString()
                if (s.startsWith("Bearer ", ignoreCase = true)) s.substring(0, 7) + Redactor.mask(s.substring(7)) else Redactor.mask(s)
            }
            v is String -> redact(v)
            else -> v
        }
    }
    private val SECRET_KEYS = listOf("token", "secret", "api_key", "authorization")

    private fun value(sb: StringBuilder, key: String, v: Any?, redact: (String) -> String) {
        when (val m = masked(key, v, redact)) {
            null -> sb.append("null")
            is Boolean -> sb.append(m)
            is Int, is Long, is Short, is Byte -> sb.append(m.toString())
            is Double -> number(sb, m)
            is Float -> number(sb, m.toDouble())
            is String -> str(sb, m)
            else -> str(sb, redact(m.toString()))
        }
    }

    private fun number(sb: StringBuilder, d: Double) {
        if (!d.isFinite()) { sb.append("null"); return }
        if (d == kotlin.math.floor(d) && kotlin.math.abs(d) < 1e15) sb.append(d.toLong()) else sb.append(d.toString())
    }

    private const val HEX = "0123456789abcdef"
    private fun str(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) when (c) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            '\b' -> sb.append("\\b")
            '\u000C' -> sb.append("\\f")
            else -> if (c < ' ') sb.append("\\u00").append(HEX[c.code shr 4]).append(HEX[c.code and 15]) else sb.append(c)
        }
        sb.append('"')
    }
}

/**
 * Che thứ không bao giờ được nằm trong file log: mật khẩu, token, khoá API, header Authorization.
 *
 * Để TRA LOG (biết hai dòng nói về cùng một token), token/khoá giữ lại [TAIL] ký tự cuối: `[redacted…c123x]`.
 * Hai ngoại lệ có chủ ý: (1) MẬT KHẨU luôn che hẳn — đuôi của mật khẩu là một phần mật khẩu; (2) giá trị ngắn
 * (< [MIN_FOR_TAIL] ký tự) che hẳn, để phần bị che luôn còn ít nhất 20 ký tự (đủ khó đoán).
 */
object Redactor {
    const val TAIL = 20
    const val MIN_FOR_TAIL = 40

    private val passwordRule = Regex("(?i)(\"?(?:password|passwd)\"?\\s*[:=]\\s*\"?)([^\"\\s,}&]+)")
    private val tokenRules = listOf(
        Regex("(?i)(\"?(?:refresh_token|access_token|token|secret|api_key)\"?\\s*[:=]\\s*\"?)([^\"\\s,}&]+)"),
        Regex("(?i)(authorization\\s*[:=]\\s*(?:bearer\\s+)?)([^\\s\"]+)"),
        Regex("(?i)(bearer\\s+)([A-Za-z0-9._~+/=-]{8,})"),
    )

    /** `[redacted]` hoặc `[redacted…<[TAIL] ký tự cuối>]` (chỉ khi dài ít nhất [MIN_FOR_TAIL]). */
    fun mask(value: String): String =
        if (value.length >= MIN_FOR_TAIL && !value.startsWith("[redacted")) "[redacted…${value.takeLast(TAIL)}]" else "[redacted]"

    fun redact(text: String): String {
        var out = passwordRule.replace(text) { it.groupValues[1] + "[redacted]" }
        for (rule in tokenRules) out = rule.replace(out) { it.groupValues[1] + mask(it.groupValues[2]) }
        return out
    }
}

/** In ra console của nền tảng (logcat / NSLog / stdout). */
class ConsoleSink : LogSink {
    override fun write(level: LogLevel, tag: String, message: String, error: Throwable?) =
        platformConsole(level, tag, if (error == null) message else "$message — ${error::class.simpleName}: ${error.message}")
}
expect fun platformConsole(level: LogLevel, tag: String, message: String)

/** Thư mục log theo nền tảng (Android: filesDir/logs · iOS: Library/Caches/logs · desktop: ~/.appkit/logs). */
expect fun platformLogDir(appName: String): Path

/**
 * Ghi log ra file và TỰ XOAY VÒNG: khi file hiện tại vượt [maxBytes] thì đổi `app.log` → `app.log.1` → `app.log.2`…,
 * giữ [keepFiles] file cũ (cái cũ nhất bị xoá), và xoá file quá [maxAgeMillis] (mặc định 15 ngày; null = không xoá theo tuổi).
 * Ghi qua một hàng đợi một luồng nên thứ tự đúng và không cần khoá; mọi dòng đều qua [redact] trước khi xuống đĩa.
 */
class RotatingFileSink(
    private val dir: Path,
    private val baseName: String = "app",
    private val maxBytes: Long = 1_000_000,
    private val keepFiles: Int = 5,
    private val maxAgeMillis: Long? = 15L * 24 * 3600 * 1000,
    private val fs: FileSystem = platformFileSystem,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val redact: (String) -> String = Redactor::redact,
) : LogSink {
    private sealed interface Job
    private class Line(val text: String) : Job
    private class Flush(val done: CompletableDeferred<Unit>) : Job

    private val queue = Channel<Job>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val current: Path get() = dir / "$baseName.log"

    init {
        fs.createDirectories(dir)
        scope.launch {
            for (job in queue) when (job) {
                is Line -> runCatching { append(job.text) }
                is Flush -> job.done.complete(Unit)
            }
        }
    }

    override fun write(level: LogLevel, tag: String, message: String, error: Throwable?) =
        write(LogEvent(now(), level, AppLog.src, tag, message, err = error?.let { "${it::class.simpleName}: ${it.message}" }))

    /** Một dòng JSON theo chuẩn ([LogLine.encode]); `ts` lấy từ đồng hồ của sink (để test dời được giờ). */
    override fun write(event: LogEvent) {
        queue.trySend(Line(LogLine.encode(event.copy(tsMillis = now()), redact) + "\n"))
    }

    /** Chờ mọi dòng đã gửi được ghi xong (dùng khi thoát app hoặc trong test). */
    suspend fun flush() { val d = CompletableDeferred<Unit>(); queue.send(Flush(d)); d.await() }

    private fun append(line: String) {
        val size = if (fs.exists(current)) fs.metadata(current).size ?: 0L else 0L
        if (size >= maxBytes) rotate()
        fs.appendingSink(current).buffer().use { it.writeUtf8(line) }
        pruneOld()
    }

    private fun rotate() {
        val oldest = dir / "$baseName.log.$keepFiles"
        if (fs.exists(oldest)) fs.delete(oldest)
        for (i in keepFiles - 1 downTo 1) {
            val from = dir / "$baseName.log.$i"
            if (fs.exists(from)) fs.atomicMove(from, dir / "$baseName.log.${i + 1}")
        }
        if (fs.exists(current)) fs.atomicMove(current, dir / "$baseName.log.1")
    }

    private fun pruneOld() {
        val limit = maxAgeMillis ?: return
        for (i in 1..keepFiles) {
            val f = dir / "$baseName.log.$i"
            val modified = if (fs.exists(f)) fs.metadataOrNull(f)?.lastModifiedAtMillis else null
            if (modified != null && now() - modified > limit) fs.delete(f)
        }
    }

    /** Đọc lại log hiện tại + các file cũ (mới nhất trước) — để màn "gửi log cho người hỗ trợ". */
    fun readAll(): String = buildString {
        for (f in listOf(current) + (1..keepFiles).map { dir / "$baseName.log.$it" })
            if (fs.exists(f)) append(fs.source(f).buffer().use { it.readUtf8() })
    }
}

/** Một dòng log ra console của máy: "D/http: GET /x -> 200". */
internal fun consoleLine(level: LogLevel, tag: String, message: String): String = "${level.label}/$tag: $message"

/** Dùng chuỗi làm CHUỖI ĐỊNH DẠNG kiểu printf/NSLog mà không có tham số: nhân đôi '%' để "%20", "%@" không đòi tham số không tồn tại. */
internal fun formatSafe(text: String): String = text.replace("%", "%%")
