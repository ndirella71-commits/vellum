package com.vellum.reader.data.repository

import com.vellum.reader.data.local.dao.PreferenceDao
import com.vellum.reader.data.local.entity.UserPreferenceEntity
import com.vellum.reader.domain.model.PaperTexture
import com.vellum.reader.domain.model.ReaderFont
import com.vellum.reader.domain.model.ReaderSettings
import com.vellum.reader.domain.model.ReaderTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface ReaderSettingsRepository {
    fun observe(): Flow<ReaderSettings>
    suspend fun setFontSize(size: Float)
    suspend fun setLineHeight(height: Float)
    suspend fun setFontFamily(font: ReaderFont)
    suspend fun setTheme(theme: ReaderTheme)
    suspend fun setMargins(margins: Float)
    suspend fun setPaperTexture(texture: PaperTexture)
    suspend fun setPageCurvature(enabled: Boolean)
}

class DefaultReaderSettingsRepository(
    private val preferenceDao: PreferenceDao,
) : ReaderSettingsRepository {

    override fun observe(): Flow<ReaderSettings> =
        preferenceDao.observeAll().map { rows ->
            val map = rows.associate { it.key to it.value }
            ReaderSettings(
                fontSize = map[KEY_FONT_SIZE]?.toFloatOrNull()?.coerceIn(12f, 32f) ?: 18f,
                lineHeight = map[KEY_LINE_HEIGHT]?.toFloatOrNull()?.coerceIn(1.1f, 2.2f) ?: 1.6f,
                fontFamily = map[KEY_FONT_FAMILY]?.let { runCatching { ReaderFont.valueOf(it) }.getOrNull() } ?: ReaderFont.Serif,
                theme = map[KEY_THEME]?.let { runCatching { ReaderTheme.valueOf(it) }.getOrNull() } ?: ReaderTheme.Ink,
                margins = map[KEY_MARGINS]?.toFloatOrNull()?.coerceIn(8f, 44f) ?: 20f,
                paperTexture = map[KEY_PAPER_TEXTURE]?.let { runCatching { PaperTexture.valueOf(it) }.getOrNull() } ?: PaperTexture.Grain,
                pageCurvature = map[KEY_PAGE_CURVATURE]?.toBooleanStrictOrNull() ?: true,
            )
        }

    override suspend fun setFontSize(size: Float) = put(KEY_FONT_SIZE, size.toString())

    override suspend fun setLineHeight(height: Float) = put(KEY_LINE_HEIGHT, height.toString())

    override suspend fun setFontFamily(font: ReaderFont) = put(KEY_FONT_FAMILY, font.name)

    override suspend fun setTheme(theme: ReaderTheme) = put(KEY_THEME, theme.name)

    override suspend fun setMargins(margins: Float) = put(KEY_MARGINS, margins.toString())

    override suspend fun setPaperTexture(texture: PaperTexture) = put(KEY_PAPER_TEXTURE, texture.name)

    override suspend fun setPageCurvature(enabled: Boolean) = put(KEY_PAGE_CURVATURE, enabled.toString())

    private suspend fun put(key: String, value: String) {
        preferenceDao.put(UserPreferenceEntity(key = key, value = value))
    }

    companion object {
        const val KEY_FONT_SIZE = "reader_font_size"
        const val KEY_LINE_HEIGHT = "reader_line_height"
        const val KEY_FONT_FAMILY = "reader_font_family"
        const val KEY_THEME = "reader_theme"
        const val KEY_MARGINS = "reader_margins"
        const val KEY_PAPER_TEXTURE = "reader_paper_texture"
        const val KEY_PAGE_CURVATURE = "reader_page_curvature"
    }
}
