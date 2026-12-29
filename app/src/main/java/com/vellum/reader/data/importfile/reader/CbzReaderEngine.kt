package com.vellum.reader.data.importfile.reader

import com.vellum.reader.domain.model.ReaderDocument
import com.vellum.reader.domain.model.ReaderFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** CBZ (comic archive) engine: ordered image entries rendered page by page. */
class CbzReaderEngine : ReaderEngine {
    override val format: ReaderFormat = ReaderFormat.CBZ

    override suspend fun extractMetadata(source: BookSource): ExtractedMetadata? = withContext(Dispatchers.IO) {
        runCatching { ExtractedMetadata(pageCount = imageEntries(source.localPath).size) }.getOrNull()
    }

    override suspend fun loadDocument(source: BookSource): ReaderDocument = withContext(Dispatchers.IO) {
        val pages = imageEntries(source.localPath).size
        if (pages == 0) throw IOException("This CBZ contains no readable images.")
        ReaderDocument(
            title = File(source.localPath).nameWithoutExtension,
            author = null,
            format = format,
            pageCount = pages,
            localPath = source.localPath,
        )
    }

    companion object {
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

        fun imageEntries(path: String): List<String> = runCatching {
            ZipFile(path).use { zip ->
                zip.entries().asSequence()
                    .filter { !it.isDirectory && it.name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS }
                    .map { it.name }
                    .sortedBy { it.lowercase() }
                    .toList()
            }
        }.getOrDefault(emptyList())
    }
}
