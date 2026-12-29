package com.vellum.reader.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.provider.BookSearchRepository
import com.vellum.reader.data.provider.zlib.ZlibSessionManager
import com.vellum.reader.domain.model.Book
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SearchResultsUiState(
    val loading: Boolean = true,
    val query: String = "",
    val results: List<Book> = emptyList(),
    val error: String? = null,
)

class SearchResultsViewModel(
    private val query: String,
    private val searchRepository: BookSearchRepository,
    private val zlibSessionManager: ZlibSessionManager,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchResultsUiState(query = query))
    val uiState: StateFlow<SearchResultsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val zlibConnected = zlibSessionManager.session.value?.let { !it.isExpired } ?: false
            val providerIds = buildList {
                add("google_books")
                add("open_library")
                add("internet_archive")
                if (zlibConnected) add("zlib")
            }
            val outcome = searchRepository.searchOutcome(query, providerIds, page = 1, limit = 25)
            val error = if (outcome.books.isEmpty() && outcome.failedProviders.isNotEmpty()) {
                "Couldn't reach ${outcome.failedProviders.joinToString(", ")}. Check your connection and try again."
            } else {
                null
            }
            _state.value = SearchResultsUiState(
                loading = false,
                query = query,
                results = outcome.books,
                error = error,
            )
        }
    }
}
