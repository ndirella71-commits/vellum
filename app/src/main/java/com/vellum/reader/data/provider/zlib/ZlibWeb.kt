package com.vellum.reader.data.provider.zlib

import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability
import com.vellum.reader.domain.model.BookDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Anonymous (no-login) Z-Library web access. The EAPI refuses anonymous search/downloads, but
 * the public website works without an account: its search and book pages are server-rendered
 * HTML. This client solves the site's lightweight browser checks natively (the z-lib.help
 * SHA-1 proof-of-work and the legacy jhash challenge) with cookies kept in memory, then
 * scrapes search results, book details, the "Read Online" reader link and the download link.
 * Any clone-domain link is rewritten to the official z-lib.sk host before use.
 *
 * No WebView, no embedded browser: plain OkHttp + Jsoup, exactly like the catalogue providers.
 */
class ZlibWeb(
    private val httpClient: OkHttpClient,
    private val timeoutMs: Long = 15000L,
) {
    private val mutex = Mutex()
    private val cookies = mutableMapOf<String, MutableMap<String, String>>()
    private var workingDomain: String? = null
    private val readerCache = mutableMapOf<String, String>()

    suspend fun search(domains: List<String>, query: String, page: Int, limit: Int): List<Book>? =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
            val path = "/s/$encoded?page=${page.coerceAtLeast(1)}"
            val html = fetchFromAnyDomain(domains, path)?.body ?: return@withContext null
            val books = parseSearch(html)
            if (books.isEmpty() && !html.contains("z-bookcard") && !html.contains("nothing found", ignoreCase = true) &&
                !html.contains("No results", ignoreCase = true) && !html.contains("no books", ignoreCase = true)
            ) {
                return@withContext null
            }
            books.take(limit.coerceAtLeast(1))
        }

    suspend fun details(domains: List<String>, id: String, hash: String): BookDetails? =
        withContext(Dispatchers.IO) {
            val html = fetchFromAnyDomain(domains, "/book/$hash")?.body ?: return@withContext null
            parseDetails(html, id, hash)
        }

    suspend fun readerUrl(domains: List<String>, hash: String): String? = withContext(Dispatchers.IO) {
        readerCache[hash]?.let { return@withContext it }
        val html = fetchFromAnyDomain(domains, "/book/$hash")?.body ?: return@withContext null
        val url = Jsoup.parse(html).selectFirst("a.reader-link")?.attr("href")
            ?.takeIf { it.startsWith("http") }
            ?.let { ZlibDomains.sanitizeOfficialUrl(it) }
        if (url != null) readerCache[hash] = url
        url
    }

    /** Returns the /dl URL and the Cookie header needed to request it anonymously. */
    suspend fun downloadTarget(domains: List<String>, hash: String): Pair<String, Map<String, String>>? =
        withContext(Dispatchers.IO) {
            val page = fetchFromAnyDomain(domains, "/book/$hash") ?: return@withContext null
            val dlPath = Jsoup.parse(page.body).selectFirst("a.dlButton")?.attr("href")
                ?.takeIf { it.isNotBlank() } ?: return@withContext null
            val base = ZlibDomains.sanitizeOfficialDomain(workingDomain ?: page.domain)
            val rawUrl = if (dlPath.startsWith("http")) dlPath else base.trimEnd('/') + "/" + dlPath.trimStart('/')
            val url = ZlibDomains.sanitizeOfficialUrl(rawUrl)
            val host = hostOf(url)
            val cookie = cookieHeader(host).takeIf { it.isNotBlank() }
            val headers = buildMap {
                put(ZlibConstants.HEADER_USER_AGENT, ZlibConstants.USER_AGENT_MOBILE)
                put("Accept", "*/*")
                if (cookie != null) put("Cookie", cookie)
            }
            url to headers
        }

    // ---- HTTP with native challenge solving ----

    private data class Fetched(val domain: String, val body: String, val contentType: String, val code: Int)

    private suspend fun fetchFromAnyDomain(domains: List<String>, path: String): Fetched? = mutex.withLock {
        val ordered = buildList {
            workingDomain?.let { add(it) }
            domains.forEach { if (it !in this) add(it) }
        }
        for (candidate in ordered) {
            val domain = candidate.trimEnd('/')
            val response = runCatching { getWithChallenges(domain + path) }.getOrNull() ?: continue
            if (response.code !in 200..299) continue
            val body = response.body
            if (isChallengeHtml(body) || body.contains("Suspected Phishing", ignoreCase = true) ||
                body.contains("Checking your browser", ignoreCase = true)
            ) {
                continue
            }
            if (body.isBlank()) continue
            workingDomain = domain
            return@withLock Fetched(domain, body, response.contentType, response.code)
        }
        null
    }

    private data class RawResponse(val code: Int, val body: String, val contentType: String)

    private fun getWithChallenges(url: String): RawResponse {
        var currentUrl = url
        var challengesSolved = 0
        var redirects = 0
        while (true) {
            val response = requestFollowingRedirects(currentUrl) ?: return RawResponse(0, "", "")
            val body = response.body
            if (challengesSolved < 3) {
                when {
                    isPowChallenge(body) -> {
                        solvePow(body, hostOf(currentUrl))
                        challengesSolved++
                        continue
                    }
                    isJhashChallenge(body) -> {
                        solveJhash(hostOf(currentUrl))
                        challengesSolved++
                        continue
                    }
                }
            }
            return response
        }
    }

    private fun requestFollowingRedirects(startUrl: String): RawResponse? {
        var url = startUrl
        var hops = 0
        while (hops < 6) {
            val host = hostOf(url)
            val builder = Request.Builder()
                .url(url)
                .header(ZlibConstants.HEADER_USER_AGENT, ZlibConstants.USER_AGENT_MOBILE)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
            val cookie = cookieHeader(host)
            if (cookie.isNotBlank()) builder.header("Cookie", cookie)
            val client = httpClient.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .build()
            val response = runCatching { client.newCall(builder.build()).execute() }.getOrNull() ?: return null
            response.use { resp ->
                absorbCookies(host, resp.headers.values("Set-Cookie"))
                val code = resp.code
                val location = resp.header("Location")
                if (code in 300..399 && !location.isNullOrBlank()) {
                    val next = resp.request.url.resolve(location)?.toString() ?: return null
                    url = next
                    hops++
                    return@use
                }
                val body = resp.body?.string().orEmpty()
                return RawResponse(code, body, resp.header("Content-Type").orEmpty())
            }
        }
        return null
    }

    private fun hostOf(url: String): String =
        url.substringAfter("://").substringBefore('/').substringBefore('?').lowercase()

    private fun cookieHeader(host: String): String =
        cookies[host]?.entries?.joinToString("; ") { "${it.key}=${it.value}" } ?: ""

    private fun absorbCookies(host: String, setCookies: List<String>) {
        if (setCookies.isEmpty()) return
        val jar = cookies.getOrPut(host) { mutableMapOf() }
        setCookies.forEach { raw ->
            val first = raw.substringBefore(';').trim()
            val index = first.indexOf('=')
            if (index > 0) {
                jar[first.substring(0, index).trim()] = first.substring(index + 1).trim()
            }
        }
    }

    private fun isChallengeHtml(body: String): Boolean =
        isPowChallenge(body) || isJhashChallenge(body)

    private fun isPowChallenge(body: String): Boolean =
        body.contains("a0_0x2a54") && body.contains("Checking your browser", ignoreCase = true)

    private fun isJhashChallenge(body: String): Boolean =
        body.contains("get_jhash") && body.contains("__js_p_")

    /** z-lib.help: SHA1(token + i) must have bytes[n1] == 0xB0 and bytes[n1+1] == 0x0B. */
    private fun solvePow(body: String, host: String) {
        val match = Regex("a0_0x2a54=\\[([^\\]]+)]").find(body) ?: return
        val arr = match.groupValues[1].split(',').map { it.trim().trim('\'') }
        if (arr.isEmpty()) return
        val shift = 0x178 % arr.size
        val rotated = arr.drop(shift) + arr.take(shift)
        val token = rotated.getOrNull(2) ?: return
        val n1 = token.firstOrNull()?.digitToIntOrNull(16) ?: return
        if (n1 + 1 >= 20) return
        val digest = MessageDigest.getInstance("SHA-1")
        var i = 0
        while (i < 5_000_000) {
            val hash = digest.digest((token + i).toByteArray(Charsets.UTF_8))
            if ((hash[n1].toInt() and 0xFF) == 0xB0 && (hash[n1 + 1].toInt() and 0xFF) == 0x0B) break
            i++
        }
        val jar = cookies.getOrPut(host) { mutableMapOf() }
        jar["c_token"] = token + i
        jar["c_time"] = "0.5"
    }

    /** Legacy jhash challenge: compute get_jhash(code) and set __jhash_ / __jua_ cookies. */
    private fun solveJhash(host: String) {
        val jar = cookies.getOrPut(host) { mutableMapOf() }
        val jsCookie = jar["__js_p_"] ?: return
        val code = jsCookie.substringBefore(',').toIntOrNull() ?: return
        var x = 123456789
        var k = 0
        var i = 0
        while (i < 1677696) {
            x = ((x + code) xor (x + (x % 3) + (x % 17) + code) xor i) % 16776960
            if (x % 117 == 0) k = (k + 1) % 1111
            i++
        }
        jar["__jhash_"] = k.toString()
        jar["__jua_"] = fixedEncodeUriComponent(ZlibConstants.USER_AGENT_MOBILE)
    }

    private fun fixedEncodeUriComponent(value: String): String =
        URLEncoder.encode(value, "UTF-8")
            .replace("+", "%20")
            .replace("%7E", "~")
            .replace("*", "%2A")

    // ---- HTML parsing ----

    private fun parseSearch(html: String): List<Book> {
        val doc = Jsoup.parse(html)
        return buildList {
            for (card in doc.select("z-bookcard")) {
                parseCard(card)?.let { add(it) }
            }
        }
    }

    private fun parseCard(card: Element): Book? {
        val id = card.attr("id").trim()
        val href = card.attr("href").trim()
        val hash = href.substringAfter("/book/", "").substringBefore('/').substringBefore('?')
        if (id.isBlank() || hash.isBlank()) return null
        val title = card.selectFirst("div[slot=title]")?.text()?.trim().orEmpty().ifBlank { "Untitled" }
        val author = card.selectFirst("div[slot=author]")?.text()?.trim().orEmpty()
        val extension = card.attr("extension").trim().lowercase()
        val language = card.attr("language").trim()
        val year = card.attr("year").trim().toIntOrNull()
        val size = card.attr("filesize").trim()
        val publisher = card.attr("publisher").trim()
        val isbn = card.attr("isbn").trim()
        val cover = card.selectFirst("img")?.let { img ->
            img.attr("data-src").ifBlank { img.attr("src") }.takeIf { it.startsWith("http") }
        }
        val downloadPath = card.attr("download").trim()
        val sourceId = "$id:$hash"
        val raw = JSONObject()
            .put("id", id)
            .put("hash", hash)
            .put("title", title)
            .put("author", author)
            .put("year", year ?: JSONObject.NULL)
            .put("language", language)
            .put("extension", extension)
            .put("filesizeString", size)
            .put("publisher", publisher)
            .put("isbn", isbn)
            .put("__anonHref", "/book/$hash")
            .put("__anonDownload", downloadPath)
        return Book(
            id = Book.stableId(ZlibConstants.SOURCE_ID, sourceId),
            source = ZlibConstants.SOURCE_ID,
            sourceId = sourceId,
            title = title,
            authors = splitAuthors(author),
            year = year,
            language = language.takeIf { it.isNotBlank() },
            formats = if (extension.isBlank()) emptyList() else listOf(extension),
            size = size.takeIf { it.isNotBlank() },
            coverUrl = cover,
            description = null,
            availability = BookAvailability(
                metadata = true,
                preview = true,
                borrow = false,
                download = true,
            ),
            license = ZlibConstants.LICENSE,
            rawJson = raw.toString(),
        )
    }

    private fun parseDetails(html: String, id: String, hash: String): BookDetails? {
        val doc = Jsoup.parse(html)
        val title = doc.selectFirst("h1.book-title")?.text()?.trim()
            ?: doc.selectFirst("z-cover")?.attr("title")?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: return null
        val authors = doc.select("i.authors a").map { it.text().trim() }.filter { it.isNotBlank() }
            .ifEmpty {
                doc.selectFirst("z-cover")?.attr("author")?.let { splitAuthors(it) } ?: emptyList()
            }
        val description = doc.selectFirst("#bookDescriptionBox")?.text()?.trim()?.takeIf { it.isNotBlank() }
        val publisher = doc.selectFirst(".property_publisher .property_value")?.text()?.trim()
        val isbn = doc.selectFirst(".property_isbn .property_value")?.text()?.trim()
            ?: doc.selectFirst("meta[name=description]")?.attr("content")
                ?.let { Regex("ISBN: ([0-9Xx-]+)").find(it)?.groupValues?.getOrNull(1) }
        val pages = doc.selectFirst(".property_pages .property_value")?.text()?.trim()?.toIntOrNull()
        val year = doc.selectFirst(".property_year .property_value")?.text()?.trim()?.toIntOrNull()
        val language = doc.selectFirst(".property_language .property_value")?.text()?.trim()
        val cover = doc.selectFirst("z-cover img")?.let { img ->
            img.attr("src").ifBlank { img.attr("data-src") }.takeIf { it.startsWith("http") }
        } ?: doc.selectFirst("meta[property=og:image]")?.attr("content")?.takeIf { it.startsWith("http") }
        val readerUrl = doc.selectFirst("a.reader-link")?.attr("href")?.trim()?.takeIf { it.startsWith("http") }
            ?.let { ZlibDomains.sanitizeOfficialUrl(it) }
        val dlButton = doc.selectFirst("a.dlButton")
        val downloadPath = dlButton?.attr("href")?.trim().orEmpty()
        val extension = dlButton?.selectFirst(".book-property__extension")?.text()?.trim()?.lowercase().orEmpty()
        val size = dlButton?.text()?.substringAfter(",", "")?.trim().orEmpty().takeIf { it.isNotBlank() }
        val sourceId = "$id:$hash"
        val raw = JSONObject()
            .put("id", id)
            .put("hash", hash)
            .put("title", title)
            .put("author", authors.joinToString(", "))
            .put("year", year ?: JSONObject.NULL)
            .put("language", language ?: JSONObject.NULL)
            .put("extension", extension)
            .put("filesizeString", size ?: JSONObject.NULL)
            .put("publisher", publisher ?: JSONObject.NULL)
            .put("isbn", isbn ?: JSONObject.NULL)
            .put("cover", cover ?: JSONObject.NULL)
            .put("description", description ?: JSONObject.NULL)
            .put("__anonHref", "/book/$hash")
            .put("__anonDownload", downloadPath)
            .put("__anonReader", readerUrl ?: JSONObject.NULL)
        val book = Book(
            id = Book.stableId(ZlibConstants.SOURCE_ID, sourceId),
            source = ZlibConstants.SOURCE_ID,
            sourceId = sourceId,
            title = title,
            authors = authors,
            year = year,
            language = language?.takeIf { it.isNotBlank() },
            formats = if (extension.isBlank()) emptyList() else listOf(extension),
            size = size,
            coverUrl = cover,
            description = description,
            availability = BookAvailability(
                metadata = true,
                preview = true,
                borrow = false,
                download = true,
            ),
            license = ZlibConstants.LICENSE,
            rawJson = raw.toString(),
        )
        return BookDetails(
            book = book,
            description = description,
            publisher = publisher,
            isbn = isbn,
            pages = pages,
            subjects = emptyList(),
        )
    }

    private fun splitAuthors(raw: String): List<String> =
        raw.split(',', ';', '&', '/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}
