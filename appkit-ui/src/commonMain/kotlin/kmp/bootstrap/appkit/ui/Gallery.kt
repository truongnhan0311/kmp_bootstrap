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
 * TRANG TRƯNG BÀY mọi component (như trang tài liệu của shadcn). Mỗi mục là ví dụ dùng thật: chép mục cần dùng sang màn của bạn.
 * App gọi `ComponentGallery()` trong menu dành cho dev để xem trên máy thật (sáng/tối, cỡ chữ, trợ năng của hệ điều hành).
 * Ảnh của từng mục: `./gradlew :appkit-ui:desktopTest --tests '*GalleryScreenshotTest*'` → `appkit-ui/build/screenshots/gallery-*.png`.
 */

/** Các mục của trang trưng bày (cũng là tên ảnh chụp). */
enum class GallerySection(val title: String) {
    Buttons("Nút và nhãn"), Rows("Hàng và thẻ"), Typography("Chữ"), Forms("Form"), Pickers("Chọn và lịch"),
    Overlays("Lớp phủ"), Display("Hiển thị"), Data("Bảng và tìm"), Mobile("Điện thoại và bố cục"),
}

/** Cả trang trưng bày, cuộn dọc. [today] để lịch có ngày hôm nay (truyền từ đồng hồ của app). */
@Composable
fun ComponentGallery(today: LocalDate, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().bgBackground()) {
        Page { GallerySection.entries.forEach { s -> GalleryBlock(s, today) } }
        Toaster()
    }
}

/** Một mục của trang trưng bày (ảnh chụp từng mục dùng hàm này). [openOverlays] mở sẵn hộp thoại/toast để chụp ảnh. */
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
            AppButton("Mặc định", {}); AppButton("Phụ", {}, variant = ButtonVariant.Secondary); AppButton("Viền", {}, variant = ButtonVariant.Outline)
            AppButton("Xoá", {}, variant = ButtonVariant.Destructive); AppButton("Ghost", {}, variant = ButtonVariant.Ghost); AppButton("Link", {}, variant = ButtonVariant.Link)
        }
    }
    Demo("AppButton: cỡ, icon, đang tải") {
        Wrap { AppButton("Nhỏ", {}, size = ButtonSize.Sm); AppButton("Thêm", {}, icon = AppIcons.Plus); AppButton("Đang lưu", {}, busy = true); AppButton("Lớn", {}, size = ButtonSize.Lg) }
    }
    Demo("AppIconButton, Toggle, ButtonGroup, Kbd") {
        var muted by remember { mutableStateOf(true) }
        Wrap {
            AppIconButton(AppIcons.Settings, "Cài đặt", {}); AppIconButton(AppIcons.Plus, "Thêm", {}, variant = ButtonVariant.Default)
            AppIconButton(AppIcons.Trash, "Xoá", {}, variant = ButtonVariant.Outline)
            Toggle(muted, { muted = it }, "Tắt tiếng", icon = AppIcons.Bell)
            ButtonGroup(listOf(GroupButton("Ngày", {}), GroupButton("Tuần", {}), GroupButton("Tháng", {})))
            Kbd("⌘K")
        }
    }
    Demo("Badge, StatusPill, AvatarGroup") {
        Wrap {
            Badge("Mặc định", BadgeVariant.Default); Badge("Phụ", BadgeVariant.Secondary); Badge("Viền", BadgeVariant.Outline); Badge("Lỗi", BadgeVariant.Destructive)
            StatusPill("Trực tuyến", Tone.Success); StatusPill("Mất kết nối", Tone.Danger); StatusPill("Đang chờ", Tone.Neutral)
            AvatarGroup(listOf("An", "Bình", "Chi", "Dũng", "Em", "Giang"))
        }
    }
    Demo("AppAlert: tone, tiêu đề, icon") {
        AppAlert("Camera đã lưu.", tone = Tone.Success, title = "Xong", icon = AppIcons.Check)
        AppAlert("Pin dưới 15% và không cắm sạc.", tone = Tone.Warning, title = "Sắp hết pin", icon = AppIcons.AlertTriangle)
        AppAlert("Không kết nối được máy chủ.", destructive = true)
    }
}

