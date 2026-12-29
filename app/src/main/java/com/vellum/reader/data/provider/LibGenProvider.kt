package com.vellum.reader.data.provider

import com.vellum.reader.data.provider.zlib.ZlibConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LibGenHit(
    val md5: String,
    val title: String,
    val author: String,
    val year: Int?,
    val language: String?,
    val extension: String,
    val size: String?,
    val downloadUrl: String,
)

/** LibGen (Library Genesis) search over its free HTML index. No account, no payment. */
class LibGenProvider(
    private val httpClient: OkHttpClient,
    private val timeoutMs: Long = 15000L,
) {
    private val domains = listOf(
        "https://libgen.li",
        "https://libgen.is",
        "https://libgen.rs",
        "https://libgen.st",
    )

    suspend fun search(query: String, isbn: String? = null): List<LibGenHit> = withContext(Dispatchers.IO) {
        val terms = listOfNotNull(
            query.trim().takeIf { it.isNotBlank() },
            isbn?.trim()?.takeIf { it.isNotBlank() },
        )
        if (terms.isEmpty()) return@withContext emptyList()
        for (domain in domains) {
            for (term in terms) {
                val url = "$domain/index.php?req=${URLEncoder.encode(term, "UTF-8")}"
                val body = fetch(url) ?: continue
                val hits = parse(body, domain)
                if (hits.isNotEmpty()) return@withContext hits
            }
        }
        emptyList()
    }

    private fun fetch(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header(ZlibConstants.HEADER_USER_AGENT, ZlibConstants.USER_AGENT_MOBILE)
            .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
            .get()
            .build()
        val client = httpClient.newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string()
        }
    }.getOrNull()

    private fun parse(html: String, domain: String): List<LibGenHit> {
        val doc = Jsoup.parse(html)
        val table = doc.select("table").firstOrNull { table ->
            val text = table.text()
            text.contains("Author(s)") && text.contains("Mirrors")
        } ?: return emptyList()
        val hits = mutableListOf<LibGenHit>()
        val rows = table.select("tr")
        for (row in rows) {
            val cells = row.select("td")
            if (cells.size < 9) continue
            val ext = cells[7].text().trim().lowercase()
            if (ext !in SUPPORTED_EXTENSIONS) continue
            val title = parseTitle(cells[0]) ?: continue
            val author = cells[1].text().trim()
            val year = Regex("\\d{4}").find(cells[3].text())?.value?.toIntOrNull()
            val language = cells[4].text().trim().takeIf { it.isNotBlank() }
            val size = cells[6].text().trim().takeIf { it.isNotBlank() }
            val mirrors = cells[8]
            val link = mirrors.select("a[href*=/get.php?md5=]").firstOrNull()?.attr("href")
                ?: mirrors.select("a[href*=/ads.php?md5=]").firstOrNull()?.attr("href")
                ?: mirrors.select("a[href*=/book/]").firstOrNull()?.attr("href")
                ?: continue
            val md5 = when {
                link.contains("md5=") -> link.substringAfter("md5=").substringBefore('&').substringBefore('?')
                link.contains("/book/") -> link.substringAfter("/book/").substringBefore('?')
                else -> continue
            }
            if (md5.isBlank()) continue
            val downloadUrl = if (link.startsWith("/get.php")) {
                domain.trimEnd('/') + link
            } else if (link.startsWith("http")) {
                link
            } else {
                domain.trimEnd('/') + "/get.php?md5=$md5"
            }
            hits += LibGenHit(
                md5 = md5,
                title = title,
                author = author,
                year = year,
                language = language,
                extension = ext,
                size = size,
                downloadUrl = downloadUrl,
            )
        }
        return hits
    }

    private fun parseTitle(cell: Element): String? {
        val edition = cell.selectFirst("a[href*=edition.php]")
        val text = edition?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: cell.selectFirst("b")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: cell.text().trim().takeIf { it.isNotBlank() }
            ?: return null
        return text.take(200)
    }

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf("epub", "pdf", "txt", "cbz", "mobi", "azw3", "djvu", "fb2")
    }
}
