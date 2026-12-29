package com.vellum.reader.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.di.AppContainer
import com.vellum.reader.ui.components.BookCover
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GlassPill
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.components.IconCircleButton
import com.vellum.reader.ui.components.SectionHeader
import com.vellum.reader.ui.components.StatRing
import com.vellum.reader.ui.theme.PlayfairFamily
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumSpacing
import java.util.Calendar
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenLibrary: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSummaries: () -> Unit,
    onOpenBook: (String) -> Unit,
    onOpenReader: (String) -> Unit,
    onOpenSummary: (String) -> Unit,
    reselectSignal: Int = 0,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                HomeViewModel(
                    libraryRepository = container.libraryRepository,
                    statsRepository = container.statsRepository,
                    summaryRepository = container.summaryRepository,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }

    val scrollState = rememberScrollState()
    val continueReading = state.continueReading
    var continueMenu by remember { mutableStateOf(false) }
    LaunchedEffect(reselectSignal) {
        if (reselectSignal > 0) scrollState.animateScrollTo(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = VellumSpacing.screenHorizontal),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.MenuBook,
                contentDescription = null,
                tint = VellumColors.Gold,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "VELLUM",
                style = MaterialTheme.typography.labelMedium,
                color = VellumColors.Gold,
                letterSpacing = 2.sp,
            )
            Spacer(Modifier.weight(1f))
            IconCircleButton(
                icon = Icons.Outlined.Search,
                contentDescription = "Search",
                onClick = onOpenDiscover,
            )
            Spacer(Modifier.width(10.dp))
            IconCircleButton(
                icon = Icons.Outlined.Settings,
                contentDescription = "Profile and settings",
                onClick = onOpenProfile,
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "$greeting,",
            style = MaterialTheme.typography.bodyMedium,
            color = VellumColors.Slate,
        )
        Text(
            text = "Reader",
            style = MaterialTheme.typography.displayLarge,
            color = VellumColors.Ivory,
        )
        Text(
            text = "Another chapter awaits…",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = PlayfairFamily,
                fontStyle = FontStyle.Italic,
            ),
            color = VellumColors.IvoryMuted,
        )

        Spacer(Modifier.height(20.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (continueReading != null) {
                    if (continueReading.book.availability.locallyImported) {
                        onOpenReader(continueReading.book.id)
                    } else {
                        onOpenBook(continueReading.book.id)
                    }
                } else {
                    onOpenDiscover()
                }
            },
            onLongClick = { if (continueReading != null) continueMenu = true },
        ) {
            if (continueReading != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    StatRing(percent = continueReading.progress.percent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Continue Reading",
                            style = MaterialTheme.typography.labelMedium,
                            color = VellumColors.Gold,
                        )
                        Text(
                            text = continueReading.book.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = VellumColors.Ivory,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = continueReading.book.authors.firstOrNull() ?: "Unknown author",
                            style = MaterialTheme.typography.bodySmall,
                            color = VellumColors.Slate,
                        )
                        Spacer(Modifier.height(6.dp))
                        GlassPill {
                            val pageText = if (continueReading.progress.totalPages > 0) {
                                "Page ${continueReading.progress.currentPage + 1} / ${continueReading.progress.totalPages}"
                            } else {
                                "${(continueReading.progress.percent * 100).roundToInt()}% read"
                            }
                            Text(
                                text = pageText,
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.IvoryMuted,
                            )
                        }
                    }
                    BookCover(
                        title = continueReading.book.title,
                        author = continueReading.book.authors.firstOrNull(),
                        coverUrl = continueReading.book.coverUrl,
                        modifier = Modifier
                            .width(58.dp)
                            .height(84.dp),
                        shape = RoundedCornerShape(8.dp),
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    StatRing(percent = 0f)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Continue Reading",
                            style = MaterialTheme.typography.labelMedium,
                            color = VellumColors.Gold,
                        )
                        Text(
                            text = "Nothing in progress yet",
                            style = MaterialTheme.typography.titleLarge,
                            color = VellumColors.Ivory,
                        )
                        Text(
                            text = "Find your next book and start a chapter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = VellumColors.Slate,
                        )
                        Spacer(Modifier.height(8.dp))
                        GoldButton(text = "Discover books", onClick = onOpenDiscover)
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(
            title = "Your Library",
            actionLabel = "See all",
            onAction = onOpenLibrary,
        )
        if (state.libraryBooks.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No books yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "Search the catalogue or import a file from Library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                )
                GoldButton(text = "Import a book", onClick = onOpenLibrary)
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.libraryBooks, key = { it.id }) { book ->
                    Column(
                        modifier = Modifier
                            .width(104.dp)
                            .clickable { onOpenBook(book.id) },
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
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(title = "Reading Streak")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(VellumColors.Gold.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EmojiEvents,
                        contentDescription = null,
                        tint = VellumColors.Gold,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${state.streakDays} ${if (state.streakDays == 1) "Day" else "Days"}",
                        style = MaterialTheme.typography.titleLarge,
                        color = VellumColors.Ivory,
                    )
                    Text(
                        text = if (state.streakDays > 0) "Keep going! You're on fire." else "Start reading to build your streak.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Slate,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                state.weekDays.forEach { day ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (day.active) VellumColors.Gold else VellumColors.SurfaceElevated,
                                )
                                .border(
                                    1.dp,
                                    if (day.active) VellumColors.GoldBright else VellumColors.Outline,
                                    RoundedCornerShape(50),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (day.active) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = VellumColors.OnGold,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Text(
                            text = day.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = VellumColors.Slate,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(
            title = "Recommended for You",
            actionLabel = "See all",
            onAction = onOpenSummaries,
        )
        val featured = state.featuredSummary
        if (featured != null) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenSummary(featured.id) },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BookCover(
                        title = featured.title,
                        author = featured.author,
                        coverUrl = featured.coverUrl,
                        modifier = Modifier
                            .width(64.dp)
                            .height(92.dp),
                        shape = RoundedCornerShape(8.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = featured.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = VellumColors.Ivory,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = featured.author ?: "Unknown author",
                            style = MaterialTheme.typography.bodySmall,
                            color = VellumColors.Slate,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = featured.headline,
                            style = MaterialTheme.typography.bodySmall,
                            color = VellumColors.IvoryMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            featured.category?.let { category ->
                                GlassPill {
                                    Text(
                                        text = category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VellumColors.Gold,
                                    )
                                }
                            }
                            featured.readTimeMinutes?.let { minutes ->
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
                    Icon(
                        imageVector = Icons.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = VellumColors.Gold,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        } else {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Summaries are loading…",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    if (continueMenu && continueReading != null) {
        val book = continueReading.book
        AlertDialog(
            onDismissRequest = { continueMenu = false },
            containerColor = VellumColors.SurfaceElevated,
            title = {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = VellumColors.Ivory,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                        onClick = { viewModel.clearProgress(book.id); continueMenu = false },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Remove from Continue Reading", color = VellumColors.Gold, modifier = Modifier.fillMaxWidth())
                    }
                    TextButton(
                        onClick = { viewModel.markFinished(book); continueMenu = false },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Mark as finished", color = VellumColors.Ivory, modifier = Modifier.fillMaxWidth())
                    }
                    TextButton(
                        onClick = { viewModel.removeFromLibrary(book.id); continueMenu = false },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Remove from library", color = VellumColors.Error, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { continueMenu = false }) {
                    Text("Close", color = VellumColors.Slate)
                }
            },
        )
    }
}
