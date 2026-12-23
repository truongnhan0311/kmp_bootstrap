package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate

/*
 * A GALLERY of every component (like the shadcn docs). Each section is a real usage example: copy the one you need into your screen.
 * Apps call `ComponentGallery()` from a developer menu to look at them on a real device (light/dark, font size, OS accessibility).
 * Images of each section: `./gradlew :appkit-ui:desktopTest --tests '*GalleryScreenshotTest*'` → `appkit-ui/build/screenshots/gallery-*.png`.
 */

/** The gallery sections (also the screenshot names). */
enum class GallerySection(val title: String) {
    Buttons("Buttons and badges"), Rows("Rows and cards"), Typography("Typography"), Forms("Forms"), Pickers("Pickers and calendar"),
    Overlays("Overlays"), Display("Display"), Data("Tables and search"), Mobile("Phone and layout"),
}

/** The whole gallery, scrolling. [today] gives the calendar a today (pass it from the app's clock). */
@Composable
fun ComponentGallery(today: LocalDate, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().bgBackground()) {
        Page { GallerySection.entries.forEach { s -> GalleryBlock(s, today) } }
        Toaster()
    }
}

/** One gallery section (the per-section screenshots use this). [openOverlays] opens dialogs/toasts up front for screenshots. */
@Composable
fun GalleryBlock(section: GallerySection, today: LocalDate, openOverlays: Boolean = false) {
    Stack(gap = 4) {
        H2(section.title)
        when (section) {
            GallerySection.Buttons -> GalleryButtons()
            GallerySection.Rows -> GalleryRows()
            GallerySection.Typography -> GalleryTypography()
            GallerySection.Forms -> GalleryForms()
            GallerySection.Pickers -> GalleryPickers(today)
            GallerySection.Overlays -> GalleryOverlays(openOverlays)
            GallerySection.Display -> GalleryDisplay()
            GallerySection.Data -> GalleryData()
            GallerySection.Mobile -> GalleryMobile()
        }
        Divider()
    }
}

@Composable
private fun Demo(title: String, content: @Composable () -> Unit) {
    Stack(gap = 2) { Muted(title, A.type.small); content() }
}

@Composable
private fun GalleryButtons() {
    Demo("AppButton: variant") {
        Wrap {
            AppButton("Default", {}); AppButton("Secondary", {}, variant = ButtonVariant.Secondary); AppButton("Outline", {}, variant = ButtonVariant.Outline)
            AppButton("Delete", {}, variant = ButtonVariant.Destructive); AppButton("Ghost", {}, variant = ButtonVariant.Ghost); AppButton("Link", {}, variant = ButtonVariant.Link)
        }
    }
    Demo("AppButton: sizes, icon, busy") {
        Wrap { AppButton("Small", {}, size = ButtonSize.Sm); AppButton("Add", {}, icon = AppIcons.Plus); AppButton("Saving", {}, busy = true); AppButton("Large", {}, size = ButtonSize.Lg) }
    }
    Demo("AppIconButton, Toggle, ButtonGroup, Kbd") {
        var muted by remember { mutableStateOf(true) }
        Wrap {
            AppIconButton(AppIcons.Settings, "Settings", {}); AppIconButton(AppIcons.Plus, "Add", {}, variant = ButtonVariant.Default)
            AppIconButton(AppIcons.Trash, "Delete", {}, variant = ButtonVariant.Outline)
            Toggle(muted, { muted = it }, "Mute", icon = AppIcons.Bell)
            ButtonGroup(listOf(GroupButton("Day", {}), GroupButton("Week", {}), GroupButton("Month", {})))
            Kbd("⌘K")
        }
    }
    Demo("Badge, StatusPill, AvatarGroup") {
        Wrap {
            Badge("Default", BadgeVariant.Default); Badge("Secondary", BadgeVariant.Secondary); Badge("Outline", BadgeVariant.Outline); Badge("Error", BadgeVariant.Destructive)
            StatusPill("Online", Tone.Success); StatusPill("Disconnected", Tone.Danger); StatusPill("Waiting", Tone.Neutral)
            AvatarGroup(listOf("Ann", "Ben", "Chloe", "Dan", "Eve", "Gus"))
        }
    }
    Demo("AppAlert: tone, title, icon") {
        AppAlert("Camera saved.", tone = Tone.Success, title = "Done", icon = AppIcons.Check)
        AppAlert("Battery below 15% and not charging.", tone = Tone.Warning, title = "Battery low", icon = AppIcons.AlertTriangle)
        AppAlert("Cannot reach the server.", destructive = true)
    }
}

