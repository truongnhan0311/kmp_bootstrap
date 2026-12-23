import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// appkit-mqtt: an MQTT 3.1.1 client in Kotlin — auto-reconnect, Last Will, QoS 0/1 (QoS 1 resent after reconnect), messages as a Flow.
// Transports: MQTT over WebSocket with Ktor (Android, iOS, desktop; TLS by the engine) and plain TCP (JVM only, for tests/tools).
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
}

val desktopOnly = providers.gradleProperty("desktopOnly").orNull == "true"
group = "kmp.bootstrap"   // lets includeBuild substitute `kmp.bootstrap:appkit-mqtt` with this module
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
        commonMain.dependencies {
            api(project(":appkit-core"))
            api(libs.ktor.client.core)   // includes the WebSockets plugin
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        val desktopMain by getting { dependencies { implementation(libs.ktor.client.cio) } }
        val desktopTest by getting {
            dependencies {
                implementation(libs.ktor.server.cio)
                implementation(libs.ktor.server.websockets)
                implementation(project(":appkit-iot"))   // tests against Recam's real broker: device password
            }
        }
        if (!desktopOnly) {
            val androidMain by getting { dependencies { implementation(libs.ktor.client.okhttp) } }
            // PER-TARGET source sets (see the note in appkit-network/build.gradle.kts).
            listOf("iosX64Main", "iosArm64Main", "iosSimulatorArm64Main").forEach { name ->
                getByName(name).dependencies { implementation(libs.ktor.client.darwin) }
            }
        }
    }
}

if (!desktopOnly) apply(from = "android.gradle.kts")
