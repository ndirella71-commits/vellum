package com.vellum.reader.data.provider.zlib

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ZlibDownloadStatus(
    val bookId: String,
    val running: Boolean = false,
    val progress: Float = 0f,
    val success: Boolean = false,
    val error: String? = null,
    val needsLogin: Boolean = false,
    val retryable: Boolean = false,
)

/** In-process view of Z-Library downloads so native screens can show progress and results. */
class ZlibDownloadCoordinator(private val context: Context) {
    private val _statuses = MutableStateFlow<Map<String, ZlibDownloadStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, ZlibDownloadStatus>> = _statuses.asStateFlow()

    fun start(bookId: String) {
        _statuses.update {
            it + (bookId to ZlibDownloadStatus(bookId = bookId, running = true, progress = 0f))
        }
        val intent = Intent(context, ZlibDownloadService::class.java).apply {
            action = ZlibDownloadService.ACTION_START
            putExtra(ZlibDownloadService.EXTRA_BOOK_ID, bookId)
        }
        runCatching { context.startForegroundService(intent) }
            .onFailure { error ->
                _statuses.update {
                    it + (
                        bookId to ZlibDownloadStatus(
                            bookId = bookId,
                            error = error.message ?: "Could not start the download.",
                            retryable = true,
                        )
                        )
                }
            }
    }

    fun update(status: ZlibDownloadStatus) {
        _statuses.update { it + (status.bookId to status) }
    }

    fun clear(bookId: String) {
        _statuses.update { it - bookId }
    }
}
