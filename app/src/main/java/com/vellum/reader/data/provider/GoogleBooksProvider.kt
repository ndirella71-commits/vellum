package com.vellum.reader.data.provider

import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability
import com.vellum.reader.domain.model.BookDetails
import org.json.JSONObject

/** Google Books Volumes API connector (documented public API). */
class GoogleBooksProvider(
    private val http: ProviderHttpClient,
) : BookProvider {

    override val id: String = SOURCE_ID
    override val displayName: String = "Google Books"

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
        val startIndex = ((page - 1).coerceAtLeast(0)) * limit
        val language = languages.firstOrNull()
        val url = buildString {
            append("https://www.googleapis.com/books/v1/volumes?q=")
            append(encodeQuery(query))
            append("&startIndex=").append(startIndex)
            append("&maxResults=").append(limit.coerceIn(1, 40))
            if (!language.isNullOrBlank()) append("&langRestrict=").append(encodeQuery(language))
            if (order == "newest") append("&orderBy=newest")
        }
        val body = http.getText(url) ?: return emptyList()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val items = root.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val volume = item.optJSONObject("volumeInfo") ?: continue
                add(mapBook(item.optString("id"), volume))
            }
        }
    }

    override suspend fun details(id: String, hash: String?): BookDetails {
        val body = http.getText("https://www.googleapis.com/books/v1/volumes/$id")
            ?: throw IllegalStateException("Google Books did not respond.")
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: throw IllegalStateException("Malformed Google Books response.")
        val volume = root.optJSONObject("volumeInfo")
            ?: throw IllegalStateException("Google Books volume not found.")
        val book = mapBook(root.optString("id").ifBlank { id }, volume)
        return BookDetails(
            book = book,
            description = com.vellum.reader.core.util.HtmlText.clean(volume.optString("description")),
            publisher = volume.optString("publisher").takeIf { it.isNotBlank() },
            isbn = volume.optJSONArray("industryIdentifiers")?.let { identifiers ->
                buildList {
                    for (index in 0 until identifiers.length()) {
                        val identifier = identifiers.optJSONObject(index) ?: continue
                        val value = identifier.optString("identifier")
                        if (value.isNotBlank()) add(value)
                    }
                }.firstOrNull()
            },
            pages = volume.optInt("pageCount", 0).takeIf { it > 0 },
            subjects = volume.stringList("categories"),
        )
    }

    private fun mapBook(volumeId: String, volume: JSONObject): Book {
        val imageLinks = volume.optJSONObject("imageLinks")
        val thumbnail = imageLinks?.optString("thumbnail")
            ?.replace("http://", "https://")
            ?.takeIf { it.isNotBlank() }
        val previewLink = volume.optString("previewLink").takeIf { it.isNotBlank() }
        val infoLink = volume.optString("infoLink").takeIf { it.isNotBlank() }
        val year = volume.optString("publishedDate").take(4).toIntOrNull()
        return Book(
            id = Book.stableId(SOURCE_ID, volumeId),
            source = SOURCE_ID,
            sourceId = volumeId,
            title = volume.optString("title").ifBlank { "Untitled" },
            authors = volume.stringList("authors"),
            year = year,
            language = volume.optString("language").takeIf { it.isNotBlank() },
            formats = listOf("epub"),
            coverUrl = thumbnail,
            description = com.vellum.reader.core.util.HtmlText.clean(volume.optString("description")),
            sourceUrl = infoLink ?: previewLink,
            readUrl = previewLink,
            availability = BookAvailability(
                metadata = true,
                preview = previewLink != null,
                borrow = false,
                download = false,
            ),
            license = "google_books",
        )
    }

    companion object {
        const val SOURCE_ID = "google_books"
    }
}
