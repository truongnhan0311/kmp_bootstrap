# appkit-ui

Component Material 3 đặt tên và API theo shadcn (Card, Button, Input, Badge, Alert…) cùng theme sinh từ **CSS của web**, để web và app dùng chung một bảng màu.
Không phụ thuộc module nào khác. Thêm component: viết một `@Composable` chỉ đọc `A.colors` / `A.type`, không giữ màu cứng.

```kotlin
commonMain.dependencies { implementation("kmp.bootstrap:appkit-ui") }
```

## Theme từ CSS

`tools/shadcn-theme.mjs` đọc biến `--background`, `--primary`, `--muted-foreground`… (hex, rgb, hsl, **oklch** của shadcn mới, `var()` lồng nhau)
và sinh `AppColors` sáng/tối. Token thiếu rơi về token liên quan; thiếu hẳn thì báo lỗi rõ. Token riêng của app (vùng công suất, màu biểu đồ…)
vào `colors.extra("tên")`. Chạy test của bộ sinh: `node --test tools/*.test.mjs`.

<!-- snippet: ui-theme -->
```kotlin
// 1) sinh màu từ CSS của web (một lần, hoặc mỗi khi đổi màu):
//    node tools/shadcn-theme.mjs ../web/src/index.css --package com.acme --name Acme --out src/commonMain/kotlin/com/acme/AcmeColors.kt
//    (shadcn mặc định: :root sáng, .dark tối;  nếu CSS khác thì thêm --light "<selector>" --dark "<selector>")
// 2) bọc app:
@Composable
fun AcmeApp(dark: AppColors, light: AppColors) {
    AppTheme(light = light, dark = dark, mode = ThemeMode.System) {      // System / Light / Dark
        LoginScreen()
    }
}
```
<!-- /snippet -->

## Layout như viết TSX

Compose đã khai báo giống TSX; kit thêm tên quen thuộc của Tailwind/Bootstrap để khỏi nhớ `Arrangement`, `PaddingValues`…
Thang khoảng cách **1 đơn vị = 4dp** (`p(4)` = 16dp, `gap = 3` = 12dp). Mọi màu lấy từ token theme, không có màu cứng.

| React (TSX) | Compose (kit này) |
|---|---|
| `<div className="flex flex-col gap-3">` | `Stack(gap = 3) { … }` |
| `<div className="flex items-center gap-2">` | `Inline(gap = 2) { … }` (`spread = true` = `justify-between`) |
| `<div className="flex flex-wrap gap-2">` | `Wrap { … }` |
| `<div className="grid grid-cols-2 gap-3">` | `Grid(columns = 2) { cell { … }; cell { … } }` |
| `className="p-4 px-5 pt-2"` | `Modifier.p(4).px(5).pt(2)` |
| `className="rounded-lg border bg-card"` | `Modifier.cardStyle()` hoặc `.rounded(Radius.Lg).bgCard().bordered()` |
| `<Button variant="outline" size="sm">` | `AppButton("Lưu", onClick, variant = ButtonVariant.Outline, size = ButtonSize.Sm)` |
| `<Badge>`, `<Card>`, `<Input>`, `<Alert>` | `Badge`, `AppCard`, `AppField`, `AppAlert` |
| `<hr />`, `max-w-xl mx-auto` | `Divider()`, `Container(maxWidth = 640.dp)` |

<!-- snippet: ui-layout -->
```kotlin
@Composable
fun LayoutDemo() {
    Stack(gap = 4, modifier = Modifier.p(5)) {                       // flex-col gap-4 p-5
        Inline(gap = 2) { Badge("mới"); Txt("Tiêu đề") }              // flex items-center gap-2
        Grid(columns = 2, gap = 3) {                                  // grid grid-cols-2 gap-3
            cell { AppCard { Stat("Thể lực", "43") } }
            cell { AppCard { Stat("Mệt", "61") } }
        }
        Box(Modifier.p(3).cardStyle()) { Txt("Khối tự vẽ trông như thẻ") }   // p-3 rounded-lg border bg-card
        AppButton("Lưu", onClick = {}, variant = ButtonVariant.Outline, size = ButtonSize.Sm, fullWidth = true)
    }
}
```
<!-- /snippet -->

