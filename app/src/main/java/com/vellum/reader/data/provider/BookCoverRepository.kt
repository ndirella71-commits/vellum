package com.vellum.reader.data.provider

import com.vellum.reader.domain.model.Book

/** Resolves a cover URL; Coil handles disk/memory caching at the UI layer. */
interface BookCoverRepository {
    suspend fun coverUrl(book: Book): String?
}

class DefaultBookCoverRepository(
    private val registry: ProviderRegistry,
) : BookCoverRepository {
    override suspend fun coverUrl(book: Book): String? {
        if (!book.coverUrl.isNullOrBlank()) return book.coverUrl
        val provider = registry.get(book.source) ?: return null
        return runCatching { provider.coverUrl(book) }.getOrNull()
    }
}
