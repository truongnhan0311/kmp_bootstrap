# appkit-ui

Material 3 components named and shaped like shadcn (Card, Button, Input, Badge, Alert…) with a theme generated from **the web CSS**, so web and app share one palette.
Depends on no other module. Adding a component: write a `@Composable` that only reads `A.colors` / `A.type`, never hard-coded colors.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-ui") }
```

New here? The step-by-step tutorials build complete screens: [UI 1 · first screen](tutorials/ui-01-first-screen.md), [UI 2 · sign-up form](tutorials/ui-02-signup-form.md),
[UI 3 · settings](tutorials/ui-03-settings.md), [UI 4 · server list](tutorials/ui-04-list.md), [UI 5 · data table](tutorials/ui-05-table.md),
[UI 6 · responsive layout](tutorials/ui-06-responsive.md), [UI 7 · dashboard](tutorials/ui-07-dashboard.md). Apple-style screens: [appkit-hig](hig.md).

## Theme from CSS

`tools/shadcn-theme.mjs` reads `--background`, `--primary`, `--muted-foreground`… (hex, rgb, hsl, the **oklch** of newer shadcn, nested `var()`)
and generates light/dark `AppColors`. Missing tokens fall back to a related token; if nothing fits it fails with a clear error. App-specific tokens (power zones, chart colors…)
go into `colors.extra("name")`. Run the generator tests: `node --test tools/*.test.mjs`.

<!-- snippet: ui-theme -->
```kotlin
// 1) generate colors from the web CSS (once, or whenever the colors change):
//    node tools/shadcn-theme.mjs ../web/src/index.css --package com.acme --name Acme --out src/commonMain/kotlin/com/acme/AcmeColors.kt
//    (shadcn default: :root is light, .dark is dark; for other CSS add --light "<selector>" --dark "<selector>")
// 2) wrap the app:
@Composable
fun AcmeApp(dark: AppColors, light: AppColors) {
    AppTheme(light = light, dark = dark, mode = ThemeMode.System) {      // System / Light / Dark
        LoginScreen()
    }
}
```
<!-- /snippet -->

## Layout like writing TSX

Compose is already declarative like TSX; the kit adds the familiar Tailwind/Bootstrap names so you need not remember `Arrangement`, `PaddingValues`…
The spacing scale is **1 unit = 4dp** (`p(4)` = 16dp, `gap = 3` = 12dp; `space(n)` converts). Every color comes from theme tokens, none hard-coded.

| React (TSX) | Compose (this kit) |
|---|---|
| `<div className="flex flex-col gap-3">` | `Stack(gap = 3) { … }` |
| `<div className="flex items-center gap-2">` | `Inline(gap = 2) { … }` (`spread = true` = `justify-between`) |
| `<div className="flex flex-wrap gap-2">` | `Wrap { … }` |
| `<div className="grid grid-cols-2 gap-3">` | `Grid(columns = 2) { cell { … }; cell { … } }` (`GridScope`) |
| `className="p-4 px-5 py-2 pt-2 pb-2 pl-2 pr-2"` | `Modifier.p(4).px(5).py(2).pt(2).pb(2).pl(2).pr(2)` |
| `className="w-full"` | `Modifier.wFull()` |
| `className="rounded-lg border bg-card"` | `Modifier.cardStyle()` or `.rounded(Radius.Lg).bgCard().bordered()` |
| `bg-background`, `bg-muted`, `bg-primary`, any color | `Modifier.bgBackground()`, `.bgMuted()`, `.bgPrimary()`, `.bgColor(c)` |
| `onClick` on a div | `Modifier.onTap(onClick)` (no-op when `null`) |
| `flex items-center justify-center` | `Center { … }` |
| `<Button variant="outline" size="sm">` | `AppButton("Save", onClick, variant = ButtonVariant.Outline, size = ButtonSize.Sm)` |
| `<Badge>`, `<Card>`, `<Input>`, `<Alert>` | `Badge`, `AppCard`, `AppField`, `AppAlert` |
| `<hr />`, `max-w-xl mx-auto` | `Divider()`, `Container(maxWidth = 640.dp)` |

<!-- snippet: ui-layout -->
```kotlin
@Composable
fun LayoutDemo() {
    Stack(gap = 4, modifier = Modifier.p(5)) {                       // flex-col gap-4 p-5
        Inline(gap = 2) { Badge("new"); Txt("Title") }                // flex items-center gap-2
        Grid(columns = 2, gap = 3) {                                  // grid grid-cols-2 gap-3
            cell { AppCard { Stat("Fitness", "43") } }
            cell { AppCard { Stat("Fatigue", "61") } }
        }
        Box(Modifier.p(3).cardStyle()) { Txt("A custom block that looks like a card") }   // p-3 rounded-lg border bg-card
        AppButton("Save", onClick = {}, variant = ButtonVariant.Outline, size = ButtonSize.Sm, fullWidth = true)
    }
}
```
<!-- /snippet -->

## Screen frame

`AppScaffold` (top bar + content + bottom bar; `TabItem` takes an `icon`) → `AppHeader` (title, back button, right action) → `Page` (scrolling column with padding) → `TabBar` (bottom tabs).
Taken from the Taper UI, so it matches how real apps build screens. Also `Section`, `SectionTitle`, `ListItem`, `EmptyState`. `NavHost` handles the system back button through `BackHandler`.

## Blocks (Bootstrap style)

Each block is a complete page section — pass data in, stack them inside `Page { }`. To change one, copy it (they are short).

| Block | For |
|---|---|
| `HeroBlock` | a big greeting + subtitle + action button |
| `StatGridBlock` (`StatItem`) | a grid of metric tiles (label + mono number) |
| `FeatureGridBlock` (`Feature`) | a grid of tappable shortcut / feature cards |
| `ListBlock` (`ListRow`) | a list inside a card, with separators and an empty state |
| `CtaBlock` | a call-to-action card with a primary border |
| `BadgesBlock` | a wrapping row of badges |

<!-- snippet: ui-blocks -->
```kotlin
@Composable
fun HomeWithBlocks() {
    Page {
        HeroBlock("Good morning", "What do you want to do today?", action = { AppButton("Start", onClick = {}) })
        StatGridBlock(title = "This week", items = listOf(StatItem("Workouts", "4"), StatItem("Fitness", "43")))
        ListBlock("Recent", items = listOf(ListRow("Morning ride", "1h13 · 32 km", trailing = "81 TSS")))
        CtaBlock("Connect a data source", "Workouts will sync automatically.", actionLabel = "Connect", onAction = {})
    }
}
```
<!-- /snippet -->

## Icons (SVG)

Icons are **`.svg` files**, never drawn by hand in code. `appkit-ui/icons/` ships the kit icons (home, list, search, user, users, settings, calendar, chart, trending-up, activity, heart, bell, lock, globe, share, log-out, plus, chevrons, check, x, arrow-left, sun, minus, trash, refresh, more…).
`tools/svg-to-kotlin.mjs` turns a folder of SVGs into an `AppIcons` object (`chevron-right.svg` → `AppIcons.ChevronRight`); the SVG reader (`SvgParser`, in `appkit-core`, tested)
turns path/line/polyline/polygon/circle/ellipse/rect into paths and `AppIcon` draws them in the theme color (`stroke="currentColor"`). Gradients, transforms, text and CSS are not supported (ignored, no exception).

**Adding your own icons** (Lucide, Heroicons, Feather, Tabler files work as is):

```sh
cp ~/Downloads/heart.svg appkit-ui/icons/
node tools/svg-to-kotlin.mjs appkit-ui/icons --package kmp.bootstrap.appkit.ui --out appkit-ui/src/commonMain/kotlin/kmp/bootstrap/appkit/ui/AppIcons.kt
# → AppIcons.Heart
```
An app with its own icon folder: run the script with the app's `--package` and `--object` (e.g. `--object MyIcons`) to keep them apart from the kit's.

<!-- snippet: ui-icons -->
```kotlin
@Composable
fun IconsDemo() {
    Inline(gap = 3) {
        AppIcon(AppIcons.Home)                                                  // 20dp, text color (icons are .svg files → AppIcons)
        AppIcon(AppIcons.Search, size = 24.dp, color = A.colors.primary)        // size and color
        AppButton("Add workout", onClick = {}, icon = AppIcons.Plus)            // button with an icon (same color as its text)
    }
    TabBar(listOf(TabItem("home", "Home", AppIcons.Home), TabItem("me", "Profile", AppIcons.User)), selected = "home") { }   // tabs with icons
    AppIcon("<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\"><path d=\"M5 12h14\"/></svg>")           // or any SVG as a string
}
```
<!-- /snippet -->

## 5-tab starter app (a starting point)

`StarterApp` combines the screen frame, icons and blocks with fake data in five tabs: **Home, Activity, Search, Profile, Settings** (one sample screen each).
**Copy `StarterHome.kt` (frame + navigation) and `StarterPages.kt` (pages) into your app, then replace the data.** No logic, no network calls.
Adding a tab = a new `StarterTab` value + a `when` branch in `StarterApp`; adding a child page = a new `StarterRoute`.

| Page | Function | Built from |
|---|---|---|
| Sign in, Sign up | `StarterLoginPage`, `StarterRegisterPage` | `HeroBlock`, `AppField`, `AppAlert`, `AppButton` (full screen, no header/tabs) |
| Home | `StarterHomeScreen` | `HeroBlock`, `StatGridBlock`, `FeatureGridBlock`, `ListBlock`, `CtaBlock` |
| Activity | `StarterActivitiesScreen` | `ScreenHeader`, `ListBlock` (with an empty state) |
| Search | `StarterSearchScreen` | `AppField`, `BadgesBlock`, `ListBlock`, `EmptyState` |
| Detail | `StarterDetailPage` | `HeroBlock`, `StatGridBlock`, `BarChart`, `ListBlock`, a notes box |
| Calendar | `StarterCalendarPage` | `Grid(columns = 7)` day cells with load dots, `ListBlock` for the selected day |
| Trends | `StarterTrendsPage` | `Segmented`, `LineChart`, `StatGridBlock`, `CtaBlock` |
| Profile, Settings | `StarterProfileScreen`, `StarterSettingsScreen` | `Avatar`, `Segmented`, `ListBlock` with chevrons |

**Sample data lives in ONE place:** `StarterData.Dummy` in `StarterData.kt` (`StarterUser`, `StarterActivity` workouts, metrics, calendar, charts, `StarterEffort` best efforts). Pages only read from `StarterData`;
to use real data build a `StarterData` from your API and pass `StarterApp(data = …)` — no page changes. The default is always fake data, no network.

Charts (`BarChart`, `LineChart` with `ChartSeries` in `Charts.kt`) only **draw** precomputed numbers; zooming or value scrubbing is up to the app.

<!-- snippet: ui-scaffold -->
```kotlin
@Composable
fun AppFrame(dark: AppColors, light: AppColors) {
    StarterHome(dark, light)        // full starter home: header + content (blocks) + bottom tabs — copy StarterHome.kt and replace the data
}
```
<!-- /snippet -->

## Components

Type conventions (changeable through `AppTypography`): `sans` for UI, `mono` for **every number**, `serif` for text written by people/AI. Short helpers: `Txt`, `Muted` (secondary text), `H1`–`H4`, `Gap`.

**Embedded fonts are the default** (`kitTypography()`, `Fonts.kt`): Inter for UI and prose, JetBrains Mono for numbers; subset to
Latin + Vietnamese (~830 KB, OFL, `appkit-ui/FONT-LICENSES.txt`). `AppTheme` applies them to both `AppTypography` and the Material type scale (`AppTypography.material()`), so
`Text("…")` without a style uses them too (`AppColors.toMaterial()` does the same for colors; `LocalAppColors`/`LocalAppTypography` hold the values behind `A`). **Do not go back to system fonts on iOS**: text drawn with system fonts once failed to load
(Taper) and once vanished entirely until the app was killed (Recam, 12/2026). For your own fonts pass `typography = AppTypography(sans = …)`.

Logs (comp `ui`): `text check` at launch and whenever the app calls `KitFonts.check("resume")` (call it when returning from the background), recording the width of a sample sentence
measured with the embedded and the system font (`embedded_w`, `system_w`, `same_as_system`); `text check failed` when the width is 0 or measuring throws;
`font file unreadable` when a font file is missing from the app bundle. If text vanishes while `text check` is fine, the problem is in drawing (GPU), not fonts.
iOS apps: fonts live in `<App>.app/compose-resources/…`, copied by the `embedAndSignAppleFrameworkForXcode` step (also with the binary kit).

<!-- snippet: ui-components -->
```kotlin
@Composable
fun LoginScreen() {
    ScreenHeader("Sign in", subtitle = "Use your account")               // title + subtitle
    AppCard {                                                            // shadcn card: card background, border
        AppField(label = "Email", value = "", onChange = {})             // numeric = true for number fields (mono digits)
        Gap(8)
        AppButton("Sign in", onClick = {})                               // variant: Default / Outline / Destructive / Ghost
        AppAlert("Wrong password", destructive = true)                   // error message
    }
    Badge("beta"); Stat("FTP", "250 W")                                  // small label, metric tile
}
```
<!-- /snippet -->

**Screenshots:** with Google Maven, `./gradlew :appkit-ui:desktopTest` captures the starter home (`HomeScreenshotTest`), each gallery section (`GalleryScreenshotTest`, light + dark) and every tutorial (`TutorialScreenshotTest`) into `appkit-ui/build/screenshots/`. With Maven Central only, only compilation works (`compileTestKotlinDesktop`).

## shadcn-style component set

Names and usage follow [shadcn/ui](https://ui.shadcn.com); names that clash with Material get an `App` prefix. Every color comes from theme tokens, and every built-in string
(Cancel, Close, Search, weekday/month names…) goes through `Language`, so en/vi/zh/es are covered. **See them all on a device:** call `ComponentGallery(today)` (last section).

| shadcn | Kit | | shadcn | Kit |
|---|---|---|---|---|
| Accordion | `Accordion` | | Input | `AppField`, `InputGroup` |
| Alert | `AppAlert` (`tone`, `title`, `icon`) | | Input Group | `InputGroup` |
| Alert Dialog | `ConfirmDialog` | | Input OTP | `CodeInput` |
| Aspect Ratio | `AspectRatio` | | Item | `SettingsRow`, `SettingsGroup` |
| Avatar | `Avatar`, `AvatarGroup`, `AsyncAvatar` | | Kbd | `Kbd` |
| Badge | `Badge(text, BadgeVariant)`, `StatusPill` | | Label / Field / Form | `FormField`, `rememberFormState()` |
| Button | `AppButton`, `AppIconButton` | | Pagination | `LoadMoreEffect`, `LoadMoreFooter` |
| Button Group | `ButtonGroup` (`GroupButton`) | | Popover / Hover Card | `Popover` |
| Calendar | `Calendar` | | Progress | `Progress`, `CircularProgress` |
| Card | `AppCard` + `CardHeader`/`CardTitle`/`CardDescription`/`CardFooter` | | Radio Group | `RadioGroup` |
| Carousel | `Carousel` | | Resizable | `TwoPane` |
| Chart | `BarChart`, `LineChart` | | Select | `Select` |
| Checkbox | `AppCheckbox` (null = partly checked) | | Separator | `Divider`, `VerticalDivider`, `TextDivider` |
| Collapsible | `Collapsible` | | Sheet / Drawer | `Sheet` |
| Combobox | `Combobox` | | Sidebar | `NavRail`, `AdaptiveNav` |
| Command | `SearchList` | | Skeleton | `Skeleton`, `SkeletonList` |
| Context Menu | `ContextMenuArea` | | Slider | `AppSlider`, `AppRangeSlider` |
| Data Table | `DataTable` | | Sonner / Toast | `toast()` + `Toaster()` |
| Date Picker | `DatePicker` | | Switch | `AppSwitch`, `SwitchField` |
| Dialog | `AppDialog` | | Table | `SimpleTable` |
| Dropdown Menu | `AppMenu`, `MoreMenu` | | Tabs / Toggle Group | `Tabs`, `Segmented` |
| Empty | `EmptyState` | | Textarea | `Textarea` |
| Spinner | `Spinner` | | Toggle | `Toggle` |
| Typography | `H1`, `H2`, `H3`, `H4`, `Lead`, `Blockquote`, `BulletList`, `InlineCode` | | Tooltip | `Tooltip` |

Extra for phones (not in shadcn): `PullToRefresh`, `SwipeActions`, `SearchBar`, `Fab`, `Stepper`, `StepDots`, `ImageViewer`,
`Adaptive`/`windowWidthOf` (`WindowWidth` breakpoints 600/840dp). Not provided: Breadcrumb, Menubar, Navigation Menu (web navigation; apps use `TabBar`/`NavHost`).

### Rows, buttons, badges, cards

<!-- snippet: ui-rows -->
```kotlin
@Composable
fun CameraSettings(name: String, onRename: () -> Unit, onRemove: () -> Unit) {
    var motion by remember { mutableStateOf(true) }
    SettingsGroup("Camera", footer = "Turn off motion detection to stop notifications.") {
        row("Name", value = name, icon = AppIcons.Home, onClick = onRename)         // onClick → chevron added
        switch("Motion detection", motion, { motion = it }, icon = AppIcons.Bell)     // tapping the row toggles too
        row("Remove camera", icon = AppIcons.Trash, destructive = true, chevron = false, onClick = onRemove)
    }
    Inline {
        StatusPill("Online", Tone.Success)                                           // colored dot + text
        Badge("Plan", BadgeVariant.Secondary)
        AppIconButton(AppIcons.Settings, "Camera settings", onClick = {})            // icon-only button: always has an accessibility label
    }
    AppCard {
        CardHeader("Plan", "Up to 4 viewers at once.", action = { Badge("Current", BadgeVariant.Outline) })
        CardFooter { AppButton("Renew", onClick = {}, size = ButtonSize.Sm) }
    }
}
```
<!-- /snippet -->

### Forms and validation

`rememberFormState()` replaces react-hook-form + zod: a field shows its error only after the user typed in it or pressed submit; `submit` runs only when every field is valid.
Full walk-through: [UI 2 · sign-up form](tutorials/ui-02-signup-form.md).

<!-- snippet: ui-forms -->
```kotlin
@Composable
fun RenameForm(onSave: (String, String) -> Unit) {
    val form = rememberFormState()
    val name = form.field("name", required = true)                                   // empty → "Required" (localized)
    val email = form.field("email") { if (it.isNotEmpty() && "@" !in it) "Invalid email" else null }
    Stack(gap = 4) {
        AppField("Camera name", name)                                                // errors show after typing or pressing Save
        AppField("Notification email", email, placeholder = "you@example.com")
        AppButton("Save", onClick = { form.submit { v -> onSave(v.getValue("name"), v.getValue("email")) } }, fullWidth = true)
    }
}

@Composable
fun MoreInputs() {
    var price by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    InputGroup(price, { price = it }, prefix = "$", suffix = "/month", numeric = true, placeholder = "0")
    Textarea("Note", note, { note = it }, maxLength = 200)                          // counts characters, cuts past the limit
    CodeInput(code, { code = it }, length = 6, onComplete = { /* send the code */ }, label = "Pairing code")   // pasting "12 34-56" works
}
```
<!-- /snippet -->

### Pickers, calendar

<!-- snippet: ui-pickers -->
```kotlin
@Composable
fun AlertOptions(today: LocalDate) {
    var on by remember { mutableStateOf(true) }
    var quality by remember { mutableStateOf("auto") }
    var level by remember { mutableFloatStateOf(0.6f) }
    var lang by remember { mutableStateOf<String?>("vi") }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    SwitchField("Notifications", on, { on = it }, description = "When motion is detected")
    AppCheckbox(true, {}, "Save clips")                                              // null = "partly selected"
    RadioGroup(listOf(Option("auto", "Automatic"), Option("hd", "Always HD")), quality, { quality = it })
    AppSlider(level, { level = it }, label = "Sensitivity", valueText = "${(level * 100).toInt()}%")
    Select(listOf(Option("vi", "Tiếng Việt"), Option("en", "English")), lang, { lang = it })   // short list
    Combobox(listOf("Asia/Ho_Chi_Minh", "Asia/Tokyo").map { Option(it, it) }, null, {}, title = "Time zone")   // long list, searchable
    DatePicker(day, { day = it }, today = today, max = today)                       // tap to open a calendar sheet
    Calendar(today, selected = day, onSelect = { day = it }, marked = setOf(today))  // dot = day with events
}
```
<!-- /snippet -->

### Dialogs, menus, toasts

`toast(…)` works from anywhere (also outside composables, e.g. in a ViewModel); ONE `Toaster()` at the app root is required for it to show.
Tooltips show on hover (desktop) or long press (phones): never put essential information only in a tooltip.

<!-- snippet: ui-overlays -->
```kotlin
@Composable
fun RemoveCameraButton(onRemove: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    AppButton("Remove camera", onClick = { ask = true }, variant = ButtonVariant.Destructive)
    ConfirmDialog(ask, "Remove camera?", "The camera will be removed from the list.", confirmLabel = "Remove", destructive = true,
        onConfirm = { onRemove(); toast("Camera removed", Tone.Success, actionLabel = "Undo", onAction = {}) },
        onDismiss = { ask = false })
}