## Khung màn hình

`AppScaffold` (thanh trên + nội dung + thanh dưới; `TabItem` nhận `icon`) → `AppHeader` (tiêu đề, nút quay lại, nút bên phải) → `Page` (cuộn dọc có lề) → `TabBar` (tab dưới).
Rút từ UI của Taper nên khớp cách app thật dựng màn. Còn có `Section`, `ListItem`, `EmptyState`.

## Block (kiểu Bootstrap)

Mỗi block là một khối trang hoàn chỉnh — đưa dữ liệu vào, ghép chồng trong `Page { }`. Muốn khác thì chép block ra sửa (đều ngắn).

| Block | Dùng cho |
|---|---|
| `HeroBlock` | câu chào lớn + phụ đề serif + nút hành động |
| `StatGridBlock` | lưới ô chỉ số (nhãn + số mono) |
| `FeatureGridBlock` | lưới thẻ lối tắt / tính năng, bấm được |
| `ListBlock` | danh sách trong một thẻ, có đường kẻ, có trạng thái rỗng |
| `CtaBlock` | thẻ kêu gọi hành động viền màu chính |
| `BadgesBlock` | hàng nhãn tự xuống dòng |

<!-- snippet: ui-blocks -->
```kotlin
@Composable
fun HomeWithBlocks() {
    Page {
        HeroBlock("Chào buổi sáng", "Hôm nay bạn muốn làm gì?", action = { AppButton("Bắt đầu", onClick = {}) })
        StatGridBlock(title = "Tuần này", items = listOf(StatItem("Buổi tập", "4"), StatItem("Thể lực", "43")))
        ListBlock("Gần đây", items = listOf(ListRow("Đạp buổi sáng", "1h13 · 32 km", trailing = "81 TSS")))
        CtaBlock("Nối nguồn dữ liệu", "Buổi tập sẽ tự về.", actionLabel = "Nối ngay", onAction = {})
    }
}
```
<!-- /snippet -->

## Icon (SVG)

Icon là **file `.svg`**, không vẽ tay trong code. `appkit-ui/icons/` có 14 icon sẵn (home, list, search, user, settings, calendar, chart, bell, plus, chevron-right, check, x, arrow-left, sun).
`tools/svg-to-kotlin.mjs` biến thư mục SVG thành object `AppIcons` (`chevron-right.svg` → `AppIcons.ChevronRight`); bộ đọc SVG (`SvgParser`, ở `appkit-core`, có test)
đổi path/line/polyline/polygon/circle/ellipse/rect thành đường path và `AppIcon` vẽ bằng màu của theme (`stroke="currentColor"`). Không hỗ trợ gradient, transform, text, CSS (gặp thì bỏ qua, không ném lỗi).

**Thêm icon của bạn** (Lucide, Heroicons, Feather, Tabler dùng được nguyên file):

```sh
cp ~/Downloads/heart.svg appkit-ui/icons/
node tools/svg-to-kotlin.mjs appkit-ui/icons --package kmp.bootstrap.appkit.ui --out appkit-ui/src/commonMain/kotlin/kmp/bootstrap/appkit/ui/AppIcons.kt
# → AppIcons.Heart
```
App có thư mục icon riêng: chạy script với `--package` và `--object` của app (ví dụ `--object MyIcons`) để không lẫn với bộ của kit.

<!-- snippet: ui-icons -->
```kotlin
@Composable
fun IconsDemo() {
    Inline(gap = 3) {
        AppIcon(AppIcons.Home)                                                  // 20dp, màu chữ (icon là file .svg → AppIcons)
        AppIcon(AppIcons.Search, size = 24.dp, color = A.colors.primary)        // đổi cỡ và màu
        AppButton("Thêm buổi", onClick = {}, icon = AppIcons.Plus)              // nút có icon (icon cùng màu chữ nút)
    }
    TabBar(listOf(TabItem("home", "Trang chủ", AppIcons.Home), TabItem("me", "Hồ sơ", AppIcons.User)), selected = "home") { }   // tab có icon
    AppIcon("<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\"><path d=\"M5 12h14\"/></svg>")           // hoặc SVG bất kỳ dạng chuỗi
}
```
<!-- /snippet -->

