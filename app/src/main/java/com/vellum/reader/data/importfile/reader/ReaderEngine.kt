package com.vellum.reader.data.importfile.reader

import com.vellum.reader.domain.model.ReaderDocument
import com.vellum.reader.domain.model.ReaderFormat

/** A local file ready to be opened by a format-specific engine. */
data class BookSource(
    val bookId: String,
    val localPath: String,
    val format: ReaderFormat,
    val mimeType: String? = null,
)

data class ExtractedMetadata(
    val title: String? = null,
    val authors: List<String> = emptyList(),
    val language: String? = null,
    val description: String? = null,
    val coverPath: String? = null,
    val pageCount: Int? = null,
)

/** Rendering-engine abstraction. Each format supplies its own parser. */
interface ReaderEngine {
    val format: ReaderFormat
    suspend fun extractMetadata(source: BookSource): ExtractedMetadata?
    suspend fun loadDocument(source: BookSource): ReaderDocument
}

class ReaderEngineRegistry(initial: List<ReaderEngine> = emptyList()) {
    private val enginesByFormat = LinkedHashMap<ReaderFormat, ReaderEngine>().apply {
        initial.forEach { put(it.format, it) }
    }

    fun register(engine: ReaderEngine) {
        enginesByFormat[engine.format] = engine
    }

    fun engineFor(format: ReaderFormat): ReaderEngine? = enginesByFormat[format]

    fun supportedFormats(): Set<ReaderFormat> = enginesByFormat.keys
}
