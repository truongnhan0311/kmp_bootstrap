package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.datetime.LocalDate

/** EXAMPLES for the shadcn-style components: blocks between `// region` and `// endregion` are copied into docs/ui.md (node tools/sync-snippets.mjs). */

// region: ui-rows
@Composable
fun CameraSettings(name: String, onRename: () -> Unit, onRemove: () -> Unit) {
    var motion by remember { mutableStateOf(true) }
    SettingsGroup("Camera", footer = "Turn off motion detection to stop notifications.") {
        row("Name", value = name, icon = AppIcons.Home, onClick = onRename)         // onClick → chevron added
        switch("Motion detection", motion, { motion = it }, icon = AppIcons.Bell)     // tapping the row toggles too
        row("Remove camera", icon = AppIcons.Trash, destructive = true, chevron = false, onClick = onRemove)
    }
    Inline {
        StatusPill("Online", Tone.Success)                                           // colored dot + text
        Badge("Plan", BadgeVariant.Secondary)
        AppIconButton(AppIcons.Settings, "Camera settings", onClick = {})            // icon-only button: always has an accessibility label
    }
    AppCard {
        CardHeader("Plan", "Up to 4 viewers at once.", action = { Badge("Current", BadgeVariant.Outline) })
        CardFooter { AppButton("Renew", onClick = {}, size = ButtonSize.Sm) }
    }
}
// endregion

// region: ui-forms
@Composable
fun RenameForm(onSave: (String, String) -> Unit) {
    val form = rememberFormState()
    val name = form.field("name", required = true)                                   // empty → "Required" (localized)
    val email = form.field("email") { if (it.isNotEmpty() && "@" !in it) "Invalid email" else null }
    Stack(gap = 4) {
        AppField("Camera name", name)                                                // errors show after typing or pressing Save
        AppField("Notification email", email, placeholder = "you@example.com")
        AppButton("Save", onClick = { form.submit { v -> onSave(v.getValue("name"), v.getValue("email")) } }, fullWidth = true)
    }
}

@Composable
fun MoreInputs() {
    var price by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    InputGroup(price, { price = it }, prefix = "$", suffix = "/month", numeric = true, placeholder = "0")
    Textarea("Note", note, { note = it }, maxLength = 200)                          // counts characters, cuts past the limit
    CodeInput(code, { code = it }, length = 6, onComplete = { /* send the code */ }, label = "Pairing code")   // pasting "12 34-56" works
}
// endregion

// region: ui-pickers
@Composable
fun AlertOptions(today: LocalDate) {
    var on by remember { mutableStateOf(true) }
    var quality by remember { mutableStateOf("auto") }
    var level by remember { mutableFloatStateOf(0.6f) }
    var lang by remember { mutableStateOf<String?>("vi") }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    SwitchField("Notifications", on, { on = it }, description = "When motion is detected")
    AppCheckbox(true, {}, "Save clips")                                              // null = "partly selected"
    RadioGroup(listOf(Option("auto", "Automatic"), Option("hd", "Always HD")), quality, { quality = it })
    AppSlider(level, { level = it }, label = "Sensitivity", valueText = "${(level * 100).toInt()}%")
    Select(listOf(Option("vi", "Tiếng Việt"), Option("en", "English")), lang, { lang = it })   // short list
    Combobox(listOf("Asia/Ho_Chi_Minh", "Asia/Tokyo").map { Option(it, it) }, null, {}, title = "Time zone")   // long list, searchable
    DatePicker(day, { day = it }, today = today, max = today)                       // tap to open a calendar sheet
    Calendar(today, selected = day, onSelect = { day = it }, marked = setOf(today))  // dot = day with events
}
// endregion

// region: ui-overlays
@Composable
fun RemoveCameraButton(onRemove: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    AppButton("Remove camera", onClick = { ask = true }, variant = ButtonVariant.Destructive)
    ConfirmDialog(ask, "Remove camera?", "The camera will be removed from the list.", confirmLabel = "Remove", destructive = true,
        onConfirm = { onRemove(); toast("Camera removed", Tone.Success, actionLabel = "Undo", onAction = {}) },
        onDismiss = { ask = false })
}

