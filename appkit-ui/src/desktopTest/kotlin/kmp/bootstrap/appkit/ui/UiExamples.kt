package kmp.bootstrap.appkit.ui

import kmp.bootstrap.appkit.ThemeMode
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kmp.bootstrap.appkit.Navigator

/** appkit-ui EXAMPLES — compiled only (they are not run by the build); see the note in CoreExamples. */
// region: ui-theme
// 1) generate colors from the web CSS (once, or whenever the colors change):
//    node tools/shadcn-theme.mjs ../web/src/index.css --package com.acme --name Acme --out src/commonMain/kotlin/com/acme/AcmeColors.kt
//    (shadcn default: :root is light, .dark is dark; for other CSS add --light "<selector>" --dark "<selector>")
// 2) wrap the app:
@Composable
fun AcmeApp(dark: AppColors, light: AppColors) {
    AppTheme(light = light, dark = dark, mode = ThemeMode.System) {      // System / Light / Dark
        LoginScreen()
    }
}
// endregion

// region: ui-components
@Composable
fun LoginScreen() {
    ScreenHeader("Sign in", subtitle = "Use your account")               // title + subtitle
    AppCard {                                                            // shadcn card: card background, border
        AppField(label = "Email", value = "", onChange = {})             // numeric = true for number fields (mono digits)
        Gap(8)
        AppButton("Sign in", onClick = {})                               // variant: Default / Outline / Destructive / Ghost
        AppAlert("Wrong password", destructive = true)                   // error message
    }
    Badge("beta"); Stat("FTP", "250 W")                                  // small label, metric tile
}
// endregion

// region: ui-layout
@Composable
fun LayoutDemo() {
    Stack(gap = 4, modifier = Modifier.p(5)) {                       // flex-col gap-4 p-5
        Inline(gap = 2) { Badge("new"); Txt("Title") }                // flex items-center gap-2
        Grid(columns = 2, gap = 3) {                                  // grid grid-cols-2 gap-3
            cell { AppCard { Stat("Fitness", "43") } }
            cell { AppCard { Stat("Fatigue", "61") } }
        }
        Box(Modifier.p(3).cardStyle()) { Txt("A custom block that looks like a card") }   // p-3 rounded-lg border bg-card
        AppButton("Save", onClick = {}, variant = ButtonVariant.Outline, size = ButtonSize.Sm, fullWidth = true)
    }
}
// endregion

// region: ui-blocks
@Composable
fun HomeWithBlocks() {
    Page {
        HeroBlock("Good morning", "What do you want to do today?", action = { AppButton("Start", onClick = {}) })
        StatGridBlock(title = "This week", items = listOf(StatItem("Workouts", "4"), StatItem("Fitness", "43")))
        ListBlock("Recent", items = listOf(ListRow("Morning ride", "1h13 · 32 km", trailing = "81 TSS")))
        CtaBlock("Connect a data source", "Workouts will sync automatically.", actionLabel = "Connect", onAction = {})
    }
}
// endregion

// region: ui-scaffold
@Composable
fun AppFrame(dark: AppColors, light: AppColors) {
    StarterHome(dark, light)        // full starter home: header + content (blocks) + bottom tabs — copy StarterHome.kt and replace the data
}
// endregion

// region: ui-icons
@Composable
fun IconsDemo() {
    Inline(gap = 3) {
        AppIcon(AppIcons.Home)                                                  // 20dp, text color (icons are .svg files → AppIcons)
        AppIcon(AppIcons.Search, size = 24.dp, color = A.colors.primary)        // size and color
        AppButton("Add workout", onClick = {}, icon = AppIcons.Plus)            // button with an icon (same color as its text)
    }
    TabBar(listOf(TabItem("home", "Home", AppIcons.Home), TabItem("me", "Profile", AppIcons.User)), selected = "home") { }   // tabs with icons
    AppIcon("<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\"><path d=\"M5 12h14\"/></svg>")           // or any SVG as a string
}
// endregion

// region: ui-navhost
sealed interface AppRoute { data object Home : AppRoute; data class Detail(val id: String) : AppRoute }

@Composable
fun AppNavigation(nav: Navigator<AppRoute>) {
    NavHost(nav) { route ->                              // draws the current route; Android back pops the stack
        when (route) {
            AppRoute.Home -> Page { ListBlock("Workouts", items = listOf(ListRow("Morning ride", onClick = { nav.push(AppRoute.Detail("1")) }))) }
            is AppRoute.Detail -> AppScaffold(topBar = { AppHeader("Details", onBack = { nav.back() }) }) { Page { Txt("Workout ${route.id}") } }
        }
    }
}
// endregion

// region: ui-avatar
@Composable
fun ProfileHeader(fetch: suspend (String) -> ByteArray?, name: String, avatarUrl: String?) {
    // fetch is HOW bytes are loaded; with appkit-network: ProfileHeader({ client.getBytes(it) }, …) — adds the JWT, refreshes the session
    AsyncAvatar(name, avatarUrl, fetch = fetch, size = 56)      // initials while loading/on error; decoded images are cached by URL
}
// endregion

// region: ui-theme-settings
@Composable
fun ThemedApp(light: AppColors, dark: AppColors, settings: kmp.bootstrap.appkit.AppSettings) {
    AppTheme(light = light, dark = dark, settings = settings) {      // settings.setTheme(ThemeMode.Dark) from anywhere → UI updates at once and it is remembered
        Page { Segmented(listOf(ThemeMode.System to "System", ThemeMode.Light to "Light", ThemeMode.Dark to "Dark"), settings.theme.value, { settings.setTheme(it) }) }
    }
}
// endregion

// region: ui-qr
@Composable
fun InviteQr(inviteUrl: String) {
    QrImage(inviteUrl, size = 220.dp, description = "Camera invite code")   // black on white even in dark mode
}
// endregion
