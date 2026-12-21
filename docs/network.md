# appkit-network

API calls: the JWT is attached and the session refreshed for you, retries, backup hosts, classified errors, a GET cache. Needs `appkit-core` (pulled in automatically) and Ktor.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-network") }
```

## Startup

Paths are declared in **one place** (`Endpoints`); contracts and push never carry their own paths. Two different backends differ only in their `AuthContract`
(`PlainJsonContract`: flat JSON, errors are HTTP 4xx — e.g. Taper; `EnvelopeContract`: a `{code,message,data}` envelope) and `Endpoints`.
A third backend style: implement `AuthContract` (6 small functions).

<!-- snippet: network-setup -->
```kotlin
// ONE place declares the paths; changing API version or backend happens only here
val endpoints = Endpoints.taper("/api/v2", extra = mapOf("users" to "/api/v2/users"))
AppKit.start(AppKitConfig(
    name = "my-app", baseUrls = listOf("https://api.example.com"),     // several addresses = automatic failover
    contract = PlainJsonContract(endpoints),                           // EnvelopeContract(...) cho backend {code,message,data}
    engine = server,                                                   // drop this line in a real app
))
```
<!-- /snippet -->

## Sign in

Sign-in/sign-up/refresh do **not** attach a token or refresh (matched exactly against `Endpoints`, never guessed from path names). **Sign-out does attach Bearer**: servers usually require auth to revoke the session (Taper blocks the current access token).

<!-- snippet: network-login -->
```kotlin
val r = AppKit.client.raw("POST", AppKit.endpoints.login, buildJsonObject { put("email", "a@b.c"); put("password", "secret") }, auth = false)
check(AppKit.client.storeLogin(r))            // stores the token pair; every call now adds the JWT and refreshes it on expiry
```
<!-- /snippet -->

## Calling the API

The JWT is attached; when expired the session is refreshed and the request resent **exactly once**; 8 requests failing with 401 at once exchange the refresh token only once (refresh tokens are single use,
several exchanges look like theft to the server). Reads (GET) hitting a timeout/5xx/429 are retried; writes are **never** retried automatically (no duplicate writes).

<!-- snippet: network-calls -->
```kotlin
val me: User = AppKit.client.get("/api/v2/auth/me")                              // GET → object
val created: User = AppKit.client.post(AppKit.endpoints["users"], NewUser("Nhan")) // POST + body @Serializable
val missing: User? = AppKit.client.getOrNull("/api/v2/users/404")                // 404 → null instead of throwing
AppKit.client.sendNoContent("DELETE", "/api/v2/users/7")                          // no response body needed
```
<!-- /snippet -->

## Downloads and form uploads (with headers)

`getBytes` returns bytes only. When you need the file name / type from the headers (exports, downloads) use `download`; to send `multipart/form-data` (image upload) use `upload`. Both attach the JWT and,
when refused, refresh the session and resend **exactly once** (sharing the single-flight lock with `get/post`). HTTP error codes **do not throw** (like `raw`):
the server's error body is JSON, read the message with `errorMessageOf`. `FileResponse.filename` comes from the server, so **sanitize it before writing to disk**.

```kotlin
val file = AppKit.client.download("/api/activities/9/export/fit")        // FileResponse(status, bytes, contentType, contentDisposition)
if (file.status !in 200..299) error(AppKit.client.errorMessageOf(RawResponse(file.status, file.text(), file.requestId)))
val saveAs = file.filename                                                // "taper-2026-10-30-0700.fit" (not sanitized)

val r = AppKit.client.upload("POST", "/api/me/avatar", listOf(FormPart("avatar", bytes, "a.png", "image/png")))
```

## Handling errors

Every failure is one `ApiError` with a `kind`, a `status` (0 = no response), a `requestId` (paste it into the server logs) and a `message` (the server's message if any,
else a localized default). Every error leaves **exactly one log line**. `isRetryable` tells whether a retry makes sense.

<!-- snippet: network-errors -->
```kotlin
try {
    AppKit.client.get<User>("/api/v2/users/404")
} catch (e: ApiError) {
    when (e.kind) {
        ErrorKind.NotFound -> println("not found: ${e.message}")       // the server's message if any, else a localized default
        ErrorKind.Timeout, ErrorKind.Network -> println("network error, try again later")
        ErrorKind.Unauthorized -> println("sign in again")
        else -> println("error ${e.status}, log id: ${e.requestId}")
    }
}
```
<!-- /snippet -->

## GET cache

Enabled per call (off by default). Only successful GETs are cached. When expired and the network/server fails, the stale copy is returned (`staleIfError`).
Each user has a separate partition (`client.cache.scope = userId`); a successful write clears that resource's cache (`/api/items/9/archive` clears `/api/items`);
sign-out or session end wipes everything. To keep it across launches: `client.cache = ResponseCache(FileCacheStore(platformCacheDir("my-app")))`.

<!-- snippet: network-cache -->
```kotlin
val cached: User = AppKit.client.get("/api/v2/users/1", cache = CachePolicy(1.hours))   // no call for 1 hour; offline → cached copy
val fresh: User = AppKit.client.get("/api/v2/users/1", cache = CachePolicy(1.hours, refresh = true)) // bypass the cache this time
// a successful write (POST/PUT/PATCH/DELETE) clears that resource's cache; logout clears everything
```
<!-- /snippet -->

## Uploading logs when the server asks

`LogUploader` uploads a `LogExport` bundle (appkit-core) to a signed URL with `PUT`: no `Authorization`, the URL never logged
(the signature is secret; only the host is logged), `https` only (except `localhost`). Network errors / 5xx / 429 retry (`PUT` to the same URL creates no duplicate);
4xx (expired URL, bad signature) stops at once. An empty bundle is not uploaded and returns `no_logs`.

<!-- snippet: net-log-upload -->
```kotlin
// The server sends a request (via push/MQTT): signed upload_url, since_ms, max_bytes.
val bundle = LogExport.bundle(logText, LogExport.Options(sinceMillis = 0, maxBytes = 5 * 1024 * 1024))
val result = LogUploader(storage).upload(bundle, uploadUrl)          // PUT without a token; the URL never reaches the logs
val report = when (result) {
    is LogUploadResult.Done -> "ok ${result.sizeBytes} bytes sha256=${result.sha256}"   // include when reporting completion to the server
    is LogUploadResult.Failed -> "failed ${result.code}"                              // no_logs | upload_failed
}
```
<!-- /snippet -->

## Sign-in session

<!-- snippet: network-session -->
```kotlin
val sessionJob = appScope.launch { AppKit.client.sessionExpired.collect { /* navigate to the sign-in screen */ } }
AppKit.refreshSession()                      // refresh now, from anywhere; concurrent callers share one token refresh
AppKit.client.logout()                       // revoke on the server (if possible), clear local tokens and cache
```
<!-- /snippet -->
