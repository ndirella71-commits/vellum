package com.vellum.reader.ui.screens.book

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.vellum.reader.core.util.HtmlText
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.data.provider.zlib.ZlibDownloadManager
import com.vellum.reader.data.provider.zlib.ZlibSiteUrls
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.Book
import com.vellum.reader.ui.components.BookCover
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GlassPill
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.components.QuotaBadge
import com.vellum.reader.ui.components.SectionHeader
import com.vellum.reader.ui.screens.discover.sourceLabel
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes
import com.vellum.reader.ui.theme.VellumSpacing

@Composable
fun BookDetailScreen(
    container: AppContainer,
    bookId: String,
    onBack: () -> Unit,
    onOpenReader: (String) -> Unit,
    onOpenZlibLogin: () -> Unit,
    onOpenZlibReader: (String) -> Unit,
    onOpenWebReader: (String, String) -> Unit,
    onOpenZlibSite: (String, String) -> Unit,
) {
    val viewModel: BookDetailViewModel = viewModel(
        key = "book-$bookId",
        factory = viewModelFactory {
            initializer {
                BookDetailViewModel(
                    bookId = bookId,
                    libraryRepository = container.libraryRepository,
                    metadataRepository = container.bookMetadataRepository,
                    zlibProvider = container.zlibProvider,
                    zlibSessionManager = container.zlibSessionManager,
                    contentService = container.bookContentService,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCreateCollection by remember { mutableStateOf(false) }
    var collectionName by remember { mutableStateOf("") }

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
            Text(
                text = "Book",
                style = MaterialTheme.typography.titleMedium,
                color = VellumColors.Ivory,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = viewModel::toggleSaved) {
                Icon(
                    imageVector = if (state.saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = "Save book",
                    tint = if (state.saved) VellumColors.Gold else VellumColors.IvoryMuted,
                )
            }
            IconButton(onClick = viewModel::toggleLiked) {
                Icon(
                    imageVector = if (state.liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Favourite book",
                    tint = if (state.liked) VellumColors.Gold else VellumColors.IvoryMuted,
                )
            }
        }

        val book = state.book
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = VellumColors.Gold)
            }
        } else if (book == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Book not found.", color = VellumColors.Slate)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    BookCover(
                        title = book.title,
                        author = book.authors.firstOrNull(),
                        coverUrl = book.coverUrl,
                        modifier = Modifier
                            .width(140.dp)
                            .height(200.dp)
                            .shadow(18.dp, RoundedCornerShape(10.dp)),
                        shape = RoundedCornerShape(10.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = book.authors.joinToString(", ").ifBlank { "Unknown author" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = VellumColors.IvoryMuted,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassPill {
                        Text(
                            text = sourceLabel(book.source),
                            style = MaterialTheme.typography.labelSmall,
                            color = VellumColors.Gold,
                        )
                    }
                    book.year?.let { year ->
                        GlassPill {
                            Text(
                                text = year.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.IvoryMuted,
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
                    book.formats.firstOrNull()?.let { format ->
                        GlassPill {
                            Text(
                                text = format.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.IvoryMuted,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (book.availability.metadata) {
                        GlassPill { Text("Metadata", style = MaterialTheme.typography.labelSmall, color = VellumColors.IvoryMuted) }
                    }
                    if (book.availability.preview) {
                        GlassPill { Text("Preview", style = MaterialTheme.typography.labelSmall, color = VellumColors.IvoryMuted) }
                    }
                    if (book.availability.borrow) {
                        GlassPill { Text("Borrow", style = MaterialTheme.typography.labelSmall, color = VellumColors.IvoryMuted) }
                    }
                    if (book.availability.download) {
                        GlassPill { Text("Download", style = MaterialTheme.typography.labelSmall, color = VellumColors.IvoryMuted) }
                    }
                    if (book.availability.locallyImported) {
                        GlassPill { Text("On device", style = MaterialTheme.typography.labelSmall, color = VellumColors.Success) }
                    }
                }

                val description = HtmlText.clean(state.details?.description ?: book.description)
                if (!description.isNullOrBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = VellumColors.IvoryMuted,
                    )
                }

                Spacer(Modifier.height(18.dp))
                if (state.message != null) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = VellumShapes.medium,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = state.message.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.needsLogin) VellumColors.Error else VellumColors.Ivory,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = viewModel::clearMessage, modifier = Modifier.size(28.dp)) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Dismiss",
                                    tint = VellumColors.Gold,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                if (book.source == "zlib") {
                    val session = state.zlibSession
                    val sourceParts = ZlibDownloadManager.splitSourceId(book.sourceId)
                    val zlibId = sourceParts?.first.orEmpty()
                    val zlibHash = sourceParts?.second.orEmpty()
                    val sha256 = book.sha256
                    if (session != null && !session.isExpired) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Z-Library quota",
                                style = MaterialTheme.typography.labelMedium,
                                color = VellumColors.Slate,
                            )
                            state.quota?.let { quota -> QuotaBadge(quota = quota) }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (state.localFile != null) {
                        GoldButton(
                            text = "Read",
                            onClick = { onOpenReader(bookId) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    // z-lib.sk's own reader works without login; it is the default reading path.
                    GoldButton(
                        text = "Read online · no login",
                        onClick = {
                            when {
                                !sha256.isNullOrBlank() -> onOpenZlibReader(sha256)
                                zlibId.isNotBlank() && zlibHash.isNotBlank() ->
                                    onOpenZlibSite(ZlibSiteUrls.bookPageUrl(zlibId, zlibHash), book.title)
                                else -> onOpenZlibSite(ZlibSiteUrls.searchUrl(book.title), book.title)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    if (session == null || session.isExpired) {
                        GhostButton(
                            text = "Sign in to download",
                            onClick = onOpenZlibLogin,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                    } else if (state.localFile == null) {
                        GhostButton(
                            text = if (state.downloading) "Preparing…" else "Download & Read",
                            onClick = { viewModel.openOrDownload { onOpenReader(it) } },
                            enabled = !state.downloading,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                } else if (state.localFile != null) {
                    GoldButton(
                        text = "Read",
                        onClick = { onOpenReader(bookId) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                } else if (book.source != "local") {
                    GoldButton(
                        text = if (state.downloading) "Preparing…" else "Download & Read",
                        onClick = { viewModel.openOrDownload { onOpenReader(it) } },
                        enabled = !state.downloading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                }

                val readUrl = state.details?.book?.readUrl ?: book.readUrl
                if (book.source != "zlib" && book.source != "local" && !readUrl.isNullOrBlank()) {
                    GhostButton(
                        text = "Open web preview",
                        onClick = { onOpenWebReader(readUrl, book.title) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                }

                Spacer(Modifier.height(8.dp))
                SectionHeader(
                    title = "Collections",
                    actionLabel = "New",
                    onAction = {
                        collectionName = ""
                        showCreateCollection = true
                    },
                )
                if (state.collections.isEmpty()) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No collections yet. Create one to shelve this book.",
                            style = MaterialTheme.typography.bodySmall,
                            color = VellumColors.Slate,
                        )
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.collections, key = { it.id }) { collection ->
                            GlassPill(
                                modifier = Modifier.clickable { viewModel.addToCollection(collection.id) },
                            ) {
                                Text(
                                    text = "+ ${collection.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VellumColors.IvoryMuted,
                                )
                            }
                        }
                    }
                }
            }
        }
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
}


