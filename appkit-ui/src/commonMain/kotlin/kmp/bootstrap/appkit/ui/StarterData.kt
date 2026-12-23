package kmp.bootstrap.appkit.ui

/**
 * ALL data of the starter pages lives here — one single place. The default is [StarterData.Dummy] (fake data, no network calls).
 * Real data: build a [StarterData] from your API/DB and pass it to `StarterApp(data = …)`; the pages need no changes.
 * Numbers (TSS, fitness…) are always computed by code/the server — pages only show them.
 */
data class StarterUser(val name: String, val email: String)

data class StarterActivity(val title: String, val date: String, val summary: String, val tss: Int)

data class StarterEffort(val title: String, val where: String, val value: String)

data class StarterData(
    val user: StarterUser,
    val greeting: String,
    val weekStats: List<StatItem>,
    val activities: List<StarterActivity>,
    val profileStats: List<StatItem>,
    val searchHistory: List<String>,
    /** TSS per day of the month being viewed (day → TSS). */
    val rides: Map<Int, Int>,
    val zoneMinutes: List<Float>,
    val efforts: List<StarterEffort>,
    val ctl: List<Float>,
    val atl: List<Float>,
    val trendStats: List<StatItem>,
) {
    companion object {
        val Dummy = StarterData(
            user = StarterUser("Nhan Nguyen", "nhan@example.com"),
            greeting = "Good morning",
            weekStats = listOf(StatItem("Workouts", "4"), StatItem("Total time", "5h20"), StatItem("Fitness", "43"), StatItem("Fatigue", "61")),
            activities = listOf(
                StarterActivity("Morning ride", "10/29", "1h13 · 32 km", 81),
                StarterActivity("Group ride", "10/27", "2h05 · 61 km", 142),
                StarterActivity("Recovery", "10/26", "45 min · 15 km", 28),
                StarterActivity("90-minute base", "10/24", "1h30 · 40 km", 90),
            ),
            profileStats = listOf(StatItem("FTP", "250 W"), StatItem("Weight", "71.5 kg"), StatItem("W/kg", "3.5"), StatItem("Threshold HR", "168")),
            searchHistory = listOf("group ride", "recovery", "hills", "interval"),
            rides = mapOf(1 to 40, 3 to 62, 4 to 95, 6 to 70, 9 to 88, 11 to 130, 15 to 75, 17 to 145, 22 to 92, 24 to 178, 25 to 105, 28 to 40, 29 to 81),
            zoneMinutes = listOf(8f, 31f, 22f, 9f, 3f, 0f, 0f),
            efforts = listOf(StarterEffort("Sprint", "km 12.4 · 8 s", "812 W"), StarterEffort("Surge", "km 21.0 · 45 s", "506 W")),
            ctl = listOf(31f, 33f, 36f, 38f, 41f, 40f, 43f),
            atl = listOf(45f, 52f, 40f, 58f, 49f, 66f, 61f),
            trendStats = listOf(StatItem("Fitness", "43"), StatItem("Fatigue", "61"), StatItem("Form", "−18"), StatItem("Load this week", "121")),
        )
    }
}

internal fun StarterActivity.toRow(icon: kmp.bootstrap.appkit.SvgIcon? = AppIcons.Calendar) = ListRow(title, "$date · $summary", trailing = "$tss TSS", icon = icon)
