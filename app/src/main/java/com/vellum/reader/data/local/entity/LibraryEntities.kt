package com.vellum.reader.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "reading_progress",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ReadingProgressEntity(
    @PrimaryKey val bookId: String,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val percent: Float = 0f,
    val position: String? = null,
    val updatedAt: Long = 0L,
)

@Entity(
    tableName = "reading_history",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookId"), Index("openedAt")],
)
data class ReadingHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: String,
    val openedAt: Long,
    val durationSeconds: Long = 0L,
)

@Entity(
    tableName = "likes",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class LikeEntity(
    @PrimaryKey val bookId: String,
    val likedAt: Long,
)

@Entity(
    tableName = "saved_books",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SavedBookEntity(
    @PrimaryKey val bookId: String,
    val savedAt: Long,
)

@Entity(tableName = "saved_summaries", indices = [Index("bookId")])
data class SavedSummaryEntity(
    @PrimaryKey val id: String,
    val bookId: String? = null,
    val title: String,
    val author: String? = null,
    val category: String? = null,
    val headline: String = "",
    val quote: String = "",
    val readTimeMinutes: Int? = null,
    val coverUrl: String? = null,
    val content: String = "",
    val savedAt: Long = 0L,
)

/** Built-in summary library, seeded on first launch. */
@Entity(tableName = "summaries")
data class SummaryEntity(
    @PrimaryKey val id: String,
    val bookTitle: String,
    val author: String? = null,
    val category: String? = null,
    val headline: String,
    val body: String,
    val quote: String,
    val readTimeMinutes: Int? = null,
    val coverUrl: String? = null,
    val orderIndex: Int = 0,
    val featured: Boolean = false,
)

@Entity(
    tableName = "bookmarks",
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
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: String,
    val pageIndex: Int,
    val label: String = "",
    val createdAt: Long = 0L,
)

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Entity(
    tableName = "collection_books",
    primaryKeys = ["collectionId", "bookId"],
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookId")],
)
data class CollectionBookCrossRef(
    val collectionId: String,
    val bookId: String,
    val addedAt: Long = 0L,
)
