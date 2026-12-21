# Navigation

Two parts, kept apart so they can be tested: **`Navigator`** (the stack, in `appkit-core`, no Compose) and **`NavHost`** (draws screens, in `appkit-ui`).
App routes are any `sealed interface` — one value per screen, parameters travel in the value (`Detail(id)`).

<!-- snippet: nav-routes -->
```kotlin
sealed interface Route {                                  // app routes: a sealed interface, one value per screen
    data object Home : Route
    data object Calendar : Route
    data class Detail(val id: String) : Route
    data class PublicActivity(val token: String) : Route
}
```
<!-- /snippet -->

## The stack

`push` opens a child screen (a double tap does not open it twice), `back()` goes back (returns `false` at the root so the OS can close the app), `reset` switches the root tab or follows sign-in (clears the stack),
`replace` swaps the current screen, `popTo { … }` goes back to the nearest matching route. `nav.stack` is a `StateFlow` for the UI.

<!-- snippet: nav-stack -->
```kotlin
val nav = Navigator<Route>(Route.Home)
nav.push(Route.Detail("42"))        // open a child screen
nav.push(Route.Calendar)
nav.back()                          // back one screen → Detail("42"); false at the root (let the OS close the app)
nav.reset(Route.Home)               // switch root tab / after sign-in: clears the whole stack
val where = nav.current             // current Route; nav.stack is a StateFlow for the UI
```
<!-- /snippet -->

## Drawing screens

`NavHost` draws the current route and handles the system back button (Android: pops the stack; iOS and desktop have no system back button, use the ‹ of `AppHeader(onBack = …)`).

<!-- snippet: ui-navhost -->
```kotlin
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
```
<!-- /snippet -->

## Deep links and share links

Path patterns take `{name}` parameters and match segment by segment. Web links (`https://host/…`) drop the host; custom-scheme links (`myapp://s/abc`) treat `s/abc` as the path.
Query and `#` are ignored; no match returns `null` (the app opens its default screen). A pattern may refuse (`return null`) so the next one is tried.

<!-- snippet: nav-deeplinks -->
```kotlin
val links = DeepLinks<Route> {
    route("/s/{token}") { Route.PublicActivity(it.getValue("token")) }    // {name} is a path parameter
    route("/activities/{id}") { Route.Detail(it.getValue("id")) }
}
val a = links.resolve("https://app.example.com/s/abc123?utm=x")    // → PublicActivity("abc123"): scheme, host and query ignored
val b = links.resolve("myapp://activities/42")                      // → Detail("42")
val c = links.resolve("https://app.example.com/unknown")            // → null: no pattern matches
```
<!-- /snippet -->

OS wiring: Android reads `intent.data` in `MainActivity`, iOS uses `onOpenURL`; both pass the link string to `links.resolve(…)` and then `nav.push/reset`.
Declaring schemes/hosts in the manifest (Android) and `CFBundleURLTypes`/Associated Domains (iOS) is up to the app.

**Verified (JVM):** the stack, deep links (custom schemes, extra segments, refusing patterns). **Not verified:** the real `BackHandler` on Android.
