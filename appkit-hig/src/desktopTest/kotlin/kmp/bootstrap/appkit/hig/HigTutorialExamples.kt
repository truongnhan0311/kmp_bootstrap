package kmp.bootstrap.appkit.hig

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import kmp.bootstrap.appkit.ui.SettingsGroup

/*
 * appkit-hig TUTORIALS (docs/tutorials/hig-*.md). Each `// region: tut-…` block is copied into the docs by
 * `node tools/sync-snippets.mjs` and rendered by HigTutorialTest in light and dark mode.
 */

// region: tut-hig-settings
@Composable
fun NoteSettings(onBack: () -> Unit) {
    val list = rememberLazyListState()
    val collapse by rememberLargeTitleCollapse(list)        // 0 = large title showing · 1 = collapsed into the bar
    var sync by remember { mutableStateOf(true) }
    var fontSize by remember { mutableFloatStateOf(0.5f) }
    var keepDays by remember { mutableStateOf(30.0) }
    var sort by remember { mutableIntStateOf(0) }
    var signature by remember { mutableStateOf("") }

    HigScaffold(
        topBar = {
            HigNavigationBar("Notes", collapse = collapse,
                leading = { HigBackButton(onBack, contentDescription = "Back") })
        },
    ) { padding ->
        LazyColumn(state = list, contentPadding = padding) {   // padding = bar height: content scrolls under the glass
            item { HigLargeTitle("Notes") }                    // must be the FIRST item to collapse correctly
            higSection(key = "sync", header = "SYNC", footer = "Notes are saved to the server when online.") {
                row("Sync", icon = AppIcons.Refresh, iconBackground = SystemColors.green.light,
                    trailing = { HigSwitch(sync, { sync = it }) })
                row("Account", icon = AppIcons.User, iconBackground = SystemColors.blue.light,
                    value = "ann@example.com", chevron = true, onClick = {})
            }
            higSection(key = "view", header = "DISPLAY") {
                item { Box(Modifier.padding(16.dp)) { HigSegmentedControl(listOf("Newest", "Title", "Edited"), sort, { sort = it }) } }
                item { Column(Modifier.padding(16.dp)) { HigText("Text size"); HigSlider(fontSize, { fontSize = it }, steps = 4) } }
                row("Keep deleted notes", subtitle = "${keepDays.toInt()} days",   // with `trailing`, `value` is hidden: use subtitle
                    trailing = { HigStepper(keepDays, { keepDays = it }, range = 7.0..90.0, step = 7.0,
                        decreaseLabel = "7 days less", increaseLabel = "7 days more") })
            }
            higSection(key = "sign", header = "SIGNATURE") {
                item { HigTextField(signature, { signature = it }, placeholder = "Sent from my iPhone", label = "Signature") }
            }
            higSection(key = "danger") {
                row("Delete all notes", destructive = true, onClick = {})
            }
        }
    }
}
// endregion

// region: tut-hig-tabs
enum class PhotoTab { Library, Albums, Search }

@Composable
fun PhotosApp(photos: List<Color>, unseen: Int) {
    var tab by remember { mutableStateOf(PhotoTab.Library) }
    HigScaffold(
        topBar = { HigNavigationBar(if (tab == PhotoTab.Library) "Library" else "Albums") },
        bottomBar = {
            HigTabBar(
                tabs = listOf(HigTab("Library", AppIcons.Home, badge = unseen), HigTab("Albums", AppIcons.Calendar)),
                selected = tab.ordinal.coerceAtMost(1), onSelect = { tab = PhotoTab.entries[it] },
                accessory = { HigIconButton(AppIcons.Search, onClick = { tab = PhotoTab.Search }, contentDescription = "Search") },
            )
        },
        background = H.colors.background,
    ) { padding ->
        // Photos scroll UNDER the glass tab bar: the glass blurs exactly the part beneath it.
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            items(photos) { c -> Box(Modifier.aspectRatio(1f).padding(1.dp).background(c)) }
        }
    }
}
// endregion

// region: tut-hig-inbox
data class Mail(val id: Int, val from: String, val subject: String, val flagged: Boolean = false, val read: Boolean = false)

@Composable
fun Inbox(initial: List<Mail>) {
    val mails = remember { mutableStateListOf(*initial.toTypedArray()) }
    HigScaffold(topBar = { HigNavigationBar("Inbox") }) { padding ->
        LazyColumn(contentPadding = padding) {
            higSection(key = "mails", style = HigSectionStyle.Plain) {
                mails.forEach { m ->
                    item(separatorInset = 16.dp) {
                        HigSwipeRow(
                            // swipe right: mark read · swipe left: delete (full swipe deletes at once, like Mail) and flag
                            startActions = listOf(HigSwipeAction(if (m.read) "Unread" else "Read", SystemColors.blue.light, AppIcons.Check) {
                                mails[mails.indexOf(m)] = m.copy(read = !m.read)
                            }),
                            endActions = listOf(
                                HigSwipeAction("Delete", SystemColors.red.light, AppIcons.Trash) { mails.remove(m) },
                                HigSwipeAction(if (m.flagged) "Unflag" else "Flag", SystemColors.orange.light, AppIcons.Bell) {
                                    mails[mails.indexOf(m)] = m.copy(flagged = !m.flagged)
                                },
                            ),
                            background = H.colors.background,          // Plain section: page background, not the card background
                        ) {
                            HigRow(m.from, subtitle = m.subject + if (m.flagged) "  ⚑" else "",
                                icon = if (m.read) null else AppIcons.Bell, onClick = {})
                        }
                    }
                }
            }
        }
    }
}
// endregion

