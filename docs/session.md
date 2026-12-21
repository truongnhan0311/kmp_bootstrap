# User session and settings

## Session — "checking / signed out / signed in"

`Session<U>` (in `appkit-network`) holds the **state** for screens to observe; all token work is already done by `AuthedClient`. `U` is the app's user type.
When the session really ends (dead refresh token) anywhere in the app → it returns to `SignedOut` by itself. Opening the app **offline** with an existing session → the app opens with the user saved last time
(needs `userSerializer` + `prefs`) instead of wrongly showing sign-in. Opening the app and getting 401 → tokens cleared, back to sign-in.

<!-- snippet: session-setup -->
```kotlin
val session = Session(client, loadUser = { client.get<UserProfile>("/api/v2/auth/me") },
    userSerializer = UserProfile.serializer(), prefs = prefs)        // serializer + prefs: opening the app offline still signs in with the stored user
session.onSignedIn = { user -> AppLog.i("session", "signed in as ${user.email}") }   // sync settings, register for push…
session.restore()                                                // on app start: Loading → SignedOut or SignedIn(user)
// trong Compose:  val state by session.state.collectAsState()
//   Loading → splash · SignedOut → sign-in screen · SignedIn(user) → app
```
<!-- /snippet -->

### Sign in

`signIn` returns `false` (no throw) when the response has no tokens — wrong password, locked account… — so the sign-in screen can show the error.

<!-- snippet: session-login -->
```kotlin
val response = client.raw("POST", Endpoints.taper().login, buildJsonObject { put("email", "nhan@example.com"); put("password", "secret") }, auth = false)
val ok = session.signIn(response)                                // stores tokens then loads the user; false on a wrong password (no throw)
if (!ok) println(client.errorMessageOf(response))                // user-facing error: the server's message or a localized default
```
<!-- /snippet -->

### Sign out

`beforeLogout` runs **while the token is still valid** (unregister push, clear local data); errors in it are only logged and never block sign-out. Then the session is revoked on the server
and tokens, cache and the saved user are cleared.

<!-- snippet: session-logout -->
```kotlin
session.signOut(beforeLogout = { /* cleanup that needs the token: push.unregister() … */ })   // errors during cleanup never block sign-out
```
<!-- /snippet -->

## Forgotten password

Two steps, sent without a token: ask for an emailed code (`Endpoints.passwordForgot`), then set a new password with the code (`Endpoints.passwordReset`).
Default bodies are `{email}` and `{email, code, password}`; for other field names override `passwordForgotBody`/`passwordResetBody` in the contract.
A well-behaved server answers 2xx in step 1 even when the email has no account, limits code attempts, and revokes all old sessions when the password changes.
Ready-made screen: `PasswordResetPage` (appkit-ui); its logic is `PasswordResetFlow`, testable without UI.
`AppField` password fields have a Show/Hide button, and password/email fields neither auto-capitalize nor autocorrect.

<!-- snippet: password-reset -->
```kotlin
val endpoints = Endpoints.taper().copy(passwordForgot = "/api/v2/auth/password/forgot", passwordReset = "/api/v2/auth/password/reset")
val client = AuthedClient("https://api.example.com", MemoryTokenStore(), PlainJsonContract(endpoints), "my-app", server)
// Step 1: always 2xx (the server never reveals whether the email has an account): just say "if an account exists, a code was sent".
val sent = client.requestPasswordReset("nhan@example.com")
// Step 2: emailed code + new password. If the response has tokens the kit stores them (straight into the app), else back to sign-in.
val reset = client.resetPassword("nhan@example.com", "123456", "new-password-1")
if (reset.status !in 200..299) println(client.errorMessageOf(reset))   // "wrong or expired code"… the server's message
// Ready-made screen (appkit-ui, en/vi/zh/es):
//   PasswordResetPage(sendCode = { e -> client.requestPasswordReset(e).let { if (it.status in 200..299) null else client.errorMessageOf(it) } },
//       reset = { e, c, p -> client.resetPassword(e, c, p).let { if (it.status in 200..299) null else client.errorMessageOf(it) } },
//       onDone = { … back to sign-in … }, onBack = { … })
```
<!-- /snippet -->

## AppSettings — remembered theme and language

`AppSettings` (in `appkit-core`) remembers light/dark/system theme and the language across launches, and sets `Language.current` as soon as it is created.
Rule: **"the user's latest choice wins"**: a choice made on the device but not yet pushed to the account is **not overwritten by the account** at the next sign-in
(a real Taper bug: choosing English kept switching back to Vietnamese).

<!-- snippet: settings-persist -->
```kotlin
val settings = AppSettings(MemoryKeyValueStore())     // real app: AppSettings(AppKit.storage.prefs)
settings.setTheme(ThemeMode.Dark)                      // saves and emits to the UI (settings.theme is a StateFlow<ThemeMode>)
settings.setLanguage("vi")                             // saves and changes Language.current; "" = follow the device
// after sign-in: account values win over the device, EXCEPT fields changed on the device and not yet pushed (the latest user choice wins)
val deviceWins = settings.applyAccount(theme = "light", language = "en")
if (deviceWins.isNotEmpty()) settings.markSynced()     // … after the app pushed the device choices to the account
```
<!-- /snippet -->

In the UI: `AppTheme(light, dark, settings = settings) { … }` — call `settings.setTheme(…)` from anywhere and the UI updates at once.

<!-- snippet: ui-theme-settings -->
```kotlin
@Composable
fun ThemedApp(light: AppColors, dark: AppColors, settings: kmp.bootstrap.appkit.AppSettings) {
    AppTheme(light = light, dark = dark, settings = settings) {      // settings.setTheme(ThemeMode.Dark) from anywhere → UI updates at once and it is remembered
        Page { Segmented(listOf(ThemeMode.System to "System", ThemeMode.Light to "Light", ThemeMode.Dark to "Dark"), settings.theme.value, { settings.setTheme(it) }) }
    }
}
```
<!-- /snippet -->

### Avatars from the network

`AsyncAvatar` shows initials while loading and when loading fails; decoded images are cached by URL (`ImageCache`, at most 100 images, 1 hour). `fetch` is how bytes are loaded — with `appkit-network` it is `{ client.getBytes(it) }` (adds the JWT).

<!-- snippet: ui-avatar -->
```kotlin
@Composable
fun ProfileHeader(fetch: suspend (String) -> ByteArray?, name: String, avatarUrl: String?) {
    // fetch is HOW bytes are loaded; with appkit-network: ProfileHeader({ client.getBytes(it) }, …) — adds the JWT, refreshes the session
    AsyncAvatar(name, avatarUrl, fetch = fetch, size = 56)      // initials while loading/on error; decoded images are cached by URL
}
```
<!-- /snippet -->

**Verified (JVM):** the session lifecycle (no session, restore, 401, offline with/without a saved user, failed sign-in, cleanup before sign-out, failing cleanup, session ended elsewhere),
`AppSettings` (remembered across restarts, empty = follow the device, account vs device, garbage data), `getBytes`. **Not verified:** the real `AsyncAvatar`/`decodeImage` on devices.
