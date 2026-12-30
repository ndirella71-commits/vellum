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

    /** Known clone/phishing markers that must never be used; z-lib.sk is the official host. */
    private val CLONE_MARKERS = listOf("z-library.bz", "zlib.bz")

    /**
     * Rewrites any clone domain in a URL (e.g. reader.z-library.bz or z-library.bz book/reader
     * links) to the official z-lib.sk host. Used for reader URLs, download links and legacy
     * stored read URLs.
     */
    fun sanitizeOfficialUrl(url: String): String {
        if (url.isBlank()) return url
        var result = url
        for (marker in CLONE_MARKERS) {
            if (result.contains(marker, ignoreCase = true)) {
                result = result
                    .replace("reader.z-library.bz", "reader.z-lib.sk", ignoreCase = true)
                    .replace("reader.zlib.bz", "reader.z-lib.sk", ignoreCase = true)
                    .replace("www.z-library.bz", "z-lib.sk", ignoreCase = true)
                    .replace("z-library.bz", "z-lib.sk", ignoreCase = true)
                    .replace("zlib.bz", "z-lib.sk", ignoreCase = true)
                break
            }
        }
        return result
    }

    /** Rewrites a stored domain to https://z-lib.sk when it is a known clone domain. */
    fun sanitizeOfficialDomain(domain: String): String {
        if (domain.isBlank()) return domain
        return if (CLONE_MARKERS.any { domain.contains(it, ignoreCase = true) }) {
            "https://z-lib.sk"
        } else {
            domain
        }
    }

    /** Migrates legacy sessions saved against z-library.bz onto the official host. */
    fun sanitizeSession(session: ZlibSession): ZlibSession {
        val public = sanitizeOfficialDomain(session.publicDomain)
        val personal = sanitizeOfficialDomain(session.personalDomain)
        return if (public == session.publicDomain && personal == session.personalDomain) {
            session
        } else {
            session.copy(publicDomain = public, personalDomain = personal)
        }
    }
}
