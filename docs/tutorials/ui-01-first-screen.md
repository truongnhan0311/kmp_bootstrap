# UI 1 · Your first screen

**You will build:** an app root with a theme generated from CSS, and a page with a header, a card, buttons and a toast.

**Uses:** `AppTheme`, `Toaster`/`toast`, `Page`, `ScreenHeader`, `Stack`, `Inline`, `AppCard`, `CardHeader`, `CardFooter`, `AppButton`, `StatusPill`, `Muted`.

**Before you start:** light/dark `AppColors`: `node tools/shadcn-theme.mjs index.css --package com.acme.ui --name Acme --out AcmeColors.kt` (see [ui.md](../ui.md#theme-from-css)).

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-ui-first-screen -->
```kotlin
/** App root: theme (colors generated from CSS) + the place where toasts appear. Call it ONCE from `App()`. */
@Composable
fun ShopApp(light: AppColors, dark: AppColors, mode: ThemeMode = ThemeMode.System) {
    AppTheme(light = light, dark = dark, mode = mode) {
        Box(Modifier.fillMaxSize().bgBackground()) {
            ShopHome()
            Toaster()                                   // toast("…") from anywhere shows up here
        }
    }
}

@Composable
fun ShopHome() {
    var count by remember { mutableStateOf(0) }
    Page {                                              // scrolling column, 20dp side padding (safe area: put it in AppScaffold)
        ScreenHeader("Shop", subtitle = "3 new orders today")
        Stack(gap = 3) {                                // like `flex flex-col gap-3`
            AppCard {
                CardHeader("Cart", "$count items")
                CardFooter {
                    AppButton("Add", onClick = { count++; toast("Added to cart", Tone.Success) }, size = ButtonSize.Sm)
                    AppButton("Clear", onClick = { count = 0 }, variant = ButtonVariant.Ghost, size = ButtonSize.Sm, enabled = count > 0)
                }
            }
            Inline(spread = true) {                     // like `flex justify-between items-center`
                Muted("Status")
                StatusPill(if (count > 0) "In stock" else "Empty", if (count > 0) Tone.Success else Tone.Neutral)
            }
        }
    }
}
```
<!-- /snippet -->

## Step by step

1. `AppTheme(light, dark, mode)` sets colors and type (embedded Inter font) for every component inside; `mode = ThemeMode.System` follows the device.
2. Put `Toaster()` **once** at the root, inside a full-screen `Box`. Then `toast("…")` works from anywhere, even outside Compose.
3. `Page { }` is a scrolling column with 20dp side padding (`padding = 5` × 4dp) and 16dp between blocks. Non-scrolling screen: `Page(scroll = false)`. `Page` does not add safe-area insets (notch, navigation bar): put it inside `AppScaffold` or add `Modifier.safeDrawingPadding()` at the root.
4. `Stack(gap = 3)` / `Inline(spread = true)` mirror Tailwind's `flex-col gap-3` / `flex justify-between`; `gap` is in 4dp steps.
5. Buttons: `variant` (Default, Secondary, Outline, Destructive, Ghost, Link), `size` (Sm, Md, Lg), `enabled`, `busy` (spinner, blocks taps), `fullWidth`.

## Common mistakes

- Calling `Toaster()` on several screens → duplicate toasts. Root only.
- Wrapping `AppTheme` in another `MaterialTheme` is redundant: `AppTheme` already builds one from `AppColors.toMaterial()`.
- A `Page` inside a `LazyColumn` (or the reverse) → "nested scroll" crash. For long lists use `LazyColumn` instead of `Page`.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-ui:desktopTest --tests '*TutorialScreenshotTest*' (firstScreen)`.
- Images (light + dark): `appkit-ui/build/screenshots/tut-first-screen-{light,dark}.png`.

[← All tutorials](README.md)