@Composable
private fun GalleryRows() {
    var motion by remember { mutableStateOf(true) }
    var night by remember { mutableStateOf(false) }
    Demo("SettingsGroup: row / switch") {
        SettingsGroup("Camera", footer = "Tắt phát hiện chuyển động thì không có thông báo.") {
            row("Tên", value = "Phòng khách", icon = AppIcons.Home, onClick = {})
            switch("Phát hiện chuyển động", motion, { motion = it }, subtitle = "Gửi thông báo khi có người", icon = AppIcons.Bell)
            switch("Chế độ ban đêm", night, { night = it }, icon = AppIcons.Sun)
            row("Gỡ camera", icon = AppIcons.Trash, destructive = true, chevron = false, onClick = {})
        }
    }
    Demo("AppCard + CardHeader / CardFooter") {
        AppCard {
            CardHeader("Gói Plan", "Xem tối đa 4 người cùng lúc, lưu clip 30 ngày.", action = { Badge("Đang dùng", BadgeVariant.Secondary) })
            Txt("Hết hạn ngày 12/03/2027")
            CardFooter { AppButton("Huỷ gói", {}, variant = ButtonVariant.Ghost, size = ButtonSize.Sm); AppButton("Gia hạn", {}, size = ButtonSize.Sm) }
        }
    }
    Demo("Divider, VerticalDivider, TextDivider") {
        Inline { Txt("Hôm nay"); VerticalDivider(); Txt("12 sự kiện"); VerticalDivider(); Txt("3 clip") }
        TextDivider("hoặc")
    }
}

@Composable
private fun GalleryTypography() {
    H1("Tiêu đề H1"); H2("Tiêu đề H2"); H3("Tiêu đề H3"); H4("Tiêu đề H4")
    Lead("Câu dẫn: một dòng nhạt dưới tiêu đề trang.")
    Txt("Chữ thường (A.type.body). ", A.type.body); Muted("Chữ phụ (Muted).")
    Blockquote("Camera cũ thành camera an ninh, không cần mua thiết bị mới.")
    BulletList(listOf("Xem trực tiếp", "Clip khi có chuyển động", "Chia sẻ cho người nhà"))
    Inline { Txt("Mã lỗi:"); InlineCode("mqtt_refused") }
}

