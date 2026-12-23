package kmp.bootstrap.appkit.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kmp.bootstrap.appkit.Navigator

/*
 * Connects a [Navigator] (the navigation stack, no Compose) to screens:
 *
 *     val nav = remember { Navigator<Route>(Route.Home) }
 *     NavHost(nav) { route ->                         // draws the current route; Android back pops the stack
 *         when (route) {
 *             Route.Home -> HomeScreen(onOpen = { nav.push(Route.Detail(it)) })
 *             is Route.Detail -> DetailScreen(route.id)
 *         }
 *     }
 *
 * Back button: Android → back one screen, and at the root lets the OS close the app. iOS has no system back button (use the ‹ of AppHeader).
 */
@Composable
fun <R : Any> NavHost(navigator: Navigator<R>, content: @Composable (R) -> Unit) {
    val stack by navigator.stack.collectAsState()
    BackHandler(enabled = stack.size > 1) { navigator.back() }
    content(stack.last())
}

/** Handles the OS back button when [enabled]. Implemented on Android; iOS and desktop do nothing. */
@Composable
expect fun BackHandler(enabled: Boolean, onBack: () -> Unit)
