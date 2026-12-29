package com.vellum.reader.ui.screens.collection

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.vellum.reader.ui.components.BookCover
import com.vellum.reader.ui.components.EmptyState
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes
import com.vellum.reader.ui.theme.VellumSpacing

@Composable
fun CollectionDetailScreen(
    container: AppContainer,
    collectionId: String,
    onBack: () -> Unit,
    onOpenBook: (String) -> Unit,
) {
    val viewModel: CollectionDetailViewModel = viewModel(
        key = "collection-$collectionId",
        factory = viewModelFactory {
            initializer {
                CollectionDetailViewModel(collectionId, container.libraryRepository)
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDelete by remember { mutableStateOf(false) }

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
                    text = state.collection?.name ?: "Collection",
                    style = MaterialTheme.typography.titleLarge,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "${state.books.size} ${if (state.books.size == 1) "book" else "books"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = VellumColors.Slate,
                )
            }
            IconButton(onClick = { showDelete = true }) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete collection",
                    tint = VellumColors.Error,
                )
            }
        }

        if (state.books.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.LibraryBooks,
                title = "This collection is empty",
                message = "Open a book and add it to this collection from the book's page.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(state.books, key = { it.id }) { book ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = VellumShapes.medium,
                        contentPadding = PaddingValues(12.dp),
                        onClick = { onOpenBook(book.id) },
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
                                    .width(48.dp)
                                    .height(68.dp),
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
                            }
                            IconButton(onClick = { viewModel.removeBook(book.id) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Remove from collection",
                                    tint = VellumColors.Slate,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text("Delete collection?", style = MaterialTheme.typography.titleLarge, color = VellumColors.Ivory)
            },
            text = {
                Text(
                    text = "The collection will be removed. Your books stay in the library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.IvoryMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDelete = false
                        viewModel.deleteCollection(onDeleted = onBack)
                    },
                ) {
                    Text("Delete", color = VellumColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) {
                    Text("Cancel", color = VellumColors.Slate)
                }
            },
        )
    }
}
