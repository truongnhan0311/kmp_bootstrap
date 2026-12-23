package kmp.bootstrap.appkit.ui

import kmp.bootstrap.appkit.ThemeMode
import androidx.compose.runtime.Composable
import kmp.bootstrap.appkit.SvgIcon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * A 5-TAB STARTER APP (fake data) — copy this file into your app and replace the data. Built from the screen frame (AppScaffold/AppHeader/Page/TabBar),
 * icons (AppIcon) and blocks (Hero, StatGrid, FeatureGrid, List, Cta). No logic, no network: just to see the layout and start from.
 *
 * Adding a tab = a new [StarterTab] value and a `when` branch in [StarterApp]; adding a child page = a new [StarterRoute].
 * The other pages (Sign in, Sign up, Detail, Calendar, Trends) are in StarterPages.kt.
 */
enum class StarterTab(val label: String, val icon: SvgIcon) {
    Home("Home", AppIcons.Home), Activities("Activity", AppIcons.List), Search("Search", AppIcons.Search),
    Profile("Profile", AppIcons.User), Settings("Settings", AppIcons.Settings);

    companion object { val items = entries.map { TabItem(it, it.label, it.icon) } }
}

/** The starter app's "screens". Auth (Login/Register/ForgotPassword) is full screen; Main is the 5 tabs; the rest are child pages with a back button. */
sealed interface StarterRoute {
    data object Login : StarterRoute
    data object Register : StarterRoute
    data object ForgotPassword : StarterRoute
    data class Main(val tab: StarterTab = StarterTab.Home) : StarterRoute
    data class Detail(val title: String) : StarterRoute
    data object Calendar : StarterRoute
    data object Trends : StarterRoute
}

@Composable
fun StarterHome(dark: AppColors, light: AppColors, mode: ThemeMode = ThemeMode.System, initial: StarterTab = StarterTab.Home, data: StarterData = StarterData.Dummy) =
    StarterApp(dark, light, mode, StarterRoute.Main(initial), data)

@Composable
fun StarterApp(dark: AppColors, light: AppColors, mode: ThemeMode = ThemeMode.System, initial: StarterRoute = StarterRoute.Login, data: StarterData = StarterData.Dummy) {
    AppTheme(light = light, dark = dark, mode = mode) {
        var route by remember { mutableStateOf(initial) }
        var back by remember { mutableStateOf<StarterRoute>(StarterRoute.Main()) }   // where child pages go back to
        fun open(r: StarterRoute) { if (route is StarterRoute.Main) back = route; route = r }
        when (val r = route) {
            StarterRoute.Login -> AppScaffold { StarterLoginPage(data, onLogin = { route = StarterRoute.Main() }, onRegister = { route = StarterRoute.Register }, onForgot = { route = StarterRoute.ForgotPassword }) }
            // Fake data: the right code is 123456. Real apps pass client.requestPasswordReset / client.resetPassword (see PasswordResetPage).
            StarterRoute.ForgotPassword -> AppScaffold { PasswordResetPage(sendCode = { null }, reset = { _, code, _ -> if (code == "123456") null else "Wrong code (sample: 123456)." },
                onDone = { route = StarterRoute.Login }, onBack = { route = StarterRoute.Login }) }
            StarterRoute.Register -> AppScaffold { StarterRegisterPage(onDone = { route = StarterRoute.Main() }, onBack = { route = StarterRoute.Login }) }
            else -> {
                val tab = (r as? StarterRoute.Main)?.tab ?: (back as? StarterRoute.Main)?.tab ?: StarterTab.Home
                val title = when (r) {
                    is StarterRoute.Main -> if (r.tab == StarterTab.Home) "My App" else r.tab.label
                    is StarterRoute.Detail -> "Workout details"; StarterRoute.Calendar -> "Calendar"; StarterRoute.Trends -> "Trends"; else -> ""
                }
                AppScaffold(
                    topBar = {
                        AppHeader(title, onBack = if (r is StarterRoute.Main) null else ({ route = back }), actions = {
                            AppIcon(AppIcons.Bell, size = androidx.compose.ui.unit.Dp(22f), color = A.colors.mutedForeground)
                            if (r is StarterRoute.Main) AppButton("Sign out", onClick = { route = StarterRoute.Login }, variant = ButtonVariant.Outline, size = ButtonSize.Sm)
                        })
                    },
                    bottomBar = { TabBar(StarterTab.items, tab) { route = StarterRoute.Main(it) } },
                ) {
                    when (r) {
                        is StarterRoute.Main -> when (r.tab) {
                            StarterTab.Home -> StarterHomeScreen(data, ::open) { route = StarterRoute.Main(it) }
                            StarterTab.Activities -> StarterActivitiesScreen(data) { open(StarterRoute.Detail(it)) }
                            StarterTab.Search -> StarterSearchScreen(data) { open(StarterRoute.Detail(it)) }
                            StarterTab.Profile -> StarterProfileScreen(data)
                            StarterTab.Settings -> StarterSettingsScreen()
                        }
                        is StarterRoute.Detail -> StarterDetailPage(data, r.title)
                        StarterRoute.Calendar -> StarterCalendarPage(data) { open(StarterRoute.Detail(it)) }
                        StarterRoute.Trends -> StarterTrendsPage(data)
                        else -> Unit
                    }
                }
            }
        }
    }
}

