package com.vellum.reader.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.vellum.reader.data.local.entity.AuthorEntity
import com.vellum.reader.data.local.entity.BookAuthorCrossRef
import com.vellum.reader.data.local.entity.BookEditionEntity
import com.vellum.reader.data.local.entity.BookEntity
import com.vellum.reader.data.local.entity.ImportedFileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<BookEntity>>

    /** Only books the user actually owns, saved, liked, is reading, or shelved. */
    @Query(
        "SELECT DISTINCT b.* FROM books b " +
            "LEFT JOIN saved_books s ON s.bookId = b.id " +
            "LEFT JOIN likes l ON l.bookId = b.id " +
            "LEFT JOIN reading_progress p ON p.bookId = b.id " +
            "LEFT JOIN collection_books c ON c.bookId = b.id " +
            "WHERE b.locallyImported = 1 OR s.bookId IS NOT NULL OR l.bookId IS NOT NULL " +
            "OR p.bookId IS NOT NULL OR c.bookId IS NOT NULL " +
            "ORDER BY b.updatedAt DESC",
    )
    fun observeLibraryBooks(): Flow<List<BookEntity>>

    @Query(
        "SELECT COUNT(DISTINCT b.id) FROM books b " +
            "LEFT JOIN saved_books s ON s.bookId = b.id " +
            "LEFT JOIN likes l ON l.bookId = b.id " +
            "LEFT JOIN reading_progress p ON p.bookId = b.id " +
            "LEFT JOIN collection_books c ON c.bookId = b.id " +
            "WHERE b.locallyImported = 1 OR s.bookId IS NOT NULL OR l.bookId IS NOT NULL " +
            "OR p.bookId IS NOT NULL OR c.bookId IS NOT NULL",
    )
    fun observeLibraryCount(): Flow<Int>

    @Query("SELECT * FROM books WHERE locallyImported = 1 ORDER BY updatedAt DESC")
    fun observeImported(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun getById(id: String): BookEntity?

    @Query("SELECT * FROM books WHERE id = :id")
    fun observeById(id: String): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE source = :source AND sourceId = :sourceId LIMIT 1")
    suspend fun findBySource(source: String, sourceId: String): BookEntity?

    @Query("SELECT * FROM books WHERE title LIKE '%' || :query || '%' ORDER BY title LIMIT :limit OFFSET :offset")
    suspend fun searchLocal(query: String, limit: Int, offset: Int): List<BookEntity>

    @Query(
        "SELECT b.* FROM books b INNER JOIN collection_books cb ON b.id = cb.bookId " +
            "WHERE cb.collectionId = :collectionId ORDER BY cb.addedAt DESC",
    )
    fun observeBooksInCollection(collectionId: String): Flow<List<BookEntity>>

    // @Upsert updates in place; REPLACE would DELETE+INSERT and cascade-delete imported_files,
    // bookmarks, progress, likes and saved rows for the book.
    @Upsert
    suspend fun upsert(book: BookEntity)

    @Upsert
    suspend fun upsertAll(books: List<BookEntity>)

    @Query("SELECT * FROM books ORDER BY updatedAt DESC")
    suspend fun getAll(): List<BookEntity>

    @Delete
    suspend fun delete(book: BookEntity)

    @Query("SELECT COUNT(*) FROM books")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM books WHERE locallyImported = 1")
    fun observeImportedCount(): Flow<Int>
}

@Dao
interface AuthorDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(authors: List<AuthorEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCrossRefs(refs: List<BookAuthorCrossRef>)

    @Query("SELECT * FROM authors")
    suspend fun getAll(): List<AuthorEntity>

    @Query(
        "SELECT a.* FROM authors a INNER JOIN book_authors ba ON a.id = ba.authorId " +
            "WHERE ba.bookId = :bookId ORDER BY ba.position",
    )
    suspend fun getForBook(bookId: String): List<AuthorEntity>

    @Query(
        "SELECT a.* FROM authors a INNER JOIN book_authors ba ON a.id = ba.authorId " +
            "WHERE ba.bookId = :bookId ORDER BY ba.position",
    )
    fun observeForBook(bookId: String): Flow<List<AuthorEntity>>
}

@Dao
interface EditionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(editions: List<BookEditionEntity>)

    @Query("SELECT * FROM book_editions WHERE bookId = :bookId")
    suspend fun getForBook(bookId: String): List<BookEditionEntity>
}

@Dao
interface ImportedFileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(file: ImportedFileEntity)

    @Query("SELECT * FROM imported_files WHERE bookId = :bookId ORDER BY importedAt DESC LIMIT 1")
    suspend fun getForBook(bookId: String): ImportedFileEntity?

    @Query("SELECT * FROM imported_files WHERE bookId = :bookId ORDER BY importedAt DESC")
    suspend fun getAllForBook(bookId: String): List<ImportedFileEntity>

    @Query("SELECT * FROM imported_files ORDER BY importedAt DESC")
    fun observeAll(): Flow<List<ImportedFileEntity>>

    @Query("SELECT * FROM imported_files ORDER BY importedAt DESC")
    suspend fun getAll(): List<ImportedFileEntity>

    @Query("DELETE FROM imported_files WHERE id = :id")
    suspend fun deleteById(id: String)
}
