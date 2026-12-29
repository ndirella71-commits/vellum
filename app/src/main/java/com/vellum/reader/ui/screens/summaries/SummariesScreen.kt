package com.vellum.reader.ui.screens.summaries

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.Summary
import com.vellum.reader.ui.components.BookCover
import com.vellum.reader.ui.components.EmptyState
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GlassPill
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.components.IconCircleButton
import com.vellum.reader.ui.components.VellumChip
import com.vellum.reader.ui.theme.PlayfairFamily
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes
import com.vellum.reader.ui.theme.VellumSpacing

@Composable
fun SummariesScreen(
    container: AppContainer,
    onOpenSummary: (String) -> Unit,
    onOpenDiscover: () -> Unit,
    onSearchAuthor: (String) -> Unit,
    onSearchBook: (String) -> Unit,
) {
    val viewModel: SummariesViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SummariesViewModel(
                    summaryRepository = container.summaryRepository,
                    preferencesRepository = container.preferencesRepository,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = VellumSpacing.screenHorizontal),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Summaries",
                    style = MaterialTheme.typography.displaySmall,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "Big ideas. In minutes.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PlayfairFamily,
                        fontStyle = FontStyle.Italic,
                    ),
                    color = VellumColors.IvoryMuted,
                )
            }
            IconCircleButton(
                icon = Icons.Outlined.Search,
                contentDescription = "Search books",
                onClick = onOpenDiscover,
            )
        }

        Spacer(Modifier.height(14.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SummaryMode.entries) { mode ->
                VellumChip(
                    label = mode.label,
                    selected = state.mode == mode,
                    onClick = { viewModel.setMode(mode) },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading summaries…", color = VellumColors.Slate)
            }
        } else if (state.summaries.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.Lightbulb,
                title = "No summaries yet",
                message = "The summary library is being prepared.",
            )
        } else if (state.mode == SummaryMode.Genres) {
            val categories = remember(state.summaries) {
                state.summaries.mapNotNull { it.category }.distinct()
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    VellumChip(
                        label = "All",
                        selected = state.selectedCategory == null,
                        onClick = { viewModel.setCategory(null) },
                    )
                }
                items(categories) { category ->
                    VellumChip(
                        label = category,
                        selected = state.selectedCategory == category,
                        onClick = { viewModel.setCategory(category) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(state.summaries, key = { it.id }) { summary ->
                    SummaryListRow(
                        summary = summary,
                        saved = summary.id in state.savedIds,
                        liked = summary.id in state.likedIds,
                        onClick = { onOpenSummary(summary.id) },
                        onToggleSaved = { viewModel.toggleSaved(summary) },
                        onToggleLiked = { viewModel.toggleLiked(summary) },
                    )
                }
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { state.summaries.size })
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { page ->
                val summary = state.summaries[page]
                SummaryCard(
                    summary = summary,
                    position = page + 1,
                    total = state.summaries.size,
                    saved = summary.id in state.savedIds,
                    liked = summary.id in state.likedIds,
                    onOpen = { onOpenSummary(summary.id) },
                    onToggleSaved = { viewModel.toggleSaved(summary) },
                    onToggleLiked = { viewModel.toggleLiked(summary) },
                    onShare = { shareSummary(context, summary) },
                    onExploreAuthor = { summary.author?.let(onSearchAuthor) },
                    onReadFullBook = { onSearchBook(summary.title) },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.summaries.forEachIndexed { index, _ ->
                    val selected = index == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (selected) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (selected) VellumColors.Gold else VellumColors.Outline),
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    summary: Summary,
    position: Int,
    total: Int,
    saved: Boolean,
    liked: Boolean,
    onOpen: () -> Unit,
    onToggleSaved: () -> Unit,
    onToggleLiked: () -> Unit,
    onShare: () -> Unit,
    onExploreAuthor: () -> Unit,
    onReadFullBook: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "For you",
                    style = MaterialTheme.typography.titleMedium,
                    color = VellumColors.Ivory,
                )
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .width(36.dp)
                        .height(2.dp)
                        .background(VellumColors.Gold),
                )
            }
            Text(
                text = "$position / $total",
                style = MaterialTheme.typography.labelMedium,
                color = VellumColors.IvoryMuted,
            )
        }

        Spacer(Modifier.height(14.dp))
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

        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.Top) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpen),
            ) {
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = summary.author ?: "Unknown author",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VellumColors.IvoryMuted,
                )
                Spacer(Modifier.height(8.dp))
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
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onToggleLiked) {
                    Icon(
                        imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (liked) "Unlike summary" else "Like summary",
                        tint = if (liked) VellumColors.Gold else VellumColors.IvoryMuted,
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share summary",
                        tint = VellumColors.IvoryMuted,
                    )
                }
                IconButton(onClick = onToggleSaved) {
                    Icon(
                        imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (saved) "Remove saved summary" else "Save summary",
                        tint = if (saved) VellumColors.Gold else VellumColors.IvoryMuted,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(VellumColors.Gold.copy(alpha = 0.25f)),
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(VellumColors.Gold),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(VellumColors.Gold.copy(alpha = 0.25f)),
            )
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = summary.headline,
            style = MaterialTheme.typography.headlineSmall,
            color = VellumColors.Ivory,
            modifier = Modifier.clickable(onClick = onOpen),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = summary.body,
            style = MaterialTheme.typography.bodyMedium,
            color = VellumColors.IvoryMuted,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable(onClick = onOpen),
        )

        Spacer(Modifier.height(12.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = VellumShapes.medium,
            contentPadding = PaddingValues(12.dp),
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
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PlayfairFamily,
                        fontStyle = FontStyle.Italic,
                    ),
                    color = VellumColors.Ivory,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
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
                    text = "Explore author →",
                    style = MaterialTheme.typography.labelSmall,
                    color = VellumColors.Gold,
                    modifier = Modifier.clickable(onClick = onExploreAuthor),
                )
            }
            GoldButton(
                text = "Read Full Book",
                onClick = onReadFullBook,
            )
        }
    }
}

@Composable
private fun SummaryListRow(
    summary: Summary,
    saved: Boolean,
    liked: Boolean,
    onClick: () -> Unit,
    onToggleSaved: () -> Unit,
    onToggleLiked: () -> Unit,
) {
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
                title = summary.title,
                author = summary.author,
                coverUrl = summary.coverUrl,
                modifier = Modifier
                    .width(52.dp)
                    .height(74.dp),
                shape = RoundedCornerShape(8.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = VellumColors.Ivory,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = summary.author ?: "Unknown author",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    summary.category?.let { category ->
                        GlassPill {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.Gold,
                            )
                        }
                    }
                    summary.readTimeMinutes?.let { minutes ->
                        GlassPill {
                            Text(
                                text = "$minutes min",
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.IvoryMuted,
                            )
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onToggleLiked, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Like summary",
                        tint = if (liked) VellumColors.Gold else VellumColors.Slate,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onToggleSaved, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Save summary",
                        tint = if (saved) VellumColors.Gold else VellumColors.Slate,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

fun shareSummary(context: Context, summary: Summary) {
    val text = buildString {
        append(summary.title)
        summary.author?.let { append(" — $it") }
        append("\n\n")
        append(summary.headline)
        append("\n\n")
        append(summary.body)
        append("\n\n")
        append("\"${summary.quote}\"")
        append("\n\nShared from Vellum")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, summary.title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share summary"))
}
