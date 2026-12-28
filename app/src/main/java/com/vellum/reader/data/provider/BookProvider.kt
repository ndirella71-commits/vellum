package com.vellum.reader.data.provider

import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookDetails
import com.vellum.reader.domain.model.Quota

/**
 * Provider-independent catalogue contract. Every connector (Google Books, Open Library,
 * Internet Archive, public-domain catalogues, Z-Library, future authorised sources)
 * implements this and nothing above it knows which one answered.
 */
interface BookProvider {
    val id: String
    val displayName: String

    suspend fun search(
        query: String,
        page: Int = 1,
        limit: Int = 25,
        languages: List<String> = emptyList(),
        extensions: List<String> = emptyList(),
        yearFrom: Int? = null,
        yearTo: Int? = null,
        order: String? = null,
    ): List<Book>

    suspend fun details(id: String, hash: String? = null): BookDetails

    suspend fun quota(): Quota? = null

    suspend fun downloadUrl(id: String, hash: String): String? = null

    suspend fun readerUrl(sha256: String): String? = null

    suspend fun coverUrl(book: Book): String? = null
}