// region: tut-hig-dialogs
@Composable
fun PhotoActions(onShare: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var filters by remember { mutableStateOf(false) }
    var filter by remember { mutableIntStateOf(0) }
    var strength by remember { mutableFloatStateOf(0.7f) }

    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HigButton("Options", onClick = { menu = true }, style = HigButtonStyle.Tinted)
        HigButton("Filters", onClick = { filters = true }, style = HigButtonStyle.Gray)
    }
    // 1) Action sheet: several choices; Cancel is moved to its own button at the bottom.
    HigActionSheet(menu, { menu = false }, title = "This photo", actions = listOf(
        HigDialogAction("Share", onClick = onShare),
        HigDialogAction("Delete photo", HigActionRole.Destructive) { confirm = true },   // opens the confirm alert
        HigDialogAction("Cancel", HigActionRole.Cancel) {},
    ))
    // 2) Alert: confirm before something that cannot be undone. Two buttons → side by side, Cancel on the left.
    HigAlertDialog(confirm, { confirm = false }, "Delete photo?", "It will be deleted from all your devices.", actions = listOf(
        HigDialogAction("Cancel", HigActionRole.Cancel) {},
        HigDialogAction("Delete", HigActionRole.Destructive, onDelete),
    ))
    // 3) Bottom sheet: any content; drag down past 1/4 of its height or fling to close.
    HigBottomSheet(filters, { filters = false }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HigText("Filters", style = H.type.headline)
            HigSegmentedControl(listOf("Original", "Warm", "Cool", "Mono"), filter, { filter = it })
            HigText("Strength ${(strength * 100).toInt()}%", style = H.type.footnote, color = H.colors.secondaryLabel)
            HigSlider(strength, { strength = it })
            HigButton("Done", onClick = { filters = false }, size = HigButtonSize.Large, fullWidth = true)
        }
    }
}
// endregion

// region: tut-hig-adaptive
/** One screen for every platform: Apple design on iOS, shadcn/Material on Android/desktop, one color palette. */
@Composable
fun CheckoutApp(light: AppColors, dark: AppColors, mode: ThemeMode = ThemeMode.System, design: DesignSystem = DesignSystem.Auto) {
    AdaptiveTheme(light = light, dark = dark, mode = mode, design = design) { Checkout() }
}

@Composable
fun Checkout() {
    var express by remember { mutableStateOf(false) }
    var payment by remember { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf(false) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Parts that differ a lot: branch on the active design system.
        when (currentDesignSystem) {
            DesignSystem.Hig -> HigSection(header = "DELIVERY") {
                row("Express", subtitle = "Within 2 hours", trailing = { AdaptiveSwitch(express, { express = it }) })
            }
            else -> SettingsGroup("Delivery") { switch("Express", express, { express = it }, subtitle = "Within 2 hours") }
        }
        // Parts that are the same: Adaptive* components pick the right one.
        AdaptiveSegmented(listOf("Card", "Wallet", "Cash"), payment, { payment = it })
        AdaptiveButton("Place order", onClick = { ask = true }, fullWidth = true)
        AdaptiveButton("Keep shopping", onClick = {}, primary = false, fullWidth = true)
    }
    AdaptiveAlertDialog(ask, { ask = false }, "Place order?", "Total $25.00", actions = listOf(
        HigDialogAction("Cancel", HigActionRole.Cancel) {},
        HigDialogAction("Order", HigActionRole.Preferred) { /* send the order */ },
    ))
}

/** Force one design system for a subtree — e.g. preview both side by side in an internal gallery. */
@Composable
fun CheckoutBothWays() {
    Row {
        Box(Modifier.weight(1f)) { ProvideDesignSystem(DesignSystem.Hig) { Checkout() } }
        Box(Modifier.weight(1f)) { ProvideDesignSystem(DesignSystem.Material) { Checkout() } }
    }
}
// endregion

// region: tut-hig-glass
/** A floating glass "now playing" bar over album art — built from GlassSurface + a glass button. */
@Composable
fun NowPlaying(cover: Brush, title: String, playing: Boolean, onToggle: () -> Unit) {
    val backdrop = rememberHigBackdrop()
    Box(Modifier.fillMaxSize()) {
        // Source: everything behind the glass. The glass must be a SIBLING of the source, never inside it.
        Box(Modifier.fillMaxSize().higBackdropSource(backdrop).background(cover))
        GlassSurface(
            Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().height(72.dp),
            shape = RoundedCornerShape(36.dp), backdrop = backdrop,
            style = GlassStyle(blur = 24.dp, refraction = 0.06f),       // a bit more blur and lensing than the default
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                HigText(title, Modifier.weight(1f), style = H.type.headline, maxLines = 1)   // text color follows the background
                // A glass button inside a glass surface: provide LocalHigBackdrop so it also sees the album art.
                androidx.compose.runtime.CompositionLocalProvider(LocalHigBackdrop provides backdrop) {
                    HigIconButton(if (playing) AppIcons.Minus else AppIcons.Plus, onClick = onToggle,
                        contentDescription = if (playing) "Pause" else "Play")
                }
            }
        }
    }
}

/** A brand color as a button background: pick readable black/white text and check WCAG contrast first. */
fun brandButtonColors(brand: Color): Pair<Color, Double> {
    val text = readableOn(brand)
    return text to contrastRatio(text, brand)         // ≥ 4.5 for body text, ≥ 3 for large/bold text
}

/** The user turned on "Reduce Transparency" (iOS) → glass becomes solid. The app reads the OS setting and passes it in. */
@Composable
fun AccessibleRoot(reduceTransparency: Boolean, content: @Composable () -> Unit) {
    HigTheme(accessibility = HigAccessibility(reduceTransparency = reduceTransparency), content = content)
}
// endregion
