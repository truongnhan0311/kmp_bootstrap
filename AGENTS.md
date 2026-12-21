# AGENTS.md — guide for agents (and people) using or changing kmp_bootstrap

`kmp_bootstrap` is an **internal SDK** for Kotlin Multiplatform apps (Android + iOS): independent modules, take only what you need. This file is enough to use it; no need to ask.

## Pull and verify in one command

```sh
git clone https://github.com/truongnhan0311/kmp_bootstrap && cd kmp_bootstrap
./gradlew -PdesktopOnly=true desktopTest      # needs JDK 17+; NO Android SDK/Xcode/accounts needed
node --test tools/*.test.mjs                  # tool tests, incl. "every public UI name is documented" (Node 18+)
node tools/sync-snippets.mjs --check          # docs match the compiled examples
```
The first run downloads libraries from Maven Central and takes a few minutes. On `429 Too Many Requests`: wait and run again.
`:appkit-ui` and `:appkit-hig` need Google Maven for runtime tests (`androidx.collection` is missing from Maven Central). With access to `dl.google.com` run
`./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-ui:desktopTest :appkit-hig:desktopTest` (also writes screenshots to `build/screenshots/`);
without it, only `compileTestKotlinDesktop` works for those two modules.

## Use it in an app

1. App `settings.gradle.kts`: `includeBuild("../kmp_bootstrap")` (or a git submodule), or the binary release (see `docs/new-app.md`).
2. Declare the modules you need: `implementation("kmp.bootstrap:appkit-network")` (table below). Nothing else is pulled in.
3. Android: `AppKitAndroid.init(context)` once in `Application.onCreate`.
4. Read `docs/<module>.md` — every section has a runnable example — and the step-by-step [tutorials](docs/tutorials/README.md). **Copy the examples, do not reinvent them.**

| Need | Module | Docs |
|---|---|---|
| languages, logging, storage, crypto, cache, timers, QR codes, batched event upload (`EventBatcher`) | `appkit-core` | `docs/core.md` |
| **JSON log format + Prometheus metrics shared by app and server** | `appkit-core` (`AppLog`, `LogLine`) | `docs/logging.md`, `docs/log-vectors.json` |
| API calls (JWT, session refresh, errors, GET cache), log upload to a signed URL | `appkit-network` | `docs/network.md` |
| FCM push notifications | `appkit-push` | `docs/push.md` |
| local reminders | `appkit-reminder` | `docs/reminder.md` |
| open links, copy, share, pick images, time zone, app lock, Face ID login | `appkit-platform` | `docs/platform.md` |
| IoT devices: request signing, MQTT password, message envelope, pairing codes, data points | `appkit-iot` | `docs/iot.md` |
| auto-reconnecting MQTT (WebSocket/TCP), Last Will, QoS 1 | `appkit-mqtt` | `docs/mqtt.md` |
| WebRTC call setup (ICE/TURN, SDP, offer/answer, ICE restart, stats) | `appkit-webrtc` | `docs/webrtc.md` |
| navigation, deep links | `appkit-core` + `appkit-ui` | `docs/navigation.md` |
| sign-in session, remembered theme/language | `appkit-network` + `appkit-core` | `docs/session.md` |
| **create a new app** | `tools/new-app.mjs` | `docs/new-app.md` |
| shadcn-style components (buttons, forms, dialogs, tables, calendar, toasts…) + theme from CSS; browse them all with `ComponentGallery()` | `appkit-ui` | `docs/ui.md`, `docs/tutorials/ui-*.md` |
| **Apple HIG design + Liquid Glass**, HIG on iOS / Material elsewhere automatically | `appkit-hig` | `docs/hig.md`, `docs/tutorials/hig-*.md` |

Minimal sample app: `samples/core-only/` (uses `appkit-core` only; run `./gradlew -PdesktopOnly=true run` inside it).

## Rules when CHANGING the kit (keep the SDK stable)

- **English only in the repo**: docs, comments, examples, test messages, commit messages. The only exception is real localized data (`vi`/`zh`/`es` strings in `Language`/`Msg`, test inputs that check non-English text handling).
- **No API paths, user-facing text or colors scattered in code.** Paths → `Endpoints`; user-facing text → `Language`/`Msg` (en/vi/zh/es,
  a test catches missing translations); colors → CSS tokens through `tools/shadcn-theme.mjs`.
- **Log lines and developer messages (`require`/`check`) are English.** Passwords never reach logs; tokens only through `Redactor`.
- Dependencies point one way: `core ← network ← push`, `core ← reminder`, `core ← platform`, `core ← iot`, `core ← mqtt`, `core ← webrtc`, `core ← ui ← hig` (`ui` does NOT know `network`: images load through a `fetch` parameter; `ui` does NOT know `hig`). Keep `core` free of networking.
- Platform-specific code uses `expect/actual` (`androidMain`, `iosMain`, `desktopMain`); shared code lives in `commonMain` and **must have tests that run on the JVM**.
- New feature → new tests, plus an example in a `*Examples.kt` file (between `// region: name` … `// endregion`) and a `snippet` marker pair in `docs/*.md` (syntax: top of `tools/sync-snippets.mjs`; see `docs/core.md`),
  then run `node tools/sync-snippets.mjs`. Docs are copied from code that ran, so they never drift.
- **Every public name of `appkit-ui`/`appkit-hig` must appear in its doc** (`docs/ui.md`/`docs/hig.md`); `tools/docs-coverage.test.mjs` fails otherwise.
- Public API change (name, parameter, behavior) → note it in `CHANGELOG.md`. Do not break existing API unless you must; add a parameter with a default instead of changing a signature.
- **UI: check with images, not only compilation.** After changing an `appkit-ui`/`appkit-hig` component run the screenshot tests (command above) and OPEN the images.
  Layout bugs (stretched icon buttons, see-through alerts) only show in images while logic tests stay green.
- **Runtime behavior (redraws, timers, gestures) needs a behavior test** (see `HigBehaviorTest`): screenshots cannot catch a sheet that jumps or a loop that never stops.
- `appkit-hig`: Apple colors live only in `HigColors.kt` (`SystemColors`, `higColors`); the accent always comes from outside (`AdaptiveTheme` uses `AppColors.primary`).
  Glass (`GlassSurface`/`liquidGlass`) must be a sibling of `higBackdropSource`, never nested inside it; a Popup has no backdrop → use the near-opaque material.
  Do not wrap `@Composable` calls (including reading `CompositionLocal.current`) in `runCatching`/`try` — the compiler rejects it.
- Commits in English, authored by the project owner; no `Co-Authored-By`/`Claude-Session` lines.

## Be honest about what was verified

- **Verified (JVM, on every change):** all shared logic, plus UI rendering on desktop Skia (screenshots). Run `./gradlew -PdesktopOnly=true desktopTest`.
- **Not verified — never claim "works" before trying on a real device:** every `androidMain`/`iosMain` file (Keystore, Keychain, logcat, FCM, AlarmManager, UNUserNotificationCenter, Swift),
  the Android/iOS builds, and UI on real devices (blur needs Android 12+). When changing those parts, say clearly they have not run on a device.
