package kmp.bootstrap.appkit

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's theme choice: follow the device, light, or dark. */
enum class ThemeMode { System, Light, Dark }

/*
 * User settings REMEMBERED across launches: light/dark/system theme and language.
 *
 *     val settings = AppSettings(AppKit.storage.prefs)          // reads the saved choices and sets Language.current
 *     settings.setTheme(ThemeMode.Dark)                           // saves + emits to the UI
 *     settings.setLanguage("vi")                                  // saves + changes Language.current
 *     settings.theme.collect { … }                                // StateFlow<ThemeMode>
 *     settings.applyAccount(theme = "dark", language = "en")      // after sign-in: choices saved on the account win over the device
 *
 * Rule "the user's latest choice wins": a choice made on the device before it reached the account is NOT overwritten by the account at the next sign-in
 * (see [unsyncedChanges]); the app pushes to the account and then calls [markSynced].
 */
class AppSettings(private val prefs: KeyValueStore) {
    private val _theme = MutableStateFlow(readTheme())
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()
    private val _language = MutableStateFlow("")
    /** The saved language ("" = follow the device). The language IN USE is [Language.current]. */
    val language: StateFlow<String> = _language.asStateFlow()

    init {
        prefs.get(LANG_KEY)?.takeIf { it.isNotBlank() }?.let { _language.value = it; Language.current = it }
    }

    fun setTheme(mode: ThemeMode) { _theme.value = mode; prefs.put(THEME_KEY, mode.name.lowercase()); markUnsynced("theme") }

    /** Sets the language ("vi", "en"…); an empty string = follow the device again. */
    fun setLanguage(code: String) {
        _language.value = code; prefs.put(LANG_KEY, code.ifBlank { null }); markUnsynced("language")
        if (code.isBlank()) Language.reset() else Language.current = code
    }

    /** Changes made on the device that the account does not know yet ("theme", "language"). Empty = in sync. */
    val unsyncedChanges: Set<String> get() = prefs.get(UNSYNCED_KEY)?.split(',')?.filter { it.isNotBlank() }?.toSet().orEmpty()

    /** Reports that the choices were pushed to the account successfully. */
    fun markSynced() { prefs.put(UNSYNCED_KEY, null) }

    /**
     * Applies the choices saved on the account (null = the account has none). Fields changed on the device and not pushed yet ([unsyncedChanges]) KEEP the device choice.
     * Returns the fields where the device wins, so the app can push them to the account.
     */
    fun applyAccount(theme: String?, language: String?): Set<String> {
        val local = unsyncedChanges
        if ("theme" !in local && theme != null) ThemeMode.entries.firstOrNull { it.name.equals(theme, true) }?.let { _theme.value = it; prefs.put(THEME_KEY, it.name.lowercase()) }
        if ("language" !in local && language != null) { _language.value = language; prefs.put(LANG_KEY, language); Language.current = language }
        return local
    }

    private fun markUnsynced(field: String) { prefs.put(UNSYNCED_KEY, (unsyncedChanges + field).joinToString(",")) }
    private fun readTheme() = ThemeMode.entries.firstOrNull { it.name.equals(prefs.get(THEME_KEY), true) } ?: ThemeMode.System

    private companion object { const val THEME_KEY = "settings.theme"; const val LANG_KEY = "settings.language"; const val UNSYNCED_KEY = "settings.unsynced" }
}
