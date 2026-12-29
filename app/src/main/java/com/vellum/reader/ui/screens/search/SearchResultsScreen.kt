package com.vellum.reader.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.Book
import com.vellum.reader.ui.components.BookCover
import com.vellum.reader.ui.components.EmptyState
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GlassPill
import com.vellum.reader.ui.screens.discover.sourceLabel
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes
import com.vellum.reader.ui.theme.VellumSpacing

/** Dedicated in-app results screen used by "Explore author" and summary links. */
@Composable
fun SearchResultsScreen(
    container: AppContainer,
    query: String,
    onBack: () -> Unit,
    onOpenBook: (String) -> Unit,
) {
    val viewModel: SearchResultsViewModel = viewModel(
        key = "search-$query",
        factory = viewModelFactory {
            initializer {
                SearchResultsViewModel(query, container.bookSearchRepository, container.zlibSessionManager)
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = VellumSpacing.screenHorizontal),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = VellumColors.Ivory,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Results",
                    style = MaterialTheme.typography.titleLarge,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = query,
                    style = MaterialTheme.typography.labelMedium,
                    color = VellumColors.Slate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        when {
            state.loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = VellumColors.Gold)
                }
            }
            state.error != null && state.results.isEmpty() -> {
                EmptyState(
                    icon = Icons.Outlined.Search,
                    title = "Search failed",
                    message = state.error.orEmpty(),
                )
            }
            state.results.isEmpty() -> {
                EmptyState(
                    icon = Icons.Outlined.Search,
                    title = "No results",
                    message = "No catalogue matched \"$query\".",
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(state.results, key = { it.id }) { book ->
                        ResultRow(book = book, onClick = { onOpenBook(book.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(book: Book, onClick: () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = VellumShapes.medium,
        contentPadding = PaddingValues(12.dp),
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BookCover(
                title = book.title,
                author = book.authors.firstOrNull(),
                coverUrl = book.coverUrl,
                modifier = Modifier
                    .width(52.dp)
                    .height(74.dp),
                shape = RoundedCornerShape(8.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = VellumColors.Ivory,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(book.authors.firstOrNull() ?: "Unknown author")
                        book.year?.let { append(" · $it") }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassPill {
                        Text(
                            text = sourceLabel(book.source),
                            style = MaterialTheme.typography.labelSmall,
                            color = VellumColors.Gold,
                        )
                    }
                    if (book.readUrl != null || book.source == "zlib") {
                        GlassPill {
                            Text(
                                text = "Read in app",
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.Success,
                            )
                        }
                    }
                }
            }
        }
    }
}
