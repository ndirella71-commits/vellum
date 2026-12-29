package com.vellum.reader.data.provider

import android.content.Context
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.data.local.entity.ImportedFileEntity
import com.vellum.reader.data.vault.VellumVault
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.ReaderFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.UUID

/**
 * Downloads a freely readable Internet Archive file into app-managed storage so the built-in
 * reader can open it. Lend-only items are refused with a clear message.
 */
class ArchiveDownloader(
    private val context: Context,
    private val client: OkHttpClient,
    private val bookDao: BookDao,
    private val importedFileDao: ImportedFileDao,
    private val vault: VellumVault? = null,
    private val clock: TimeProvider = TimeProvider.Default,
) {
    suspend fun download(book: Book, identifier: String) = withContext(Dispatchers.IO) {
        val meta = JSONObject(fetch("https://archive.org/metadata/$identifier"))
        if (meta.optJSONObject("metadata")?.optString("access-restricted-item") == "true") {
            throw IOException("This title is lend-only on Internet Archive.")
        }
        val (name, format) = pickFile(meta)
            ?: throw IOException("No downloadable EPUB, PDF, TXT or CBZ file for this title.")
        val url = "https://archive.org/download".toHttpUrl().newBuilder()
            .addPathSegment(identifier)
            .addPathSegments(name)
            .build()
        val dir = File(context.filesDir, "books").apply { mkdirs() }
        val target = vault?.uniqueDownloadTarget(book.title, format.extension)
            ?: File(dir, "${UUID.randomUUID()}.${format.extension}")
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful || body == null) throw IOException("Download failed (${response.code}).")
                target.outputStream().use { body.byteStream().copyTo(it) }
            }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        if (target.length() == 0L || !looksValid(target, format)) {
            target.delete()
            throw IOException("The downloaded file was not a valid ${format.name}.")
        }
        val now = clock.nowMs()
        bookDao.upsert(
            book.copy(
                formats = listOf(format.extension),
                size = formatSize(target.length()),
                availability = book.availability.copy(locallyImported = true, download = true),
            ).toEntity(now),
        )
        importedFileDao.upsert(
            ImportedFileEntity(
                id = UUID.randomUUID().toString(),
                bookId = book.id,
                sourceUri = url.toString(),
                localPath = target.absolutePath,
                originalName = name,
                mimeType = format.mimeTypes.firstOrNull(),
                format = format.name,
                sizeBytes = target.length(),
                sha256 = null,
                importedAt = now,
            ),
        )
    }

    /** Finds an open, downloadable Internet Archive item matching a title/author. */
    suspend fun findOpenIdentifier(title: String, author: String?): String? = withContext(Dispatchers.IO) {
        val query = buildString {
            append("title:(").append(title.replace("\"", " ").trim()).append(")")
            if (!author.isNullOrBlank()) {
                append(" AND creator:(").append(author.replace("\"", " ").trim()).append(")")
            }
            append(" AND mediatype:texts")
        }
        val url = "https://archive.org/advancedsearch.php?q=${URLEncoder.encode(query, "UTF-8")}" +
            "&fl[]=identifier&rows=8&page=1&output=json&sort[]=downloads+desc"
        val body = runCatching { fetch(url) }.getOrNull() ?: return@withContext null
        val docs = runCatching {
            JSONObject(body).optJSONObject("response")?.optJSONArray("docs")
        }.getOrNull() ?: return@withContext null
        for (index in 0 until docs.length()) {
            val identifier = docs.optJSONObject(index)?.optString("identifier").orEmpty()
            if (identifier.isBlank()) continue
            val meta = runCatching { JSONObject(fetch("https://archive.org/metadata/$identifier")) }.getOrNull()
                ?: continue
            if (meta.optJSONObject("metadata")?.optString("access-restricted-item") == "true") continue
            if (pickFile(meta) != null) return@withContext identifier
        }
        null
    }

    private fun pickFile(meta: JSONObject): Pair<String, ReaderFormat>? {
        val files = meta.optJSONArray("files") ?: return null
        data class Candidate(val name: String, val format: ReaderFormat, val size: Long)

        val candidates = (0 until files.length())
            .mapNotNull { files.optJSONObject(it) }
            .filter { it.optString("private") != "true" }
            .mapNotNull { file ->
                val name = file.optString("name")
                val format = ReaderFormat.fromFileName(name)
                if (name.isBlank() || format !in PREFERRED_FORMATS) return@mapNotNull null
                Candidate(name, format, file.optString("size").toLongOrNull() ?: 0L)
            }
        // Internet Archive items often bundle a short introduction/summary PDF next to the real
        // book. Drop those decoys and take the largest remaining book file.
        val good = candidates.filter { !JUNK_FILE_NAME.containsMatchIn(it.name) }
        val pool = if (good.isNotEmpty()) good else candidates
        val best = pool.maxByOrNull { it.size } ?: return null
        return best.name to best.format
    }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }

    private fun looksValid(file: File, format: ReaderFormat): Boolean {
        val header = ByteArray(512)
        val read = file.inputStream().use { it.read(header) }
        if (read <= 0) return false
        val text = String(header, 0, read, Charsets.ISO_8859_1).trimStart()
        return when (format) {
            ReaderFormat.EPUB, ReaderFormat.CBZ -> text.startsWith("PK")
            ReaderFormat.PDF -> text.startsWith("%PDF")
            ReaderFormat.TXT -> !text.startsWith("<!DOCTYPE", ignoreCase = true) &&
                !text.startsWith("<html", ignoreCase = true)
            else -> true
        }
    }

    private fun fetch(url: String): String =
        client.newCall(Request.Builder().url(url).build()).execute().use {
            if (!it.isSuccessful) throw IOException("Internet Archive did not respond (${it.code}).")
            it.body?.string() ?: throw IOException("Empty response.")
        }

    companion object {
        private val PREFERRED_FORMATS = setOf(
            ReaderFormat.EPUB,
            ReaderFormat.PDF,
            ReaderFormat.TXT,
            ReaderFormat.CBZ,
        )
        private val JUNK_FILE_NAME = Regex(
            "(summary|introduction|preview|sample|excerpt|cover|metadata|thumb|small|medium|" +
                "_chocr|_hocr|scandata|abbyy|djvu\\.xml|_page_numbers|_jp2)",
            RegexOption.IGNORE_CASE,
        )
    }
}
