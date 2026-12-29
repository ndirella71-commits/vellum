package com.vellum.reader.ui.screens.book

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.provider.BookContentService
import com.vellum.reader.data.provider.BookMetadataRepository
import com.vellum.reader.data.provider.BookSource
import com.vellum.reader.data.provider.BookSourceRepository
import com.vellum.reader.data.provider.ContentResult
import com.vellum.reader.data.provider.SourceActionResult
import com.vellum.reader.data.provider.zlib.DownloadResult
import com.vellum.reader.data.provider.zlib.ZlibAuthException
import com.vellum.reader.data.provider.zlib.ZlibDownloadManager
import com.vellum.reader.data.provider.zlib.ZlibProvider
import com.vellum.reader.data.provider.zlib.ZlibSession
import com.vellum.reader.data.provider.zlib.ZlibSessionManager
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookDetails
import com.vellum.reader.domain.model.Collection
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

data class BookDetailUiState(
    val loading: Boolean = true,
    val book: Book? = null,
    val details: BookDetails? = null,
    val saved: Boolean = false,
    val liked: Boolean = false,
    val collections: List<Collection> = emptyList(),
    val zlibSession: ZlibSession? = null,
    val quota: Quota? = null,
    val downloading: Boolean = false,
    val readingExternally: Boolean = false,
    val message: String? = null,
    val needsLogin: Boolean = false,
    val localFile: ImportedFile? = null,
    val sources: List<BookSource> = emptyList(),
    val sourcesLoading: Boolean = false,
    val downloadingProvider: String? = null,
)

