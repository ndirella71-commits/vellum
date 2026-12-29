package com.vellum.reader.ui.screens.discover

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.data.provider.zlib.ZlibSiteUrls
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.Summary
import com.vellum.reader.ui.components.BookCover
import com.vellum.reader.ui.components.EmptyState
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GlassPill
import com.vellum.reader.ui.components.SectionHeader
import com.vellum.reader.ui.components.VellumChip
import com.vellum.reader.ui.theme.PlayfairFamily
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes
import com.vellum.reader.ui.theme.VellumSpacing

@Composable
fun DiscoverScreen(
    container: AppContainer,
    initialQuery: String = "",
    onOpenBook: (String) -> Unit,
    onOpenSummary: (String) -> Unit,
    onOpenSummaries: () -> Unit,
    onOpenZlibSite: (String, String) -> Unit,
) {
    val viewModel: DiscoverViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                DiscoverViewModel(
                    searchRepository = container.bookSearchRepository,
                    summaryRepository = container.summaryRepository,
                    zlibSessionManager = container.zlibSessionManager,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) viewModel.searchFor(initialQuery)
    }

    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = VellumSpacing.screenHorizontal,
            vertical = 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Discover",
                    style = MaterialTheme.typography.displaySmall,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "Explore. Read. Get inspired.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PlayfairFamily,
                        fontStyle = FontStyle.Italic,
                    ),
                    color = VellumColors.IvoryMuted,
                )
            }
        }

        item {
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
                                viewModel.submitSearch()
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 12.dp),
                        decorationBox = { inner ->
                            Box {
                                if (state.query.isEmpty()) {
                                    Text(
                                        text = if (state.mode == DiscoverMode.Authors) "Search by author…" else "Search books, authors, topics…",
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
                        viewModel.submitSearch()
                    }) {
                        Text("Search", color = VellumColors.Gold, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DiscoverMode.entries) { mode ->
                    VellumChip(
                        label = mode.label,
                        selected = state.mode == mode && state.searchedQuery.isBlank(),
                        onClick = { viewModel.selectMode(mode) },
                    )
                }
            }
        }

        // Search results take priority over whichever mode chip is selected.
        if (state.searchedQuery.isNotBlank()) {
            item {
                SectionHeader(
                    title = "Results for \"${state.searchedQuery}\"",
                    actionLabel = "Clear",
                    onAction = viewModel::clearSearch,
                )
            }
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = VellumShapes.medium,
                    contentPadding = PaddingValues(12.dp),
                    onClick = {
                        onOpenZlibSite(
                            ZlibSiteUrls.searchUrl(state.searchedQuery),
                            "Z-Library: ${state.searchedQuery}",
                        )
                    },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MenuBook,
                            contentDescription = null,
                            tint = VellumColors.Gold,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Search z-lib.sk",
                                style = MaterialTheme.typography.titleSmall,
                                color = VellumColors.Ivory,
                            )
                            Text(
                                text = "Open Z-Library results in-app and read without login",
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.Slate,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = VellumColors.Gold,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (state.loading) {
                item { LoadingRow() }
            }
            if (state.error != null) {
                item { ErrorCard(state.error.orEmpty()) }
            }
            if (state.results.isEmpty() && !state.loading && state.error == null) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.Search,
                        title = "No results for \"${state.searchedQuery}\"",
                        message = "Try a different title, author or topic.",
                    )
                }
            }
            items(state.results, key = { it.id }) { book ->
                SearchResultRow(book = book, onClick = { onOpenBook(book.id) })
            }
            if (state.loadingMore) {
                item { LoadingRow() }
            }
            if (state.hasMore && state.results.isNotEmpty()) {
                item {
                    GhostButton(
                        text = "Load more",
                        onClick = viewModel::loadMore,
                        enabled = !state.loadingMore,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            when (state.mode) {
                DiscoverMode.ForYou -> {
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { viewModel.searchFor("classic literature") },
                        ) {
                            Text(
                                text = "CURATED COLLECTION",
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.Gold,
                                letterSpacing = 1.5.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Timeless Classics",
                                style = MaterialTheme.typography.headlineMedium,
                                color = VellumColors.Ivory,
                            )
                            Text(
                                text = "Books that never fade. Tap to search the catalogue.",
                                style = MaterialTheme.typography.bodySmall,
                                color = VellumColors.Slate,
                            )
                        }
                    }
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = VellumShapes.medium,
                            contentPadding = PaddingValues(12.dp),
                            onClick = { onOpenZlibSite(ZlibSiteUrls.homeUrl(), "Z-Library") },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MenuBook,
                                    contentDescription = null,
                                    tint = VellumColors.Gold,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Z-Library",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = VellumColors.Ivory,
                                    )
                                    Text(
                                        text = "Browse z-lib.sk and read in-app without login",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VellumColors.Slate,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = null,
                                    tint = VellumColors.Gold,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    item {
                        SectionHeader(
                            title = "Trending Now",
                            actionLabel = "See all",
                            onAction = { viewModel.selectMode(DiscoverMode.Trending) },
                        )
                    }
                    item {
                        if (state.trending.isEmpty()) {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Loading trending books…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VellumColors.Slate,
                                )
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(state.trending, key = { it.id }) { book ->
                                    BookTile(book = book, onClick = { onOpenBook(book.id) })
                                }
                            }
                        }
                    }
                    item { SectionHeader(title = "Explore by Genre") }
                    item { GenreGrid(onGenre = viewModel::searchFor) }
                    item {
                        SectionHeader(
                            title = "Recommended for You",
                            actionLabel = "See all",
                            onAction = onOpenSummaries,
                        )
                    }
                    item {
                        if (state.summaries.isEmpty()) {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Summaries are loading…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VellumColors.Slate,
                                )
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(state.summaries, key = { it.id }) { summary ->
                                    SummaryTile(summary = summary, onClick = { onOpenSummary(summary.id) })
                                }
                            }
                        }
                    }
                }

                DiscoverMode.Genres -> {
                    item { GenreGrid(onGenre = viewModel::searchFor) }
                }

                else -> {
                    if (state.history.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Recent searches",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VellumColors.Slate,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(state.history) { query ->
                                        GlassPill(
                                            modifier = Modifier.clickable { viewModel.searchFor(query) },
                                        ) {
                                            Text(
                                                text = query,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = VellumColors.IvoryMuted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            EmptyState(
                                icon = Icons.Outlined.Search,
                                title = when (state.mode) {
                                    DiscoverMode.Authors -> "Search by author"
                                    DiscoverMode.Trending -> "Trending books"
                                    else -> "Hidden gems"
                                },
                                message = "Type a name or topic above and tap Search.",
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun LoadingRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = VellumColors.Gold, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun ErrorCard(message: String) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = VellumColors.Error,
        )
    }
}

@Composable
private fun BookTile(book: Book, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(104.dp)
            .clickable(onClick = onClick),
    ) {
        BookCover(
            title = book.title,
            author = book.authors.firstOrNull(),
            coverUrl = book.coverUrl,
            modifier = Modifier
                .width(104.dp)
                .height(150.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = book.title,
            style = MaterialTheme.typography.labelMedium,
            color = VellumColors.Ivory,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = book.authors.firstOrNull() ?: "Unknown author",
            style = MaterialTheme.typography.labelSmall,
            color = VellumColors.Slate,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SummaryTile(summary: Summary, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(104.dp)
            .clickable(onClick = onClick),
    ) {
        BookCover(
            title = summary.title,
            author = summary.author,
            coverUrl = summary.coverUrl,
            modifier = Modifier
                .width(104.dp)
                .height(150.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = summary.title,
            style = MaterialTheme.typography.labelMedium,
            color = VellumColors.Ivory,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = summary.author ?: "Unknown author",
            style = MaterialTheme.typography.labelSmall,
            color = VellumColors.Slate,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GenreGrid(onGenre: (String) -> Unit) {
    val genres: List<Pair<String, ImageVector>> = listOf(
        "Fiction" to Icons.Outlined.MenuBook,
        "Classic" to Icons.Outlined.AutoStories,
        "Self-Help" to Icons.Outlined.SelfImprovement,
        "Science" to Icons.Outlined.Science,
        "History" to Icons.Outlined.AccountBalance,
        "Fantasy" to Icons.Outlined.AutoAwesome,
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        genres.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (name, icon) ->
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        shape = VellumShapes.medium,
                        contentPadding = PaddingValues(14.dp),
                        onClick = { onGenre(name) },
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = VellumColors.Gold,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleSmall,
                            color = VellumColors.Ivory,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(book: Book, onClick: () -> Unit) {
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
                    if (book.availability.preview) {
                        GlassPill {
                            Text(
                                text = "Preview",
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.IvoryMuted,
                            )
                        }
                    }
                    if (book.availability.borrow) {
                        GlassPill {
                            Text(
                                text = "Borrow",
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.IvoryMuted,
                            )
                        }
                    }
                    if (book.availability.download) {
                        GlassPill {
                            Text(
                                text = "Download",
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

fun sourceLabel(source: String): String = when (source) {
    "google_books" -> "Google Books"
    "open_library" -> "Open Library"
    "internet_archive" -> "Internet Archive"
    "zlib" -> "Z-Library"
    "local" -> "Local"
    "gutenberg" -> "Project Gutenberg"
    else -> source
}
