package com.vellum.reader.ui.screens.summary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.repository.PreferencesRepository
import com.vellum.reader.data.repository.SummaryRepository
import com.vellum.reader.domain.model.Summary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SummaryReaderUiState(
    val loading: Boolean = true,
    val summary: Summary? = null,
    val saved: Boolean = false,
    val liked: Boolean = false,
)

class SummaryReaderViewModel(
    private val summaryId: String,
    private val summaryRepository: SummaryRepository,
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SummaryReaderUiState())
    val uiState: StateFlow<SummaryReaderUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val summary = summaryRepository.get(summaryId)
            _state.update { it.copy(loading = false, summary = summary) }
        }
        viewModelScope.launch {
            summaryRepository.observeIsSaved(summaryId).collect { saved ->
                _state.update { it.copy(saved = saved) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.observeLikedSummaryIds().collect { ids ->
                _state.update { it.copy(liked = summaryId in ids) }
            }
        }
    }

    fun toggleSaved() {
        val summary = _state.value.summary ?: return
        viewModelScope.launch {
            if (_state.value.saved) {
                summaryRepository.remove(summary.id)
            } else {
                summaryRepository.save(summary.copy(savedAt = System.currentTimeMillis()))
            }
        }
    }

    fun toggleLiked() {
        viewModelScope.launch {
            preferencesRepository.setSummaryLiked(summaryId, !_state.value.liked)
        }
    }
}
