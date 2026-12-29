package com.vellum.reader.ui.screens.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.Collection
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CollectionDetailUiState(
    val collection: Collection? = null,
    val books: List<Book> = emptyList(),
)

class CollectionDetailViewModel(
    private val collectionId: String,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    val uiState: StateFlow<CollectionDetailUiState> = combine(
        libraryRepository.observeCollections(),
        libraryRepository.observeBooksInCollection(collectionId),
    ) { collections, books ->
        CollectionDetailUiState(
            collection = collections.firstOrNull { it.id == collectionId },
            books = books,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CollectionDetailUiState())

    fun removeBook(bookId: String) {
        viewModelScope.launch { libraryRepository.removeFromCollection(collectionId, bookId) }
    }

    fun deleteCollection(onDeleted: () -> Unit) {
        viewModelScope.launch {
            libraryRepository.deleteCollection(collectionId)
            onDeleted()
        }
    }
}
