package com.vellum.reader.ui.screens.zlib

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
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
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GlassPill
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes
import com.vellum.reader.ui.theme.VellumSpacing

/** Native Z-Library search over the EAPI. Pure Compose, no embedded page. */
@Composable
fun ZlibSearchScreen(
    container: AppContainer,
    initialQuery: String = "",
    onOpenBook: (String) -> Unit,
    onOpenLogin: () -> Unit,
    onBack: () -> Unit,
) {
    val viewModel: ZlibSearchViewModel = viewModel(
        key = "zlib-search-$initialQuery",
        factory = viewModelFactory {
            initializer {
                ZlibSearchViewModel(
                    provider = container.zlibProvider,
                    sessionManager = container.zlibSessionManager,
                    bookSearchRepository = container.bookSearchRepository,
                    initialQuery = initialQuery,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = VellumSpacing.screenHorizontal),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = VellumColors.Ivory,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Z-Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = state.session?.email?.takeIf { it.isNotBlank() } ?: "Sign in to search the catalogue",
                    style = MaterialTheme.typography.labelSmall,
                    color = VellumColors.Slate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        if (state.needsLogin) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Sign in to Z-Library",
                    style = MaterialTheme.typography.titleMedium,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "Search and download use your own Z-Library session. It stays encrypted on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                GoldButton(
                    text = "Sign in",
                    onClick = onOpenLogin,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = VellumColors.Slate,
                        modifier = Modifier.size(20.dp),
                    )
                    BasicTextField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = VellumColors.Ivory),
                        cursorBrush = SolidColor(VellumColors.Gold),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboard?.hide()
                                viewModel.submit()
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 12.dp),
                        decorationBox = { inner ->
                            Box {
                                if (state.query.isEmpty()) {
                                    Text(
                                        text = "Search books, authors, ISBN…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = VellumColors.Slate,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    if (state.query.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.onQueryChange("") },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                                tint = VellumColors.Slate,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    TextButton(onClick = {
                        keyboard?.hide()
                        viewModel.submit()
                    }) {
                        Text("Search", color = VellumColors.Gold, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        when {
            state.needsLogin -> {
                EmptyState(
                    icon = Icons.Outlined.Search,
                    title = "Your Z-Library session is not active",
                    message = "Sign in to search and download books.",
                )
            }
            state.loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = VellumColors.Gold)
                }
            }
            state.error != null && state.results.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = state.error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = VellumColors.Error,
                    )
                    GhostButton(text = "Retry", onClick = viewModel::retry)
                }
            }
            state.searchedQuery.isBlank() -> {
                EmptyState(
                    icon = Icons.Outlined.Search,
                    title = "Search Z-Library",
                    message = "Type a title, author or ISBN. Results load from the EAPI with a short debounce.",
                )
            }
            state.results.isEmpty() -> {
                EmptyState(
                    icon = Icons.Outlined.Search,
                    title = "No results for \"${state.searchedQuery}\"",
                    message = "Try a different title, author or ISBN.",
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    item {
                        Text(
                            text = "Results for \"${state.searchedQuery}\"",
                            style = MaterialTheme.typography.labelMedium,
                            color = VellumColors.Slate,
                        )
                    }
                    items(state.results, key = { it.id }) { book ->
                        ZlibResultCard(book = book, onClick = { onOpenBook(book.id) })
                    }
                    if (state.error != null) {
                        item {
                            Text(
                                text = state.error.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = VellumColors.Error,
                            )
                        }
                    }
                    if (state.hasMore) {
                        item {
                            GhostButton(
                                text = if (state.loadingMore) "Loading…" else "Load more",
                                onClick = viewModel::loadMore,
                                enabled = !state.loadingMore,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZlibResultCard(book: Book, onClick: () -> Unit) {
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
                    book.formats.firstOrNull()?.let { format ->
                        GlassPill {
                            Text(
                                text = format.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.Gold,
                            )
                        }
                    }
                    book.language?.let { language ->
                        GlassPill {
                            Text(
                                text = language.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.IvoryMuted,
                            )
                        }
                    }
                    book.size?.let { size ->
                        GlassPill {
                            Text(
                                text = size,
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.IvoryMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}
