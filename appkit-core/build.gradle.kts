import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// appkit-core: what EVERY app needs, no networking — languages, rotating logs, local storage, crypto, TTL cache, JWT.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
}

// -PdesktopOnly=true: build the JVM target only (CI, sandboxes without Android SDK/Xcode). By default builds Android + iOS + desktop.
val desktopOnly = providers.gradleProperty("desktopOnly").orNull == "true"
group = "kmp.bootstrap"   // lets includeBuild substitute `kmp.bootstrap:appkit-core` with this module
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
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
            api(libs.kotlinx.datetime)
            api(libs.okio)
            api(libs.cryptography.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.okio.fakefilesystem)
        }
        // Per-platform crypto providers (not provider-optimal: it only exists from 0.5.0, built with Kotlin 2.2).
        val desktopMain by getting { dependencies { implementation(libs.cryptography.jdk) } }
        val desktopTest by getting { dependencies { implementation(libs.zxing.core) } }
        if (!desktopOnly) {
            val androidMain by getting { dependencies { implementation(libs.androidx.security.crypto); implementation(libs.cryptography.jdk) } }
            // PER-TARGET source sets (not `iosMain by getting`: it is created lazily, see the note in appkit-network/build.gradle.kts).
            listOf("iosX64Main", "iosArm64Main", "iosSimulatorArm64Main").forEach { name ->
                getByName(name).dependencies { implementation(libs.cryptography.apple) }
            }
        }
    }
}

if (!desktopOnly) apply(from = "android.gradle.kts")
