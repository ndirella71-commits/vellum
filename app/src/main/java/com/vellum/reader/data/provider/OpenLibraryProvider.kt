package com.vellum.reader.data.provider

import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability
import com.vellum.reader.domain.model.BookDetails
import org.json.JSONObject

/** Open Library Search + Works API connector (documented public API). */
class OpenLibraryProvider(
    private val http: ProviderHttpClient,
) : BookProvider {

    override val id: String = SOURCE_ID
    override val displayName: String = "Open Library"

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
        val url = buildString {
            append("https://openlibrary.org/search.json?q=")
            append(encodeQuery(query))
            append("&page=").append(page.coerceAtLeast(1))
            append("&limit=").append(limit.coerceIn(1, 100))
            append("&fields=key,title,author_name,first_publish_year,language,cover_i,ia,ebook_access,public_scan_b,has_fulltext,subject")
            if (languages.isNotEmpty()) append("&language=").append(encodeQuery(languages.first()))
            if (order == "newest") append("&sort=new")
        }
        val body = http.getText(url) ?: return emptyList()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val docs = root.optJSONArray("docs") ?: return emptyList()
        return buildList {
            for (index in 0 until docs.length()) {
                val doc = docs.optJSONObject(index) ?: continue
                add(mapBook(doc))
            }
        }
    }

    override suspend fun details(id: String, hash: String?): BookDetails {
        val workId = id.removePrefix("/works/")
        val workKey = "/works/$workId"
        val body = http.getText("https://openlibrary.org$workKey.json")
            ?: throw IllegalStateException("Open Library did not respond.")
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: throw IllegalStateException("Malformed Open Library response.")
        val title = root.optString("title").ifBlank { "Untitled" }
        val description = com.vellum.reader.core.util.HtmlText.clean(
            when (val raw = root.opt("description")) {
                is String -> raw
                is JSONObject -> raw.optString("value")
                else -> null
            },
        )
        val subjects = root.stringList("subjects")
        val coverId = root.optJSONArray("covers")?.let { covers ->
            if (covers.length() > 0) covers.optInt(0, 0) else 0
        } ?: 0
        val book = Book(
            id = Book.stableId(SOURCE_ID, workId),
            source = SOURCE_ID,
            sourceId = workId,
            title = title,
            authors = root.stringList("authors").ifEmpty {
                root.optJSONArray("author_name")?.let { array ->
                    buildList {
                        for (index in 0 until array.length()) {
                            val name = array.optString(index)
                            if (name.isNotBlank()) add(name)
                        }
                    }
                }.orEmpty()
            },
            coverUrl = if (coverId > 0) "https://covers.openlibrary.org/b/id/$coverId-L.jpg" else null,
            description = description,
            sourceUrl = "https://openlibrary.org$workKey",
            availability = BookAvailability(metadata = true, preview = true),
            license = "open_library",
        )
        return BookDetails(
            book = book,
            description = description,
            subjects = subjects,
        )
    }

    private fun mapBook(doc: JSONObject): Book {
        val key = doc.optString("key")
        val workId = key.removePrefix("/works/")
        val coverId = doc.optInt("cover_i", 0)
        val ebookAccess = doc.optString("ebook_access")
        val publicScan = doc.optBoolean("public_scan_b", false)
        val hasFulltext = doc.optBoolean("has_fulltext", false)
        val ia = doc.stringList("ia").firstOrNull()
        return Book(
            id = Book.stableId(SOURCE_ID, workId),
            source = SOURCE_ID,
            sourceId = workId,
            title = doc.optString("title").ifBlank { "Untitled" },
            authors = doc.stringList("author_name"),
            year = doc.optInt("first_publish_year", 0).takeIf { it > 0 },
            language = doc.stringList("language").firstOrNull(),
            formats = listOf("epub"),
            coverUrl = if (coverId > 0) "https://covers.openlibrary.org/b/id/$coverId-M.jpg" else null,
            sourceUrl = "https://openlibrary.org/works/$workId",
            readUrl = ia?.let { "https://archive.org/embed/$it" },
            availability = BookAvailability(
                metadata = true,
                preview = hasFulltext || ebookAccess == "public" || ebookAccess == "borrowable",
                borrow = ebookAccess == "borrowable",
                download = ebookAccess == "public" || publicScan,
            ),
            license = "open_library",
        )
    }

    companion object {
        const val SOURCE_ID = "open_library"
    }
}
