#!/usr/bin/env node
// Generates ONE NEW APP PROJECT (Android + iOS + a desktop preview) already wired to kmp_bootstrap — "bootstrap" in the literal sense.
//   node tools/new-app.mjs --name my-app --id com.acme.myapp --out ../my-app [--modules network,push,reminder,platform,iot,mqtt,webrtc,ui,hig] [--css ../web/src/index.css] [--bootstrap ../kmp_bootstrap]
// Then open `my-app` in Android Studio (Android) or `cd iosApp && xcodegen && open *.xcodeproj` (iOS); desktop preview: `./gradlew :composeApp:run`.
import { mkdirSync, writeFileSync, cpSync, existsSync, readFileSync } from 'node:fs'
import { join, relative, resolve, dirname } from 'node:path'
import { execFileSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'

const args = process.argv.slice(2)
const opt = (n, d) => { const i = args.indexOf('--' + n); return i >= 0 ? args[i + 1] : d }
const here = dirname(fileURLToPath(import.meta.url)), bootstrap = resolve(opt('bootstrap', join(here, '..')))
const name = opt('name'), id = opt('id'), outArg = opt('out')
if (!name || !id || !outArg) { console.error('Usage: new-app.mjs --name my-app --id com.acme.myapp --out ../my-app [--modules network,push,reminder,platform,iot,mqtt,webrtc,ui,hig] [--css file.css] [--bootstrap path]'); process.exit(2) }
if (!/^[a-z][a-z0-9-]*$/.test(name)) { console.error('--name takes lowercase letters, digits and dashes only (e.g. my-app)'); process.exit(2) }
if (!/^[a-z][a-z0-9]*(\.[a-z][a-z0-9]*)+$/.test(id)) { console.error('--id is a package like com.acme.myapp (lowercase, at least one dot)'); process.exit(2) }
const out = resolve(outArg)
if (existsSync(out) && existsSync(join(out, 'settings.gradle.kts'))) { console.error(`${out} already has a project — pick another folder`); process.exit(1) }
const modules = new Set((opt('modules', 'network,ui')).split(',').map(s => s.trim()).filter(Boolean))
const valid = ['network', 'push', 'reminder', 'platform', 'iot', 'mqtt', 'webrtc', 'ui', 'hig']
for (const m of modules) if (!valid.includes(m)) { console.error(`Unknown module: ${m} (available: ${valid.join(', ')})`); process.exit(2) }
if (modules.has('push')) modules.add('network')
if (modules.has('hig')) modules.add('ui')   // appkit-hig builds on appkit-ui
const pkg = id, pkgPath = pkg.replaceAll('.', '/')
const title = name.split('-').map(w => w[0].toUpperCase() + w.slice(1)).join(' ')
const hasUi = modules.has('ui'), hasHig = modules.has('hig'), hasNet = modules.has('network') || modules.has('push')
const coords = ['core', ...[...modules].map(m => m)].map(m => `kmp.bootstrap:appkit-${m}`)
const w = (path, content) => { const p = join(out, path); mkdirSync(dirname(p), { recursive: true }); writeFileSync(p, content) }
const rel = relative(out, bootstrap) || '.'

// ---- root gradle ----
w('settings.gradle.kts', `val desktopOnly = providers.gradleProperty("desktopOnly").orNull == "true"

pluginManagement {
    val desktopOnlyProp = providers.gradleProperty("desktopOnly").orNull == "true"
    repositories { mavenCentral(); gradlePluginPortal(); if (!desktopOnlyProp) google() }
}
dependencyResolutionManagement { repositories { mavenCentral(); if (!desktopOnly) google() } }

rootProject.name = "${name}"
// kmp_bootstrap is a source library: only modules declared in dependencies are pulled in.
includeBuild("${rel.replaceAll('\\', '/')}")
include(":composeApp")
if (!desktopOnly) include(":androidApp")
`)
w('build.gradle.kts', `buildscript {
    if (providers.gradleProperty("desktopOnly").orNull != "true") {
        repositories { google(); mavenCentral() }
        dependencies { classpath("com.android.tools.build:gradle:\${libs.versions.agp.get()}") }
    }
}
plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
}
`)
w('gradle.properties', readFileSync(join(bootstrap, 'gradle.properties'), 'utf8'))
mkdirSync(join(out, 'gradle'), { recursive: true })
cpSync(join(bootstrap, 'gradle/wrapper'), join(out, 'gradle/wrapper'), { recursive: true })
cpSync(join(bootstrap, 'gradle/libs.versions.toml'), join(out, 'gradle/libs.versions.toml'))
for (const f of ['gradlew', 'gradlew.bat']) cpSync(join(bootstrap, f), join(out, f))
w('.gitignore', '.gradle/\nbuild/\n.kotlin/\nlocal.properties\n*.iml\n.idea/\niosApp/*.xcodeproj\nxcuserdata/\nDerivedData/\n')

// ---- composeApp (shared code) ----
// api: androidApp/iosApp use kit classes directly (AppKitAndroid, AppKitPlatform, IosDeviceKeys), so they must be visible.
const deps = coords.map(c => `            api("${c}")`).join('\n')
w('composeApp/build.gradle.kts', `import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeMultiplatform)
}

val desktopOnly = providers.gradleProperty("desktopOnly").orNull == "true"
if (!desktopOnly) apply(plugin = "com.android.library")
if (desktopOnly) configurations.configureEach { exclude(group = "androidx.annotation"); exclude(group = "androidx.lifecycle") }

kotlin {
    jvm("desktop") { compilerOptions.jvmTarget.set(JvmTarget.JVM_17) }
    if (!desktopOnly) {
        androidTarget { compilerOptions.jvmTarget.set(JvmTarget.JVM_17) }
        listOf(iosX64(), iosArm64(), iosSimulatorArm64()).forEach { it.binaries.framework { baseName = "ComposeApp"; isStatic = true } }
    }
    sourceSets {
        commonMain.dependencies {
${deps}
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
        }
        val desktopMain by getting { dependencies { implementation(compose.desktop.currentOs); implementation(libs.kotlinx.coroutines.swing) } }
    }
}

if (!desktopOnly) apply(from = "android.gradle.kts")
`)
w('composeApp/android.gradle.kts', `// Loaded with apply(from), so AGP classes are not visible at compile time: configure through property names (see the kit's appkit-*/android.gradle.kts).
extensions.getByName("android").withGroovyBuilder {
    setProperty("namespace", "${pkg}.shared")
    setProperty("compileSdk", 36)
    (getProperty("defaultConfig") as Any).withGroovyBuilder { setProperty("minSdk", 26) }
    (getProperty("compileOptions") as Any).withGroovyBuilder {
        setProperty("sourceCompatibility", JavaVersion.VERSION_17)
        setProperty("targetCompatibility", JavaVersion.VERSION_17)
    }
}
`)
if (hasUi) {
  const css = opt('css', join(here, 'templates/default-theme.css'))
  const colorsPath = join(out, `composeApp/src/commonMain/kotlin/${pkgPath}/AppColors.kt`)
  mkdirSync(dirname(colorsPath), { recursive: true })
  execFileSync('node', [join(here, 'shadcn-theme.mjs'), css, '--package', pkg, '--name', 'App', ...(opt('css') ? ['--light', opt('light', ':root'), '--dark', opt('dark', '.dark')] : []), '--out', colorsPath], { stdio: ['ignore', 'inherit', 'inherit'] })
}

const imports = ['import androidx.compose.runtime.Composable', 'import androidx.compose.runtime.remember',
  ...(hasUi ? ['import kmp.bootstrap.appkit.AppSettings', 'import kmp.bootstrap.appkit.Navigator', 'import kmp.bootstrap.appkit.ui.*'] : []),
  ...(hasHig ? ['import androidx.compose.runtime.collectAsState', 'import androidx.compose.runtime.getValue', 'import kmp.bootstrap.appkit.hig.*'] : []),
  'import kmp.bootstrap.appkit.*']
// AppKit (and AppKit.storage) lives in appkit-network; without it the app opens its own AppStorage.
const prefs = hasNet ? 'AppKit.storage.prefs' : `AppStorage("${name}").prefs`
const screen = `AppScaffold(topBar = { AppHeader("${title}") }) {
                    Page {
                        HeroBlock("Hello", "This is ${title} — replace this content.")${hasHig ? `
                        AdaptiveButton("Continue", onClick = {})   // Apple design on iOS, shadcn/Material elsewhere` : ''}
                    }
                }`
const body = !hasUi ? `    // add the appkit-ui module for components, theme and navigation` : hasHig ? `    val settings = remember { AppSettings(${prefs}) }         // remembers light/dark theme + language across launches
    val nav = remember { Navigator<Route>(Route.Home) }
    val mode by settings.theme.collectAsState()
    // One palette for both designs: HIG (Liquid Glass) on iOS, shadcn/Material elsewhere — see docs/hig.md.
    AdaptiveTheme(light = AppLightColors, dark = AppDarkColors, mode = mode) {
        NavHost(nav) { route ->
            when (route) {
                Route.Home -> ${screen}
            }
        }
    }` : `    val settings = remember { AppSettings(${prefs}) }         // remembers light/dark theme + language across launches
    val nav = remember { Navigator<Route>(Route.Home) }
    AppTheme(light = AppLightColors, dark = AppDarkColors, settings = settings) {
        NavHost(nav) { route ->
            when (route) {
                Route.Home -> ${screen}
            }
        }
    }`
w(`composeApp/src/commonMain/kotlin/${pkgPath}/App.kt`, `package ${pkg}

