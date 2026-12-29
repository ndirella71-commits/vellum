package com.vellum.reader.ui.screens.summary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.SummaryLinks
import com.vellum.reader.ui.components.BookCover
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.screens.summaries.shareSummary
import com.vellum.reader.ui.theme.PlayfairFamily
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes
import com.vellum.reader.ui.theme.VellumSpacing
import kotlinx.coroutines.launch

@Composable
fun SummaryReaderScreen(
    container: AppContainer,
    summaryId: String,
    onBack: () -> Unit,
    onOpenReader: (String) -> Unit,
    onOpenWebReader: (String, String) -> Unit,
    onOpenBook: (String) -> Unit,
) {
    val viewModel: SummaryReaderViewModel = viewModel(
        key = "summary-$summaryId",
        factory = viewModelFactory {
            initializer {
                SummaryReaderViewModel(
                    summaryId = summaryId,
                    summaryRepository = container.summaryRepository,
                    preferencesRepository = container.preferencesRepository,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VellumColors.Ink),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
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
                text = "Summary",
                style = MaterialTheme.typography.titleMedium,
                color = VellumColors.Ivory,
                modifier = Modifier.weight(1f),
            )
            state.summary?.let { summary ->
                IconButton(onClick = { shareSummary(context, summary) }) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share summary",
                        tint = VellumColors.IvoryMuted,
                    )
                }
                IconButton(onClick = viewModel::toggleSaved) {
                    Icon(
                        imageVector = if (state.saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Save summary",
                        tint = if (state.saved) VellumColors.Gold else VellumColors.IvoryMuted,
                    )
                }
            }
        }

        val summary = state.summary
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = VellumColors.Gold)
            }
        } else if (summary == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Summary not found.", color = VellumColors.Slate)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = VellumSpacing.screenHorizontal)
                    .padding(bottom = 32.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    BookCover(
                        title = summary.title,
                        author = summary.author,
                        coverUrl = summary.coverUrl,
                        modifier = Modifier
                            .width(150.dp)
                            .height(220.dp)
                            .shadow(18.dp, RoundedCornerShape(10.dp)),
                        shape = RoundedCornerShape(10.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = summary.author ?: "Unknown author",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VellumColors.IvoryMuted,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    summary.category?.let { category ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .border(1.dp, VellumColors.Success.copy(alpha = 0.6f), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.Success,
                            )
                        }
                    }
                    summary.readTimeMinutes?.let { minutes ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .border(1.dp, VellumColors.Gold.copy(alpha = 0.4f), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "$minutes min read",
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.Gold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = summary.headline,
                    style = MaterialTheme.typography.headlineMedium,
                    color = VellumColors.Ivory,
                )
                Spacer(Modifier.height(12.dp))
                summary.body.split("\n\n").filter { it.isNotBlank() }.forEach { paragraph ->
                    Text(
                        text = paragraph.trim(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = VellumColors.IvoryMuted,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = VellumShapes.medium,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            tint = VellumColors.Gold,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = summary.quote,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = PlayfairFamily,
                                fontStyle = FontStyle.Italic,
                            ),
                            color = VellumColors.Ivory,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(VellumColors.Gold.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = summary.author?.firstOrNull()?.uppercase() ?: "V",
                            style = MaterialTheme.typography.titleMedium,
                            color = VellumColors.Gold,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = summary.author ?: "Unknown author",
                            style = MaterialTheme.typography.titleSmall,
                            color = VellumColors.Ivory,
                        )
                        Text(
                            text = "Public domain classic",
                            style = MaterialTheme.typography.labelSmall,
                            color = VellumColors.Slate,
                        )
                    }
                    IconButton(onClick = viewModel::toggleLiked) {
                        Icon(
                            imageVector = if (state.liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Like summary",
                            tint = if (state.liked) VellumColors.Gold else VellumColors.IvoryMuted,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                GoldButton(
                    text = if (preparing) "Preparing…" else "Read Full Book",
                    onClick = {
                        if (summary.id.startsWith("book:")) {
                            onOpenBook(summary.id.removePrefix("book:"))
                            return@GoldButton
                        }
                        if (preparing) return@GoldButton
                        preparing = true
                        scope.launch {
                            val result = runCatching {
                                container.gutenbergDownloader.download(
                                    summaryId = summary.id,
                                    title = summary.title,
                                    author = summary.author,
                                    coverUrl = summary.coverUrl,
                                )
                            }
                            preparing = false
                            result.onSuccess { bookId -> onOpenReader(bookId) }
                                .onFailure {
                                    SummaryLinks.readUrl(summary.id)?.let { url ->
                                        onOpenWebReader(url, summary.title)
                                    }
                                }
                        }
                    },
                    enabled = !preparing,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
