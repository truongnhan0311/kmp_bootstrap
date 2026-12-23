import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// appkit-iot: a Tuya-style device protocol shared by every IoT app — device request signing, device MQTT password,
// header + msg message envelope, readable pairing codes, typed data points. Needs only appkit-core, no networking.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
}

// -PdesktopOnly=true: build the JVM target only (CI, sandboxes without Android SDK/Xcode). By default builds Android + iOS + desktop.
val desktopOnly = providers.gradleProperty("desktopOnly").orNull == "true"
group = "kmp.bootstrap"   // lets includeBuild substitute `kmp.bootstrap:appkit-iot` with this module
version = providers.gradleProperty("kitVersion").getOrElse("0.1.0")   // releases: -PkitVersion (tools/publish, .github/workflows/release.yml)

if (!desktopOnly) apply(plugin = "com.android.library")
if (desktopOnly) {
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
        commonMain.dependencies { api(project(":appkit-core")) }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

if (!desktopOnly) apply(from = "android.gradle.kts")
