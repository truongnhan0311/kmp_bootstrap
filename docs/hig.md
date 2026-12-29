# appkit-hig

Components following the **Apple Human Interface Guidelines (iOS 26)** with **Liquid Glass** for Compose Multiplatform, rewritten from
[Compose-HIG](https://github.com/ienground/compose-hig) (Apache-2.0, credited in `appkit-hig/NOTICE`) for the kit's versions
(Kotlin 2.1.21, CMP 1.8.2, minSdk 26). No libraries beyond Compose.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-hig") }   // brings appkit-ui + appkit-core
```

New here? Start with the step-by-step tutorials: [HIG 1 · settings screen](tutorials/hig-01-settings.md), [HIG 2 · glass tab bar](tutorials/hig-02-tabs.md),
[HIG 3 · swipe inbox](tutorials/hig-03-inbox.md), [HIG 4 · dialogs](tutorials/hig-04-dialogs.md), [HIG 5 · adaptive design](tutorials/hig-05-adaptive.md),
[HIG 6 · custom glass](tutorials/hig-06-glass.md).

| Need | Use |
|---|---|
| theme, system colors, Dynamic Type | `HigTheme`, `H.colors` / `H.type`, `SystemColors`, `higColors()` |
| one palette for HIG and shadcn/Material, chosen per platform | `AdaptiveTheme`, `Adaptive*`, `DesignSystem` |
| glass | `HigScaffold` (wired for you), `GlassSurface`, `Modifier.liquidGlass`, `rememberHigBackdrop` + `Modifier.higBackdropSource` |
| controls | `HigButton` (Filled/Tinted/Gray/Plain/Glass/ProminentGlass), `HigIconButton`, `HigSwitch`, `HigSegmentedControl`, `HigSlider`, `HigStepper`, `HigActivityIndicator`, `HigBadge` |
| lists | `HigSection` / `LazyListScope.higSection` (InsetGrouped/Grouped/Plain), `HigRow`, `HigSwipeRow`, `Hairline` |
| content | `HigCard` (feed item / summary block), `HigStat`, `HigEmptyState`, `HigCalendar` (iOS Calendar month grid) |
| charts | `HigChartHeader` (Health-style summary), `Path.smoothLine` (monotone, never overshoots), `HigChartDefaults`, `Modifier.chartScrub`, `drawAxisLabel` |
| progress | `HigProgressRing` (Fitness-style ring), `HigProgressBar` |
| choosing | `HigChoice` (segmented when it fits, chips when not), `HigChipRow`, `HigConfirmDialog` |
| tint | `HigCard(tint = …)`, `higFade` (top-to-bottom fade to the cell color) |
| bars | `HigNavigationBar` + `HigLargeTitle` + `rememberLargeTitleCollapse`, `HigTabBar`, `HigBackButton` |
| input | `HigSearchField`, `HigTextField` |
| dialogs | `HigAlertDialog`, `HigActionSheet`, `HigBottomSheet` |

## Theme

<!-- snippet: hig-theme -->
```kotlin
@Composable
fun AcmeHigApp(light: AppColors, dark: AppColors) {
    // One palette (generated from the web CSS) for both systems; Auto = HIG on iOS, shadcn/Material elsewhere.
    AdaptiveTheme(light = light, dark = dark, mode = ThemeMode.System, design = DesignSystem.Auto) {
        SettingsScreen()
    }
    // Apple design on every platform:  HigTheme(accent = light.primary) { SettingsScreen() }
}
```
<!-- /snippet -->

The HIG `accent` is the `primary` of the palette generated from CSS (`tools/shadcn-theme.mjs`), so web, Android and iOS share one accent color.
System colors (`SystemColors.blue`, `.red`, …) come in all 4 variants: light/dark × normal/high contrast. Accessibility settings (reduce transparency,
increase contrast, reduce motion) **are read by the app from the OS** and passed as `HigAccessibility(...)`; the kit does not read them yet.

## Screens: scaffold, navigation bar, tab bar

<!-- snippet: hig-scaffold -->
```kotlin
@Composable
fun SettingsScreen() {
    val list = rememberLazyListState()
    val collapse by rememberLargeTitleCollapse(list)                  // 0 = large title, 1 = collapsed into the bar
    var tab by remember { mutableIntStateOf(0) }
    HigScaffold(
        topBar = {
            HigNavigationBar("Settings", collapse = collapse,
                trailing = { HigIconButton(AppIcons.Plus, onClick = {}, contentDescription = "Add") })
        },
        bottomBar = {
            HigTabBar(
                tabs = listOf(HigTab("Home", AppIcons.Home), HigTab("Calendar", AppIcons.Calendar, badge = 3), HigTab("Settings", AppIcons.Settings)),
                selected = tab, onSelect = { tab = it },
                accessory = { HigIconButton(AppIcons.Search, onClick = {}, contentDescription = "Search") },
            )
        },
    ) { padding ->
        LazyColumn(state = list, contentPadding = padding) {          // content runs under the glass of the top/bottom bars
            item { HigLargeTitle("Settings") }
            item { ControlsDemo() }
            higSection(key = "account", header = "ACCOUNT", footer = "Syncs over iCloud when on.") {
                row("Profile", subtitle = "an@example.com", icon = AppIcons.User, iconBackground = SystemColors.blue.light, chevron = true, onClick = {})
                row("Notifications", icon = AppIcons.Bell, iconBackground = SystemColors.red.light, value = "On", chevron = true, onClick = {})
                item(separatorInset = 60.dp) { SyncRow() }
            }
            item { PhotoStrip() }
            higSection(key = "inbox", header = "INBOX") {
                item { InboxRow("December invoice") }
                item { InboxRow("Monday meeting") }
            }
        }
    }
}
```
<!-- /snippet -->

`HigScaffold` records the content as the backdrop of the top/bottom bars; the content receives `padding` so it scrolls **under** the glass.
The large title is the first list item (it scrolls with the content, like UIKit). The small title in the bar fades in once the large title is gone.

## Controls

<!-- snippet: hig-controls -->
```kotlin
@Composable
fun ControlsDemo() {
    var mode by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(0.6f) }
    var count by remember { mutableStateOf(2.0) }
    var query by remember { mutableStateOf("") }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HigSearchField(query, { query = it }, placeholder = "Search", clearLabel = "Clear")
        HigSegmentedControl(listOf("Day", "Week", "Month"), mode, { mode = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            HigButton("Save", onClick = {})                                          // Filled (prominent)
            HigButton("Share", onClick = {}, style = HigButtonStyle.Tinted)
            HigButton("Delete", onClick = {}, style = HigButtonStyle.Gray, destructive = true)
            HigActivityIndicator()
        }
        HigSlider(volume, { volume = it })
        Row(verticalAlignment = Alignment.CenterVertically) {
            HigText("Guests: ${count.toInt()}", Modifier.weight(1f))
            HigStepper(count, { count = it }, range = 1.0..10.0)
        }
    }
}
```
<!-- /snippet -->

Segmented control: tap to choose, or drag the thumb (a light haptic per segment, release snaps to the nearest). iOS 26 switch (64×28, the knob stretches when pressed).
Every visible string (labels, placeholders, accessibility labels) is a parameter: take it from the app's `Language`/`Msg`.

## Swipe rows

<!-- snippet: hig-swipe -->
```kotlin
@Composable
fun InboxRow(subject: String) {
    HigSwipeRow(
        startActions = listOf(HigSwipeAction("Read", SystemColors.blue.light, AppIcons.Check) { /* mark */ }),
        endActions = listOf(
            HigSwipeAction("Delete", SystemColors.red.light, AppIcons.X) { /* delete */ },
            HigSwipeAction("Flag", SystemColors.orange.light, AppIcons.Bell) { /* flag */ },
        ),
    ) { HigRow(subject, subtitle = "Swipe left/right for actions") }
}
```
<!-- /snippet -->

Releasing past 60% of the width runs the first action (`fullSwipe = false` turns it off; dragging past the buttons then rubber-bands).
While a row is open, a tap on its content only closes it. Screen readers get the actions as custom accessibility actions.
`background` must match the section background (`HigSectionStyle.Plain` → `H.colors.background`).

## Dialogs

<!-- snippet: hig-dialogs -->
```kotlin
@Composable
fun DeleteConfirm(visible: Boolean, onClose: () -> Unit, onDelete: () -> Unit) {
    HigAlertDialog(
        visible = visible, onDismissRequest = onClose,
        title = "Delete note?", message = "This cannot be undone.",
        actions = listOf(
            HigDialogAction("Cancel", HigActionRole.Cancel) {},
            HigDialogAction("Delete", HigActionRole.Destructive, onDelete),
        ),
    )
}
```
<!-- /snippet -->

2 buttons → side by side (Cancel on the left), 3 or more → stacked (Cancel last). Dialogs live in a Popup (a separate window), so there is nothing
to blur: they use the near-opaque material iOS uses when blur is unavailable. A bottom sheet dragged down slides out from where it was dragged.

## Content blocks: card, stat, empty state

<!-- snippet: hig-content -->
```kotlin
@Composable
fun FeedScreen() {
    // A feed item: author row on top (taps open the profile), then the item itself (taps open it).
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HigCard(
            onClick = { /* open the ride */ },
            onHeaderClick = { /* open the author's profile */ },
            header = {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(50)).background(SystemColors.blue.light))
                Column(Modifier.weight(1f)) {
                    HigText("An Nguyen", style = H.type.headline, maxLines = 1)
                    HigText("Today, 06:12", style = H.type.footnote, color = H.colors.secondaryLabel)
                }
                HigButton("Follow", onClick = {}, style = HigButtonStyle.Tinted, size = HigButtonSize.Small)
            },
        ) {
            HigText("Morning ride", style = H.type.title3)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                HigStat("42.1 km", "Distance")
                HigStat("1:24", "Time")
                HigStat("86", "Load", valueColor = SystemColors.orange.light)
            }
        }
        // A section with avatars instead of icon tiles.
        HigSection(margin = 0.dp, header = "SUGGESTED") {
            row("Binh Tran", subtitle = "Public profile", leadingWidth = 40.dp,
                leading = { Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(SystemColors.green.light)) },
                trailing = { HigButton("Follow", onClick = {}, style = HigButtonStyle.Tinted, size = HigButtonSize.Small) })
        }
        HigEmptyState("No rides yet", message = "Rides from people you follow show up here.", icon = AppIcons.User,
            actionLabel = "Find people", onAction = {})
    }
}
```
<!-- /snippet -->

`HigCard` is one inset-grouped block for an item that is more than a row (a feed post, a summary). Its `header` row has its own
`onHeaderClick`, so tapping the author does not open the item. `HigStat` takes a `valueStyle` so an app can keep its own number font.
Sections take `margin` (use `0.dp` when the parent already pads its content) and rows take a `leading` slot (an avatar instead of the icon tile;
`leadingWidth` keeps the separator aligned with the text).

## Calendar

<!-- snippet: hig-calendar -->
```kotlin
@Composable
fun MonthScreen() {
    var year by remember { mutableIntStateOf(2026) }
    var month by remember { mutableIntStateOf(12) }
    var selected by remember { mutableStateOf<Int?>(18) }
    val rides = mapOf(3 to listOf(SystemColors.green.light), 9 to listOf(SystemColors.orange.light, SystemColors.blue.light), 18 to listOf(SystemColors.red.light))
    Column(Modifier.padding(16.dp)) {
        HigCalendar(
            year = year, month = month, title = "December $year",
            weekdayLabels = listOf("M", "T", "W", "T", "F", "S", "S"),
            today = 29, selected = selected, onSelect = { selected = it },
            onPrevious = { val (y, m) = HigLogic.shiftMonth(year, month, -1); year = y; month = m },
            onNext = { val (y, m) = HigLogic.shiftMonth(year, month, 1); year = y; month = m },
            previousLabel = "Previous month", nextLabel = "Next month",
            // Under each number: one small bar per ride, colored by the ride's load.
            dayFooter = { day ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    rides[day].orEmpty().forEach { Box(Modifier.size(width = 10.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(it)) }
                }
            },
            weekTrailing = { week -> HigText("${week.count { it != null && it in rides }}", style = H.type.caption1, color = H.colors.secondaryLabel) },
        )
    }
}
```
<!-- /snippet -->

The caller owns the month and changes it in `onPrevious`/`onNext` (so it can load that month's data); `HigLogic.shiftMonth` crosses year
boundaries. `dayFooter` draws under each number; `weekTrailing` adds a narrow column per week (for example a weekly total). The grid comes from
`HigLogic.monthGrid(year, month, firstDayOfWeek)` (no date library needed), weekends are drawn quieter, today's number is in the accent color.

## Charts

<!-- snippet: hig-chart -->
```kotlin
@Composable
fun StepsChartCard() {
    val days = listOf(6200.0, 8100.0, null, 7400.0, 12900.0, 9800.0, 10400.0)   // null = no data that day: a gap, not a zero
    val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    var picked by remember { mutableStateOf<Int?>(null) }                        // finger on the chart → that day
    val green = SystemColors.green.light
    val grid = HigChartDefaults.gridColor            // read theme values outside the draw block
    val axis = HigChartDefaults.axisText
    val rule = H.colors.tertiaryLabel
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val shown = picked?.let { days[it] }
    HigCard(Modifier.padding(16.dp), tint = green, tintStrength = 0.4f) {      // tint = fade from green at the top to the cell color
        HigChartHeader("DAILY AVERAGE", if (picked == null) "9,133" else shown?.let { "%,d".format(it.toInt()) } ?: "–",
            unit = "steps", caption = picked?.let { labels[it] } ?: "This week", color = green)
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().height(140.dp).padding(top = 12.dp)
                .chartScrub(days.size, onIndex = { picked = it }, plotStart = 44.dp),
        ) {
            val top = 14_000.0
            val left = 44.dp.toPx()
            fun y(v: Double) = size.height * (1 - (v / top).toFloat())
            val step = (size.width - left) / (days.size - 1)
            listOf(0.0, top / 2, top).forEach { v ->
                drawLine(grid, androidx.compose.ui.geometry.Offset(left, y(v)), androidx.compose.ui.geometry.Offset(size.width, y(v)), 1f)
                drawAxisLabel(measurer, "${(v / 1000).toInt()}k", left - 8.dp.toPx(), y(v), axis)
            }
            picked?.let { drawLine(rule, androidx.compose.ui.geometry.Offset(left + it * step, 0f), androidx.compose.ui.geometry.Offset(left + it * step, size.height), 1.5f) }
            val line = androidx.compose.ui.graphics.Path().apply {
                smoothLine(days.mapIndexed { i, v -> v?.let { androidx.compose.ui.geometry.Offset(left + i * step, y(it)) } })
            }
            drawPath(line, green, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}
```
<!-- /snippet -->

The kit does not draw a whole chart (scales and meaning belong to the app); it gives every chart the same frame. `HigChartHeader` is the
summary above the plot, like Health. `Path.smoothLine` draws a monotone cubic through the points (`HigLogic.monotoneTangents`, Fritsch–Carlson):
a smooth line that never rises above a peak or dips below a valley that is not in the data, and `null` points leave a gap.
`HigChartDefaults` holds the grid color, the dashed guide/selection effect and the axis text style. `Modifier.chartScrub` turns a finger on the
plot into a point index (`HigLogic.scrubIndex`; charts with the same count and insets line up, so one selection can drive them all), and
`drawAxisLabel` draws a right-aligned axis label.

## Progress

<!-- snippet: hig-progress -->
```kotlin
@Composable
fun ProgressDemo() {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // A ring with its number in the middle, on a card tinted with the same color.
            HigCard(Modifier.weight(1f), tint = SystemColors.blue.light) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HigProgressRing(0.64f, SystemColors.blue.light) { HigText("64", style = H.type.headline) }
                    Column { HigText("Fitness", style = H.type.footnote, color = H.colors.secondaryLabel); HigText("Good", style = H.type.headline) }
                }
            }
            HigCard(Modifier.weight(1f), tint = SystemColors.green.light) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HigProgressRing(null, SystemColors.green.light) { HigText("–", style = H.type.headline) }   // unknown: track only
                    Column { HigText("Readiness", style = H.type.footnote, color = H.colors.secondaryLabel); HigText("Not enough data", style = H.type.headline) }
                }
            }
        }
        HigCard {
            HigText("Strength · 40%", style = H.type.footnote, color = H.colors.secondaryLabel)
            HigProgressBar(0.67f, SystemColors.teal.light, Modifier.padding(top = 6.dp))
            HigText("Consistency · 20%", Modifier.padding(top = 12.dp), style = H.type.footnote, color = H.colors.secondaryLabel)
            HigProgressBar(1f, SystemColors.green.light, Modifier.padding(top = 6.dp), thin = true)
        }
    }
}
```
<!-- /snippet -->

`value` is 0..1; `null` means unknown and draws only the track, never a fake 0 (`HigLogic.progressFraction`). `HigCard(tint = color)` is the
usual fade from that color at the top to the cell color (`higFade`).

## Choosing one option

<!-- snippet: hig-choice -->
```kotlin
@Composable
fun ChoiceDemo() {
    var range by remember { mutableStateOf("3m") }
    var section by remember { mutableStateOf("overview") }
    var sort by remember { mutableStateOf("time") }
    var confirm by remember { mutableStateOf(true) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Three short options fit → segmented control.
        HigChoice(listOf("6w" to "6 weeks", "3m" to "3 months", "6m" to "6 months"), range, { range = it })
        // Five longer options do not → wrapping chips.
        HigChoice(listOf("time" to "Time", "power" to "Average power", "peak" to "Peak power", "length" to "Length", "grade" to "Grade"), sort, { sort = it })
        // Many sections in one scrolling row.
        HigChipRow(listOf("overview" to "Overview", "charts" to "Charts", "efforts" to "Efforts", "notes" to "Notes", "more" to "More"), section, { section = it })
    }
    HigConfirmDialog(confirm, "Unfollow An?", confirmLabel = "Unfollow", cancelLabel = "Keep", onConfirm = {}, onDismissRequest = { confirm = false },
        message = "Their private rides will no longer show up for you.")
}
```
<!-- /snippet -->

`HigChoice` uses the segmented control when 2–4 short labels fit (`HigLogic.segmentedFits`) and wrapping chips otherwise, so the same call
never cuts a label. `HigChipRow` is one scrolling row for many sections. `HigConfirmDialog` is the two-button `HigAlertDialog` (cancel +
confirm, red when destructive).

## Liquid Glass, built by hand

<!-- snippet: hig-glass -->
```kotlin
@Composable
fun GlassOverPhoto() {
    val backdrop = rememberHigBackdrop()
    Box(Modifier.fillMaxSize()) {
        // 1) content behind — recorded as the glass backdrop
        Box(Modifier.fillMaxSize().higBackdropSource(backdrop).background(Brush.linearGradient(listOf(Color(0xFF4D96FF), Color(0xFFFF6B9A)))))
        // 2) the glass is a SIBLING of the source (not nested): blur + lensing + bright rim, text turns black/white with the backdrop
        GlassSurface(Modifier.align(Alignment.Center).padding(24.dp), shape = HigShapes.large, backdrop = backdrop) {
            HigText("Liquid Glass", Modifier.padding(24.dp), style = H.type.title2)
        }
    }
}
```
<!-- /snippet -->

How it works: the source records its content into a `GraphicsLayer`; each glass piece redraws the part beneath it, magnified 4% (lensing),
saturation 1.2, blurred 16dp (`BlurEffect`), tinted (light: 38% white, dark: 36% grey), with a vertical sheen, a 0.5dp bright rim and a soft shadow.
Text on glass turns black/white with the backdrop brightness (a 5×5 sample with hysteresis so it does not flicker). Sampling happens only when the backdrop
redraws or the glass moves, at most every 300 ms; an idle screen costs nothing.

**Limits, stated plainly:**
- No edge-normal refraction like real iOS 26 (needs shaders; CMP 1.8 has no common API) — only uniform magnification.
- Android: blur needs API 31+; older devices see the tint without blur. Verified with desktop Skia screenshots, **not yet on real Android/iOS devices**.
- Glass must be a **sibling** of the source, never inside it (inside, only the tint is drawn, no recursion).
- `HigScaffold` removes `LocalHigBackdrop` inside the content, so a glass button inside a list has nothing to blur → near-opaque.
- Corners are plain rounded corners, not Apple's "continuous" corners.

## Adaptive: Apple on iOS, shadcn/Material elsewhere

<!-- snippet: hig-adaptive -->
```kotlin
@Composable
fun AdaptiveDemo() {
    var on by remember { mutableStateOf(true) }
    var seg by remember { mutableIntStateOf(1) }
    var ask by remember { mutableStateOf(false) }
    // Same code: Apple design on iOS, shadcn/Material on Android/desktop — shared colors from AppColors.
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AdaptiveSegmented(listOf("Day", "Week", "Month"), seg, { seg = it })
        Row(verticalAlignment = Alignment.CenterVertically) { HigText("Notifications", Modifier.weight(1f)); AdaptiveSwitch(on, { on = it }) }
        AdaptiveButton("Continue", onClick = { ask = true }, fullWidth = true)
        AdaptiveButton("Later", onClick = {}, primary = false, fullWidth = true)
        AdaptiveProgress()
    }
    AdaptiveAlertDialog(ask, { ask = false }, "Send report?", actions = listOf(
        HigDialogAction("Cancel", HigActionRole.Cancel) {}, HigDialogAction("Send", HigActionRole.Preferred) {},
    ))
}
```
<!-- /snippet -->

`DesignSystem.Auto` (default) = HIG when `isApplePlatform`, appkit-ui otherwise. Force it for the whole app with `AdaptiveTheme(design = ...)`,
for a subtree with `ProvideDesignSystem(...)`. On Material, `AdaptiveAlertDialog` puts Cancel in the dismiss slot and every other action in the confirm slot.

## API reference

Every public name of the module. `tools/docs-coverage.test.mjs` fails when a new public name is missing here.

### Theme and colors

| Name | What it is |
|---|---|
| `HigTheme(mode, accent, typography, accessibility)` | wraps a screen in HIG colors, type and accessibility settings |
| `H` | shortcut: `H.colors`, `H.type`, `H.a11y` |
| `HigColors` | the semantic UIKit palette (label, fill, background, separator…, `accent`, `onAccent`, `destructive`, `system`) |
| `higColors(dark, accent, highContrast)` | builds a `HigColors` |
| `SystemColor` | one Apple system color in 4 variants; `resolve(dark, highContrast)` |
| `SystemColors` | all system colors (`red`, `blue`, … `gray6`) and `all` |
| `ResolvedSystemColors` | system colors resolved for the current mode (`H.colors.system`) |
| `HigTypography(family)` | Dynamic Type "Large" scale: `largeTitle` … `caption2` |
| `HigShapes` | standard corner shapes: `small`, `medium`, `large`, `section`, `dialog`, `sheet`, `capsule` |
| `HigMetrics` | standard sizes: `minTouch` 44dp, `margin`, `rowMinHeight`, `navBarHeight`, `tabBarHeight`, `hairline` |
| `HigAccessibility(reduceTransparency, highContrast, reduceMotion)` | accessibility settings the app passes in |
| `LocalHigColors`, `LocalHigTypography`, `LocalHigAccessibility` | the CompositionLocals behind `H` |
| `LocalHigContentColor` | current text/icon color inside a control (follows glass brightness) |
| `relativeLuminance(color)` | WCAG relative luminance 0..1 |
| `contrastRatio(a, b)` | WCAG contrast ratio 1..21 |
| `Color.over(bg)` | blends a translucent color onto an opaque background |
| `readableOn(bg)` | black or white, whichever reads better on `bg` |

### Glass

| Name | What it is |
|---|---|
| `HigBackdrop` | holds the picture of the content behind glass |
| `rememberHigBackdrop()` | creates a `HigBackdrop` |
| `Modifier.higBackdropSource(backdrop)` | marks content as the backdrop |
| `LocalHigBackdrop` | the default backdrop for glass below (provided by `HigScaffold`) |
| `GlassSurface(...)` | a glass panel with content; adaptive text color |
| `Modifier.liquidGlass(shape, backdrop, tint, style)` | draws glass behind any element |
| `GlassStyle(blur, refraction, saturation, rimWidth, shadowElevation, sheen)` | glass tuning |
| `glassTint(dark, hasBackdrop, reduceTransparency)` | the glass tint color used |
| `glassContentColor(luminance, previousIsDark)` | black/white text for a backdrop luminance, with hysteresis |
| `averageLuminance(argb, fallback)` | average luminance of sampled pixels |

### Controls

| Name | What it is |
|---|---|
| `HigText`, `HigIcon` | text and SVG icon in the current content color |
| `HigButton(text or content, style, size, destructive, fullWidth, icon)` | iOS 26 button |
| `HigButtonStyle` | `Filled`, `Tinted`, `Gray`, `Plain`, `Glass`, `ProminentGlass` |
| `HigButtonSize` | `Small` 28dp, `Medium` 34dp, `Large` 50dp |
| `HigIconButton(icon, onClick, contentDescription, style, size)` | round icon button, glass by default |
| `HigSwitch`, `HigSegmentedControl`, `HigSlider`, `HigStepper` | iOS 26 switch, segmented control, slider, stepper |
| `HigActivityIndicator(large, color)` | the 8-spoke spinner |
| `HigBadge(count)` | red number badge (`99+`) |

### Lists, bars, input

| Name | What it is |
|---|---|
| `HigSection(header, footer, style, margin) { }` | a section in a Column |
| `LazyListScope.higSection(key, header, footer, style, margin) { }` | a section inside a `LazyColumn` |
| `HigSectionScope` | `row(..., leading, leadingWidth)` and `item(separatorInset) { }` inside a section |
| `HigSectionStyle` | `InsetGrouped`, `Grouped`, `Plain` |
| `HigRow(title, subtitle, value, icon, iconBackground, chevron, destructive, onClick, trailing, leading)` | standard table row |
| `Hairline(start)` | 0.5dp separator |
| `HigSwipeRow(startActions, endActions, fullSwipe, actionWidth, background) { }`, `HigSwipeAction` | swipeable row and its actions |
| `HigScaffold(topBar, bottomBar, background) { padding -> }` | screen frame with glass bars |
| `LocalHigScaffoldPadding` | the bars' padding, readable by screens nested anywhere inside a `HigScaffold` |
| `HigNavigationBar(title, collapse, leading, trailing)`, `HigBackButton` | iOS 26 navigation bar and glass back button |
| `HigLargeTitle(text)`, `rememberLargeTitleCollapse(listState or scrollState)` | collapsing large title |
| `HigTabBar(tabs, selected, onSelect, accessory)`, `HigTab(label, icon, badge)` | floating glass tab bar |
| `HigSearchField`, `HigTextField` | search capsule and form text field |
| `HigCard(onClick, header, onHeaderClick, contentPadding, background, backgroundBrush, tint, tintStrength) { }` | one rounded block with an optional header row |
| `HigStat(value, label, valueStyle, valueColor)` | a value with a caption below |
| `HigEmptyState(title, message, icon, actionLabel, onAction)` | nothing-to-show-yet block |
| `HigChartHeader(label, value, unit, caption, color, valueColor, valueStyle)` | summary block above a chart |
| `Path.smoothLine(points)` | appends a monotone smooth line; `null` points break it |
| `HigChartDefaults` | `gridColor`, `dash(density)`, `axisText` |
| `Modifier.chartScrub(count, onIndex, onPress, plotStart, plotEnd)` | touch/drag on a plot picks a point |
| `drawAxisLabel(measurer, text, rightX, centerY, style)` | right-aligned axis label in a `DrawScope` |
| `higFade(hue, strength, base)` | top-to-bottom fade brush |
| `HigProgressRing(value, color, size, stroke, track) { center }` | ring progress, Fitness style |
| `HigProgressBar(value, color, thin, track)` | capsule progress bar |
| `HigChoice(options, selected, onSelect, enabled)` | segmented control or wrapping chips, whichever fits |
| `HigChipRow(options, selected, onSelect, enabled)` | one scrolling row of chips |
| `HigCalendar(year, month, title, weekdayLabels, firstDayOfWeek, today, selected, onSelect, onPrevious, onNext, previousLabel, nextLabel, dayFooter, weekTrailing, weekTrailingWidth)` | iOS Calendar-style month grid |

### Dialogs, adaptive, logic

| Name | What it is |
|---|---|
| `HigAlertDialog`, `HigActionSheet`, `HigBottomSheet` | alert, action sheet, bottom sheet |
| `HigConfirmDialog(visible, title, confirmLabel, cancelLabel, onConfirm, onDismissRequest, message, destructive)` | cancel + confirm alert |
| `HigDialogAction(label, role, onClick)`, `HigActionRole` | a dialog button: `Default`, `Preferred`, `Cancel`, `Destructive` |
| `AdaptiveTheme`, `AdaptiveButton`, `AdaptiveSwitch`, `AdaptiveSegmented`, `AdaptiveProgress`, `AdaptiveAlertDialog` | one API, HIG or Material |
| `DesignSystem` | `Auto`, `Hig`, `Material` |
| `isApplePlatform` | `true` on iOS |
| `resolveDesignSystem(choice, apple)` | resolves `Auto` (pure, testable) |
| `currentDesignSystem` | the design system in use (Auto resolved) |
| `LocalDesignSystem`, `ProvideDesignSystem(design) { }` | the raw choice and how to set it for a subtree |
| `HigLogic` | the pure logic behind the controls (segment hit-testing, slider values, swipe settling, sheet dismissal, Material alert buttons, month grid: `daysInMonth`, `isoDayOfWeek`, `monthGrid`, `shiftMonth`, chart curve: `monotoneTangents`, `scrubIndex`, `progressFraction`, `segmentedFits`…), tested on the JVM |

## Checking

```sh
./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest   # logic + screenshots + behavior, needs dl.google.com
./gradlew -PdesktopOnly=true :appkit-hig:compileTestKotlinDesktop                            # Maven Central only: compile only
```
Images land in `appkit-hig/build/screenshots/` (settings light/dark, scrolled under glass, glass panel, alert, adaptive Material vs HIG, and every tutorial).
`HigBehaviorTest` covers runtime behavior screenshots cannot show (idle sampling, sheet drag, swipe tap-to-close).
