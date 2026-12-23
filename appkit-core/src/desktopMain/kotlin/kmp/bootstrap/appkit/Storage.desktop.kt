package kmp.bootstrap.appkit

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Properties

/** Data folder; change it with `-Dappkit.storage.dir=…` (tests use a temp folder). */
private fun baseDir(): File = File(System.getProperty("appkit.storage.dir") ?: (System.getProperty("user.home") + "/.appkit")).also { it.mkdirs() }

actual fun platformPrefs(name: String): KeyValueStore = FileKeyValueStore(File(baseDir(), "$name.prefs"), secret = false)

/** Desktop does NOT encrypt: an owner-only (0600) file. Fine for local runs, not a vault. */
actual fun platformSecrets(name: String): KeyValueStore = FileKeyValueStore(File(baseDir(), "$name.secrets"), secret = true)

/** Key–value pairs in a .properties file; written to a temp file and renamed so a half-written file is never left behind. */
class FileKeyValueStore(private val file: File, private val secret: Boolean) : KeyValueStore {
    private val lock = Any()
    private val props = Properties().also { p -> if (file.exists()) file.inputStream().use { runCatching { p.load(it) } } }

    override fun get(key: String): String? = synchronized(lock) { props.getProperty(key) }

    override fun put(key: String, value: String?) = synchronized(lock) {
        if (value == null) props.remove(key) else props.setProperty(key, value)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().use { props.store(it, null) }
        if (secret) runCatching { Files.setPosixFilePermissions(tmp.toPath(), PosixFilePermissions.fromString("rw-------")) }
        Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        Unit
    }
}
