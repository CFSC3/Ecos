package com.app.ecos.core.qr

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

data class ParsedGuestQrPayload(
    val passId: String,
    val albumId: String? = null
)

object EcosQrPayload {

    private const val SCHEME = "ecos"
    private const val HOST = "guest"
    private const val PARAM_PASS = "p"
    private const val PARAM_ALBUM = "a"

    fun encode(passId: String, albumId: String): String {
        val normalizedPass = normalizeShareCode(passId)
        val encodedPass = URLEncoder.encode(normalizedPass, Charsets.UTF_8.name())
        val encodedAlbum = URLEncoder.encode(albumId.trim(), Charsets.UTF_8.name())
        return "$SCHEME://$HOST?$PARAM_PASS=$encodedPass&$PARAM_ALBUM=$encodedAlbum"
    }

    fun parse(rawValue: String): ParsedGuestQrPayload? {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) return null

        val uri = runCatching { URI(trimmed) }.getOrNull()
        if (uri != null &&
            uri.scheme.equals(SCHEME, ignoreCase = true) &&
            uri.host.equals(HOST, ignoreCase = true)
        ) {
            val params = parseQueryParams(uri.rawQuery)
            val rawPass = params[PARAM_PASS]?.trim().orEmpty()
            val normalizedPass = normalizeShareCode(rawPass)
            if (normalizedPass.isBlank()) return null

            val albumId = params[PARAM_ALBUM]?.trim()?.takeIf { it.isNotEmpty() }
            return ParsedGuestQrPayload(
                passId = normalizedPass,
                albumId = albumId
            )
        }

        // Rejeita URLs/URIs de outros aplicativos ou sites (ex.: https://...)
        if (trimmed.contains("://")) return null

        // Fallback: se o QR contiver apenas o código curto (ex.: 7K9M-2P4X)
        val normalizedCode = normalizeShareCode(trimmed)
        val rawAlphanumericLength = normalizedCode.replace("-", "").length
        return if (rawAlphanumericLength in 6..8) {
            ParsedGuestQrPayload(passId = normalizedCode, albumId = null)
        } else {
            null
        }
    }

    fun normalizeShareCode(raw: String): String {
        val cleaned = raw
            .uppercase()
            .filter { it in 'A'..'Z' || it in '0'..'9' }

        return when {
            cleaned.length == 8 -> "${cleaned.substring(0, 4)}-${cleaned.substring(4, 8)}"
            else -> cleaned
        }
    }

    private fun parseQueryParams(rawQuery: String?): kotlin.collections.Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        rawQuery.split("&").forEach { pair ->
            if (pair.isBlank()) return@forEach
            val idx = pair.indexOf('=')
            val rawKey = if (idx >= 0) pair.substring(0, idx) else pair
            val rawVal = if (idx >= 0) pair.substring(idx + 1) else ""
            val key = decodeQueryComponent(rawKey)
            val value = decodeQueryComponent(rawVal)
            if (key.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    private fun decodeQueryComponent(value: String): String {
        return runCatching {
            URLDecoder.decode(value, Charsets.UTF_8.name())
        }.getOrDefault(value)
    }
}