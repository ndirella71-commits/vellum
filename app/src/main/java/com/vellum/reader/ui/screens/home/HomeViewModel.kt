package com.vellum.reader.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.data.repository.StatsRepository
import com.vellum.reader.data.repository.SummaryRepository
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.ReadingProgress
import kotlinx.coroutines.launch
import com.vellum.reader.domain.model.Summary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar
import java.util.Locale

data class ContinueReading(val book: Book, val progress: ReadingProgress)

data class WeekDay(val label: String, val active: Boolean)

data class HomeUiState(
    val continueReading: ContinueReading? = null,
    val libraryBooks: List<Book> = emptyList(),
    val streakDays: Int = 0,
    val weekDays: List<WeekDay> = emptyList(),
    val featuredSummary: Summary? = null,
    val summaries: List<Summary> = emptyList(),
)

class HomeViewModel(
    private val libraryRepository: LibraryRepository,
    private val statsRepository: StatsRepository,
    summaryRepository: SummaryRepository,
) : ViewModel() {

    /** Remove the book from Continue Reading without deleting it. */
    fun clearProgress(bookId: String) {
        viewModelScope.launch { libraryRepository.clearProgress(bookId) }
    }

    /** Mark the in-progress book as finished (100%) and count it in reading stats. */
    fun markFinished(book: Book) {
        viewModelScope.launch {
            libraryRepository.saveProgress(
                ReadingProgress(
                    bookId = book.id,
                    currentPage = 0,
                    totalPages = 1,
                    percent = 1f,
                    position = "page:0",
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            statsRepository.addReading(minutes = 0, pages = 0, booksFinished = 1)
        }
    }

    fun removeFromLibrary(bookId: String) {
        viewModelScope.launch { libraryRepository.deleteBook(bookId) }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        libraryRepository.observeLibraryBooks(),
        libraryRepository.observeAllProgress(),
        statsRepository.observeRecent(7),
        summaryRepository.observeLibrary(),
    ) { books, progress, stats, summaries ->
        val byId = books.associateBy { it.id }
        val active = progress.filter { it.percent > 0f && it.percent < 1f }.sortedByDescending { it.updatedAt }
        val continueReading = active.firstNotNullOfOrNull { entry ->
            byId[entry.bookId]?.let { ContinueReading(it, entry) }
        }
        val statsByDay = stats.associateBy { it.epochDay }
        val today = System.currentTimeMillis() / MILLIS_PER_DAY
        var streak = 0
        var cursor = if ((statsByDay[today]?.minutesRead ?: 0) > 0) today else today - 1
        while ((statsByDay[cursor]?.minutesRead ?: 0) > 0) {
            streak++
            cursor--
        }
        val week = (6 downTo 0).map { offset ->
            val day = Calendar.getInstance().apply {
                timeInMillis = System.currentTimeMillis() - offset * MILLIS_PER_DAY
            }
            val label = day.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.US).orEmpty()
            val epochDay = day.timeInMillis / MILLIS_PER_DAY
            WeekDay(label = label, active = (statsByDay[epochDay]?.minutesRead ?: 0) > 0)
        }
        HomeUiState(
            continueReading = continueReading,
            libraryBooks = books.take(12),
            streakDays = streak,
            weekDays = week,
            featuredSummary = summaries.firstOrNull { it.id == "meditations" } ?: summaries.firstOrNull(),
            summaries = summaries,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000L
    }
}
