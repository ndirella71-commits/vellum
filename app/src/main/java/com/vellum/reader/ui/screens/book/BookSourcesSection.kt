package com.vellum.reader.ui.screens.book

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vellum.reader.data.provider.BookSource
import com.vellum.reader.data.provider.SourceState
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.components.GlassCard
import com.vellum.reader.ui.components.GoldButton
import com.vellum.reader.ui.components.SectionHeader
import com.vellum.reader.ui.theme.VellumColors

/**
 * Free-provider list for one selected book: Z-Library, LibGen, Project Gutenberg, Internet
 * Archive… Each row offers Download + Read, or Open when that provider's copy is downloaded.
 */
@Composable
fun BookSourcesSection(
    sources: List<BookSource>,
    loading: Boolean,
    busyProvider: String?,
    onDownload: (BookSource) -> Unit,
    onRead: (BookSource) -> Unit,
) {
    SectionHeader(title = "Sources")
    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
        if (loading && sources.isEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = VellumColors.Gold,
                    strokeWidth = 2.dp,
                )
                Text(
                    text = "Checking free providers…",
                    style = MaterialTheme.typography.bodySmall,
                    color = VellumColors.Slate,
                )
            }
        } else if (sources.isEmpty()) {
            Text(
                text = "No free sources found for this book yet.",
                style = MaterialTheme.typography.bodySmall,
                color = VellumColors.Slate,
            )
        } else {
            sources.forEachIndexed { index, source ->
                if (index > 0) Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = source.providerName,
                            style = MaterialTheme.typography.titleSmall,
                            color = VellumColors.Ivory,
                        )
                        val meta = buildList {
                            source.format?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
                            source.size?.takeIf { it.isNotBlank() }?.let { add(it) }
                            if (source.state == SourceState.DOWNLOADED) add("Downloaded")
                        }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = VellumColors.Slate,
                            )
                        }
                    }
                    val busy = busyProvider == source.providerId
                    if (source.state == SourceState.DOWNLOADED) {
                        GoldButton(
                            text = "Open",
                            onClick = { onRead(source) },
                            enabled = busyProvider == null,
                        )
                    } else {
                        GhostButton(
                            text = if (busy) "…" else "Read",
                            onClick = { onRead(source) },
                            enabled = busyProvider == null,
                        )
                        GoldButton(
                            text = if (busy) "…" else "Download",
                            onClick = { onDownload(source) },
                            enabled = busyProvider == null,
                        )
                    }
                }
            }
        }
    }
}
