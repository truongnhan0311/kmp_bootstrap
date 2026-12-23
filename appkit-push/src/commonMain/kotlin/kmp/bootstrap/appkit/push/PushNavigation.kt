package kmp.bootstrap.appkit.push

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A notification that was tapped/received, per the standard data payload: `type` (kind) + `id` (object), with `title`/`body`/`silent`. */
data class PushMessage(val type: String?, val id: String?, val title: String?, val body: String?, val silent: Boolean,
                       /** Still shown, but without sound or vibration (data `quiet` = "1"). Unlike [silent]: shows nothing. */
                       val quiet: Boolean = false) {
    companion object {
        /** Reads the data payload (Android `RemoteMessage.data`, iOS `userInfo`). A `uuid` key is accepted as `id` (some backends use `uuid`). */
        fun fromData(data: Map<String, String?>) = PushMessage(
            type = data["type"]?.takeIf { it.isNotBlank() },
            id = (data["id"] ?: data["uuid"])?.takeIf { it.isNotBlank() },
            title = data["title"], body = data["body"], silent = data["silent"] == "1", quiet = data["quiet"] == "1",
        )
    }
}

/**
 * The bridge from a notification tap (platform) to REAL navigation in Compose. The platform calls [request]; the root screen observes
 * [target], and after navigating calls [consumed] so rotation/returning does not navigate again. The app decides which screen a `type` opens.
 */
object PushNavigation {
    private val _target = MutableStateFlow<PushMessage?>(null)
    val target: StateFlow<PushMessage?> = _target.asStateFlow()
    fun request(message: PushMessage) { _target.value = message }
    fun consumed() { _target.value = null }
}
