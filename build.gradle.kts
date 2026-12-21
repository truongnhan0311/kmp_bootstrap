buildscript {
    if (providers.gradleProperty("desktopOnly").orNull != "true") {
        repositories { google(); mavenCentral() }
        dependencies { classpath("com.android.tools.build:gradle:${libs.versions.agp.get()}") }
    }
}

plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
}

// Phát hành dạng nhị phân (app khác dùng lại mà không cần mã nguồn kit): mỗi module đăng vào một kho Maven trong
// build/kit-repo; workflow .github/workflows/release.yml nén kho đó thành kit-repo.zip và đính vào GitHub Release của tag.
// App tải zip của phiên bản mình ghim, giải nén rồi khai báo `maven { url = uri(".kit-repo") }`.
subprojects {
    pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
        apply(plugin = "maven-publish")
        extensions.configure<PublishingExtension> {
            repositories { maven { name = "dist"; url = uri(rootProject.layout.buildDirectory.dir("kit-repo")) } }
        }
    }
}
