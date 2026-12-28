package com.vellum.reader.data.provider.zlib

/** Parses a WebView cookie header into a name → value map. Pure and unit-testable. */
object ZlibCookieParser {

    fun parse(header: String?): Map<String, String> {
        if (header.isNullOrBlank()) return emptyMap()
        val cookies = LinkedHashMap<String, String>()
        header.split(';').forEach { part ->
            val trimmed = part.trim()
            if (trimmed.isEmpty()) return@forEach
            val separator = trimmed.indexOf('=')
            if (separator <= 0) return@forEach
            val name = trimmed.substring(0, separator).trim()
            val value = trimmed.substring(separator + 1).trim()
            if (name.isNotEmpty() && value.isNotEmpty()) cookies[name] = value
        }
        return cookies
    }

    /** Login is complete only when BOTH remix cookies are present. */
    fun hasLoginCookies(cookies: Map<String, String>): Boolean =
        !cookies[ZlibConstants.COOKIE_USER_ID].isNullOrBlank() &&
            !cookies[ZlibConstants.COOKIE_USER_KEY].isNullOrBlank()

    fun extractLoginCookies(header: String?): Pair<String, String>? {
        val cookies = parse(header)
        if (!hasLoginCookies(cookies)) return null
        return cookies.getValue(ZlibConstants.COOKIE_USER_ID) to cookies.getValue(ZlibConstants.COOKIE_USER_KEY)
    }
}
