package kmp.bootstrap.appkit

import kmp.bootstrap.appkit.reminder.Reminder
import kmp.bootstrap.appkit.reminder.Reminders
import kmp.bootstrap.appkit.reminder.Repeat
import kmp.bootstrap.appkit.reminder.platformReminderBackend
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Clock
import kotlin.test.Test
import kotlin.test.assertEquals

/** RUNNABLE EXAMPLES for appkit-reminder. See the note in CoreExamples. */
class ReminderExamples {
    @Test fun schedule() = runBlocking {
        val tomorrow7am = Clock.System.now().toEpochMilliseconds() + 24 * 3_600_000L
        // region: reminder-schedule
        val reminders = Reminders(platformReminderBackend("my-app"), MemoryKeyValueStore())   // real app: AppKit.storage.prefs
        reminders.schedule(Reminder(id = "ride", title = "Ride", body = "90-minute base ride", atEpochMs = tomorrow7am))
        reminders.schedule(Reminder("weigh-in", "Weigh-in", atEpochMs = tomorrow7am, repeat = Repeat.Daily))   // daily, correct across daylight saving
        reminders.schedule(Reminder("ride", "Ride (moved)", atEpochMs = tomorrow7am + 3_600_000))            // same id = REPLACE, never a duplicate
        val pending = reminders.list()                       // 2 reminders: ride, weigh-in
        reminders.cancel("weigh-in")                         // cancel one; cancelAll() cancels everything
        reminders.restoreAll()                               // call on app start: re-arms active reminders (Android also does this after reboot)
        // endregion
        assertEquals(2, pending.size); assertEquals(listOf("ride"), reminders.list().map { it.id })
        reminders.cancelAll()
    }
}
