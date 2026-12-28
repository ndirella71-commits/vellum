package com.vellum.reader.ui.screens.summaries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.LocalFireDepartment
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
import com.vellum.reader.ui.components.EmptyState
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GlassPill
import com.vellum.reader.ui.components.SectionHeader
import com.vellum.reader.ui.theme.PlayfairFamily
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumSpacing

/** Phase 0 structural shell. The summary library is built in Phase 4. */
@Composable
fun SummariesScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VellumSpacing.screenHorizontal),
    ) {
        Spacer(Modifier.height(12.dp))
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

        Spacer(Modifier.height(16.dp))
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
                    text = "Popular",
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
        }

        Spacer(Modifier.height(18.dp))
        EmptyState(
            icon = Icons.Outlined.AutoStories,
            title = "Summaries arrive in Phase 4",
            message = "The personalised, continuously expanding summary library will live here — saved summaries, categories and reading progress.",
        )

        Spacer(Modifier.height(8.dp))
        SectionHeader(title = "What's coming")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SummaryFeatureRow(
                icon = Icons.Outlined.Star,
                title = "For You",
                description = "A daily pick shaped by your interests and reading history.",
            )
            SummaryFeatureRow(
                icon = Icons.Outlined.LocalFireDepartment,
                title = "Trending",
                description = "What readers are finishing this week.",
            )
            SummaryFeatureRow(
                icon = Icons.Outlined.Bolt,
                title = "Popular",
                description = "The most-saved ideas across the library.",
            )
            SummaryFeatureRow(
                icon = Icons.Outlined.Category,
                title = "Genres",
                description = "Browse by subject, mood and length.",
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun SummaryFeatureRow(
    icon: ImageVector,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = VellumColors.Gold,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = VellumColors.Ivory,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = VellumColors.Slate,
            )
        }
    }
}
