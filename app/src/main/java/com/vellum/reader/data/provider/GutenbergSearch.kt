package com.vellum.reader.data.provider

import com.vellum.reader.data.provider.zlib.ZlibConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class GutenbergHit(
    val id: Int,
    val title: String,
    val author: String,
    val epubUrl: String,
    val txtUrl: String,
)

/** Project Gutenberg free catalogue search (HTML, no API key). */
class GutenbergSearch(
    private val httpClient: OkHttpClient,
    private val timeoutMs: Long = 15000L,
) {
    suspend fun search(query: String): List<GutenbergHit> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val url = "https://www.gutenberg.org/ebooks/search/?query=${URLEncoder.encode(trimmed, "UTF-8")}"
        val body = runCatching {
            val request = Request.Builder()
                .url(url)
                .header(ZlibConstants.HEADER_USER_AGENT, ZlibConstants.USER_AGENT_MOBILE)
                .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
                .get()
                .build()
            val client = httpClient.newBuilder()
                .followRedirects(true)
                .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()
            }
        }.getOrNull() ?: return@withContext emptyList()
        val doc = Jsoup.parse(body)
        buildList {
            for (item in doc.select("li.booklink")) {
                val link = item.selectFirst("a.link") ?: continue
                val href = link.attr("href")
                val id = href.substringAfter("/ebooks/").substringBefore('?').substringBefore('/').toIntOrNull() ?: continue
                val title = item.selectFirst("span.title")?.text()?.trim().orEmpty().ifBlank { "Untitled" }
                val author = item.selectFirst("span.subtitle")?.text()?.trim().orEmpty()
                add(
                    GutenbergHit(
                        id = id,
                        title = title,
                        author = author,
                        epubUrl = "https://www.gutenberg.org/ebooks/$id.epub3.images",
                        txtUrl = "https://www.gutenberg.org/cache/epub/$id/pg$id.txt",
                    ),
                )
            }
        }
    }
}
