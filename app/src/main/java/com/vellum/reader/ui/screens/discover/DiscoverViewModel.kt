package com.vellum.reader.ui.screens.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.provider.BookSearchRepository
import com.vellum.reader.data.provider.zlib.ZlibSessionManager
import com.vellum.reader.data.repository.SummaryRepository
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.Summary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DiscoverMode(val label: String) {
    ForYou("For You"),
    Trending("Trending"),
    Genres("Genres"),
    Authors("Authors"),
    Hidden("Hidden"),
}

data class DiscoverUiState(
    val query: String = "",
    val mode: DiscoverMode = DiscoverMode.ForYou,
    val results: List<Book> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val page: Int = 1,
    val hasMore: Boolean = true,
    val trending: List<Book> = emptyList(),
    val summaries: List<Summary> = emptyList(),
    val zlibConnected: Boolean = false,
    val history: List<String> = emptyList(),
    val searchedQuery: String = "",
)

class DiscoverViewModel(
    private val searchRepository: BookSearchRepository,
    private val summaryRepository: SummaryRepository,
    private val zlibSessionManager: ZlibSessionManager,
) : ViewModel() {

    private val _state = MutableStateFlow(DiscoverUiState())
    val uiState: StateFlow<DiscoverUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            zlibSessionManager.session.collect { session ->
                _state.update { it.copy(zlibConnected = session != null && !session.isExpired) }
            }
        }
        viewModelScope.launch {
            summaryRepository.observeLibrary().collect { summaries ->
                _state.update { it.copy(summaries = summaries) }
            }
        }
        viewModelScope.launch {
            searchRepository.observeSearchHistory(10).collect { history ->
                _state.update { it.copy(history = history.map { entry -> entry.query }) }
            }
        }
        loadTrending()
    }

    private fun providerIds(): List<String> = buildList {
        // Z-Library is the primary provider; its results are listed first.
        if (_state.value.zlibConnected) add("zlib")
        add("google_books")
        add("open_library")
        add("internet_archive")
    }

    private fun loadTrending() {
        viewModelScope.launch {
            val outcome = searchRepository.searchOutcome("bestseller", providerIds(), page = 1, limit = 12)
            _state.update { it.copy(trending = outcome.books.take(12)) }
        }
    }

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
    }

    fun submitSearch() {
        val query = _state.value.query.trim()
        if (query.isEmpty()) return
        viewModelScope.launch { searchRepository.recordSearch(query) }
        runSearch(query, reset = true)
    }

    fun searchFor(query: String) {
        _state.update { it.copy(query = query) }
        viewModelScope.launch { searchRepository.recordSearch(query) }
        runSearch(query, reset = true)
    }

    fun selectMode(mode: DiscoverMode) {
        _state.update {
            it.copy(
                mode = mode,
                results = emptyList(),
                error = null,
                page = 1,
                hasMore = true,
                searchedQuery = "",
            )
        }
        when (mode) {
            DiscoverMode.Trending -> runSearch("bestseller", reset = true)
            DiscoverMode.Hidden -> runSearch("hidden gems", reset = true)
            DiscoverMode.ForYou, DiscoverMode.Genres, DiscoverMode.Authors -> Unit
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { searchRepository.clearSearchHistory() }
    }

    fun clearSearch() {
        _state.update {
            it.copy(
                query = "",
                searchedQuery = "",
                results = emptyList(),
                error = null,
                loading = false,
                loadingMore = false,
                page = 1,
                hasMore = true,
            )
        }
    }

    fun loadMore() {
        val current = _state.value
        if (current.loading || current.loadingMore || !current.hasMore || current.searchedQuery.isBlank()) return
        runSearch(current.searchedQuery, reset = false)
    }

    private fun runSearch(query: String, reset: Boolean) {
        val current = _state.value
        val nextPage = if (reset) 1 else current.page + 1
        _state.update {
            it.copy(
                loading = reset,
                loadingMore = !reset,
                error = null,
                searchedQuery = query,
            )
        }
        viewModelScope.launch {
            val outcome = searchRepository.searchOutcome(query, providerIds(), page = nextPage, limit = PAGE_SIZE)
            val merged = if (reset) {
                outcome.books
            } else {
                (current.results + outcome.books).distinctBy { it.id }
            }
            val error = if (outcome.books.isEmpty() && outcome.failedProviders.isNotEmpty()) {
                "Couldn't reach ${outcome.failedProviders.joinToString(", ")}. Check your connection and try again."
            } else {
                null
            }
            _state.update {
                it.copy(
                    results = merged,
                    loading = false,
                    loadingMore = false,
                    error = error,
                    page = nextPage,
                    hasMore = outcome.books.size >= PAGE_SIZE,
                )
            }
        }
    }

    companion object {
        private const val PAGE_SIZE = 25
    }
}
