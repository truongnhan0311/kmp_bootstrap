import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// appkit-webrtc: the SHARED half of WebRTC — expiring ICE/TURN config, SDP handling, call setup steps (offer/answer/candidate, timeouts, ICE restart).
// The real WebRTC library (Android/iOS) plugs in through the RtcPeer interface. Needs only appkit-core.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
}

// -PdesktopOnly=true: build the JVM target only (CI, sandboxes without Android SDK/Xcode). By default builds Android + iOS + desktop.
val desktopOnly = providers.gradleProperty("desktopOnly").orNull == "true"
group = "kmp.bootstrap"   // lets includeBuild substitute `kmp.bootstrap:appkit-webrtc` with this module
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
        if (!desktopOnly) {
            // Google's libwebrtc, prebuilt on Maven Central (org.webrtc package like the original).
            val androidMain by getting { dependencies { api(libs.stream.webrtc.android) } }
        }
    }
}

if (!desktopOnly) apply(from = "android.gradle.kts")
