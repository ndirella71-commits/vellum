package com.vellum.reader.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.vellum.reader.ui.components.SectionHeader
import com.vellum.reader.ui.components.StatRing
import com.vellum.reader.ui.theme.PlayfairFamily
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumSpacing
import java.util.Calendar

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenLibrary: () -> Unit,
    onOpenDiscover: () -> Unit,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer { HomeViewModel(container.libraryRepository) }
        },
    )
    val importedBooks by viewModel.importedBooks.collectAsStateWithLifecycle()
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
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
        GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                        text = "Open a book to start your first chapter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Slate,
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(
            title = "Your Library",
            actionLabel = "See all",
            onAction = onOpenLibrary,
        )
        if (importedBooks.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No books yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = VellumColors.Ivory,
                )
                Text(
                    text = "Import a file from Library to see it here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(importedBooks, key = { it.id }) { book ->
                    Column(modifier = Modifier.width(104.dp)) {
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
                        text = "0 Days",
                        style = MaterialTheme.typography.titleLarge,
                        color = VellumColors.Ivory,
                    )
                    Text(
                        text = "Start reading to build your streak.",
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
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { day ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(50))
                                .background(VellumColors.SurfaceElevated)
                                .border(1.dp, VellumColors.Outline, RoundedCornerShape(50)),
                        )
                        Text(
                            text = day,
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
            onAction = onOpenDiscover,
        )
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = onOpenDiscover,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = VellumColors.Gold,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Recommendations arrive in Phase 2",
                        style = MaterialTheme.typography.titleMedium,
                        color = VellumColors.Ivory,
                    )
                    Text(
                        text = "Catalogue connectors and personalised picks are next on the roadmap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VellumColors.Slate,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = VellumColors.Gold,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}
