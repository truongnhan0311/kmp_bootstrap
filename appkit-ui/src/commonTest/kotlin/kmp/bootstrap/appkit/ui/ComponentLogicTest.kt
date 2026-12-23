package kmp.bootstrap.appkit.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kmp.bootstrap.appkit.Language
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Component logic (no drawing needed): runs on the JVM on every change. Vietnamese strings below are deliberate test data for accent folding. */
class ComponentLogicTest {
    @AfterTest fun reset() { Language.reset(); Toasts.clear() }

    @Test fun codeKeepsOnlyAllowedCharactersUpToTheLength() {
        assertEquals("123456", cleanCode("12 34-56", 6))
        assertEquals("1234", cleanCode("12a3b4", 6))
        assertEquals("123456", cleanCode("1234567890", 6), "pasting a longer code keeps the first characters")
        assertEquals("AB12", cleanCode("ab-12", 6, allowed = { it.isLetterOrDigit() }), "letters become upper case")
        assertEquals("", cleanCode("", 6))
    }

    @Test fun rangeIsPickedWithTwoTaps() {
        val d = { day: Int -> LocalDate(2026, 12, day) }
        val first = nextRange(null, d(10))
        assertEquals(DateRange(d(10)), first)
        val full = nextRange(first, d(14))
        assertEquals(DateRange(d(10), d(14)), full)
        assertTrue(d(12) in full); assertFalse(d(15) in full)
        assertEquals(DateRange(d(3)), nextRange(first, d(3)), "a tap before the start starts again from there")
        assertEquals(DateRange(d(20)), nextRange(full, d(20)), "a tap after a full range starts a new one")
    }

    @Test fun monthGridStartsOnMondayAndFillsWholeWeeks() {
        assertEquals(31, daysInMonth(2026, 12)); assertEquals(29, daysInMonth(2028, 2)); assertEquals(28, daysInMonth(2026, 2))
        val dec = monthCells(2026, 12)                         // 2026-12-01 is a Tuesday
        assertEquals(0, dec.size % 7)
        assertNull(dec[0]); assertEquals(LocalDate(2026, 12, 1), dec[1])
        assertEquals(DayOfWeek.TUESDAY, dec[1]!!.dayOfWeek)
        assertEquals(31, dec.count { it != null })
        val feb = monthCells(2021, 2)                          // 2021-02-01 is a Monday, 28 days: exactly 4 weeks
        assertEquals(28, feb.size); assertEquals(LocalDate(2021, 2, 1), feb[0])
    }

    @Test fun monthTitleFollowsTheLanguage() {
        Language.current = "vi"; assertEquals("Tháng 12, 2026", monthTitle(2026, 12))   // the real Vietnamese month title
        Language.current = "en"; assertEquals("December 2026", monthTitle(2026, 12))
        Language.current = "zh"; assertEquals("2026年12月", monthTitle(2026, 12))
        Language.current = "es"; assertEquals("diciembre de 2026", monthTitle(2026, 12))
    }

    @Test fun formShowsErrorsOnlyAfterTypingOrSubmitAndSubmitsOnlyWhenValid() {
        Language.current = "en"
        val form = FormState()
        val email = form.field("email", required = true) { if ("@" !in it) "bad email" else null }
        val name = form.field("name", initial = "Cam")
        assertNull(email.error, "no error before the user did anything")
        assertEquals("Required", email.check())
        var sent: Map<String, String>? = null
        assertFalse(form.submit { sent = it })
        assertNull(sent)
        assertEquals("Required", email.error, "after submit every error shows")
        email.onChange("me")
        assertEquals("bad email", email.error)
        email.onChange("me@x.vn")
        assertTrue(form.submit { sent = it })
        assertEquals(mapOf("email" to "me@x.vn", "name" to "Cam"), sent)
        assertTrue(form.field("email") === email, "asking again for a field returns the same one (recomposition)")
        assertTrue(name.error == null)
    }

    @Test fun toastQueueKeepsTheNewestAndDismissesById() {
        val q = ToastQueue(max = 2)
        val a = q.show("a"); q.show("b"); val c = q.show("c", Tone.Success)
        assertEquals(listOf("b", "c"), q.items.value.map { it.message })
        q.dismiss(c)
        assertEquals(listOf("b"), q.items.value.map { it.message })
        q.dismiss(a)   // already dropped from the queue: nothing happens
        assertEquals(1, q.items.value.size)
        val id = toast("global")
        assertEquals(id, Toasts.items.value.single().id, "toast() goes to the shared queue that Toaster draws")
    }

