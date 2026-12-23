package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kmp.bootstrap.appkit.ThemeMode

/** Apple's Dynamic Type scale (the default "Large" size). [family] = SF on iOS when left `Default`. */
@Immutable
data class HigTypography(val family: FontFamily = FontFamily.Default) {
    private fun s(size: Int, line: Int, w: FontWeight = FontWeight.Normal, tracking: Float = 0f) =
        TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = tracking.sp)

    val largeTitle = s(34, 41, FontWeight.Bold, 0.4f)
    val title1 = s(28, 34, FontWeight.Bold, 0.38f)
    val title2 = s(22, 28, FontWeight.Bold, -0.26f)
    val title3 = s(20, 25, FontWeight.SemiBold, -0.45f)
    val headline = s(17, 22, FontWeight.SemiBold, -0.43f)
    val body = s(17, 22, tracking = -0.43f)
    val callout = s(16, 21, tracking = -0.31f)
    val subheadline = s(15, 20, tracking = -0.23f)
    val footnote = s(13, 18, tracking = -0.08f)
    val caption1 = s(12, 16)
    val caption2 = s(11, 13, tracking = 0.06f)
}

/** Standard corner radii (Apple uses "continuous" corners; Compose 1.8 has none — plain rounded corners, a tiny difference). */
object HigShapes {
    val small = RoundedCornerShape(8.dp)
    val medium = RoundedCornerShape(12.dp)
    val large = RoundedCornerShape(16.dp)
    val section = RoundedCornerShape(26.dp)      // iOS 26 inset-grouped
    val dialog = RoundedCornerShape(34.dp)       // iOS 26 alert
    val sheet = RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp)
    val capsule = RoundedCornerShape(50)
}

/** Accessibility settings that affect drawing: reduce transparency (glass → solid), increase contrast, reduce motion. */
@Immutable
data class HigAccessibility(val reduceTransparency: Boolean = false, val highContrast: Boolean = false, val reduceMotion: Boolean = false)

val LocalHigColors = staticCompositionLocalOf { higColors(dark = false) }
val LocalHigTypography = staticCompositionLocalOf { HigTypography() }
val LocalHigAccessibility = staticCompositionLocalOf { HigAccessibility() }

/** The current text/icon color inside a control (glass buttons follow the backdrop brightness). */
val LocalHigContentColor = compositionLocalOf { higColors(dark = false).label }

/** Shortcut: `H.colors.accent`, `H.type.body`, `H.a11y.reduceTransparency`. */
object H {
    val colors: HigColors @Composable @ReadOnlyComposable get() = LocalHigColors.current
    val type: HigTypography @Composable @ReadOnlyComposable get() = LocalHigTypography.current
    val a11y: HigAccessibility @Composable @ReadOnlyComposable get() = LocalHigAccessibility.current
}

/**
 * Wraps a screen in Apple HIG styling.
 *
 * - [accent] = `null` → systemBlue. For one palette across web/app: wrap in `AppTheme` and pass `A.colors.primary`.
 * - [accessibility]: the app reads it from the OS and passes it in (the kit does not read it yet — see docs/hig.md).
 */
@Composable
fun HigTheme(
    mode: ThemeMode = ThemeMode.System,
    accent: androidx.compose.ui.graphics.Color? = null,
    typography: HigTypography = HigTypography(),
    accessibility: HigAccessibility = HigAccessibility(),
    content: @Composable () -> Unit,
) {
    val dark = when (mode) { ThemeMode.Dark -> true; ThemeMode.Light -> false; ThemeMode.System -> isSystemInDarkTheme() }
    val colors = higColors(dark, accent, accessibility.highContrast)
    CompositionLocalProvider(
        LocalHigColors provides colors,
        LocalHigTypography provides typography,
        LocalHigAccessibility provides accessibility,
        LocalHigContentColor provides colors.label,
        LocalTextSelectionColors provides TextSelectionColors(colors.accent, colors.accent.copy(alpha = 0.3f)),
        content = content,
    )
}

/** Standard HIG spacing/heights. */
object HigMetrics {
    val minTouch: Dp = 44.dp                   // minimum touch target
    val margin: Dp = 16.dp                     // content margin
    val rowMinHeight: Dp = 52.dp               // section row (iOS 26)
    val navBarHeight: Dp = 54.dp
    val tabBarHeight: Dp = 62.dp
    val hairline: Dp = 0.5.dp
}
