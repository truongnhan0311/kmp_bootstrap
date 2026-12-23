# appkit-core

What **every app needs**, with no networking. Depends only on coroutines, serialization, datetime, okio, cryptography.

```kotlin
// build.gradle.kts
commonMain.dependencies { implementation("kmp.bootstrap:appkit-core") }
```

Android: call `AppKitAndroid.init(context)` once in `Application.onCreate` (needed for storage, logs, cache).

## Language — user-facing text in the user's language

Selection order: set by the app (`Language.current`) → system language → English. en, vi, zh, es are built in for every text the kit produces (network errors,
format errors…). **Only user-facing text** goes through `Language`; log lines and developer messages are always English.

<!-- snippet: core-language -->
```kotlin
Language.current = "vi"                              // set by the app; without it the system language is used, else "en"
val vi = Language.text(Msg.NetworkUnreachable)       // the Vietnamese text: "Không kết nối được máy chủ. …"
Language.register("fr", mapOf(Msg.Timeout to "Délai dépassé"))   // add a language / override one message
Language.current = "fr"
val fr = Language.text(Msg.Timeout)                  // "Délai dépassé"
val fallback = Language.text(Msg.NotFound)           // fr lacks this message → English
```
<!-- /snippet -->

## AppStorage — local storage

`prefs` for plain preferences (SharedPreferences / NSUserDefaults / file). `secrets` and `tokens` for secrets, in the device's encrypted store
(Android Keystore, iOS Keychain; desktop is only a 0600 file, **not encrypted**). Every `name` is a separate partition.

<!-- snippet: core-storage -->
```kotlin
val storage = AppStorage("my-app")                   // Android: call AppKitAndroid.init(context) once before
storage.prefs.putBool("dark", true)                  // plain preferences (theme, language…)
storage.prefs.putInt("launches", 3)
storage.prefs.putJson("settings", UiSettings.serializer(), UiSettings("dark", 14))
val settings = storage.prefs.getJson("settings", UiSettings.serializer())   // null if missing or the stored data is corrupt
storage.tokens.save(access = "jwt", refresh = "refresh")                  // tokens live in the device's encrypted store (Keystore/Keychain)
```
<!-- /snippet -->

## AppCrypto — encryption and decryption

AES-256-GCM (authenticated: changing one byte makes decryption fail instead of returning garbage). Password keys via PBKDF2-SHA256 with 210,000 iterations, random salt and IV
every time. Uses the cryptography-kotlin library; no hand-written algorithms. To keep secrets **locally**, use `AppStorage.secrets`, not this.

<!-- snippet: core-crypto -->
```kotlin
val box = AppCrypto.encryptText("secret content", password = "password")    // base64 string, safe to store/send
val text = AppCrypto.decryptText(box, password = "password")                  // wrong password or tampered → throws CryptoError
val key = AppCrypto.generateKey()                                            // or use a raw 32-byte key
val bytes = AppCrypto.decrypt(AppCrypto.encrypt("abc".encodeToByteArray(), key), key)
```
<!-- /snippet -->

**Signing and verifying with a shared key (HMAC-SHA256)**, `Hex` (lowercase, like the server), constant-time comparison, and random strings drawn **uniformly** from an alphabet (no `byte % n` bias):

<!-- snippet: core-hmac -->
```kotlin
val sig = Hex.encode(AppCrypto.hmacSha256("shared key".encodeToByteArray(), "GET\n/v1/me".encodeToByteArray()))   // lowercase hex like the Go server
val ok = AppCrypto.constantTimeEquals(Hex.decode(sig), AppCrypto.hmacSha256("shared key".encodeToByteArray(), "GET\n/v1/me".encodeToByteArray()))
val code = AppCrypto.randomString(8, "ABCDEFGHJKLMNPQRSTUVWXYZ23456789")     // readable code, no 0/O/1/I
```
<!-- /snippet -->

## QrCode — QR code generation

Pure Kotlin, per ISO/IEC 18004: byte mode (UTF-8), error correction `Low/Medium/Quartile/High`, versions 1–40, automatic mask.
Every version × level is checked by decoding again with ZXing; format bits are compared with the standard's table.

<!-- snippet: core-qr -->
```kotlin
val qr = QrCode.encode("https://app.example.com/i/7FhQ2kLm")   // smallest version that fits; spare room raises error correction
val dark = qr[0, 0]                                             // qr.size × qr.size matrix, true = dark module (no border)
val svg = qr.toSvg(border = 4)                                  // write to a file, send to the web… (in Compose: appkit-ui QrImage)
```
<!-- /snippet -->

`QrCode.encodeBytes(bytes, ecc, boostEcc, minVersion, mask)` for binary data or a fixed size; more than 2953 bytes (level Low) throws `IllegalArgumentException`.

## LogExport and Gzip — collecting logs to upload on request

`LogExport.bundle` reads the `RotatingFileSink` files, filters by level and time, sorts by time, also masks emails and IPs
(IPv4 keeps /24, IPv6 keeps /48; passwords/tokens were already masked by `Redactor` when written), outputs NDJSON in the [logging.md](logging.md) line format, gzips it and computes SHA-256.
Past `maxBytes` the **oldest** lines are dropped and the newest kept. Upload with `LogUploader` from `appkit-network`.

