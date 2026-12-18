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

/** VÍ DỤ bộ component kiểu shadcn: đoạn giữa `// region` và `// endregion` được chép vào docs/ui.md (node tools/sync-snippets.mjs). */

// region: ui-rows
@Composable
fun CameraSettings(name: String, onRename: () -> Unit, onRemove: () -> Unit) {
    var motion by remember { mutableStateOf(true) }
    SettingsGroup("Camera", footer = "Tắt phát hiện chuyển động thì không có thông báo.") {
        row("Tên", value = name, icon = AppIcons.Home, onClick = onRename)          // có onClick → tự có mũi tên
        switch("Phát hiện chuyển động", motion, { motion = it }, icon = AppIcons.Bell)  // bấm cả hàng cũng đổi
        row("Gỡ camera", icon = AppIcons.Trash, destructive = true, chevron = false, onClick = onRemove)
    }
    Inline {
        StatusPill("Trực tuyến", Tone.Success)                                       // chấm màu + chữ
        Badge("Plan", BadgeVariant.Secondary)
        AppIconButton(AppIcons.Settings, "Cài đặt camera", onClick = {})             // nút chỉ có icon: luôn có nhãn trợ năng
    }
    AppCard {
        CardHeader("Gói Plan", "Xem tối đa 4 người cùng lúc.", action = { Badge("Đang dùng", BadgeVariant.Outline) })
        CardFooter { AppButton("Gia hạn", onClick = {}, size = ButtonSize.Sm) }
    }
}
// endregion

// region: ui-forms
@Composable
fun RenameForm(onSave: (String, String) -> Unit) {
    val form = rememberFormState()
    val name = form.field("name", required = true)                                   // trống → "Bắt buộc" (theo ngôn ngữ)
    val email = form.field("email") { if (it.isNotEmpty() && "@" !in it) "Email không hợp lệ" else null }
    Stack(gap = 4) {
        AppField("Tên camera", name)                                                 // lỗi chỉ hiện sau khi gõ hoặc bấm Lưu
        AppField("Email nhận thông báo", email, placeholder = "ban@vidu.com")
        AppButton("Lưu", onClick = { form.submit { v -> onSave(v.getValue("name"), v.getValue("email")) } }, fullWidth = true)
    }
}

@Composable
fun MoreInputs() {
    var price by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    InputGroup(price, { price = it }, prefix = "₫", suffix = "/tháng", numeric = true, placeholder = "0")
    Textarea("Ghi chú", note, { note = it }, maxLength = 200)                       // tự đếm ký tự, gõ quá thì cắt
    CodeInput(code, { code = it }, length = 6, onComplete = { /* gửi mã */ }, label = "Mã ghép đôi")   // dán "12 34-56" vẫn được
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
    SwitchField("Thông báo", on, { on = it }, description = "Khi có chuyển động")
    AppCheckbox(true, {}, "Lưu clip")                                                // null = "chọn một phần"
    RadioGroup(listOf(Option("auto", "Tự động"), Option("hd", "Luôn HD")), quality, { quality = it })
    AppSlider(level, { level = it }, label = "Độ nhạy", valueText = "${(level * 100).toInt()}%")
    Select(listOf(Option("vi", "Tiếng Việt"), Option("en", "English")), lang, { lang = it })   // danh sách ngắn
    Combobox(listOf("Asia/Ho_Chi_Minh", "Asia/Tokyo").map { Option(it, it) }, null, {}, title = "Múi giờ")   // danh sách dài, có tìm
    DatePicker(day, { day = it }, today = today, max = today)                       // bấm mở lịch trong sheet
    Calendar(today, selected = day, onSelect = { day = it }, marked = setOf(today))  // chấm = ngày có sự kiện
}
// endregion

// region: ui-overlays
@Composable
fun RemoveCameraButton(onRemove: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    AppButton("Gỡ camera", onClick = { ask = true }, variant = ButtonVariant.Destructive)
    ConfirmDialog(ask, "Gỡ camera?", "Camera sẽ không còn trong danh sách.", confirmLabel = "Gỡ", destructive = true,
        onConfirm = { onRemove(); toast("Đã gỡ camera", Tone.Success, actionLabel = "Hoàn tác", onAction = {}) },
        onDismiss = { ask = false })
}

