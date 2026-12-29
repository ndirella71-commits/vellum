package com.vellum.reader.ui.screens.reader

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.vellum.reader.domain.model.PaperTexture
import com.vellum.reader.domain.model.ReaderChapter
import com.vellum.reader.domain.model.ReaderFont
import com.vellum.reader.domain.model.ReaderSettings
import com.vellum.reader.domain.model.ReaderTheme
import com.vellum.reader.ui.components.VellumChip
import java.util.Random

data class ReaderPalette(
    val background: Color,
    val text: Color,
    val muted: Color,
    val surface: Color,
    val accent: Color,
)

fun ReaderTheme.palette(): ReaderPalette = when (this) {
    ReaderTheme.Ink -> ReaderPalette(
        background = Color(0xFF050B16),
        text = Color(0xFFE8E2D6),
        muted = Color(0xFF8A8F9C),
        surface = Color(0xFF12141C),
        accent = Color(0xFFF0B04F),
    )
    ReaderTheme.Paper -> ReaderPalette(
        background = Color(0xFFF4EFE4),
        text = Color(0xFF1E1B16),
        muted = Color(0xFF6B6458),
        surface = Color(0xFFEAE3D4),
        accent = Color(0xFF8C6A2F),
    )
    ReaderTheme.Sepia -> ReaderPalette(
        background = Color(0xFFE8DCC3),
        text = Color(0xFF3A2E1F),
        muted = Color(0xFF7A6A52),
        surface = Color(0xFFDDCFB2),
        accent = Color(0xFF8C6A2F),
    )
    ReaderTheme.Midnight -> ReaderPalette(
        background = Color(0xFF07080C),
        text = Color(0xFFD9D4C8),
        muted = Color(0xFF7C8290),
        surface = Color(0xFF101218),
        accent = Color(0xFFD9B36C),
    )
}

/** Tiled procedural paper grain. Generated once per texture and repeated as a shader. */
@Composable
fun PaperTextureOverlay(
    texture: PaperTexture,
    modifier: Modifier = Modifier,
) {
    if (texture == PaperTexture.None) return
    val brush = remember(texture) {
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val random = Random(texture.ordinal.toLong() * 7919L + 17L)
        val pixels = IntArray(size * size)
        for (index in pixels.indices) {
            val alpha = when (texture) {
                PaperTexture.Grain -> 6 + random.nextInt(14)
                PaperTexture.Linen -> if ((index / size) % 3 == 0) 12 else 3
                PaperTexture.Vellum -> 4 + random.nextInt(8)
                PaperTexture.None -> 0
            }
            val shade = if (random.nextBoolean()) 255 else 0
            pixels[index] = android.graphics.Color.argb(alpha, shade, shade, shade)
        }
        bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
        ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    }
    Canvas(modifier = modifier) { drawRect(brush = brush) }
}

/** Soft edge shading that reads as the curve of a page. */
@Composable
fun PageCurvatureOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val edge = size.width * 0.07f
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Black.copy(alpha = 0.30f), Color.Transparent),
                startX = 0f,
                endX = edge,
            ),
            size = Size(edge, size.height),
        )
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = 0.30f)),
                startX = size.width - edge,
                endX = size.width,
            ),
            topLeft = Offset(size.width - edge, 0f),
            size = Size(edge, size.height),
        )
        val band = size.height * 0.035f
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = 0.14f), Color.Transparent),
                startY = 0f,
                endY = band,
            ),
            size = Size(size.width, band),
        )
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = 0.14f)),
                startY = size.height - band,
                endY = size.height,
            ),
            topLeft = Offset(0f, size.height - band),
            size = Size(size.width, band),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    settings: ReaderSettings,
    onFontSize: (Float) -> Unit,
    onLineHeight: (Float) -> Unit,
    onFontFamily: (ReaderFont) -> Unit,
    onTheme: (ReaderTheme) -> Unit,
    onMargins: (Float) -> Unit,
    onPaperTexture: (PaperTexture) -> Unit,
    onPageCurvature: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = settings.theme.palette()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        contentColor = palette.text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Reading settings",
                style = MaterialTheme.typography.titleLarge,
                color = palette.text,
            )
            SettingSlider(
                label = "Font size",
                value = settings.fontSize,
                range = 12f..32f,
                palette = palette,
                onChange = onFontSize,
            )
            SettingSlider(
                label = "Line height",
                value = settings.lineHeight,
                range = 1.1f..2.2f,
                palette = palette,
                onChange = onLineHeight,
            )
            SettingSlider(
                label = "Margins",
                value = settings.margins,
                range = 8f..44f,
                palette = palette,
                onChange = onMargins,
            )
            Text("Typeface", style = MaterialTheme.typography.labelMedium, color = palette.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderFont.entries.forEach { font ->
                    VellumChip(
                        label = font.label,
                        selected = settings.fontFamily == font,
                        onClick = { onFontFamily(font) },
                    )
                }
            }
            Text("Theme", style = MaterialTheme.typography.labelMedium, color = palette.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderTheme.entries.forEach { theme ->
                    VellumChip(
                        label = theme.label,
                        selected = settings.theme == theme,
                        onClick = { onTheme(theme) },
                    )
                }
            }
            Text("Paper texture", style = MaterialTheme.typography.labelMedium, color = palette.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaperTexture.entries.forEach { texture ->
                    VellumChip(
                        label = texture.label,
                        selected = settings.paperTexture == texture,
                        onClick = { onPaperTexture(texture) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Page curvature",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.text,
                )
                Switch(
                    checked = settings.pageCurvature,
                    onCheckedChange = onPageCurvature,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.accent,
                        checkedTrackColor = palette.accent.copy(alpha = 0.4f),
                    ),
                )
            }
        }
    }
}

@Composable
private fun SettingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    palette: ReaderPalette,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = palette.muted)
            Text("%.1f".format(value), style = MaterialTheme.typography.labelMedium, color = palette.text)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.muted.copy(alpha = 0.3f),
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderTocSheet(
    chapters: List<ReaderChapter>,
    palette: ReaderPalette,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        contentColor = palette.text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "Contents",
                style = MaterialTheme.typography.titleLarge,
                color = palette.text,
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                itemsIndexed(chapters) { index, chapter ->
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.text,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(index) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        }
    }
}