## App mẫu 5 tab (điểm xuất phát)

`StarterApp` ghép khung màn + icon + các block với dữ liệu giả, năm tab: **Trang chủ, Hoạt động, Tìm kiếm, Hồ sơ, Cài đặt** (mỗi tab một màn mẫu).
**Chép `StarterHome.kt` (khung + điều hướng) và `StarterPages.kt` (các trang) vào app rồi thay dữ liệu thật.** Không có logic, không gọi mạng.
Thêm tab = thêm giá trị vào `StarterTab` + một nhánh `when` ở `StarterApp`; thêm trang con = thêm một `StarterRoute`.

| Trang | Hàm | Ghép từ |
|---|---|---|
| Đăng nhập, Đăng ký | `StarterLoginPage`, `StarterRegisterPage` | `HeroBlock`, `AppField`, `AppAlert`, `AppButton` (toàn màn hình, không có header/tab) |
| Trang chủ | `StarterHomeScreen` | `HeroBlock`, `StatGridBlock`, `FeatureGridBlock`, `ListBlock`, `CtaBlock` |
| Hoạt động | `StarterActivitiesScreen` | `ScreenHeader`, `ListBlock` (có trạng thái rỗng) |
| Tìm kiếm | `StarterSearchScreen` | `AppField`, `BadgesBlock`, `ListBlock`, `EmptyState` |
| Chi tiết | `StarterDetailPage` | `HeroBlock`, `StatGridBlock`, `BarChart`, `ListBlock`, ô ghi chú |
| Lịch | `StarterCalendarPage` | `Grid(columns = 7)` ô ngày có chấm mức tải, `ListBlock` của ngày chọn |
| Xu hướng | `StarterTrendsPage` | `Segmented`, `LineChart`, `StatGridBlock`, `CtaBlock` |
| Hồ sơ, Cài đặt | `StarterProfileScreen`, `StarterSettingsScreen` | `Avatar`, `Segmented`, `ListBlock` có mũi tên |

**Dữ liệu mẫu nằm MỘT chỗ:** `StarterData.Dummy` trong `StarterData.kt` (người dùng, buổi tập, chỉ số, lịch, biểu đồ, cú ra sức). Các trang chỉ đọc từ `StarterData`;
muốn nối dữ liệu thật thì dựng một `StarterData` từ API của bạn và truyền `StarterApp(data = …)` — không phải sửa trang nào. Mặc định luôn là dữ liệu giả, không gọi mạng.

Biểu đồ (`BarChart`, `LineChart` trong `Charts.kt`) chỉ **vẽ** số đã tính sẵn; muốn zoom/dò giá trị thì tự viết thêm trong app.

<!-- snippet: ui-scaffold -->
```kotlin
@Composable
fun AppFrame(dark: AppColors, light: AppColors) {
    StarterHome(dark, light)        // trang chủ mẫu đầy đủ: header + nội dung (các block) + tab dưới — chép StarterHome.kt rồi thay dữ liệu
}
```
<!-- /snippet -->

## Component

Quy ước chữ (đổi được qua `AppTypography`): `sans` cho giao diện, `mono` cho **mọi con số**, `serif` cho câu do người/AI viết.

**Font nhúng là mặc định** (`kitTypography()`, file `Fonts.kt`): Inter cho giao diện và câu văn, JetBrains Mono cho số; đã cắt còn
Latin + tiếng Việt (~830 KB, OFL, `appkit-ui/FONT-LICENSES.txt`). `AppTheme` áp cho cả `AppTypography` lẫn kiểu chữ Material, nên
`Text("…")` không truyền style cũng dùng font nhúng. **Đừng quay về font hệ thống trên iOS**: chữ vẽ bằng font hệ thống từng nạp lỗi
(Taper) và từng mất hết chữ cho tới khi tắt hẳn app (Recam, 12/2026). Muốn font riêng: truyền `typography = AppTypography(sans = …)`.

