# UI 5 · A data table: filter, sort, and reuse the logic without UI

**You will build:** an order table with a filter box and sortable headers; the same filter/sort reused for an export.

**Uses:** `DataTable`, `TableColumn`, `TableSort`, `tableView`, `fitColumns`, `SimpleTable`.

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-ui-table -->
```kotlin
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
```
<!-- /snippet -->

## Step by step

1. Each `TableColumn` has a title, a width, `numeric` (right aligned, tabular digits), `sortKey` (present → the header sorts) and a text function.
2. `DataTable` has a filter box (`filterable = false` to hide it) and `onRowClick`.
3. If the columns are wider than the screen the table scrolls sideways; if narrower, columns stretch (`fitColumns`).
4. `tableView(rows, columns, sort, query)` is the pure filter + sort: use it for CSV export or tests without any UI.
5. Display-only table without filtering: `SimpleTable(headers, rows)`.

## Common mistakes

- Wide columns on a phone push the last column off screen and users do not know they can scroll. Keep the total ≤ ~350dp on a 390dp phone.
- A `sortKey` returning different types for different rows (Int and String) → comparison crash at runtime.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-ui:desktopTest --tests '*TutorialScreenshotTest*' (orderTable, tableLogicSortsAndFiltersWithoutUi)`.
- Images (light + dark): `appkit-ui/build/screenshots/tut-table-{light,dark}.png`.

[← All tutorials](README.md)