@Composable
private fun GalleryForms() {
    val form = rememberFormState()
    val email = form.field("email", required = true) { if ("@" !in it) "Email không hợp lệ" else null }
    val name = form.field("name", initial = "Phòng khách")
    var note by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("1234") }
    Demo("AppField + FormState (lỗi hiện sau khi gõ hoặc bấm gửi)") {
        AppField("Email", email, placeholder = "ban@vidu.com")
        AppField("Tên camera", name)
        AppButton("Gửi", { form.submit { toast("Đã lưu", Tone.Success) } })
    }
    Demo("InputGroup: icon, tiền tố, hậu tố, xoá nhanh") {
        InputGroup(price, { price = it }, placeholder = "0", prefix = "₫", suffix = "/tháng", numeric = true)
        InputGroup("phòng khách", {}, icon = AppIcons.Search, clearable = true)
    }
    Demo("Textarea (đếm ký tự)") { Textarea("Ghi chú", note, { note = it }, placeholder = "Viết vài dòng…", maxLength = 200) }
    Demo("CodeInput (mã ghép đôi)") { CodeInput(code, { code = it }, length = 6, label = "Mã ghép đôi") }
    Demo("FormField bọc điều khiển khác") {
        FormField("Độ phân giải", required = true, hint = "Cao hơn thì tốn mạng hơn") {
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
    Demo("SwitchField, AppCheckbox (cả 'một phần')") {
        SwitchField("Thông báo", on, { on = it }, description = "Khi có chuyển động")
        AppCheckbox(checked, { checked = it }, "Lưu clip")
        AppCheckbox(null, {}, "Chọn tất cả (một phần)")
    }
    Demo("RadioGroup") {
        RadioGroup(listOf(Option("auto", "Tự động", "Theo mạng"), Option("hd", "Luôn HD"), Option("save", "Tiết kiệm dữ liệu")), radio, { radio = it })
    }
    Demo("AppSlider, AppRangeSlider") {
        AppSlider(level, { level = it }, label = "Độ nhạy", valueText = "${(level * 100).toInt()}%")
        AppRangeSlider(span, { span = it }, label = "Giờ ghi", valueText = "${(span.start * 24).toInt()}h–${(span.endInclusive * 24).toInt()}h")
    }
    Demo("Select (danh sách ngắn), Combobox (có tìm)") {
        Select(listOf(Option("vi", "Tiếng Việt"), Option("en", "English")), pick, { pick = it })
        Combobox(listOf("Asia/Ho_Chi_Minh", "Asia/Bangkok", "Asia/Tokyo", "Europe/Paris", "America/New_York").map { Option(it, it) }, tz, { tz = it }, title = "Múi giờ")
    }
    Demo("DatePicker") { DatePicker(day, { day = it }, today) }
    Demo("Calendar: một ngày (có chấm sự kiện) / khoảng ngày") {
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
            AppButton("Mở hộp thoại", { dialog = true }, variant = ButtonVariant.Outline)
            AppButton("Gỡ camera", { confirm = true }, variant = ButtonVariant.Destructive)
            AppButton("Mở sheet", { sheet = true }, variant = ButtonVariant.Outline)
            Popover(pop, { pop = false }, anchor = { AppButton("Popover", { pop = true }, variant = ButtonVariant.Outline) }) {
                CardTitle("Chất lượng"); Muted("Đổi theo mạng của người xem.")
            }
        }
        AppDialog(dialog, { dialog = false }, "Đổi tên camera", footer = { AppButton("Lưu", { dialog = false }) }) {
            AppField("Tên", "Phòng khách", {})
        }
        ConfirmDialog(confirm, "Gỡ camera?", "Camera sẽ không còn trong danh sách của bạn và của người được chia sẻ.",
            onConfirm = { toast("Đã gỡ camera", Tone.Success, actionLabel = "Hoàn tác", onAction = {}) }, onDismiss = { confirm = false }, confirmLabel = "Gỡ", destructive = true)
        Sheet(sheet, { sheet = false }, "Chọn chất lượng") {
            RadioGroup(listOf(Option(1, "Tự động"), Option(2, "HD")), 1, { sheet = false })
        }
    }
    Demo("MoreMenu, AppMenu, ContextMenuArea (nhấn giữ / chuột phải), Tooltip (rê chuột / nhấn giữ)") {
        Inline {
            MoreMenu(listOf(MenuLabel("Camera"), MenuItem("Đổi tên", {}, AppIcons.Settings), MenuItem("Ghim", {}, checked = true), MenuSeparator, MenuItem("Gỡ", {}, AppIcons.Trash, destructive = true)))
            Tooltip("Thông báo khi có chuyển động") { AppIconButton(AppIcons.Bell, "Thông báo", {}) }
            ContextMenuArea(listOf(MenuItem("Sao chép", {}, shortcut = "⌘C"), MenuItem("Xoá", {}, destructive = true))) {
                Box(Modifier.p(3).cardStyle()) { Txt("Nhấn giữ vào đây") }
            }
        }
    }
    Demo("toast(): gọi từ bất cứ đâu, Toaster() đặt một lần ở gốc app") {
        Wrap {
            AppButton("Toast", { toast("Đã lưu thay đổi") }, variant = ButtonVariant.Outline)
            AppButton("Thành công", { toast("Đã thêm camera", Tone.Success, description = "Phòng khách") }, variant = ButtonVariant.Outline)
            AppButton("Có hoàn tác", { toast("Đã xoá 3 clip", actionLabel = "Hoàn tác", onAction = {}) }, variant = ButtonVariant.Outline)
        }
    }
}