Log (comp `ui`): `text check` lúc mở app và mỗi lần app gọi `KitFonts.check("resume")` (gọi khi app trở lại từ nền), ghi độ rộng câu
mẫu đo bằng font nhúng và font hệ thống (`embedded_w`, `system_w`, `same_as_system`); `text check failed` khi đo ra 0 hoặc ném lỗi;
`font file unreadable` khi file font không có trong gói app. Màn hình mất chữ mà `text check` vẫn ổn: lỗi ở khâu vẽ (GPU), không phải font.
App iOS: font nằm ở `Recam.app/compose-resources/…`, do bước `embedAndSignAppleFrameworkForXcode` chép (cả khi dùng kit nhị phân).

<!-- snippet: ui-components -->
```kotlin
@Composable
fun LoginScreen() {
    ScreenHeader("Đăng nhập", subtitle = "Dùng tài khoản của bạn")       // tiêu đề + câu phụ (chữ serif)
    AppCard {                                                            // thẻ shadcn: nền card, viền border
        AppField(label = "Email", value = "", onChange = {})             // numeric = true cho ô số (chữ mono)
        Gap(8)
        AppButton("Đăng nhập", onClick = {})                             // variant: Default / Outline / Destructive / Ghost
        AppAlert("Sai mật khẩu", destructive = true)                     // thông báo lỗi
    }
    Badge("beta"); Stat("FTP", "250 W")                                  // nhãn nhỏ, ô chỉ số
}
```
<!-- /snippet -->

**Ảnh chụp:** ở máy có Google Maven, `./gradlew :appkit-ui:desktopTest` chụp trang mẫu (`HomeScreenshotTest`) và từng mục của trang trưng bày (`GalleryScreenshotTest`, sáng + tối) vào `appkit-ui/build/screenshots/`. Môi trường chỉ có Maven Central thì chỉ biên dịch được (`compileTestKotlinDesktop`).

## Bộ component kiểu shadcn

