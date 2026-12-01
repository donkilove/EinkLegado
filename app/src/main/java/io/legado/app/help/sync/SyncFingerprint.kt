package io.legado.app.help.sync

import java.security.MessageDigest

/**
 * 同步模块通用 SHA-256 指纹工具。
 */
object SyncFingerprint {

    private const val PREFIX = "v6:"

    fun ofJson(normalizedJson: String): String = PREFIX + sha256Hex(normalizedJson)

    /**
     * 识别极早期（v1/v2 之前）的 32 位纯数字 hashCode 指纹。
     */
    fun isLegacy(fingerprint: String?): Boolean {
        if (fingerprint.isNullOrEmpty()) return false
        return fingerprint.matches(Regex("-?\\d+"))
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            if (v < 0x10) sb.append('0')
            sb.append(v.toString(16))
        }
        return sb.toString()
    }
}
