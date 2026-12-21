// Thêm Google Maven khi chạy -PdesktopOnly=true để test RUNTIME + ảnh chụp của appkit-ui / appkit-hig chạy được
// (runtime Compose desktop cần androidx.collection, androidx.arch.core — chỉ có trên Google Maven).
//   ./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest :appkit-ui:desktopTest
// Mạng phải cho phép dl.google.com. Không có init script thì hai module này chỉ biên dịch được (compileTestKotlinDesktop).
settingsEvaluated { dependencyResolutionManagement { repositories { google() } } }
