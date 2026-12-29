package com.vellum.reader.ui.screens.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.provider.BookImportRepository
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.data.repository.PreferencesRepository
import com.vellum.reader.data.repository.StatsRepository
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.Collection
import com.vellum.reader.domain.model.ImportResult
import com.vellum.reader.domain.model.ReadingProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val books: List<Book> = emptyList(),
    val progress: Map<String, ReadingProgress> = emptyMap(),
    val likedIds: Set<String> = emptySet(),
    val savedIds: Set<String> = emptySet(),
    val collections: List<Collection> = emptyList(),
    val collectionCounts: Map<String, Int> = emptyMap(),
    val totalReadingSeconds: Long = 0L,
    val booksFinished: Int = 0,
    val dailyGoalBooks: Int = 24,
    val importing: Boolean = false,
    val message: String? = null,
)

private data class LibraryExtras(
    val counts: Map<String, Int>,
    val seconds: Long,
    val finished: Int,
    val goal: Int,
)

class LibraryViewModel(
    private val bookImportRepository: BookImportRepository,
    private val libraryRepository: LibraryRepository,
    private val preferencesRepository: PreferencesRepository,
    statsRepository: StatsRepository,
) : ViewModel() {

    private val base = combine(
        libraryRepository.observeLibraryBooks(),
        libraryRepository.observeAllProgress(),
        libraryRepository.observeLikedIds(),
        libraryRepository.observeSavedIds(),
        libraryRepository.observeCollections(),
    ) { books, progress, liked, saved, collections ->
        LibraryUiState(
            books = books,
            progress = progress.associateBy { it.bookId },
            likedIds = liked,
            savedIds = saved,
            collections = collections,
        )
    }

    private val extras = combine(
        libraryRepository.observeCollectionCounts(),
        libraryRepository.observeTotalReadingSeconds(),
        statsRepository.observeTotalBooksFinished(),
        preferencesRepository.observe(),
    ) { counts, seconds, finished, prefs ->
        LibraryExtras(counts = counts, seconds = seconds, finished = finished, goal = prefs.dailyGoalBooks)
    }

    private val _importing = MutableStateFlow(false)
    private val _message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<LibraryUiState> = combine(base, extras, _importing, _message) { state, extra, importing, message ->
        state.copy(
            collectionCounts = extra.counts,
            totalReadingSeconds = extra.seconds,
            booksFinished = extra.finished,
            dailyGoalBooks = extra.goal,
            importing = importing,
            message = message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun import(uri: Uri) {
        viewModelScope.launch {
            _importing.value = true
            when (val result = bookImportRepository.importFromUri(uri)) {
                is ImportResult.Success -> _message.value = "Imported ${result.format.name} book."
                is ImportResult.Failure -> _message.value = result.message
            }
            _importing.value = false
        }
    }

    fun createCollection(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            libraryRepository.createCollection(trimmed)
            _message.value = "Collection \"$trimmed\" created."
        }
    }

    fun deleteCollection(id: String) {
        viewModelScope.launch {
            libraryRepository.deleteCollection(id)
            _message.value = "Collection deleted."
        }
    }

    fun setGoal(books: Int) {
        viewModelScope.launch { preferencesRepository.setDailyGoalBooks(books.coerceIn(1, 200)) }
    }

    fun toggleLike(bookId: String) {
        val liked = bookId in uiState.value.likedIds
        viewModelScope.launch { libraryRepository.setLiked(bookId, !liked) }
    }

    fun toggleSaved(bookId: String) {
        val saved = bookId in uiState.value.savedIds
        viewModelScope.launch { libraryRepository.setSaved(bookId, !saved) }
    }

    fun deleteBook(bookId: String) {
        viewModelScope.launch {
            libraryRepository.deleteBook(bookId)
            _message.value = "Removed from library and device."
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
