package kmp.bootstrap.appkit.platform

import kmp.bootstrap.appkit.KeyValueStore
import kmp.bootstrap.appkit.Language
import kmp.bootstrap.appkit.Msg
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/*
 * Locks the app with face / fingerprint / device passcode, like banking apps:
 *
 *     val lock = AppLock(deviceAuth(), AppKit.storage.prefs)
 *     when (lock.state.value) { Off, Unlocked -> app; Locked -> "Unlock" screen; NeedsPassword -> sign-in screen }
 *     lock.unlock()                 // the "Unlock" button
 *     lock.onBackground() / lock.onForeground()   // from the app lifecycle: relocks after [timeout] in the background
 *
 * Unlocking happens ON THE DEVICE: no server call, the saved session (tokens) stays the same. This is a UI gate; tokens stay
 * in Keystore/Keychain as before. If the device loses every screen lock → NeedsPassword: sign in with the password, then call [passwordLoginSucceeded].
 */
class AppLock(
    private val auth: DeviceAuth,
    private val prefs: KeyValueStore,
    private val timeout: Duration = 5.minutes,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    enum class State {
        /** The user has not turned the lock on. */
        Off,
        /** Must unlock before seeing content. */
        Locked,
        Unlocked,
        /** The lock is on but the device has no screen lock anymore: use the account password. */
        NeedsPassword,
    }

    private val _state = MutableStateFlow(startState())
    val state: StateFlow<State> = _state.asStateFlow()
    private var backgroundAt: Long? = null

    val enabled: Boolean get() = prefs.get(KEY) == "1"

    private fun startState(): State = when {
        !enabled -> State.Off
        auth.available() == DeviceAuthKind.None -> State.NeedsPassword
        else -> State.Locked
    }

    /** Turns the lock on: one successful authentication is required right away (to be sure the owner turns it on and the device has a lock). */
    suspend fun enable(reason: String = Language.text(Msg.UnlockPrompt)): DeviceAuthResult {
        if (auth.available() == DeviceAuthKind.None) return DeviceAuthResult.NotAvailable
        val r = auth.authenticate(reason)
        if (r == DeviceAuthResult.Success) {
            prefs.put(KEY, "1")
            _state.value = State.Unlocked
        }
        return r
    }

    fun disable() {
        prefs.put(KEY, null)
        backgroundAt = null
        _state.value = State.Off
    }

    /** Unlocks. Without the lock it counts as unlocked. */
    suspend fun unlock(reason: String = Language.text(Msg.UnlockPrompt)): DeviceAuthResult {
        if (!enabled) { _state.value = State.Off; return DeviceAuthResult.Success }
        if (auth.available() == DeviceAuthKind.None) { _state.value = State.NeedsPassword; return DeviceAuthResult.NotAvailable }
        val r = auth.authenticate(reason)
        when (r) {
            DeviceAuthResult.Success -> _state.value = State.Unlocked
            DeviceAuthResult.LockedOut, DeviceAuthResult.NotAvailable -> _state.value = State.NeedsPassword
            else -> Unit   // cancelled or failed: stays locked, the user tries again
        }
        return r
    }

    fun onBackground() {
        if (_state.value == State.Unlocked) backgroundAt = nowMillis()
    }

    fun onForeground() {
        val since = backgroundAt ?: return
        backgroundAt = null
        if (enabled && _state.value == State.Unlocked && nowMillis() - since >= timeout.inWholeMilliseconds) {
            _state.value = if (auth.available() == DeviceAuthKind.None) State.NeedsPassword else State.Locked
        }
    }

    /** The user signed in with the password (the fallback path): unlocked for this session. */
    fun passwordLoginSucceeded() {
        _state.value = if (enabled) State.Unlocked else State.Off
    }

    /** Sign-out: turns the lock off; the next user turns it on again for their own account. */
    fun signedOut() = disable()

    private companion object { const val KEY = "appkit.applock.enabled" }
}
