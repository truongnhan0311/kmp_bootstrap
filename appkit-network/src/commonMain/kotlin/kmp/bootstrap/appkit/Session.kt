package kmp.bootstrap.appkit

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

sealed interface SessionState<out U> {
    /** Checking the session at app start (show a splash). */
    data object Loading : SessionState<Nothing>
    data object SignedOut : SessionState<Nothing>
    data class SignedIn<U>(val user: U) : SessionState<U>
}

/*
 * The user session for the UI: "checking / signed out / signed in (with user info)". It wraps [AuthedClient], so all token work
 * is already handled; this class only holds the STATE for screens to observe:
 *
 *     val session = Session(client, loadUser = { client.get<User>("/api/me") }, userSerializer = User.serializer(), prefs = storage.prefs)
 *     session.restore()                                   // at app start
 *     val state by session.state.collectAsState()         // Loading → splash; SignedOut → sign-in; SignedIn(user) → the app
 *     session.signIn(client.raw("POST", endpoints.login, body, auth = false))
 *     session.signOut { push.unregister() }               // runs cleanup BEFORE forgetting the tokens (unregister push…)
 *
 * When the session really ends (dead refresh token) → back to SignedOut by itself. Opening the app offline with a session → the app opens with the user saved last time
 * (when `userSerializer` + `prefs` are given), instead of wrongly showing sign-in.
 */
class Session<U : Any>(
    private val client: AuthedClient,
    private val loadUser: suspend () -> U,
    private val userSerializer: KSerializer<U>? = null,
    private val prefs: KeyValueStore? = null,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow<SessionState<U>>(SessionState.Loading)
    val state: StateFlow<SessionState<U>> = _state.asStateFlow()
    val user: U? get() = (_state.value as? SessionState.SignedIn<U>)?.user

    /** Runs after every user arrival (sign-in, relaunch): sync settings, register for push… */
    var onSignedIn: suspend (U) -> Unit = {}

    init { scope.launch { client.sessionExpired.collect { forget(); _state.value = SessionState.SignedOut } } }

    /** Call at app start. */
    suspend fun restore() {
        if (!client.hasSession()) { _state.value = SessionState.SignedOut; return }
        try {
            accept(loadUser())
        } catch (e: ApiError) {
            when {
                e.isUnauthorized -> { client.logoutLocal(); forget(); _state.value = SessionState.SignedOut }
                e.isNetwork -> _state.value = readCached()?.let { SessionState.SignedIn(it) } ?: SessionState.SignedOut   // offline: use the saved user
                else -> throw e
            }
        }
    }

    /** After a sign-in/sign-up call: stores tokens, then loads the user. Returns false if the response has no tokens (wrong password…); then call `client.errorMessageOf(response)`. */
    suspend fun signIn(response: RawResponse): Boolean {
        if (!client.storeLogin(response)) return false
        accept(loadUser())
        return true
    }

    /** Reloads the user info (after a profile edit…). */
    suspend fun refreshUser() { if (_state.value is SessionState.SignedIn<*>) accept(loadUser()) }

    /** Signs out: runs [beforeLogout] (the token still works for API calls), revokes the session on the server, clears tokens + cache + the saved user. */
    suspend fun signOut(all: Boolean = false, beforeLogout: suspend () -> Unit = {}) {
        try { beforeLogout() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { AppLog.w("session", "pre-logout cleanup failed", e) }
        client.logout(all); forget(); _state.value = SessionState.SignedOut
    }

    private suspend fun accept(user: U) {
        remember(user); _state.value = SessionState.SignedIn(user)
        try { onSignedIn(user) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { AppLog.w("session", "onSignedIn hook failed", e) }
    }

    private fun remember(user: U) { val ser = userSerializer ?: return; prefs?.put(KEY, Json.encodeToString(ser, user)) }
    private fun readCached(): U? {
        val ser = userSerializer ?: return null
        val raw = prefs?.get(KEY) ?: return null
        return runCatching { Json { ignoreUnknownKeys = true }.decodeFromString(ser, raw) }.getOrNull()
    }
    private fun forget() { prefs?.put(KEY, null) }

    private companion object { const val KEY = "session.user" }
}
