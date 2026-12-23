package kmp.bootstrap.appkit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.Msg
import kotlinx.coroutines.flow.distinctUntilChanged

/*
 * Display (shadcn: Accordion, Collapsible, Tabs, Progress, Skeleton, Aspect Ratio, Carousel, Table, Data Table, Command, Pagination).
 *
 *     Accordion(listOf(
 *         AccordionItem("No picture from the camera?") { Txt("Check the camera phone's Wi-Fi…") },
 *         AccordionItem("How do I change plans?") { Txt("Go to Account → Plan.") },
 *     ))
 */

// ---------- collapse / expand ----------

/** shadcn Collapsible: [header] always shown (tap to collapse/expand), [content] shown when open. */
@Composable
fun Collapsible(open: Boolean, onOpenChange: (Boolean) -> Unit, header: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenChange(!open) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { header() }
            AppIcon(AppIcons.ChevronDown, size = 18.dp, color = A.colors.mutedForeground, modifier = Modifier.rotate(if (open) 180f else 0f))
        }
        AnimatedVisibility(open, enter = expandVertically(), exit = shrinkVertically()) {
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

/** One item of an [Accordion]. */
class AccordionItem(val title: String, val content: @Composable ColumnScope.() -> Unit)

/** shadcn Accordion: a list of collapsible items separated by lines. [multiple] = several open at once. */
@Composable
fun Accordion(items: List<AccordionItem>, modifier: Modifier = Modifier, multiple: Boolean = false, initiallyOpen: Set<Int> = emptySet()) {
    var open by remember { mutableStateOf(initiallyOpen) }
    Column(modifier.fillMaxWidth()) {
        items.forEachIndexed { i, item ->
            if (i > 0) Divider()
            Collapsible(i in open, { o -> open = toggleOpen(open, i, o, multiple) }, header = { Txt(item.title, A.type.body.copy(fontWeight = FontWeight.Medium)) }, content = item.content)
        }
    }
}

/** The set of open items after item [index] becomes [open]; without [multiple] only one stays open. */
fun toggleOpen(current: Set<Int>, index: Int, open: Boolean, multiple: Boolean): Set<Int> = when {
    !open -> current - index
    multiple -> current + index
    else -> setOf(index)
}

// ---------- content tabs ----------

/** shadcn Tabs: an underlined tab row and the selected tab's content (unlike [TabBar], the app-wide navigation bar). */
@Composable
fun <K> Tabs(tabs: List<Pair<K, String>>, selected: K, onSelect: (K) -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.(K) -> Unit) {
    val c = A.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(c.border))
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                tabs.forEach { (key, label) ->
                    val active = key == selected
                    Column(Modifier.clickable(role = Role.Tab) { onSelect(key) }.padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt(label, A.type.body.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal), if (active) c.foreground else c.mutedForeground, Modifier.padding(vertical = 10.dp))
                        Box(Modifier.height(2.dp).fillMaxWidth().background(if (active) c.primary else Color.Transparent))
                    }
                }
            }
        }
        content(selected)
    }
}

// ---------- progress, loading ----------

/** shadcn Progress: a horizontal bar. [value] 0..1; null = unknown duration (runs continuously). */
@Composable
fun Progress(value: Float?, modifier: Modifier = Modifier, label: String? = null) {
    val c = A.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null || value != null) Row(Modifier.fillMaxWidth()) {
            if (label != null) Muted(label, A.type.small, Modifier.weight(1f))
            if (value != null) Txt("${(value.coerceIn(0f, 1f) * 100).toInt()}%", A.type.numeric.copy(fontSize = 12.sp), c.mutedForeground)
        }
        val m = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
        if (value == null) LinearProgressIndicator(m, color = c.primary, trackColor = c.muted)
        else LinearProgressIndicator(progress = { value.coerceIn(0f, 1f) }, modifier = m, color = c.primary, trackColor = c.muted, drawStopIndicator = {})
    }
}

