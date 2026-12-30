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
 * Z-Library EAPI provider. Every call originates on the device; nothing here touches Supabase
 * or any backend.
 *
 * Z-Library works without an account: search, book details and a small number of free daily
 * downloads are available anonymously. When a session exists it is sent on every request for
 * the user's higher quota; an expired session is cleared and the request retried anonymously.
 * Login itself is handled by ZlibAuthRepository; this class never calls /eapi/user/login.
 */
/** URL plus headers (e.g. anonymous challenge cookies) needed to fetch a download link. */
data class ZlibDownloadRequest(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

class ZlibProvider(
    private val store: ZlibSessionStore,
    private val transport: HttpTransport,
    private val prober: DomainProber,
    private val appUserIdProvider: suspend () -> String,
    private val anonymousQuota: ZlibAnonymousQuota? = null,
    private val web: ZlibWeb? = null,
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
    ): List<Book> {
        val webClient = web
        val session = loadSession()
        if (session == null && webClient != null) {
            val scraped = runCatching {
                webClient.search(ZlibConstants.WEB_DOMAIN_CANDIDATES, query, page, limit)
            }.getOrNull()
            if (scraped != null) return scraped
        }
        return try {
            withDomain { active, domain ->
                eapiSearch(active, domain, query, page, limit, languages, extensions, yearFrom, yearTo, order)
            }
        } catch (e: Exception) {
            if (webClient != null && (e is ZlibAuthException || e is ZlibProtocolException || e is ZlibNetworkException)) {
                runCatching {
                    webClient.search(ZlibConstants.WEB_DOMAIN_CANDIDATES, query, page, limit)
                }.getOrNull() ?: emptyList()
            } else {
                throw e
            }
        }
    }

    private suspend fun eapiSearch(
        session: ZlibSession?,
        domain: String,
        query: String,
        page: Int,
        limit: Int,
        languages: List<String>,
        extensions: List<String>,
        yearFrom: Int?,
        yearTo: Int?,
        order: String?,
    ): List<Book> {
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
        val url = domain.trimEnd('/') + ZlibConstants.PATH_SEARCH
        var activeSession = session
        var response = try {
            transport.postForm(url, form, authHeaders(activeSession), ZlibConstants.REQUEST_TIMEOUT_MS)
        } catch (e: Exception) {
            throw ZlibNetworkException("Z-Library search failed", e)
        }
        if (isAuthFailure(response.body)) {
            if (activeSession != null) {
                markExpired(activeSession)
                activeSession = null
                response = try {
                    transport.postForm(url, form, authHeaders(null), ZlibConstants.REQUEST_TIMEOUT_MS)
                } catch (e: Exception) {
                    throw ZlibNetworkException("Z-Library search failed", e)
                }
            }
            if (isAuthFailure(response.body)) throw ZlibAuthException()
        }
        if (response.isServerError) throw ZlibNetworkException("Z-Library server error ${response.code}")
        if (!response.isSuccessful) throw ZlibProtocolException("Z-Library search returned HTTP ${response.code}")
        activeSession?.let { touchValidated(it) }
        return parseBooks(response.body)
    }

    override suspend fun details(id: String, hash: String?): BookDetails {
        val webClient = web
        val session = loadSession()
        if (session == null && webClient != null) {
            webClient.details(ZlibConstants.WEB_DOMAIN_CANDIDATES, id, hash.orEmpty())?.let { return it }
        }
        return try {
            withDomain { active, domain ->
                val path = ZlibConstants.PATH_BOOK
                    .replace("{id}", id)
                    .replace("{hash}", hash.orEmpty())
                val body = getJson(active, domain, path)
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
        } catch (e: Exception) {
            if (webClient != null && (e is ZlibAuthException || e is ZlibProtocolException || e is ZlibNetworkException)) {
                return webClient.details(ZlibConstants.WEB_DOMAIN_CANDIDATES, id, hash.orEmpty()) ?: throw e
            }
            throw e
        }
    }

    override suspend fun quota(): Quota {
        val session = loadSession()
        if (session == null) return anonymousQuota?.quota() ?: Quota(limit = ZlibAnonymousQuota.LIMIT, used = 0)
        return withDomain { active, domain ->
            if (active == null) return@withDomain anonymousQuota?.quota() ?: Quota(limit = ZlibAnonymousQuota.LIMIT, used = 0)
            val body = try {
                getJson(active, domain, ZlibConstants.PATH_PROFILE)
            } catch (_: ZlibAuthException) {
                return@withDomain anonymousQuota?.quota() ?: Quota(limit = ZlibAnonymousQuota.LIMIT, used = 0)
            }
            val root = runCatching { JSONObject(body) }.getOrNull()
                ?: throw ZlibProtocolException("Malformed Z-Library profile response")
            val user = root.optJSONObject(ZlibConstants.RESPONSE_USER) ?: root
            val limit = user.optInt(ZlibConstants.RESPONSE_DOWNLOADS_LIMIT, 0)
            val used = user.optInt(ZlibConstants.RESPONSE_DOWNLOADS_TODAY, 0)
            val now = clock.nowMs()
            store.update(active.appUserId) {
                it.copy(
                    downloadsLimit = limit,
                    downloadsUsed = used,
                    lastQuotaRefreshAt = now,
                    lastValidatedAt = now,
                )
            }
            QuotaPolicy.fromProfile(limit, used)
        }
    }

    /**
     * Resolves a short-lived, IP-bound download link. Works with the user's session when
     * signed in, or anonymously against the free daily allowance. The caller must fetch it
     * immediately from this device; it is never cached, persisted, or sent to a backend.
     */
    override suspend fun downloadUrl(id: String, hash: String): String = downloadRequest(id, hash).url

    /**
     * Resolves a download URL plus any headers needed to fetch it. Signed-in users go through
     * the EAPI /file endpoint; anonymous users resolve the website's /dl link with the solved
     * challenge cookies attached.
     */
    suspend fun downloadRequest(id: String, hash: String): ZlibDownloadRequest {
        val quota = quota()
        if (!QuotaPolicy.canDownload(quota)) throw ZlibQuotaExceededException()

        val session = loadSession()
        if (session == null && web != null) {
            val target = web.downloadTarget(ZlibConstants.WEB_DOMAIN_CANDIDATES, hash)
                ?: throw ZlibProtocolException(
                    "Could not find a download link for this book. Sign in or use Read externally.",
                )
            return ZlibDownloadRequest(target.first, target.second)
        }
        return withDomain { active, domain ->
            // /file goes to the personal domain when known; accounts without one fall back to the
            // healthy public host. Anonymous requests always use the healthy public host.
            val fileHost = active?.personalDomain?.takeIf { it.isNotBlank() }
                ?: active?.publicDomain?.takeIf { it.isNotBlank() }
                ?: domain
            val path = ZlibConstants.PATH_BOOK_FILE
                .replace("{id}", id)
                .replace("{hash}", hash)
            val url = fileHost.trimEnd('/') + path
            val response = try {
                transport.get(url, authHeaders(active), ZlibConstants.REQUEST_TIMEOUT_MS)
            } catch (e: Exception) {
                throw ZlibNetworkException("Z-Library file request failed", e)
            }
            if (isAuthFailure(response.body) || response.code == 401 || response.code == 403) {
                active?.let { markExpired(it) }
                throw ZlibAuthException(
                    "Z-Library did not allow this free download. The free daily allowance may be used up — sign in for your personal quota.",
                )
            }
            if (!response.isSuccessful) throw ZlibProtocolException("Z-Library file endpoint returned HTTP ${response.code}")
            val link = parseDownloadLink(response.body)
                ?: throw ZlibProtocolException(
                    "Z-Library did not return a download link. Add your personal domain in Profile if downloads keep failing.",
                )
            active?.let { touchValidated(it) }
            ZlibDownloadRequest(link)
        }
    }

    /** In-app online-reader URL for anonymous "Read externally" (minted WebReader, no browser). */
    suspend fun anonymousReaderUrl(id: String, hash: String): String? =
        web?.readerUrl(ZlibConstants.WEB_DOMAIN_CANDIDATES, hash)

    override suspend fun coverUrl(book: Book): String? = book.coverUrl

    // ---- internals ----

    /**
     * Returns the stored session only when it is present and not expired. Legacy sessions saved
     * against the clone domain z-library.bz are migrated to the official z-lib.sk host.
     */
    private suspend fun loadSession(): ZlibSession? {
        val loaded = store.load(appUserIdProvider())?.takeIf { !it.isExpired } ?: return null
        val cleaned = ZlibDomains.sanitizeSession(loaded)
        if (cleaned != loaded) runCatching { store.save(cleaned) }
        return cleaned
    }

    private fun authHeaders(session: ZlibSession?): Map<String, String> {
        val base = mapOf(
            ZlibConstants.HEADER_USER_AGENT to ZlibConstants.USER_AGENT_MOBILE,
            "Accept" to "application/json",
        )
        if (session == null) return base
        return base + mapOf(
            ZlibConstants.HEADER_USER_ID to session.remixUserId,
            ZlibConstants.HEADER_USER_KEY to session.remixUserKey,
            "Cookie" to "${ZlibConstants.COOKIE_USER_ID}=${session.remixUserId}; " +
                "${ZlibConstants.COOKIE_USER_KEY}=${session.remixUserKey}",
        )
    }

    private fun isAuthFailure(body: String): Boolean =
        body.contains(ZlibConstants.AUTH_FAILURE_PLEASE_LOGIN) ||
            body.contains(ZlibConstants.AUTH_FAILURE_SUCCESS_ZERO) ||
            Regex("\"success\"\\s*:\\s*0").containsMatchIn(body)

    private suspend fun markExpired(session: ZlibSession) {
        store.update(session.appUserId) {
            it.copy(expiresAt = clock.nowMs(), downloadsLimit = 0, downloadsUsed = 0)
        }
    }

    private suspend fun touchValidated(session: ZlibSession) {
        store.update(session.appUserId) { it.copy(lastValidatedAt = clock.nowMs()) }
    }

    /**
     * Resolves a healthy public domain (session's host when signed in, probe otherwise) and
     * re-probes once on network/5xx failure.
     */
    private suspend fun <T> withDomain(block: suspend (ZlibSession?, String) -> T): T {
        val session = loadSession()
        val domain = session?.publicDomain?.takeIf { it.isNotBlank() } ?: prober.probePublicDomain()
            ?: throw ZlibNetworkException("Could not reach Z-Library. Check your connection and try again.")
        return try {
            block(session, domain)
        } catch (e: ZlibNetworkException) {
            val healthy = prober.probePublicDomain() ?: throw e
            session?.let { store.save(it.copy(publicDomain = healthy)) }
            block(session, healthy)
        }
    }

    private suspend fun getJson(session: ZlibSession?, domain: String, path: String): String {
        val url = domain.trimEnd('/') + path
        var active = session
        var response = requestJson(url, authHeaders(active))
        // Some mirrors reject the remix headers and only accept the session cookies.
        if (active != null && !response.isSuccessful && response.code in 400..403 && !isAuthFailure(response.body)) {
            val cookieOnly = mapOf(
                ZlibConstants.HEADER_USER_AGENT to ZlibConstants.USER_AGENT_MOBILE,
                "Accept" to "application/json",
                "Cookie" to "${ZlibConstants.COOKIE_USER_ID}=${active.remixUserId}; " +
                    "${ZlibConstants.COOKIE_USER_KEY}=${active.remixUserKey}",
            )
            response = requestJson(url, cookieOnly)
        }
        if (isAuthFailure(response.body)) {
            if (active != null) {
                markExpired(active)
                active = null
                response = requestJson(url, authHeaders(null))
            }
            if (isAuthFailure(response.body)) throw ZlibAuthException()
        }
        if (response.isServerError) throw ZlibNetworkException("Z-Library server error ${response.code}")
        if (!response.isSuccessful) throw ZlibProtocolException("Z-Library returned HTTP ${response.code}")
        active?.let { touchValidated(it) }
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
            rawJson = json.toString(),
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
