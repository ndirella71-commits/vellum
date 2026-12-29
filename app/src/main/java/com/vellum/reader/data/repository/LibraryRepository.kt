package com.vellum.reader.data.repository

import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.AuthorDao
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.BookmarkDao
import com.vellum.reader.data.local.dao.CollectionDao
import com.vellum.reader.data.local.dao.HistoryDao
import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.data.local.dao.LikeDao
import com.vellum.reader.data.local.dao.ProgressDao
import com.vellum.reader.data.local.dao.SavedBookDao
import com.vellum.reader.data.local.entity.BookmarkEntity
import com.vellum.reader.data.local.entity.CollectionBookCrossRef
import com.vellum.reader.data.local.entity.CollectionEntity
import com.vellum.reader.data.local.entity.LikeEntity
import com.vellum.reader.data.local.entity.ReadingHistoryEntity
import com.vellum.reader.data.local.entity.ReadingProgressEntity
import com.vellum.reader.data.local.entity.SavedBookEntity
import com.vellum.reader.data.provider.toDomain
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.Bookmark
import com.vellum.reader.domain.model.Collection
import com.vellum.reader.domain.model.ImportedFile
import com.vellum.reader.domain.model.ReaderFormat
import com.vellum.reader.domain.model.ReadingHistoryEntry
import com.vellum.reader.domain.model.ReadingProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID

interface LibraryRepository {
    fun observeBooks(): Flow<List<Book>>
    fun observeLibraryBooks(): Flow<List<Book>>
    fun observeImportedBooks(): Flow<List<Book>>
    fun observeBook(bookId: String): Flow<Book?>
    suspend fun getBook(bookId: String): Book?
    suspend fun getImportedFile(bookId: String): ImportedFile?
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
    fun observeCollectionCounts(): Flow<Map<String, Int>>
    fun observeBooksInCollection(collectionId: String): Flow<List<Book>>
    suspend fun createCollection(name: String, description: String? = null): Collection
    suspend fun deleteCollection(id: String)
    suspend fun addToCollection(collectionId: String, bookId: String)
    suspend fun removeFromCollection(collectionId: String, bookId: String)
    fun observeCollectionBookIds(collectionId: String): Flow<List<String>>
    fun observeBookCount(): Flow<Int>
    fun observeTotalReadingSeconds(): Flow<Long>
    suspend fun deleteBook(bookId: String)
    suspend fun clearProgress(bookId: String)
    fun observeBookmarks(bookId: String): Flow<List<Bookmark>>
    suspend fun addBookmark(bookId: String, pageIndex: Int, label: String)
    suspend fun removeBookmark(id: Long)
    suspend fun removeBookmarkAtPage(bookId: String, pageIndex: Int)
}

class DefaultLibraryRepository(
    private val bookDao: BookDao,
    private val authorDao: AuthorDao,
    private val progressDao: ProgressDao,
    private val historyDao: HistoryDao,
    private val likeDao: LikeDao,
    private val savedBookDao: SavedBookDao,
    private val collectionDao: CollectionDao,
    private val importedFileDao: ImportedFileDao,
    private val bookmarkDao: BookmarkDao,
    private val clock: TimeProvider = TimeProvider.Default,
) : LibraryRepository {

    override fun observeBooks(): Flow<List<Book>> =
        bookDao.observeAll().map { entities ->
            entities.map { entity -> entity.toDomain(authorDao.getForBook(entity.id).map { it.name }) }
        }

    override fun observeLibraryBooks(): Flow<List<Book>> =
        bookDao.observeLibraryBooks().map { entities ->
            entities.map { entity -> entity.toDomain(authorDao.getForBook(entity.id).map { it.name }) }
        }

    override fun observeImportedBooks(): Flow<List<Book>> =
        bookDao.observeImported().map { entities ->
            entities.map { entity -> entity.toDomain(authorDao.getForBook(entity.id).map { it.name }) }
        }

    override fun observeBook(bookId: String): Flow<Book?> =
        bookDao.observeById(bookId).map { entity ->
            entity?.toDomain(authorDao.getForBook(bookId).map { it.name })
        }

    override suspend fun getBook(bookId: String): Book? {
        val entity = bookDao.getById(bookId) ?: return null
        return entity.toDomain(authorDao.getForBook(bookId).map { it.name })
    }

    override suspend fun getImportedFile(bookId: String): ImportedFile? =
        importedFileDao.getForBook(bookId)?.let { entity ->
            ImportedFile(
                id = entity.id,
                bookId = entity.bookId,
                sourceUri = entity.sourceUri,
                localPath = entity.localPath,
                originalName = entity.originalName,
                mimeType = entity.mimeType,
                format = runCatching { ReaderFormat.valueOf(entity.format) }.getOrDefault(ReaderFormat.UNKNOWN),
                sizeBytes = entity.sizeBytes,
                sha256 = entity.sha256,
                importedAt = entity.importedAt,
            )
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

    override fun observeCollectionCounts(): Flow<Map<String, Int>> =
        collectionDao.observeCounts().map { rows -> rows.associate { it.collectionId to it.count } }

    override fun observeBooksInCollection(collectionId: String): Flow<List<Book>> =
        bookDao.observeBooksInCollection(collectionId).map { entities ->
            entities.map { entity -> entity.toDomain(authorDao.getForBook(entity.id).map { it.name }) }
        }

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

    override suspend fun deleteCollection(id: String) = collectionDao.delete(id)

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

    override fun observeBookCount(): Flow<Int> = bookDao.observeLibraryCount()

    override fun observeTotalReadingSeconds(): Flow<Long> = historyDao.observeTotalSeconds()

    override suspend fun deleteBook(bookId: String) {
        importedFileDao.getAllForBook(bookId).forEach { file ->
            runCatching { File(file.localPath).delete() }
        }
        bookDao.getById(bookId)?.let { bookDao.delete(it) }
    }

    override suspend fun clearProgress(bookId: String) {
        progressDao.delete(bookId)
    }

    override fun observeBookmarks(bookId: String): Flow<List<Bookmark>> =
        bookmarkDao.observeForBook(bookId).map { rows ->
            rows.map {
                Bookmark(
                    id = it.id,
                    bookId = it.bookId,
                    pageIndex = it.pageIndex,
                    label = it.label,
                    createdAt = it.createdAt,
                )
            }
        }

    override suspend fun addBookmark(bookId: String, pageIndex: Int, label: String) {
        bookmarkDao.upsert(
            BookmarkEntity(
                bookId = bookId,
                pageIndex = pageIndex,
                label = label,
                createdAt = clock.nowMs(),
            ),
        )
    }

    override suspend fun removeBookmark(id: Long) = bookmarkDao.delete(id)

    override suspend fun removeBookmarkAtPage(bookId: String, pageIndex: Int) =
        bookmarkDao.deleteAtPage(bookId, pageIndex)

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