@Composable
private fun GalleryDisplay() {
    var tab by remember { mutableStateOf("live") }
    var more by remember { mutableStateOf(false) }
    Demo("Accordion, Collapsible") {
        Accordion(listOf(
            AccordionItem("Camera không lên hình?") { Txt("Kiểm tra Wi-Fi của máy camera và mở lại app.") },
            AccordionItem("Đổi gói thế nào?") { Txt("Vào Tài khoản → Gói.") },
        ), initiallyOpen = setOf(0))
        Collapsible(more, { more = it }, header = { Txt("Thông số kỹ thuật") }) { Muted("720p · 25 fps · H.264") }
    }
    Demo("Tabs (nội dung trong một màn)") {
        Tabs(listOf("live" to "Trực tiếp", "events" to "Sự kiện", "clips" to "Clip"), tab, { tab = it }) { k -> Muted("Nội dung tab: $k") }
    }
    Demo("Progress, CircularProgress, Skeleton") {
        Progress(0.42f, label = "Đang tải clip")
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
    val cams = remember { listOf(DemoCam("Phòng khách", 36, 2), DemoCam("Cửa trước", 12, 0), DemoCam("Phòng em bé", 58, 1), DemoCam("Sân sau", 4, 0)) }
    Demo("SimpleTable") {
        SimpleTable(listOf("Camera", "Sự kiện", "Người xem"), cams.map { listOf(it.name, "${it.events}", "${it.viewers}") }, numeric = setOf(1, 2), columnWidth = 100.dp, caption = "Hôm nay")
    }
    Demo("DataTable: lọc, bấm tiêu đề để sắp xếp") {
        DataTable(cams, listOf(
            TableColumn("Camera", 140.dp, sortKey = { it.name }) { it.name },
            TableColumn("Sự kiện", 100.dp, numeric = true, sortKey = { it.events }) { "${it.events}" },
            TableColumn("Xem", 80.dp, numeric = true, sortKey = { it.viewers }) { "${it.viewers}" },
        ))
    }
    Demo("SearchList (shadcn Command): tìm không cần dấu") {
        SearchList(cams, label = { it.name }, onSelect = {}, description = { "${it.events} sự kiện" })
    }
    Demo("LoadMoreFooter (cuối danh sách)") { LoadMoreFooter(loading = false, hasMore = true, onLoadMore = {}) }
}

@Composable
private fun GalleryMobile() {
    var q by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("home") }
    Demo("SearchBar") { SearchBar(q, { q = it }, onCancel = {}) }
    Demo("SwipeActions (vuốt hàng sang trái)") {
        Box(Modifier.cardStyle()) {
            SwipeActions(end = listOf(SwipeAction("Ghim", AppIcons.Check) {}, SwipeAction("Xoá", AppIcons.Trash, Tone.Danger) {})) {
                SettingsRow("Phòng khách", subtitle = "Trực tuyến · 2 người xem", icon = AppIcons.Home, onClick = {})
            }
        }
    }
    Demo("Stepper, StepDots") {
        Stepper(listOf("Mở app", "Quét mã", "Xong"), current = 1)
        Center(Modifier.fillMaxWidth()) { StepDots(4, 1) }
    }
    Demo("Fab") {
        Box(Modifier.fillMaxWidth().height(90.dp).cardStyle()) {
            Fab(AppIcons.Plus, "Thêm camera", {}, Modifier.align(Alignment.BottomEnd).p(3), label = "Thêm camera")
        }
    }
    Demo("AdaptiveNav: tab dưới trên điện thoại, thanh bên khi màn rộng") {
        Box(Modifier.fillMaxWidth().height(220.dp).cardStyle()) {
            AdaptiveNav(listOf(TabItem("home", "Trang chủ", AppIcons.Home), TabItem("events", "Sự kiện", AppIcons.Bell), TabItem("me", "Tài khoản", AppIcons.User)), tab, { tab = it }) {
                Center(Modifier.fillMaxSize()) { Muted("Nội dung: $tab") }
            }
        }
    }
}
