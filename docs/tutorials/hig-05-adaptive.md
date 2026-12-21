# HIG 5 · One codebase, two designs (iOS and Android)

**You will build:** a checkout screen that is Apple-styled on iOS and shadcn/Material on Android/desktop, with one brand palette.

**Uses:** `AdaptiveTheme`, `DesignSystem`, `currentDesignSystem`, `resolveDesignSystem`, `ProvideDesignSystem`, `LocalDesignSystem`, `isApplePlatform`, `AdaptiveButton`, `AdaptiveSwitch`, `AdaptiveSegmented`, `AdaptiveProgress`, `AdaptiveAlertDialog`.

**Before you start:** depend on `appkit-hig` (it brings `appkit-ui`).

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-hig-adaptive -->
```kotlin
/** One screen for every platform: Apple design on iOS, shadcn/Material on Android/desktop, one color palette. */
@Composable
fun CheckoutApp(light: AppColors, dark: AppColors, mode: ThemeMode = ThemeMode.System, design: DesignSystem = DesignSystem.Auto) {
    AdaptiveTheme(light = light, dark = dark, mode = mode, design = design) { Checkout() }
}

@Composable
fun Checkout() {
    var express by remember { mutableStateOf(false) }
    var payment by remember { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf(false) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Parts that differ a lot: branch on the active design system.
        when (currentDesignSystem) {
            DesignSystem.Hig -> HigSection(header = "DELIVERY") {
                row("Express", subtitle = "Within 2 hours", trailing = { AdaptiveSwitch(express, { express = it }) })
            }
            else -> SettingsGroup("Delivery") { switch("Express", express, { express = it }, subtitle = "Within 2 hours") }
        }
        // Parts that are the same: Adaptive* components pick the right one.
        AdaptiveSegmented(listOf("Card", "Wallet", "Cash"), payment, { payment = it })
        AdaptiveButton("Place order", onClick = { ask = true }, fullWidth = true)
        AdaptiveButton("Keep shopping", onClick = {}, primary = false, fullWidth = true)
    }
    AdaptiveAlertDialog(ask, { ask = false }, "Place order?", "Total $25.00", actions = listOf(
        HigDialogAction("Cancel", HigActionRole.Cancel) {},
        HigDialogAction("Order", HigActionRole.Preferred) { /* send the order */ },
    ))
}

/** Force one design system for a subtree — e.g. preview both side by side in an internal gallery. */
@Composable
fun CheckoutBothWays() {
    Row {
        Box(Modifier.weight(1f)) { ProvideDesignSystem(DesignSystem.Hig) { Checkout() } }
        Box(Modifier.weight(1f)) { ProvideDesignSystem(DesignSystem.Material) { Checkout() } }
    }
}
```
<!-- /snippet -->

## Step by step

1. `AdaptiveTheme(light, dark, mode, design)` wraps both `AppTheme` and `HigTheme`; the HIG accent is the palette's `primary`.
2. `design = DesignSystem.Auto` (default): HIG on iOS (`isApplePlatform`), Material elsewhere. `Hig`/`Material` force one.
3. Shared parts use `Adaptive*` components, which pick the right look.
4. Parts that differ a lot branch on `when (currentDesignSystem)`.
5. `AdaptiveAlertDialog` on Material: the `Cancel` action goes to the dismiss slot and **every** other action to the confirm slot, in order; a lone Cancel is the single button.
6. `ProvideDesignSystem(DesignSystem.Material) { }` forces a design for a subtree: preview both side by side, or keep one Android-style screen on iOS.

## Common mistakes

- Calling `HigButton` directly in a shared screen → Android gets iOS buttons too. Use `AdaptiveButton` or branch.
- Reading `LocalDesignSystem.current` directly → you get `Auto`. Use `currentDesignSystem` (Auto resolved).

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest --tests '*HigTutorialTest*' (adaptiveHig, adaptiveMaterial, adaptiveSideBySide)`.
- Images (light + dark): `appkit-hig/build/screenshots/tut-hig-adaptive-{hig,material,both}-*.png`.

[← All tutorials](README.md)
