package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kmp.bootstrap.appkit.ThemeMode
import kmp.bootstrap.appkit.ui.AppColors
import kmp.bootstrap.appkit.ui.AppIcons

/*
 * appkit-hig EXAMPLES — compiled and rendered by HigScreenshotTest. docs/hig.md copies from here
 * (node tools/sync-snippets.mjs). Visible text is illustrative; real apps take it from Language/Msg.
 */

// region: hig-theme
@Composable
fun AcmeHigApp(light: AppColors, dark: AppColors) {
    // One palette (generated from the web CSS) for both systems; Auto = HIG on iOS, shadcn/Material elsewhere.
    AdaptiveTheme(light = light, dark = dark, mode = ThemeMode.System, design = DesignSystem.Auto) {
        SettingsScreen()
    }
    // Apple design on every platform:  HigTheme(accent = light.primary) { SettingsScreen() }
}
// endregion

// region: hig-scaffold
@Composable
fun SettingsScreen() {
    val list = rememberLazyListState()
    val collapse by rememberLargeTitleCollapse(list)                  // 0 = large title, 1 = collapsed into the bar
    var tab by remember { mutableIntStateOf(0) }
    HigScaffold(
        topBar = {
            HigNavigationBar("Settings", collapse = collapse,
                trailing = { HigIconButton(AppIcons.Plus, onClick = {}, contentDescription = "Add") })
        },
        bottomBar = {
            HigTabBar(
                tabs = listOf(HigTab("Home", AppIcons.Home), HigTab("Calendar", AppIcons.Calendar, badge = 3), HigTab("Settings", AppIcons.Settings)),
                selected = tab, onSelect = { tab = it },
                accessory = { HigIconButton(AppIcons.Search, onClick = {}, contentDescription = "Search") },
            )
        },
    ) { padding ->
        LazyColumn(state = list, contentPadding = padding) {          // content runs under the glass of the top/bottom bars
            item { HigLargeTitle("Settings") }
            item { ControlsDemo() }
            higSection(key = "account", header = "ACCOUNT", footer = "Syncs over iCloud when on.") {
                row("Profile", subtitle = "an@example.com", icon = AppIcons.User, iconBackground = SystemColors.blue.light, chevron = true, onClick = {})
                row("Notifications", icon = AppIcons.Bell, iconBackground = SystemColors.red.light, value = "On", chevron = true, onClick = {})
                item(separatorInset = 60.dp) { SyncRow() }
            }
            item { PhotoStrip() }
            higSection(key = "inbox", header = "INBOX") {
                item { InboxRow("December invoice") }
                item { InboxRow("Monday meeting") }
            }
        }
    }
}
// endregion

@Composable
private fun SyncRow() {
    var on by remember { mutableStateOf(true) }
    HigRow("Sync", icon = AppIcons.Check, iconBackground = SystemColors.green.light, trailing = { HigSwitch(on, { on = it }) })
}

// region: hig-controls
@Composable
fun ControlsDemo() {
    var mode by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(0.6f) }
    var count by remember { mutableStateOf(2.0) }
    var query by remember { mutableStateOf("") }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HigSearchField(query, { query = it }, placeholder = "Search", clearLabel = "Clear")
        HigSegmentedControl(listOf("Day", "Week", "Month"), mode, { mode = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            HigButton("Save", onClick = {})                                          // Filled (prominent)
            HigButton("Share", onClick = {}, style = HigButtonStyle.Tinted)
            HigButton("Delete", onClick = {}, style = HigButtonStyle.Gray, destructive = true)
            HigActivityIndicator()
        }
        HigSlider(volume, { volume = it })
        Row(verticalAlignment = Alignment.CenterVertically) {
            HigText("Guests: ${count.toInt()}", Modifier.weight(1f))
            HigStepper(count, { count = it }, range = 1.0..10.0)
        }
    }
}
// endregion

// region: hig-swipe
@Composable
fun InboxRow(subject: String) {
    HigSwipeRow(
        startActions = listOf(HigSwipeAction("Read", SystemColors.blue.light, AppIcons.Check) { /* mark */ }),
        endActions = listOf(
            HigSwipeAction("Delete", SystemColors.red.light, AppIcons.X) { /* delete */ },
            HigSwipeAction("Flag", SystemColors.orange.light, AppIcons.Bell) { /* flag */ },
        ),
    ) { HigRow(subject, subtitle = "Swipe left/right for actions") }
}
// endregion

/** Colorful strip to show the glass blur + lensing when scrolled under a bar. */
@Composable
private fun PhotoStrip() {
    Row(Modifier.fillMaxWidth().padding(16.dp).height(140.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            listOf(Color(0xFFFF6B6B), Color(0xFFFFD93D)), listOf(Color(0xFF6BCB77), Color(0xFF4D96FF)), listOf(Color(0xFF9D4EDD), Color(0xFFFF6B9A)),
        ).forEach { g -> Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(g))) }
    }
}

