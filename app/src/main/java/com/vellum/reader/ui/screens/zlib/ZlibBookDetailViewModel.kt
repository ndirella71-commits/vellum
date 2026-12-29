package com.vellum.reader.ui.screens.zlib

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.provider.BookMetadataRepository
import com.vellum.reader.data.provider.zlib.ZlibAuthException
import com.vellum.reader.data.provider.zlib.ZlibDownloadCoordinator
import com.vellum.reader.data.provider.zlib.ZlibDownloadManager
import com.vellum.reader.data.provider.zlib.ZlibProvider
import com.vellum.reader.data.provider.zlib.ZlibSession
import com.vellum.reader.data.provider.zlib.ZlibSessionManager
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookDetails
import com.vellum.reader.domain.model.ImportedFile
import com.vellum.reader.domain.model.Quota
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ZlibBookDetailUiState(
    val loading: Boolean = true,
    val book: Book? = null,
    val details: BookDetails? = null,
    val saved: Boolean = false,
    val liked: Boolean = false,
    val localFile: ImportedFile? = null,
    val session: ZlibSession? = null,
    val quota: Quota? = null,
    val downloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadError: String? = null,
    val downloadNeedsLogin: Boolean = false,
    val downloadRetryable: Boolean = false,
    val message: String? = null,
)

class ZlibBookDetailViewModel(
    private val bookId: String,
    private val libraryRepository: LibraryRepository,
    private val metadataRepository: BookMetadataRepository,
    private val zlibProvider: ZlibProvider,
    private val zlibSessionManager: ZlibSessionManager,
    private val coordinator: ZlibDownloadCoordinator,
) : ViewModel() {

    private val _state = MutableStateFlow(ZlibBookDetailUiState())
    val uiState: StateFlow<ZlibBookDetailUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val book = libraryRepository.getBook(bookId)
            if (book == null) {
                _state.update { it.copy(loading = false, message = "Book not found.") }
                return@launch
            }
            _state.update { it.copy(book = book, loading = false) }
            val parts = ZlibDownloadManager.splitSourceId(book.sourceId)
            if (parts != null) {
                val details = runCatching {
                    metadataRepository.details("zlib", parts.first, parts.second)
                }.getOrNull()
                if (details != null) {
                    // Keep the Room-backed book so locallyImported/readUrl are never overwritten.
                    _state.update { it.copy(details = details) }
                }
            }
            refreshLocalFile()
            refreshQuota()
        }
        viewModelScope.launch {
            libraryRepository.observeBook(bookId).collect { book ->
                if (book != null) _state.update { it.copy(book = book) }
            }
        }
        viewModelScope.launch {
            libraryRepository.observeSavedIds().collect { ids ->
                _state.update { it.copy(saved = bookId in ids) }
            }
        }
        viewModelScope.launch {
            libraryRepository.observeLikedIds().collect { ids ->
                _state.update { it.copy(liked = bookId in ids) }
            }
        }
        viewModelScope.launch {
            zlibSessionManager.session.collect { session ->
                _state.update { it.copy(session = session) }
            }
        }
        viewModelScope.launch {
            coordinator.statuses.collect { statuses ->
                val status = statuses[bookId] ?: return@collect
                when {
                    status.running -> _state.update {
                        it.copy(
                            downloading = true,
                            downloadProgress = status.progress,
                            downloadError = null,
                            downloadNeedsLogin = false,
                        )
                    }
                    status.success -> {
                        refreshLocalFile()
                        _state.update {
                            it.copy(
                                downloading = false,
                                downloadProgress = 1f,
                                downloadError = null,
                                message = "Downloaded. Ready to read.",
                            )
                        }
                        coordinator.clear(bookId)
                        refreshQuota()
                    }
                    status.error != null -> _state.update {
                        it.copy(
                            downloading = false,
                            downloadError = status.error,
                            downloadNeedsLogin = status.needsLogin,
                            downloadRetryable = status.retryable,
                        )
                    }
                }
            }
        }
    }

    private suspend fun refreshLocalFile() {
        val file = libraryRepository.getImportedFile(bookId)
        _state.update { it.copy(localFile = file) }
    }

    fun refreshQuota() {
        viewModelScope.launch {
            runCatching { zlibProvider.quota() }
                .onSuccess { quota ->
                    zlibSessionManager.refresh()
                    _state.update { it.copy(quota = quota) }
                }
                .onFailure { error ->
                    if (error is ZlibAuthException) zlibSessionManager.refresh()
                }
        }
    }

    fun download() {
        val book = _state.value.book ?: return
        if (_state.value.downloading) return
        _state.update { it.copy(downloadError = null, message = null) }
        coordinator.start(book.id)
    }

    fun toggleSaved() {
        viewModelScope.launch { libraryRepository.setSaved(bookId, !_state.value.saved) }
    }

    fun toggleLiked() {
        viewModelScope.launch { libraryRepository.setLiked(bookId, !_state.value.liked) }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null, downloadError = null) }
    }
}