${[...new Set(imports)].join('\n')}

/** The app's screens. A new screen = a new value, then a \`when\` branch in App(). */
sealed interface Route {
    data object Home : Route
}

/**
 * Starts the infrastructure ONCE (called from MainActivity / MainViewController / main()). Set your backend's server address and Endpoints.
${hasNet ? ` * No backend yet: leave it; network calls will report a network error (with localized messages).` : ''} */
fun startApp() {
${hasNet ? `    AppKit.start(AppKitConfig(
        name = "${name}",
        baseUrls = listOf("https://api.example.com"),                    // TODO: your server address (several = failover)
        contract = PlainJsonContract(Endpoints.taper("/api/v2")),         // TODO: EnvelopeContract(...) if the backend returns {code,message,data}
    ))` : `    // the app does not use appkit-network: only core infrastructure (logs, storage…)`}
}

@Composable
fun App() {
${body}
}
`)
w(`composeApp/src/desktopMain/kotlin/${pkgPath}/Main.kt`, `package ${pkg}

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

/** Desktop preview: ./gradlew :composeApp:run (faster than an emulator). */
fun main() {
    startApp()
    application { Window(onCloseRequest = ::exitApplication, title = "${title}") { App() } }
}
`)
w(`composeApp/src/iosMain/kotlin/${pkgPath}/MainViewController.kt`, `package ${pkg}

