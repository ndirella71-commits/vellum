package com.vellum.reader.data.importfile.reader

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.vellum.reader.domain.model.ReaderDocument
import com.vellum.reader.domain.model.ReaderFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** PDF engine backed by the platform PdfRenderer. Page rendering happens in the reader UI. */
class PdfReaderEngine : ReaderEngine {
    override val format: ReaderFormat = ReaderFormat.PDF

    override suspend fun extractMetadata(source: BookSource): ExtractedMetadata? = withContext(Dispatchers.IO) {
        runCatching { ExtractedMetadata(pageCount = pageCount(source.localPath)) }.getOrNull()
    }

    override suspend fun loadDocument(source: BookSource): ReaderDocument = withContext(Dispatchers.IO) {
        val pages = pageCount(source.localPath) ?: throw IOException("Could not open the PDF.")
        ReaderDocument(
            title = File(source.localPath).nameWithoutExtension,
            author = null,
            format = format,
            pageCount = pages,
            localPath = source.localPath,
        )
    }

    private fun pageCount(path: String): Int? = runCatching {
        ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer -> renderer.pageCount }
        }
    }.getOrNull()
}
