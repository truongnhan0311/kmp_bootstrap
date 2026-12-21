# Push notifications (FCM) — app setup

The shared part lives in the kit (`kmp.bootstrap.appkit.push`). Each app only does the platform steps below.
The setup comes from two apps running in production (Android message service, iOS `AppDelegate.swift`).

## Server side (most important)
- Send **data-only** payloads (no top-level `notification`). With `notification`, Android shows it by itself in the background and **never calls** `onMessageReceived` — no app code runs.
- Standard `data`: `type`, `id` (or `uuid`), `title`, `body`, optional `silent=1` (update data only, no notification) and `quiet=1` (show the notification without sound or vibration, kit ≥ 0.2.5; on iOS also omit `aps.sound`).
- iOS: `content-available: 1` so the system wakes the app for ~30 seconds in the background.
- Never put secrets in notifications (the lock screen and Google/Apple servers can see them).

## In the app (common)

<!-- snippet: push-register -->
```kotlin
val push = PushManager(client, prefs, DevicesPushContract(Endpoints.taper()), appVersion = "1.0",
    tokenSource = PushTokenSource { "fcm-token" })     // real app: drop this argument, the kit gets the platform FCM token
val ok = push.registerIfNeeded(userKey = "user-1")      // after sign-in and on every launch; calls the server only when token/user changed
push.unregister()                                       // BEFORE signing out (no permission afterwards)
```
<!-- /snippet -->

Ask for permission at the right moment: `PushPermission.requester = object : PushPermissionRequester { override fun request() { … } }` — `registerIfNeeded` calls it before the first registration
(Android: `AppKitPush.requestPermission(activity)`; iOS: implement it in Swift). The iOS token arrives later than the call, so call `registerIfNeeded` again when `PushTokens.token` changes.

Navigating when a notification is tapped:

<!-- snippet: push-navigation -->
```kotlin
// the platform calls this when a notification is tapped (Android: AppKitPush.handleIntent, iOS: AppDelegate); the app observes and navigates
PushNavigation.request(PushMessage.fromData(mapOf("type" to "activity", "uuid" to "abc")))
val target = PushNavigation.target.value        // trong Compose: val target by PushNavigation.target.collectAsState()
PushNavigation.consumed()                       // clear after navigating so a rotation does not navigate again
```
<!-- /snippet -->

Older example:
```kotlin
val push = PushManager(AppKit.client, AppKit.storage.prefs, DevicesPushContract(Endpoints.taper()), appVersion = "1.0")
push.registerIfNeeded(userKey = user.id)   // after sign-in and on every launch — calls the server only when token/user changed
push.unregister()                           // BEFORE signing out
// navigate when a notification is tapped:
val target by PushNavigation.target.collectAsState()
LaunchedEffect(target) { target?.let { navigate(it.type, it.id); PushNavigation.consumed() } }
```
A backend that takes one POST with the app name (no separate removal endpoint): replace `DevicesPushContract(Endpoints.taper())` with `PostPushContract(Endpoints.flat(), appKey = "my-app", appName = "My App")`.
Another backend: implement `PushContract` (2 functions: register, unregister).

## Android
1. `build.gradle`: the `com.google.gms.google-services` plugin and the app's `google-services.json` (Firebase console → add an Android app with the right `applicationId`).
2. `AndroidManifest.xml`:
```xml
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<service android:name="kmp.bootstrap.appkit.push.AppKitMessagingService" android:exported="false">
    <intent-filter><action android:name="com.google.firebase.MESSAGING_EVENT"/></intent-filter>
</service>
<!-- the main Activity should use launchMode="singleTask" so a tap calls onNewIntent instead of opening a second copy -->
```
3. `Application.onCreate`: `AppKitAndroid.init(this)` then
   `AppKitPush.configure(MainActivity::class.java, smallIcon = R.drawable.ic_stat, onMessage = { /* prefetch data */ })`.
4. `MainActivity`: `AppKitPush.handleIntent(intent)` in `onCreate` and `onNewIntent`; ask for permission with `AppKitPush.requestPermission(this)` at a sensible moment (Android 13+).

## iOS
Firebase Messaging for iOS is Swift-only, so Swift hands the token to Kotlin. Add to `AppDelegate.swift` (needs the iOS app's `GoogleService-Info.plist`, the *Push Notifications* capability and *Background Modes → Remote notifications*):
```swift
import FirebaseCore, FirebaseMessaging, UserNotifications
import Shared   // the Kotlin framework

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate, MessagingDelegate {
    func application(_ app: UIApplication, didFinishLaunchingWithOptions o: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        FirebaseApp.configure()
        Messaging.messaging().delegate = self
        UNUserNotificationCenter.current().delegate = self
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound]) { granted, _ in
            if granted { DispatchQueue.main.async { app.registerForRemoteNotifications() } }
        }
        Messaging.messaging().token { token, _ in if let token { PushTokens.shared.set(token: token) } } // fetch right away at launch
        return true
    }
    func application(_ app: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken d: Data) { Messaging.messaging().apnsToken = d }
    func messaging(_ m: Messaging, didReceiveRegistrationToken t: String?) { if let t { PushTokens.shared.set(token: t) } }

    // app in the foreground: still show the notification
    func userNotificationCenter(_ c: UNUserNotificationCenter, willPresent n: UNNotification, withCompletionHandler h: @escaping (UNNotificationPresentationOptions) -> Void) { h([.banner, .sound]) }

    // the user tapped a notification (also when it launched the app)
    func userNotificationCenter(_ c: UNUserNotificationCenter, didReceive r: UNNotificationResponse, withCompletionHandler h: @escaping () -> Void) {
        let u = r.notification.request.content.userInfo
        PushNavigation.shared.request(message: PushMessage.Companion.shared.fromData(data: [
            "type": u["type"] as? String, "id": u["id"] as? String, "uuid": u["uuid"] as? String]))
        h()
    }
}
```
Do not set the badge number in `willPresent` (every old notification being handled overwrites it); clear the badge in `applicationDidBecomeActive`.

## Verified / not verified
- **Verified (JVM tests, no device):** register once and stop, re-register when token/user changes, retry next time after a server refusal, a stable `deviceId` used for removal, both contracts (`DevicesPushContract`, `PostPushContract`), payload parsing.
- **In production** on Android and iOS in the Recam app (FCM data messages, notification taps, `quiet`).
