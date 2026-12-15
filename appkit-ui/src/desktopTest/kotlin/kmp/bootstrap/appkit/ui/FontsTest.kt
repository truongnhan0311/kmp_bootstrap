package kmp.bootstrap.appkit.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import kmp.bootstrap.appkit.AppLog
import kmp.bootstrap.appkit.LogEvent
import kmp.bootstrap.appkit.LogLevel
import kmp.bootstrap.appkit.LogSink
import kmp.bootstrap.appkit.ThemeMode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Font nhúng là mặc định của AppTheme (cả kiểu chữ Material), và lần kiểm chữ ghi log đủ để biết vì sao khi chữ mất
 * trên máy thật (xem KitFonts).
 */
class FontsTest {
    private val events = mutableListOf<LogEvent>()
    private val sink = object : LogSink {
        override fun write(level: LogLevel, tag: String, message: String, error: Throwable?) = Unit
        override fun write(event: LogEvent) { synchronized(events) { events += event } }
    }

    @AfterTest fun tearDown() = AppLog.install()

    private fun textChecks() = synchronized(events) { events.filter { it.comp == "ui" && it.msg.startsWith("text check") }.toList() }
    private fun LogEvent.field(k: String) = fields.firstOrNull { it.first == k }?.second

    @Test fun appThemeUsesEmbeddedFontsAndLogsTextCheck() {
        AppLog.install(sink)
        var sans: FontFamily? = null
        var body: FontFamily? = null
        var label: FontFamily? = null
        val scene = ImageComposeScene(width = 300, height = 200, density = Density(2f)) {
            AppTheme(TaperLightColors, TaperDarkColors, ThemeMode.Light) {
                // AppTheme lồng nhau (như màn camera của Recam) không được ghi log kiểm chữ lần nữa.
                AppTheme(TaperDarkColors, TaperDarkColors, ThemeMode.Dark) {
                    sans = A.type.sans; body = MaterialTheme.typography.bodyLarge.fontFamily; label = MaterialTheme.typography.labelLarge.fontFamily
                    Text("Xin chào")
                }
            }
        }
        try {
            repeat(5) { scene.render(it * 16_000_000L) }
            assertNotEquals(FontFamily.SansSerif, sans, "AppTheme mặc định phải dùng font nhúng, không phải font hệ thống")
            assertEquals(sans, body, "Text không truyền style (Material bodyLarge) phải dùng font nhúng")
            assertEquals(sans, label)

            val first = textChecks()
            assertEquals(1, first.size, "lần mở: đúng một dòng kiểm chữ (AppTheme lồng nhau không ghi lại): $first")
            val e = first.single()
            assertEquals("text check", e.msg)
            assertEquals(LogLevel.Info, e.level)
            assertEquals("start", e.field("reason"))
            assertTrue((e.field("embedded_w") as Int) > 0)
            assertTrue((e.field("system_w") as Int) > 0)
            assertEquals(false, e.field("same_as_system"), "font nhúng đo ra giống hệt font hệ thống: font nhúng không được dùng")
            assertTrue(synchronized(events) { events.none { it.msg == "font file unreadable" } }, "file font của kit phải đọc được: $events")

            KitFonts.check("resume")
            repeat(5) { scene.render((10 + it) * 16_000_000L) }
            val after = textChecks()
            assertEquals(2, after.size, "KitFonts.check phải ghi thêm đúng một dòng: $after")
            assertEquals("resume", after.last().field("reason"))
        } finally {
            scene.close()
        }
    }
}
