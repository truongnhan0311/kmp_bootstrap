# logging.md — one log and metrics standard for apps and servers

This standard applies to **every app using the kit** (Kotlin, `appkit-core`) and **that app's server** (Go or any other language). Goal:
app and server logs can be merged in one place (Loki/Grafana, `jq`, `grep`), filtered by the same keys, and metrics follow Prometheus conventions.

## 1. Log lines

One line = **one JSON object** (NDJSON), UTF-8, ending in `\n`. Keys in exactly this order:

| # | Key | Required | Value |
|---|---|---|---|
| 1 | `ts` | yes | UTC time, **always 3 millisecond digits**: `2026-12-04T03:00:00.120Z` |
| 2 | `level` | yes | `debug`, `info`, `warn`, `error` |
| 3 | `src` | yes | Source: `app` or `server` (required to tell the two apart) |
| 4 | `comp` | yes | Component, from a **fixed list per app** (e.g. `http, auth, mqtt, webrtc, ui`) |
| 5 | `msg` | yes | A **fixed English phrase** with no variables: `"session ended"`, not `"session s1 ended after 310s"` |
| 6 | shared fields | | Set once per process. App: `plat` (`android/ios/desktop`), `ver`, `mode`… Server: `role`, `node`, `ver` |
| 7 | event fields | | Variables of this event: `sid`, `dur_ms`, `status`… |
| 8 | `err` | | `"Type: message"` of the attached error, always last |

```json
{"ts":"2025-12-04T03:00:00.120Z","level":"info","src":"app","comp":"webrtc","msg":"session ended","plat":"android","ver":"0.4.0","mode":"viewer","sid":"s_7f3a","dur_s":310,"relay":true,"reason":"user_ended"}
{"ts":"2025-12-04T03:00:02.500Z","level":"warn","src":"server","comp":"http","msg":"request done","role":"api","node":"api-1","req_id":"8f2c1a","method":"POST","route":"/v1/sessions","status":503,"dur_ms":12,"uid":42}
```

**Key names:** `snake_case`, unit as a suffix (`dur_ms`, `size_bytes`, `dur_s`). The reserved keys `ts level src comp msg err`
cannot be overwritten by other fields (a field with that name is dropped). An event field with the same name as a shared field wins.
Duplicate keys in one list: the first one is kept.

**Values:** strings, integers, `true/false`, `null`. Whole floats print as integers (`1.0` → `1`); prefer integers (ms, kbps,
per-mille) so every language prints the same. Other types print as strings.

**String escaping:** only `"` → `\"`, `\` → `\\`, `\n \r \t \b \f`, other control characters → `\u00xx` (lowercase). Do not escape `< > &`,
accented letters or emoji (keep UTF-8). Note: Go's `encoding/json` escapes `<>&` by default, so the server writes its own encoder.

## 2. Masking secrets

1. By **key name** (case-insensitive): containing `password`/`passwd` → `"[redacted]"`; containing `token`, `secret`, `api_key`,
   `authorization` → keep the **last 20 characters** if the value is ≥ 40 long (`"[redacted…<20 chars>]"`), otherwise `"[redacted]"`;
   values starting with `Bearer ` keep the word `Bearer ` and mask the rest. `null` stays `null` (except passwords).
2. Every other string (including `msg`, `err`) goes through the free-text filter (`Redactor.redact`): `password=…`, `token=…`, `secret=…`,
   `api_key=…`, `Authorization: …`, `Bearer …`. The regular expressions are in `appkit-core/…/Log.kt` (`Redactor`); other implementations copy them exactly.
3. Uploaded logs (`LogExport`) also mask emails and the tail of IP addresses.
4. Never log user images, audio or file contents.

## 3. Test vectors

`docs/log-vectors.json`: each entry has an `event` (input) and a `line` (the exact expected output, **byte for byte**). Expected lines were produced by an
independent reference implementation. The kit checks them in `LogVectorsTest`; servers **copy this file** into their tests and check it the same way.
Changing the standard = change the vectors first, then both sides.

## 4. Log levels

| Level | When |
|---|---|
| `error` | Breaks what the user is doing and needs a code fix (cannot watch, file write failed) |
| `warn` | Broken but recovers / can retry (MQTT lost, a 5xx response, a slow relay) |
| `info` | Lifecycle milestones: sign-in, session start/end, mode change, quality change |
| `debug` | Debugging detail; release builds may turn it off (`AppLog.minLevel`) |

## 5. Metrics (Prometheus)

- Names: `<app>_<src>_<name>_<unit>`, `snake_case`, e.g. `recam_server_http_requests_total`, `recam_app_session_setup_seconds`.
  `src` is `server` (measured by the server) or `app` (computed by the server from app reports; apps are not scraped).
- Base units as a suffix: `_seconds`, `_bytes`, `_ratio`; counters always end in `_total`. No ms in metric names.
- Labels only take **few values** (platform, version, role, route template `/v1/cameras/{id}`, status code, result).
  **Never** use user, device, session or request ids as labels: those belong only in log lines.
- Logs pushed to Loki carry only the labels `{src, role, level}`; filter everything else inside the JSON.

## 6. Use it in an app (Kotlin)

```kotlin
AppLog.install(ConsoleSink(), RotatingFileSink(platformLogDir("my-app")))   // AppKit.start(...) already does this
AppLog.setContext("plat" to "android", "ver" to BuildConfig.VERSION)
AppLog.putContext("mode", "viewer")
AppLog.i("webrtc", "session ended", "sid" to sid, "dur_s" to 310)
AppLog.w("mqtt", "connect failed", "attempt" to 3, error = e)
```

Custom sinks written the old way (`write(level, tag, message, error)`) still work: they receive `msg k=v …` as text.
