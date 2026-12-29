package com.vellum.reader.ui.screens.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.Collection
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
fun LibraryScreen(
    container: AppContainer,
    onOpenBook: (String) -> Unit,
    onOpenCollection: (String) -> Unit,
    reselectSignal: Int = 0,
) {
    val viewModel: LibraryViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                LibraryViewModel(
                    bookImportRepository = container.bookImportRepository,
                    libraryRepository = container.libraryRepository,
                    preferencesRepository = container.preferencesRepository,
                    statsRepository = container.statsRepository,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.All) }
    var showCreateCollection by remember { mutableStateOf(false) }
    var collectionName by remember { mutableStateOf("") }
    var collectionToDelete by remember { mutableStateOf<Collection?>(null) }
    var bookMenu by remember { mutableStateOf<Book?>(null) }
    var bookToDelete by remember { mutableStateOf<Book?>(null) }
    var showGoalDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    fun shareBook(book: Book) {
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "${book.title} — ${book.authors.joinToString(", ").ifBlank { "Unknown author" }}")
            }
            context.startActivity(Intent.createChooser(send, "Share book"))
        }
    }
    var goalDraft by remember { mutableStateOf(24f) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.import(uri)
    }

    val filtered = remember(state.books, state.progress, state.likedIds, state.savedIds, filter) {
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
    LaunchedEffect(reselectSignal) {
        if (reselectSignal > 0) {
            filter = LibraryFilter.All
            listState.scrollToItem(0)
        }
    }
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
            val goal = state.dailyGoalBooks.coerceAtLeast(1)
            val monthPercent = (state.booksFinished.toFloat() / goal).coerceIn(0f, 1f)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    StatRing(percent = monthPercent, label = "This Month")
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StatLine(label = "In your library", value = state.books.size.toString())
                        StatLine(label = "Reading time", value = formatSeconds(state.totalReadingSeconds))
                        StatLine(label = "Books finished", value = state.booksFinished.toString())
                    }
                }
            }
        }

        if (state.message != null) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = VellumShapes.medium,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.message.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = VellumColors.Ivory,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = viewModel::clearMessage,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Dismiss",
                                tint = VellumColors.Gold,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "My Collections",
                actionLabel = "New",
                onAction = {
                    collectionName = ""
                    showCreateCollection = true
                },
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.collections, key = { it.id }) { collection ->
                    CollectionCard(
                        collection = collection,
                        count = state.collectionCounts[collection.id] ?: 0,
                        onClick = { onOpenCollection(collection.id) },
                        onDelete = { collectionToDelete = collection },
                    )
                }
                item {
                    GlassCard(
                        modifier = Modifier
                            .width(140.dp)
                            .height(96.dp),
                        shape = VellumShapes.medium,
                        contentPadding = PaddingValues(14.dp),
                        onClick = {
                            collectionName = ""
                            showCreateCollection = true
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = VellumColors.Gold,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "New collection",
                            style = MaterialTheme.typography.titleSmall,
                            color = VellumColors.Ivory,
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
                        "Search the catalogue in Discover or import an EPUB, PDF, TXT, CBZ, CBR or MOBI file from your device."
                    } else {
                        "Books appear here as you read, save and favourite them."
                    },
                    actionLabel = if (state.books.isEmpty() && !state.importing) "Import a book" else null,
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
                    onClick = { onOpenBook(book.id) },
                    onLongClick = { bookMenu = book },
                    onDelete = { bookToDelete = book },
                    onToggleLike = { viewModel.toggleLike(book.id) },
                    onToggleSaved = { viewModel.toggleSaved(book.id) },
                )
            }
        }

        item {
            val goal = state.dailyGoalBooks.coerceAtLeast(1)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reading Goal",
                            style = MaterialTheme.typography.labelMedium,
                            color = VellumColors.Gold,
                        )
                        Text(
                            text = "${state.booksFinished} / $goal books",
                            style = MaterialTheme.typography.titleLarge,
                            color = VellumColors.Ivory,
                        )
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (state.booksFinished.toFloat() / goal).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = VellumColors.Gold,
                            trackColor = VellumColors.Outline,
                        )
                    }
                    IconButton(
                        onClick = {
                            goalDraft = goal.toFloat()
                            showGoalDialog = true
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit reading goal",
                            tint = VellumColors.Gold,
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showCreateCollection) {
        AlertDialog(
            onDismissRequest = { showCreateCollection = false },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("New collection", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                OutlinedTextField(
                    value = collectionName,
                    onValueChange = { collectionName = it },
                    singleLine = true,
                    placeholder = { Text("Collection name", color = VellumColors.Slate) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VellumColors.Gold,
                        unfocusedBorderColor = VellumColors.Outline,
                        focusedTextColor = VellumColors.Ivory,
                        unfocusedTextColor = VellumColors.Ivory,
                        cursorColor = VellumColors.Gold,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createCollection(collectionName)
                        showCreateCollection = false
                    },
                    enabled = collectionName.isNotBlank(),
                ) {
                    Text("Create", color = VellumColors.Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateCollection = false }) {
                    Text("Cancel", color = VellumColors.Slate)
                }
            },
        )
    }

    collectionToDelete?.let { collection ->
        AlertDialog(
            onDismissRequest = { collectionToDelete = null },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("Delete collection?", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                Text(
                    text = "\"${collection.name}\" will be removed. Your books stay in the library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.IvoryMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCollection(collection.id)
                        collectionToDelete = null
                    },
                ) {
                    Text("Delete", color = VellumColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { collectionToDelete = null }) {
                    Text("Cancel", color = VellumColors.Slate)
                }
            },
        )
    }

    bookMenu?.let { book ->
        AlertDialog(
            onDismissRequest = { bookMenu = null },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text(book.title, style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory, maxLines = 2, overflow = TextOverflow.Ellipsis)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(onClick = { bookMenu = null; onOpenBook(book.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Open book", color = VellumColors.Gold, modifier = Modifier.fillMaxWidth())
                    }
                    TextButton(onClick = { viewModel.toggleLike(book.id); bookMenu = null }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (book.id in state.likedIds) "Remove from favourites" else "Add to favourites",
                            color = VellumColors.Ivory,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TextButton(onClick = { viewModel.toggleSaved(book.id); bookMenu = null }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (book.id in state.savedIds) "Remove bookmark" else "Bookmark book",
                            color = VellumColors.Ivory,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TextButton(onClick = { shareBook(book); bookMenu = null }, modifier = Modifier.fillMaxWidth()) {
                        Text("Share book", color = VellumColors.Ivory, modifier = Modifier.fillMaxWidth())
                    }
                    TextButton(onClick = { bookToDelete = book; bookMenu = null }, modifier = Modifier.fillMaxWidth()) {
                        Text("Delete from library & device", color = VellumColors.Error, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { bookMenu = null }) {
                    Text("Close", color = VellumColors.Slate)
                }
            },
        )
    }

    bookToDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { bookToDelete = null },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("Delete book?", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                Text(
                    text = "This removes \"${book.title}\" from your library, deletes its downloaded file from device and from the Vellum folder, and clears its bookmarks and reading progress.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.IvoryMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteBook(book.id)
                        bookToDelete = null
                    },
                ) {
                    Text("Delete", color = VellumColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { bookToDelete = null }) {
                    Text("Cancel", color = VellumColors.Slate)
                }
            },
        )
    }

    if (showGoalDialog) {
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("Reading goal", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${goalDraft.roundToInt()} books",
                        style = MaterialTheme.typography.titleMedium,
                        color = VellumColors.Gold,
                    )
                    Slider(
                        value = goalDraft,
                        onValueChange = { goalDraft = it },
                        valueRange = 5f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = VellumColors.Gold,
                            activeTrackColor = VellumColors.Gold,
                            inactiveTrackColor = VellumColors.Outline,
                        ),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setGoal(goalDraft.roundToInt())
                        showGoalDialog = false
                    },
                ) {
                    Text("Save", color = VellumColors.Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoalDialog = false }) {
                    Text("Cancel", color = VellumColors.Slate)
                }
            },
        )
    }
}

@Composable
private fun CollectionCard(
    collection: Collection,
    count: Int,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .width(140.dp)
            .height(96.dp),
        shape = VellumShapes.medium,
        contentPadding = PaddingValues(12.dp),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = collection.name,
                style = MaterialTheme.typography.titleSmall,
                color = VellumColors.Ivory,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = "Delete collection",
                tint = VellumColors.Slate,
                modifier = Modifier
                    .size(16.dp)
                    .clickable(onClick = onDelete),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "$count ${if (count == 1) "book" else "books"}",
            style = MaterialTheme.typography.labelSmall,
            color = VellumColors.Gold,
        )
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
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleSaved: () -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = VellumShapes.medium,
        contentPadding = PaddingValues(12.dp),
        onClick = onClick,
        onLongClick = onLongClick,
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
                IconButton(onClick = onToggleLike, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (liked) "Remove favourite" else "Add favourite",
                        tint = if (liked) VellumColors.Gold else VellumColors.Slate,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onToggleSaved, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (saved) "Remove bookmark" else "Bookmark",
                        tint = if (saved) VellumColors.Gold else VellumColors.Slate,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete book",
                        tint = VellumColors.Slate,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private fun formatSeconds(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}
