package com.vellum.reader.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "books",
    indices = [Index("source"), Index("title"), Index("source", "sourceId")],
)
data class BookEntity(
    @PrimaryKey val id: String,
    val source: String,
    val sourceId: String,
    val title: String,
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
    val metadataAvailable: Boolean = true,
    val previewAvailable: Boolean = false,
    val borrowAvailable: Boolean = false,
    val downloadAvailable: Boolean = false,
    val locallyImported: Boolean = false,
    val license: String = "unknown",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Entity(tableName = "authors")
data class AuthorEntity(
    @PrimaryKey val id: String,
    val name: String,
    val bio: String? = null,
    val photoUrl: String? = null,
)

@Entity(
    tableName = "book_authors",
    primaryKeys = ["bookId", "authorId"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = AuthorEntity::class,
            parentColumns = ["id"],
            childColumns = ["authorId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("authorId")],
)
data class BookAuthorCrossRef(
    val bookId: String,
    val authorId: String,
    val position: Int = 0,
)

@Entity(
    tableName = "book_editions",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookId")],
)
data class BookEditionEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val format: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val isbn: String? = null,
    val language: String? = null,
    val size: String? = null,
)

/**
 * Points at a file copied into app-managed storage. The bytes never live in Room;
 * only the local path and provenance are stored.
 */
@Entity(
    tableName = "imported_files",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookId")],
)
data class ImportedFileEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val sourceUri: String,
    val localPath: String,
    val originalName: String,
    val mimeType: String? = null,
    val format: String,
    val sizeBytes: Long = 0L,
    val sha256: String? = null,
    val importedAt: Long = 0L,
)