/** Circular progress. [value] null = spins continuously. */
@Composable
fun CircularProgress(value: Float?, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val c = A.colors
    if (value == null) CircularProgressIndicator(modifier.size(size), color = c.primary, trackColor = c.muted, strokeWidth = 4.dp)
    else CircularProgressIndicator(progress = { value.coerceIn(0f, 1f) }, modifier = modifier.size(size), color = c.primary, trackColor = c.muted, strokeWidth = 4.dp)
}

/** shadcn Skeleton: a shimmering grey placeholder while loading. Size it with [modifier] (e.g. `Modifier.fillMaxWidth().height(16.dp)`). */
@Composable
fun Skeleton(modifier: Modifier = Modifier, radius: Radius = Radius.Md) {
    val t = rememberInfiniteTransition()
    val a by t.animateFloat(0.45f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    Box(modifier.alpha(a).rounded(radius).background(A.colors.muted))
}

/** The skeleton of a list row (round image + two text lines), repeated [rows] times. */
@Composable
fun SkeletonList(rows: Int = 3, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(rows) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Skeleton(Modifier.size(40.dp), Radius.Full)
                Column(Modifier.padding(start = 12.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Skeleton(Modifier.fillMaxWidth(0.7f).height(14.dp)); Skeleton(Modifier.fillMaxWidth(0.4f).height(12.dp))
                }
            }
        }
    }
}

// ---------- aspect ratio, carousel ----------

/** shadcn Aspect Ratio: a box keeping a width/height ratio (16f/9f for video). */
@Composable
fun AspectRatio(ratio: Float, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.fillMaxWidth().aspectRatio(ratio).rounded(Radius.Lg).background(A.colors.muted), content = content)

/** shadcn Carousel: swipe between pages horizontally, with page dots below. */
@Composable
fun Carousel(pageCount: Int, modifier: Modifier = Modifier, dots: Boolean = true, pageSpacing: Dp = 12.dp, onPage: ((Int) -> Unit)? = null, page: @Composable (Int) -> Unit) {
    val state = rememberPagerState { pageCount }
    val cb by rememberUpdatedState(onPage)
    LaunchedEffect(state) { snapshotFlow { state.currentPage }.distinctUntilChanged().collect { cb?.invoke(it) } }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(state, pageSpacing = pageSpacing) { page(it) }
        if (dots && pageCount > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(pageCount) { i ->
                Box(Modifier.height(6.dp).width(if (i == state.currentPage) 18.dp else 6.dp).clip(CircleShape)
                    .background(if (i == state.currentPage) A.colors.primary else A.colors.border))
            }
        }
    }
}

// ---------- tables ----------

/** shadcn Table: a static table. Columns in [numeric] (column indexes) use mono, right aligned. Stretches to fill when it fits, scrolls sideways when wider. */
@Composable
fun SimpleTable(headers: List<String>, rows: List<List<String>>, modifier: Modifier = Modifier, numeric: Set<Int> = emptySet(), columnWidth: Dp = 120.dp, caption: String? = null) {
    val c = A.colors
    Column(modifier.fillMaxWidth().cardStyle()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val widths = fitColumns(List(headers.size) { columnWidth }, maxWidth)
            val total = widths.fold(0.dp) { a, w -> a + w }
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                Row(Modifier.width(total).background(c.muted).padding(vertical = 10.dp)) {
                    headers.forEachIndexed { i, h -> Txt(h, A.type.small.copy(fontWeight = FontWeight.SemiBold, textAlign = if (i in numeric) TextAlign.End else TextAlign.Start), c.mutedForeground, Modifier.width(widths[i]).padding(horizontal = 12.dp)) }
                }
                rows.forEachIndexed { r, row ->
                    if (r > 0) Box(Modifier.width(total).height(1.dp).background(c.border))
                    Row(Modifier.padding(vertical = 10.dp)) {
                        row.forEachIndexed { i, v -> Txt(v, (if (i in numeric) A.type.numeric else A.type.body).copy(textAlign = if (i in numeric) TextAlign.End else TextAlign.Start), modifier = Modifier.width(widths.getOrElse(i) { columnWidth }).padding(horizontal = 12.dp)) }
                    }
                }
            }
        }
        if (caption != null) Muted(caption, A.type.small, Modifier.padding(12.dp))
    }
}

