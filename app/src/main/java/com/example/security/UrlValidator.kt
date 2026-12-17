package com.example.security

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Validates and sanitizes user-provided IPTV URLs and stream links.
 * Enforces safe http/https schemes and prevents credential leakage in logs or UI messages.
 */
object UrlValidator {

    private val allowedSchemes = setOf("http", "https")
    private val sensitiveQueryParams = setOf("password", "pass", "pwd", "token", "key", "auth", "username", "user")

    fun isValidHttpUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it == '\r' || it == '\n' || it.isISOControl() }) {
            return false
        }
        val parsed = trimmed.toHttpUrlOrNull() ?: return false
        return parsed.scheme.lowercase() in allowedSchemes && parsed.host.isNotBlank()
    }

    fun normalizeServerUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.contains("://")) trimmed else "http://$trimmed"
        val parsed = withScheme.toHttpUrlOrNull() ?: return null
        if (parsed.scheme.lowercase() !in allowedSchemes || parsed.host.isBlank()) return null
        val portPart = if ((parsed.scheme == "http" && parsed.port == 80) ||
            (parsed.scheme == "https" && parsed.port == 443)
        ) "" else ":${parsed.port}"
        val cleanPath = parsed.encodedPath.trimEnd('/')
        return "${parsed.scheme}://${parsed.host}$portPart$cleanPath"
    }

    fun isSafeStreamUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it == '\r' || it == '\n' || it.isISOControl() }) {
            return false
        }
        val lower = trimmed.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return trimmed.toHttpUrlOrNull() != null
        }
        return false
    }

    /**
     * Strips passwords, tokens, and userinfo from any URL before showing errors or diagnostics.
     */
    fun sanitizeForDisplay(rawUrl: String): String {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return "[invalid-url]"
        val builder = parsed.newBuilder()
            .username("")
            .password("")
        val names = parsed.queryParameterNames
        if (names.isNotEmpty()) {
            builder.query(null)
            for (name in names) {
                val values = parsed.queryParameterValues(name)
                if (name.lowercase() in sensitiveQueryParams) {
                    builder.addQueryParameter(name, "***")
                } else {
                    values.forEach { v -> builder.addQueryParameter(name, v) }
                }
            }
        }
        return builder.build().toString()
    }
}
