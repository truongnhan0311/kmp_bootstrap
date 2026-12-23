# Create a new app (bootstrap)

`tools/new-app.mjs` generates an **Android + iOS + desktop (preview)** app project already wired to kmp_bootstrap, so you start from a running screen instead of from zero.

```sh
node tools/new-app.mjs --name my-app --id com.acme.myapp --out ../my-app --modules network,push,platform,ui
```

| Option | Meaning |
|---|---|
| `--name` | project name, lowercase + dashes (`my-app`) |
| `--id` | package/bundle id (`com.acme.myapp`) |
| `--out` | target folder (must not contain a project) |
| `--modules` | comma-separated modules: `network`, `push`, `reminder`, `platform`, `iot`, `mqtt`, `webrtc`, `ui`, `hig` (default `network,ui`; `push` brings `network`, `hig` brings `ui` and wraps the app in `AdaptiveTheme`) |
| `--css` | the web CSS to generate colors from (plus `--light`/`--dark` if the selectors differ from shadcn's default) |
| `--bootstrap` | path to kmp_bootstrap (default: the folder holding the script) |

## What you get

```
my-app/
  settings.gradle.kts        includeBuild("../kmp_bootstrap") — only declared modules are pulled in
  composeApp/                shared code
    commonMain/…/App.kt        startApp() (AppKit.start) + App() (theme + navigation + a Hello screen)
    commonMain/…/AppColors.kt  light/dark colors GENERATED FROM CSS (regenerate with tools/shadcn-theme.mjs)
    desktopMain/…/Main.kt      preview: ./gradlew :composeApp:run
    iosMain/…/MainViewController.kt
  androidApp/                MainActivity + MyApplication (AppKitAndroid.init, AppKitPlatform.attach with platform)
  iosApp/                    project.yml (XcodeGen) + SwiftUI wrapping Compose
```

## Run

```sh
cd ../my-app
./gradlew -PdesktopOnly=true :composeApp:compileKotlinDesktop   # compile check, no Android SDK/Xcode
./gradlew :composeApp:run                                          # desktop preview
# Android: open the folder in Android Studio, run androidApp
# iOS:     cd iosApp && xcodegen && open *.xcodeproj
```

## First things to change

1. `App.kt` → `startApp()`: the right `baseUrls` and `Endpoints` for your backend (or `EnvelopeContract` if it returns `{code,message,data}`).
2. CSS colors: `node ../kmp_bootstrap/tools/shadcn-theme.mjs <css> --package com.acme.myapp --name App --out composeApp/src/commonMain/kotlin/com/acme/myapp/AppColors.kt`.
3. Screens: copy from `StarterHome.kt`/`StarterPages.kt` (see [ui.md](ui.md)) and the [tutorials](tutorials/README.md), then plug real data into `StarterData`.

## Use the binary release instead of sources

Every `v<version>` tag publishes `kit-repo.zip` on the GitHub Release (see `CHANGELOG.md` 0.2.0). Download and unpack it as `.kit-repo`, declare `maven { url = uri(".kit-repo") }`, and depend on `kmp.bootstrap:appkit-*:<version>`. With the kit sources next to the app, `includeBuild` replaces those coordinates.

**Verified:** generated projects (all 5 modules, and `network` only) **compile** for desktop against the kit; the script has tests (all files created, bad names/ids refused, never overwrites an existing project).
**Also verified (2026-11-17, Android SDK 36, AGP 8.9.3):** a project generated with `network,platform,ui` builds a debug APK (`./gradlew :androidApp:assembleDebug`, needs `local.properties` with `sdk.dir`).
**Not verified:** the iOS build of generated projects, `xcodegen`, running `:composeApp:run` (needs the Compose runtime).