    @Test fun accordionKeepsOneOrManyOpen() {
        assertEquals(setOf(2), toggleOpen(setOf(1), 2, true, multiple = false))
        assertEquals(setOf(1, 2), toggleOpen(setOf(1), 2, true, multiple = true))
        assertEquals(emptySet(), toggleOpen(setOf(1), 1, false, multiple = false))
    }

    private data class Row(val name: String, val n: Int?)
    @Test fun dataTableFiltersWithoutAccentsAndSortsBothWays() {
        val rows = listOf(Row("Phòng khách", 36), Row("Cửa trước", 12), Row("Sân sau", null), Row("Phòng em bé", 58))
        val cols = listOf(TableColumn<Row>("Tên", sortKey = { it.name }) { it.name }, TableColumn<Row>("Số", numeric = true, sortKey = { it.n }) { "${it.n}" })
        assertEquals(listOf("Phòng khách", "Phòng em bé"), tableView(rows, cols, null, "phong").map { it.name })
        assertEquals(listOf(12, 36, 58, null), tableView(rows, cols, TableSort(1), "").map { it.n }, "missing values last")
        assertEquals(listOf(58, 36, 12, null), tableView(rows, cols, TableSort(1, ascending = false), "").map { it.n }.let { it.filterNotNull() + it.filter { v -> v == null } })
        assertEquals(rows, tableView(rows, cols, TableSort(5), ""), "unknown column: order kept")
    }

    @Test fun searchIgnoresCaseAccentsAndWordOrder() {
        assertEquals("phong khach dang xem", foldText("Phòng Khách ĐANG xem").replace('đ', 'd'))
        assertEquals("duong", foldText("Đường"))
        val items = listOf("Phòng khách", "Phòng em bé", "Cửa trước")
        assertEquals(listOf("Phòng khách"), searchFilter(items, "khach phong") { it })
        assertEquals(items, searchFilter(items, "   ") { it })
        assertEquals(emptyList(), searchFilter(items, "bếp") { it })
    }

    @Test fun loadMoreOnlyNearTheEndAndNotWhileLoading() {
        assertTrue(shouldLoadMore(lastVisibleIndex = 17, total = 20, loading = false, hasMore = true))
        assertFalse(shouldLoadMore(10, 20, loading = false, hasMore = true), "far from the end")
        assertFalse(shouldLoadMore(19, 20, loading = true, hasMore = true), "already loading")
        assertFalse(shouldLoadMore(19, 20, loading = false, hasMore = false), "nothing more")
        assertFalse(shouldLoadMore(-1, 0, loading = false, hasMore = true), "empty list: first page is the screen's job")
    }

    @Test fun swipeSnapsOpenPastHalfwayOtherwiseCloses() {
        assertEquals(-150f, swipeSnap(-80f, 0f, 150f))
        assertEquals(0f, swipeSnap(-70f, 0f, 150f))
        assertEquals(76f, swipeSnap(40f, 76f, 150f))
        assertEquals(0f, swipeSnap(40f, 0f, 150f), "no start actions: never opens to the right")
    }

    @Test fun windowWidthUsesMaterialBreakpoints() {
        assertEquals(WindowWidth.Compact, windowWidthOf(390.dp))
        assertEquals(WindowWidth.Medium, windowWidthOf(600.dp))
        assertEquals(WindowWidth.Medium, windowWidthOf(839.dp))
        assertEquals(WindowWidth.Expanded, windowWidthOf(840.dp))
    }

    @Test fun popupGoesBelowAndFlipsAboveWhenThereIsNoRoom() {
        val window = IntSize(400, 800)
        assertEquals(IntOffset(10, 110), anchoredOffset(IntRect(10, 60, 110, 100), window, IntSize(200, 100), 10, above = false))
        assertEquals(IntOffset(10, 590), anchoredOffset(IntRect(10, 700, 110, 790), window, IntSize(200, 100), 10, above = false), "no room below: above")
        assertEquals(IntOffset(200, 110), anchoredOffset(IntRect(350, 60, 390, 100), window, IntSize(200, 100), 10, above = false), "kept inside the window")
        assertEquals(IntOffset(10, 250), anchoredOffset(IntRect(10, 300, 110, 340), window, IntSize(200, 40), 10, above = true), "tooltip above")
    }
}

class TableFitTest {
    @Test fun columnsStretchToFillButNeverShrink() {
        assertEquals(listOf(175.dp, 175.dp), fitColumns(listOf(100.dp, 100.dp), 350.dp))
        assertEquals(listOf(200.dp, 200.dp), fitColumns(listOf(200.dp, 200.dp), 350.dp), "wider than the room: kept, the table scrolls")
    }
}
