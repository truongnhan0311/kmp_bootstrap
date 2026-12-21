# appkit-platform — operating system services

Things **only the OS can do**, behind ONE interface for every platform, so screens never know what they run on. Needs only `appkit-core`.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-platform") }
```

| Function | What it does |
|---|---|
| `openUrl(url)` | opens the browser / the app handling the link |
| `copyToClipboard(text)` | copies to the clipboard |
| `shareText(text)` | the OS share sheet; `false` if it cannot open |
| `shareFile(filename, bytes, mimeType)` | hands a file out of the app (Android: share via FileProvider; iOS: share sheet; desktop: Downloads folder). `false` when it cannot |
| `pickImage()` | image picker → `PickedImage(bytes, filename, contentType)`; `null` if the user cancels |
| `timezoneId()` | IANA time zone ("Asia/Ho_Chi_Minh") to split days in the user's zone |

Two helpers that are safer than calling directly: **`openLink`** opens only http/https/mailto/tel (odd strings such as `javascript:`, `file:` are refused), **`shareOrCopy`** falls back to copying when the OS has no share sheet (desktop).

## In a screen

<!-- snippet: platform-screen -->
```kotlin
// The screen only knows the interface — Android, iOS, desktop or a fake behave the same.
suspend fun shareAndAvatar(platform: PlatformServices, shareUrl: String): String? {
    platform.shareOrCopy("Check out my workout: $shareUrl")     // share sheet; copies when sharing is unavailable
    platform.openLink("https://example.com/help")               // only http/https/mailto/tel — anything else is refused
    val image = platform.pickImage() ?: return null            // null if the user cancels
    return "${image.filename} (${image.bytes.size} byte, ${image.contentType})"     // upload image.bytes as multipart
}
```
<!-- /snippet -->

## Real and fake

<!-- snippet: platform-real -->
```kotlin
val platform = platformServices()          // Android: call AppKitAndroid.init(context) and AppKitPlatform.attach(this) in MainActivity first
val zone = platform.timezoneId()           // "Asia/Ho_Chi_Minh" — split days in the user's time zone
```
<!-- /snippet -->

`FakePlatformServices` records every call (`openedUrls`, `copied`, `shared`) and returns what you set (`nextImage`, `timezone`, `shareWorks`) — for tests and screen previews, never touching the OS.

<!-- snippet: platform-fake -->
```kotlin
val fake = FakePlatformServices(timezone = "Asia/Ho_Chi_Minh", shareWorks = false)   // in tests: records calls, never touches the OS
fake.nextImage = kmp.bootstrap.appkit.platform.PickedImage(byteArrayOf(1, 2, 3), "avatar.png", "image/png")
val result = shareAndAvatar(fake, "https://app.example.com/s/abc")
```
<!-- /snippet -->

## Locking the app with face / fingerprint / device passcode

`AppLock` (uses `deviceAuth()`): the user turns it on once; afterwards every launch, or returning after 5 minutes in the background, must be unlocked with
Face ID / Touch ID / fingerprint / face unlock, else the device passcode. Unlocking happens **on the device**, no server call; the saved session stays as it is.

<!-- snippet: platform-applock -->
```kotlin
val lock = AppLock(auth, prefs)                              // trong app: AppLock(deviceAuth(), storage.prefs)
if (auth.available() != DeviceAuthKind.None) lock.enable()   // the "Unlock with Face ID" switch; asks to authenticate once
val screen = when (lock.state.value) {
    AppLock.State.Off, AppLock.State.Unlocked -> "app"
    AppLock.State.Locked -> "unlock"                         // a button calls lock.unlock()
    AppLock.State.NeedsPassword -> "login"                   // after signing in: lock.passwordLoginSucceeded()
}
lock.onBackground()                                          // app lifecycle (ON_STOP / sceneDidEnterBackground)
lock.onForeground()                                          // after 5 minutes it becomes Locked
```
<!-- /snippet -->

| State | Screen |
|---|---|
| `Off`, `Unlocked` | app content |
| `Locked` | an "Unlock" screen (button calls `unlock()`; cancelling stays locked) |
| `NeedsPassword` | password sign-in: the device has no screen lock anymore, or too many failures (`LockedOut`); afterwards `passwordLoginSucceeded()` |

Sign-out calls `signedOut()` (turns the lock off). Turning the lock on requires one successful authentication. `DeviceAuth.authenticate` can be used alone to confirm sensitive actions.

- **Android:** `MainActivity` must be a `FragmentActivity` (e.g. `AppCompatActivity`) that called `AppKitPlatform.attach(this)`. Uses `BiometricPrompt` with `BIOMETRIC_WEAK | DEVICE_CREDENTIAL`.
- **iOS:** add `NSFaceIDUsageDescription` to `Info.plist` (e.g. "Unlock the app with Face ID"); without it the app is killed when Face ID is used. Uses `LAPolicyDeviceOwnerAuthentication`.
- **Desktop:** always `NotAvailable` → `NeedsPassword`.
- **Limit:** this is a UI gate; tokens stay in Keystore/Keychain as before, not bound to a biometric key. **The Android/iOS parts have not run on real devices.**

## Signing in with face / fingerprint / device passcode (server-verified)

Unlike `AppLock` (unlock on the device only), `DeviceKeyLogin` **signs in** with the server, passkey style. The device holds an ECDSA P-256 private key in
the security chip (Android Keystore, iOS Secure Enclave) that signs only after the OS prompt; the server keeps the public key, sends a
short-lived single-use challenge, checks the signature and returns a new session. No password is stored on the device.

<!-- snippet: platform-devicekey -->
```kotlin
val login = DeviceKeyLogin(store, backend, prefs, deviceId = { "install-1" })   // in an app: deviceKeyStore(), storage.prefs, install id
if (login.available()) login.enable(userId, "Ann's iPhone", "ios")              // switch on the Account screen (signed in)
val who = login.lastUser                                                        // sign-in screen: if set, show "Sign in with Face ID"
val screen = when (val r = login.login(who ?: userId, reason = "Sign in to the app")) {
    is DeviceKeyLogin.Outcome.Success -> "home"                                 // store r.session as after /auth/login
    DeviceKeyLogin.Outcome.Cancelled -> "login"                                 // stay; the user can tap again
    DeviceKeyLogin.Outcome.Disabled, DeviceKeyLogin.Outcome.LockedOut,
    DeviceKeyLogin.Outcome.Unavailable -> "password"                            // fall back to password; Disabled: say "turn it on again in Account"
    is DeviceKeyLogin.Outcome.Error -> "retry"                                  // network error
}
```
<!-- /snippet -->

The server side is a `DeviceKeyBackend` written with the app's HTTP client. Example with the Recam API (`PROTOCOL.md` 3.5):

<!-- snippet: platform-devicekey-backend -->
```kotlin
// Server side (Recam PROTOCOL.md 3.5), written with the app's HTTP client. 401 device_key_not_registered → throw DeviceKeyNotRegistered.
class RecamDeviceKeys(private val http: Map<String, (Map<String, String>) -> Map<String, String>>) : DeviceKeyBackend<String> {
    override suspend fun register(deviceId: String, publicKey: String, name: String, platform: String) {
        http.getValue("POST /v1/auth/device-keys")(mapOf("device_id" to deviceId, "public_key" to publicKey, "name" to name, "platform" to platform))
    }
    override suspend fun challenge(userId: String, deviceId: String) =
        http.getValue("POST /v1/auth/device-challenge")(mapOf("user_id" to userId, "device_id" to deviceId)).getValue("challenge")
    override suspend fun login(challenge: String, signature: String) =
        http.getValue("POST /v1/auth/device-login")(mapOf("challenge" to challenge, "signature" to signature)).getValue("refresh_token")
    override suspend fun unregister(deviceId: String) { http.getValue("DELETE /v1/auth/device-keys/{id}")(mapOf("device_id" to deviceId)) }
}
```
<!-- /snippet -->

| Outcome | Meaning | Screen |
|---|---|---|
| `Success(session)` | The server returned a session | store it as after a password sign-in |
| `Cancelled` | The user cancelled | stay on sign-in |
| `Disabled` | Revoked on the server, or a face/fingerprint change invalidated the key. The kit already removed the key | password, suggest turning it on again |
| `LockedOut` | Too many failures | password |
| `Unavailable` | Not supported, or not turned on | password |
| `Error(cause)` | Network / server error, the feature stays on | retry |

Format (test vectors shared with the Recam server, `DeviceKeyVectorTest`): public key base64 SPKI DER (Android) or a 65-byte point
(iOS); signature base64 ECDSA SHA-256 DER over the challenge string in UTF-8. One key per account (`alias(userId)`).
`allowPasscode = true` (default) accepts the device passcode; the key then stays valid when faces/fingerprints are added on iOS.

- **Android:** as for `AppLock` (`FragmentActivity`, `AppKitPlatform.attach(this)`). The key uses `setUserAuthenticationRequired` + `setInvalidatedByBiometricEnrollment`,
  signing inside a `BiometricPrompt` with a `CryptoObject`. Device passcode only from Android 11 (API 30); older versions use strong biometrics only.
- **iOS:** add `NSFaceIDUsageDescription` to `Info.plist`, copy the Swift class below into the app and set it at startup:
  `IosDeviceKeys.shared.store = SecureEnclaveDeviceKeyStore()` (Security/LocalAuthentication are shorter and safer from Swift than through cinterop).
  The Simulator has no Secure Enclave: `createKey` returns `nil` → `enable` returns `false`.
- **Desktop:** `deviceKeyStore()` returns `null` → `Unavailable`.

```swift
import LocalAuthentication
import Security
import ComposeApp   // the app's Kotlin framework name

