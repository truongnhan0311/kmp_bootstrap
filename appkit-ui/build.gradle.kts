import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// appkit-ui: Material 3 components + a theme generated from shadcn CSS (tools/shadcn-theme.mjs) + SVG icons. Needs only appkit-core (SVG reader).
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeMultiplatform)
}

// -PdesktopOnly=true: build the JVM target only (CI, sandboxes without Android SDK/Xcode). By default builds Android + iOS + desktop.
val desktopOnly = providers.gradleProperty("desktopOnly").orNull == "true"
group = "kmp.bootstrap"   // lets includeBuild substitute `kmp.bootstrap:appkit-ui` with this module
version = providers.gradleProperty("kitVersion").getOrElse("0.1.0")   // releases: -PkitVersion (tools/publish, .github/workflows/release.yml)

if (!desktopOnly) apply(plugin = "com.android.library")
if (desktopOnly) {
    // Maven Central only: drop two androidx libraries that Compose metadata still points to but the desktop build does not use.
    configurations.configureEach {
        exclude(group = "androidx.annotation")
        exclude(group = "androidx.lifecycle")
    }
}

kotlin {
    jvm("desktop") { compilerOptions.jvmTarget.set(JvmTarget.JVM_17) }
    if (!desktopOnly) {
        androidTarget { compilerOptions.jvmTarget.set(JvmTarget.JVM_17); publishLibraryVariants("release") }
        iosX64(); iosArm64(); iosSimulatorArm64()
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":appkit-core"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)   // embedded fonts (composeResources/font), see Fonts.kt
        }
        commonTest.dependencies { implementation(kotlin("test")) }
        if (!desktopOnly) {
            val androidMain by getting { dependencies { implementation(libs.androidx.activity.compose) } }
        }
        val desktopMain by getting { dependencies { implementation(compose.desktop.currentOs) } }
    }
}

// Embedded fonts: the Res class lives in the kit's own package (no clash with the app's Res), public so apps can use the kit fonts.
compose.resources {
    publicResClass = true
    packageOfResClass = "kmp.bootstrap.appkit.ui.res"
    generateResClass = always
}

if (!desktopOnly) apply(from = "android.gradle.kts")
