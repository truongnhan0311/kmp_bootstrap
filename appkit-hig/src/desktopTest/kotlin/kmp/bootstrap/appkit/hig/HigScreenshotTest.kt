package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import kmp.bootstrap.appkit.ThemeMode
import kmp.bootstrap.appkit.ui.AppColors
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Renders the HIG examples to PNG in `appkit-hig/build/screenshots/` — visible proof (desktop Skia, not a real iOS device). */
@OptIn(ExperimentalComposeUiApi::class)
class HigScreenshotTest {
    private fun shoot(name: String, scrollPx: Float = 0f, content: @Composable () -> Unit): Image {
        val scene = ImageComposeScene(width = 780, height = 1600, density = Density(2f)) { content() }
        try {
            repeat(3) { scene.render(it * 16_000_000L) }
            if (scrollPx != 0f) {
                // scroll with the mouse wheel (desktop): each "line" is a few dozen px
                repeat(10) { scene.sendPointerEvent(PointerEventType.Scroll, Offset(390f, 800f), scrollDelta = Offset(0f, scrollPx / 10)) }
            }
            repeat(30) { scene.render(64_000_000L + it * 16_000_000L) }
            val img = scene.render(600_000_000L)
            val png = img.encodeToData(EncodedImageFormat.PNG)!!.bytes
            File("build/screenshots").apply { mkdirs() }.resolve("$name.png").writeBytes(png)
            assertTrue(png.size > 5_000, "the image must not be empty")
            return img
        } finally { scene.close() }
    }

    @Test fun settingsLight() { shoot("hig-settings-light") { HigTheme(ThemeMode.Light) { SettingsScreen() } } }
    @Test fun settingsDark() { shoot("hig-settings-dark") { HigTheme(ThemeMode.Dark) { SettingsScreen() } } }

    /** Scroll so the color strip sits under the glass tab bar → the glass must blur the color beneath. */
    @Test fun glassOverScrolledContent() { shoot("hig-settings-scrolled", scrollPx = 9f) { HigTheme(ThemeMode.Light) { SettingsScreen() } } }

    @Test fun glassPanel() {
        val img = shoot("hig-glass") { HigTheme(ThemeMode.Light) { GlassOverPhoto() } }
        // The glass panel center must be brighter than the gradient behind (38% white tint + sheen) but NOT opaque white.
        val px = org.jetbrains.skia.Bitmap.makeFromImage(img).getColor(390, 1000)
        val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
        assertTrue(r + g + b in 300..740, "glass must be translucent, not opaque: rgb=$r,$g,$b")
    }

    @Test fun contentBlocksLight() { shoot("hig-content-light") { HigTheme(ThemeMode.Light) { Box(Modifier.fillMaxSize().background(H.colors.groupedBackground)) { FeedScreen() } } } }
    @Test fun contentBlocksDark() { shoot("hig-content-dark") { HigTheme(ThemeMode.Dark) { Box(Modifier.fillMaxSize().background(H.colors.groupedBackground)) { FeedScreen() } } } }
    @Test fun calendarLight() { shoot("hig-calendar-light") { HigTheme(ThemeMode.Light) { Box(Modifier.fillMaxSize().background(H.colors.background)) { MonthScreen() } } } }
    @Test fun calendarDark() { shoot("hig-calendar-dark") { HigTheme(ThemeMode.Dark) { Box(Modifier.fillMaxSize().background(H.colors.background)) { MonthScreen() } } } }

    @Test fun chartLight() { shoot("hig-chart-light") { HigTheme(ThemeMode.Light) { Box(Modifier.fillMaxSize().background(H.colors.groupedBackground)) { StepsChartCard() } } } }
    @Test fun chartDark() { shoot("hig-chart-dark") { HigTheme(ThemeMode.Dark) { Box(Modifier.fillMaxSize().background(H.colors.groupedBackground)) { StepsChartCard() } } } }

    @Test fun progressLight() { shoot("hig-progress-light") { HigTheme(ThemeMode.Light) { Box(Modifier.fillMaxSize().background(H.colors.groupedBackground)) { ProgressDemo() } } } }
    @Test fun progressDark() { shoot("hig-progress-dark") { HigTheme(ThemeMode.Dark) { Box(Modifier.fillMaxSize().background(H.colors.groupedBackground)) { ProgressDemo() } } } }
    @Test fun choiceLight() { shoot("hig-choice-light") { HigTheme(ThemeMode.Light) { Box(Modifier.fillMaxSize().background(H.colors.groupedBackground)) { ChoiceDemo() } } } }
    @Test fun choiceDark() { shoot("hig-choice-dark") { HigTheme(ThemeMode.Dark) { Box(Modifier.fillMaxSize().background(H.colors.groupedBackground)) { ChoiceDemo() } } } }

    @Test fun alertDialog() { shoot("hig-alert") { HigTheme(ThemeMode.Light) { Box(Modifier.fillMaxSize()) { SettingsScreen(); DeleteConfirm(true, {}, {}) } } } }

    @Test fun adaptiveMaterialVsHig() {
        val light = demoColors(false); val dark = demoColors(true)
        shoot("hig-adaptive-material") { AdaptiveTheme(light, dark, ThemeMode.Light, DesignSystem.Material) { AdaptiveDemo() } }
        shoot("hig-adaptive-hig") { AdaptiveTheme(light, dark, ThemeMode.Light, DesignSystem.Hig) { AdaptiveDemo() } }
    }

    private fun demoColors(dark: Boolean): AppColors {
        val bg = if (dark) Color(0xFF0A0A0A) else Color.White
        val fg = if (dark) Color(0xFFFAFAFA) else Color(0xFF0A0A0A)
        val muted = if (dark) Color(0xFF262626) else Color(0xFFF5F5F5)
        val brand = Color(0xFF7C3AED)
        return AppColors(dark, bg, fg, bg, fg, bg, fg, brand, Color.White, muted, fg, muted, Color(0xFF737373), muted, fg,
            Color(0xFFDC2626), Color.White, Color(0xFFE5E5E5), Color(0xFFE5E5E5), brand)
    }
}
