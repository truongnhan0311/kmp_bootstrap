# Tutorials

Each tutorial builds one complete screen from start to finish. **The code is copied automatically from example files that are
compiled** (`appkit-ui/src/desktopTest/.../TutorialExamples.kt`, `appkit-hig/src/desktopTest/.../HigTutorialExamples.kt`) and rendered
by tests in light and dark mode, so it never drifts from the kit. Full component reference: [ui.md](../ui.md), [hig.md](../hig.md).

## appkit-ui (shadcn/Material, every platform)

| Tutorial | You will build | Main parts |
|---|---|---|
| [UI 1 · Your first screen](ui-01-first-screen.md) | CSS theme, page, card, buttons, toast | `AppTheme`, `Page`, `AppCard`, `AppButton`, `toast` |
| [UI 2 · Sign-up form](ui-02-signup-form.md) | per-field validation, server call, server errors | `rememberFormState`, `AppField`, `AppButton(busy)` |
| [UI 3 · Settings screen](ui-03-settings.md) | grouped rows, switch, dropdown, delete confirmation | `SettingsGroup`, `Select`, `Segmented`, `ConfirmDialog` |
| [UI 4 · List from the server](ui-04-list.md) | loading/error/retry, search, paging, refresh, swipe | `Loadable`, `LoadMoreEffect`, `PullToRefresh`, `SwipeActions` |
| [UI 5 · Data table](ui-05-table.md) | filter, sort, logic without UI | `DataTable`, `TableColumn`, `tableView` |
| [UI 6 · Phone + tablet + desktop](ui-06-responsive.md) | layout by width, two panes | `AdaptiveNav`, `Adaptive`, `TwoPane`, `windowWidthOf` |
| [UI 7 · Dashboard](ui-07-dashboard.md) | stat tiles, bar/line charts | `StatGridBlock`, `BarChart`, `LineChart` |

## appkit-hig (Apple iOS 26 design + Liquid Glass)

| Tutorial | You will build | Main parts |
|---|---|---|
| [HIG 1 · iPhone settings screen](hig-01-settings.md) | collapsing large title, grouped rows, controls | `HigScaffold`, `HigNavigationBar`, `higSection` |
| [HIG 2 · Glass tab bar](hig-02-tabs.md) | floating tabs, badge, content under glass | `HigTabBar`, `HigTab`, `HigIconButton` |
| [HIG 3 · Swipeable inbox](hig-03-inbox.md) | swipe both ways, full swipe to delete | `HigSwipeRow`, `HigSwipeAction` |
| [HIG 4 · Dialogs](hig-04-dialogs.md) | action sheet, alert, bottom sheet | `HigActionSheet`, `HigAlertDialog`, `HigBottomSheet` |
| [HIG 5 · One codebase, two designs](hig-05-adaptive.md) | Apple on iOS, Material on Android | `AdaptiveTheme`, `Adaptive*`, `currentDesignSystem` |
| [HIG 6 · Your own glass control](hig-06-glass.md) | custom glass, readable text, accessibility | `GlassSurface`, `GlassStyle`, `readableOn` |

## Run them and look at the images

```bash
./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-ui:desktopTest --tests '*TutorialScreenshotTest*'
./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest --tests '*HigTutorialTest*'
node tools/sync-snippets.mjs --check     # docs match the example code
node --test tools/*.test.mjs             # includes: every public name appears in the docs
```

Images land in `appkit-ui/build/screenshots/tut-*.png` and `appkit-hig/build/screenshots/tut-hig-*.png` (Skia on desktop; on a
real device system fonts and blur can differ slightly).

## Adding a tutorial

1. Write the screen in a `*TutorialExamples.kt` file between `// region: tut-<name>` and `// endregion`.
2. Add a test that renders it (light + dark) to `TutorialScreenshotTest` / `HigTutorialTest`; check pure logic by value.
3. Create `docs/tutorials/<name>.md` with the HTML comment pair `snippet: tut-<name>` / `/snippet` (copy one from an existing tutorial), then run `node tools/sync-snippets.mjs`.
4. Add a row to the tables above.
