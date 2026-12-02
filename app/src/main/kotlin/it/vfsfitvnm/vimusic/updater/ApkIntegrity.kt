package it.vfsfitvnm.vimusic.updater

import java.io.File
import java.security.MessageDigest

internal object ApkIntegrity {
    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
    fun parseChecksum(text: String, name: String): String? {
        val row = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.singleOrNull() ?: return null
        val parts = row.split(Regex("\\s+"), limit = 2)
        return parts.getOrNull(0)?.takeIf { it.matches(Regex("[a-fA-F0-9]{64}")) && parts.getOrNull(1)?.removePrefix("*") == name }?.lowercase()
    }
    fun matches(file: File, expected: String): Boolean {
        if (!expected.matches(Regex("[a-fA-F0-9]{64}"))) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        return hex(digest.digest()).equals(expected, ignoreCase = true)
    }
}
