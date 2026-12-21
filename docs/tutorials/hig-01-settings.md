# HIG 1 · An iPhone-style settings screen

**You will build:** a settings screen whose large title collapses into the bar on scroll, a glass back button, iOS 26 grouped rows and every kind of control.

**Uses:** `HigTheme`, `HigScaffold`, `HigNavigationBar`, `HigBackButton`, `rememberLargeTitleCollapse`, `HigLargeTitle`, `higSection` (`row`, `item`), `HigSwitch`, `HigSegmentedControl`, `HigSlider`, `HigStepper`, `HigTextField`, `SystemColors`.

**Before you start:** wrap the screen in `HigTheme` (or `AdaptiveTheme`, see HIG 5).

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-hig-settings -->
```kotlin
@Composable
fun NoteSettings(onBack: () -> Unit) {
    val list = rememberLazyListState()
    val collapse by rememberLargeTitleCollapse(list)        // 0 = large title showing · 1 = collapsed into the bar
    var sync by remember { mutableStateOf(true) }
    var fontSize by remember { mutableFloatStateOf(0.5f) }
    var keepDays by remember { mutableStateOf(30.0) }
    var sort by remember { mutableIntStateOf(0) }
    var signature by remember { mutableStateOf("") }

    HigScaffold(
        topBar = {
            HigNavigationBar("Notes", collapse = collapse,
                leading = { HigBackButton(onBack, contentDescription = "Back") })
        },
    ) { padding ->
        LazyColumn(state = list, contentPadding = padding) {   // padding = bar height: content scrolls under the glass
            item { HigLargeTitle("Notes") }                    // must be the FIRST item to collapse correctly
            higSection(key = "sync", header = "SYNC", footer = "Notes are saved to the server when online.") {
                row("Sync", icon = AppIcons.Refresh, iconBackground = SystemColors.green.light,
                    trailing = { HigSwitch(sync, { sync = it }) })
                row("Account", icon = AppIcons.User, iconBackground = SystemColors.blue.light,
                    value = "ann@example.com", chevron = true, onClick = {})
            }
            higSection(key = "view", header = "DISPLAY") {
                item { Box(Modifier.padding(16.dp)) { HigSegmentedControl(listOf("Newest", "Title", "Edited"), sort, { sort = it }) } }
                item { Column(Modifier.padding(16.dp)) { HigText("Text size"); HigSlider(fontSize, { fontSize = it }, steps = 4) } }
                row("Keep deleted notes", subtitle = "${keepDays.toInt()} days",   // with `trailing`, `value` is hidden: use subtitle
                    trailing = { HigStepper(keepDays, { keepDays = it }, range = 7.0..90.0, step = 7.0,
                        decreaseLabel = "7 days less", increaseLabel = "7 days more") })
            }
            higSection(key = "sign", header = "SIGNATURE") {
                item { HigTextField(signature, { signature = it }, placeholder = "Sent from my iPhone", label = "Signature") }
            }
            higSection(key = "danger") {
                row("Delete all notes", destructive = true, onClick = {})
            }
        }
    }
}
```
<!-- /snippet -->

## Step by step

1. `HigScaffold` lets content run **under** the top/bottom glass bars and passes `padding` = bar heights: put it in the `LazyColumn`'s `contentPadding`.
2. `rememberLargeTitleCollapse(listState)` gives a 0..1 collapse; `HigLargeTitle` must be the first item, and `HigNavigationBar(collapse = …)` fades in the small title.
3. `higSection(key, header, footer) { row(...) }` inside a `LazyColumn` (long lists); `HigSection { }` for short columns.
4. `row(icon, iconBackground)` draws the rounded colored icon tile of iOS Settings; system colors are `SystemColors.<color>.light/.dark` or `H.colors.system.<color>`.
5. `trailing` replaces the right side (switch, stepper). With `trailing`, `value` is not shown: put the value in `subtitle`.
6. The stepper takes `decreaseLabel`/`increaseLabel` for screen readers.

## Common mistakes

- Forgetting `contentPadding = padding` → the first row sits under the navigation bar and cannot be tapped.
- Putting `HigLargeTitle` after another item → the title does not collapse correctly.
- Hard-coding user-facing text in the kit: labels ("Back"…) are parameters; apps pass their own localized strings.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest --tests '*HigTutorialTest*' (settings)`.
- Images (light + dark): `appkit-hig/build/screenshots/tut-hig-settings-{light,dark}.png`.

[← All tutorials](README.md)
