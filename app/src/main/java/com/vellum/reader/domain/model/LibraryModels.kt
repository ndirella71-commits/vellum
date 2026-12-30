package com.vellum.reader.domain.model

data class ReadingProgress(
    val bookId: String,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val percent: Float = 0f,
    val position: String? = null,
    val updatedAt: Long = 0L,
)

data class ReadingHistoryEntry(
    val id: Long = 0L,
    val bookId: String,
    val openedAt: Long,
    val durationSeconds: Long = 0L,
)

data class Bookmark(
    val id: Long,
    val bookId: String,
    val pageIndex: Int,
    val label: String = "",
    val createdAt: Long = 0L,
)

data class Collection(
    val id: String,
    val name: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

data class Summary(
    val id: String,
    val bookId: String? = null,
    val title: String,
    val author: String? = null,
    val category: String? = null,
    val headline: String = "",
    val body: String = "",
    val quote: String = "",
    val readTimeMinutes: Int? = null,
    val coverUrl: String? = null,
    val savedAt: Long = 0L,
)

data class UserPreferences(
    val theme: String = "midnight",
    val appFont: String = "inter",
    val fontScale: Float = 1f,
    val dailyGoalMinutes: Int = 30,
    val dailyGoalBooks: Int = 24,
    val notificationsEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
)

data class SearchHistoryEntry(
    val id: Long = 0L,
    val query: String,
    val searchedAt: Long,
)

data class UserInterest(
    val id: Long = 0L,
    val topic: String,
    val weight: Float = 1f,
    val updatedAt: Long = 0L,
)

data class ReadingStat(
    val id: Long = 0L,
    val epochDay: Long,
    val minutesRead: Int = 0,
    val pagesRead: Int = 0,
    val booksFinished: Int = 0,
)

enum class SyncOperation { CREATE, UPDATE, DELETE }

data class PendingSyncAction(
    val id: Long = 0L,
    val entityType: String,
    val entityId: String,
    val operation: SyncOperation,
    val payload: String,
    val createdAt: Long,
    val attempts: Int = 0,
)
