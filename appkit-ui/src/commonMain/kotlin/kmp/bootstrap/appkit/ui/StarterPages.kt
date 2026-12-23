package kmp.bootstrap.appkit.ui

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.Msg

/**
 * The remaining STARTER PAGES (fake data, no logic): Sign in, Sign up, Detail, Calendar, Trends. Copy the pages you need into your app and connect real data.
 * Navigation between them lives in `StarterApp` (StarterHome.kt).
 */

@Composable
fun StarterLoginPage(data: StarterData = StarterData.Dummy, onLogin: () -> Unit = {}, onRegister: () -> Unit = {}, onForgot: () -> Unit = {}) = Page {
    var email by remember { mutableStateOf(data.user.email) }
    var password by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    Stack(Modifier.pt(10), gap = 5) {
        HeroBlock("My App", "Sign in to continue.")
        // sample email hint: data.user.email (only to show the layout)
        if (failed) AppAlert("Wrong email or password.", destructive = true)
        AppField("Email", email, { email = it }, keyboard = KeyboardType.Email, placeholder = "ban@example.com")
        AppField("Password", password, { password = it }, password = true)
        Txt(Language.text(Msg.ForgotPassword), A.type.small, A.colors.primary, Modifier.onTap(onForgot))
        AppButton("Sign in", onClick = { if (email.isBlank() || password.isBlank()) failed = true else onLogin() }, fullWidth = true)
        Inline(gap = 1) { Muted("No account yet?", A.type.body); Txt("Sign up", A.type.body, A.colors.primary, Modifier.onTap(onRegister)) }
    }
}

@Composable
fun StarterRegisterPage(onDone: () -> Unit = {}, onBack: () -> Unit = {}) = Page {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val mismatch = again.isNotEmpty() && again != password
    Stack(Modifier.pt(10), gap = 5) {
        HeroBlock("Create account", "Takes less than a minute.")
        AppField("Email", email, { email = it }, keyboard = KeyboardType.Email)
        AppField("Password", password, { password = it }, password = true, hint = "At least 8 characters")
        AppField("Repeat password", again, { again = it }, password = true)
        if (mismatch) AppAlert("The passwords do not match.", destructive = true)
        AppButton("Sign up", onClick = { if (!mismatch && email.isNotBlank() && password.length >= 8) onDone() }, fullWidth = true)
        Inline(gap = 1) { Muted("Already have an account?", A.type.body); Txt("Sign in", A.type.body, A.colors.primary, Modifier.onTap(onBack)) }
    }
}

@Composable
fun StarterDetailPage(data: StarterData = StarterData.Dummy, title: String = data.activities.first().title) = Page {
    val activity = data.activities.firstOrNull { it.title == title } ?: data.activities.first()
    HeroBlock(activity.title, "${activity.date}/2026 · ${activity.summary}")
    StatGridBlock(title = "Metrics", columns = 2, items = listOf(
        StatItem("Normalized power", "214 W"), StatItem("Intensity (IF)", "0.86"),
        StatItem("TSS", activity.tss.toString(), A.colors.primary), StatItem("Avg heart rate", "142"),
    ))
    Section("Time in each zone", hint = "minutes") {
        AppCard { BarChart(data.zoneMinutes, data.zoneMinutes.indices.map { "Z${it + 1}" }) }
    }
    ListBlock("Efforts", items = data.efforts.map { ListRow(it.title, it.where, trailing = it.value) })
    Section("Your notes") { AppField("Note", "", {}, placeholder = "e.g. short sleep, headwind") ; AppButton("Save note", onClick = {}, variant = ButtonVariant.Outline, size = ButtonSize.Sm) }
}

@Composable
fun StarterCalendarPage(data: StarterData = StarterData.Dummy, onOpen: (String) -> Unit = {}) = Page {
    var picked by remember { mutableStateOf(29) }
    val rides = data.rides
    Inline(spread = true) {
        AppIcon(AppIcons.ArrowLeft, size = androidx.compose.ui.unit.Dp(22f), color = A.colors.mutedForeground)
        Txt("October 2026", A.type.section.copy(fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp)))
        AppIcon(AppIcons.ChevronRight, size = androidx.compose.ui.unit.Dp(22f), color = A.colors.mutedForeground)
    }
    Grid(columns = 7, gap = 1) { listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEach { d -> cell { Muted(d, A.type.tiny) } } }
    // October 2026 starts on a Thursday: 3 empty cells first
    Grid(columns = 7, gap = 1) {
        repeat(3) { cell { } }
        for (day in 1..31) cell {
            val tss = rides[day]
            val tone = when { tss == null -> A.colors.border; tss < 50 -> A.colors.mutedForeground; tss < 90 -> A.colors.primary; tss < 130 -> A.colors.accent; else -> A.colors.destructive }
            Stack(Modifier.rounded(Radius.Sm).bordered(Radius.Sm, if (day == picked) A.colors.primary else A.colors.border).onTap { picked = day }.p(1), gap = 1) {
                Txt(day.toString(), A.type.numeric.copy(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)), if (day == picked) A.colors.primary else A.colors.foreground)
                Box0(tone, tss != null)
            }
        }
    }
    ListBlock("October $picked", hint = rides[picked]?.let { "$it TSS" }, empty = "No workouts",
        items = if (rides[picked] == null) emptyList() else data.activities.take(1).map { it.toRow(null).copy(trailing = "${rides[picked]} TSS", onClick = { onOpen(it.title) }, chevron = true) })
}

@Composable
private fun Box0(color: androidx.compose.ui.graphics.Color, visible: Boolean) =
    androidx.compose.foundation.layout.Box(Modifier.rounded(Radius.Full).bgColor(if (visible) color else androidx.compose.ui.graphics.Color.Transparent).height(androidx.compose.ui.unit.Dp(4f)).wFull())

@Composable
fun StarterTrendsPage(data: StarterData = StarterData.Dummy) = Page {
    var range by remember { mutableStateOf(6) }
    ScreenHeader("Trends", "Your fitness, fatigue and form.")
    Segmented(listOf(6 to "6 weeks", 12 to "3 months", 26 to "6 months"), range, { range = it })
    AppCard { LineChart(listOf(ChartSeries("Fitness", data.ctl, A.colors.primary), ChartSeries("Fatigue", data.atl, A.colors.destructive))) }
    StatGridBlock(items = data.trendStats.mapIndexed { i, s -> if (i == 0) s.copy(color = A.colors.primary) else if (i == 1) s.copy(color = A.colors.destructive) else s })
    CtaBlock("Ask the coach", "Get feedback and a plan for the next 6 weeks.", actionLabel = "Ask the coach", onAction = {})
}
