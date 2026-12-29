package com.vellum.reader.ui.screens.summaries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.repository.PreferencesRepository
import com.vellum.reader.data.repository.SummaryRepository
import com.vellum.reader.domain.model.Summary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SummaryMode(val label: String) {
    ForYou("For You"),
    Trending("Trending"),
    Popular("Popular"),
    Genres("Genres"),
}

data class SummariesUiState(
    val summaries: List<Summary> = emptyList(),
    val categories: List<String> = emptyList(),
    val savedIds: Set<String> = emptySet(),
    val likedIds: Set<String> = emptySet(),
    val mode: SummaryMode = SummaryMode.ForYou,
    val selectedCategory: String? = null,
    val loading: Boolean = true,
)

class SummariesViewModel(
    private val summaryRepository: SummaryRepository,
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

    private val mode = MutableStateFlow(SummaryMode.ForYou)
    private val category = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SummariesUiState> = combine(
        summaryRepository.observeLibrary(),
        summaryRepository.observeSaved(),
        preferencesRepository.observeLikedSummaryIds(),
        mode,
        category,
    ) { library, saved, liked, currentMode, currentCategory ->
        val ordered = when (currentMode) {
            SummaryMode.ForYou -> library
            SummaryMode.Trending -> library.sortedBy { it.readTimeMinutes ?: 99 }
            SummaryMode.Popular -> library.sortedBy { it.title }
            SummaryMode.Genres -> if (currentCategory == null) {
                library
            } else {
                library.filter { it.category == currentCategory }
            }
        }
        SummariesUiState(
            summaries = ordered,
            categories = library.mapNotNull { it.category }.distinct(),
            savedIds = saved.map { it.id }.toSet(),
            likedIds = liked,
            mode = currentMode,
            selectedCategory = currentCategory,
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SummariesUiState())

    fun setMode(value: SummaryMode) {
        mode.value = value
        if (value != SummaryMode.Genres) category.value = null
    }

    fun setCategory(value: String?) {
        category.value = value
    }

    fun toggleSaved(summary: Summary) {
        viewModelScope.launch {
            if (summary.id in uiState.value.savedIds) {
                summaryRepository.remove(summary.id)
            } else {
                summaryRepository.save(summary.copy(savedAt = System.currentTimeMillis()))
            }
        }
    }

    fun toggleLiked(summary: Summary) {
        viewModelScope.launch {
            preferencesRepository.setSummaryLiked(summary.id, summary.id !in uiState.value.likedIds)
        }
    }
}
