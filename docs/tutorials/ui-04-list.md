# UI 4 · A list from the server: loading, errors, search, paging, refresh, swipe to delete

**You will build:** an order list with every state a real app needs.

**Uses:** `Loadable` (`Loading`/`Failed`/`Ready`), `LoadableView`, `searchFilter`, `foldText`, `SearchBar`, `LoadMoreEffect`, `LoadMoreFooter`, `shouldLoadMore`, `PullToRefresh`, `SwipeActions`/`SwipeAction`, `SettingsRow`, `EmptyState`.

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-ui-list -->
```kotlin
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
```
<!-- /snippet -->

## Step by step

1. The screen state is one `Loadable`: `LoadableView` draws a spinner, an error with a Retry button, or the content.
2. Bump `reload` to load again: `LaunchedEffect(reload)` reruns; pull to refresh just bumps `reload` too.
3. `LoadMoreEffect(listState, loading, hasMore)` calls `onLoadMore` near the end of the list and **never twice** while loading (pure logic: `shouldLoadMore`).
4. `LoadMoreFooter` shows a spinner while loading, or a "Load more" button when automatic loading cannot trigger (list shorter than the screen).
5. `searchFilter(items, query) { label }` ignores case and **accents** (`foldText`): "nguyen" finds "Nguyễn".
6. Turn paging off while searching (`hasMore && query.isEmpty()`): results only cover what is loaded.
7. `SwipeActions(end = …)` reveals buttons on a left swipe. Note: the appkit-ui version does **not** expose the actions to TalkBack/VoiceOver yet — always offer another path to the same action (detail screen, `MoreMenu`). appkit-hig's `HigSwipeRow` does.

## Common mistakes

- `Page { forEach }` for a long list builds every row at once and stutters. Use `LazyColumn` with `key`.
- No `key` in `items` → deleting a row moves swipe state to another row.
- Triggering the next page from `onScroll` without checking `loading` → duplicate pages. `LoadMoreEffect` already guards this.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-ui:desktopTest --tests '*TutorialScreenshotTest*' (orderList, orderSourcePagesUntilEmpty)`.
- Images (light + dark): `appkit-ui/build/screenshots/tut-orders-{light,dark}.png`.

[← All tutorials](README.md)
