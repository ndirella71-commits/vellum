package com.vellum.reader.data.provider

import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.AuthorDao
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.SearchHistoryDao
import com.vellum.reader.data.local.entity.SearchHistoryEntity
import com.vellum.reader.data.vault.VellumVault
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.SearchHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class SearchOutcome(
    val books: List<Book>,
    val failedProviders: List<String> = emptyList(),
)

/** Aggregates every registered provider, caches results locally, never loads a whole catalogue. */
interface BookSearchRepository {
    suspend fun search(
        query: String,
        providerIds: List<String> = emptyList(),
        page: Int = 1,
        limit: Int = 25,
    ): List<Book>

    suspend fun searchOutcome(
        query: String,
        providerIds: List<String> = emptyList(),
        page: Int = 1,
        limit: Int = 25,
    ): SearchOutcome

    suspend fun searchLocal(query: String, limit: Int = 25, offset: Int = 0): List<Book>

    suspend fun recordSearch(query: String)

    /** Caches provider results locally; Z-Library screens call this after EAPI search. */
    suspend fun cache(books: List<Book>)

    suspend fun clearSearchHistory()

    fun observeSearchHistory(limit: Int = 20): Flow<List<SearchHistoryEntry>>
}

class DefaultBookSearchRepository(
    private val registry: ProviderRegistry,
    private val bookDao: BookDao,
    private val authorDao: AuthorDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val vault: VellumVault? = null,
    private val clock: TimeProvider = TimeProvider.Default,
) : BookSearchRepository {

    override suspend fun search(
        query: String,
        providerIds: List<String>,
        page: Int,
        limit: Int,
    ): List<Book> = searchOutcome(query, providerIds, page, limit).books

    override suspend fun searchOutcome(
        query: String,
        providerIds: List<String>,
        page: Int,
        limit: Int,
    ): SearchOutcome {
        val providers = if (providerIds.isEmpty()) {
            registry.all()
        } else {
            providerIds.mapNotNull(registry::get)
        }
        val results = mutableListOf<Book>()
        val failed = mutableListOf<String>()
        for (provider in providers) {
            val outcome = runCatching { provider.search(query = query, page = page, limit = limit) }
            outcome.onSuccess { books ->
                results += books
                cache(books)
            }.onFailure {
                failed += provider.displayName
            }
        }
        return SearchOutcome(books = results, failedProviders = failed)
    }

    override suspend fun searchLocal(query: String, limit: Int, offset: Int): List<Book> =
        bookDao.searchLocal(query, limit, offset).map { entity ->
            entity.toDomain(authorDao.getForBook(entity.id).map { it.name })
        }

    override suspend fun recordSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            searchHistoryDao.insert(SearchHistoryEntity(query = trimmed, searchedAt = clock.nowMs()))
        }
    }

    override suspend fun clearSearchHistory() {
        searchHistoryDao.clear()
    }

    override fun observeSearchHistory(limit: Int): Flow<List<SearchHistoryEntry>> =
        searchHistoryDao.observeRecent(limit).map { rows ->
            rows.map { SearchHistoryEntry(id = it.id, query = it.query, searchedAt = it.searchedAt) }
        }

    override suspend fun cache(books: List<Book>) {
        if (books.isEmpty()) return
        val now = clock.nowMs()
        // Preserve local flags (locallyImported/readUrl/createdAt) when a search result refreshes
        // a book the user already downloaded or opened.
        val entities = books.map { book ->
            val entity = book.toEntity(now)
            val existing = bookDao.getById(book.id)
            if (existing == null) {
                entity
            } else {
                entity.copy(
                    locallyImported = existing.locallyImported || entity.locallyImported,
                    readUrl = entity.readUrl ?: existing.readUrl,
                    sourceUrl = entity.sourceUrl ?: existing.sourceUrl,
                    createdAt = existing.createdAt,
                    updatedAt = now,
                )
            }
        }
        bookDao.upsertAll(entities)
        authorDao.upsertAll(books.flatMap { it.toAuthorEntities() })
        authorDao.upsertCrossRefs(books.flatMap { it.toAuthorRefs() })
        vault?.let { store -> books.forEach { book -> store.saveRawPayload(book) } }
    }
}
