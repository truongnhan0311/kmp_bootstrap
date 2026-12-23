import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// appkit-network: API calls — JWT attached + session refreshed for you, retries, failover, classified errors, GET cache, central paths.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
}

// -PdesktopOnly=true: build the JVM target only (CI, sandboxes without Android SDK/Xcode). By default builds Android + iOS + desktop.
val desktopOnly = providers.gradleProperty("desktopOnly").orNull == "true"
group = "kmp.bootstrap"   // lets includeBuild substitute `kmp.bootstrap:appkit-network` with this module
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
            api(libs.ktor.client.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.okio.fakefilesystem)
        }
        val desktopMain by getting { dependencies { implementation(libs.ktor.client.cio) } }
        if (!desktopOnly) {
            val androidMain by getting { dependencies { implementation(libs.ktor.client.okhttp) } }
            // Do NOT use `val iosMain by getting`: `iosMain` is an intermediate source set of the default hierarchy template, created lazily AFTER the
            // `kotlin {}` block, so configuring on Mac/CI reports "KotlinSourceSet with name 'iosMain' not found". PER-TARGET source sets exist as soon
            // as the target is declared. (A Ktor engine only needs to be on the classpath; HttpClient picks it at runtime.)
            listOf("iosX64Main", "iosArm64Main", "iosSimulatorArm64Main").forEach { name ->
                getByName(name).dependencies { implementation(libs.ktor.client.darwin) }
            }
        }
    }
}

if (!desktopOnly) apply(from = "android.gradle.kts")
