package kmp.bootstrap.appkit.hig

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/*
 * The Apple HIG (iOS 26) palette. These are Apple design-system tokens — one place holds the values, components only read `H.colors`.
 * Values come from Compose-HIG (Apache-2.0, see NOTICE). The app accent is NOT hard-coded: [HigTheme] takes it from `AppColors.primary`.
 */

/** A system color in 4 variants: light/dark × normal/high contrast (Settings ▸ Accessibility ▸ Increase Contrast). */
@Immutable
data class SystemColor(val light: Color, val dark: Color, val lightHighContrast: Color, val darkHighContrast: Color) {
    fun resolve(dark: Boolean, highContrast: Boolean = false): Color = when {
        dark && highContrast -> darkHighContrast
        dark -> this.dark
        highContrast -> lightHighContrast
        else -> light
    }
}

private fun rgb(r: Int, g: Int, b: Int) = Color(r, g, b)
private fun sc(l: Color, d: Color, lh: Color, dh: Color) = SystemColor(l, d, lh, dh)

/** Apple system colors: `SystemColors.blue.resolve(dark)`; in composables use `H.colors.system.blue`. */
object SystemColors {
    val red = sc(rgb(255, 56, 60), rgb(255, 66, 69), rgb(233, 21, 45), rgb(255, 97, 101))
    val orange = sc(rgb(255, 141, 40), rgb(255, 146, 48), rgb(197, 83, 0), rgb(255, 160, 86))
    val yellow = sc(rgb(255, 204, 0), rgb(255, 214, 0), rgb(161, 106, 0), rgb(254, 223, 67))
    val green = sc(rgb(52, 199, 89), rgb(48, 209, 88), rgb(0, 137, 50), rgb(74, 217, 104))
    val mint = sc(rgb(0, 200, 179), rgb(0, 218, 195), rgb(0, 133, 117), rgb(84, 223, 203))
    val teal = sc(rgb(0, 195, 208), rgb(0, 210, 224), rgb(0, 129, 152), rgb(59, 221, 236))
    val cyan = sc(rgb(0, 192, 232), rgb(60, 211, 254), rgb(0, 126, 174), rgb(109, 217, 255))
    val blue = sc(rgb(0, 136, 255), rgb(0, 145, 255), rgb(30, 110, 244), rgb(92, 184, 255))
    val indigo = sc(rgb(97, 85, 245), rgb(109, 124, 255), rgb(86, 74, 222), rgb(167, 170, 255))
    val purple = sc(rgb(203, 48, 224), rgb(219, 52, 242), rgb(176, 47, 194), rgb(234, 141, 255))
    val pink = sc(rgb(255, 45, 85), rgb(255, 55, 95), rgb(231, 18, 77), rgb(255, 138, 196))
    val brown = sc(rgb(172, 127, 94), rgb(183, 138, 102), rgb(149, 109, 81), rgb(219, 166, 121))
    val gray = sc(rgb(142, 142, 147), rgb(142, 142, 147), rgb(108, 108, 112), rgb(174, 174, 178))
    val gray2 = sc(rgb(174, 174, 178), rgb(99, 99, 102), rgb(142, 142, 147), rgb(124, 124, 128))
    val gray3 = sc(rgb(199, 199, 204), rgb(72, 72, 74), rgb(174, 174, 178), rgb(84, 84, 86))
    val gray4 = sc(rgb(209, 209, 214), rgb(58, 58, 60), rgb(188, 188, 192), rgb(68, 68, 70))
    val gray5 = sc(rgb(229, 229, 234), rgb(44, 44, 46), rgb(216, 216, 220), rgb(54, 54, 56))
    val gray6 = sc(rgb(242, 242, 247), rgb(28, 28, 30), rgb(235, 235, 240), rgb(36, 36, 38))

    /** In the order of Apple's color palette — handy for settings icon tiles and charts. */
    val all: List<Pair<String, SystemColor>> = listOf(
        "red" to red, "orange" to orange, "yellow" to yellow, "green" to green, "mint" to mint, "teal" to teal,
        "cyan" to cyan, "blue" to blue, "indigo" to indigo, "purple" to purple, "pink" to pink, "brown" to brown, "gray" to gray,
    )
}

/** System colors resolved for the current light/dark mode. */
@Immutable
data class ResolvedSystemColors(
    val red: Color, val orange: Color, val yellow: Color, val green: Color, val mint: Color, val teal: Color,
    val cyan: Color, val blue: Color, val indigo: Color, val purple: Color, val pink: Color, val brown: Color,
    val gray: Color, val gray2: Color, val gray3: Color, val gray4: Color, val gray5: Color, val gray6: Color,
)

