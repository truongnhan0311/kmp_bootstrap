# appkit-hig

Component theo **Apple Human Interface Guidelines (iOS 26)** kèm **Liquid Glass** cho Compose Multiplatform, viết lại từ
[Compose-HIG](https://github.com/ienground/compose-hig) (Apache-2.0, ghi công ở `appkit-hig/NOTICE`) cho bộ phiên bản của kit
(Kotlin 2.1.21, CMP 1.8.2, minSdk 26). Không kéo thêm thư viện nào ngoài Compose.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-hig") }   // kéo theo appkit-ui + appkit-core
```

| Cần | Dùng |
|---|---|
| theme, màu hệ thống, chữ Dynamic Type | `HigTheme`, `H.colors` / `H.type`, `SystemColors`, `higColors()` |
| một bảng màu cho cả HIG và shadcn/Material, tự chọn theo nền tảng | `AdaptiveTheme`, `Adaptive*`, `DesignSystem` |
| kính | `HigScaffold` (tự nối), `GlassSurface`, `Modifier.liquidGlass`, `rememberHigBackdrop` + `Modifier.higBackdropSource` |
| control | `HigButton` (Filled/Tinted/Gray/Plain/Glass/ProminentGlass), `HigIconButton`, `HigSwitch`, `HigSegmentedControl`, `HigSlider`, `HigStepper`, `HigActivityIndicator`, `HigBadge` |
| danh sách | `HigSection` / `LazyListScope.higSection` (InsetGrouped/Grouped/Plain), `HigRow`, `HigSwipeRow`, `Hairline` |
| thanh | `HigNavigationBar` + `HigLargeTitle` + `rememberLargeTitleCollapse`, `HigTabBar`, `HigBackButton` |
| nhập | `HigSearchField`, `HigTextField` |
| hộp thoại | `HigAlertDialog`, `HigActionSheet`, `HigBottomSheet` |

## Theme

<!-- snippet: hig-theme -->
```kotlin
@Composable
fun AcmeHigApp(light: AppColors, dark: AppColors) {
    // Một bảng màu (sinh từ CSS web) cho cả hai hệ; Auto = HIG trên iOS, shadcn/Material ở nơi khác.
    AdaptiveTheme(light = light, dark = dark, mode = ThemeMode.System, design = DesignSystem.Auto) {
        SettingsScreen()
    }
    // Chỉ muốn giao diện Apple ở mọi nền tảng:  HigTheme(accent = light.primary) { SettingsScreen() }
}
```
<!-- /snippet -->

`accent` của HIG là `primary` trong bảng màu sinh từ CSS (`tools/shadcn-theme.mjs`) nên web, Android và iOS cùng một màu nhấn.
Màu hệ thống (`SystemColors.blue`, `.red`, …) có đủ 4 biến thể sáng/tối × thường/tương phản cao. Trợ năng (giảm trong suốt,
tăng tương phản, giảm chuyển động) **app tự đọc từ hệ điều hành** rồi truyền `HigAccessibility(...)`; kit chưa đọc tự động.

## Màn hình: scaffold, thanh điều hướng, tab bar

<!-- snippet: hig-scaffold -->
```kotlin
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
```
<!-- /snippet -->

`HigScaffold` ghi nội dung làm backdrop cho thanh trên/dưới; nội dung nhận `padding` để cuộn qua **dưới** kính.
Tiêu đề lớn là item đầu của danh sách (cuộn cùng nội dung như UIKit). Tiêu đề nhỏ trên thanh hiện dần khi tiêu đề lớn đã khuất.

## Control

<!-- snippet: hig-controls -->
```kotlin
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
```
<!-- /snippet -->

Segmented control: chạm để chọn, hoặc kéo con trượt (rung nhẹ khi qua ô, thả thì về ô gần nhất). Switch iOS 26 (64×28, núm giãn khi nhấn).
Mọi chữ hiển thị (nhãn, chữ gợi ý, nhãn trợ năng) là tham số: lấy từ `Language`/`Msg` của app.

## Hàng vuốt

<!-- snippet: hig-swipe -->
```kotlin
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
```
<!-- /snippet -->

Thả quá 60% bề rộng thì chạy hành động đầu tiên (`fullSwipe = false` để tắt, khi đó kéo quá vùng nút sẽ chậm dần kiểu cao su).
Trình đọc màn hình thấy các hành động như custom action.

## Hộp thoại

<!-- snippet: hig-dialogs -->
```kotlin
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
```
<!-- /snippet -->

2 nút → nằm ngang (Huỷ bên trái), 3 nút trở lên → xếp dọc (Huỷ cuối). Hộp thoại nằm trong Popup (cửa sổ riêng) nên không có gì để
làm mờ: dùng vật liệu gần đục như iOS khi không blur được.

## Liquid Glass tự dựng

<!-- snippet: hig-glass -->
```kotlin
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
```
<!-- /snippet -->

Cách hoạt động: nguồn ghi nội dung vào một `GraphicsLayer`; mỗi mảnh kính vẽ lại phần nằm dưới nó, phóng 4% (khúc xạ),
tăng bão hoà 1.2, làm mờ 16dp (`BlurEffect`), phủ màu kính (sáng: trắng 38%, tối: xám 36%), ánh dọc, viền sáng 0.5dp, bóng mềm.
Chữ trên kính đổi đen/trắng theo độ sáng nền (lấy mẫu 5×5 mỗi 300ms, có vùng trễ để không nhấp nháy).

**Giới hạn, nói rõ:**
- Không có khúc xạ theo pháp tuyến mép như iOS 26 thật (cần shader; CMP 1.8 chưa có API chung) — chỉ phóng đều.
- Android: blur cần API 31+; máy cũ hơn thấy màu phủ không mờ. **Chưa chạy trên máy Android/iOS thật**, chỉ kiểm bằng ảnh Skia desktop.
- Kính phải là **anh em** của nguồn, không nằm bên trong nó (lỡ nằm trong thì chỉ vẽ màu phủ, không đệ quy).
- `HigScaffold` gỡ `LocalHigBackdrop` bên trong nội dung, nên nút kính đặt trong danh sách không có gì để làm mờ → nền gần đục.
- Góc bo là bo tròn thường, chưa phải "continuous corner" của Apple.

## Adaptive: iOS ra Apple, nơi khác ra shadcn/Material

<!-- snippet: hig-adaptive -->
```kotlin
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
```
<!-- /snippet -->

`DesignSystem.Auto` (mặc định) = HIG khi `isApplePlatform`, còn lại appkit-ui. Ép cả app bằng `AdaptiveTheme(design = ...)`,
một nhánh bằng `ProvideDesignSystem(...)`.

## Kiểm

```sh
./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest   # logic + ảnh chụp, cần dl.google.com
./gradlew -PdesktopOnly=true :appkit-hig:compileTestKotlinDesktop                            # chỉ Maven Central: chỉ biên dịch được
```
Ảnh ra ở `appkit-hig/build/screenshots/` (cài đặt sáng/tối, đã cuộn dưới kính, tấm kính, alert, adaptive Material vs HIG).
