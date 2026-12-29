package com.vellum.reader.ui.screens.zlib

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.provider.BookSearchRepository
import com.vellum.reader.data.provider.zlib.ZlibAuthException
import com.vellum.reader.data.provider.zlib.ZlibProvider
import com.vellum.reader.data.provider.zlib.ZlibSession
import com.vellum.reader.data.provider.zlib.ZlibSessionManager
import com.vellum.reader.domain.model.Book
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ZlibSearchUiState(
    val query: String = "",
    val searchedQuery: String = "",
    val results: List<Book> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val needsLogin: Boolean = false,
    val page: Int = 1,
    val hasMore: Boolean = true,
    val session: ZlibSession? = null,
)

class ZlibSearchViewModel(
    private val provider: ZlibProvider,
    private val sessionManager: ZlibSessionManager,
    private val bookSearchRepository: BookSearchRepository,
    initialQuery: String = "",
) : ViewModel() {

    private val _state = MutableStateFlow(ZlibSearchUiState(query = initialQuery))
    val uiState: StateFlow<ZlibSearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            sessionManager.session.collect { session ->
                _state.update {
                    it.copy(
                        session = session,
                        needsLogin = session == null || session.isExpired,
                    )
                }
            }
        }
        if (initialQuery.isNotBlank()) {
            viewModelScope.launch { search(initialQuery.trim(), reset = true) }
        }
    }

    /** Debounced 300 ms before hitting /eapi/book/search. */
    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
        searchJob?.cancel()
        if (value.isBlank()) {
            _state.update {
                it.copy(
                    results = emptyList(),
                    searchedQuery = "",
                    error = null,
                    loading = false,
                    loadingMore = false,
                    page = 1,
                    hasMore = true,
                )
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(300)
            search(value.trim(), reset = true)
        }
    }

    fun submit() {
        val query = _state.value.query.trim()
        if (query.isBlank()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { search(query, reset = true) }
    }

    fun loadMore() {
        val state = _state.value
        if (state.loading || state.loadingMore || !state.hasMore || state.searchedQuery.isBlank()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { search(state.searchedQuery, reset = false) }
    }

    fun retry() {
        val query = _state.value.searchedQuery.ifBlank { _state.value.query.trim() }
        if (query.isBlank()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { search(query, reset = true) }
    }

    private suspend fun search(query: String, reset: Boolean) {
        val current = _state.value
        val page = if (reset) 1 else current.page + 1
        _state.update {
            it.copy(
                loading = reset,
                loadingMore = !reset,
                error = null,
                searchedQuery = query,
            )
        }
        try {
            val books = provider.search(query = query, page = page, limit = PAGE_SIZE)
            if (books.isNotEmpty()) bookSearchRepository.cache(books)
            val merged = if (reset) books else (current.results + books).distinctBy { it.id }
            _state.update {
                it.copy(
                    results = merged,
                    loading = false,
                    loadingMore = false,
                    page = page,
                    hasMore = books.size >= PAGE_SIZE,
                    error = null,
                )
            }
        } catch (e: ZlibAuthException) {
            sessionManager.refresh()
            _state.update {
                it.copy(
                    loading = false,
                    loadingMore = false,
                    needsLogin = true,
                    error = "Your Z-Library session expired. Please sign in again.",
                )
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    loading = false,
                    loadingMore = false,
                    error = e.message ?: "Z-Library search failed.",
                )
            }
        }
    }

    companion object {
        private const val PAGE_SIZE = 25
    }
}