import androidx.compose.ui.window.ComposeUIViewController

/** Swift calls this to build the Compose UI (see iosApp/iosApp/ContentView.swift). */
fun MainViewController() = ComposeUIViewController(configure = { startApp() }) { App() }
`)

// ---- androidApp ----
w('androidApp/build.gradle.kts', `plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")   // NOT a versioned alias: the Kotlin plugin is already on the classpath (from composeApp)
    alias(libs.plugins.composeCompiler)
}
android {
    namespace = "${pkg}"
    compileSdk = 36
    defaultConfig { applicationId = "${pkg}"; minSdk = 26; targetSdk = 36; versionCode = 1; versionName = "1.0" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(project(":composeApp"))
    implementation(libs.androidx.activity.compose)
${modules.has('platform') ? '    implementation("androidx.fragment:fragment-ktx:1.8.5")   // MainActivity is a FragmentActivity (Face ID / fingerprint prompts)\n' : ''}}
`)
w('androidApp/src/main/AndroidManifest.xml', `<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.INTERNET" />
    <application android:name=".MyApplication" android:label="${title}" android:supportsRtl="true">
        <activity android:name=".MainActivity" android:exported="true" android:launchMode="singleTask">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
`)
w(`androidApp/src/main/kotlin/${pkgPath}/MyApplication.kt`, `package ${pkg}

import android.app.Application
import kmp.bootstrap.appkit.AppKitAndroid

class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppKitAndroid.init(this)      // once: storage, logs and cache need a Context
        startApp()
    }
}
`)
w(`androidApp/src/main/kotlin/${pkgPath}/MainActivity.kt`, `package ${pkg}

