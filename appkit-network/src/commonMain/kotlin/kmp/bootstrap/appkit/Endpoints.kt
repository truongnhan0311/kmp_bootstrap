package kmp.bootstrap.appkit

/**
 * The ONE place declaring the app's API paths. No class in the kit (sign-in contract, push contract…) carries paths
 * of its own — they take these [Endpoints]. Changing the API version (`/api/v2` → `/api/v3`) or the backend happens here:
 *
 *     val endpoints = Endpoints.taper(prefix = "/api/v2")       // or Endpoints.flat(), or declare every path yourself
 *     AppKit.start(AppKitConfig(name = "my-app", baseUrls = …, contract = PlainJsonContract(endpoints)))
 *     AppKit.endpoints.login                                    // app code takes paths from here too, no typed strings
 *
 * App-specific paths (activities, profile…) go into [extra], then `endpoints["activities"]`.
 */
data class Endpoints(
    val login: String,
    val refresh: String,
    val logout: String,
    val register: String? = null,
    val me: String? = null,
    /** Base path for registering push devices (see PushContract). Null if the app has no push. */
    val devices: String? = null,
    val extra: Map<String, String> = emptyMap(),
    /** Forgotten password, step 1: ask for an emailed reset code (`AuthedClient.requestPasswordReset`). Null if the backend has none. */
    val passwordForgot: String? = null,
    /** Forgotten password, step 2: set a new password with the code (`AuthedClient.resetPassword`). */
    val passwordReset: String? = null,
) {
    /** An app-specific path declared in [extra]; missing → a clear error instead of a wrong call. */
    operator fun get(name: String): String = extra[name] ?: error("Endpoint '$name' is not defined in Endpoints.extra")

    /**
     * Paths that NEVER carry a token or trigger a refresh: sign-in, sign-up, refresh, forgot/reset password (no loops, and there is no session to attach).
     * Logout is NOT here: revoking a session belongs to the signed-in user, so servers usually put it behind auth middleware
     * (Taper: to block the current access token) — without Bearer, logout silently fails and the refresh token stays alive.
     */
    internal val authPaths: Set<String> get() = setOfNotNull(login, register, refresh, passwordForgot, passwordReset)

    fun requireDevices(): String = devices ?: error("Endpoints.devices is required for push notifications")
    fun requirePasswordForgot(): String = passwordForgot ?: error("Endpoints.passwordForgot is required for password reset")
    fun requirePasswordReset(): String = passwordReset ?: error("Endpoints.passwordReset is required for password reset")

    companion object {
        /** Taper (Goravel): `{prefix}/auth/login|register|refresh|logout|me`, devices at `{prefix}/me/devices`. */
        fun taper(prefix: String = "/api/v2", extra: Map<String, String> = emptyMap()) = Endpoints(
            login = "$prefix/auth/login", register = "$prefix/auth/register", refresh = "$prefix/auth/refresh",
            logout = "$prefix/auth/logout", me = "$prefix/auth/me", devices = "$prefix/me/devices", extra = extra,
        )

        /**
         * Flat style: `{prefix}/login`, `{prefix}/refresh`, `{prefix}/logout`; push registration at [pushPath]. Backends with other paths (e.g. `/refresh/token`)
         * declare `Endpoints(login = …, refresh = …, logout = …)` in the app — one backend's paths do not belong in the kit.
         */
        fun flat(prefix: String = "/api", pushPath: String = "/push", extra: Map<String, String> = emptyMap()) = Endpoints(
            login = "$prefix/login", refresh = "$prefix/refresh", logout = "$prefix/logout", devices = pushPath, extra = extra,
        )
    }
}
