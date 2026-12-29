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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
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
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.Summary
import com.vellum.reader.domain.model.SummaryLinks
import com.vellum.reader.domain.model.sections
import kotlinx.coroutines.launch
import com.vellum.reader.ui.components.BookCover
import com.vellum.reader.ui.components.EmptyState
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.components.IconCircleButton
import com.vellum.reader.ui.components.VellumChip
import com.vellum.reader.ui.theme.PlayfairFamily
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes
import com.vellum.reader.ui.theme.VellumSpacing

/**
 * Summaries: swipe vertically for the next book, swipe horizontally inside a card for that
 * book's summary sections. The card is sized to the visible area from cover to "Read Full Book".
 */
@Composable
fun SummariesScreen(
    container: AppContainer,
    onOpenSummary: (String) -> Unit,
    onOpenDiscover: () -> Unit,
    onSearchAuthor: (String) -> Unit,
    onOpenReader: (String) -> Unit,
    onOpenWebReader: (String, String) -> Unit,
    onOpenBook: (String) -> Unit,
    reselectSignal: Int = 0,
) {
    val viewModel: SummariesViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SummariesViewModel(
                    summaryRepository = container.summaryRepository,
                    preferencesRepository = container.preferencesRepository,
                    libraryRepository = container.libraryRepository,
                    bookSearchRepository = container.bookSearchRepository,
                    zlibSessionManager = container.zlibSessionManager,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preparingId by remember { mutableStateOf<String?>(null) }

    fun readFullBook(summary: Summary) {
        if (summary.id.startsWith(SummariesViewModel.CATALOGUE_PREFIX)) {
            onOpenBook(summary.id.removePrefix(SummariesViewModel.CATALOGUE_PREFIX))
            return
        }
        if (preparingId != null) return
        preparingId = summary.id
        scope.launch {
            val result = runCatching {
                container.gutenbergDownloader.download(
                    summaryId = summary.id,
                    title = summary.title,
                    author = summary.author,
                    coverUrl = summary.coverUrl,
                )
            }
            preparingId = null
            result.onSuccess { bookId -> onOpenReader(bookId) }
                .onFailure {
                    SummaryLinks.readUrl(summary.id)?.let { url -> onOpenWebReader(url, summary.title) }
                }
        }
    }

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
                icon = Icons.Outlined.Refresh,
                contentDescription = "Refresh summaries",
                onClick = { viewModel.refresh() },
            )
            Spacer(Modifier.width(10.dp))
            IconCircleButton(
                icon = Icons.Outlined.Search,
                contentDescription = "Search books",
                onClick = onOpenDiscover,
            )
        }

        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SummaryMode.entries) { mode ->
                VellumChip(
                    label = mode.label,
                    selected = state.mode == mode,
                    onClick = { viewModel.setMode(mode) },
                )
            }
        }

        if (state.mode == SummaryMode.Genres) {
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    VellumChip(
                        label = "All",
                        selected = state.selectedCategory == null,
                        onClick = { viewModel.setCategory(null) },
                    )
                }
                items(state.categories) { category ->
                    VellumChip(
                        label = category,
                        selected = state.selectedCategory == category,
                        onClick = { viewModel.setCategory(category) },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        val bookPager = rememberPagerState(pageCount = { state.summaries.size })
        LaunchedEffect(reselectSignal) {
            if (reselectSignal > 0) {
                viewModel.refresh()
                bookPager.scrollToPage(0)
            }
        }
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
        } else {
            LaunchedEffect(state.summaries) {
                if (state.summaries.isNotEmpty() && bookPager.currentPage >= state.summaries.size) {
                    bookPager.scrollToPage(0)
                }
            }
            VerticalPager(
                state = bookPager,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                pageSpacing = 12.dp,
                key = { page -> state.summaries.getOrNull(page)?.id ?: page },
                // One book per fling: rapid swipes can no longer jump several pages or snap back.
                flingBehavior = PagerDefaults.flingBehavior(
                    state = bookPager,
                    pagerSnapDistance = PagerSnapDistance.atMost(1),
                ),
            ) { page ->
                val summary = state.summaries[page]
                BookSummaryCard(
                    summary = summary,
                    index = page + 1,
                    total = state.summaries.size,
                    saved = summary.id in state.savedIds,
                    liked = summary.id in state.likedIds,
                    onOpen = { onOpenSummary(summary.id) },
                    onToggleSaved = { viewModel.toggleSaved(summary) },
                    onToggleLiked = { viewModel.toggleLiked(summary) },
                    onShare = { shareSummary(context, summary) },
                    onExploreAuthor = { summary.author?.let(onSearchAuthor) },
                    preparing = preparingId == summary.id,
                    onReadFullBook = { readFullBook(summary) },
                )
            }
        }
    }
}

