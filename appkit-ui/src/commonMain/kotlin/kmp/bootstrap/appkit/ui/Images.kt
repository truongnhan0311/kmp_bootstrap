package kmp.bootstrap.appkit.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import kmp.bootstrap.appkit.TtlCache
import kotlin.time.Duration.Companion.hours

/** Decodes image bytes (PNG/JPEG/WebP) into a bitmap; null if broken. Implemented per platform. */
expect fun decodeImage(bytes: ByteArray): ImageBitmap?

/** A cache of decoded images by URL (at most 100 images, kept 1 hour) — scrolling a list does not reload avatars. When an image changes, `ImageCache.remove(url)`. */
object ImageCache { val cache = TtlCache<String, ImageBitmap>(ttl = 1.hours, maxEntries = 100) }

/**
 * An avatar loaded from the network: shows initials while waiting and when loading fails. [fetch] is HOW bytes are loaded (the kit knows no API):
 *
 *     AsyncAvatar(user.name, user.avatarUrl, fetch = { client.getBytes(it) })      // client is an AuthedClient: adds the JWT
 */
@Composable
fun AsyncAvatar(name: String?, url: String?, fetch: suspend (String) -> ByteArray?, modifier: Modifier = Modifier, size: Int = 32) {
    var image by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        image = null
        if (url == null) return@LaunchedEffect
        image = runCatching { ImageCache.cache.getOrLoad(url) { decodeImage(fetch(url) ?: error("no image")) ?: error("bad image") } }.getOrNull()
    }
    Avatar(name, image, size, modifier)
}
