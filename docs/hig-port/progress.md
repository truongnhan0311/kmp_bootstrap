# Progress — appkit-hig

**Plan:** bước 1–9 trong plan.md đã chạy hết. Không còn bước bị chặn.

**Outputs**
- Module: `appkit-hig/` — `HigColors.kt`, `HigTheme.kt`, `Glass.kt`, `HigLogic.kt`, `HigControls.kt`, `HigList.kt`, `HigBars.kt`, `HigDialogs.kt`, `Adaptive.kt`, `Platform.{desktop,android,ios}.kt`, `NOTICE`
- Test: `appkit-hig/src/commonTest/.../HigLogicTest.kt` (15 test), `appkit-hig/src/desktopTest/.../HigScreenshotTest.kt` (7 ảnh), ví dụ `HigExamples.kt`
- Ảnh: `appkit-hig/build/screenshots/*.png` (không commit, sinh lại bằng test)
- Tài liệu: `docs/hig.md` (6 snippet chép từ ví dụ), `AGENTS.md`, `CHANGELOG.md`, `README.md`
- Công cụ: `tools/google-maven.init.gradle.kts`
- Môi trường: tạo môi trường cloud riêng `kmp_bootstrap` (cho phép dl.google.com) để test runtime Compose chạy được.

**Decisions**
- Không khai phụ thuộc Compose-HIG (cần Kotlin 2.5/CMP 1.13/minSdk 29) → viết lại phần cần thiết, ghi công Apache-2.0.
- Thay thư viện `backdrop` của Kyant bằng `GraphicsLayer` + `BlurEffect` có sẵn ở CMP 1.8. Khúc xạ = phóng đều 4% (không có shader).
- Module riêng `appkit-hig` phụ thuộc `appkit-ui` (`core ← ui ← hig`) để lớp Adaptive dùng lại component shadcn và lấy accent từ `AppColors`.
- Hộp thoại dùng vật liệu gần đục (Popup không có backdrop) — sửa sau khi ảnh cho thấy alert khó đọc.
- `HigIconButton` viết riêng (vòng kính 44dp) — sửa sau khi ảnh cho thấy nút bị kéo dài, icon 4dp.
- Bỏ tự đọc `LocalAppColors` trong `HigTheme` (không bắt lỗi được quanh composable) → accent truyền vào, `AdaptiveTheme` lo việc nối.

**Open issues**
- Chưa chạy Android/iOS thật; chưa build Android/iOS cho module mới (môi trường không có Android SDK/Xcode).
- Không có khúc xạ theo mép, không có góc continuous; trợ năng (giảm trong suốt…) app phải tự đọc từ OS.
- Chưa port: date/time picker, wheel picker UI (chỉ có `HigLogic.wheelIndex`), popover/menu, control UIKit thật (hig-native), icon SF.

**Bước tiếp theo:** chạy app mẫu trên iPhone/Android thật để kiểm blur + hiệu năng lấy mẫu độ sáng; cân nhắc port wheel/date picker.
