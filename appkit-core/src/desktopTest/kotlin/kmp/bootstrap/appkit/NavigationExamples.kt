package kmp.bootstrap.appkit

import kotlin.test.Test
import kotlin.test.assertEquals

// region: nav-routes
sealed interface Route {                                  // app routes: a sealed interface, one value per screen
    data object Home : Route
    data object Calendar : Route
    data class Detail(val id: String) : Route
    data class PublicActivity(val token: String) : Route
}
// endregion

/** RUNNABLE EXAMPLES for navigation and settings (appkit-core). See the note in CoreExamples. */
class NavigationExamples {
    @Test fun navigator() {
        // region: nav-stack
        val nav = Navigator<Route>(Route.Home)
        nav.push(Route.Detail("42"))        // open a child screen
        nav.push(Route.Calendar)
        nav.back()                          // back one screen → Detail("42"); false at the root (let the OS close the app)
        nav.reset(Route.Home)               // switch root tab / after sign-in: clears the whole stack
        val where = nav.current             // current Route; nav.stack is a StateFlow for the UI
        // endregion
        assertEquals(Route.Home, where)
    }

    @Test fun deepLinks() {
        // region: nav-deeplinks
        val links = DeepLinks<Route> {
            route("/s/{token}") { Route.PublicActivity(it.getValue("token")) }    // {name} is a path parameter
            route("/activities/{id}") { Route.Detail(it.getValue("id")) }
        }
        val a = links.resolve("https://app.example.com/s/abc123?utm=x")    // → PublicActivity("abc123"): scheme, host and query ignored
        val b = links.resolve("myapp://activities/42")                      // → Detail("42")
        val c = links.resolve("https://app.example.com/unknown")            // → null: no pattern matches
        // endregion
        assertEquals(Route.PublicActivity("abc123"), a); assertEquals(Route.Detail("42"), b); assertEquals(null, c)
    }

    @Test fun settings() {
        // region: settings-persist
        val settings = AppSettings(MemoryKeyValueStore())     // real app: AppSettings(AppKit.storage.prefs)
        settings.setTheme(ThemeMode.Dark)                      // saves and emits to the UI (settings.theme is a StateFlow<ThemeMode>)
        settings.setLanguage("vi")                             // saves and changes Language.current; "" = follow the device
        // after sign-in: account values win over the device, EXCEPT fields changed on the device and not yet pushed (the latest user choice wins)
        val deviceWins = settings.applyAccount(theme = "light", language = "en")
        if (deviceWins.isNotEmpty()) settings.markSynced()     // … after the app pushed the device choices to the account
        // endregion
        assertEquals(setOf("theme", "language"), deviceWins); Language.reset()
    }
}