@Composable
fun CameraRowMenu() {
    MoreMenu(listOf(                                                                 // "⋯" button opens the menu
        MenuItem("Rename", onClick = {}, icon = AppIcons.Settings),
        MenuSeparator,
        MenuItem("Remove", onClick = {}, icon = AppIcons.Trash, destructive = true),
    ))
    Tooltip("Notify on motion") { AppIconButton(AppIcons.Bell, "Notifications", onClick = {}) }
}

@Composable
fun AppRoot(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        content()
        Toaster()                                                                    // ONCE at the app root; toast("…") works from anywhere
    }
}
```
<!-- /snippet -->

### Display

<!-- snippet: ui-display -->
```kotlin
@Composable
fun HelpScreen(loading: Boolean, uploaded: Float?) {
    var tab by remember { mutableStateOf("faq") }
    Tabs(listOf("faq" to "FAQ", "contact" to "Contact"), tab, { tab = it }) { key ->
        if (key == "faq") Accordion(listOf(
            AccordionItem("No picture from the camera?") { Txt("Check the camera phone's Wi-Fi.") },
            AccordionItem("How do I change plans?") { Txt("Go to Account → Plan.") },
        )) else Txt("support@example.com")
    }
    if (loading) SkeletonList(rows = 3) else Progress(uploaded, label = "Uploading logs")   // null = unknown duration
    AspectRatio(16f / 9f) { /* video */ }
    Carousel(pageCount = 3) { page -> H3("Step ${page + 1}") }
}
```
<!-- /snippet -->

### Tables, search, paging

Search (`SearchList`, the `DataTable` filter, `searchFilter`) ignores case and accents (`foldText`), and every word of the query must match.
Full walk-throughs: [UI 4 · server list](tutorials/ui-04-list.md), [UI 5 · data table](tutorials/ui-05-table.md).

<!-- snippet: ui-data -->
```kotlin
data class CamRow(val name: String, val events: Int)

