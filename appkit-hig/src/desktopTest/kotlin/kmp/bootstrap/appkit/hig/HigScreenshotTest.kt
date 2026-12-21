package kmp.bootstrap.appkit.hig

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

/** Dựng ví dụ HIG ra PNG tại `appkit-hig/build/screenshots/` — bằng chứng nhìn được (Skia desktop, không phải iOS thật). */
@OptIn(ExperimentalComposeUiApi::class)
class HigScreenshotTest {
    private fun shoot(name: String, scrollPx: Float = 0f, content: @Composable () -> Unit): Image {
        val scene = ImageComposeScene(width = 780, height = 1600, density = Density(2f)) { content() }
        try {
            repeat(3) { scene.render(it * 16_000_000L) }
            if (scrollPx != 0f) {
                // cuộn bằng bánh xe chuột (desktop): mỗi "dòng" ~ vài chục px
                repeat(10) { scene.sendPointerEvent(PointerEventType.Scroll, Offset(390f, 800f), scrollDelta = Offset(0f, scrollPx / 10)) }
            }
            repeat(30) { scene.render(64_000_000L + it * 16_000_000L) }
            val img = scene.render(600_000_000L)
            val png = img.encodeToData(EncodedImageFormat.PNG)!!.bytes
            File("build/screenshots").apply { mkdirs() }.resolve("$name.png").writeBytes(png)
            assertTrue(png.size > 5_000, "ảnh không được trống")
            return img
        } finally { scene.close() }
    }

    @Test fun settingsLight() { shoot("hig-settings-light") { HigTheme(ThemeMode.Light) { SettingsScreen() } } }
    @Test fun settingsDark() { shoot("hig-settings-dark") { HigTheme(ThemeMode.Dark) { SettingsScreen() } } }

    /** Cuộn để dải màu nằm dưới thanh tab kính → kính phải làm mờ màu bên dưới. */
    @Test fun glassOverScrolledContent() { shoot("hig-settings-scrolled", scrollPx = 9f) { HigTheme(ThemeMode.Light) { SettingsScreen() } } }

    @Test fun glassPanel() {
        val img = shoot("hig-glass") { HigTheme(ThemeMode.Light) { GlassOverPhoto() } }
        // Tâm tấm kính phải sáng hơn nền gradient phía sau (có phủ trắng 38% + ánh) nhưng KHÔNG trắng đục.
        val px = org.jetbrains.skia.Bitmap.makeFromImage(img).getColor(390, 1000)
        val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
        assertTrue(r + g + b in 300..740, "kính phải trong mờ, không đục: rgb=$r,$g,$b")
    }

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
