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
 * VÍ DỤ của appkit-hig — biên dịch và được HigScreenshotTest dựng ra ảnh. Tài liệu docs/hig.md chép từ đây
 * (node tools/sync-snippets.mjs). Chữ hiển thị trong ví dụ là chữ minh hoạ; app thật lấy từ Language/Msg.
 */

// region: hig-theme
@Composable
fun AcmeHigApp(light: AppColors, dark: AppColors) {
    // Một bảng màu (sinh từ CSS web) cho cả hai hệ; Auto = HIG trên iOS, shadcn/Material ở nơi khác.
    AdaptiveTheme(light = light, dark = dark, mode = ThemeMode.System, design = DesignSystem.Auto) {
        SettingsScreen()
    }
    // Chỉ muốn giao diện Apple ở mọi nền tảng:  HigTheme(accent = light.primary) { SettingsScreen() }
}
// endregion

// region: hig-scaffold
@Composable
fun SettingsScreen() {
    val list = rememberLazyListState()
    val collapse by rememberLargeTitleCollapse(list)                  // 0 = tiêu đề lớn, 1 = đã thu vào thanh
    var tab by remember { mutableIntStateOf(0) }
    HigScaffold(
        topBar = {
            HigNavigationBar("Cài đặt", collapse = collapse,
                trailing = { HigIconButton(AppIcons.Plus, onClick = {}, contentDescription = "Thêm") })
        },
        bottomBar = {
            HigTabBar(
                tabs = listOf(HigTab("Trang chủ", AppIcons.Home), HigTab("Lịch", AppIcons.Calendar, badge = 3), HigTab("Cài đặt", AppIcons.Settings)),
                selected = tab, onSelect = { tab = it },
                accessory = { HigIconButton(AppIcons.Search, onClick = {}, contentDescription = "Tìm kiếm") },
            )
        },
    ) { padding ->
        LazyColumn(state = list, contentPadding = padding) {          // nội dung chạy dưới kính của thanh trên/dưới
            item { HigLargeTitle("Cài đặt") }
            item { ControlsDemo() }
            higSection(key = "account", header = "TÀI KHOẢN", footer = "Đồng bộ qua iCloud khi bật.") {
                row("Hồ sơ", subtitle = "an@example.com", icon = AppIcons.User, iconBackground = SystemColors.blue.light, chevron = true, onClick = {})
                row("Thông báo", icon = AppIcons.Bell, iconBackground = SystemColors.red.light, value = "Bật", chevron = true, onClick = {})
                item(separatorInset = 60.dp) { SyncRow() }
            }
            item { PhotoStrip() }
            higSection(key = "inbox", header = "HỘP THƯ") {
                item { InboxRow("Hoá đơn tháng 12") }
                item { InboxRow("Lịch họp thứ Hai") }
            }
        }
    }
}
// endregion

@Composable
private fun SyncRow() {
    var on by remember { mutableStateOf(true) }
    HigRow("Đồng bộ", icon = AppIcons.Check, iconBackground = SystemColors.green.light, trailing = { HigSwitch(on, { on = it }) })
}

// region: hig-controls
@Composable
fun ControlsDemo() {
    var mode by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(0.6f) }
    var count by remember { mutableStateOf(2.0) }
    var query by remember { mutableStateOf("") }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HigSearchField(query, { query = it }, placeholder = "Tìm kiếm", clearLabel = "Xoá")
        HigSegmentedControl(listOf("Ngày", "Tuần", "Tháng"), mode, { mode = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            HigButton("Lưu", onClick = {})                                           // Filled (prominent)
            HigButton("Chia sẻ", onClick = {}, style = HigButtonStyle.Tinted)
            HigButton("Xoá", onClick = {}, style = HigButtonStyle.Gray, destructive = true)
            HigActivityIndicator()
        }
        HigSlider(volume, { volume = it })
        Row(verticalAlignment = Alignment.CenterVertically) {
            HigText("Số người: ${count.toInt()}", Modifier.weight(1f))
            HigStepper(count, { count = it }, range = 1.0..10.0)
        }
    }
}
// endregion

// region: hig-swipe
@Composable
fun InboxRow(subject: String) {
    HigSwipeRow(
        startActions = listOf(HigSwipeAction("Đã đọc", SystemColors.blue.light, AppIcons.Check) { /* đánh dấu */ }),
        endActions = listOf(
            HigSwipeAction("Xoá", SystemColors.red.light, AppIcons.X) { /* xoá */ },
            HigSwipeAction("Gắn cờ", SystemColors.orange.light, AppIcons.Bell) { /* gắn cờ */ },
        ),
    ) { HigRow(subject, subtitle = "Vuốt trái/phải để xem hành động") }
}
// endregion

/** Dải màu để thấy rõ kính làm mờ + khúc xạ khi cuộn qua dưới thanh. */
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
        title = "Xoá ghi chú?", message = "Không thể hoàn tác thao tác này.",
        actions = listOf(
            HigDialogAction("Huỷ", HigActionRole.Cancel) {},
            HigDialogAction("Xoá", HigActionRole.Destructive, onDelete),
        ),
    )
}
// endregion

// region: hig-glass
@Composable
fun GlassOverPhoto() {
    val backdrop = rememberHigBackdrop()
    Box(Modifier.fillMaxSize()) {
        // 1) nội dung phía sau — được ghi lại làm nền cho kính
        Box(Modifier.fillMaxSize().higBackdropSource(backdrop).background(Brush.linearGradient(listOf(Color(0xFF4D96FF), Color(0xFFFF6B9A)))))
        // 2) kính là ANH EM của nguồn (không lồng bên trong): mờ + khúc xạ + viền sáng, chữ tự đổi đen/trắng theo nền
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
    // Cùng một code: iOS ra giao diện Apple, Android/desktop ra shadcn/Material — màu chung từ AppColors.
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AdaptiveSegmented(listOf("Ngày", "Tuần", "Tháng"), seg, { seg = it })
        Row(verticalAlignment = Alignment.CenterVertically) { HigText("Thông báo", Modifier.weight(1f)); AdaptiveSwitch(on, { on = it }) }
        AdaptiveButton("Tiếp tục", onClick = { ask = true }, fullWidth = true)
        AdaptiveButton("Để sau", onClick = {}, primary = false, fullWidth = true)
        AdaptiveProgress()
    }
    AdaptiveAlertDialog(ask, { ask = false }, "Gửi báo cáo?", actions = listOf(
        HigDialogAction("Huỷ", HigActionRole.Cancel) {}, HigDialogAction("Gửi", HigActionRole.Preferred) {},
    ))
}
// endregion
