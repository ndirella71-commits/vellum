package com.vellum.reader.ui.screens.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.importfile.reader.BookSource
import com.vellum.reader.data.importfile.reader.ReaderEngineRegistry
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.data.repository.ReaderSettingsRepository
import com.vellum.reader.data.repository.StatsRepository
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.Bookmark
import com.vellum.reader.domain.model.PaperTexture
import com.vellum.reader.domain.model.ReaderDocument
import com.vellum.reader.domain.model.ReaderFont
import com.vellum.reader.domain.model.ReaderFormat
import com.vellum.reader.domain.model.ReaderSettings
import com.vellum.reader.domain.model.ReaderTheme
import com.vellum.reader.domain.model.ReadingProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReaderUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val book: Book? = null,
    val document: ReaderDocument? = null,
    val settings: ReaderSettings = ReaderSettings(),
    val progress: ReadingProgress? = null,
    val saved: Boolean = false,
    val liked: Boolean = false,
    val bookmarks: List<Bookmark> = emptyList(),
    val unsupportedFormat: String? = null,
)

class ReaderViewModel(
    private val bookId: String,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: ReaderSettingsRepository,
    private val engineRegistry: ReaderEngineRegistry,
    private val statsRepository: StatsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _state.asStateFlow()

    private var lastStatAt = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            val book = libraryRepository.getBook(bookId)
            if (book == null) {
                _state.update { it.copy(loading = false, error = "Book not found.") }
                return@launch
            }
            val file = libraryRepository.getImportedFile(bookId)
            if (file == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        book = book,
                        error = "No local file for this book. Import or download it first.",
                    )
                }
                return@launch
            }
            val format = file.format.takeIf { it != ReaderFormat.UNKNOWN }
                ?: book.formats.firstOrNull()?.let { ReaderFormat.fromFileName("book.$it") }
                ?: ReaderFormat.UNKNOWN
            val engine = engineRegistry.engineFor(format)
            if (engine == null) {
                _state.update {
                    it.copy(loading = false, book = book, unsupportedFormat = format.name)
                }
                return@launch
            }
            val document = runCatching {
                engine.loadDocument(BookSource(bookId, file.localPath, format, file.mimeType))
            }.getOrNull()
            if (document == null) {
                _state.update {
                    it.copy(loading = false, book = book, error = "Could not open this file.")
                }
                return@launch
            }
            _state.update { it.copy(loading = false, book = book, document = document) }
            libraryRepository.recordOpen(bookId)
        }
        viewModelScope.launch {
            settingsRepository.observe().collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            libraryRepository.observeProgress(bookId).collect { progress ->
                _state.update { it.copy(progress = progress) }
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
            libraryRepository.observeBookmarks(bookId).collect { bookmarks ->
                _state.update { it.copy(bookmarks = bookmarks) }
            }
        }
    }

    fun toggleBookmark(pageIndex: Int, label: String) {
        val existing = _state.value.bookmarks.firstOrNull { it.pageIndex == pageIndex }
        viewModelScope.launch {
            if (existing != null) {
                libraryRepository.removeBookmark(existing.id)
            } else {
                libraryRepository.addBookmark(bookId, pageIndex, label)
            }
        }
    }

    fun removeBookmark(id: Long) {
        viewModelScope.launch { libraryRepository.removeBookmark(id) }
    }

    fun saveProgress(currentPage: Int, totalPages: Int, percent: Float, position: String?) {
        viewModelScope.launch {
            libraryRepository.saveProgress(
                ReadingProgress(
                    bookId = bookId,
                    currentPage = currentPage,
                    totalPages = totalPages,
                    percent = percent.coerceIn(0f, 1f),
                    position = position,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
        val now = System.currentTimeMillis()
        val minutes = ((now - lastStatAt) / 60_000L).toInt()
        if (minutes >= 1) {
            lastStatAt = now
            viewModelScope.launch { statsRepository.addReading(minutes = minutes, pages = 1) }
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

    fun setFontSize(value: Float) {
        viewModelScope.launch { settingsRepository.setFontSize(value) }
    }

    fun setLineHeight(value: Float) {
        viewModelScope.launch { settingsRepository.setLineHeight(value) }
    }

    fun setFontFamily(value: ReaderFont) {
        viewModelScope.launch { settingsRepository.setFontFamily(value) }
    }

    fun setTheme(value: ReaderTheme) {
        viewModelScope.launch { settingsRepository.setTheme(value) }
    }

    fun setMargins(value: Float) {
        viewModelScope.launch { settingsRepository.setMargins(value) }
    }

    fun setPaperTexture(value: PaperTexture) {
        viewModelScope.launch { settingsRepository.setPaperTexture(value) }
    }

    fun setPageCurvature(value: Boolean) {
        viewModelScope.launch { settingsRepository.setPageCurvature(value) }
    }
}
