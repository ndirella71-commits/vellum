package com.vellum.reader.domain.model

enum class ReaderFont(val label: String) { Serif("Serif"), Sans("Sans") }

enum class ReaderTheme(val label: String) {
    Ink("Ink"),
    Paper("Paper"),
    Sepia("Sepia"),
    Midnight("Midnight"),
}

enum class PaperTexture(val label: String) {
    None("None"),
    Linen("Linen"),
    Grain("Grain"),
    Vellum("Vellum"),
}

data class ReaderSettings(
    val fontSize: Float = 18f,
    val lineHeight: Float = 1.6f,
    val fontFamily: ReaderFont = ReaderFont.Serif,
    val theme: ReaderTheme = ReaderTheme.Ink,
    val margins: Float = 20f,
    val paperTexture: PaperTexture = PaperTexture.Grain,
    val pageCurvature: Boolean = true,
)

data class ReaderChapter(
    val id: String,
    val title: String,
    val paragraphs: List<String>,
    val hasHeading: Boolean = false,
)

/** A parsed book ready for the reader UI. Text formats fill chapters; page formats fill pageCount. */
data class ReaderDocument(
    val title: String,
    val author: String?,
    val format: ReaderFormat,
    val chapters: List<ReaderChapter> = emptyList(),
    val pageCount: Int? = null,
    val localPath: String,
)
