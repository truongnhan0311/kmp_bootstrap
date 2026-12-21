# Checks — appkit-hig (chạy 2026-12-19, trên JVM desktop, bản mới nhất)

bước | yêu cầu | verdict | evidence
---|---|---|---
1 | module `appkit-hig` biên dịch | pass | `:appkit-hig:compileKotlinDesktop` BUILD SUCCESSFUL
2 | màu hệ thống khớp bảng Apple, accent nhận từ app | pass | `HigColorsTest` 4/4
2 | label đọc được trên mọi nền (≥15:1), secondary ≥3:1, tương phản cao ≥4.5:1 | pass | `HigColorsTest.labelsReadableOnTheirBackgrounds`
3 | kính làm mờ nội dung phía sau | pass | `hig-settings-light.png`, `hig-settings-dark.png`: dải màu nhoè dưới tab bar
3 | kính trong mờ, không đục | pass | `HigScreenshotTest.glassPanel` lấy điểm ảnh tâm: rgb trong 300..740
3 | chữ trên kính đổi theo độ sáng nền, có vùng trễ | pass | `GlassLogicTest` 3/3
3 | giảm trong suốt → kính đục | pass | `GlassLogicTest.reduceTransparencyMakesGlassOpaque`
4 | segment/slider/stepper: chỉ số, kẹp, nấc | pass | `HigLogicTest` (segmentAt, thumb, stepper/slider)
4 | control hiển thị đúng (nút, switch, segmented, slider, stepper, spinner) | pass | `hig-settings-*.png` (đã mở xem)
4 | nút icon tròn 44dp, icon rõ | pass (sau 1 lần sửa) | lần 1 fail: nút bị kéo dài, icon ~4dp → viết lại `HigIconButton`; ảnh mới đạt
5 | swipe: dừng, vuốt nhanh, full swipe, cao su | pass | `HigLogicTest.swipeSettles`, `rubberBandSlowsPastLimitButKeepsSign`
5 | section inset-grouped, hàng icon/giá trị/chevron/switch | pass | `hig-settings-light.png`
5 | thao tác vuốt bằng tay trên ảnh | unresolved | chưa mô phỏng kéo trong test ảnh; chỉ test logic
6 | tiêu đề lớn co lại, tiêu đề nhỏ hiện ở nửa sau | pass | `HigLogicTest.largeTitle…`, `hig-settings-scrolled.png` (tiêu đề nhỏ "Cài đặt" hiện)
6 | alert đọc được | pass (sau 1 lần sửa) | lần 1 fail: alert quá trong → vật liệu gần đục; `hig-alert.png` đạt
6 | action sheet, bottom sheet | unresolved | biên dịch, chưa có ảnh chụp
7 | Auto = HIG trên Apple, Material nơi khác; ép được | pass | `AdaptiveTest`, `hig-adaptive-hig.png` vs `hig-adaptive-material.png` (cùng accent tím)
8 | tài liệu khớp ví dụ đã biên dịch | pass | `node tools/sync-snippets.mjs --check` → 60 snippet, không lệch
9 | toàn repo `desktopTest` | pass một phần | 318 test, 0 fail ở 9 module; `appkit-mqtt` không tải được thư viện test (Maven Central 429, thử lại 3 lần) — không liên quan thay đổi này
9 | `node --test tools/*.test.mjs` | pass | 9 pass, 0 fail
— | chạy trên Android/iOS thật, build Android/iOS | unresolved | môi trường không có Android SDK/Xcode/thiết bị

## Sau khi gộp vào `dev` (2026-12-21)

bước | yêu cầu | verdict | evidence
---|---|---|---
gộp | xung đột AGENTS.md, CHANGELOG.md giải xong, giữ cả hai phía | pass | không còn dấu `<<<<<<<`
gộp | `appkit-hig` phát hành như module khác (`kitVersion`, `publishLibraryVariants`) | pass | `appkit-hig/build.gradle.kts` theo mẫu `appkit-ui` của dev
9 | toàn repo `desktopTest` trên bản gộp (10 module, kể cả mqtt) | pass | 377 test, 0 fail (tải qua bản sao Maven Central của Google vì 429)
9 | `appkit-hig` 21/21, `appkit-ui` 42/42, ảnh mở xem lại | pass | `hig-settings-light.png`, `hig-adaptive-material.png`
9 | `node --test` 9/9, `sync-snippets --check` | pass | 68 snippet không lệch