import android.os.Bundle
import androidx.activity.compose.setContent
${modules.has('platform') ? 'import androidx.fragment.app.FragmentActivity\nimport kmp.bootstrap.appkit.platform.AppKitPlatform\n' : 'import androidx.activity.ComponentActivity\n'}
// With appkit-platform: a FragmentActivity so BiometricPrompt (DeviceAuth, DeviceKeyLogin) can show.
class MainActivity : ${modules.has('platform') ? 'FragmentActivity' : 'ComponentActivity'}() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
${modules.has('platform') ? '        AppKitPlatform.attach(this)       // before setContent: registers the image picker\n' : ''}        setContent { App() }
    }
}
`)

// ---- iosApp (XcodeGen) ----
w('iosApp/project.yml', `name: ${title.replaceAll(' ', '')}
options:
  bundleIdPrefix: ${pkg.split('.').slice(0, -1).join('.')}
targets:
  ${title.replaceAll(' ', '')}:
    type: application
    platform: iOS
    deploymentTarget: "15.0"
    sources: [iosApp]
    settings:
      base:
        PRODUCT_BUNDLE_IDENTIFIER: ${pkg}
        FRAMEWORK_SEARCH_PATHS: "$(SRCROOT)/../composeApp/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)"
        OTHER_LDFLAGS: "-framework ComposeApp"
    preBuildScripts:
      - name: Build Kotlin framework
        script: |
          cd "$SRCROOT/.."
          ./gradlew :composeApp:embedAndSignAppleFrameworkForXcode
`)
w('iosApp/iosApp/iOSApp.swift', `import SwiftUI

@main
struct iOSApp: App {
    var body: some Scene { WindowGroup { ContentView() } }
}
`)
w('iosApp/iosApp/ContentView.swift', `import SwiftUI
import ComposeApp

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { MainViewControllerKt.MainViewController() }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View { ComposeView().ignoresSafeArea(.keyboard) }
}
`)
w('README.md', `# ${title}

Generated by \`kmp_bootstrap/tools/new-app.mjs\`. Modules: ${[...modules].join(', ')}.

- Desktop preview: \`./gradlew :composeApp:run\`
- Android: open this folder in Android Studio, run \`androidApp\`
- iOS: \`cd iosApp && xcodegen && open *.xcodeproj\` (needs Xcode + XcodeGen)
- Server address and API paths: \`composeApp/src/commonMain/kotlin/${pkgPath}/App.kt\` (function \`startApp\`)
- Colors: edit the CSS, then regenerate with \`node ${rel}/tools/shadcn-theme.mjs <css> --package ${pkg} --name App --out composeApp/src/commonMain/kotlin/${pkgPath}/AppColors.kt\`
- How to use each module: \`${rel}/docs/\` and the tutorials in \`${rel}/docs/tutorials/\`
`)
console.log(`\nCreated ${out}\nModules: ${[...modules].join(', ')}\n\nNext:\n  cd ${outArg}\n  ./gradlew -PdesktopOnly=true :composeApp:compileKotlinDesktop   # compile check (no Android SDK needed)\n  ./gradlew :composeApp:run                                          # desktop preview\n`)
