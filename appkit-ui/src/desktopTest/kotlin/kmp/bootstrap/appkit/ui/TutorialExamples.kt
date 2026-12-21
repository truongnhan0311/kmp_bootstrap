package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kmp.bootstrap.appkit.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * appkit-ui TUTORIALS (docs/tutorials/ui-*.md). Each `// region: tut-…` block is copied verbatim into the docs by
 * `node tools/sync-snippets.mjs`, and TutorialScreenshotTest renders it in light and dark mode: tutorial code always runs.
 */

// region: tut-ui-first-screen
/** App root: theme (colors generated from CSS) + the place where toasts appear. Call it ONCE from `App()`. */
@Composable
fun ShopApp(light: AppColors, dark: AppColors, mode: ThemeMode = ThemeMode.System) {
    AppTheme(light = light, dark = dark, mode = mode) {
        Box(Modifier.fillMaxSize().bgBackground()) {
            ShopHome()
            Toaster()                                   // toast("…") from anywhere shows up here
        }
    }
}

@Composable
fun ShopHome() {
    var count by remember { mutableStateOf(0) }
    Page {                                              // scrolling column, 20dp side padding (safe area: put it in AppScaffold)
        ScreenHeader("Shop", subtitle = "3 new orders today")
        Stack(gap = 3) {                                // like `flex flex-col gap-3`
            AppCard {
                CardHeader("Cart", "$count items")
                CardFooter {
                    AppButton("Add", onClick = { count++; toast("Added to cart", Tone.Success) }, size = ButtonSize.Sm)
                    AppButton("Clear", onClick = { count = 0 }, variant = ButtonVariant.Ghost, size = ButtonSize.Sm, enabled = count > 0)
                }
            }
            Inline(spread = true) {                     // like `flex justify-between items-center`
                Muted("Status")
                StatusPill(if (count > 0) "In stock" else "Empty", if (count > 0) Tone.Success else Tone.Neutral)
            }
        }
    }
}
// endregion

// region: tut-ui-signup-form
/** Server call: null = success, a string = an error to show the user. */
typealias Submit = suspend (name: String, email: String, password: String) -> String?

@Composable
fun SignupForm(submit: Submit, onDone: () -> Unit) {
    val form = rememberFormState()
    val name = form.field("name", required = true)
    val email = form.field("email", required = true) { if ("@" !in it) "Invalid email" else null }
    val password = form.field("password", required = true) { if (it.length < 8) "At least 8 characters" else null }
    val confirm = form.field("confirm") { if (it != password.value) "Passwords do not match" else null }
    var agree by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var serverError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Stack(gap = 4) {
        H2("Create account")
        serverError?.let { AppAlert(it, destructive = true) }          // server error, separate from field errors
        AppField("Name", name)                                         // errors show after typing, or after the first submit
        AppField("Email", email, keyboard = KeyboardType.Email)
        AppField("Password", password, password = true, hint = "At least 8 characters")
        AppField("Repeat password", confirm, password = true)
        AppCheckbox(agree, { agree = it }, "I agree to the terms")
        AppButton("Sign up", fullWidth = true, busy = busy, enabled = agree, onClick = {
            form.submit { v ->                                         // runs only when every field is valid; otherwise shows all errors
                busy = true; serverError = null
                scope.launch {
                    serverError = submit(v.getValue("name"), v.getValue("email"), v.getValue("password"))
                    busy = false
                    if (serverError == null) onDone()
                }
            }
        })
    }
}
// endregion

// region: tut-ui-settings
@Composable
fun SettingsScreen(onSignOut: () -> Unit, onDeleteAccount: () -> Unit) {
    var enabled by remember { mutableStateOf(true) }
    var sound by remember { mutableStateOf<String?>("chime") }
    var theme by remember { mutableStateOf("system") }
    var askDelete by remember { mutableStateOf(false) }

    Page {
        ScreenHeader("Settings")
        SettingsGroup("Notifications", footer = "Quiet hours: no sound, notifications still show.") {
            switch("Allow notifications", enabled, { enabled = it }, icon = AppIcons.Bell)
            item {                                                     // custom rows still get separators
                Box(Modifier.p(4)) {
                    Select(listOf(Option("chime", "Chime"), Option("beep", "Beep"), Option("none", "Silent")), sound, { sound = it },
                        enabled = enabled)
                }
            }
        }
        SettingsGroup("Appearance") {
            item {
                Box(Modifier.p(4)) {
                    Segmented(listOf("light" to "Light", "dark" to "Dark", "system" to "System"), theme, { theme = it })
                }
            }
        }
        SettingsGroup("Account") {
            row("Sign out", icon = AppIcons.User, onClick = onSignOut)
            row("Delete account", icon = AppIcons.Trash, destructive = true, chevron = false, onClick = { askDelete = true })
        }
    }
    ConfirmDialog(askDelete, "Delete account?", "All your data will be removed and cannot be recovered.",
        confirmLabel = "Delete", destructive = true,
        onConfirm = { askDelete = false; onDeleteAccount() }, onDismiss = { askDelete = false })
}
// endregion

// region: tut-ui-list
data class Order(val id: String, val customer: String, val total: Int)

/** One page of data from the server (simulated here). */
class OrderSource(private val all: List<Order>, private val pageSize: Int = 20) {
    suspend fun page(index: Int): List<Order> { delay(300); return all.drop(index * pageSize).take(pageSize) }
}