Tên và cách dùng theo [shadcn/ui](https://ui.shadcn.com); trùng tên Material thì thêm tiền tố `App`. Mọi màu lấy từ token theme, mọi chữ mặc định
(Huỷ, Đóng, Tìm kiếm, tên thứ/tháng…) đi qua `Language` nên đủ en/vi/zh/es. **Xem tất cả trên máy:** gọi `ComponentGallery(today)` (mục cuối).

| shadcn | Kit | | shadcn | Kit |
|---|---|---|---|---|
| Accordion | `Accordion` | | Input | `AppField`, `InputGroup` |
| Alert | `AppAlert` (`tone`, `title`, `icon`) | | Input Group | `InputGroup` |
| Alert Dialog | `ConfirmDialog` | | Input OTP | `CodeInput` |
| Aspect Ratio | `AspectRatio` | | Item | `SettingsRow`, `SettingsGroup` |
| Avatar | `Avatar`, `AvatarGroup` | | Kbd | `Kbd` |
| Badge | `Badge(text, BadgeVariant)`, `StatusPill` | | Label / Field / Form | `FormField`, `rememberFormState()` |
| Button | `AppButton`, `AppIconButton` | | Pagination | `LoadMoreEffect`, `LoadMoreFooter` |
| Button Group | `ButtonGroup` | | Popover / Hover Card | `Popover` |
| Calendar | `Calendar` | | Progress | `Progress`, `CircularProgress` |
| Card | `AppCard` + `CardHeader`/`CardFooter` | | Radio Group | `RadioGroup` |
| Carousel | `Carousel` | | Resizable | `TwoPane` |
| Chart | `BarChart`, `LineChart` | | Select | `Select` |
| Checkbox | `AppCheckbox` (null = một phần) | | Separator | `Divider`, `VerticalDivider`, `TextDivider` |
| Collapsible | `Collapsible` | | Sheet / Drawer | `Sheet` |
| Combobox | `Combobox` | | Sidebar | `NavRail`, `AdaptiveNav` |
| Command | `SearchList` | | Skeleton | `Skeleton`, `SkeletonList` |
| Context Menu | `ContextMenuArea` | | Slider | `AppSlider`, `AppRangeSlider` |
| Data Table | `DataTable` | | Sonner / Toast | `toast()` + `Toaster()` |
| Date Picker | `DatePicker` | | Switch | `AppSwitch`, `SwitchField` |
| Dialog | `AppDialog` | | Table | `SimpleTable` |
| Dropdown Menu | `AppMenu`, `MoreMenu` | | Tabs / Toggle Group | `Tabs`, `Segmented` |
| Empty | `EmptyState` | | Textarea | `Textarea` |
| Spinner | `Spinner` | | Toggle | `Toggle` |
| Typography | `H1`–`H4`, `Lead`, `Blockquote`, `BulletList`, `InlineCode` | | Tooltip | `Tooltip` |

Thêm cho điện thoại (shadcn không có): `PullToRefresh`, `SwipeActions`, `SearchBar`, `Fab`, `Stepper`, `StepDots`, `ImageViewer`,
`Adaptive`/`windowWidthOf` (ngưỡng 600/840dp). Không làm: Breadcrumb, Menubar, Navigation Menu (điều hướng web; app dùng `TabBar`/`NavHost`).

### Hàng, nút, nhãn, thẻ

<!-- snippet: ui-rows -->
```kotlin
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
```
<!-- /snippet -->

### Form và kiểm hợp lệ

`rememberFormState()` thay cho react-hook-form + zod: lỗi của ô chỉ hiện sau khi người dùng đã gõ hoặc đã bấm gửi; `submit` chỉ gọi khi mọi ô hợp lệ.

<!-- snippet: ui-forms -->
```kotlin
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
```
<!-- /snippet -->

### Chọn, lịch

<!-- snippet: ui-pickers -->
```kotlin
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
```
<!-- /snippet -->

### Hộp thoại, menu, thông báo nổi

`toast(…)` gọi được ở mọi nơi (cả ngoài Composable, ví dụ trong ViewModel); phải có MỘT `Toaster()` ở gốc app thì mới hiện.
Tooltip hiện khi rê chuột (desktop) hoặc nhấn giữ (điện thoại): đừng đặt thông tin quan trọng chỉ trong tooltip.

<!-- snippet: ui-overlays -->
```kotlin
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
```
<!-- /snippet -->

### Hiển thị

<!-- snippet: ui-display -->
```kotlin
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
```
<!-- /snippet -->

### Bảng, tìm, tải thêm

Tìm (`SearchList`, ô lọc của `DataTable`, `searchFilter`) không phân biệt hoa thường và dấu tiếng Việt, mọi từ trong câu tìm đều phải có.

<!-- snippet: ui-data -->
```kotlin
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
```
<!-- /snippet -->

### Điện thoại và bố cục theo cỡ màn

<!-- snippet: ui-mobile -->
```kotlin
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
```
<!-- /snippet -->

### Trang trưng bày

<!-- snippet: ui-gallery -->
```kotlin
@Composable
fun DevMenuGallery(today: LocalDate) {
    ComponentGallery(today)                                                          // mọi component, sáng/tối theo AppTheme
}
```
<!-- /snippet -->

**Chưa kiểm trên máy thật:** cử chỉ (vuốt hàng, kéo làm mới, chụm phóng ảnh, nhấn giữ), bàn phím ảo với `CodeInput`, `Sheet` trên iOS, trợ năng của hệ điều hành.
Phần logic có test JVM (`ComponentLogicTest`); phần vẽ có ảnh chụp desktop (`GalleryScreenshotTest`).

## QrImage

Vẽ mã QR của `QrCode` (appkit-core). Đen trên trắng kể cả ở giao diện tối vì nhiều máy quét không đọc mã đảo màu; viền 4 ô theo chuẩn.

<!-- snippet: ui-qr -->
```kotlin
@Composable
fun InviteQr(inviteUrl: String) {
    QrImage(inviteUrl, size = 220.dp, description = "Mã mời xem camera")   // đen trên trắng kể cả giao diện tối
}
```
<!-- /snippet -->
