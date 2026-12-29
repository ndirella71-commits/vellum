package com.vellum.reader.data.provider.zlib

import java.net.URLEncoder

/**
 * z-lib.sk web endpoints used by the in-app wrapper. The site's own reader works without
 * login, so these URLs are the default reading path for Z-Library books.
 */
object ZlibSiteUrls {
    const val SITE_BASE = "https://z-lib.sk"
    const val READER_BASE = "https://reader.z-lib.sk"

    fun homeUrl(): String = "$SITE_BASE/"

    fun searchUrl(query: String): String =
        "$SITE_BASE/s/" + URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")

    fun bookPageUrl(id: String, hash: String): String = "$SITE_BASE/book/$id/$hash"

    fun readerUrl(sha256: String): String = "$READER_BASE/?source=$sha256"
}
