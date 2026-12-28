package com.vellum.reader.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.domain.model.Book
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(libraryRepository: LibraryRepository) : ViewModel() {
    val importedBooks: StateFlow<List<Book>> = libraryRepository.observeImportedBooks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val bookCount: StateFlow<Int> = libraryRepository.observeBookCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val totalReadingSeconds: StateFlow<Long> = libraryRepository.observeTotalReadingSeconds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
}