/// Sign-in key in the Secure Enclave (ECDSA P-256). allowPasscode: .userPresence (Face ID / Touch ID or passcode);
/// otherwise .biometryCurrentSet (changing Face ID invalidates the key).
final class SecureEnclaveDeviceKeyStore: NSObject, DeviceKeyStore {
    private func tag(_ alias: String) -> Data { Data(alias.utf8) }

    func isAvailable(allowPasscode: Bool) -> Bool {
        LAContext().canEvaluatePolicy(allowPasscode ? .deviceOwnerAuthentication : .deviceOwnerAuthenticationWithBiometrics, error: nil)
    }

    func hasKey(alias: String) -> Bool {
        let q: [String: Any] = [kSecClass as String: kSecClassKey, kSecAttrApplicationTag as String: tag(alias),
                                kSecUseAuthenticationUI as String: kSecUseAuthenticationUISkip]
        let s = SecItemCopyMatching(q as CFDictionary, nil)
        return s == errSecSuccess || s == errSecInteractionNotAllowed
    }

    func createKey(alias: String, allowPasscode: Bool) -> String? {
        deleteKey(alias: alias)
        var error: Unmanaged<CFError>?
        guard let access = SecAccessControlCreateWithFlags(kCFAllocatorDefault, kSecAttrAccessibleWhenPasscodeSetThisDeviceOnly,
                allowPasscode ? [.privateKeyUsage, .userPresence] : [.privateKeyUsage, .biometryCurrentSet], &error) else { return nil }
        let attributes: [String: Any] = [
            kSecAttrKeyType as String: kSecAttrKeyTypeECSECPrimeRandom,
            kSecAttrKeySizeInBits as String: 256,
            kSecAttrTokenID as String: kSecAttrTokenIDSecureEnclave,
            kSecPrivateKeyAttrs as String: [kSecAttrIsPermanent as String: true,
                                            kSecAttrApplicationTag as String: tag(alias),
                                            kSecAttrAccessControl as String: access] as [String: Any],
        ]
        guard let key = SecKeyCreateRandomKey(attributes as CFDictionary, &error), let pub = SecKeyCopyPublicKey(key),
              let raw = SecKeyCopyExternalRepresentation(pub, &error) as Data? else { return nil }
        return raw.base64EncodedString()   // 65-byte point; the server accepts this form too
    }

