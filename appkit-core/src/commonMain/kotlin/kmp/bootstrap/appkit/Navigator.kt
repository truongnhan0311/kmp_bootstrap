package kmp.bootstrap.appkit

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * A navigation stack with NO Compose dependency (so it is testable on the JVM), for every app. App routes are any sealed interface:
 *
 *     sealed interface Route { data object Home : Route; data class Detail(val id: String) : Route }
 *     val nav = Navigator<Route>(Route.Home)
 *     nav.push(Route.Detail("42"))     // open a child screen
 *     nav.back()                        // go back; false at the root (let the OS close the app)
 *     nav.reset(Route.Home)             // switch the root tab / after sign-in: clears the stack
 *     nav.current.collect { … }         // StateFlow — Compose reads it with collectAsState (see NavHost in appkit-ui)
 */
class Navigator<R : Any>(start: R) {
    private val _stack = MutableStateFlow(listOf(start))
    /** The whole stack, root first. */
    val stack: StateFlow<List<R>> = _stack.asStateFlow()
    val current: R get() = _stack.value.last()
    val canGoBack: Boolean get() = _stack.value.size > 1

    /** Opens a child screen. Already on that exact route → nothing is added (a double tap does not open it twice). */
    fun push(route: R) { if (current != route) _stack.value = _stack.value + route }

    /** Replaces the current screen with [route] (not kept in history). */
    fun replace(route: R) { _stack.value = _stack.value.dropLast(1) + route }

    /** Clears the stack, leaving only [route]: switching the root tab, or moving to another flow (after sign-in). */
    fun reset(route: R) { _stack.value = listOf(route) }

    /** Goes back one screen. Returns false at the root — then let the OS handle the back button (close the app). */
    fun back(): Boolean {
        if (!canGoBack) return false
        _stack.value = _stack.value.dropLast(1)
        return true
    }

    /** Goes back to the nearest route matching [predicate] (keeping it). If none, nothing changes and it returns false. */
    fun popTo(predicate: (R) -> Boolean): Boolean {
        val i = _stack.value.indexOfLast(predicate)
        if (i < 0) return false
        _stack.value = _stack.value.take(i + 1)
        return true
    }
}

/**
 * Turns links (deep links, share links) into routes, by path patterns with `{name}` parameters:
 *
 *     val links = DeepLinks<Route> {
 *         route("/s/{token}") { Route.PublicActivity(it["token"]!!) }
 *         route("/activities/{id}") { Route.Detail(it["id"]!!) }
 *     }
 *     links.resolve("https://app.example.com/s/abc123?x=1")   // → Route.PublicActivity("abc123")
 *
 * Ignores the host of web links (http/https), the query and extra `/` (a `myapp://s/abc` link treats `s/abc` as the path); patterns match segment by segment, so `/s/{token}` does not match `/s/a/b`. No match → null.
 */
class DeepLinks<R : Any>(build: Builder<R>.() -> Unit) {
    class Builder<R : Any> {
        internal val rules = mutableListOf<Pair<List<String>, (Map<String, String>) -> R?>>()
        fun route(pattern: String, make: (Map<String, String>) -> R?) { rules += segments(pattern) to make }
    }

    private val rules = Builder<R>().apply(build).rules

    fun resolve(link: String): R? {
        val parts = segments(pathOf(link))
        for ((pattern, make) in rules) {
            if (pattern.size != parts.size) continue
            val params = mutableMapOf<String, String>()
            val ok = pattern.indices.all { i ->
                val p = pattern[i]
                if (p.startsWith("{") && p.endsWith("}")) { params[p.substring(1, p.length - 1)] = parts[i]; true } else p == parts[i]
            }
            if (ok) make(params)?.let { return it }
        }
        return null
    }

    private companion object {
        fun segments(path: String) = path.split('/').filter { it.isNotEmpty() }
        fun pathOf(link: String): String {
            val noQuery = link.substringBefore('#').substringBefore('?')
            if ("://" !in noQuery) return "/" + noQuery
            val scheme = noQuery.substringBefore("://").lowercase()
            val rest = noQuery.substringAfter("://")
            // http(s)://host/some/path → drop the host;  myapp://some/path → the "host" of a custom scheme is really the first path segment, keep it.
            return "/" + if (scheme == "http" || scheme == "https") rest.substringAfter('/', "") else rest
        }
    }
}