@Composable
private fun GalleryRows() {
    var motion by remember { mutableStateOf(true) }
    var night by remember { mutableStateOf(false) }
    Demo("SettingsGroup: row / switch") {
        SettingsGroup("Camera", footer = "Turn off motion detection to stop notifications.") {
            row("Name", value = "Living room", icon = AppIcons.Home, onClick = {})
            switch("Motion detection", motion, { motion = it }, subtitle = "Notify when someone appears", icon = AppIcons.Bell)
            switch("Night mode", night, { night = it }, icon = AppIcons.Sun)
            row("Remove camera", icon = AppIcons.Trash, destructive = true, chevron = false, onClick = {})
        }
    }
    Demo("AppCard + CardHeader / CardFooter") {
        AppCard {
            CardHeader("Plan", "Up to 4 viewers at once, clips kept 30 days.", action = { Badge("Current", BadgeVariant.Secondary) })
            Txt("Expires on 2027-03-12")
            CardFooter { AppButton("Cancel plan", {}, variant = ButtonVariant.Ghost, size = ButtonSize.Sm); AppButton("Renew", {}, size = ButtonSize.Sm) }
        }
    }
    Demo("Divider, VerticalDivider, TextDivider") {
        Inline { Txt("Today"); VerticalDivider(); Txt("12 events"); VerticalDivider(); Txt("3 clips") }
        TextDivider("or")
    }
}

@Composable
private fun GalleryTypography() {
    H1("Heading H1"); H2("Heading H2"); H3("Heading H3"); H4("Heading H4")
    Lead("Lead: a muted line under the page title.")
    Txt("Body text (A.type.body). ", A.type.body); Muted("Secondary text (Muted).")
    Blockquote("An old phone becomes a security camera, no new hardware needed.")
    BulletList(listOf("Live view", "Clips on motion", "Share with family"))
    Inline { Txt("Error code:"); InlineCode("mqtt_refused") }
}

@Composable
private fun GalleryForms() {
    val form = rememberFormState()
    val email = form.field("email", required = true) { if ("@" !in it) "Invalid email" else null }
    val name = form.field("name", initial = "Living room")
    var note by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("1234") }
    Demo("AppField + FormState (errors show after typing or submitting)") {
        AppField("Email", email, placeholder = "ban@vidu.com")
        AppField("Camera name", name)
        AppButton("Submit", { form.submit { toast("Saved", Tone.Success) } })
    }
    Demo("InputGroup: icon, prefix, suffix, quick clear") {
        InputGroup(price, { price = it }, placeholder = "0", prefix = "$", suffix = "/month", numeric = true)
        InputGroup("living room", {}, icon = AppIcons.Search, clearable = true)
    }
    Demo("Textarea (character count)") { Textarea("Note", note, { note = it }, placeholder = "Write a few lines…", maxLength = 200) }
    Demo("CodeInput (pairing code)") { CodeInput(code, { code = it }, length = 6, label = "Pairing code") }
    Demo("FormField wrapping another control") {
        FormField("Resolution", required = true, hint = "Higher uses more data") {
            Segmented(listOf("480" to "480p", "720" to "720p", "1080" to "1080p"), "720", {})
        }
    }
}

