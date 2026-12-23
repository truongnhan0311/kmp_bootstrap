package kmp.bootstrap.appkit

import io.ktor.client.engine.HttpClientEngine

/**
 * A global entry point, callable from ANYWHERE in the app without passing objects through every screen:
 *
 *     // once, at startup
 *     AppKit.start(AppKitConfig(name = "my-app", baseUrls = listOf("https://api.example.com"), contract = PlainJsonContract(Endpoints.taper())))
 *
 *     // anywhere
 *     AppKit.client.send("GET", "/api/me") { … }
 *     AppKit.refreshSession()          // refresh the session now
 *     AppKit.storage.prefs.putBool("dark", true)
 *     AppLog.i("home", "opened")
 *
 * Tests, or apps that want to manage things themselves, skip `AppKit` and use `AuthedClient` / `AppStorage` directly.
 */
class AppKitConfig(
    val name: String,
    val baseUrls: List<String>,
    val contract: AuthContract,
    val appId: String = name,
    val engine: HttpClientEngine? = null,
    val logToFile: Boolean = true,
    /** Server addresses read at runtime (apps that let users change the server). When set they replace [baseUrls]; the session survives an address change. */
    val baseUrlsProvider: (() -> List<String>)? = null,
    /** Refresh the access token EARLY when fewer than this many seconds are left (reads the JWT `exp`); 0 = only refresh after a rejection. */
    val refreshMarginSeconds: Long = 120,
    /** Automatic retries for READ (GET) requests on timeout/5xx/429; 0 = off. Writes are never retried automatically. */
    val getRetries: Int = 1,
    /** Maximum time for one request (ms). Raise it for apps with slow calls (e.g. AI answers taking tens of seconds). */
    val requestTimeoutMs: Long = 30_000,
)

object AppKit {
    private var _client: AuthedClient? = null
    private var _storage: AppStorage? = null
    private var _fileLog: RotatingFileSink? = null
    private var _endpoints: Endpoints? = null

    val client: AuthedClient get() = _client ?: error("Call AppKit.start(...) first")
    /** The app's API paths — take them from here instead of typing strings everywhere. */
    val endpoints: Endpoints get() = _endpoints ?: error("Call AppKit.start(...) first")
    val storage: AppStorage get() = _storage ?: error("Call AppKit.start(...) first")

    fun start(config: AppKitConfig) {
        val storage = AppStorage(config.name)
        _storage = storage
        _endpoints = config.contract.endpoints
        val sinks = mutableListOf<LogSink>(ConsoleSink())
        if (config.logToFile) runCatching { RotatingFileSink(platformLogDir(config.name)).also { _fileLog = it; sinks += it } }
        AppLog.install(*sinks.toTypedArray())
        val failover = config.baseUrlsProvider?.let { Failover(it) } ?: Failover(config.baseUrls)
        _client = AuthedClient(
            HttpTransport(failover, config.appId, config.engine, config.getRetries, requestTimeoutMs = config.requestTimeoutMs),
            storage.tokens, config.contract, config.refreshMarginSeconds,
        )
    }

    /** Refresh the session now — see [AuthedClient.refreshNow]. */
    suspend fun refreshSession(): Boolean = client.refreshNow()

    /** Call when the app is about to exit so the last log lines reach the disk. */
    suspend fun flushLogs() { _fileLog?.flush() }

    /** All logs in the rotating files (newest file first) to bundle for support (`LogExport.bundle`); "" when no file is written. */
    suspend fun readLogs(): String { val f = _fileLog ?: return ""; f.flush(); return f.readAll() }
}
