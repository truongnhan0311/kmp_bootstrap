# UI 6 · One app for phone, tablet and desktop

**You will build:** a mail app: one column + bottom tabs on phones, two panes + side rail on wide screens, and a product grid whose column count follows the width.

**Uses:** `AdaptiveNav`, `TabItem`, `Adaptive`, `TwoPane`, `WindowWidth`, `windowWidthOf`, `Container`, `Grid`/`GridScope.cell`.

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-ui-responsive -->
```kotlin
@Composable
fun MailApp(folders: List<String>, messages: (String) -> List<String>) {
    var folder by remember { mutableStateOf(folders.first()) }
    var open by remember { mutableStateOf<String?>(null) }
    val list: @Composable () -> Unit = {
        LazyColumn { items(messages(folder)) { m -> SettingsRow(m, onClick = { open = m }) } }
    }
    val detail: @Composable () -> Unit = {
        Page { open?.let { H3(it); Txt("Message body…") } ?: EmptyState("Select a message") }
    }
    val tabs = folders.map { TabItem(it, it, AppIcons.Home) }
    AdaptiveNav(tabs, folder, onSelect = { folder = it; open = null }) {   // phone: bottom tabs · tablet/desktop: side rail
        Adaptive(
            compact = { if (open == null) list() else detail() },        // narrow: one column, opening a message replaces the list
            expanded = { TwoPane(first = list, second = detail) },       // wide: two columns with a draggable divider
        )
    }
}

/** Decide by width yourself (like CSS breakpoints): Compact < 600dp ≤ Medium < 840dp ≤ Expanded. */
@Composable
fun ProductGrid(products: List<String>) {
    BoxWithConstraints {
        val columns = when (windowWidthOf(maxWidth)) { WindowWidth.Compact -> 2; WindowWidth.Medium -> 3; WindowWidth.Expanded -> 4 }
        Container {                                                     // at most 640dp wide, centered
            Grid(columns) { products.forEach { p -> cell { AppCard { Txt(p) } } } }
        }
    }
}
```
<!-- /snippet -->

## Step by step

1. `AdaptiveNav(tabs, selected, onSelect) { }`: bottom tab bar when narrow, side navigation rail when wide.
2. `Adaptive(compact = …, medium = …, expanded = …)` picks a layout by width (like CSS breakpoints); without `medium`, medium widths use `expanded`.
3. `TwoPane(first, second, ratio)` shows two panes with a draggable divider (`resizable = false` to lock it).
4. Decide yourself: `BoxWithConstraints { windowWidthOf(maxWidth) }` → `Compact` < 600dp ≤ `Medium` < 840dp ≤ `Expanded`.
5. `Container(maxWidth = 640.dp)` keeps content from stretching on large screens; `Grid(columns) { cell { } }` makes an even grid.

## Common mistakes

- Reading the whole screen width instead of the available width → wrong in split-screen. Use `BoxWithConstraints` as above.
- Keeping the "open message" state inside the list pane → lost when the layout changes (rotation). Keep it in the parent like `open`.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-ui:desktopTest --tests '*TutorialScreenshotTest*' (mailPhone, mailTablet, productGrid)`.
- Images (light + dark): `appkit-ui/build/screenshots/tut-mail-phone-*.png`, `tut-mail-tablet-*.png`, `tut-grid-*.png`.

[← All tutorials](README.md)