    func sign(alias: String, message: String, reason: String, allowPasscode: Bool, callback: @escaping (String?, String?) -> Void) {
        DispatchQueue.global(qos: .userInitiated).async {   // SecKeyCreateSignature waits for the user: not on main
            let context = LAContext()
            context.localizedReason = reason
            let q: [String: Any] = [kSecClass as String: kSecClassKey, kSecAttrApplicationTag as String: self.tag(alias),
                                    kSecAttrKeyType as String: kSecAttrKeyTypeECSECPrimeRandom, kSecReturnRef as String: true,
                                    kSecUseAuthenticationContext as String: context]
            var item: CFTypeRef?
            let status = SecItemCopyMatching(q as CFDictionary, &item)
            guard status == errSecSuccess, let found = item else {
                DispatchQueue.main.async { callback(nil, status == errSecItemNotFound ? "invalidated" : "failed") }
                return
            }
            var error: Unmanaged<CFError>?
            let sig = SecKeyCreateSignature(found as! SecKey, .ecdsaSignatureMessageX962SHA256, Data(message.utf8) as CFData, &error) as Data?
            let code = error.map { ($0.takeRetainedValue() as Error as NSError).code } ?? 0
            DispatchQueue.main.async {
                if let sig = sig { callback(sig.base64EncodedString(), nil); return }
                switch code {
                case LAError.userCancel.rawValue, LAError.appCancel.rawValue, LAError.systemCancel.rawValue,
                     LAError.userFallback.rawValue, Int(errSecUserCanceled): callback(nil, "cancelled")
                case LAError.biometryLockout.rawValue: callback(nil, "locked_out")
                case LAError.biometryNotEnrolled.rawValue, Int(errSecAuthFailed): callback(nil, "invalidated")
                default: callback(nil, "failed")
                }
            }
        }
    }

