package com.vellum.reader.ui.screens.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vellum.reader.domain.model.*
import com.vellum.reader.ui.components.BookCover
import kotlin.math.roundToInt

@Composable
fun ReaderHeader(
    title: String,
    author: String?,
    coverUrl: String?,
    saved: Boolean,
    palette: ReaderPalette,
    onBack: () -> Unit,
    onToggleSaved: () -> Unit,
    onToc: (() -> Unit)?,
    onMore: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", palette, onBack)
        BookCover(title, author, coverUrl, Modifier.size(36.dp, 50.dp), RoundedCornerShape(5.dp))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = palette.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!author.isNullOrBlank()) {
                Text(author, style = MaterialTheme.typography.labelSmall, color = palette.muted, maxLines = 1)
            }
        }
        HeaderButton(
            if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
            "Save book", palette, onToggleSaved,
        )
        if (onToc != null) HeaderButton(Icons.AutoMirrored.Outlined.List, "Contents", palette, onToc)
        if (onMore != null) HeaderButton(Icons.Outlined.MoreVert, "Reading settings", palette, onMore)
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, label: String, palette: ReaderPalette, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, label, tint = palette.text) }
}

/** Seek bar with percent, position and an optional reading-time estimate. */
@Composable
fun ReaderProgress(
    fraction: Float,
    position: String,
    minutesLeft: Int?,
    palette: ReaderPalette,
    onSeek: (Float) -> Unit,
) {
    var drag by remember { mutableStateOf<Float?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Slider(
            value = drag ?: fraction.coerceIn(0f, 1f),
            onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let(onSeek); drag = null },
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.muted.copy(alpha = 0.25f),
            ),
        )
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${(fraction * 100).roundToInt()}% · $position",
                style = MaterialTheme.typography.labelSmall, color = palette.muted)
            if (minutesLeft != null) {
                Text("$minutesLeft min read", style = MaterialTheme.typography.labelSmall, color = palette.muted)
            }
        }
    }
}

@Composable
fun ReaderToolbar(
    settings: ReaderSettings,
    palette: ReaderPalette,
    viewModel: ReaderViewModel,
    onLayout: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(shape).background(palette.surface)
            .border(1.dp, palette.muted.copy(alpha = 0.2f), shape),
    ) {
        Tool(Icons.Outlined.FontDownload, "Font", palette) {
            viewModel.setFontFamily(if (settings.fontFamily == ReaderFont.Serif) ReaderFont.Sans else ReaderFont.Serif)
        }
        Tool(Icons.Outlined.Contrast, "Theme", palette) {
            viewModel.setTheme(ReaderTheme.entries[(settings.theme.ordinal + 1) % ReaderTheme.entries.size])
        }
        Tool(Icons.Outlined.FormatLineSpacing, "Spacing", palette) {
            viewModel.setLineHeight(if (settings.lineHeight >= 1.9f) 1.3f else settings.lineHeight + 0.2f)
        }
        Tool(Icons.Outlined.FormatSize, "Text size", palette) {
            viewModel.setFontSize(if (settings.fontSize >= 26f) 15f else settings.fontSize + 2f)
        }
        Tool(Icons.Outlined.Description, "Layout", palette, onLayout)
    }
}

@Composable
private fun RowScope.Tool(icon: ImageVector, label: String, palette: ReaderPalette, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = palette.text)
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.text, maxLines = 1)
    }
}

const val READER_MIN_TEXT_ZOOM = 0.75f
const val READER_MAX_TEXT_ZOOM = 2f
const val READER_MIN_PAGE_ZOOM = 1f
const val READER_MAX_PAGE_ZOOM = 4f

/** Zoom controls shown in the reader chrome: - / percentage (tap to reset) / +. */
@Composable
fun ReaderZoomControls(
    zoom: Float,
    minZoom: Float,
    maxZoom: Float,
    palette: ReaderPalette,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    step: Float = 0.1f,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        IconButton(
            onClick = { onZoomChange((zoom - step).coerceIn(minZoom, maxZoom)) },
            enabled = zoom > minZoom + 0.001f,
        ) {
            Icon(
                Icons.Outlined.Remove,
                contentDescription = "Zoom out",
                tint = if (zoom > minZoom + 0.001f) palette.text else palette.muted.copy(alpha = 0.4f),
            )
        }
        Text(
            text = "${(zoom * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelMedium,
            color = palette.accent,
            modifier = Modifier.clickable { onZoomChange(1f) }.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        IconButton(
            onClick = { onZoomChange((zoom + step).coerceIn(minZoom, maxZoom)) },
            enabled = zoom < maxZoom - 0.001f,
        ) {
            Icon(
                Icons.Outlined.Add,
                contentDescription = "Zoom in",
                tint = if (zoom < maxZoom - 0.001f) palette.text else palette.muted.copy(alpha = 0.4f),
            )
        }
    }
}
