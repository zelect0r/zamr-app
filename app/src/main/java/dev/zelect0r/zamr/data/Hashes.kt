package dev.zelect0r.zamr.data

import java.io.File
import java.security.MessageDigest

/** SHA-256 helpers for download verification. */
object Hashes {

    private val HEX = "0123456789abcdef".toCharArray()
    private val SHA256_PATTERN = Regex("(?i)\\b[0-9a-f]{64}\\b")

    /** Streaming SHA-256 of [file], lowercase hex, or null when unreadable. */
    fun sha256(file: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().toHex()
    } catch (_: Exception) {
        null
    }

    /** SHA-256 of [bytes], lowercase hex. */
    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    /**
     * Extracts a SHA-256 from formats like `sha256:<hex>`, `<hex>  file.zip`
     * or a bare hex string. Returns lowercase hex or null.
     */
    fun parse(value: String?): String? {
        if (value.isNullOrBlank()) return null
        return SHA256_PATTERN.find(value)?.value?.lowercase()
    }

    /** True when [file] hashes to [expected] (which may carry a `sha256:` prefix). */
    fun matches(file: File, expected: String?): Boolean {
        val wanted = parse(expected) ?: return false
        val actual = sha256(file) ?: return false
        return actual.equals(wanted, ignoreCase = true)
    }

    private fun ByteArray.toHex(): String {
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = HEX[v ushr 4]
            out[i * 2 + 1] = HEX[v and 0x0F]
        }
        return String(out)
    }
}
