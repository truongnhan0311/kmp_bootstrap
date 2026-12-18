package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.ThemeMode
import kotlinx.datetime.LocalDate
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Chụp từng mục của trang trưng bày (sáng + tối) ra `build/screenshots/gallery-<mục>-<sáng|tối>.png`: bằng chứng nhìn được
 * rằng component vẽ ra đúng ở cả hai theme. Khổ điện thoại 390dp; thêm một ảnh khổ rộng cho bố cục thích ứng.
 */
@OptIn(ExperimentalComposeUiApi::class)
class GalleryScreenshotTest {
    private val today = LocalDate(2026, 12, 18)
    @AfterTest fun reset() { Language.reset(); Toasts.clear() }

    private fun shoot(name: String, mode: ThemeMode, heightDp: Int, widthDp: Int = 390, content: @androidx.compose.runtime.Composable () -> Unit) {
        val scene = ImageComposeScene(width = widthDp * 2, height = heightDp * 2, density = Density(2f)) {
            AppTheme(light = TaperLightColors, dark = TaperDarkColors, mode = mode) { Box(Modifier.fillMaxSize().bgBackground()) { content() } }
        }
        try {
            repeat(4) { scene.render(it * 16_000_000L) }
            val png = scene.render(80_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
            File("build/screenshots").apply { mkdirs() }.resolve("$name.png").writeBytes(png)
            assertTrue(png.size > 5_000, "ảnh $name không được trống")
        } finally { scene.close() }
    }

    private val heights = mapOf(
        GallerySection.Buttons to 760, GallerySection.Rows to 820, GallerySection.Typography to 560, GallerySection.Forms to 1100,
        GallerySection.Pickers to 1700, GallerySection.Overlays to 640, GallerySection.Display to 1200, GallerySection.Data to 1250, GallerySection.Mobile to 900,
    )

    private fun section(s: GallerySection) {
        Language.current = "vi"
        for ((mode, tag) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
            shoot("gallery-${s.name.lowercase()}-$tag", mode, heights.getValue(s)) { Page(scroll = false) { GalleryBlock(s, today) } }
        }
    }

    @Test fun buttons() = section(GallerySection.Buttons)
    @Test fun rows() = section(GallerySection.Rows)
    @Test fun typography() = section(GallerySection.Typography)
    @Test fun forms() = section(GallerySection.Forms)
    @Test fun pickers() = section(GallerySection.Pickers)
    @Test fun overlays() = section(GallerySection.Overlays)
    @Test fun display() = section(GallerySection.Display)
    @Test fun data() = section(GallerySection.Data)
    @Test fun mobile() = section(GallerySection.Mobile)

    /** Hộp xác nhận và toast đang mở (vẽ trên cùng nội dung). */
    @Test fun openOverlays() {
        Language.current = "vi"
        toast("Đã gỡ camera", Tone.Success, actionLabel = "Hoàn tác", onAction = {})
        shoot("gallery-overlays-open-dark", ThemeMode.Dark, 640) {
            Box(Modifier.fillMaxSize()) { Page(scroll = false) { GalleryBlock(GallerySection.Overlays, today, openOverlays = true) }; Toaster() }
        }
    }

    /** Màn rộng (tablet/desktop): AdaptiveNav chuyển sang thanh bên. */
    @Test fun wideLayout() {
        Language.current = "vi"
        shoot("gallery-adaptive-wide-light", ThemeMode.Light, 420, widthDp = 900) {
            AdaptiveNav(listOf(TabItem("home", "Trang chủ", AppIcons.Home), TabItem("events", "Sự kiện", AppIcons.Bell), TabItem("me", "Tài khoản", AppIcons.User)), "home", {}) {
                TwoPane(first = { Page(scroll = false) { SettingsGroup("Camera") { row("Phòng khách", onClick = {}); row("Cửa trước", onClick = {}) } } },
                    second = { Page(scroll = false) { H3("Phòng khách"); AspectRatio(16f / 9f) { } } })
            }
        }
    }
}
