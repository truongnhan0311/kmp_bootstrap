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
 * Log from anywhere:   AppLog.i("auth", "session refreshed", "uid" to 42)
 * Install once at startup:  AppLog.install(ConsoleSink(), RotatingFileSink(platformLogDir("my-app")))
 *                             AppLog.setContext("plat" to "android", "ver" to "1.2.0")   // fields shared by every line
 * Line format (docs/logging.md): ONE JSON OBJECT PER LINE, keys in the order `ts level src comp msg`, then shared fields,
 * then event fields, finally `err`. `msg` is a FIXED ENGLISH phrase (no variables in it): variables become their own fields,
 * so lines can be counted/filtered by `msg`. The app's (Go) server follows the same format; test vectors in docs/log-vectors.json.
 * Log files rotate (see RotatingFileSink), so they never grow without bound on users' devices.
 */

enum class LogLevel(val label: String) {
    Debug("D"), Info("I"), Warn("W"), Error("E");
    /** The name in the JSON line: `debug`, `info`, `warn`, `error`. */
    val wire: String get() = name.lowercase()
}

/**
 * One log event. [src] is the source (`app` or `server`), [context] the shared fields (platform, version…),
 * [fields] the event's own fields, [err] the "Type: message" of the attached error.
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

    /** Old sinks only take a string: fields are appended to the message as `k=v`. New sinks (JSON files) override this. */
    fun write(event: LogEvent) = write(event.level, event.comp, LogLine.human(event), null)
}

object AppLog {
    private var sinks: List<LogSink> = emptyList()
    var minLevel: LogLevel = LogLevel.Debug

    /** The source written to the `src` key of every line: `app` for apps, servers use `server`. */
    var src: String = "app"

    /** Fields shared by every line (replaces all of them). Example: `"plat" to "android", "ver" to "1.2.0", "mode" to "viewer"`. */
    var context: List<Pair<String, Any?>> = emptyList()
        private set

    fun setContext(vararg fields: Pair<String, Any?>) { context = fields.toList() }

    /** Sets/changes ONE shared field (keeping the old order); a `null` value removes it. */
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
        sinks.forEach { runCatching { it.write(event) } } // a failing log never breaks the app
    }
}

/**
 * Encodes ONE log line per the standard (docs/logging.md). A pure function; the Go server does exactly the same (checked with docs/log-vectors.json).
 *
 * - `ts`: UTC, always 3 millisecond digits (`2026-12-04T03:00:00.120Z`).
 * - Reserved keys `ts level src comp msg err` cannot be overwritten by other fields (a field with that name is dropped); an event field
 *   with the same name as a shared field wins (that shared field is dropped).
 * - Masking by key NAME (case-insensitive): containing `password`/`passwd` → `[redacted]`; containing `token`, `secret`,
 *   `api_key`, `authorization` → [Redactor.mask] (keeps the last 20 characters when long enough; a leading `Bearer ` is kept).
 *   Every other string value (including `msg`, `err`) goes through [Redactor.redact] (catches `token=…`, `Bearer …` in free text).
 * - Values: strings, integers, `true/false`, `null`; whole floats print as integers (`1.0` → `1`), so prefer integers
 *   (ms, kbps) so both sides print the same. Other types print as strings via `toString()`.
 * - JSON strings escape only `"`, `\`, control characters (`\n \r \t \b \f`, others `\u00xx`); accented letters stay UTF-8.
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

    /** Human-readable form for the console: `msg k=v k2=v2 | err` (masked like the JSON line). */
    fun human(e: LogEvent, redact: (String) -> String = Redactor::redact): String = buildString {
        append(redact(e.msg))
        for ((k, v) in e.fields) { append(' ').append(k).append('='); append(masked(k, v, redact)?.toString() ?: "null") }
        if (e.err != null) append(" | ").append(redact(e.err))
    }

    /** `2026-12-04T03:00:00.120Z`: UTC with 3 millisecond digits (Instant.toString drops the fraction when it is zero). */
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
 * Masks what must never be in a log file: passwords, tokens, API keys, Authorization headers.
 *
 * For LOOKUPS (knowing two lines are about the same token), tokens/keys keep their last [TAIL] characters: `[redacted…c123x]`.
 * Two deliberate exceptions: (1) PASSWORDS are always fully masked — the tail of a password is part of the password; (2) short values
 * (< [MIN_FOR_TAIL] characters) are fully masked, so the hidden part is always at least 20 characters (hard enough to guess).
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

    /** `[redacted]` or `[redacted…<last [TAIL] characters>]` (only when at least [MIN_FOR_TAIL] long). */
    fun mask(value: String): String =
        if (value.length >= MIN_FOR_TAIL && !value.startsWith("[redacted")) "[redacted…${value.takeLast(TAIL)}]" else "[redacted]"

    fun redact(text: String): String {
        var out = passwordRule.replace(text) { it.groupValues[1] + "[redacted]" }
        for (rule in tokenRules) out = rule.replace(out) { it.groupValues[1] + mask(it.groupValues[2]) }
        return out
    }
}

/** Prints to the platform console (logcat / NSLog / stdout). */
class ConsoleSink : LogSink {
    override fun write(level: LogLevel, tag: String, message: String, error: Throwable?) =
        platformConsole(level, tag, if (error == null) message else "$message — ${error::class.simpleName}: ${error.message}")
}
expect fun platformConsole(level: LogLevel, tag: String, message: String)

/** Log folder per platform (Android: filesDir/logs · iOS: Library/Caches/logs · desktop: ~/.appkit/logs). */
expect fun platformLogDir(appName: String): Path

/**
 * Writes logs to files and ROTATES them: when the current file exceeds [maxBytes], `app.log` → `app.log.1` → `app.log.2`…,
 * keeping [keepFiles] old files (the oldest is deleted), and deletes files older than [maxAgeMillis] (15 days by default; null = no age limit).
 * Writes go through a single-threaded queue, so order is preserved without locks; every line goes through [redact] before reaching disk.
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

    /** One JSON line per the standard ([LogLine.encode]); `ts` comes from the sink's clock (so tests can move time). */
    override fun write(event: LogEvent) {
        queue.trySend(Line(LogLine.encode(event.copy(tsMillis = now()), redact) + "\n"))
    }

    /** Waits until every sent line is written (on app exit or in tests). */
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

    /** Reads the current log + old files (newest first) — for a "send logs to support" screen. */
    fun readAll(): String = buildString {
        for (f in listOf(current) + (1..keepFiles).map { dir / "$baseName.log.$it" })
            if (fs.exists(f)) append(fs.source(f).buffer().use { it.readUtf8() })
    }
}

/** One console log line: "D/http: GET /x -> 200". */
internal fun consoleLine(level: LogLevel, tag: String, message: String): String = "${level.label}/$tag: $message"

/** Uses a string as a printf/NSLog FORMAT STRING without arguments: doubles '%' so "%20", "%@" do not ask for missing arguments. */
internal fun formatSafe(text: String): String = text.replace("%", "%%")
