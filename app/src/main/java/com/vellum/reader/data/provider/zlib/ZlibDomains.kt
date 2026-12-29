package com.vellum.reader.data.provider.zlib

/** Domain helpers shared by login, session storage and download routing. */
object ZlibDomains {

    /** Normalises a user-entered domain to https://host form; null when unusable. */
    fun normalizeDomain(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val withoutTrailing = withScheme.trimEnd('/')
        val host = withoutTrailing.substringAfter("://").substringBefore('/')
        return if (host.isBlank() || !host.contains('.')) null else withoutTrailing
    }

    /** Scheme + host of a URL, e.g. https://z-lib.sk from a page URL. */
    fun baseUrlOf(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        val scheme = trimmed.substringBefore("://")
        val host = trimmed.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        if (host.isBlank() || !host.contains('.')) return null
        return "$scheme://$host"
    }
}
