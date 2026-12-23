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
 * Embedded fonts are the AppTheme default (Material type scale included), and the text check logs enough to learn why text goes missing
 * on real devices (see KitFonts).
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
                // Nested AppThemes (like Recam's camera screen) must not log the text check again.
                AppTheme(TaperDarkColors, TaperDarkColors, ThemeMode.Dark) {
                    sans = A.type.sans; body = MaterialTheme.typography.bodyLarge.fontFamily; label = MaterialTheme.typography.labelLarge.fontFamily
                    Text("Hello")
                }
            }
        }
        try {
            repeat(5) { scene.render(it * 16_000_000L) }
            assertNotEquals(FontFamily.SansSerif, sans, "the AppTheme default must use the embedded font, not the system font")
            assertEquals(sans, body, "Text without a style (Material bodyLarge) must use the embedded font")
            assertEquals(sans, label)

            val first = textChecks()
            assertEquals(1, first.size, "at launch: exactly one text check line (nested AppThemes do not log again): $first")
            val e = first.single()
            assertEquals("text check", e.msg)
            assertEquals(LogLevel.Info, e.level)
            assertEquals("start", e.field("reason"))
            assertTrue((e.field("embedded_w") as Int) > 0)
            assertTrue((e.field("system_w") as Int) > 0)
            assertEquals(false, e.field("same_as_system"), "the embedded font measured exactly like the system font: the embedded font is not used")
            assertTrue(synchronized(events) { events.none { it.msg == "font file unreadable" } }, "the kit font files must be readable: $events")

            KitFonts.check("resume")
            repeat(5) { scene.render((10 + it) * 16_000_000L) }
            val after = textChecks()
            assertEquals(2, after.size, "KitFonts.check must log exactly one more line: $after")
            assertEquals("resume", after.last().field("reason"))
        } finally {
            scene.close()
        }
    }
}