`Gzip.compress` is pure-Kotlin gzip (fixed-Huffman DEFLATE + LZ77), identical on every platform, compressing logs about 4–10×;
checked with Java's `GZIPInputStream` for every match length 3–258 and every distance group.

<!-- snippet: core-log-export -->
```kotlin
// logText = RotatingFileSink.readAll(); since/maxBytes come from the server request
val bundle = LogExport.bundle(logText, LogExport.Options(minLevel = LogLevel.Info, sinceMillis = since, maxBytes = 5 * 1024 * 1024))
// bundle.gzip: compressed NDJSON with emails / IPs masked (keeps /24); bundle.sha256, bundle.lines, bundle.truncated (old lines dropped if too big)
val small = Gzip.compress("any data at all".encodeToByteArray())          // standard gzip, gunzip on the server
```
<!-- /snippet -->

## TtlCache — an expiring cache for anything

No HTTP involved. `getOrLoad` is safe with concurrent callers: one key runs **one** load. Load errors are not cached;
with `staleIfError = true` an expired value is returned instead of throwing. When full, the least recently used entry goes. (HTTP cache: see [network.md](network.md#get-cache).)

<!-- snippet: core-ttlcache -->
```kotlin
val profiles = TtlCache<String, String>(ttl = 1.hours)
var loads = 0
val a = profiles.getOrLoad("user-1") { loads++; "Ann" }      // runs the loader
val b = profiles.getOrLoad("user-1") { loads++; "not run" }    // still fresh → not called again
profiles.remove("user-1")                                     // remove by hand; clear() removes all
```
<!-- /snippet -->

## AppLog — standard JSON logs, rotating, secrets masked

Every line in the file is ONE JSON object in the kit's shared format (**[logging.md](logging.md)**: keys `ts level src comp msg`,
shared fields, event fields, `err`). The app's Go server writes the same format, so both sides' logs merge and filter together.
Files rotate by size and are deleted by age (15 days by default). Passwords are fully masked; tokens/keys keep their last 20 characters for lookup
(values shorter than 40 characters are fully masked). Writes go through a queue and never block the caller. `msg` is always a fixed English phrase.

<!-- snippet: core-log -->
```kotlin
val file = RotatingFileSink(platformLogDir("my-app"), maxBytes = 1_000_000, keepFiles = 5)   // rotating, keeps 15 days
AppLog.install(ConsoleSink(), file)
AppLog.setContext("plat" to "android", "ver" to "1.2.0")       // fields shared by every line (once at startup)
AppLog.putContext("mode", "viewer")                            // change one shared field when app state changes
AppLog.i("auth", "signed in", "uid" to 42)                     // FIXED English message, variables go into fields
AppLog.w("sync", "slow response", "dur_ms" to 5200)
// file: {"ts":"…Z","level":"info","src":"app","comp":"auth","msg":"signed in","plat":"android","ver":"1.2.0","mode":"viewer","uid":42}
val safe = Redactor.redact("password=hunter2 token=eyJhbGciOiJIUzI1NiJ9.payload.SIGNATURE12345")
// → password=[redacted] token=[redacted…yload.SIGNATURE12345]   (passwords fully hidden, tokens keep the last 20 chars for lookup)
```
<!-- /snippet -->

## EventBatcher — batching events for upload

Metrics, product events: `add` only queues (thread-safe everywhere, iOS included), `flush` sends batches of ≤ `maxBatch`. A failed send (returns `false` or throws)
keeps the batch for later; a full queue (`maxQueued`) drops the **oldest** event and counts `dropped`. Two flushes never overlap;
events added during a send are not lost. The queue is in memory only: to survive an app kill, `drain()` and store it yourself.

<!-- snippet: core-event-batcher -->
```kotlin
val events = EventBatcher<String>(maxBatch = 50, maxQueued = 500) { batch ->
    if (!online) return@EventBatcher false        // false (or a throw) = keep the batch, retry later
    server += batch; true                          // real app: POST the batch, true on 2xx
}
events.add("app_open"); events.add("view_start")   // non-blocking, call from anywhere
events.flush()                                     // offline: 2 events still pending
online = true
events.flush()                                     // sends [app_open, view_start]
// App: val job = events.start(scope, 60.seconds)  // sends every 60 s and as soon as a batch is full; call flush() when backgrounded
```
<!-- /snippet -->

## AppTimers — in-process timers

Run while the app **is open**. For something that must fire with the app closed (reminders) use [appkit-reminder](reminder.md). `every` never overlaps
(the next run starts only after the previous one ends); errors inside are only logged and the timer keeps running.

<!-- snippet: core-timers -->
```kotlin
val timers = AppTimers()
timers.after(50.milliseconds) { seen += "once" }                             // runs once after 50 ms
val poll = timers.every(40.milliseconds, immediately = true) { seen += "tick" } // repeats, never overlapping
val search = Debouncer(timers.scope, 60.milliseconds)
search.submit { seen += "a" }; search.submit { seen += "ab" }                // only the last one runs, after 60 ms of quiet
kotlinx.coroutines.delay(200)
poll.cancel(); timers.cancelAll()
```
<!-- /snippet -->
