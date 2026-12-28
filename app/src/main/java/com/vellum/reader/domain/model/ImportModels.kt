package com.vellum.reader.domain.model

/** Formats the import pipeline recognises. Rendering engines arrive in Phase 3. */
enum class ReaderFormat(val extension: String, val mimeTypes: List<String>) {
    EPUB("epub", listOf("application/epub+zip")),
    PDF("pdf", listOf("application/pdf")),
    TXT("txt", listOf("text/plain")),
    CBZ("cbz", listOf("application/vnd.comicbook+zip", "application/x-cbz")),
    CBR("cbr", listOf("application/vnd.comicbook-rar", "application/x-cbr")),
    MOBI("mobi", listOf("application/x-mobipocket-ebook")),
    UNKNOWN("", emptyList());

    companion object {
        fun fromFileName(name: String): ReaderFormat {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { it.extension == ext && it != UNKNOWN } ?: UNKNOWN
        }

        fun fromMimeType(mime: String?): ReaderFormat {
            if (mime.isNullOrBlank()) return UNKNOWN
            return entries.firstOrNull { mime in it.mimeTypes } ?: UNKNOWN
        }
    }
}

data class ImportedFile(
    val id: String,
    val bookId: String,
    val sourceUri: String,
    val localPath: String,
    val originalName: String,
    val mimeType: String?,
    val format: ReaderFormat,
    val sizeBytes: Long,
    val sha256: String?,
    val importedAt: Long,
)

sealed interface ImportResult {
    data class Success(val bookId: String, val format: ReaderFormat) : ImportResult
    data class Failure(val message: String) : ImportResult
}
