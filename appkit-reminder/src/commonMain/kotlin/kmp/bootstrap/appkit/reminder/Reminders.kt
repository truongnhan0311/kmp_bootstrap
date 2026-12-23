package kmp.bootstrap.appkit.reminder

import kmp.bootstrap.appkit.AppLog
import kmp.bootstrap.appkit.KeyValueStore
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/*
 * Reminders as LOCAL NOTIFICATIONS — they fire even when the app is closed (unlike AppTimers, which run only while the app is open).
 *
 *     val reminders = Reminders(platformReminderBackend("my-app"), AppKit.storage.prefs)
 *     reminders.schedule(Reminder("ride-tomorrow", "Ride", "90-minute base ride", atEpochMs = tomorrow7am))
 *     reminders.schedule(Reminder("weigh-in", "Weigh-in", "", atEpochMs = next8am, repeat = Repeat.Daily))
 *     reminders.cancel("ride-tomorrow")
 *     reminders.restoreAll()        // call at app start (Android also calls it after reboot) to re-arm active reminders
 *
 * Every reminder has an app-chosen `id`: scheduling the same `id` again REPLACES it. Repeating reminders stay ON THE WALL-CLOCK TIME across daylight saving
 * (8:00 stays 8:00), never adding a fixed 24 hours. Tapping the notification opens the app through `PushNavigation` with `type = "reminder"`, `id`.
 * Asking for notification permission is the app's job (Android 13+: AppKitPush.requestPermission; iOS: UNUserNotificationCenter.requestAuthorization).
 */
enum class Repeat { None, Daily, Weekly }

@Serializable
data class Reminder(
    val id: String,
    val title: String,
    val body: String = "",
    /** The first reminder time (epoch ms). */
    val atEpochMs: Long,
    val repeat: Repeat = Repeat.None,
    /** Attached data, returned when the notification is tapped. */
    val data: Map<String, String> = emptyMap(),
)

/** The platform part: real OS alarms/notification schedules. */
interface ReminderBackend {
    /** Sets (or replaces) one reminder at [fireAtMs]. For repeating reminders [Reminders.onFired] is called to set the next one. */
    suspend fun arm(reminder: Reminder, fireAtMs: Long)
    suspend fun disarm(id: String)
}

expect fun platformReminderBackend(appName: String): ReminderBackend

/** The next reminder time AFTER [nowMs] (null if none). Repeating reminders keep the wall-clock time in [zone]. */
fun Reminder.nextFireAfter(nowMs: Long, zone: TimeZone = TimeZone.currentSystemDefault()): Long? {
    if (atEpochMs > nowMs) return atEpochMs
    val unit = when (repeat) { Repeat.None -> return null; Repeat.Daily -> DateTimeUnit.DAY; Repeat.Weekly -> DateTimeUnit.WEEK }
    var t = Instant.fromEpochMilliseconds(atEpochMs)
    // jump close to now, then step one period at a time, so reminders set long ago do not loop thousands of times
    val cycleMs = if (repeat == Repeat.Daily) 86_400_000L else 7 * 86_400_000L
    val skip = ((nowMs - atEpochMs) / cycleMs - 1).coerceAtLeast(0)
    if (skip > 0) t = t.plus(skip.toInt(), unit, zone)
    while (t.toEpochMilliseconds() <= nowMs) t = t.plus(1, unit, zone)
    return t.toEpochMilliseconds()
}

class Reminders(
    private val backend: ReminderBackend,
    private val store: KeyValueStore,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Reminder.serializer())

    fun list(): List<Reminder> = store.get(KEY)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()
    private fun save(all: List<Reminder>) = store.put(KEY, if (all.isEmpty()) null else json.encodeToString(serializer, all))

    /** Sets or replaces a reminder. Throws [IllegalArgumentException] if it can never fire (in the past and not repeating, empty id/title). */
    suspend fun schedule(reminder: Reminder) {
        require(reminder.id.isNotBlank()) { "reminder id must not be blank" }
        require(reminder.title.isNotBlank()) { "reminder title must not be blank" }
        val fireAt = requireNotNull(reminder.nextFireAfter(now(), zone)) { "reminder '${reminder.id}' is in the past and does not repeat" }
        save(list().filterNot { it.id == reminder.id } + reminder)
        backend.arm(reminder, fireAt)
        AppLog.i("reminder", "scheduled '${reminder.id}' repeat=${reminder.repeat}")
    }

    suspend fun cancel(id: String) { save(list().filterNot { it.id == id }); backend.disarm(id) }

    suspend fun cancelAll() { list().forEach { backend.disarm(it.id) }; save(emptyList()) }

    /** Re-arms every active reminder (app start, or after reboot); one-time reminders in the past are dropped. */
    suspend fun restoreAll() {
        val live = list().filter { it.nextFireAfter(now(), zone) != null }
        live.forEach { backend.arm(it, it.nextFireAfter(now(), zone)!!) }
        if (live.size != list().size) save(live)
    }

    /** Called by the platform when a reminder fires: repeating → set the next one, one-time → remove it. Returns that reminder (to show/navigate). */
    suspend fun onFired(id: String): Reminder? {
        val r = list().firstOrNull { it.id == id } ?: return null
        val next = if (r.repeat == Repeat.None) null else r.copy(atEpochMs = r.atEpochMs).nextFireAfter(now(), zone)
        if (next != null) backend.arm(r, next) else save(list().filterNot { it.id == id })
        return r
    }

    private companion object { const val KEY = "reminders.v1" }
}
