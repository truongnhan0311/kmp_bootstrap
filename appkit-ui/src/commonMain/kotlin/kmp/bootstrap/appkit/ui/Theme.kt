package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kmp.bootstrap.appkit.ThemeMode

/**
 * Colors named EXACTLY like shadcn tokens (`--background`, `--primary`, `--muted-foreground`…) so they can be generated from the web CSS
 * by `tools/shadcn-theme.mjs` — web and app share one palette, changed in one place.
 *
 * `extra` holds app-specific tokens (power zones, chart colors…): `colors.extra("fitness")`.
 */
@Immutable
data class AppColors(
    val dark: Boolean,
    val background: Color, val foreground: Color,
    val card: Color, val cardForeground: Color,
    val popover: Color, val popoverForeground: Color,
    val primary: Color, val primaryForeground: Color,
    val secondary: Color, val secondaryForeground: Color,
    val muted: Color, val mutedForeground: Color,
    val accent: Color, val accentForeground: Color,
    val destructive: Color, val destructiveForeground: Color,
    val border: Color, val input: Color, val ring: Color,
    val extra: Map<String, Color> = emptyMap(),
) {
    /** An app-specific token color; missing → a clear error instead of a guessed color. */
    fun extra(name: String): Color = extra[name] ?: error("missing color token '$name' — add it to the CSS and regenerate the theme")
}

/**
 * Three type families: UI, numbers, and prose written by people/AI. The defaults here are system families, but [AppTheme]
 * uses [kitTypography] (embedded fonts) by default: do not use system fonts on iOS (see [KitFonts]).
 */
@Immutable
data class AppTypography(
    val sans: FontFamily = FontFamily.SansSerif,
    val mono: FontFamily = FontFamily.Monospace,
    val serif: FontFamily = FontFamily.Serif,
) {
    val title = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = (-0.4).sp)
    val section = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    val body = TextStyle(fontFamily = sans, fontSize = 14.sp, lineHeight = 20.sp)
    val small = TextStyle(fontFamily = sans, fontSize = 12.sp, lineHeight = 16.sp)
    val tiny = TextStyle(fontFamily = sans, fontSize = 11.sp)
    val numeric = TextStyle(fontFamily = mono, fontSize = 14.sp)
    val numericLarge = TextStyle(fontFamily = mono, fontWeight = FontWeight.SemiBold, fontSize = 24.sp)
    val prose = TextStyle(fontFamily = serif, fontSize = 15.sp, lineHeight = 22.sp)
}

val LocalAppColors = staticCompositionLocalOf<AppColors> { error("AppTheme is not wrapped around this screen") }
val LocalAppTypography = staticCompositionLocalOf { AppTypography() }

/** Shortcut: `A.colors.primary`, `A.type.body`. */
object A {
    val colors: AppColors @Composable get() = LocalAppColors.current
    val type: AppTypography @Composable get() = LocalAppTypography.current
}

@Composable
fun AppTheme(
    light: AppColors,
    dark: AppColors,
    mode: ThemeMode = ThemeMode.System,
    typography: AppTypography? = null,
    content: @Composable () -> Unit,
) {
    val useDark = when (mode) { ThemeMode.Dark -> true; ThemeMode.Light -> false; ThemeMode.System -> isSystemInDarkTheme() }
    val c = if (useDark) dark else light
    // null = the kit's embedded fonts (default). Apps wanting their own fonts pass their own AppTypography.
    val type = typography ?: kitTypography()
    val material = remember(type) { type.material() }
    val outer = !LocalTextCheckRunning.current
    if (outer) TextCheck(type)
    CompositionLocalProvider(LocalAppColors provides c, LocalAppTypography provides type, LocalTextCheckRunning provides true) {
        MaterialTheme(colorScheme = c.toMaterial(), typography = material, content = content)
    }
}

/** Like [AppTheme] but light/dark comes from [AppSettings] (remembered across launches): `settings.setTheme(ThemeMode.Dark)` updates the UI at once. */
@Composable
fun AppTheme(light: AppColors, dark: AppColors, settings: kmp.bootstrap.appkit.AppSettings, typography: AppTypography? = null, content: @Composable () -> Unit) {
    val mode by settings.theme.collectAsState()
    AppTheme(light, dark, mode, typography, content)
}

/** Maps shadcn tokens to a Material 3 ColorScheme so default Material components get the right colors too. */
fun AppColors.toMaterial() =
    if (dark) darkColorScheme(
        primary = primary, onPrimary = primaryForeground, secondary = secondary, onSecondary = secondaryForeground,
        background = background, onBackground = foreground, surface = card, onSurface = cardForeground,
        surfaceVariant = muted, onSurfaceVariant = mutedForeground, outline = border, error = destructive, onError = destructiveForeground,
    ) else lightColorScheme(
        primary = primary, onPrimary = primaryForeground, secondary = secondary, onSecondary = secondaryForeground,
        background = background, onBackground = foreground, surface = card, onSurface = cardForeground,
        surfaceVariant = muted, onSurfaceVariant = mutedForeground, outline = border, error = destructive, onError = destructiveForeground,
    )
