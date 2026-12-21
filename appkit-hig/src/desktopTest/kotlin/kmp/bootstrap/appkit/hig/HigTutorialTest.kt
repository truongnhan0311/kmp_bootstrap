package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import kmp.bootstrap.appkit.ThemeMode
import kmp.bootstrap.appkit.ui.AppColors
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The code of every hig-*.md tutorial must render (light + dark); images in `build/screenshots/tut-hig-*.png`. */
@OptIn(ExperimentalComposeUiApi::class)
class HigTutorialTest {
    private val frame = 16_000_000L

    private fun shoot(name: String, widthDp: Int = 390, heightDp: Int = 844, act: (ImageComposeScene, Long) -> Long = { _, t -> t },
                      content: @Composable (ThemeMode) -> Unit) {
        for ((mode, tag) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
            val scene = ImageComposeScene(widthDp * 2, heightDp * 2, Density(2f)) {
                // page background (a real app has a screen background); Material and dialogs draw none
                Box(Modifier.fillMaxSize().background(if (mode == ThemeMode.Dark) Color.Black else Color(0xFFF2F2F7))) { content(mode) }
            }
            try {
                var t = 0L
                repeat(30) { scene.render(t); t += frame }
                t = act(scene, t)
                repeat(40) { scene.render(t); t += frame }
                val png = scene.render(t + 2_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                File("build/screenshots").apply { mkdirs() }.resolve("tut-hig-$name-$tag.png").writeBytes(png)
                assertTrue(png.size > 5_000, "image tut-hig-$name-$tag is empty")
            } finally { scene.close() }
        }
    }

    private fun tap(scene: ImageComposeScene, t0: Long, xDp: Float, yDp: Float): Long {
        var t = t0
        scene.sendPointerEvent(PointerEventType.Press, Offset(xDp * 2, yDp * 2)); t += frame; scene.render(t)
        scene.sendPointerEvent(PointerEventType.Release, Offset(xDp * 2, yDp * 2)); t += frame; scene.render(t)
        return t
    }

    private val photos = (0 until 60).map { i -> Color.hsv((i * 37f) % 360f, 0.55f, 0.9f) }
    private val mails = listOf(
        Mail(1, "Bank", "December statement"), Mail(2, "Ann", "Monday meeting", read = true),
        Mail(3, "Shop", "Your order was delivered", flagged = true), Mail(4, "Ben", "Trip photos"),
    )
    private val light = brandColors(false)
    private val dark = brandColors(true)

    @Test fun settings() = shoot("settings") { HigTheme(it) { NoteSettings(onBack = {}) } }
    @Test fun tabs() = shoot("tabs") { HigTheme(it) { PhotosApp(photos, unseen = 3) } }
    @Test fun inbox() = shoot("inbox") { HigTheme(it) { Inbox(mails) } }
    @Test fun actionSheet() = shoot("action-sheet", act = { s, t -> tap(s, t, 60f, 40f) }) { HigTheme(it) { PhotoActions({}, {}) } }
    @Test fun bottomSheet() = shoot("bottom-sheet", act = { s, t -> tap(s, t, 170f, 40f) }) { HigTheme(it) { PhotoActions({}, {}) } }
    @Test fun adaptiveHig() = shoot("adaptive-hig") { CheckoutApp(light, dark, it, DesignSystem.Hig) }
    @Test fun adaptiveMaterial() = shoot("adaptive-material") { CheckoutApp(light, dark, it, DesignSystem.Material) }
    @Test fun adaptiveSideBySide() = shoot("adaptive-both", widthDp = 800, heightDp = 500) { AdaptiveTheme(light, dark, it) { CheckoutBothWays() } }
    @Test fun glass() = shoot("glass") {
        HigTheme(it) { NowPlaying(Brush.linearGradient(listOf(Color(0xFFFFB347), Color(0xFF7B2FF7))), "A song title so long it must be cut", true) {} }
    }
    @Test fun glassReduced() = shoot("glass-reduced") {
        AccessibleRoot(reduceTransparency = true) { NowPlaying(Brush.linearGradient(listOf(Color(0xFFFFB347), Color(0xFF7B2FF7))), "Reduce transparency", false) {} }
    }

    @Test fun brandColorsAreReadable() {
        val (onBlue, ratio) = brandButtonColors(Color(0xFF0A58CA))
        assertEquals(Color.White, onBlue)
        assertTrue(ratio >= 4.5, "contrast $ratio")
        assertEquals(Color.Black, brandButtonColors(Color(0xFFFFD60A)).first)   // yellow → black text
    }
}

/** Brand palette (in a real app: generated from CSS with tools/shadcn-theme.mjs). */
private fun brandColors(dark: Boolean): AppColors {
    val bg = if (dark) Color(0xFF0A0A0A) else Color.White
    val fg = if (dark) Color(0xFFFAFAFA) else Color(0xFF0A0A0A)
    val muted = if (dark) Color(0xFF262626) else Color(0xFFF5F5F5)
    val brand = Color(0xFF7C3AED)
    return AppColors(dark, bg, fg, bg, fg, bg, fg, brand, Color.White, muted, fg, muted, Color(0xFF737373), muted, fg,
        Color(0xFFDC2626), Color.White, Color(0xFFE5E5E5), Color(0xFFE5E5E5), brand)
}
