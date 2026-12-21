# Plan — bringing Compose-HIG (Apple HIG + Liquid Glass) into kmp_bootstrap

Source: `github.com/ienground/compose-hig` (Apache-2.0, a compose-cupertino fork). The library needs Kotlin 2.5 / CMP 1.13 / minSdk 29 and
Kyant's `backdrop` library → **it cannot be a dependency**. Approach: port the needed parts to the kit's versions
(Kotlin 2.1.21, CMP 1.8.2, minSdk 26), using only `foundation` + `ui`, with credit kept in `appkit-hig/NOTICE`.

Allowed scope: the new `appkit-hig` module, `settings.gradle.kts`, `docs/hig.md`, `AGENTS.md`, `CHANGELOG.md`, `README.md`.
No API changes to other modules.

| # | Step | Read | Write | Check | Parallel |
|---|---|---|---|---|---|
| 1 | Module skeleton (gradle, android, settings) | appkit-ui/build.gradle.kts | appkit-hig/*, settings.gradle.kts | `:appkit-hig:compileKotlinDesktop` green | — |
| 2 | Base: Apple system colors, light/dark label/fill/background tables, type (Large Title…Caption2), shapes, theme with the accent from `AppColors.primary` | hig-core/theme/* | HigColors.kt, HigTheme.kt | color value tests, text/background contrast ≥ 4.5 | after 1 |
| 3 | Liquid Glass: backdrop recorded with `GraphicsLayer`, `BlurEffect` blur, lensing (slight magnification), bright rim, shadow, text color from backdrop brightness, `reduceTransparency` → solid | utils/Backdrop.kt, Luminance.kt, LiquidButton | Glass.kt | luminance/text-color tests; screenshot with glass over content | after 2 |
| 4 | Controls: Button (filled/tinted/gray/plain/glass), Switch, SegmentedControl (slide + drag), ActivityIndicator, Stepper, SearchField, Slider | CupertinoButton/Switch/Segmented/… | HigControls.kt | segment index, stepper step, slider clamp tests; screenshots | after 2 |
| 5 | Lists: Section (insetGrouped/grouped/plain), Row (icon, subtitle, value, chevron), SwipeRow (actions on both sides, full swipe) | section/*, CupertinoSwipeBox | HigList.kt | swipe settle logic tests; screenshots | after 2 |
| 6 | Bars and dialogs: NavigationBar (collapsing large title), glass TabBar, AlertDialog, ActionSheet | CupertinoTopBars, NavigationBar, Dialogs | HigBars.kt, HigDialogs.kt | title collapse tests; screenshots | after 3 |
| 7 | Adaptive: iOS → HIG, elsewhere → appkit-ui (Material/shadcn), overridable | hig-adaptive | Adaptive.kt + expect/actual | design-system choice tests | after 4 |
| 8 | Docs + compiled examples + snippets + AGENTS/CHANGELOG/README | docs/ui.md, tools/sync-snippets.mjs | HigExamples.kt, docs/hig.md | `node tools/sync-snippets.mjs --check` | after 4–7 |
| 9 | Check everything | — | checks.md, progress.md | repo-wide `desktopTest` + `node --test` | last |

Honest note: no Android/iOS runtime in the porting environment → everything was checked on the JVM desktop (logic tests + Skia screenshots).
Blur on Android needs API 31+ (`RenderEffect`); below 31 the glass falls back to a frosted solid — not tried on a device yet.