// region: hig-dialogs
@Composable
fun DeleteConfirm(visible: Boolean, onClose: () -> Unit, onDelete: () -> Unit) {
    HigAlertDialog(
        visible = visible, onDismissRequest = onClose,
        title = "Delete note?", message = "This cannot be undone.",
        actions = listOf(
            HigDialogAction("Cancel", HigActionRole.Cancel) {},
            HigDialogAction("Delete", HigActionRole.Destructive, onDelete),
        ),
    )
}
// endregion

// region: hig-glass
@Composable
fun GlassOverPhoto() {
    val backdrop = rememberHigBackdrop()
    Box(Modifier.fillMaxSize()) {
        // 1) content behind — recorded as the glass backdrop
        Box(Modifier.fillMaxSize().higBackdropSource(backdrop).background(Brush.linearGradient(listOf(Color(0xFF4D96FF), Color(0xFFFF6B9A)))))
        // 2) the glass is a SIBLING of the source (not nested): blur + lensing + bright rim, text turns black/white with the backdrop
        GlassSurface(Modifier.align(Alignment.Center).padding(24.dp), shape = HigShapes.large, backdrop = backdrop) {
            HigText("Liquid Glass", Modifier.padding(24.dp), style = H.type.title2)
        }
    }
}
// endregion

// region: hig-adaptive
@Composable
fun AdaptiveDemo() {
    var on by remember { mutableStateOf(true) }
    var seg by remember { mutableIntStateOf(1) }
    var ask by remember { mutableStateOf(false) }
    // Same code: Apple design on iOS, shadcn/Material on Android/desktop — shared colors from AppColors.
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AdaptiveSegmented(listOf("Day", "Week", "Month"), seg, { seg = it })
        Row(verticalAlignment = Alignment.CenterVertically) { HigText("Notifications", Modifier.weight(1f)); AdaptiveSwitch(on, { on = it }) }
        AdaptiveButton("Continue", onClick = { ask = true }, fullWidth = true)
        AdaptiveButton("Later", onClick = {}, primary = false, fullWidth = true)
        AdaptiveProgress()
    }
    AdaptiveAlertDialog(ask, { ask = false }, "Send report?", actions = listOf(
        HigDialogAction("Cancel", HigActionRole.Cancel) {}, HigDialogAction("Send", HigActionRole.Preferred) {},
    ))
}
// endregion

// region: hig-content
@Composable
fun FeedScreen() {
    // A feed item: author row on top (taps open the profile), then the item itself (taps open it).
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HigCard(
            onClick = { /* open the ride */ },
            onHeaderClick = { /* open the author's profile */ },
            header = {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(50)).background(SystemColors.blue.light))
                Column(Modifier.weight(1f)) {
                    HigText("An Nguyen", style = H.type.headline, maxLines = 1)
                    HigText("Today, 06:12", style = H.type.footnote, color = H.colors.secondaryLabel)
                }
                HigButton("Follow", onClick = {}, style = HigButtonStyle.Tinted, size = HigButtonSize.Small)
            },
        ) {
            HigText("Morning ride", style = H.type.title3)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                HigStat("42.1 km", "Distance")
                HigStat("1:24", "Time")
                HigStat("86", "Load", valueColor = SystemColors.orange.light)
            }
        }
        // A section with avatars instead of icon tiles.
        HigSection(margin = 0.dp, header = "SUGGESTED") {
            row("Binh Tran", subtitle = "Public profile", leadingWidth = 40.dp,
                leading = { Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(SystemColors.green.light)) },
                trailing = { HigButton("Follow", onClick = {}, style = HigButtonStyle.Tinted, size = HigButtonSize.Small) })
        }
        HigEmptyState("No rides yet", message = "Rides from people you follow show up here.", icon = AppIcons.User,
            actionLabel = "Find people", onAction = {})
    }
}
// endregion

// region: hig-calendar
@Composable
fun MonthScreen() {
    var year by remember { mutableIntStateOf(2026) }
    var month by remember { mutableIntStateOf(12) }
    var selected by remember { mutableStateOf<Int?>(18) }
    val rides = mapOf(3 to listOf(SystemColors.green.light), 9 to listOf(SystemColors.orange.light, SystemColors.blue.light), 18 to listOf(SystemColors.red.light))
    Column(Modifier.padding(16.dp)) {
        HigCalendar(
            year = year, month = month, title = "December $year",
            weekdayLabels = listOf("M", "T", "W", "T", "F", "S", "S"),
            today = 29, selected = selected, onSelect = { selected = it },
            onPrevious = { val (y, m) = HigLogic.shiftMonth(year, month, -1); year = y; month = m },
            onNext = { val (y, m) = HigLogic.shiftMonth(year, month, 1); year = y; month = m },
            previousLabel = "Previous month", nextLabel = "Next month",
            // Under each number: one small bar per ride, colored by the ride's load.
            dayFooter = { day ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    rides[day].orEmpty().forEach { Box(Modifier.size(width = 10.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(it)) }
                }
            },
            weekTrailing = { week -> HigText("${week.count { it != null && it in rides }}", style = H.type.caption1, color = H.colors.secondaryLabel) },
        )
    }
}
// endregion

