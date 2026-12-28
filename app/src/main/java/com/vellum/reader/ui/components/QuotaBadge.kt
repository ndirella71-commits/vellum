package com.vellum.reader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.vellum.reader.domain.model.Quota
import com.vellum.reader.ui.theme.VellumColors

/** Shows the per-user Z-Library download budget, e.g. "7 of 10 left today". */
@Composable
fun QuotaBadge(
    quota: Quota,
    modifier: Modifier = Modifier,
) {
    val exhausted = quota.isExhausted
    val tint = if (exhausted) VellumColors.Error else VellumColors.Gold
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(VellumColors.SurfaceElevated.copy(alpha = 0.9f))
            .border(1.dp, tint.copy(alpha = 0.3f), shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(50))
                .background(tint),
        )
        Text(
            text = if (exhausted) "Daily limit reached" else quota.displayText,
            style = MaterialTheme.typography.labelSmall,
            color = if (exhausted) VellumColors.Error else VellumColors.IvoryMuted,
        )
    }
}
