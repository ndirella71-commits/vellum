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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.core.util.HtmlText
import com.vellum.reader.data.provider.zlib.ZlibConstants
import com.vellum.reader.di.AppContainer
import com.vellum.reader.ui.components.BookCover
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GlassPill
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.components.QuotaBadge
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumSpacing
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Native Z-Library book detail over GET /eapi/book/{id}/{hash}. Pure Compose. */
@Composable
fun ZlibBookDetailScreen(
    container: AppContainer,
    bookId: String,
    onBack: () -> Unit,
    onOpenReader: (String) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenWebReader: (String, String, String?) -> Unit,
) {
    val viewModel: ZlibBookDetailViewModel = viewModel(
        key = "zlib-book-$bookId",
        factory = viewModelFactory {
            initializer {
                ZlibBookDetailViewModel(
                    bookId = bookId,
                    libraryRepository = container.libraryRepository,
                    metadataRepository = container.bookMetadataRepository,
                    zlibProvider = container.zlibProvider,
                    zlibSessionManager = container.zlibSessionManager,
                    coordinator = container.zlibDownloadCoordinator,
                    zlibDownloadManager = container.zlibDownloadManager,
                    sourceRepository = container.bookSourceRepository,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        launch {
            viewModel.openReader.collect { book -> onOpenReader(book) }
        }
        launch {
            viewModel.openWebReader.collect { target ->
                onOpenWebReader(target.url, target.title, target.bookId)
            }
        }
    }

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
                    text = "Z-Library",
                    style = MaterialTheme.typography.titleLarge,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "Native book details",
                    style = MaterialTheme.typography.labelSmall,
                    color = VellumColors.Slate,
                )
            }
            IconButton(onClick = viewModel::refreshQuota) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Refresh quota",
                    tint = VellumColors.IvoryMuted,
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
                Text(state.message ?: "Book not found.", color = VellumColors.Slate)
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
                                color = VellumColors.Gold,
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

                Spacer(Modifier.height(14.dp))
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "Daily downloads",
                                style = MaterialTheme.typography.labelMedium,
                                color = VellumColors.Slate,
                            )
                            state.quota?.let { quota ->
                                Text(
                                    text = "${quota.remaining} of ${quota.limit} downloads left today",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VellumColors.IvoryMuted,
                                )
                            } ?: Text(
                                text = "Quota unavailable — refresh",
                                style = MaterialTheme.typography.bodySmall,
                                color = VellumColors.Slate,
                            )
                        }
                        state.quota?.let { quota -> QuotaBadge(quota = quota) }
                    }
                }

                val description = HtmlText.clean(state.details?.description ?: book.description)
                if (!description.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = VellumColors.IvoryMuted,
                    )
                }

                if (state.message != null) {
                    Spacer(Modifier.height(14.dp))
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = state.message.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = VellumColors.Ivory,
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
                }

                if (state.downloadError != null) {
                    Spacer(Modifier.height(14.dp))
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Text(
                            text = state.downloadError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = VellumColors.Error,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                if (state.downloading || state.readingExternally) {
                    LinearProgressIndicator(
                        progress = { state.downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = VellumColors.Gold,
                        trackColor = VellumColors.Outline,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (state.readingExternally) {
                            "Preparing to read… ${(state.downloadProgress * 100).roundToInt()}%"
                        } else {
                            "Downloading… ${(state.downloadProgress * 100).roundToInt()}%"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = VellumColors.Slate,
                    )
                    Spacer(Modifier.height(10.dp))
                }

                val quotaExhausted = state.quota?.isExhausted == true
                val busy = state.downloading || state.readingExternally
                GoldButton(
                    text = when {
                        state.downloading -> "Downloading ${(state.downloadProgress * 100).roundToInt()}%"
                        state.localFile != null -> "Downloaded"
                        else -> "Download & read in-app"
                    },
                    onClick = viewModel::download,
                    enabled = !busy && state.localFile == null && !quotaExhausted,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (quotaExhausted) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = ZlibConstants.QUOTA_EXHAUSTED_MESSAGE,
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Error,
                    )
                }
                if (state.downloadError != null) {
                    Spacer(Modifier.height(8.dp))
                    if (state.downloadNeedsLogin) {
                        GoldButton(
                            text = "Sign in again",
                            onClick = onOpenLogin,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (state.downloadRetryable) {
                        GhostButton(
                            text = if (state.lastFailedRead) "Retry reading" else "Retry download",
                            onClick = {
                                if (state.lastFailedRead) viewModel.readExternally() else viewModel.download()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                GoldButton(
                    text = if (state.localFile != null) "Read" else "Read externally",
                    onClick = {
                        if (state.localFile != null) onOpenReader(bookId) else viewModel.readExternally()
                    },
                    enabled = state.localFile != null || (!busy && !quotaExhausted),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.localFile == null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Read externally opens this book inside Vellum's own in-app reader — Z-Library's online reader works without login, and signed-in downloads use the native reader. Nothing is saved to your library.",
                        style = MaterialTheme.typography.labelSmall,
                        color = VellumColors.Slate,
                    )
                }

                Spacer(Modifier.height(14.dp))
                com.vellum.reader.ui.screens.book.BookSourcesSection(
                    sources = state.sources,
                    loading = state.sourcesLoading,
                    busyProvider = state.downloadingProvider,
                    onDownload = viewModel::downloadFrom,
                    onRead = viewModel::readFrom,
                )

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton(
                        text = if (state.saved) "Saved to Library" else "Save to Library",
                        onClick = viewModel::toggleSaved,
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(
                        text = if (state.liked) "Liked" else "Like",
                        onClick = viewModel::toggleLiked,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
