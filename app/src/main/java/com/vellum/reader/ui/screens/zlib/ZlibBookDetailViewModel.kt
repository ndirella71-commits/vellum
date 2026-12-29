package com.vellum.reader.ui.screens.zlib

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.provider.BookMetadataRepository
import com.vellum.reader.data.provider.BookSource
import com.vellum.reader.data.provider.BookSourceRepository
import com.vellum.reader.data.provider.SourceActionResult
import com.vellum.reader.data.provider.zlib.DownloadResult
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
import com.vellum.reader.domain.model.WebReaderTarget
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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
    val readingExternally: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadError: String? = null,
    val downloadNeedsLogin: Boolean = false,
    val downloadRetryable: Boolean = false,
    val lastFailedRead: Boolean = false,
    val message: String? = null,
    val sources: List<BookSource> = emptyList(),
    val sourcesLoading: Boolean = false,
    val downloadingProvider: String? = null,
)

class ZlibBookDetailViewModel(
    private val bookId: String,
    private val libraryRepository: LibraryRepository,
    private val metadataRepository: BookMetadataRepository,
    private val zlibProvider: ZlibProvider,
    private val zlibSessionManager: ZlibSessionManager,
    private val coordinator: ZlibDownloadCoordinator,
    private val zlibDownloadManager: ZlibDownloadManager,
    private val sourceRepository: BookSourceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ZlibBookDetailUiState())
    val uiState: StateFlow<ZlibBookDetailUiState> = _state.asStateFlow()

    /** Emits the book id when a download or external read is ready to open in the reader. */
    private val _openReader = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val openReader: SharedFlow<String> = _openReader.asSharedFlow()

    private val _openWebReader = MutableSharedFlow<WebReaderTarget>(extraBufferCapacity = 1)
    val openWebReader: SharedFlow<WebReaderTarget> = _openWebReader.asSharedFlow()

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
            loadSources(book, _state.value.details?.isbn)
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
                                lastFailedRead = false,
                                message = "Downloaded. Ready to read.",
                            )
                        }
                        coordinator.clear(bookId)
                        refreshQuota()
                        _openReader.tryEmit(bookId)
                    }
                    status.error != null -> _state.update {
                        it.copy(
                            downloading = false,
                            downloadError = status.error,
                            downloadNeedsLogin = status.needsLogin,
                            downloadRetryable = status.retryable,
                            lastFailedRead = false,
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
        if (_state.value.downloading || _state.value.readingExternally) return
        _state.update { it.copy(downloadError = null, message = null) }
        coordinator.start(book.id)
    }

    /**
     * "Read externally": opens the book inside Vellum's own reader without saving it to the
     * library or the Vellum folder. Uses the EAPI /file link into an app cache file.
     */
    fun readExternally() {
        val book = _state.value.book ?: return
        if (_state.value.readingExternally || _state.value.downloading) return
        if (_state.value.localFile != null) {
            _openReader.tryEmit(bookId)
            return
        }
        _state.update {
            it.copy(
                readingExternally = true,
                downloadProgress = 0f,
                downloadError = null,
                lastFailedRead = true,
                message = null,
            )
        }
        viewModelScope.launch {
            val hasSession = zlibSessionManager.session.value?.let { !it.isExpired } == true
            val parts = ZlibDownloadManager.splitSourceId(book.sourceId)
            // Without a session, open Z-Library's online reader inside Vellum's in-app reader.
            if (!hasSession) {
                val readerUrl = parts?.let { (id, hash) ->
                    runCatching { zlibProvider.anonymousReaderUrl(id, hash) }.getOrNull()
                }
                if (readerUrl != null) {
                    _state.update { it.copy(readingExternally = false, downloadProgress = 1f) }
                    _openWebReader.tryEmit(WebReaderTarget(readerUrl, book.title, bookId))
                    return@launch
                }
            }
            val result = zlibDownloadManager.readToCache(book) { progress ->
                _state.update { it.copy(downloadProgress = progress) }
            }
            when (result) {
                is DownloadResult.Success -> {
                    refreshLocalFile()
                    _state.update {
                        it.copy(readingExternally = false, downloadProgress = 1f, downloadError = null)
                    }
                    _openReader.tryEmit(bookId)
                }
                is DownloadResult.Failure -> {
                    val readerUrl = if (hasSession) {
                        parts?.let { (id, hash) ->
                            runCatching { zlibProvider.anonymousReaderUrl(id, hash) }.getOrNull()
                        }
                    } else {
                        null
                    }
                    if (readerUrl != null) {
                        _state.update {
                            it.copy(readingExternally = false, downloadProgress = 1f, downloadError = null)
                        }
                        _openWebReader.tryEmit(WebReaderTarget(readerUrl, book.title, bookId))
                    } else {
                        _state.update {
                            it.copy(
                                readingExternally = false,
                                downloadError = result.message,
                                downloadNeedsLogin = result.needsLogin,
                                downloadRetryable = result.retryable,
                                lastFailedRead = true,
                            )
                        }
                    }
                }
            }
        }
    }

    fun loadSources(book: Book, isbn: String? = null, force: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(sourcesLoading = true) }
            val sources = runCatching { sourceRepository.resolve(book, isbn, force) }.getOrDefault(emptyList())
            _state.update { it.copy(sources = sources, sourcesLoading = false) }
        }
    }

    fun downloadFrom(source: BookSource) {
        val book = _state.value.book ?: return
        if (_state.value.downloadingProvider != null) return
        _state.update { it.copy(downloadingProvider = source.providerId, message = null, downloadError = null) }
        viewModelScope.launch {
            when (val result = sourceRepository.download(book, source)) {
                is SourceActionResult.Downloaded -> {
                    refreshLocalFile()
                    val refreshed = runCatching {
                        sourceRepository.resolve(book, _state.value.details?.isbn, force = true)
                    }.getOrDefault(emptyList())
                    _state.update {
                        it.copy(
                            downloadingProvider = null,
                            sources = refreshed,
                            message = "Downloaded from ${source.providerName}. Ready to read in Vellum.",
                        )
                    }
                    refreshQuota()
                }
                is SourceActionResult.Failure -> _state.update {
                    it.copy(
                        downloadingProvider = null,
                        downloadError = result.message,
                        downloadNeedsLogin = result.needsLogin,
                        downloadRetryable = false,
                    )
                }
                else -> _state.update { it.copy(downloadingProvider = null) }
            }
        }
    }

    fun readFrom(source: BookSource) {
        val book = _state.value.book ?: return
        if (_state.value.downloadingProvider != null) return
        _state.update { it.copy(downloadingProvider = source.providerId, message = null, downloadError = null) }
        viewModelScope.launch {
            when (val result = sourceRepository.read(book, source)) {
                is SourceActionResult.OpenNative -> {
                    refreshLocalFile()
                    _state.update { it.copy(downloadingProvider = null) }
                    _openReader.tryEmit(result.bookId)
                }
                is SourceActionResult.OpenWeb -> {
                    _state.update { it.copy(downloadingProvider = null) }
                    _openWebReader.tryEmit(WebReaderTarget(result.url, result.title, result.bookId))
                }
                is SourceActionResult.Failure -> _state.update {
                    it.copy(
                        downloadingProvider = null,
                        downloadError = result.message,
                        downloadNeedsLogin = result.needsLogin,
                        downloadRetryable = false,
                    )
                }
                else -> _state.update { it.copy(downloadingProvider = null) }
            }
        }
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