@Composable
fun OrdersScreen(source: OrderSource, onOpen: (Order) -> Unit, onDelete: (Order) -> Unit) {
    var state by remember { mutableStateOf<Loadable<List<Order>>>(Loadable.Loading) }
    var page by remember { mutableStateOf(0) }
    var hasMore by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {                                           // first page (again on every pull to refresh)
        state = runCatching { source.page(0) }.fold({ Loadable.Ready(it) }, { Loadable.Failed(it.message ?: "Network error") })
        page = 0; hasMore = true; refreshing = false
    }
    fun loadMore() {
        val current = (state as? Loadable.Ready)?.value ?: return
        loadingMore = true
        scope.launch {
            val next = source.page(page + 1)
            page++; hasMore = next.isNotEmpty(); loadingMore = false
            state = Loadable.Ready(current + next)
        }
    }

    LoadableView(state, onRetry = { reload++ }, loadingLabel = "Loading orders", retryLabel = "Retry") { orders ->
        val shown = searchFilter(orders, query) { it.customer }        // ignores case and accents: "nguyen" finds "Nguyễn"
        val list = rememberLazyListState()
        LoadMoreEffect(list, loadingMore, hasMore && query.isEmpty(), onLoadMore = ::loadMore)
        PullToRefresh(refreshing, onRefresh = { refreshing = true; reload++ }) {
            LazyColumn(state = list) {
                item { SearchBar(query, { query = it }, placeholder = "Search customers") }
                if (shown.isEmpty()) item { EmptyState("No orders", message = "Try another search.") }
                items(shown, key = { it.id }) { o ->
                    SwipeActions(end = listOf(SwipeAction("Delete", AppIcons.Trash, Tone.Danger) { onDelete(o) })) {
                        SettingsRow(o.customer, subtitle = "#${o.id}", value = "$${o.total}", onClick = { onOpen(o) })
                    }
                }
                item { LoadMoreFooter(loadingMore, hasMore && query.isEmpty(), ::loadMore) }
            }
        }
    }
}
// endregion

// region: tut-ui-table
@Composable
fun OrdersTable(orders: List<Order>, onOpen: (Order) -> Unit) {
    val columns = listOf(
        TableColumn<Order>("ID", width = 70.dp) { it.id },
        TableColumn("Customer", width = 150.dp, sortKey = { it.customer }) { it.customer },
        TableColumn("Total", width = 110.dp, numeric = true, sortKey = { it.total }) { "$${it.total}" },   // wider than the screen → scrolls sideways
    )
    DataTable(orders, columns, onRowClick = onOpen)                    // filter box + tap a header to sort; columns fit the screen
}

/** The same filter + sort without any UI (CSV export, tests…). */
fun topCustomers(orders: List<Order>, query: String): List<String> {
    val columns = listOf(TableColumn<Order>("Customer", sortKey = { it.total }) { it.customer })
    return tableView(orders, columns, TableSort(column = 0, ascending = false), query).map { it.customer }
}
// endregion

// region: tut-ui-responsive
@Composable
fun MailApp(folders: List<String>, messages: (String) -> List<String>) {
    var folder by remember { mutableStateOf(folders.first()) }
    var open by remember { mutableStateOf<String?>(null) }
    val list: @Composable () -> Unit = {
        LazyColumn { items(messages(folder)) { m -> SettingsRow(m, onClick = { open = m }) } }
    }
    val detail: @Composable () -> Unit = {
        Page { open?.let { H3(it); Txt("Message body…") } ?: EmptyState("Select a message") }
    }
    val tabs = folders.map { TabItem(it, it, AppIcons.Home) }
    AdaptiveNav(tabs, folder, onSelect = { folder = it; open = null }) {   // phone: bottom tabs · tablet/desktop: side rail
        Adaptive(
            compact = { if (open == null) list() else detail() },        // narrow: one column, opening a message replaces the list
            expanded = { TwoPane(first = list, second = detail) },       // wide: two columns with a draggable divider
        )
    }
}

/** Decide by width yourself (like CSS breakpoints): Compact < 600dp ≤ Medium < 840dp ≤ Expanded. */
@Composable
fun ProductGrid(products: List<String>) {
    BoxWithConstraints {
        val columns = when (windowWidthOf(maxWidth)) { WindowWidth.Compact -> 2; WindowWidth.Medium -> 3; WindowWidth.Expanded -> 4 }
        Container {                                                     // at most 640dp wide, centered
            Grid(columns) { products.forEach { p -> cell { AppCard { Txt(p) } } } }
        }
    }
}
// endregion

// region: tut-ui-dashboard
@Composable
fun SalesDashboard(revenue: List<Float>, days: List<String>, lastYear: List<Float>) {
    Page {
        ScreenHeader("Revenue", subtitle = "Last 7 days")
        StatGridBlock(listOf(
            StatItem("Revenue", "$${revenue.sum().toInt()}k"),
            StatItem("Orders", "128"),
            StatItem("Refunds", "3", color = A.colors.destructive),
            StatItem("New customers", "41"),
        ))
        Section("By day") { BarChart(revenue, days) }
        Section("Against last year", hint = "thousand dollars") {
            LineChart(listOf(
                ChartSeries("This year", revenue, A.colors.primary),
                ChartSeries("Last year", lastYear, A.colors.mutedForeground),
            ))
        }
        CtaBlock("Export report", "Send a CSV file to your email.", "Export", onAction = { toast("Sending…") })
    }
}
// endregion