@Composable
private fun BookSummaryCard(
    summary: Summary,
    index: Int,
    total: Int,
    saved: Boolean,
    liked: Boolean,
    onOpen: () -> Unit,
    onToggleSaved: () -> Unit,
    onToggleLiked: () -> Unit,
    onShare: () -> Unit,
    onExploreAuthor: () -> Unit,
    preparing: Boolean,
    onReadFullBook: () -> Unit,
) {
    val sections = remember(summary.id) { summary.sections() }
    val sectionPager = rememberPagerState(pageCount = { sections.size })

    Column(modifier = Modifier.fillMaxSize()) {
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
                text = "$index / $total",
                style = MaterialTheme.typography.labelMedium,
                color = VellumColors.IvoryMuted,
            )
        }

        Box(
            modifier = Modifier
                .weight(0.40f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            BookCover(
                title = summary.title,
                author = summary.author,
                coverUrl = summary.coverUrl,
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(0.68f)
                    .shadow(16.dp, RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpen),
                shape = RoundedCornerShape(10.dp),
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpen),
            ) {
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = VellumColors.Ivory,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = summary.author ?: "Unknown author",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.IvoryMuted,
                )
                Spacer(Modifier.height(4.dp))
                summary.category?.let { category ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(1.dp, VellumColors.Success.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = category,
                            style = MaterialTheme.typography.labelSmall,
                            color = VellumColors.Success,
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleLiked, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (liked) "Unlike summary" else "Like summary",
                        tint = if (liked) VellumColors.Gold else VellumColors.IvoryMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share summary",
                        tint = VellumColors.IvoryMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onToggleSaved, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (saved) "Remove saved summary" else "Save summary",
                        tint = if (saved) VellumColors.Gold else VellumColors.IvoryMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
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

        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxWidth(),
        ) {
            HorizontalPager(
                state = sectionPager,
                modifier = Modifier.fillMaxSize(),
                pageSpacing = 24.dp,
            ) { sectionIndex ->
                val section = sections[sectionIndex]
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = section.title.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = VellumColors.Gold,
                        letterSpacing = 1.5.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (section.isQuote) {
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
                                    text = section.body,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = PlayfairFamily,
                                        fontStyle = FontStyle.Italic,
                                    ),
                                    color = VellumColors.Ivory,
                                )
                            }
                        }
                    } else {
                        // No nested vertical scroll here: dragging anywhere on the card now
                        // switches to the next/previous book instead of fighting the inner text.
                        Text(
                            text = section.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VellumColors.IvoryMuted,
                            maxLines = 12,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(onClick = onOpen),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            sections.forEachIndexed { sectionIndex, _ ->
                val selected = sectionIndex == sectionPager.currentPage
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (selected) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (selected) VellumColors.Gold else VellumColors.Outline),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(VellumColors.Gold.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = summary.author?.firstOrNull()?.uppercase() ?: "V",
                    style = MaterialTheme.typography.titleSmall,
                    color = VellumColors.Gold,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onExploreAuthor),
            ) {
                Text(
                    text = summary.author ?: "Unknown author",
                    style = MaterialTheme.typography.titleSmall,
                    color = VellumColors.Ivory,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Explore author →",
                    style = MaterialTheme.typography.labelSmall,
                    color = VellumColors.Gold,
                )
            }
            GoldButton(
                text = if (preparing) "Preparing…" else "Read Full Book",
                onClick = onReadFullBook,
                enabled = !preparing,
            )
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