/** Attaches the open-details action to rows. */
private fun List<ListRow>.opening(onOpen: (String) -> Unit) = map { r -> r.copy(onClick = { onOpen(r.title) }, chevron = true) }

@Composable
fun StarterHomeScreen(data: StarterData = StarterData.Dummy, open: (StarterRoute) -> Unit = {}, goTab: (StarterTab) -> Unit = {}) = Page {
    HeroBlock(data.greeting, "What do you want to do today?", action = { AppButton("Start", onClick = {}, icon = AppIcons.Plus) })
    StatGridBlock(title = "This week", items = data.weekStats.mapIndexed { i, s -> if (i == 2) s.copy(color = A.colors.primary) else if (i == 3) s.copy(color = A.colors.destructive) else s })
    FeatureGridBlock(title = "Shortcuts", items = listOf(
        Feature("Calendar", "Workouts by day", icon = AppIcons.Calendar, onClick = { open(StarterRoute.Calendar) }),
        Feature("Trends", "6-week charts", icon = AppIcons.Chart, onClick = { open(StarterRoute.Trends) }),
        Feature("Search", "By name or tag", icon = AppIcons.Search, onClick = { goTab(StarterTab.Search) }),
        Feature("Reminders", "Schedule workouts", icon = AppIcons.Bell),
    ))
    ListBlock("Recent", hint = "newest first", items = data.activities.take(3).map { it.toRow() }.opening { open(StarterRoute.Detail(it)) })
    CtaBlock("Connect a data source", "Workouts sync automatically, no manual entry.", actionLabel = "Connect", onAction = {})
}

@Composable
fun StarterActivitiesScreen(data: StarterData = StarterData.Dummy, onOpen: (String) -> Unit = {}) = Page {
    ScreenHeader("My activity", "Rides so far, newest first.")
    ListBlock("October", hint = "${data.activities.size} workouts", items = data.activities.map { it.toRow() }.opening(onOpen))
    ListBlock("September", items = emptyList(), empty = "No workouts yet")
}

@Composable
fun StarterSearchScreen(data: StarterData = StarterData.Dummy, onOpen: (String) -> Unit = {}) = Page {
    var query by remember { mutableStateOf("") }
    ScreenHeader("Search", "By workout name or tag.")
    AppField(label = "Keywords", value = query, onChange = { query = it }, placeholder = "e.g. group ride")
    if (query.isBlank()) {
        Section("Recent") { BadgesBlock(data.searchHistory) }
    } else {
        val hits = data.activities.filter { it.title.contains(query, ignoreCase = true) }.map { it.toRow() }
        if (hits.isEmpty()) EmptyState("Nothing for “$query”", message = "Try other keywords or fewer words.") else ListBlock("Results", hint = "${hits.size} workouts", items = hits.opening(onOpen))
    }
}

@Composable
fun StarterProfileScreen(data: StarterData = StarterData.Dummy) = Page {
    Inline(gap = 4) {
        Avatar(data.user.name, size = 56)
        Stack(gap = 0) { Txt(data.user.name, A.type.section.copy(fontSize = androidx.compose.ui.unit.TextUnit(17f, androidx.compose.ui.unit.TextUnitType.Sp))); Muted(data.user.email) }
    }
    StatGridBlock(title = "Your numbers", items = data.profileStats.mapIndexed { i, s -> if (i == 2) s.copy(color = A.colors.primary) else s })
    ListBlock("Account", items = listOf(
        ListRow("Personal info", icon = AppIcons.User, chevron = true),
        ListRow("Data sources", icon = AppIcons.Chart, chevron = true),
        ListRow("Notifications", icon = AppIcons.Bell, chevron = true),
    ))
}

@Composable
fun StarterSettingsScreen() = Page {
    var mode by remember { mutableStateOf(ThemeMode.System) }
    var lang by remember { mutableStateOf("vi") }
    ScreenHeader("Settings")
    Section("Appearance") {
        Segmented(listOf(ThemeMode.System to "System", ThemeMode.Light to "Light", ThemeMode.Dark to "Dark"), mode, { mode = it })
    }
    Section("Language") {
        Segmented(listOf("vi" to "Tiếng Việt", "en" to "English", "zh" to "中文", "es" to "Español"), lang, { lang = it })
    }
    ListBlock("Other", items = listOf(ListRow("About", "Version 1.0", icon = AppIcons.Check), ListRow("Terms", chevron = true)))
    AppButton("Sign out", onClick = {}, variant = ButtonVariant.Destructive, fullWidth = true)
}