class BookDetailViewModel(
    private val bookId: String,
    private val libraryRepository: LibraryRepository,
    private val metadataRepository: BookMetadataRepository,
    private val zlibProvider: ZlibProvider,
    private val zlibSessionManager: ZlibSessionManager,
    private val zlibDownloadManager: ZlibDownloadManager,
    private val contentService: BookContentService,
    private val sourceRepository: BookSourceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(BookDetailUiState())
    val uiState: StateFlow<BookDetailUiState> = _state.asStateFlow()

    private val _openReader = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val openReader: SharedFlow<String> = _openReader.asSharedFlow()

    private val _openWebReader = MutableSharedFlow<WebReaderTarget>(extraBufferCapacity = 1)
    val openWebReader: SharedFlow<WebReaderTarget> = _openWebReader.asSharedFlow()

    init {
        viewModelScope.launch {
            libraryRepository.observeBook(bookId).collect { book ->
                _state.update { it.copy(book = book, loading = false) }
                if (book != null) refreshLocalFile()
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
            libraryRepository.observeCollections().collect { collections ->
                _state.update { it.copy(collections = collections) }
            }
        }
        viewModelScope.launch {
            zlibSessionManager.session.collect { session ->
                _state.update { it.copy(zlibSession = session) }
                if (session != null && !session.isExpired) refreshQuota()
            }
        }
        viewModelScope.launch {
            val book = libraryRepository.getBook(bookId)
            if (book != null) {
                refreshLocalFile()
                loadDetails(book)
                loadSources(book)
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
        _state.update { it.copy(downloadingProvider = source.providerId, message = null, needsLogin = false) }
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
                }
                is SourceActionResult.Failure -> _state.update {
                    it.copy(
                        downloadingProvider = null,
                        message = result.message,
                        needsLogin = result.needsLogin,
                    )
                }
                else -> _state.update { it.copy(downloadingProvider = null) }
            }
        }
    }

    fun readFrom(source: BookSource) {
        val book = _state.value.book ?: return
        if (_state.value.downloadingProvider != null) return
        _state.update { it.copy(downloadingProvider = source.providerId, message = null, needsLogin = false) }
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
                        message = result.message,
                        needsLogin = result.needsLogin,
                    )
                }
                else -> _state.update { it.copy(downloadingProvider = null) }
            }
        }
    }

    private suspend fun refreshLocalFile() {
        val file = libraryRepository.getImportedFile(bookId)
        _state.update { it.copy(localFile = file) }
    }

    private suspend fun loadDetails(book: Book) {
        if (book.source == "local") return
        val details = runCatching {
            if (book.source == "zlib") {
                val (id, hash) = ZlibDownloadManager.splitSourceId(book.sourceId) ?: return@runCatching null
                metadataRepository.details("zlib", id, hash)
            } else {
                metadataRepository.details(book.source, book.sourceId)
            }
        }.getOrNull()
        if (details != null) {
            _state.update { it.copy(details = details) }
            loadSources(book, details.isbn)
        }
    }

    fun refreshQuota() {
        val session = _state.value.zlibSession ?: return
        if (session.isExpired) return
        viewModelScope.launch {
            runCatching { zlibProvider.quota() }
                .onSuccess { quota -> _state.update { it.copy(quota = quota) } }
                .onFailure { error ->
                    if (error is ZlibAuthException) {
                        zlibSessionManager.refresh()
                        _state.update { it.copy(needsLogin = true) }
                    }
                }
        }
    }

    /**
     * Separate Download action: resolves the book to a local file (Internet Archive, Z-Library
     * fallback for Google Books/Open Library) without opening the reader.
     */
    fun download() {
        val book = _state.value.book ?: return
        if (_state.value.downloading) return
        _state.update { it.copy(downloading = true, message = null, needsLogin = false) }
        viewModelScope.launch {
            when (val result = contentService.ensureLocal(book)) {
                is ContentResult.Ready -> {
                    refreshLocalFile()
                    _state.update {
                        it.copy(downloading = false, message = "Downloaded. Opening in Vellum.")
                    }
                    _openReader.tryEmit(bookId)
                }
                is ContentResult.NeedsLogin -> {
                    _state.update {
                        it.copy(downloading = false, message = result.message, needsLogin = true)
                    }
                }
                is ContentResult.Unavailable -> {
                    _state.update {
                        it.copy(downloading = false, message = result.message)
                    }
                }
            }
        }
    }

    /**
     * "Read externally": tries Z-Library first (works without login) and opens the fetched book
     * in Vellum's native reader from a cache file; if Z-Library has no match the provider's
     * in-app reader is used via [onProviderReader]. Nothing is saved to the library.
     */
    fun readExternally(onProviderReader: () -> Unit) {
        val book = _state.value.book ?: return
        if (_state.value.downloading || _state.value.readingExternally) return
        _state.update { it.copy(readingExternally = true, message = null, needsLogin = false) }
        viewModelScope.launch {
            val query = listOf(book.title, book.authors.firstOrNull().orEmpty())
                .filter { it.isNotBlank() }
                .joinToString(" ")
            val results = runCatching { zlibProvider.search(query, page = 1, limit = 5) }.getOrNull()
            val match = results?.firstOrNull { it.title.trim().equals(book.title.trim(), ignoreCase = true) }
                ?: results?.firstOrNull()
            if (match != null) {
                when (val result = zlibDownloadManager.readToCache(match)) {
                    is DownloadResult.Success -> {
                        _state.update { it.copy(readingExternally = false) }
                        _openReader.tryEmit(match.id)
                        return@launch
                    }
                    is DownloadResult.Failure -> {
                        // Anonymous/free path: open Z-Library's online reader inside Vellum's
                        // own in-app reader (no browser hand-off, bookmarks/save/like work).
                        val parts = ZlibDownloadManager.splitSourceId(match.sourceId)
                        val readerUrl = parts?.let { (id, hash) ->
                            runCatching { zlibProvider.anonymousReaderUrl(id, hash) }.getOrNull()
                        }
                        if (readerUrl != null) {
                            _state.update { it.copy(readingExternally = false) }
                            _openWebReader.tryEmit(WebReaderTarget(readerUrl, match.title, match.id))
                            return@launch
                        }
                    }
                }
            }
            _state.update { it.copy(readingExternally = false) }
            onProviderReader()
        }
    }

    fun toggleSaved() {
        val target = !_state.value.saved
        viewModelScope.launch { libraryRepository.setSaved(bookId, target) }
    }

    fun toggleLiked() {
        val target = !_state.value.liked
        viewModelScope.launch { libraryRepository.setLiked(bookId, target) }
    }

    fun addToCollection(collectionId: String) {
        viewModelScope.launch {
            libraryRepository.addToCollection(collectionId, bookId)
            val name = _state.value.collections.firstOrNull { it.id == collectionId }?.name ?: "collection"
            _state.update { it.copy(message = "Added to $name.") }
        }
    }

    fun createCollection(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val collection = libraryRepository.createCollection(trimmed)
            libraryRepository.addToCollection(collection.id, bookId)
            _state.update { it.copy(message = "Added to $trimmed.") }
        }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    fun showMessage(text: String) {
        _state.update { it.copy(message = text) }
    }
}
