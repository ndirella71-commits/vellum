package com.vellum.reader.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.vellum.reader.data.local.entity.BookmarkEntity
import com.vellum.reader.data.local.entity.CollectionBookCrossRef
import com.vellum.reader.data.local.entity.CollectionEntity
import com.vellum.reader.data.local.entity.LikeEntity
import com.vellum.reader.data.local.entity.ReadingHistoryEntity
import com.vellum.reader.data.local.entity.ReadingProgressEntity
import com.vellum.reader.data.local.entity.SavedBookEntity
import com.vellum.reader.data.local.entity.SavedSummaryEntity
import com.vellum.reader.data.local.entity.SummaryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: ReadingProgressEntity)

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId")
    suspend fun get(bookId: String): ReadingProgressEntity?

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId")
    fun observe(bookId: String): Flow<ReadingProgressEntity?>

    @Query("SELECT * FROM reading_progress ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ReadingProgressEntity>>

    @Query("SELECT * FROM reading_progress ORDER BY updatedAt DESC")
    suspend fun getAll(): List<ReadingProgressEntity>

    @Query("DELETE FROM reading_progress WHERE bookId = :bookId")
    suspend fun delete(bookId: String)
}

@Dao
interface HistoryDao {
    @Insert
    suspend fun insert(entry: ReadingHistoryEntity): Long

    @Query("SELECT * FROM reading_history ORDER BY openedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<ReadingHistoryEntity>>

    @Query("SELECT * FROM reading_history ORDER BY openedAt DESC")
    suspend fun getAll(): List<ReadingHistoryEntity>

    @Query("SELECT * FROM reading_history ORDER BY openedAt DESC")
    fun observeAll(): Flow<List<ReadingHistoryEntity>>

    @Query("SELECT COALESCE(SUM(durationSeconds), 0) FROM reading_history")
    fun observeTotalSeconds(): Flow<Long>
}

@Dao
interface LikeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun like(like: LikeEntity)

    @Query("DELETE FROM likes WHERE bookId = :bookId")
    suspend fun unlike(bookId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM likes WHERE bookId = :bookId)")
    fun observeIsLiked(bookId: String): Flow<Boolean>

    @Query("SELECT bookId FROM likes")
    fun observeLikedBookIds(): Flow<List<String>>

    @Query("SELECT * FROM likes")
    suspend fun getAll(): List<LikeEntity>
}

@Dao
interface SavedBookDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(saved: SavedBookEntity)

    @Query("DELETE FROM saved_books WHERE bookId = :bookId")
    suspend fun unsave(bookId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM saved_books WHERE bookId = :bookId)")
    fun observeIsSaved(bookId: String): Flow<Boolean>

    @Query("SELECT bookId FROM saved_books")
    fun observeSavedBookIds(): Flow<List<String>>

    @Query("SELECT * FROM saved_books")
    suspend fun getAll(): List<SavedBookEntity>
}

@Dao
interface BookmarkDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity): Long

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY pageIndex ASC")
    fun observeForBook(bookId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY bookId, pageIndex")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY bookId, pageIndex")
    suspend fun getAll(): List<BookmarkEntity>

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId AND pageIndex = :pageIndex")
    suspend fun deleteAtPage(bookId: String, pageIndex: Int)
}

@Dao
interface CollectionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(collection: CollectionEntity)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM collections ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections")
    suspend fun getAll(): List<CollectionEntity>

    @Query("SELECT * FROM collection_books")
    suspend fun getAllBooks(): List<CollectionBookCrossRef>

    @Query("SELECT * FROM collection_books")
    fun observeAllBooks(): Flow<List<CollectionBookCrossRef>>

    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun get(id: String): CollectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBook(ref: CollectionBookCrossRef)

    @Query("DELETE FROM collection_books WHERE collectionId = :collectionId AND bookId = :bookId")
    suspend fun removeBook(collectionId: String, bookId: String)

    @Query("SELECT bookId FROM collection_books WHERE collectionId = :collectionId")
    fun observeBookIds(collectionId: String): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM collection_books WHERE collectionId = :collectionId")
    fun observeBookCount(collectionId: String): Flow<Int>

    @Query("SELECT collectionId, COUNT(*) AS count FROM collection_books GROUP BY collectionId")
    fun observeCounts(): Flow<List<CollectionCount>>
}

data class CollectionCount(
    val collectionId: String,
    val count: Int,
)

@Dao
interface SummaryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(summary: SavedSummaryEntity)

    @Query("DELETE FROM saved_summaries WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM saved_summaries ORDER BY savedAt DESC")
    fun observeAll(): Flow<List<SavedSummaryEntity>>

    @Query("SELECT * FROM saved_summaries")
    suspend fun getAllSaved(): List<SavedSummaryEntity>

    @Query("SELECT * FROM saved_summaries WHERE id = :id")
    suspend fun get(id: String): SavedSummaryEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM saved_summaries WHERE id = :id)")
    fun observeIsSaved(id: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLibrary(summaries: List<SummaryEntity>)

    @Query("SELECT * FROM summaries ORDER BY orderIndex ASC")
    fun observeLibrary(): Flow<List<SummaryEntity>>

    @Query("SELECT * FROM summaries WHERE id = :id")
    suspend fun getLibrarySummary(id: String): SummaryEntity?

    @Query("SELECT COUNT(*) FROM summaries")
    suspend fun libraryCount(): Int
}
