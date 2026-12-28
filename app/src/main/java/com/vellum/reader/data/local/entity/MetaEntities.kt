package com.vellum.reader.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "user_preferences")
data class UserPreferenceEntity(
    @PrimaryKey val key: String,
    val value: String,
)

@Entity(tableName = "reading_stats", indices = [Index(value = ["epochDay"], unique = true)])
data class ReadingStatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val epochDay: Long,
    val minutesRead: Int = 0,
    val pagesRead: Int = 0,
    val booksFinished: Int = 0,
)

@Entity(tableName = "search_history", indices = [Index("searchedAt")])
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val query: String,
    val searchedAt: Long,
)

@Entity(tableName = "user_interests", indices = [Index(value = ["topic"], unique = true)])
data class UserInterestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val topic: String,
    val weight: Float = 1f,
    val updatedAt: Long = 0L,
)

/** Outbox for offline-first writes; drained by SyncWorker when a backend is configured. */
@Entity(tableName = "pending_sync", indices = [Index("createdAt")])
data class PendingSyncEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payload: String,
    val createdAt: Long,
    val attempts: Int = 0,
)
