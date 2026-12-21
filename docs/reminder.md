# appkit-reminder

Reminders as **local notifications** that fire even when the app is closed (Android `AlarmManager`, iOS `UNUserNotificationCenter`). Needs only `appkit-core`.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-reminder") }
```

Every reminder has an app-chosen `id`: scheduling the same `id` again **replaces** it. Repeating reminders (`Daily`, `Weekly`) stay **on the wall-clock time** across daylight saving
(8:00 stays 8:00, tested), instead of adding a fixed 24 hours. A one-time reminder in the past is rejected (`IllegalArgumentException`).

<!-- snippet: reminder-schedule -->
```kotlin
val reminders = Reminders(platformReminderBackend("my-app"), MemoryKeyValueStore())   // real app: AppKit.storage.prefs
reminders.schedule(Reminder(id = "ride", title = "Ride", body = "90-minute base ride", atEpochMs = tomorrow7am))
reminders.schedule(Reminder("weigh-in", "Weigh-in", atEpochMs = tomorrow7am, repeat = Repeat.Daily))   // daily, correct across daylight saving
reminders.schedule(Reminder("ride", "Ride (moved)", atEpochMs = tomorrow7am + 3_600_000))            // same id = REPLACE, never a duplicate
val pending = reminders.list()                       // 2 reminders: ride, weigh-in
reminders.cancel("weigh-in")                         // cancel one; cancelAll() cancels everything
reminders.restoreAll()                               // call on app start: re-arms active reminders (Android also does this after reboot)
```
<!-- /snippet -->

## Android setup

1. `Application.onCreate`:
   ```kotlin
   AppKitAndroid.init(this)
   AppKitReminders.install(Reminders(platformReminderBackend("my-app"), AppKit.storage.prefs), smallIcon = R.drawable.ic_stat)
   ```
   (the receiver runs before any UI exists, so it needs a place to get `Reminders` from).
2. The module manifest already declares the receiver and the `POST_NOTIFICATIONS` and `RECEIVE_BOOT_COMPLETED` permissions (merged into the app). Android 13+: ask for notification permission with `AppKitPush.requestPermission(activity)`.
3. Tapping the notification opens the app with `appkit_push_type=reminder`, `appkit_push_id=<id>` — the same keys as `AppKitPush.handleIntent`, so navigation shares `PushNavigation`.
4. Alarms use `setAndAllowWhileIdle` (no exact-alarm permission needed): they can be a few minutes late in battery saver. After a reboot `BootReceiver` re-arms them.

## iOS setup

Ask for permission like push (`UNUserNotificationCenter.requestAuthorization`). Repeating reminders use the OS repeating calendar triggers, so they fire with the app closed. iOS allows at most **64 pending notifications** per app.

## Verified / not verified

Verified (JVM): schedule/replace/cancel, restore after restart, repeats across DST, weekly repeats from far-away dates, real firing on desktop. **Not verified:** Android and iOS (need devices).
