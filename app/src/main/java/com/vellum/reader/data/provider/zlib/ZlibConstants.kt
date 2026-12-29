package com.vellum.reader.data.provider.zlib

/**
 * Static Z-Library EAPI contract. Nothing here is per-user: no token, cookie value,
 * email, or account id may ever be added to this object.
 */
object ZlibConstants {
    const val SOURCE_ID = "zlib"
    const val LICENSE = "shadow"

    // EAPI endpoint paths.
    const val PATH_DOMAINS = "/eapi/info/domains"
    const val PATH_LOGIN = "/eapi/user/login" // documented for completeness; NEVER called by the app
    const val PATH_SEARCH = "/eapi/book/search"
    const val PATH_PROFILE = "/eapi/user/profile"
    const val PATH_BOOK = "/eapi/book/{id}/{hash}"
    const val PATH_BOOK_FILE = "/eapi/book/{id}/{hash}/file"
    const val PATH_BOOK_SIMILAR = "/eapi/book/{id}/{hash}/similar"
    const val PATH_BOOK_FORMATS = "/eapi/book/{id}/{hash}/formats"
    const val PATH_SAVED = "/eapi/user/book/saved"
    const val PATH_DOWNLOADED = "/eapi/user/book/downloaded"
    const val PATH_LANGUAGES = "/eapi/info/languages"
    const val PATH_EXTENSIONS = "/eapi/info/extensions"

    // Seed candidates for the runtime probe. Never treat these as live hosts.
    val PUBLIC_DOMAIN_CANDIDATES: List<String> = listOf(
        "https://z-lib.sk",
        "https://z-library.bz",
        "https://z-library.ec",
        "https://z-lib.help",
        "https://z-lib.gs",
        "https://z-lib.fm",
    )
    val READER_DOMAIN_CANDIDATES: List<String> = listOf(
        "https://reader.z-lib.sk",
        "https://reader.z-library.ec",
        "https://reader.z-lib.gs",
    )

    // Header names.
    const val HEADER_USER_ID = "remix-userid"
    const val HEADER_USER_KEY = "remix-userkey"
    const val HEADER_USER_AGENT = "User-Agent"

    // Cookie names used to detect webview login completion.
    const val COOKIE_USER_ID = "remix_userid"
    const val COOKIE_USER_KEY = "remix_userkey"

    // Search form field names.
    const val FIELD_MESSAGE = "message"
    const val FIELD_PAGE = "page"
    const val FIELD_LIMIT = "limit"
    const val FIELD_YEAR_FROM = "yearFrom"
    const val FIELD_YEAR_TO = "yearTo"
    const val FIELD_ORDER = "order"
    const val FIELD_LANGUAGES = "languages[]"
    const val FIELD_EXTENSIONS = "extensions[]"
    const val FIELD_CONTENT_TYPE = "content_type"
    const val CONTENT_TYPE_ARTICLE = "article"

    // Response field names.
    const val RESPONSE_BOOKS = "books"
    const val RESPONSE_USER = "user"
    const val RESPONSE_DOWNLOADS_LIMIT = "downloads_limit"
    const val RESPONSE_DOWNLOADS_TODAY = "downloads_today"
    const val RESPONSE_DOWNLOAD_LINK = "downloadLink"
    const val RESPONSE_FILE = "file"

    // Auth failure markers.
    const val AUTH_FAILURE_PLEASE_LOGIN = "Please login"
    const val AUTH_FAILURE_SUCCESS_ZERO = "success:0"

    // Static user agents — Z-Library rejects an empty UA.
    const val USER_AGENT_MOBILE =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    const val USER_AGENT_DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    // Timeouts and defaults.
    const val PROBE_TIMEOUT_MS = 8000L
    const val REQUEST_TIMEOUT_MS = 20000L
    const val SEARCH_LIMIT_DEFAULT = 25
    const val SEARCH_LIMIT_MAX = 100

    // Webview login entry. The homepage opens a modal that WebView cannot render reliably,
    // so the direct login page is loaded first and the other hosts are fallbacks.
    const val LOGIN_ENTRY_URL = "https://z-lib.sk/login"
    val LOGIN_ENTRY_CANDIDATES: List<String> = listOf(
        "https://z-lib.sk/login",
        "https://z-library.bz/login",
        "https://z-library.ec/login",
        "https://z-lib.gs/login",
        "https://z-lib.fm/login",
    )

    const val QUOTA_EXHAUSTED_MESSAGE = "Daily Z-Library download limit reached. Resets at 00:00 UTC."
}
