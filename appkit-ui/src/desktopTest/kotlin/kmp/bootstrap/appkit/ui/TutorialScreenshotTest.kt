package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.ThemeMode
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The code of every tutorial (docs/tutorials/ui-*.md) must RENDER in light and dark mode, not only compile:
 * images in `build/screenshots/tut-*.png`. Pure logic from the tutorials is checked by value.
 */
@OptIn(ExperimentalComposeUiApi::class)
class TutorialScreenshotTest {
    @AfterTest fun reset() { Language.reset(); Toasts.clear() }

    private fun shoot(name: String, widthDp: Int = 390, heightDp: Int = 844, waitMs: Long = 0, content: @Composable (ThemeMode) -> Unit) {
        Language.current = "en"
        for ((mode, tag) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
            val scene = ImageComposeScene(widthDp * 2, heightDp * 2, Density(2f)) {
                AppTheme(light = TaperLightColors, dark = TaperDarkColors, mode = mode) { Box(Modifier.fillMaxSize().bgBackground()) { content(mode) } }
            }
            try {
                repeat(30) { scene.render(it * 16_000_000L) }
                // The fake data source waits in real time (delay): keep rendering until the screen has loaded.
                val until = System.currentTimeMillis() + waitMs
                var t = 30 * 16_000_000L
                while (System.currentTimeMillis() < until) { scene.render(t); t += 16_000_000L; Thread.sleep(16) }
                val png = scene.render(60_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                File("build/screenshots").apply { mkdirs() }.resolve("tut-$name-$tag.png").writeBytes(png)
                assertTrue(png.size > 5_000, "image tut-$name-$tag is empty")
            } finally { scene.close() }
        }
    }

    // One accented customer name: searching without accents must still find it.
    private val orders = (1..45).map { Order("A%03d".format(it), listOf("Nguyễn An", "Tran Binh", "Le Chi")[it % 3], it * 1000) }

    @Test fun firstScreen() = shoot("first-screen") { mode -> ShopApp(TaperLightColors, TaperDarkColors, mode) }
    @Test fun signupForm() = shoot("signup") { Page { SignupForm(submit = { _, _, _ -> null }, onDone = {}) } }
    @Test fun settings() = shoot("settings") { SettingsScreen(onSignOut = {}, onDeleteAccount = {}) }
    @Test fun orderList() = shoot("orders", waitMs = 800) { OrdersScreen(OrderSource(orders), onOpen = {}, onDelete = {}) }
    @Test fun orderTable() = shoot("table") { Page { OrdersTable(orders.take(8), onOpen = {}) } }
    @Test fun mailPhone() = shoot("mail-phone") { MailApp(listOf("Inbox", "Sent")) { f -> (1..5).map { "$f · message $it" } } }
    @Test fun mailTablet() = shoot("mail-tablet", widthDp = 1024, heightDp = 700) { MailApp(listOf("Inbox", "Sent")) { f -> (1..5).map { "$f · message $it" } } }
    @Test fun productGrid() = shoot("grid", widthDp = 700, heightDp = 500) { ProductGrid((1..8).map { "Product $it" }) }
    @Test fun dashboard() = shoot("dashboard", heightDp = 1100) {
        SalesDashboard(listOf(12f, 18f, 9f, 22f, 30f, 25f, 28f), listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"), listOf(10f, 12f, 11f, 15f, 20f, 18f, 21f))
    }

    @Test fun tableLogicSortsAndFiltersWithoutUi() {
        val top = topCustomers(orders, "nguyen")                     // no accents still finds the accented name
        assertTrue(top.isNotEmpty() && top.all { it == "Nguyễn An" })
        assertEquals("Nguyễn An", topCustomers(orders, "").first())   // largest order (45 000) belongs to this customer
    }

    @Test fun orderSourcePagesUntilEmpty() = runBlocking {
        val src = OrderSource(orders, pageSize = 20)
        assertEquals(listOf(20, 20, 5, 0), (0..3).map { src.page(it).size })
    }
}
