# Plan — đưa Compose-HIG (Apple HIG + Liquid Glass) vào kmp_bootstrap

Nguồn: `github.com/ienground/compose-hig` (Apache-2.0, fork compose-cupertino). Thư viện cần Kotlin 2.5 / CMP 1.13 / minSdk 29 và
lib `backdrop` của Kyant → **không thể khai phụ thuộc**. Cách làm: viết lại (port) phần cần thiết cho bộ phiên bản của kit
(Kotlin 2.1.21, CMP 1.8.2, minSdk 26), chỉ dùng `foundation` + `ui`, giữ ghi công trong `appkit-hig/NOTICE`.

Phạm vi được phép: module mới `appkit-hig`, `settings.gradle.kts`, `docs/hig.md`, `AGENTS.md`, `CHANGELOG.md`, `README.md`.
Không đổi API module khác.

| # | Bước | Đọc | Ghi | Check | Song song |
|---|---|---|---|---|---|
| 1 | Khung module (gradle, android, settings) | appkit-ui/build.gradle.kts | appkit-hig/* , settings.gradle.kts | `:appkit-hig:compileKotlinDesktop` xanh | — |
| 2 | Nền: màu hệ thống Apple, bảng màu label/fill/background sáng-tối, chữ (Large Title…Caption2), hình, theme + `fromApp` lấy accent từ `AppColors.primary` | hig-core/theme/* | HigColors.kt, HigTheme.kt | test giá trị màu, độ tương phản chữ/ nền ≥ 4.5 | sau 1 |
| 3 | Liquid Glass: backdrop ghi bằng `GraphicsLayer`, blur `BlurEffect`, lăng kính (phóng nhẹ), viền sáng, bóng, đổi màu chữ theo độ sáng nền, `reduceTransparency` → nền đặc | utils/Backdrop.kt, Luminance.kt, LiquidButton | Glass.kt | test hàm độ sáng/chọn màu chữ; ảnh chụp có kính đè nội dung | sau 2 |
| 4 | Control: Button (filled/tinted/gray/plain/glass), Switch, SegmentedControl (trượt + kéo), ActivityIndicator, Stepper, SearchField, Slider | CupertinoButton/Switch/Segmented/… | HigControls.kt, HigInputs.kt | test logic chỉ số segment, bước stepper, kẹp slider; ảnh chụp | sau 2 |
| 5 | Danh sách: Section (insetGrouped/grouped/plain), Row (icon, phụ đề, value, chevron), SwipeRow (hành động hai phía, full swipe) | section/*, CupertinoSwipeBox | HigList.kt | test logic dừng swipe; ảnh chụp | sau 2 |
| 6 | Thanh & hộp thoại: NavigationBar (large title co lại khi cuộn), TabBar kính, AlertDialog, ActionSheet | CupertinoTopBars, NavigationBar, Dialogs | HigBars.kt, HigDialogs.kt | test tiến độ co tiêu đề; ảnh chụp | sau 3 |
| 7 | Adaptive: iOS → HIG, nơi khác → appkit-ui (Material/shadcn), ép được | hig-adaptive | Adaptive.kt + expect/actual | test chọn hệ thiết kế | sau 4 |
| 8 | Tài liệu + ví dụ biên dịch + snippet + AGENTS/CHANGELOG/README | docs/ui.md, tools/sync-snippets.mjs | HigExamples.kt, docs/hig.md | `node tools/sync-snippets.mjs --check` | sau 4–7 |
| 9 | Kiểm toàn bộ | — | checks.md, progress.md | `desktopTest` toàn repo + `node --test` | cuối |

Ghi chú trung thực: không có runtime Android/iOS ở đây → mọi thứ chỉ kiểm trên JVM desktop (test logic + ảnh chụp Skia).
Blur trên Android cần API 31+ (`RenderEffect`); dưới 31 kính rơi về nền mờ đục — chưa thử trên máy thật.
