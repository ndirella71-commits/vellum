package com.vellum.reader.domain.model

/** Unified book record across every provider and local imports. */
data class Book(
    val id: String,
    val source: String,
    val sourceId: String,
    val title: String,
    val authors: List<String> = emptyList(),
    val year: Int? = null,
    val language: String? = null,
    val formats: List<String> = emptyList(),
    val size: String? = null,
    val md5: String? = null,
    val sha256: String? = null,
    val coverUrl: String? = null,
    val description: String? = null,
    val sourceUrl: String? = null,
    val readUrl: String? = null,
    val availability: BookAvailability = BookAvailability(),
    val license: String = "unknown",
    /** Raw provider payload (JSON) when known, mirrored into the Vellum folder for refetching. */
    val rawJson: String? = null,
) {
    companion object {
        fun stableId(source: String, sourceId: String): String = "$source:$sourceId"
    }
}

/** What the app can actually do with a record right now. */
data class BookAvailability(
    val metadata: Boolean = false,
    val preview: Boolean = false,
    val borrow: Boolean = false,
    val download: Boolean = false,
    val locallyImported: Boolean = false,
)

data class BookEdition(
    val id: String,
    val bookId: String,
    val format: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val isbn: String? = null,
    val language: String? = null,
    val size: String? = null,
)

data class BookDetails(
    val book: Book,
    val description: String? = null,
    val publisher: String? = null,
    val isbn: String? = null,
    val pages: Int? = null,
    val subjects: List<String> = emptyList(),
    val editions: List<BookEdition> = emptyList(),
)
