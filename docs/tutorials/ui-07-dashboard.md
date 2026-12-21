# UI 7 · A dashboard: numbers and charts

**You will build:** a revenue page with stat tiles, a bar chart, a two-series line chart and a call-to-action block.

**Uses:** `StatGridBlock`/`StatItem`, `Section`, `BarChart`, `LineChart`/`ChartSeries`, `CtaBlock` (other blocks: `ListBlock`/`ListRow`, `FeatureGridBlock`/`Feature`, `BadgesBlock`).

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-ui-dashboard -->
```kotlin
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
```
<!-- /snippet -->

## Step by step

1. `StatGridBlock` lays out `StatItem(label, value, color)` in a 2-column grid (`columns` to change).
2. `BarChart(values, labels)` for one series; `LineChart(listOf(ChartSeries(name, values, color)))` for several, with a legend.
3. Take series colors from the theme (`A.colors.primary`, `mutedForeground`, or `A.colors.extra["chart-1"]` when the CSS defines `--chart-1`) so both light and dark work.
4. The `*Block` components are Bootstrap-style ready-made sections for overview and landing pages.

## Common mistakes

- Two series with different units (money and order count) on one `LineChart` → misleading. Use two charts.
- Hard-coded hex colors for series → hard to read in dark mode.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-ui:desktopTest --tests '*TutorialScreenshotTest*' (dashboard)`.
- Images (light + dark): `appkit-ui/build/screenshots/tut-dashboard-{light,dark}.png`.

[← All tutorials](README.md)