@Composable
private fun GalleryPickers(today: LocalDate) {
    var on by remember { mutableStateOf(true) }
    var checked by remember { mutableStateOf(true) }
    var radio by remember { mutableStateOf("auto") }
    var level by remember { mutableFloatStateOf(0.6f) }
    var span by remember { mutableStateOf(0.2f..0.8f) }
    var pick by remember { mutableStateOf<String?>("vi") }
    var tz by remember { mutableStateOf<String?>(null) }
    var day by remember { mutableStateOf<LocalDate?>(today) }
    var range by remember { mutableStateOf<DateRange?>(null) }
    Demo("SwitchField, AppCheckbox (including 'partly')") {
        SwitchField("Notifications", on, { on = it }, description = "On motion")
        AppCheckbox(checked, { checked = it }, "Save clips")
        AppCheckbox(null, {}, "Select all (partly)")
    }
    Demo("RadioGroup") {
        RadioGroup(listOf(Option("auto", "Automatic", "By network"), Option("hd", "Always HD"), Option("save", "Data saver")), radio, { radio = it })
    }
    Demo("AppSlider, AppRangeSlider") {
        AppSlider(level, { level = it }, label = "Sensitivity", valueText = "${(level * 100).toInt()}%")
        AppRangeSlider(span, { span = it }, label = "Recording hours", valueText = "${(span.start * 24).toInt()}h–${(span.endInclusive * 24).toInt()}h")
    }
    Demo("Select (short list), Combobox (searchable)") {
        Select(listOf(Option("vi", "Tiếng Việt"), Option("en", "English")), pick, { pick = it })
        Combobox(listOf("Asia/Ho_Chi_Minh", "Asia/Bangkok", "Asia/Tokyo", "Europe/Paris", "America/New_York").map { Option(it, it) }, tz, { tz = it }, title = "Time zone")
    }
    Demo("DatePicker") { DatePicker(day, { day = it }, today) }
    Demo("Calendar: one day (with event dots) / a date range") {
        Calendar(today, selected = day, onSelect = { day = it }, marked = setOf(today, LocalDate(today.year, today.monthNumber, 1)))
        Calendar(today, range = range, onRangeChange = { range = it })
    }
}

@Composable
private fun GalleryOverlays(open: Boolean) {
    var dialog by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(open) }
    var sheet by remember { mutableStateOf(false) }
    var pop by remember { mutableStateOf(false) }
    Demo("AppDialog, ConfirmDialog, Sheet, Popover") {
        Wrap {
            AppButton("Open dialog", { dialog = true }, variant = ButtonVariant.Outline)
            AppButton("Remove camera", { confirm = true }, variant = ButtonVariant.Destructive)
            AppButton("Open sheet", { sheet = true }, variant = ButtonVariant.Outline)
            Popover(pop, { pop = false }, anchor = { AppButton("Popover", { pop = true }, variant = ButtonVariant.Outline) }) {
                CardTitle("Quality"); Muted("Follows the viewer's network.")
            }
        }
        AppDialog(dialog, { dialog = false }, "Rename camera", footer = { AppButton("Save", { dialog = false }) }) {
            AppField("Name", "Living room", {})
        }
        ConfirmDialog(confirm, "Remove camera?", "The camera will leave your list and the lists of people it is shared with.",
            onConfirm = { toast("Camera removed", Tone.Success, actionLabel = "Undo", onAction = {}) }, onDismiss = { confirm = false }, confirmLabel = "Remove", destructive = true)
        Sheet(sheet, { sheet = false }, "Choose quality") {
            RadioGroup(listOf(Option(1, "Automatic"), Option(2, "HD")), 1, { sheet = false })
        }
    }
    Demo("MoreMenu, AppMenu, ContextMenuArea (long press / right click), Tooltip (hover / long press)") {
        Inline {
            MoreMenu(listOf(MenuLabel("Camera"), MenuItem("Rename", {}, AppIcons.Settings), MenuItem("Pin", {}, checked = true), MenuSeparator, MenuItem("Remove", {}, AppIcons.Trash, destructive = true)))
            Tooltip("Notify on motion") { AppIconButton(AppIcons.Bell, "Notifications", {}) }
            ContextMenuArea(listOf(MenuItem("Copy", {}, shortcut = "⌘C"), MenuItem("Delete", {}, destructive = true))) {
                Box(Modifier.p(3).cardStyle()) { Txt("Long press here") }
            }
        }
    }
    Demo("toast(): call from anywhere, put Toaster() once at the app root") {
        Wrap {
            AppButton("Toast", { toast("Changes saved") }, variant = ButtonVariant.Outline)
            AppButton("Success", { toast("Camera added", Tone.Success, description = "Living room") }, variant = ButtonVariant.Outline)
            AppButton("With undo", { toast("3 clips deleted", actionLabel = "Undo", onAction = {}) }, variant = ButtonVariant.Outline)
        }
    }
}