// region: hig-chart
@Composable
fun StepsChartCard() {
    val days = listOf(6200.0, 8100.0, null, 7400.0, 12900.0, 9800.0, 10400.0)   // null = no data that day: a gap, not a zero
    val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    var picked by remember { mutableStateOf<Int?>(null) }                        // finger on the chart → that day
    val green = SystemColors.green.light
    val grid = HigChartDefaults.gridColor            // read theme values outside the draw block
    val axis = HigChartDefaults.axisText
    val rule = H.colors.tertiaryLabel
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val shown = picked?.let { days[it] }
    HigCard(Modifier.padding(16.dp), tint = green, tintStrength = 0.4f) {      // tint = fade from green at the top to the cell color
        HigChartHeader("DAILY AVERAGE", if (picked == null) "9,133" else shown?.let { "%,d".format(it.toInt()) } ?: "–",
            unit = "steps", caption = picked?.let { labels[it] } ?: "This week", color = green)
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().height(140.dp).padding(top = 12.dp)
                .chartScrub(days.size, onIndex = { picked = it }, plotStart = 44.dp),
        ) {
            val top = 14_000.0
            val left = 44.dp.toPx()
            fun y(v: Double) = size.height * (1 - (v / top).toFloat())
            val step = (size.width - left) / (days.size - 1)
            listOf(0.0, top / 2, top).forEach { v ->
                drawLine(grid, androidx.compose.ui.geometry.Offset(left, y(v)), androidx.compose.ui.geometry.Offset(size.width, y(v)), 1f)
                drawAxisLabel(measurer, "${(v / 1000).toInt()}k", left - 8.dp.toPx(), y(v), axis)
            }
            picked?.let { drawLine(rule, androidx.compose.ui.geometry.Offset(left + it * step, 0f), androidx.compose.ui.geometry.Offset(left + it * step, size.height), 1.5f) }
            val line = androidx.compose.ui.graphics.Path().apply {
                smoothLine(days.mapIndexed { i, v -> v?.let { androidx.compose.ui.geometry.Offset(left + i * step, y(it)) } })
            }
            drawPath(line, green, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}
// endregion

// region: hig-progress
@Composable
fun ProgressDemo() {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // A ring with its number in the middle, on a card tinted with the same color.
            HigCard(Modifier.weight(1f), tint = SystemColors.blue.light) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HigProgressRing(0.64f, SystemColors.blue.light) { HigText("64", style = H.type.headline) }
                    Column { HigText("Fitness", style = H.type.footnote, color = H.colors.secondaryLabel); HigText("Good", style = H.type.headline) }
                }
            }
            HigCard(Modifier.weight(1f), tint = SystemColors.green.light) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HigProgressRing(null, SystemColors.green.light) { HigText("–", style = H.type.headline) }   // unknown: track only
                    Column { HigText("Readiness", style = H.type.footnote, color = H.colors.secondaryLabel); HigText("Not enough data", style = H.type.headline) }
                }
            }
        }
        HigCard {
            HigText("Strength · 40%", style = H.type.footnote, color = H.colors.secondaryLabel)
            HigProgressBar(0.67f, SystemColors.teal.light, Modifier.padding(top = 6.dp))
            HigText("Consistency · 20%", Modifier.padding(top = 12.dp), style = H.type.footnote, color = H.colors.secondaryLabel)
            HigProgressBar(1f, SystemColors.green.light, Modifier.padding(top = 6.dp), thin = true)
        }
    }
}
// endregion

// region: hig-choice
@Composable
fun ChoiceDemo() {
    var range by remember { mutableStateOf("3m") }
    var section by remember { mutableStateOf("overview") }
    var sort by remember { mutableStateOf("time") }
    var confirm by remember { mutableStateOf(true) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Three short options fit → segmented control.
        HigChoice(listOf("6w" to "6 weeks", "3m" to "3 months", "6m" to "6 months"), range, { range = it })
        // Five longer options do not → wrapping chips.
        HigChoice(listOf("time" to "Time", "power" to "Average power", "peak" to "Peak power", "length" to "Length", "grade" to "Grade"), sort, { sort = it })
        // Many sections in one scrolling row.
        HigChipRow(listOf("overview" to "Overview", "charts" to "Charts", "efforts" to "Efforts", "notes" to "Notes", "more" to "More"), section, { section = it })
    }
    HigConfirmDialog(confirm, "Unfollow An?", confirmLabel = "Unfollow", cancelLabel = "Keep", onConfirm = {}, onDismissRequest = { confirm = false },
        message = "Their private rides will no longer show up for you.")
}
// endregion