/** The UIKit semantic palette (label, fill, background, separator…) + accent. */
@Immutable
data class HigColors(
    val dark: Boolean,
    val accent: Color,
    val onAccent: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val quaternaryLabel: Color,
    val placeholder: Color,
    val separator: Color,
    val opaqueSeparator: Color,
    val background: Color,
    val secondaryBackground: Color,
    val tertiaryBackground: Color,
    val groupedBackground: Color,
    val secondaryGroupedBackground: Color,
    val tertiaryGroupedBackground: Color,
    val fill: Color,
    val secondaryFill: Color,
    val tertiaryFill: Color,
    val quaternaryFill: Color,
    val destructive: Color,
    val system: ResolvedSystemColors,
)

/** Builds the HIG palette. [accent] defaults to systemBlue; apps usually pass `AppColors.primary` (see [HigTheme]). */
fun higColors(dark: Boolean, accent: Color? = null, highContrast: Boolean = false): HigColors {
    fun r(c: SystemColor) = c.resolve(dark, highContrast)
    val s = SystemColors
    val system = ResolvedSystemColors(
        r(s.red), r(s.orange), r(s.yellow), r(s.green), r(s.mint), r(s.teal), r(s.cyan), r(s.blue), r(s.indigo),
        r(s.purple), r(s.pink), r(s.brown), r(s.gray), r(s.gray2), r(s.gray3), r(s.gray4), r(s.gray5), r(s.gray6),
    )
    val a = accent ?: system.blue
    return if (!dark) HigColors(
        dark = false, accent = a, onAccent = readableOn(a),
        label = Color.Black,
        secondaryLabel = if (highContrast) Color(0xCC3C3C43) else Color(0x993C3C43),
        tertiaryLabel = if (highContrast) Color(0xB23C3C43) else Color(0x4C3C3C43),
        quaternaryLabel = if (highContrast) Color(0x8C3C3C43) else Color(0x2D3C3C43),
        placeholder = if (highContrast) Color(0xB23C3C43) else Color(0x4C3C3C43),
        separator = Color(0x4A3C3C43), opaqueSeparator = Color(0xFFC6C6C8),
        background = Color.White, secondaryBackground = Color(0xFFF2F2F7), tertiaryBackground = Color.White,
        groupedBackground = Color(0xFFF2F2F7), secondaryGroupedBackground = Color.White, tertiaryGroupedBackground = Color(0xFFF2F2F7),
        fill = if (highContrast) Color(0x47787880) else Color(0x33787880),
        secondaryFill = if (highContrast) Color(0x3D787880) else Color(0x28787880),
        tertiaryFill = if (highContrast) Color(0x33767680) else Color(0x1E767680),
        quaternaryFill = if (highContrast) Color(0x28747480) else Color(0x14747480),
        destructive = system.red, system = system,
    ) else HigColors(
        dark = true, accent = a, onAccent = readableOn(a),
        label = Color.White,
        secondaryLabel = if (highContrast) Color(0xB2EBEBF5) else Color(0x99EBEBF5),
        tertiaryLabel = if (highContrast) Color(0x8CEBEBF5) else Color(0x4CEBEBF5),
        quaternaryLabel = if (highContrast) Color(0x66EBEBF5) else Color(0x28EBEBF5),
        placeholder = if (highContrast) Color(0x8CEBEBF5) else Color(0x4CEBEBF5),
        separator = Color(0x99545458), opaqueSeparator = Color(0xFF38383A),
        background = Color.Black, secondaryBackground = Color(0xFF1C1C1E), tertiaryBackground = Color(0xFF2C2C2E),
        groupedBackground = Color.Black, secondaryGroupedBackground = Color(0xFF1C1C1E), tertiaryGroupedBackground = Color(0xFF2C2C2E),
        fill = if (highContrast) Color(0x70787880) else Color(0x5B787880),
        secondaryFill = if (highContrast) Color(0x66787880) else Color(0x51787880),
        tertiaryFill = if (highContrast) Color(0x51767680) else Color(0x3D767680),
        quaternaryFill = if (highContrast) Color(0x42767680) else Color(0x2D767680),
        destructive = system.red, system = system,
    )
}

/** WCAG 2.x relative luminance (0 = black, 1 = white), ignoring alpha. */
fun relativeLuminance(c: Color): Double {
    fun ch(v: Float): Double = if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
}

/** WCAG contrast ratio between two opaque colors (1…21). */
fun contrastRatio(a: Color, b: Color): Double {
    val la = relativeLuminance(a); val lb = relativeLuminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** Blends a translucent [fg] onto an opaque [bg] — to compute the contrast of translucent labels. */
fun Color.over(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

/** Black or white text on [bg] — whichever contrasts more. */
fun readableOn(bg: Color): Color = if (contrastRatio(Color.White, bg) >= contrastRatio(Color.Black, bg)) Color.White else Color.Black
