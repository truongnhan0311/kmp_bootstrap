package kmp.bootstrap.appkit.platform

/** An image the user just picked (original bytes, file name, content type) — send it straight to the server as multipart. */
class PickedImage(val bytes: ByteArray, val filename: String, val contentType: String)

/*
 * Things ONLY the OS can do, behind ONE interface for every platform — screens never know what they run on:
 *
 *     val platform = platformServices()                // Android: needs AppKitPlatform.attach(activity) in MainActivity
 *     platform.openUrl("https://example.com")           // opens the browser
 *     platform.copyToClipboard("invite code: ABC")
 *     platform.shareText("Check out my workout: https://…")   // the OS share sheet
 *     val image = platform.pickImage()                  // pick from the library; null if the user cancels
 *     platform.timezoneId()                              // "Asia/Ho_Chi_Minh"
 *
 * Tests and previews use [FakePlatformServices] (records calls, never touches the OS).
 */
interface PlatformServices {
    fun openUrl(url: String)
    fun copyToClipboard(text: String)
    /** Opens the share sheet. True if it opened; on false the app should fall back to [copyToClipboard]. */
    fun shareText(text: String): Boolean
    /**
     * Hands a FILE out of the app: Android/iOS open the OS share/save sheet, desktop writes into the Downloads folder.
     * `filename` should already be sanitized (no `/`, `..`). Returns false when it cannot. Defaults to false so older implementations still compile.
     */
    fun shareFile(filename: String, bytes: ByteArray, mimeType: String): Boolean = false
    /** Opens the image picker. Returns null if the user cancels or nothing could be picked. */
    suspend fun pickImage(): PickedImage?
    /** The device's IANA time zone ("Asia/Ho_Chi_Minh"). */
    fun timezoneId(): String
}

/** The real implementation for the current platform. */
expect fun platformServices(): PlatformServices

/** A fake for tests and previews: records every call and returns the values you set. */
class FakePlatformServices(
    var timezone: String = "UTC",
    var shareWorks: Boolean = true,
    var nextImage: PickedImage? = null,
) : PlatformServices {
    val openedUrls = mutableListOf<String>()
    val copied = mutableListOf<String>()
    val shared = mutableListOf<String>()
    val sharedFiles = mutableListOf<Triple<String, ByteArray, String>>()
    override fun openUrl(url: String) { openedUrls += url }
    override fun copyToClipboard(text: String) { copied += text }
    override fun shareText(text: String): Boolean { shared += text; return shareWorks }
    override fun shareFile(filename: String, bytes: ByteArray, mimeType: String): Boolean { sharedFiles += Triple(filename, bytes, mimeType); return shareWorks }
    override suspend fun pickImage(): PickedImage? = nextImage.also { nextImage = null }
    override fun timezoneId(): String = timezone
}

/** Opens a link safely: only http/https/mailto/tel. Odd strings (javascript:, file:…) are refused. True if opened. */
fun PlatformServices.openLink(url: String): Boolean {
    val scheme = url.substringBefore(':', "").lowercase()
    if (scheme !in SAFE_SCHEMES) return false
    openUrl(url)
    return true
}

private val SAFE_SCHEMES = setOf("http", "https", "mailto", "tel")

/** Shares, falling back to copying when the OS cannot open a share sheet. True if shared, false if only copied. */
fun PlatformServices.shareOrCopy(text: String): Boolean {
    if (shareText(text)) return true
    copyToClipboard(text)
    return false
}
