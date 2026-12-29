package com.vellum.reader.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.vellum.reader.ui.theme.VellumColors
import com.vellum.reader.ui.theme.VellumShapes

/** Matte glass surface: soft vertical fill, hairline champagne border, no heavy glow. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = VellumShapes.large,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val borderBrush = Brush.linearGradient(
        listOf(
            VellumColors.Gold.copy(alpha = 0.30f),
            Color.White.copy(alpha = 0.05f),
            VellumColors.Gold.copy(alpha = 0.08f),
        ),
    )
    val backgroundBrush = Brush.verticalGradient(
        listOf(
            VellumColors.SurfaceElevated.copy(alpha = 0.94f),
            VellumColors.Surface.copy(alpha = 0.90f),
        ),
    )
    val base = modifier
        .clip(shape)
        .background(backgroundBrush)
        .border(1.dp, borderBrush, shape)

    if (onClick != null || onLongClick != null) {
        val interaction = if (onLongClick != null) {
            Modifier.combinedClickable(onClick = onClick ?: {}, onLongClick = onLongClick)
        } else {
            Modifier.clickable(onClick = onClick ?: {})
        }
        Box(base.then(interaction)) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    } else {
        Column(base.padding(contentPadding), content = content)
    }
}

/** Pill-shaped glass chip used for filters and metadata. */
@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(VellumColors.SurfaceElevated.copy(alpha = 0.85f))
            .border(1.dp, VellumColors.Gold.copy(alpha = 0.18f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        content()
    }
}
