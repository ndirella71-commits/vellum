package com.vellum.reader.ui.screens.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.provider.BookImportRepository
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.domain.model.Book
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
)

class LibraryViewModel(
    private val bookImportRepository: BookImportRepository,
    libraryRepository: LibraryRepository,
) : ViewModel() {

    val uiState: StateFlow<LibraryUiState> = combine(
        bookImportRepository.observeImportedBooks(),
        libraryRepository.observeAllProgress(),
        libraryRepository.observeLikedIds(),
        libraryRepository.observeSavedIds(),
    ) { books, progress, liked, saved ->
        LibraryUiState(
            books = books,
            progress = progress.associateBy { it.bookId },
            likedIds = liked,
            savedIds = saved,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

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

    fun clearMessage() {
        _message.value = null
    }
}