/** Column widths: a total smaller than the space stretches proportionally to fill; larger stays as is (the table scrolls sideways). */
fun fitColumns(widths: List<Dp>, available: Dp): List<Dp> {
    val total = widths.fold(0.dp) { a, w -> a + w }
    if (total <= 0.dp || total >= available) return widths
    val k = available / total
    return widths.map { it * k }
}

/** One [DataTable] column: title, how to get the text, a sort key (null = not sortable), numeric (mono, right aligned). */
class TableColumn<T>(val title: String, val width: Dp = 120.dp, val numeric: Boolean = false, val sortKey: ((T) -> Comparable<*>?)? = null, val text: (T) -> String)

/** The sorted column and direction. */
data class TableSort(val column: Int, val ascending: Boolean = true)

/** Sorting + filtering of [DataTable] rows (a pure, testable function): filter by [query] over the text of every column, then sort by [sort]. */
fun <T> tableView(rows: List<T>, columns: List<TableColumn<T>>, sort: TableSort?, query: String): List<T> {
    val q = foldText(query.trim())
    val filtered = if (q.isEmpty()) rows else rows.filter { r -> columns.any { foldText(it.text(r)).contains(q) } }
    val key = sort?.let { columns.getOrNull(it.column)?.sortKey } ?: return filtered
    @Suppress("UNCHECKED_CAST")
    val cmp = compareBy<T, Comparable<Any>?>(nullsLast()) { key(it) as Comparable<Any>? }
    return filtered.sortedWith(if (sort.ascending) cmp else cmp.reversed())
}

/**
 * shadcn Data Table: a table with a filter box, tap a header to sort (tap again to reverse), row selection ([onRowClick]).
 * For very long lists page on the server; this table keeps every row in memory.
 */
