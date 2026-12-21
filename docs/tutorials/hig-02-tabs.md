# HIG 2 · A multi-tab app with a floating glass tab bar

**You will build:** a photos app with the iOS 26 floating glass tab bar (number badge, separate search button) and a grid that scrolls under the glass.

**Uses:** `HigTabBar`, `HigTab`, `HigBadge`, `HigIconButton`, `HigScaffold(background)`, `LazyVerticalGrid`.

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-hig-tabs -->
```kotlin
enum class PhotoTab { Library, Albums, Search }

@Composable
fun PhotosApp(photos: List<Color>, unseen: Int) {
    var tab by remember { mutableStateOf(PhotoTab.Library) }
    HigScaffold(
        topBar = { HigNavigationBar(if (tab == PhotoTab.Library) "Library" else "Albums") },
        bottomBar = {
            HigTabBar(
                tabs = listOf(HigTab("Library", AppIcons.Home, badge = unseen), HigTab("Albums", AppIcons.Calendar)),
                selected = tab.ordinal.coerceAtMost(1), onSelect = { tab = PhotoTab.entries[it] },
                accessory = { HigIconButton(AppIcons.Search, onClick = { tab = PhotoTab.Search }, contentDescription = "Search") },
            )
        },
        background = H.colors.background,
    ) { padding ->
        // Photos scroll UNDER the glass tab bar: the glass blurs exactly the part beneath it.
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            items(photos) { c -> Box(Modifier.aspectRatio(1f).padding(1.dp).background(c)) }
        }
    }
}
```
<!-- /snippet -->

## Step by step

1. `HigTabBar(tabs, selected, onSelect, accessory)`: a floating glass capsule; a bright pill springs to the selected tab; `badge > 0` shows a red badge.
2. `accessory` is a separate round glass button on the right (Search in iOS Photos/Music).
3. Pass the scaffold `padding` to the grid's `contentPadding`: photos scroll under the tab bar and the glass blurs exactly what is beneath it.
4. `HigScaffold(background = H.colors.background)` for a photo page (white/black) instead of the grey grouped background.

## Common mistakes

- Wrapping the grid in a `Column` with `verticalScroll` → no laziness, slow. Use `LazyVerticalGrid` directly.
- Placing your own glass (`GlassSurface`) **inside** the scaffold content → nothing to blur (the backdrop is removed inside the source). Use `topBar`/`bottomBar`.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest --tests '*HigTutorialTest*' (tabs)`.
- Images (light + dark): `appkit-hig/build/screenshots/tut-hig-tabs-{light,dark}.png`.

[← All tutorials](README.md)
