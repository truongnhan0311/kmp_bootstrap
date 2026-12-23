package kmp.bootstrap.appkit

/** Error categories so the UI can decide what to show without comparing HTTP codes everywhere. */
enum class ErrorKind {
    /** Never reached the server (offline, DNS, SSL). */ Network,
    /** Timed out. */ Timeout,
    /** 401 — invalid session (a refresh was tried and still failed). */ Unauthorized,
    /** 403 — signed in but not allowed. */ Forbidden,
    /** 404 — not there (often a normal state, not an incident). */ NotFound,
    /** 409 — state conflict. */ Conflict,
    /** 400/422 — the submitted data was rejected. */ Invalid,
    /** 429 — too many calls. */ RateLimited,
    /** 5xx — server error. */ Server,
    /** The server answered but the JSON could not be read as expected. */ Parse,
    /** Everything else. */ Other;

    companion object {
        fun ofStatus(status: Int): ErrorKind = when (status) {
            401 -> Unauthorized; 403 -> Forbidden; 404 -> NotFound; 409 -> Conflict; 400, 422 -> Invalid; 429 -> RateLimited
            in 500..599 -> Server; 0 -> Network; else -> Other
        }
    }
}

/** An error with the HTTP code (0 = no response) and a [kind]; `requestId` is for looking up the server logs. */
class ApiError(
    val status: Int,
    override val message: String,
    val requestId: String? = null,
    val kind: ErrorKind = ErrorKind.ofStatus(status),
    cause: Throwable? = null,
) : Exception(message, cause) {
    val isNetwork get() = kind == ErrorKind.Network || kind == ErrorKind.Timeout
    val isTimeout get() = kind == ErrorKind.Timeout
    val isUnauthorized get() = kind == ErrorKind.Unauthorized
    val isNotFound get() = kind == ErrorKind.NotFound
    /** Worth retrying automatically (transient): network, timeout, 429, 5xx. */
    val isRetryable get() = kind == ErrorKind.Network || kind == ErrorKind.Timeout || kind == ErrorKind.RateLimited || kind == ErrorKind.Server
}

/**
 * Writes ONE log line for an error about to be thrown to the caller — a single place, so every error leaves a trace, with `requestId` for the server side.
 * Level: our/server/network faults (Network, Timeout, Server, Parse) are Warn/Error; expected 4xx (404, 422, 401…) are only Info so the log
 * stays clean. The body is never logged (it may hold user data); server messages go through [Redactor] like every log line.
 */
internal fun ApiError.logFailure(method: String, path: String): ApiError {
    val level = when (kind) {
        ErrorKind.Parse -> LogLevel.Error
        ErrorKind.Network, ErrorKind.Timeout, ErrorKind.Server -> LogLevel.Warn
        else -> LogLevel.Info
    }
    val cause = cause?.let { " cause=${it::class.simpleName}" }.orEmpty()
    AppLog.log(level, "http", "$method $path FAILED kind=$kind status=$status" + (requestId?.let { " req=$it" } ?: "") + " msg=\"$message\"$cause", null)
    return this
}

/** A readable default message for an error kind in the current language — used when the server sends no message. */
fun ErrorKind.defaultMessage(): String = Language.text(
    when (this) {
        ErrorKind.Network -> Msg.NetworkUnreachable; ErrorKind.Timeout -> Msg.Timeout; ErrorKind.Unauthorized -> Msg.Unauthorized
        ErrorKind.Forbidden -> Msg.Forbidden; ErrorKind.NotFound -> Msg.NotFound; ErrorKind.Conflict -> Msg.Conflict
        ErrorKind.Invalid -> Msg.Invalid; ErrorKind.RateLimited -> Msg.RateLimited; ErrorKind.Server -> Msg.Server
        ErrorKind.Parse -> Msg.Parse; ErrorKind.Other -> Msg.Other
    }
)