@Composable
fun <T> DataTable(rows: List<T>, columns: List<TableColumn<T>>, modifier: Modifier = Modifier, filterPlaceholder: String = Language.text(Msg.UiSearch),
                  filterable: Boolean = true, onRowClick: ((T) -> Unit)? = null, empty: String = Language.text(Msg.UiNoResults)) {
    val c = A.colors
    var query by rememberSaveable { mutableStateOf("") }
    var sort by remember { mutableStateOf<TableSort?>(null) }
    val shown = remember(rows, columns, sort, query) { tableView(rows, columns, sort, query) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (filterable) InputGroup(query, { query = it }, placeholder = filterPlaceholder, icon = AppIcons.Search, clearable = true)
        BoxWithConstraints(Modifier.fillMaxWidth().cardStyle()) {
            val widths = fitColumns(columns.map { it.width }, maxWidth)
            val total = widths.fold(0.dp) { a, w -> a + w }
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                Row(Modifier.width(total).background(c.muted)) {
                    columns.forEachIndexed { i, col ->
                        val active = sort?.column == i
                        Row(Modifier.width(widths[i]).then(if (col.sortKey != null) Modifier.clickable(role = Role.Button) {
                            sort = if (active) sort!!.copy(ascending = !sort!!.ascending) else TableSort(i)
                        } else Modifier).padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = if (col.numeric) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                            Txt(col.title, A.type.small.copy(fontWeight = FontWeight.SemiBold), if (active) c.foreground else c.mutedForeground)
                            if (active) AppIcon(if (sort!!.ascending) AppIcons.ChevronUp else AppIcons.ChevronDown, size = 14.dp, color = c.foreground)
                        }
                    }
                }
                if (shown.isEmpty()) Muted(empty, A.type.body, Modifier.padding(16.dp))
                shown.forEach { r ->
                    Box(Modifier.width(total).height(1.dp).background(c.border))
                    Row(Modifier.then(if (onRowClick != null) Modifier.clickable { onRowClick(r) } else Modifier)) {
                        columns.forEachIndexed { i, col ->
                            Txt(col.text(r), (if (col.numeric) A.type.numeric else A.type.body).copy(textAlign = if (col.numeric) TextAlign.End else TextAlign.Start),
                                modifier = Modifier.width(widths[i]).padding(horizontal = 12.dp, vertical = 10.dp), maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

// ---------- search within a list (shadcn Command) ----------

private const val ACCENTED = "àáảãạăằắẳẵặâầấẩẫậèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵđ"
private const val PLAIN = "aaaaaaaaaaaaaaaaaeeeeeeeeeeeiiiiiooooooooooooooooouuuuuuuuuuuyyyyyd"

/** Lowercase without Vietnamese (and common Latin) accents, so "phong khach" finds "Phòng khách". */
fun foldText(s: String): String = buildString(s.length) {
    for (ch in s.lowercase()) {
        val i = ACCENTED.indexOf(ch)
        append(when {
            i >= 0 -> PLAIN[i]
            ch in "äåā" -> 'a'; ch in "ëē" -> 'e'; ch in "ïī" -> 'i'; ch in "öøō" -> 'o'; ch in "üū" -> 'u'; ch == 'ñ' -> 'n'; ch == 'ç' -> 'c'
            else -> ch
        })
    }
}

/** Filters [items] by [query]: every word of the query must be in the label (ignoring case, accents and order). */
fun <T> searchFilter(items: List<T>, query: String, label: (T) -> String): List<T> {
    val words = foldText(query).split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return items
    return items.filter { item -> val l = foldText(label(item)); words.all { it in l } }
}

/** shadcn Command: a search box + a list filtered while typing. Use inside a [Sheet]/[Combobox] or a search screen. */
@Composable
fun <T> SearchList(
    items: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = Language.text(Msg.UiSearch),
    description: (T) -> String? = { null },
    selected: (T) -> Boolean = { false },
    empty: String = Language.text(Msg.UiNoResults),
    maxShown: Int = 100,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(items, query) { searchFilter(items, query, label) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InputGroup(query, { query = it }, placeholder = placeholder, icon = AppIcons.Search, clearable = true)
        if (shown.isEmpty()) Muted(empty, A.type.body, Modifier.padding(vertical = 12.dp))
        shown.take(maxShown).forEach { item ->
            Row(Modifier.fillMaxWidth().rounded(Radius.Md).clickable { onSelect(item) }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Txt(label(item), A.type.body); description(item)?.let { Muted(it) } }
                if (selected(item)) AppIcon(AppIcons.Check, size = 16.dp, color = A.colors.primary)
            }
        }
    }
}

// ---------- load more (instead of Pagination on phones) ----------

/** Whether to load the next page: more data exists, not loading, and scrolled near the end (≤ [threshold] items left). */
fun shouldLoadMore(lastVisibleIndex: Int, total: Int, loading: Boolean, hasMore: Boolean, threshold: Int = 3): Boolean =
    hasMore && !loading && total > 0 && lastVisibleIndex >= total - 1 - threshold

/** Attach to a LazyColumn: calls [onLoadMore] when the user scrolls near the end. Never calls again while loading. */
@Composable
fun LoadMoreEffect(state: LazyListState, loading: Boolean, hasMore: Boolean, threshold: Int = 3, onLoadMore: () -> Unit) {
    val cb by rememberUpdatedState(onLoadMore)
    val busy by rememberUpdatedState(loading)
    val more by rememberUpdatedState(hasMore)
    LaunchedEffect(state) {
        snapshotFlow { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) to state.layoutInfo.totalItemsCount }
            .distinctUntilChanged()
            .collect { (last, total) -> if (shouldLoadMore(last, total, busy, more, threshold)) cb() }
    }
}

/** End of a list: a spinner while loading, a "Load more" button when more exists (for lists without infinite scroll). */
@Composable
fun LoadMoreFooter(loading: Boolean, hasMore: Boolean, onLoadMore: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        when {
            loading -> Spinner(label = Language.text(Msg.UiLoading))
            hasMore -> AppButton(Language.text(Msg.UiLoadMore), onLoadMore, variant = ButtonVariant.Outline, size = ButtonSize.Sm)
        }
    }
}