@Composable
private fun GalleryDisplay() {
    var tab by remember { mutableStateOf("live") }
    var more by remember { mutableStateOf(false) }
    Demo("Accordion, Collapsible") {
        Accordion(listOf(
            AccordionItem("No picture from the camera?") { Txt("Check the camera phone's Wi-Fi and reopen the app.") },
            AccordionItem("How do I change plans?") { Txt("Go to Account → Plan.") },
        ), initiallyOpen = setOf(0))
        Collapsible(more, { more = it }, header = { Txt("Specifications") }) { Muted("720p · 25 fps · H.264") }
    }
    Demo("Tabs (content within one screen)") {
        Tabs(listOf("live" to "Live", "events" to "Events", "clips" to "Clips"), tab, { tab = it }) { k -> Muted("Tab content: $k") }
    }
    Demo("Progress, CircularProgress, Skeleton") {
        Progress(0.42f, label = "Downloading clip")
        Progress(null)
        Inline(gap = 4) { CircularProgress(0.7f); CircularProgress(null) }
        SkeletonList(2)
    }
    Demo("AspectRatio, Carousel") {
        AspectRatio(16f / 9f) { Center(Modifier.fillMaxSize()) { Muted("Video 16:9") } }
        Carousel(3) { i -> AspectRatio(2f) { Center(Modifier.fillMaxSize()) { H3("Trang ${i + 1}") } } }
    }
}

private data class DemoCam(val name: String, val events: Int, val viewers: Int)

@Composable
private fun GalleryData() {
    val cams = remember { listOf(DemoCam("Living room", 36, 2), DemoCam("Front door", 12, 0), DemoCam("Café terrace", 58, 1), DemoCam("Backyard", 4, 0)) }
    Demo("SimpleTable") {
        SimpleTable(listOf("Camera", "Events", "Viewers"), cams.map { listOf(it.name, "${it.events}", "${it.viewers}") }, numeric = setOf(1, 2), columnWidth = 100.dp, caption = "Today")
    }
    Demo("DataTable: filter, tap a header to sort") {
        DataTable(cams, listOf(
            TableColumn("Camera", 140.dp, sortKey = { it.name }) { it.name },
            TableColumn("Events", 100.dp, numeric = true, sortKey = { it.events }) { "${it.events}" },
            TableColumn("Xem", 80.dp, numeric = true, sortKey = { it.viewers }) { "${it.viewers}" },
        ))
    }
    Demo("SearchList (shadcn Command): accent-insensitive search (\"cafe\" finds \"Café\")") {
        SearchList(cams, label = { it.name }, onSelect = {}, description = { "${it.events} events" })
    }
    Demo("LoadMoreFooter (end of a list)") { LoadMoreFooter(loading = false, hasMore = true, onLoadMore = {}) }
}

@Composable
private fun GalleryMobile() {
    var q by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("home") }
    Demo("SearchBar") { SearchBar(q, { q = it }, onCancel = {}) }
    Demo("SwipeActions (swipe a row left)") {
        Box(Modifier.cardStyle()) {
            SwipeActions(end = listOf(SwipeAction("Pin", AppIcons.Check) {}, SwipeAction("Delete", AppIcons.Trash, Tone.Danger) {})) {
                SettingsRow("Living room", subtitle = "Online · 2 viewers", icon = AppIcons.Home, onClick = {})
            }
        }
    }
    Demo("Stepper, StepDots") {
        Stepper(listOf("Open the app", "Scan the code", "Done"), current = 1)
        Center(Modifier.fillMaxWidth()) { StepDots(4, 1) }
    }
    Demo("Fab") {
        Box(Modifier.fillMaxWidth().height(90.dp).cardStyle()) {
            Fab(AppIcons.Plus, "Add camera", {}, Modifier.align(Alignment.BottomEnd).p(3), label = "Add camera")
        }
    }
    Demo("AdaptiveNav: bottom tabs on phones, side rail on wide screens") {
        Box(Modifier.fillMaxWidth().height(220.dp).cardStyle()) {
            AdaptiveNav(listOf(TabItem("home", "Home", AppIcons.Home), TabItem("events", "Events", AppIcons.Bell), TabItem("me", "Account", AppIcons.User)), tab, { tab = it }) {
                Center(Modifier.fillMaxSize()) { Muted("Content: $tab") }
            }
        }
    }
}
