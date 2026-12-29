package com.vellum.reader.data.importfile.reader

import com.vellum.reader.domain.model.ReaderChapter
import com.vellum.reader.domain.model.ReaderDocument
import com.vellum.reader.domain.model.ReaderFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.util.zip.ZipFile

/**
 * EPUB 2/3 parser: container.xml → OPF → spine → XHTML chapters.
 * Extracts text paragraphs and headings; images are skipped in the text flow.
 */
class EpubReaderEngine(
    private val coversDir: File,
) : ReaderEngine {

    override val format: ReaderFormat = ReaderFormat.EPUB

    override suspend fun extractMetadata(source: BookSource): ExtractedMetadata? = withContext(Dispatchers.IO) {
        runCatching {
            ZipFile(source.localPath).use { zip ->
                val opfPath = findOpfPath(zip) ?: return@use null
                val opf = parseXml(zip, opfPath) ?: return@use null
                val metadata = opf.selectFirst("metadata")
                val title = metadata?.children()
                    ?.firstOrNull { it.tagName().substringAfter(':').equals("title", true) }
                    ?.text()?.trim()?.takeIf { it.isNotEmpty() }
                val authors = metadata?.children()
                    ?.filter { it.tagName().substringAfter(':').equals("creator", true) }
                    ?.map { it.text().trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
                val language = metadata?.children()
                    ?.firstOrNull { it.tagName().substringAfter(':').equals("language", true) }
                    ?.text()?.trim()?.takeIf { it.isNotEmpty() }
                val description = metadata?.children()
                    ?.firstOrNull { it.tagName().substringAfter(':').equals("description", true) }
                    ?.text()?.trim()?.takeIf { it.isNotEmpty() }
                val coverPath = extractCover(zip, opf, opfPath, source.bookId)
                ExtractedMetadata(
                    title = title,
                    authors = authors,
                    language = language,
                    description = description,
                    coverPath = coverPath,
                )
            }
        }.getOrNull()
    }

    override suspend fun loadDocument(source: BookSource): ReaderDocument = withContext(Dispatchers.IO) {
        ZipFile(source.localPath).use { zip ->
            val opfPath = findOpfPath(zip) ?: throw IOException("EPUB is missing its package document.")
            val opf = parseXml(zip, opfPath) ?: throw IOException("EPUB package document is unreadable.")
            val baseDir = opfPath.substringBeforeLast('/', "")
            val metadata = opf.selectFirst("metadata")
            val title = metadata?.children()
                ?.firstOrNull { it.tagName().substringAfter(':').equals("title", true) }
                ?.text()?.trim()?.takeIf { it.isNotEmpty() } ?: "Untitled"
            val author = metadata?.children()
                ?.filter { it.tagName().substringAfter(':').equals("creator", true) }
                ?.map { it.text().trim() }
                ?.filter { it.isNotEmpty() }
                ?.joinToString(", ")
                ?.takeIf { it.isNotEmpty() }

            val manifest = mutableMapOf<String, EpubItem>()
            opf.select("manifest > item").forEach { item ->
                val id = item.attr("id")
                val href = item.attr("href")
                if (id.isNotBlank() && href.isNotBlank()) {
                    manifest[id] = EpubItem(
                        href = href,
                        mediaType = item.attr("media-type"),
                        properties = item.attr("properties"),
                    )
                }
            }

            val chapters = mutableListOf<ReaderChapter>()
            opf.select("spine > itemref").forEach { itemref ->
                val item = manifest[itemref.attr("idref")] ?: return@forEach
                if (item.mediaType !in TEXT_MEDIA_TYPES) return@forEach
                // Never treat the generated navigation / table-of-contents document as a chapter.
                if (item.properties.split(' ').any { it.equals("nav", ignoreCase = true) }) return@forEach
                if (TOC_HREF.matches(item.href.lowercase())) return@forEach
                val entryPath = resolvePath(baseDir, item.href)
                val entry = zip.getEntry(entryPath)
                    ?: zip.getEntry(entryPath.replace("%20", " "))
                    ?: return@forEach
                val html = zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
                val doc = Jsoup.parse(html)
                doc.select("script, style").remove()
                val heading = doc.selectFirst("h1, h2, h3")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                val chapterTitle = heading ?: "Section ${chapters.size + 1}"
                // Keep every paragraph exactly as the book has it; the reader drops the first
                // paragraph only when it duplicates the chapter heading it renders itself.
                val paragraphs = extractParagraphs(doc)
                if (paragraphs.isNotEmpty()) {
                    chapters += ReaderChapter(
                        id = "ch-${chapters.size}",
                        title = chapterTitle,
                        paragraphs = paragraphs,
                        hasHeading = heading != null,
                    )
                }
            }
            if (chapters.isEmpty()) throw IOException("EPUB has no readable text.")
            ReaderDocument(
                title = title,
                author = author,
                format = format,
                chapters = chapters,
                localPath = source.localPath,
            )
        }
    }

    private fun findOpfPath(zip: ZipFile): String? {
        val container = zip.getEntry("META-INF/container.xml") ?: return null
        val xml = zip.getInputStream(container).use { it.readBytes().toString(Charsets.UTF_8) }
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        return doc.select("rootfile").firstOrNull()?.attr("full-path")?.takeIf { it.isNotBlank() }
    }

    private fun parseXml(zip: ZipFile, path: String): Document? {
        val entry = zip.getEntry(path) ?: return null
        return zip.getInputStream(entry).use { Jsoup.parse(it, null, "", Parser.xmlParser()) }
    }

    private fun extractParagraphs(doc: Document): List<String> {
        val blocks = doc.select("p, h1, h2, h3, h4, h5, h6, li, blockquote, pre")
        val paragraphs = blocks.map { it.text().trim() }.filter { it.isNotEmpty() }
        if (paragraphs.isNotEmpty()) return paragraphs
        return doc.body()?.text()?.trim()?.takeIf { it.isNotEmpty() }?.let { listOf(it) }.orEmpty()
    }

    private fun extractCover(zip: ZipFile, opf: Document, opfPath: String, bookId: String): String? {
        val baseDir = opfPath.substringBeforeLast('/', "")
        val coverItem = opf.select("manifest > item").firstOrNull { item ->
            item.attr("properties").split(' ').contains("cover-image") ||
                item.attr("id").equals("cover", true) ||
                item.attr("id").startsWith("cover-image", true)
        } ?: return null
        if (!coverItem.attr("media-type").startsWith("image/")) return null
        val entryPath = resolvePath(baseDir, coverItem.attr("href"))
        val entry = zip.getEntry(entryPath) ?: return null
        val extension = entryPath.substringAfterLast('.', "jpg").lowercase().takeIf { it in IMAGE_EXTENSIONS } ?: "jpg"
        return runCatching {
            coversDir.mkdirs()
            val target = File(coversDir, "$bookId.$extension")
            zip.getInputStream(entry).use { input -> target.outputStream().use { output -> input.copyTo(output) } }
            target.absolutePath
        }.getOrNull()
    }

    private fun resolvePath(baseDir: String, href: String): String {
        val decoded = runCatching { URLDecoder.decode(href, "UTF-8") }.getOrDefault(href).substringBefore('#')
        val combined = if (baseDir.isBlank()) decoded else "$baseDir/$decoded"
        val stack = ArrayDeque<String>()
        for (part in combined.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    private data class EpubItem(
        val href: String,
        val mediaType: String,
        val properties: String,
    )

    companion object {
        private val TEXT_MEDIA_TYPES = setOf("application/xhtml+xml", "text/html", "application/xml")
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif")
        private val TOC_HREF = Regex("(^|/)(nav|toc|contents)[^/]*\\.(x?html?|xml)$")
    }
}
