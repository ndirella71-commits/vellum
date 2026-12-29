package com.vellum.reader.data.provider

import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.AuthorDao
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.EditionDao
import com.vellum.reader.data.vault.VellumVault
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface BookMetadataRepository {
    suspend fun details(providerId: String, id: String, hash: String? = null): BookDetails?
    suspend fun getBook(bookId: String): Book?
    fun observeBook(bookId: String): Flow<Book?>
}

class DefaultBookMetadataRepository(
    private val registry: ProviderRegistry,
    private val bookDao: BookDao,
    private val authorDao: AuthorDao,
    private val editionDao: EditionDao,
    private val vault: VellumVault? = null,
    private val clock: TimeProvider = TimeProvider.Default,
) : BookMetadataRepository {

    override suspend fun details(providerId: String, id: String, hash: String?): BookDetails? {
        val provider = registry.get(providerId) ?: return null
        val details = runCatching { provider.details(id, hash) }.getOrNull() ?: return null
        val now = clock.nowMs()
        val (bookEntity, authors, editions) = details.toEntities(now)
        // Never clear locallyImported/readUrl when refreshing provider metadata.
        val existing = bookDao.getById(bookEntity.id)
        val merged = if (existing == null) {
            bookEntity
        } else {
            bookEntity.copy(
                locallyImported = existing.locallyImported || bookEntity.locallyImported,
                readUrl = bookEntity.readUrl ?: existing.readUrl,
                sourceUrl = bookEntity.sourceUrl ?: existing.sourceUrl,
                createdAt = existing.createdAt,
                updatedAt = now,
            )
        }
        bookDao.upsert(merged)
        authorDao.upsertAll(authors)
        authorDao.upsertCrossRefs(details.book.toAuthorRefs())
        editionDao.upsertAll(editions)
        vault?.saveRawPayload(details.book)
        return details
    }

    override suspend fun getBook(bookId: String): Book? {
        val entity = bookDao.getById(bookId) ?: return null
        return entity.toDomain(authorDao.getForBook(bookId).map { it.name })
    }

    override fun observeBook(bookId: String): Flow<Book?> =
        bookDao.observeById(bookId).map { entity ->
            entity?.toDomain(authorDao.getForBook(bookId).map { it.name })
        }
}