@Composable
fun CameraTable(cams: List<CamRow>, onOpen: (CamRow) -> Unit) {
    DataTable(cams, listOf(                                                          // filter box + tap a header to sort
        TableColumn("Camera", sortKey = { it.name }) { it.name },
        TableColumn("Events", numeric = true, sortKey = { it.events }) { "${it.events}" },
    ), onRowClick = onOpen)
    SearchList(cams, label = { it.name }, onSelect = onOpen)                         // typing "phong khach" finds "Phòng khách"
}

@Composable
fun EventFeed(events: List<String>, loading: Boolean, hasMore: Boolean, loadMore: () -> Unit) {
    val state = rememberLazyListState()
    LoadMoreEffect(state, loading, hasMore, onLoadMore = loadMore)                   // near the end → next page (never twice)
    LazyColumn(state = state) {
        items(events) { SettingsRow(it) }
        item { LoadMoreFooter(loading, hasMore, loadMore) }
    }
}
```
<!-- /snippet -->

### Phones and layout by screen size

<!-- snippet: ui-mobile -->
```kotlin
@Composable
fun CamerasScreen(cams: List<CamRow>, refreshing: Boolean, onRefresh: () -> Unit, onDelete: (CamRow) -> Unit) {
    var tab by remember { mutableStateOf("home") }
    var query by remember { mutableStateOf("") }
    val tabs = listOf(TabItem("home", "Home", AppIcons.Home), TabItem("me", "Account", AppIcons.User))
    AdaptiveNav(tabs, tab, onSelect = { tab = it }) {                                // phone: bottom tabs · wide: side rail
        Box(Modifier.fillMaxSize()) {
            PullToRefresh(refreshing, onRefresh) {
                LazyColumn {
                    item { SearchBar(query, { query = it }) }
                    items(searchFilter(cams, query) { it.name }) { cam ->
                        SwipeActions(end = listOf(SwipeAction("Delete", AppIcons.Trash, Tone.Danger) { onDelete(cam) })) {
                            SettingsRow(cam.name, subtitle = "${cam.events} events", onClick = {})
                        }
                    }
                }
            }
            Fab(AppIcons.Plus, "Add camera", onClick = {}, Modifier.align(Alignment.BottomEnd).p(4))
        }
    }
}

