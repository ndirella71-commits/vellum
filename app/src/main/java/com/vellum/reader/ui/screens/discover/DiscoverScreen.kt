package com.vellum.reader.ui.screens.discover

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vellum.reader.ui.components.EmptyState
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GlassPill
import com.vellum.reader.ui.components.SectionHeader
import com.vellum.reader.ui.theme.PlayfairFamily
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes
import com.vellum.reader.ui.theme.VellumSpacing

/** Phase 0 structural shell. Catalogue search and connectors land in Phase 2. */
@Composable
fun DiscoverScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VellumSpacing.screenHorizontal),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Discover",
            style = MaterialTheme.typography.displaySmall,
            color = VellumColors.Ivory,
        )
        Text(
            text = "Explore. Read. Get inspired.",
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = PlayfairFamily,
                fontStyle = FontStyle.Italic,
            ),
            color = VellumColors.IvoryMuted,
        )

        Spacer(Modifier.height(16.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = VellumColors.Slate,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Search books, authors, topics…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VellumColors.Slate,
                    modifier = Modifier.weight(1f),
                )
                GlassPill {
                    Text(
                        text = "Phase 2",
                        style = MaterialTheme.typography.labelSmall,
                        color = VellumColors.Gold,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassPill {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Star,
                        contentDescription = null,
                        tint = VellumColors.Gold,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "For You",
                        style = MaterialTheme.typography.labelMedium,
                        color = VellumColors.Gold,
                    )
                }
            }
            GlassPill {
                Text(
                    text = "Trending",
                    style = MaterialTheme.typography.labelMedium,
                    color = VellumColors.IvoryMuted,
                )
            }
            GlassPill {
                Text(
                    text = "Genres",
                    style = MaterialTheme.typography.labelMedium,
                    color = VellumColors.IvoryMuted,
                )
            }
            GlassPill {
                Text(
                    text = "Authors",
                    style = MaterialTheme.typography.labelMedium,
                    color = VellumColors.IvoryMuted,
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "CURATED COLLECTION",
                style = MaterialTheme.typography.labelSmall,
                color = VellumColors.Gold,
                letterSpacing = 1.5.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Timeless Classics",
                style = MaterialTheme.typography.headlineMedium,
                color = VellumColors.Ivory,
            )
            Text(
                text = "Books that never fade.",
                style = MaterialTheme.typography.bodySmall,
                color = VellumColors.Slate,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Catalogue connectors arrive in Phase 2.",
                style = MaterialTheme.typography.bodySmall,
                color = VellumColors.IvoryMuted,
            )
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(title = "Explore by Genre")
        val genres: List<Pair<String, ImageVector>> = listOf(
            "Fiction" to Icons.Outlined.MenuBook,
            "Classic" to Icons.Outlined.AutoStories,
            "Self-Help" to Icons.Outlined.SelfImprovement,
            "Science" to Icons.Outlined.Science,
            "History" to Icons.Outlined.AccountBalance,
            "Fantasy" to Icons.Outlined.AutoAwesome,
        )
        genres.chunked(2).forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { (name, icon) ->
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        shape = VellumShapes.medium,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = VellumColors.Gold,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleSmall,
                            color = VellumColors.Ivory,
                        )
                    }
                }
                if (row.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SectionHeader(title = "Recommended for You")
        EmptyState(
            icon = Icons.Outlined.AutoAwesome,
            title = "Nothing to recommend yet",
            message = "Personalised picks appear once catalogue search and reading history are connected in Phase 2.",
        )
        Spacer(Modifier.height(28.dp))
    }
}
