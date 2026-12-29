package com.vellum.reader.data.provider.zlib

import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.provider.BookProvider
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability
import com.vellum.reader.domain.model.BookDetails
import com.vellum.reader.domain.model.Quota
import org.json.JSONArray
import org.json.JSONObject

/**
 * Z-Library EAPI provider. Every call originates on the device with the user's own
 * encrypted session; nothing here touches Supabase or any backend.
 *
 * Login is webview-only. This class never calls /eapi/user/login.
 */
class ZlibProvider(
    private val store: ZlibSessionStore,
    private val transport: HttpTransport,
    private val prober: DomainProber,
    private val appUserIdProvider: suspend () -> String,
    private val clock: TimeProvider = TimeProvider.Default,
) : BookProvider {

    override val id: String = ZlibConstants.SOURCE_ID
    override val displayName: String = "Z-Library"

    override suspend fun search(
        query: String,
        page: Int,
        limit: Int,
        languages: List<String>,
        extensions: List<String>,
        yearFrom: Int?,
        yearTo: Int?,
        order: String?,
    ): List<Book> = withPublicDomain { session ->
        val clampedLimit = limit.coerceIn(1, ZlibConstants.SEARCH_LIMIT_MAX)
        val form = buildList {
            add(ZlibConstants.FIELD_MESSAGE to query)
            add(ZlibConstants.FIELD_PAGE to page.toString())
            add(ZlibConstants.FIELD_LIMIT to clampedLimit.toString())
            yearFrom?.let { add(ZlibConstants.FIELD_YEAR_FROM to it.toString()) }
            yearTo?.let { add(ZlibConstants.FIELD_YEAR_TO to it.toString()) }
            order?.let { add(ZlibConstants.FIELD_ORDER to it) }
            languages.forEach { add(ZlibConstants.FIELD_LANGUAGES to it) }
            extensions.forEach { add(ZlibConstants.FIELD_EXTENSIONS to it) }
        }
        val url = session.publicDomain.trimEnd('/') + ZlibConstants.PATH_SEARCH
        val response = try {
            transport.postForm(url, form, authHeaders(session), ZlibConstants.REQUEST_TIMEOUT_MS)
        } catch (e: Exception) {
            throw ZlibNetworkException("Z-Library search failed", e)
        }
        if (response.isServerError) throw ZlibNetworkException("Z-Library server error ${response.code}")
        if (isAuthFailure(response.body)) {
            markExpired(session)
            throw ZlibAuthException()
        }
        if (!response.isSuccessful) throw ZlibProtocolException("Z-Library search returned HTTP ${response.code}")
        touchValidated(session)
        parseBooks(response.body)
    }

    override suspend fun details(id: String, hash: String?): BookDetails = withPublicDomain { session ->
        val path = ZlibConstants.PATH_BOOK
            .replace("{id}", id)
            .replace("{hash}", hash.orEmpty())
        val body = getJson(session, path)
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: throw ZlibProtocolException("Malformed Z-Library book response")
        val bookJson = root.optJSONObject("book") ?: root
        val book = mapBook(bookJson)
        BookDetails(
            book = book,
            description = bookJson.optString("description").takeIf { it.isNotBlank() },
            publisher = bookJson.optString("publisher").takeIf { it.isNotBlank() },
            isbn = bookJson.optString("isbn").takeIf { it.isNotBlank() },
            pages = bookJson.optString("pages").toIntOrNull(),
            subjects = parseStringArray(bookJson.optJSONArray("categories")),
        )
    }

    override suspend fun quota(): Quota = withPublicDomain { session ->
        val body = getJson(session, ZlibConstants.PATH_PROFILE)
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: throw ZlibProtocolException("Malformed Z-Library profile response")
        val user = root.optJSONObject(ZlibConstants.RESPONSE_USER) ?: root
        val limit = user.optInt(ZlibConstants.RESPONSE_DOWNLOADS_LIMIT, 0)
        val used = user.optInt(ZlibConstants.RESPONSE_DOWNLOADS_TODAY, 0)
        val now = clock.nowMs()
        store.update(session.appUserId) {
            it.copy(
                downloadsLimit = limit,
                downloadsUsed = used,
                lastQuotaRefreshAt = now,
                lastValidatedAt = now,
            )
        }
        QuotaPolicy.fromProfile(limit, used)
    }

    /**
     * Resolves a short-lived, IP-bound download link. The caller must fetch it immediately
     * from this device; it is never cached, persisted, or sent to a backend.
     */
    override suspend fun downloadUrl(id: String, hash: String): String {
        val quota = quota()
        if (!QuotaPolicy.canDownload(quota)) throw ZlibQuotaExceededException()

        val session = currentSession()
        if (session.isExpired) throw ZlibAuthException()
        // /file goes to the personal domain when known; accounts without one fall back to the
        // healthy public host (many accounts never receive a personal domain email).
        val fileHost = session.personalDomain.ifBlank { session.publicDomain }
        if (fileHost.isBlank()) {
            throw ZlibProtocolException("No Z-Library download host is configured.")
        }
        val path = ZlibConstants.PATH_BOOK_FILE
            .replace("{id}", id)
            .replace("{hash}", hash)
        val url = fileHost.trimEnd('/') + path
        val response = try {
            transport.get(url, authHeaders(session), ZlibConstants.REQUEST_TIMEOUT_MS)
        } catch (e: Exception) {
            throw ZlibNetworkException("Z-Library file request failed", e)
        }
        if (isAuthFailure(response.body)) {
            markExpired(session)
            throw ZlibAuthException()
        }
        if (!response.isSuccessful) throw ZlibProtocolException("Z-Library file endpoint returned HTTP ${response.code}")
        val link = parseDownloadLink(response.body)
            ?: throw ZlibProtocolException(
                "Z-Library did not return a download link. Add your personal domain in Profile if downloads keep failing.",
            )
        touchValidated(session)
        store.update(session.appUserId) { it.copy(downloadsUsed = it.downloadsUsed + 1) }
        return link
    }

    /**
     * Zero-quota online reader URL. No login is required: z-lib.sk's own reader works
     * anonymously, so the session is optional and reader.z-lib.sk is the final fallback.
     */
    override suspend fun readerUrl(sha256: String): String {
        val session = store.load(appUserIdProvider())
        if (session != null && !session.isExpired && session.readerDomain.isNotBlank()) {
            return session.readerDomain.trimEnd('/') + "/?source=" + sha256
        }
        val healthy = prober.probeReaderDomain()
        if (healthy != null) {
            if (session != null && !session.isExpired) {
                store.save(session.copy(readerDomain = healthy))
            }
            return healthy.trimEnd('/') + "/?source=" + sha256
        }
        return ZlibSiteUrls.readerUrl(sha256)
    }

    override suspend fun coverUrl(book: Book): String? = book.coverUrl

    // ---- internals ----

    private suspend fun currentSession(): ZlibSession =
        store.load(appUserIdProvider())
            ?: throw ZlibAuthException("No Z-Library session. Sign in first.")

    private fun authHeaders(session: ZlibSession): Map<String, String> = mapOf(
        ZlibConstants.HEADER_USER_ID to session.remixUserId,
        ZlibConstants.HEADER_USER_KEY to session.remixUserKey,
        ZlibConstants.HEADER_USER_AGENT to ZlibConstants.USER_AGENT_MOBILE,
        "Accept" to "application/json",
        "Cookie" to "${ZlibConstants.COOKIE_USER_ID}=${session.remixUserId}; " +
            "${ZlibConstants.COOKIE_USER_KEY}=${session.remixUserKey}",
    )

    private fun isAuthFailure(body: String): Boolean =
        body.contains(ZlibConstants.AUTH_FAILURE_PLEASE_LOGIN) ||
            body.contains(ZlibConstants.AUTH_FAILURE_SUCCESS_ZERO)

    private suspend fun markExpired(session: ZlibSession) {
        store.update(session.appUserId) {
            it.copy(expiresAt = clock.nowMs(), downloadsLimit = 0, downloadsUsed = 0)
        }
    }

    private suspend fun touchValidated(session: ZlibSession) {
        store.update(session.appUserId) { it.copy(lastValidatedAt = clock.nowMs()) }
    }

    /** Re-probes the public domain once on network/5xx failure, then retries the call. */
    private suspend fun <T> withPublicDomain(block: suspend (ZlibSession) -> T): T {
        val session = currentSession()
        if (session.isExpired) throw ZlibAuthException()
        return try {
            block(session)
        } catch (e: ZlibNetworkException) {
            val healthy = prober.probePublicDomain() ?: throw e
            val refreshed = session.copy(publicDomain = healthy)
            store.save(refreshed)
            block(refreshed)
        }
    }

    private suspend fun getJson(session: ZlibSession, path: String): String {
        val url = session.publicDomain.trimEnd('/') + path
        var response = requestJson(url, authHeaders(session))
        // Some mirrors reject the remix headers and only accept the session cookies.
        if (!response.isSuccessful && response.code in 400..403 && !isAuthFailure(response.body)) {
            val cookieOnly = mapOf(
                ZlibConstants.HEADER_USER_AGENT to ZlibConstants.USER_AGENT_MOBILE,
                "Accept" to "application/json",
                "Cookie" to "${ZlibConstants.COOKIE_USER_ID}=${session.remixUserId}; " +
                    "${ZlibConstants.COOKIE_USER_KEY}=${session.remixUserKey}",
            )
            response = requestJson(url, cookieOnly)
        }
        if (response.isServerError) throw ZlibNetworkException("Z-Library server error ${response.code}")
        if (isAuthFailure(response.body)) {
            markExpired(session)
            throw ZlibAuthException()
        }
        if (!response.isSuccessful) throw ZlibProtocolException("Z-Library returned HTTP ${response.code}")
        touchValidated(session)
        return response.body
    }

    private suspend fun requestJson(url: String, headers: Map<String, String>): HttpResponse = try {
        transport.get(url, headers, ZlibConstants.REQUEST_TIMEOUT_MS)
    } catch (e: Exception) {
        throw ZlibNetworkException("Z-Library request failed", e)
    }

    private fun parseBooks(body: String): List<Book> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray(ZlibConstants.RESPONSE_BOOKS) ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(mapBook(item))
            }
        }
    }

    private fun mapBook(json: JSONObject): Book {
        val bookId = json.optString("id")
        val hash = json.optString("hash")
        val extension = json.optString("extension")
        val sourceId = "$bookId:$hash"
        return Book(
            id = Book.stableId(ZlibConstants.SOURCE_ID, sourceId),
            source = ZlibConstants.SOURCE_ID,
            sourceId = sourceId,
            title = json.optString("title"),
            authors = splitAuthors(json.optString("author")),
            year = json.optString("year").toIntOrNull(),
            language = json.optString("language").takeIf { it.isNotBlank() },
            formats = if (extension.isBlank()) emptyList() else listOf(extension.lowercase()),
            size = json.optString("filesizeString").takeIf { it.isNotBlank() },
            md5 = json.optString("md5").takeIf { it.isNotBlank() },
            sha256 = json.optString("sha256").takeIf { it.isNotBlank() },
            coverUrl = json.optString("cover").takeIf { it.isNotBlank() },
            description = json.optString("description").takeIf { it.isNotBlank() },
            availability = BookAvailability(
                metadata = true,
                preview = true,
                borrow = false,
                download = true,
            ),
            license = ZlibConstants.LICENSE,
        )
    }

    private fun splitAuthors(raw: String): List<String> =
        raw.split(',', ';', '&', '/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    private fun parseStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val value = array.optString(index)
                if (value.isNotBlank()) add(value)
            }
        }
    }

    private fun parseDownloadLink(body: String): String? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val direct = root.optString(ZlibConstants.RESPONSE_DOWNLOAD_LINK)
        if (direct.isNotBlank()) return direct
        val file = root.optJSONObject(ZlibConstants.RESPONSE_FILE)
        val nested = file?.optString(ZlibConstants.RESPONSE_DOWNLOAD_LINK).orEmpty()
        return nested.takeIf { it.isNotBlank() }
    }
}
