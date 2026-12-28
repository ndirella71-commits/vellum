package com.vellum.reader.ui.screens.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.vellum.reader.domain.model.ReadingProgress
import com.vellum.reader.ui.components.BookCover
import com.vellum.reader.ui.components.EmptyState
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.components.IconCircleButton
import com.vellum.reader.ui.components.SectionHeader
import com.vellum.reader.ui.components.StatRing
import com.vellum.reader.ui.components.VellumChip
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes
import com.vellum.reader.ui.theme.VellumSpacing
import kotlin.math.roundToInt

private enum class LibraryFilter(val label: String) {
    All("All Books"),
    Reading("Reading"),
    WantToRead("Want to Read"),
    Completed("Completed"),
    Favourites("Favourites"),
}

@Composable
fun LibraryScreen(container: AppContainer) {
    val viewModel: LibraryViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                LibraryViewModel(container.bookImportRepository, container.libraryRepository)
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.All) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.import(uri)
    }

    val filtered = remember(state, filter) {
        when (filter) {
            LibraryFilter.All -> state.books
            LibraryFilter.Reading -> state.books.filter { book ->
                val percent = state.progress[book.id]?.percent ?: 0f
                percent > 0f && percent < 1f
            }
            LibraryFilter.WantToRead -> state.books.filter { it.id in state.savedIds }
            LibraryFilter.Completed -> state.books.filter { (state.progress[it.id]?.percent ?: 0f) >= 1f }
            LibraryFilter.Favourites -> state.books.filter { it.id in state.likedIds }
        }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.displaySmall,
                        color = VellumColors.Ivory,
                    )
                    Text(
                        text = "Your personal book collection",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Slate,
                    )
                }
                IconCircleButton(
                    icon = Icons.Outlined.Add,
                    contentDescription = "Import a book",
                    onClick = { picker.launch(arrayOf("*/*")) },
                    tint = VellumColors.Gold,
                )
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryFilter.entries) { entry ->
                    VellumChip(
                        label = entry.label,
                        selected = filter == entry,
                        onClick = { filter = entry },
                    )
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    StatRing(percent = 0f, label = "This Month")
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StatLine(label = "In your library", value = state.books.size.toString())
                        StatLine(label = "Reading time", value = formatSeconds(0L))
                        StatLine(label = "Avg rating", value = "—")
                    }
                }
            }
        }

        if (message != null) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = VellumShapes.medium,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = message.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = VellumColors.Ivory,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Dismiss",
                            style = MaterialTheme.typography.labelMedium,
                            color = VellumColors.Gold,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(title = "Recently Added")
        }

        if (filtered.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Outlined.LibraryBooks,
                    title = if (state.books.isEmpty()) "Your library is empty" else "Nothing in this shelf yet",
                    message = if (state.books.isEmpty()) {
                        "Import an EPUB, PDF, TXT, CBZ, CBR or MOBI file from your device. Files are copied into app storage and your originals are left untouched."
                    } else {
                        "Books appear here as you read, save and favourite them."
                    },
                    actionLabel = if (state.books.isEmpty() && !importing) "Import a book" else null,
                    onAction = if (state.books.isEmpty()) {
                        { picker.launch(arrayOf("*/*")) }
                    } else {
                        null
                    },
                )
            }
        } else {
            items(filtered, key = { it.id }) { book ->
                BookRow(
                    book = book,
                    progress = state.progress[book.id],
                    liked = book.id in state.likedIds,
                    saved = book.id in state.savedIds,
                )
            }
        }

        item {
            SectionHeader(title = "My Collections")
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Collections arrive in Phase 5",
                    style = MaterialTheme.typography.titleMedium,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "Named shelves, cover art and cloud sync are part of the social layer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = VellumColors.Slate,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = VellumColors.Ivory,
        )
    }
}

@Composable
private fun BookRow(
    book: Book,
    progress: ReadingProgress?,
    liked: Boolean,
    saved: Boolean,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = VellumShapes.medium,
        contentPadding = PaddingValues(12.dp),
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
                    text = book.authors.firstOrNull() ?: "Unknown author",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = VellumColors.Gold,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "${((progress?.percent ?: 0f) * 100).roundToInt()}% read",
                        style = MaterialTheme.typography.labelSmall,
                        color = VellumColors.IvoryMuted,
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelSmall,
                        color = VellumColors.Slate,
                    )
                    Text(
                        text = book.formats.firstOrNull()?.uppercase() ?: "FILE",
                        style = MaterialTheme.typography.labelSmall,
                        color = VellumColors.Gold,
                    )
                    if (book.size != null) {
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.labelSmall,
                            color = VellumColors.Slate,
                        )
                        Text(
                            text = book.size,
                            style = MaterialTheme.typography.labelSmall,
                            color = VellumColors.Slate,
                        )
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = if (liked) VellumColors.Gold else VellumColors.Slate,
                    modifier = Modifier.size(18.dp),
                )
                Icon(
                    imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = null,
                    tint = if (saved) VellumColors.Gold else VellumColors.Slate,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun formatSeconds(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}
