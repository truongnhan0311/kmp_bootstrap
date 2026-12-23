package kmp.bootstrap.appkit.iot

import kmp.bootstrap.appkit.AppCrypto

/*
 * Pairing codes people can read and type (like Tuya activation tokens): 8 characters by default from a 32-character alphabet without 0/O/1/I,
 * shown as two groups "K7Q2 M9XA". Users may type lower/upper case, spaces or dashes.
 * The SERVER generates the code and tracks its expiry (e.g. 10 minutes, single use); the app only shows, reads back and checks the format before sending.
 */
class PairingCode(
    val alphabet: String = DEFAULT_ALPHABET,
    val length: Int = 8,
    val groupSize: Int = 4,
) {
    init {
        require(alphabet.length >= 2 && alphabet.toSet().size == alphabet.length) { "alphabet must have at least 2 distinct characters" }
        require(alphabet == alphabet.uppercase()) { "alphabet must be upper case" }
        require(length > 0 && groupSize > 0) { "length and groupSize must be positive" }
    }

    /** A secure random code (for servers written in Kotlin, or tests). */
    fun generate(): String = AppCrypto.randomString(length, alphabet)

    /** "K7Q2M9XA" → "K7Q2 M9XA". */
    fun format(code: String): String = code.chunked(groupSize).joinToString(" ")

    /** Normalizes what the user typed or scanned; `null` if the length is wrong or a character is outside the alphabet. */
    fun normalize(input: String): String? {
        val code = input.filterNot { it.isWhitespace() || it == '-' }.uppercase()
        return code.takeIf { it.length == length && it.all { c -> c in alphabet } }
    }

    companion object {
        const val DEFAULT_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val Default = PairingCode()
    }
}