@Composable
fun CameraRowMenu() {
    MoreMenu(listOf(                                                                 // nút "⋯" mở menu
        MenuItem("Đổi tên", onClick = {}, icon = AppIcons.Settings),
        MenuSeparator,
        MenuItem("Gỡ", onClick = {}, icon = AppIcons.Trash, destructive = true),
    ))
    Tooltip("Thông báo khi có chuyển động") { AppIconButton(AppIcons.Bell, "Thông báo", onClick = {}) }
}

@Composable
fun AppRoot(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        content()
        Toaster()                                                                    // MỘT lần ở gốc app; toast("…") gọi từ đâu cũng được
    }
}
// endregion

// region: ui-display
@Composable
fun HelpScreen(loading: Boolean, uploaded: Float?) {
    var tab by remember { mutableStateOf("faq") }
    Tabs(listOf("faq" to "Câu hỏi", "contact" to "Liên hệ"), tab, { tab = it }) { key ->
        if (key == "faq") Accordion(listOf(
            AccordionItem("Camera không lên hình?") { Txt("Kiểm tra Wi-Fi của máy camera.") },
            AccordionItem("Đổi gói thế nào?") { Txt("Vào Tài khoản → Gói.") },
        )) else Txt("support@vidu.com")
    }
    if (loading) SkeletonList(rows = 3) else Progress(uploaded, label = "Đang gửi log")   // null = chưa biết bao lâu
    AspectRatio(16f / 9f) { /* video */ }
    Carousel(pageCount = 3) { page -> H3("Bước ${page + 1}") }
}
// endregion

// region: ui-data
data class CamRow(val name: String, val events: Int)

@Composable
fun CameraTable(cams: List<CamRow>, onOpen: (CamRow) -> Unit) {
    DataTable(cams, listOf(                                                          // ô lọc + bấm tiêu đề để sắp xếp
        TableColumn("Camera", sortKey = { it.name }) { it.name },
        TableColumn("Sự kiện", numeric = true, sortKey = { it.events }) { "${it.events}" },
    ), onRowClick = onOpen)
    SearchList(cams, label = { it.name }, onSelect = onOpen)                         // gõ "phong khach" ra "Phòng khách"
}

@Composable
fun EventFeed(events: List<String>, loading: Boolean, hasMore: Boolean, loadMore: () -> Unit) {
    val state = rememberLazyListState()
    LoadMoreEffect(state, loading, hasMore, onLoadMore = loadMore)                   // cuộn gần cuối → tải trang kế (không gọi trùng)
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
    val tabs = listOf(TabItem("home", "Trang chủ", AppIcons.Home), TabItem("me", "Tài khoản", AppIcons.User))
    AdaptiveNav(tabs, tab, onSelect = { tab = it }) {                                // điện thoại: tab dưới · màn rộng: thanh bên
        Box(Modifier.fillMaxSize()) {
            PullToRefresh(refreshing, onRefresh) {
                LazyColumn {
                    item { SearchBar(query, { query = it }) }
                    items(searchFilter(cams, query) { it.name }) { cam ->
                        SwipeActions(end = listOf(SwipeAction("Xoá", AppIcons.Trash, Tone.Danger) { onDelete(cam) })) {
                            SettingsRow(cam.name, subtitle = "${cam.events} sự kiện", onClick = {})
                        }
                    }
                }
            }
            Fab(AppIcons.Plus, "Thêm camera", onClick = {}, Modifier.align(Alignment.BottomEnd).p(4))
        }
    }
}

@Composable
fun ListDetail(list: @Composable () -> Unit, detail: @Composable () -> Unit) {
    Adaptive(compact = { list() }, expanded = { TwoPane(first = list, second = detail) })   // như CSS responsive
}
// endregion

// region: ui-gallery
@Composable
fun DevMenuGallery(today: LocalDate) {
    ComponentGallery(today)                                                          // mọi component, sáng/tối theo AppTheme
}
// endregion

