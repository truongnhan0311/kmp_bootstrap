# Checks — appkit-hig

## Port (2026-12-19, JVM desktop)

step | requirement | verdict | evidence
---|---|---|---
1 | `appkit-hig` compiles | pass | `:appkit-hig:compileKotlinDesktop` BUILD SUCCESSFUL
2 | system colors match Apple's table, accent comes from the app | pass | `HigColorsTest` 4/4
2 | labels readable on every background (≥15:1), secondary ≥3:1, high contrast ≥4.5:1 | pass | `HigColorsTest.labelsReadableOnTheirBackgrounds`
3 | glass blurs the content behind | pass | `hig-settings-light.png`, `hig-settings-dark.png`: color strip blurred under the tab bar
3 | glass translucent, not opaque | pass | `HigScreenshotTest.glassPanel` samples the center pixel: rgb within 300..740
3 | text on glass follows backdrop brightness, with hysteresis | pass | `GlassLogicTest` 3/3
3 | reduce transparency → opaque glass | pass | `GlassLogicTest.reduceTransparencyMakesGlassOpaque`
4 | segment/slider/stepper: index, clamping, steps | pass | `HigLogicTest` (segmentAt, thumb, stepper/slider)
4 | controls render correctly (button, switch, segmented, slider, stepper, spinner) | pass | `hig-settings-*.png` (opened and looked at)
4 | round 44dp icon button, clear icon | pass (after 1 fix) | first try failed: stretched button, ~4dp icon → `HigIconButton` rewritten; new image good
5 | swipe: settle, fling, full swipe, rubber band | pass | `HigLogicTest.swipeSettles`, `rubberBandSlowsPastLimitButKeepsSign`
5 | inset-grouped section, rows with icon/value/chevron/switch | pass | `hig-settings-light.png`
6 | large title collapses, small title shows in the second half | pass | `HigLogicTest.largeTitle…`, `hig-settings-scrolled.png`
6 | alert readable | pass (after 1 fix) | first try failed: alert too transparent → near-opaque material; `hig-alert.png` good
7 | Auto = HIG on Apple, Material elsewhere; overridable | pass | `AdaptiveTest`, `hig-adaptive-hig.png` vs `hig-adaptive-material.png` (same purple accent)
8 | docs match compiled examples | pass | `node tools/sync-snippets.mjs --check`

## Merged into `dev` and reviewed (2026-12-21)

step | requirement | verdict | evidence
---|---|---|---
merge | AGENTS.md, CHANGELOG.md conflicts resolved keeping both sides | pass | no `<<<<<<<` markers
merge | `appkit-hig` published like the other modules (`kitVersion`, `publishLibraryVariants`) | pass | `appkit-hig/build.gradle.kts` follows `appkit-ui`
build | Android release + iosArm64 + iosSimulatorArm64 compile | pass | `:appkit-hig:compileReleaseKotlinAndroid :appkit-hig:compileKotlinIosArm64 :appkit-hig:compileKotlinIosSimulatorArm64` BUILD SUCCESSFUL
review | idle screen does not re-sample glass | pass | `HigBehaviorTest.glassSamplesBackgroundOnlyWhenItChanges`; fails with the old periodic sampling
review | bottom sheet dragged closed does not jump back | pass | `HigBehaviorTest.bottomSheetDraggedClosedDoesNotJumpBack`; fails with the old `snapTo(0f)`
review | Material alert: a lone Cancel shown once, no action dropped | pass | `HigLogicTest.materialAlertKeepsEveryButtonAndNeverShowsCancelTwice`; fails with the old logic
review | open swipe row closes on tap without clicking the content | pass | `HigBehaviorTest.openSwipeRowClosesOnTapWithoutClickingContent`; fails without the overlay
review | glass with no shadow does not loop redraws | unresolved | ImageComposeScene redraws everything every frame, so it cannot be measured; glass now always has its own layer
review | action sheet, bottom sheet, every tutorial rendered light + dark | pass | `tut-hig-*.png` (opened and looked at)
docs | every public name documented | pass | `tools/docs-coverage.test.mjs`
— | running on real Android/iOS devices | unresolved | not tried yet