@Composable
fun ListDetail(list: @Composable () -> Unit, detail: @Composable () -> Unit) {
    Adaptive(compact = { list() }, expanded = { TwoPane(first = list, second = detail) })   // like responsive CSS
}
```
<!-- /snippet -->

### Gallery

<!-- snippet: ui-gallery -->
```kotlin
@Composable
fun DevMenuGallery(today: LocalDate) {
    ComponentGallery(today)                                                          // every component, light/dark from AppTheme
}
```
<!-- /snippet -->

**Not verified on real devices:** gestures (swipe rows, pull to refresh, pinch zoom, long press), the soft keyboard with `CodeInput`, `Sheet` on iOS, OS accessibility services.
Logic has JVM tests (`ComponentLogicTest`); drawing has desktop screenshots (`GalleryScreenshotTest`, `TutorialScreenshotTest`).

## QrImage

Draws a `QrCode` (appkit-core). Black on white even in dark mode because many scanners cannot read inverted codes; a 4-module quiet zone as the standard requires.

<!-- snippet: ui-qr -->
```kotlin
@Composable
fun InviteQr(inviteUrl: String) {
    QrImage(inviteUrl, size = 220.dp, description = "Camera invite code")   // black on white even in dark mode
}
```
<!-- /snippet -->

## API reference: helpers and types

The tables above cover the components. These are the remaining public names (state holders, pure functions behind the components, and types).
`tools/docs-coverage.test.mjs` fails when a public name of `appkit-ui` is missing from this page.

| Name | What it is |
|---|---|
| `Loadable` (`Loading`, `Failed(message)`, `Ready(value)`), `LoadableView(state, onRetry) { }` | loading/error/content state for any screen that calls an API, and the view that draws it |
| `FormState`, `FieldState` | the state behind `rememberFormState()`: `field`, `submit`, `values`, `errors`, `isValid`; per field `value`, `error`, `onChange`, `touched` |
| `SettingsScope` | `row`, `switch`, `item` inside `SettingsGroup` |
| `GroupButton(label, onClick, icon, enabled)` | one button of a `ButtonGroup` |
| `MenuEntry`, `MenuItem`, `MenuSeparator`, `MenuLabel` | menu entries for `AppMenu`/`MoreMenu`/`ContextMenuArea` |
| `ToastQueue`, `Toasts`, `ToastItem` | the toast queue (`show`, `dismiss`, `clear`), the default shared queue, one toast |
| `toneColor(tone)` | the theme color of a `Tone` |
| `ChartSeries(name, values, color)` | one line of a `LineChart` |
| `Feature(title, description, onClick, icon)` | one card of a `FeatureGridBlock` |
| `TableSort(column, ascending)`, `tableView(rows, columns, sort, query)`, `fitColumns(widths, available)` | table sorting state, the pure filter + sort, column widths that fit |
| `foldText(text)` | lowercase without accents (search key) |
| `shouldLoadMore(lastVisible, total, loading, hasMore, threshold)` | the pure rule behind `LoadMoreEffect` |
| `toggleOpen(current, index, open, multiple)` | the pure rule behind `Accordion` |
| `swipeSnap(offset, startWidth, endWidth)` | where a `SwipeActions` row settles after release |
| `WindowWidth`, `windowWidthOf(width)` | `Compact` < 600dp ≤ `Medium` < 840dp ≤ `Expanded` |
| `anchoredOffset(anchor, window, popup, gap, above)` | where a popover goes: aligned to its anchor, flipped when there is no room, kept in the window |
| `DateRange(start, end)`, `nextRange(current, tapped)` | a date range and the two-tap range selection rule |
| `daysInMonth`, `monthCells`, `monthTitle` | calendar grid helpers (weeks start on Monday) |
| `cleanCode(raw, length, allowed, upper)` | the cleanup behind `CodeInput` (pasting "12 34-56" → "123456") |
| `AsyncAvatar(name, url, fetch, size)`, `ImageCache`, `decodeImage(bytes)` | avatar loaded from the network (see [session.md](session.md#avatars-from-the-network)), its decoded-image cache, byte decoding |
| `PasswordResetPage`, `PasswordResetFlow` | ready-made forgotten-password screen and its UI-free logic (see [session.md](session.md#forgotten-password)) |
| `GalleryBlock(section, today)`, `GallerySection` | one section of `ComponentGallery` |
| `StarterUser`, `StarterActivity`, `StarterEffort` | the sample data types of `StarterData` |
| `LocalAppColors`, `LocalAppTypography`, `AppColors.toMaterial()`, `AppTypography.material()` | the theme values behind `A` and their Material equivalents |
| `BackHandler(enabled) { }` | handles the system back button (Android) |
| `space(n)` | spacing scale: `n` × 4dp |