@Composable
fun CameraRowMenu() {
    MoreMenu(listOf(                                                                 // "⋯" button opens the menu
        MenuItem("Rename", onClick = {}, icon = AppIcons.Settings),
        MenuSeparator,
        MenuItem("Remove", onClick = {}, icon = AppIcons.Trash, destructive = true),
    ))
    Tooltip("Notify on motion") { AppIconButton(AppIcons.Bell, "Notifications", onClick = {}) }
}

@Composable
fun AppRoot(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        content()
        Toaster()                                                                    // ONCE at the app root; toast("…") works from anywhere
    }
}
// endregion

// region: ui-display
@Composable
fun HelpScreen(loading: Boolean, uploaded: Float?) {
    var tab by remember { mutableStateOf("faq") }
    Tabs(listOf("faq" to "FAQ", "contact" to "Contact"), tab, { tab = it }) { key ->
        if (key == "faq") Accordion(listOf(
            AccordionItem("No picture from the camera?") { Txt("Check the camera phone's Wi-Fi.") },
            AccordionItem("How do I change plans?") { Txt("Go to Account → Plan.") },
        )) else Txt("support@example.com")
    }
    if (loading) SkeletonList(rows = 3) else Progress(uploaded, label = "Uploading logs")   // null = unknown duration
    AspectRatio(16f / 9f) { /* video */ }
    Carousel(pageCount = 3) { page -> H3("Step ${page + 1}") }
}
// endregion

// region: ui-data
data class CamRow(val name: String, val events: Int)

@Composable
fun CameraTable(cams: List<CamRow>, onOpen: (CamRow) -> Unit) {
    DataTable(cams, listOf(                                                          // filter box + tap a header to sort
        TableColumn("Camera", sortKey = { it.name }) { it.name },
        TableColumn("Events", numeric = true, sortKey = { it.events }) { "${it.events}" },
    ), onRowClick = onOpen)
    SearchList(cams, label = { it.name }, onSelect = onOpen)                         // typing "phong khach" finds "Phòng khách"
}

@Composable
fun EventFeed(events: List<String>, loading: Boolean, hasMore: Boolean, loadMore: () -> Unit) {
    val state = rememberLazyListState()
    LoadMoreEffect(state, loading, hasMore, onLoadMore = loadMore)                   // near the end → next page (never twice)
    LazyColumn(state = state) {
        items(events) { SettingsRow(it) }
        item { LoadMoreFooter(loading, hasMore, loadMore) }
    }
}
// endregion

// region: ui-mobile
@Composable
fun CamerasScreen(cams: List<CamRow>, refreshing: Boolean, onRefresh: () -> Unit, onDelete: (CamRow) -> Unit) {
    var tab by remember { mutableStateOf("home") }
    var query by remember { mutableStateOf("") }
    val tabs = listOf(TabItem("home", "Home", AppIcons.Home), TabItem("me", "Account", AppIcons.User))
    AdaptiveNav(tabs, tab, onSelect = { tab = it }) {                                // phone: bottom tabs · wide: side rail
        Box(Modifier.fillMaxSize()) {
            PullToRefresh(refreshing, onRefresh) {
                LazyColumn {
                    item { SearchBar(query, { query = it }) }
                    items(searchFilter(cams, query) { it.name }) { cam ->
                        SwipeActions(end = listOf(SwipeAction("Delete", AppIcons.Trash, Tone.Danger) { onDelete(cam) })) {
                            SettingsRow(cam.name, subtitle = "${cam.events} events", onClick = {})
                        }
                    }
                }
            }
            Fab(AppIcons.Plus, "Add camera", onClick = {}, Modifier.align(Alignment.BottomEnd).p(4))
        }
    }
}

@Composable
fun ListDetail(list: @Composable () -> Unit, detail: @Composable () -> Unit) {
    Adaptive(compact = { list() }, expanded = { TwoPane(first = list, second = detail) })   // like responsive CSS
}
// endregion

// region: ui-gallery
@Composable
fun DevMenuGallery(today: LocalDate) {
    ComponentGallery(today)                                                          // every component, light/dark from AppTheme
}
// endregion

