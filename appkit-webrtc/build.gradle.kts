import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// appkit-webrtc: phần CHUNG của WebRTC — cấu hình ICE/TURN có hạn, xử lý SDP, các bước nối cuộc gọi (offer/answer/candidate, hết giờ, ICE restart).
// Thư viện WebRTC thật (Android/iOS) gắn vào qua interface RtcPeer. Chỉ cần appkit-core.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
}

// -PdesktopOnly=true: chỉ dựng JVM (CI, sandbox không có Android SDK/Xcode). Mặc định dựng Android + iOS + desktop.
val desktopOnly = providers.gradleProperty("desktopOnly").orNull == "true"
group = "kmp.bootstrap"   // để includeBuild thay được `kmp.bootstrap:appkit-webrtc` bằng module này
version = providers.gradleProperty("kitVersion").getOrElse("0.1.0")   // bản phát hành: -PkitVersion (tools/publish, .github/workflows/release.yml)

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
            // libwebrtc của Google, bản dựng sẵn trên Maven Central (gói org.webrtc như bản gốc).
            val androidMain by getting { dependencies { api(libs.stream.webrtc.android) } }
        }
    }
}

if (!desktopOnly) apply(from = "android.gradle.kts")
