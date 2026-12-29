package com.vellum.reader.data.repository

import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.AuthorDao
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.CollectionDao
import com.vellum.reader.data.local.dao.HistoryDao
import com.vellum.reader.data.local.dao.LikeDao
import com.vellum.reader.data.local.dao.ProgressDao
import com.vellum.reader.data.local.dao.SavedBookDao
import com.vellum.reader.data.local.entity.CollectionBookCrossRef
import com.vellum.reader.data.local.entity.CollectionEntity
import com.vellum.reader.data.local.entity.LikeEntity
import com.vellum.reader.data.local.entity.ReadingHistoryEntity
import com.vellum.reader.data.local.entity.ReadingProgressEntity
import com.vellum.reader.data.local.entity.SavedBookEntity
import com.vellum.reader.data.provider.toDomain
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.Collection
import com.vellum.reader.domain.model.ReadingHistoryEntry
import com.vellum.reader.domain.model.ReadingProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

interface LibraryRepository {
    fun observeBooks(): Flow<List<Book>>
    fun observeImportedBooks(): Flow<List<Book>>
    fun observeProgress(bookId: String): Flow<ReadingProgress?>
    fun observeAllProgress(): Flow<List<ReadingProgress>>
    suspend fun saveProgress(progress: ReadingProgress)
    suspend fun recordOpen(bookId: String)
    fun observeRecentHistory(limit: Int = 20): Flow<List<ReadingHistoryEntry>>
    suspend fun setLiked(bookId: String, liked: Boolean)
    fun observeLikedIds(): Flow<Set<String>>
    suspend fun setSaved(bookId: String, saved: Boolean)
    fun observeSavedIds(): Flow<Set<String>>
    fun observeCollections(): Flow<List<Collection>>
    suspend fun createCollection(name: String, description: String? = null): Collection
    suspend fun addToCollection(collectionId: String, bookId: String)
    suspend fun removeFromCollection(collectionId: String, bookId: String)
    fun observeCollectionBookIds(collectionId: String): Flow<List<String>>
    fun observeBookCount(): Flow<Int>
    fun observeTotalReadingSeconds(): Flow<Long>
}

class DefaultLibraryRepository(
    private val bookDao: BookDao,
    private val authorDao: AuthorDao,
    private val progressDao: ProgressDao,
    private val historyDao: HistoryDao,
    private val likeDao: LikeDao,
    private val savedBookDao: SavedBookDao,
    private val collectionDao: CollectionDao,
    private val clock: TimeProvider = TimeProvider.Default,
) : LibraryRepository {

    override fun observeBooks(): Flow<List<Book>> =
        bookDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeImportedBooks(): Flow<List<Book>> =
        bookDao.observeImported().map { entities ->
            entities.map { entity -> entity.toDomain(authorDao.getForBook(entity.id).map { it.name }) }
        }

    override fun observeProgress(bookId: String): Flow<ReadingProgress?> =
        progressDao.observe(bookId).map { it?.toDomain() }

    override fun observeAllProgress(): Flow<List<ReadingProgress>> =
        progressDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveProgress(progress: ReadingProgress) {
        progressDao.upsert(
            ReadingProgressEntity(
                bookId = progress.bookId,
                currentPage = progress.currentPage,
                totalPages = progress.totalPages,
                percent = progress.percent,
                position = progress.position,
                updatedAt = progress.updatedAt,
            ),
        )
    }

    override suspend fun recordOpen(bookId: String) {
        historyDao.insert(ReadingHistoryEntity(bookId = bookId, openedAt = clock.nowMs()))
    }

    override fun observeRecentHistory(limit: Int): Flow<List<ReadingHistoryEntry>> =
        historyDao.observeRecent(limit).map { rows ->
            rows.map {
                ReadingHistoryEntry(
                    id = it.id,
                    bookId = it.bookId,
                    openedAt = it.openedAt,
                    durationSeconds = it.durationSeconds,
                )
            }
        }

    override suspend fun setLiked(bookId: String, liked: Boolean) {
        if (liked) likeDao.like(LikeEntity(bookId = bookId, likedAt = clock.nowMs())) else likeDao.unlike(bookId)
    }

    override fun observeLikedIds(): Flow<Set<String>> =
        likeDao.observeLikedBookIds().map { it.toSet() }

    override suspend fun setSaved(bookId: String, saved: Boolean) {
        if (saved) savedBookDao.save(SavedBookEntity(bookId = bookId, savedAt = clock.nowMs())) else savedBookDao.unsave(bookId)
    }

    override fun observeSavedIds(): Flow<Set<String>> =
        savedBookDao.observeSavedBookIds().map { it.toSet() }

    override fun observeCollections(): Flow<List<Collection>> =
        collectionDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun createCollection(name: String, description: String?): Collection {
        val now = clock.nowMs()
        val entity = CollectionEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            description = description,
            createdAt = now,
            updatedAt = now,
        )
        collectionDao.upsert(entity)
        return entity.toDomain()
    }

    override suspend fun addToCollection(collectionId: String, bookId: String) {
        collectionDao.addBook(
            CollectionBookCrossRef(collectionId = collectionId, bookId = bookId, addedAt = clock.nowMs()),
        )
    }

    override suspend fun removeFromCollection(collectionId: String, bookId: String) {
        collectionDao.removeBook(collectionId, bookId)
    }

    override fun observeCollectionBookIds(collectionId: String): Flow<List<String>> =
        collectionDao.observeBookIds(collectionId)

    override fun observeBookCount(): Flow<Int> = bookDao.observeCount()

    override fun observeTotalReadingSeconds(): Flow<Long> = historyDao.observeTotalSeconds()

    private fun ReadingProgressEntity.toDomain(): ReadingProgress = ReadingProgress(
        bookId = bookId,
        currentPage = currentPage,
        totalPages = totalPages,
        percent = percent,
        position = position,
        updatedAt = updatedAt,
    )

    private fun CollectionEntity.toDomain(): Collection = Collection(
        id = id,
        name = name,
        description = description,
        coverUrl = coverUrl,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}
