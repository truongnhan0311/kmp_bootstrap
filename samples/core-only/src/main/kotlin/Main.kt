import kmp.bootstrap.appkit.*
import kotlinx.coroutines.runBlocking
import kotlin.time.Duration.Companion.hours

fun main() = runBlocking {
    Language.current = "vi"
    val box = AppCrypto.encryptText("hello", "password")
    println("decrypted: " + AppCrypto.decryptText(box, "password"))
    val cache = TtlCache<String, String>(1.hours)
    println("cache: " + cache.getOrLoad("k") { "loaded once" } + " / " + cache.getOrLoad("k") { "not run" })
    println("sample error: " + Language.text(Msg.NetworkUnreachable))
}
