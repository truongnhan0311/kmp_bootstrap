package kmp.bootstrap.appkit.hig

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import kmp.bootstrap.appkit.ThemeMode
import kmp.bootstrap.appkit.ui.A
import kmp.bootstrap.appkit.ui.AppButton
import kmp.bootstrap.appkit.ui.AppColors
import kmp.bootstrap.appkit.ui.AppTheme
import kmp.bootstrap.appkit.ui.AppTypography
import kmp.bootstrap.appkit.ui.ButtonVariant
import kmp.bootstrap.appkit.ui.Segmented
import kmp.bootstrap.appkit.ui.Spinner

/*
 * Adaptive: one screen, two design systems. Auto = HIG on iOS, appkit-ui (shadcn/Material 3) elsewhere.
 * Force one system for the whole app: `AdaptiveTheme(..., design = DesignSystem.Hig)`; or for a subtree: `ProvideDesignSystem(DesignSystem.Material) { }`.
 */

enum class DesignSystem { Auto, Hig, Material }

/** `true` on iOS (actual per platform). */
expect val isApplePlatform: Boolean

/** Resolves the real system: Auto → HIG on Apple platforms. A pure function, for tests. */
fun resolveDesignSystem(choice: DesignSystem, apple: Boolean = isApplePlatform): DesignSystem =
    if (choice == DesignSystem.Auto) (if (apple) DesignSystem.Hig else DesignSystem.Material) else choice

val LocalDesignSystem = staticCompositionLocalOf { DesignSystem.Auto }

/** The system in use (Auto resolved). */
val currentDesignSystem: DesignSystem @Composable @ReadOnlyComposable get() = resolveDesignSystem(LocalDesignSystem.current)

@Composable
fun ProvideDesignSystem(design: DesignSystem, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalDesignSystem provides design, content = content)

/**
 * Wraps both themes with ONE palette (generated from CSS by tools/shadcn-theme.mjs): AppTheme for shadcn/Material,
 * HigTheme with accent = that palette's `primary`. Adaptive* components pick per [design].
 */
@Composable
fun AdaptiveTheme(
    light: AppColors, dark: AppColors, mode: ThemeMode = ThemeMode.System, design: DesignSystem = DesignSystem.Auto,
    typography: AppTypography = AppTypography(), higTypography: HigTypography = HigTypography(),
    accessibility: HigAccessibility = HigAccessibility(), content: @Composable () -> Unit,
) {
    AppTheme(light, dark, mode, typography) {
        HigTheme(mode, accent = A.colors.primary, typography = higTypography, accessibility = accessibility) {
            ProvideDesignSystem(design, content)
        }
    }
}

/** Primary/secondary button: HIG Filled/Gray ↔ AppButton Default/Secondary. */
@Composable
fun AdaptiveButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true,
    destructive: Boolean = false, enabled: Boolean = true, fullWidth: Boolean = false,
) = when (currentDesignSystem) {
    DesignSystem.Hig -> HigButton(
        text, onClick, modifier, style = if (primary) HigButtonStyle.Filled else HigButtonStyle.Gray,
        size = HigButtonSize.Large, enabled = enabled, destructive = destructive, fullWidth = fullWidth,
    )
    else -> AppButton(
        text, onClick, modifier,
        variant = when { destructive -> ButtonVariant.Destructive; primary -> ButtonVariant.Default; else -> ButtonVariant.Secondary },
        enabled = enabled, fullWidth = fullWidth,
    )
}

@Composable
fun AdaptiveSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) =
    when (currentDesignSystem) {
        DesignSystem.Hig -> HigSwitch(checked, onCheckedChange, modifier, enabled)
        else -> Switch(checked, onCheckedChange, modifier, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = A.colors.primary))
    }

@Composable
fun AdaptiveSegmented(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    when (currentDesignSystem) {
        DesignSystem.Hig -> HigSegmentedControl(options, selectedIndex, onSelect, modifier, enabled)
        else -> Segmented(options.mapIndexed { i, s -> i to s }, selectedIndex, onSelect, modifier, enabled)
    }

@Composable
fun AdaptiveProgress(modifier: Modifier = Modifier, label: String? = null) =
    when (currentDesignSystem) {
        DesignSystem.Hig -> HigActivityIndicator(modifier)
        else -> Spinner(modifier, label)
    }

/** Alert: HigAlertDialog ↔ Material AlertDialog (Cancel → dismiss slot, every other action → confirm slot; none is dropped). */
@Composable
fun AdaptiveAlertDialog(visible: Boolean, onDismissRequest: () -> Unit, title: String, message: String? = null, actions: List<HigDialogAction>) {
    when (currentDesignSystem) {
        DesignSystem.Hig -> HigAlertDialog(visible, onDismissRequest, title, message, actions)
        else -> if (visible) {
            require(actions.isNotEmpty()) { "AdaptiveAlertDialog needs at least one action" }
            val (confirms, cancel) = HigLogic.materialAlertButtons(actions) { it.role == HigActionRole.Cancel }
            AlertDialog(
                onDismissRequest = onDismissRequest,
                title = { Text(title) },
                text = message?.let { { Text(it) } },
                // Several buttons: Material lays them out (Cancel included) in one wrapping row.
                confirmButton = {
                    confirms.forEach { a ->
                        TextButton({ a.onClick(); onDismissRequest() }) {
                            Text(a.label, color = when (a.role) { HigActionRole.Destructive -> A.colors.destructive; HigActionRole.Cancel -> A.colors.foreground; else -> A.colors.primary })
                        }
                    }
                },
                dismissButton = cancel?.let { c -> { TextButton({ c.onClick(); onDismissRequest() }) { Text(c.label, color = A.colors.foreground) } } },
            )
        }
    }
}
