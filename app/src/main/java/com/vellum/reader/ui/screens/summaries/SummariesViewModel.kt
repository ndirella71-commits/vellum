package com.vellum.reader.ui.screens.summaries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.core.util.HtmlText
import com.vellum.reader.data.provider.BookSearchRepository
import com.vellum.reader.data.provider.zlib.ZlibSessionManager
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.data.repository.PreferencesRepository
import com.vellum.reader.data.repository.SummaryRepository
import com.vellum.reader.domain.model.Book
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
    val refreshing: Boolean = false,
)

class SummariesViewModel(
    private val summaryRepository: SummaryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val libraryRepository: LibraryRepository,
    private val bookSearchRepository: BookSearchRepository,
    private val zlibSessionManager: ZlibSessionManager,
) : ViewModel() {

    private val mode = MutableStateFlow(SummaryMode.ForYou)
    private val category = MutableStateFlow<String?>(null)
    private val refreshing = MutableStateFlow(false)

    // Seeded public-domain summaries first, then notes built from every cached catalogue book
    // (Z-Library, Google Books, Open Library, Internet Archive, Gutenberg).
    private val allSummaries = combine(
        summaryRepository.observeLibrary(),
        libraryRepository.observeBooks(),
    ) { seeded, books ->
        buildList {
            addAll(seeded)
            val seenTitles = seeded.map { it.title.trim().lowercase() }.toMutableSet()
            // Stable order by id so newly cached books never reshuffle the feed under the reader.
            books.sortedBy { it.id }.asSequence()
                .filter { book ->
                    val description = HtmlText.clean(book.description)
                    description != null && description.length > 80
                }
                .filter { book -> seenTitles.add(book.title.trim().lowercase()) }
                .take(MAX_CATALOGUE_SUMMARIES)
                .forEach { book -> add(book.toCatalogueSummary()) }
        }
    }

    private data class Selection(
        val library: List<Summary>,
        val saved: List<Summary>,
        val liked: Set<String>,
        val mode: SummaryMode,
    )

    private val selection = combine(
        allSummaries,
        summaryRepository.observeSaved(),
        preferencesRepository.observeLikedSummaryIds(),
        mode,
    ) { library, saved, liked, currentMode ->
        Selection(library = library, saved = saved, liked = liked, mode = currentMode)
    }

    val uiState: StateFlow<SummariesUiState> = combine(
        selection,
        category,
        refreshing,
    ) { sel, currentCategory, isRefreshing ->
        val library = sel.library
        val saved = sel.saved
        val liked = sel.liked
        val currentMode = sel.mode
        val ordered = when (currentMode) {
            SummaryMode.ForYou -> library
            SummaryMode.Trending -> library.filter { it.id.startsWith(CATALOGUE_PREFIX) }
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
            refreshing = isRefreshing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SummariesUiState())

    init {
        refreshCatalogue()
    }

    /** Pulls popular books from every provider so the summary feed is not only classics. */
    private fun refreshCatalogue() {
        viewModelScope.launch {
            refreshing.value = true
            val zlibConnected = zlibSessionManager.session.value?.let { !it.isExpired } ?: false
            val providerIds = buildList {
                if (zlibConnected) add("zlib")
                add("google_books")
                add("open_library")
                add("internet_archive")
            }
            for (query in FEED_QUERIES) {
                runCatching { bookSearchRepository.searchOutcome(query, providerIds, page = 1, limit = 15) }
            }
            refreshing.value = false
        }
    }

    fun refresh() {
        if (refreshing.value) return
        refreshCatalogue()
    }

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

    private fun Book.toCatalogueSummary(): Summary {
        val text = HtmlText.clean(description).orEmpty()
        val firstSentence = text.substringBefore(". ").let { sentence ->
            if (sentence.length > 90) sentence.take(87).trimEnd() + "…" else sentence
        }.ifBlank { title }
        val words = text.split(Regex("\\s+")).size
        return Summary(
            id = CATALOGUE_PREFIX + id,
            title = title,
            author = authors.joinToString(", ").ifBlank { "Unknown author" },
            category = sourceLabel(source),
            headline = firstSentence,
            body = text,
            quote = "",
            readTimeMinutes = (words / 230).coerceAtLeast(1),
            coverUrl = coverUrl,
        )
    }

    companion object {
        const val CATALOGUE_PREFIX = "book:"
        private const val MAX_CATALOGUE_SUMMARIES = 120
        private val FEED_QUERIES = listOf(
            "bestseller",
            "self-help",
            "science",
            "history",
            "fantasy",
            "biography",
            "philosophy",
            "business",
        )

        private fun sourceLabel(source: String): String = when (source) {
            "google_books" -> "Google Books"
            "open_library" -> "Open Library"
            "internet_archive" -> "Internet Archive"
            "zlib" -> "Z-Library"
            "gutenberg" -> "Project Gutenberg"
            "local" -> "Local"
            else -> "Catalogue"
        }
    }
}