    func deleteKey(alias: String) {
        SecItemDelete([kSecClass as String: kSecClassKey, kSecAttrApplicationTag as String: tag(alias)] as CFDictionary)
    }
}
```

**Verified (JVM):** the `DeviceKeyLogin` flow (enable, sign in, cancel, invalidated key, server revocation, network errors, several accounts), test vectors
with the Recam server, the JCA signature format. **Not verified:** compiling and running Android Keystore and the Swift Secure Enclave class on real devices.

## Platform wiring

- **Android:** in `MainActivity.onCreate` (before `setContent`): `AppKitAndroid.init(applicationContext); AppKitPlatform.attach(this)` — Android requires the image picker to be registered before the Activity starts.
- **iOS:** nothing extra; share sheets and pickers are presented from the top view controller.
- **Android, `shareFile`:** declare a FileProvider in the manifest (default authority `<applicationId>.files`, change it with `AppKitPlatform.fileAuthority`):
  `<provider android:name="androidx.core.content.FileProvider" android:authorities="${applicationId}.files" android:exported="false" android:grantUriPermissions="true"><meta-data android:name="android.support.FILE_PROVIDER_PATHS" android:resource="@xml/file_paths"/></provider>`
  with a `file_paths.xml` containing `<cache-path name="exports" path="exports/"/>`.
- **Desktop:** `shareText` returns `false` (no common share sheet), so `shareOrCopy` copies; `pickImage` opens a file dialog.

**Verified (JVM):** `openLink` blocks odd schemes, `shareOrCopy`, the fake, the real desktop time zone. **Not verified** (needs devices): Android (Intent, ClipboardManager, GetContent), iOS (UIActivityViewController, UIImagePickerController, UIPasteboard), the desktop file dialog.
