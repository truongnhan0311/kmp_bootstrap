// Adds Google Maven under -PdesktopOnly=true so the RUNTIME + screenshot tests of appkit-ui / appkit-hig can run
// (the Compose desktop runtime needs androidx.collection, androidx.arch.core — only on Google Maven).
//   ./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest :appkit-ui:desktopTest
// The network must allow dl.google.com. Without this init script those two modules only compile (compileTestKotlinDesktop).
settingsEvaluated { dependencyResolutionManagement { repositories { google() } } }
