# HIG 6 · Building your own Liquid Glass control

**You will build:** a floating glass "now playing" bar over album art with a glass button inside; readable text on a brand color; respecting Reduce Transparency.

**Uses:** `rememberHigBackdrop`, `HigBackdrop`, `Modifier.higBackdropSource`, `GlassSurface`, `GlassStyle`, `LocalHigBackdrop`, `Modifier.liquidGlass`, `LocalHigContentColor`, `readableOn`, `contrastRatio`, `relativeLuminance`, `HigAccessibility`.

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-hig-glass -->
```kotlin
/** A floating glass "now playing" bar over album art — built from GlassSurface + a glass button. */
@Composable
fun NowPlaying(cover: Brush, title: String, playing: Boolean, onToggle: () -> Unit) {
    val backdrop = rememberHigBackdrop()
    Box(Modifier.fillMaxSize()) {
        // Source: everything behind the glass. The glass must be a SIBLING of the source, never inside it.
        Box(Modifier.fillMaxSize().higBackdropSource(backdrop).background(cover))
        GlassSurface(
            Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().height(72.dp),
            shape = RoundedCornerShape(36.dp), backdrop = backdrop,
            style = GlassStyle(blur = 24.dp, refraction = 0.06f),       // a bit more blur and lensing than the default
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                HigText(title, Modifier.weight(1f), style = H.type.headline, maxLines = 1)   // text color follows the background
                // A glass button inside a glass surface: provide LocalHigBackdrop so it also sees the album art.
                androidx.compose.runtime.CompositionLocalProvider(LocalHigBackdrop provides backdrop) {
                    HigIconButton(if (playing) AppIcons.Minus else AppIcons.Plus, onClick = onToggle,
                        contentDescription = if (playing) "Pause" else "Play")
                }
            }
        }
    }
}

/** A brand color as a button background: pick readable black/white text and check WCAG contrast first. */
fun brandButtonColors(brand: Color): Pair<Color, Double> {
    val text = readableOn(brand)
    return text to contrastRatio(text, brand)         // ≥ 4.5 for body text, ≥ 3 for large/bold text
}

/** The user turned on "Reduce Transparency" (iOS) → glass becomes solid. The app reads the OS setting and passes it in. */
@Composable
fun AccessibleRoot(reduceTransparency: Boolean, content: @Composable () -> Unit) {
    HigTheme(accessibility = HigAccessibility(reduceTransparency = reduceTransparency), content = content)
}
```
<!-- /snippet -->

## Step by step

1. Glass blurs **a picture of the content behind it**: mark that content with `Modifier.higBackdropSource(backdrop)`.
2. The glass must be a **sibling** of the source (same `Box`), never inside it.
3. `GlassSurface(backdrop = …)` draws blur, slight magnification (lensing), saturation, a bright rim and a shadow. Tune with `GlassStyle(blur, refraction, saturation, rimWidth, shadowElevation, sheen)`.
4. Text and icons inside use `LocalHigContentColor` (the default of `HigText`/`HigIcon`): it switches between black and white with the backdrop brightness. The glass re-samples only when the backdrop redraws or the glass moves (at most ~3 times a second while scrolling); an idle screen costs nothing.
5. A glass button inside a glass surface: provide `LocalHigBackdrop provides backdrop` so it sees the backdrop too.
6. For other custom controls: `Modifier.liquidGlass(shape, backdrop, tint)`.
7. Brand color under text: `readableOn(brand)` picks black or white; `contrastRatio` ≥ 4.5 for body text (WCAG AA).
8. `HigTheme(accessibility = HigAccessibility(reduceTransparency = true))` → glass becomes solid. The app reads the OS setting and passes it in (the kit does not read it yet).

## Common mistakes

- Glass inside the source → only the tint is drawn (no recursion); it looks like a flat panel.
- Android below 12 (API 31) has no blur: glass is a nearly opaque panel. Never rely on blur alone for legibility.
- Many stacked glass layers cost GPU time; keep glass for floating bars and buttons, not as a background for whole lists.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest --tests '*HigTutorialTest*' (glass, glassReduced, brandColorsAreReadable) and HigBehaviorTest.glassSamplesBackgroundOnlyWhenItChanges`.
- Images (light + dark): `appkit-hig/build/screenshots/tut-hig-glass-*.png`, `tut-hig-glass-reduced-*.png`.

[← All tutorials](README.md)
