package com.vellum.reader.data.provider

import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability
import com.vellum.reader.domain.model.BookDetails
import org.json.JSONObject

/** Internet Archive Advanced Search + Metadata API connector (documented public API). */
class InternetArchiveProvider(
    private val http: ProviderHttpClient,
) : BookProvider {

    override val id: String = SOURCE_ID
    override val displayName: String = "Internet Archive"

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
        val lucene = "($query) AND mediatype:(texts)"
        val url = buildString {
            append("https://archive.org/advancedsearch.php?q=")
            append(encodeQuery(lucene))
            append("&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=year&fl[]=language&fl[]=downloads")
            append("&rows=").append(limit.coerceIn(1, 100))
            append("&page=").append(page.coerceAtLeast(1))
            append("&output=json")
            append("&sort[]=").append(if (order == "newest") "publicdate+desc" else "downloads+desc")
        }
        val body = http.getText(url) ?: return emptyList()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
        return buildList {
            for (index in 0 until docs.length()) {
                val doc = docs.optJSONObject(index) ?: continue
                add(mapBook(doc))
            }
        }
    }

    override suspend fun details(id: String, hash: String?): BookDetails {
        val body = http.getText("https://archive.org/metadata/$id")
            ?: throw IllegalStateException("Internet Archive did not respond.")
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: throw IllegalStateException("Malformed Internet Archive response.")
        val metadata = root.optJSONObject("metadata")
            ?: throw IllegalStateException("Internet Archive item not found.")
        val title = metadata.stringOrFirstArray("title") ?: "Untitled"
        val book = Book(
            id = Book.stableId(SOURCE_ID, id),
            source = SOURCE_ID,
            sourceId = id,
            title = title,
            authors = metadata.stringList("creator"),
            year = metadata.stringOrFirstArray("year")?.take(4)?.toIntOrNull()
                ?: metadata.stringOrFirstArray("date")?.take(4)?.toIntOrNull(),
            language = metadata.stringOrFirstArray("language"),
            formats = listOf("pdf", "epub"),
            coverUrl = "https://archive.org/services/img/$id",
            description = com.vellum.reader.core.util.HtmlText.clean(metadata.stringOrFirstArray("description")),
            sourceUrl = "https://archive.org/details/$id",
            readUrl = "https://archive.org/embed/$id",
            availability = BookAvailability(metadata = true, preview = true, borrow = true),
            license = "internet_archive",
        )
        return BookDetails(
            book = book,
            description = com.vellum.reader.core.util.HtmlText.clean(metadata.stringOrFirstArray("description")),
            publisher = metadata.stringOrFirstArray("publisher"),
            isbn = metadata.stringOrFirstArray("isbn"),
            subjects = metadata.stringList("subject"),
        )
    }

    private fun mapBook(doc: JSONObject): Book {
        val identifier = doc.optString("identifier")
        return Book(
            id = Book.stableId(SOURCE_ID, identifier),
            source = SOURCE_ID,
            sourceId = identifier,
            title = doc.stringOrFirstArray("title") ?: "Untitled",
            authors = doc.stringList("creator"),
            year = doc.stringOrFirstArray("year")?.take(4)?.toIntOrNull(),
            language = doc.stringOrFirstArray("language"),
            formats = listOf("pdf", "epub"),
            coverUrl = "https://archive.org/services/img/$identifier",
            sourceUrl = "https://archive.org/details/$identifier",
            readUrl = "https://archive.org/embed/$identifier",
            availability = BookAvailability(metadata = true, preview = true, borrow = true),
            license = "internet_archive",
        )
    }

    companion object {
        const val SOURCE_ID = "internet_archive"
    }
}
