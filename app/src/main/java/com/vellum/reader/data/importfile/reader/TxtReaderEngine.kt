package com.vellum.reader.data.importfile.reader

import com.vellum.reader.domain.model.ReaderChapter
import com.vellum.reader.domain.model.ReaderDocument
import com.vellum.reader.domain.model.ReaderFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Plain-text reader: splits on chapter headings and blank-line paragraphs. */
class TxtReaderEngine : ReaderEngine {
    override val format: ReaderFormat = ReaderFormat.TXT

    override suspend fun extractMetadata(source: BookSource): ExtractedMetadata? = withContext(Dispatchers.IO) {
        val text = readText(source.localPath) ?: return@withContext null
        val firstLine = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
        ExtractedMetadata(title = firstLine?.takeIf { it.length in 2..80 })
    }

    override suspend fun loadDocument(source: BookSource): ReaderDocument = withContext(Dispatchers.IO) {
        val text = readText(source.localPath) ?: throw IOException("Could not read the text file.")
        ReaderDocument(
            title = File(source.localPath).nameWithoutExtension,
            author = null,
            format = format,
            chapters = splitChapters(text),
            localPath = source.localPath,
        )
    }

    private fun readText(path: String): String? =
        runCatching { File(path).readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun splitChapters(text: String): List<ReaderChapter> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val heading = Regex("^(chapter|part|book|prologue|epilogue)\\b.*$", RegexOption.IGNORE_CASE)
        val chapters = mutableListOf<ReaderChapter>()
        var currentTitle = "Text"
        var currentHasHeading = false
        val paragraphs = mutableListOf<String>()
        val buffer = StringBuilder()

        fun flushParagraph() {
            val paragraph = buffer.toString().trim()
            if (paragraph.isNotEmpty()) paragraphs += paragraph
            buffer.clear()
        }

        fun flushChapter() {
            flushParagraph()
            if (paragraphs.isNotEmpty()) {
                chapters += ReaderChapter(
                    id = "ch-${chapters.size}",
                    title = currentTitle,
                    paragraphs = paragraphs.toList(),
                    hasHeading = currentHasHeading,
                )
                paragraphs.clear()
            }
            currentTitle = "Text"
            currentHasHeading = false
        }

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                flushParagraph()
                continue
            }
            if (trimmed.length <= 80 && heading.matches(trimmed)) {
                flushChapter()
                currentTitle = trimmed
                currentHasHeading = true
                continue
            }
            if (buffer.isNotEmpty()) buffer.append(' ')
            buffer.append(trimmed)
        }
        flushChapter()
        if (chapters.isEmpty()) {
            chapters += ReaderChapter(id = "ch-0", title = "Text", paragraphs = listOf(text.trim()))
        }
        return chapters
    }
}
