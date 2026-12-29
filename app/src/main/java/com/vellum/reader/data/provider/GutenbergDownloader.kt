package com.vellum.reader.data.provider

import android.content.Context
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.data.local.entity.ImportedFileEntity
import com.vellum.reader.data.vault.VellumVault
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability
import com.vellum.reader.domain.model.ReaderFormat
import com.vellum.reader.domain.model.SummaryLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.UUID

/** Downloads Project Gutenberg full texts so summaries open in the built-in reader. */
class GutenbergDownloader(
    private val context: Context,
    private val client: OkHttpClient,
    private val bookDao: BookDao,
    private val importedFileDao: ImportedFileDao,
    private val vault: VellumVault? = null,
    private val clock: TimeProvider = TimeProvider.Default,
) {
    suspend fun download(
        summaryId: String,
        title: String,
        author: String?,
        coverUrl: String?,
    ): String = withContext(Dispatchers.IO) {
        val gutenbergId = SummaryLinks.gutenbergId(summaryId)
            ?: throw IOException("No public-domain edition is linked to this summary.")
        val attempts = listOf(
            "https://www.gutenberg.org/ebooks/$gutenbergId.epub3.images" to ReaderFormat.EPUB,
            "https://www.gutenberg.org/cache/epub/$gutenbergId/pg$gutenbergId.txt" to ReaderFormat.TXT,
        )
        val dir = File(context.filesDir, "books").apply { mkdirs() }
        var lastError: Exception? = null
        for ((url, format) in attempts) {
            val target = vault?.uniqueDownloadTarget(title, format.extension)
                ?: File(dir, "${UUID.randomUUID()}.${format.extension}")
            try {
                client.newBuilder()
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .build()
                    .newCall(
                        Request.Builder()
                            .url(url)
                            .header("User-Agent", "Vellum/1.0 (Android)")
                            .build(),
                    )
                    .execute()
                    .use { response ->
                        val body = response.body
                        if (!response.isSuccessful || body == null) {
                            throw IOException("Project Gutenberg did not respond (${response.code}).")
                        }
                        target.outputStream().use { body.byteStream().copyTo(it) }
                    }
                if (target.length() < 1024 || !looksValid(target, format)) {
                    target.delete()
                    throw IOException("The downloaded file was not a valid ${format.name}.")
                }
                val now = clock.nowMs()
                val bookId = Book.stableId(SOURCE_ID, gutenbergId.toString())
                val book = Book(
                    id = bookId,
                    source = SOURCE_ID,
                    sourceId = gutenbergId.toString(),
                    title = title,
                    authors = listOfNotNull(author?.takeIf { it.isNotBlank() }),
                    formats = listOf(format.extension),
                    size = formatSize(target.length()),
                    coverUrl = coverUrl,
                    sourceUrl = "https://www.gutenberg.org/ebooks/$gutenbergId",
                    availability = BookAvailability(
                        metadata = true,
                        download = true,
                        locallyImported = true,
                    ),
                    license = "public_domain",
                )
                bookDao.upsert(book.toEntity(now))
                importedFileDao.upsert(
                    ImportedFileEntity(
                        id = UUID.randomUUID().toString(),
                        bookId = bookId,
                        sourceUri = url,
                        localPath = target.absolutePath,
                        originalName = "$title.${format.extension}",
                        mimeType = format.mimeTypes.firstOrNull(),
                        format = format.name,
                        sizeBytes = target.length(),
                        sha256 = null,
                        importedAt = now,
                    ),
                )
                return@withContext bookId
            } catch (e: Exception) {
                target.delete()
                lastError = e
            }
        }
        throw lastError ?: IOException("Could not download the full book.")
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

    companion object {
        const val SOURCE_ID = "gutenberg"
    }
}
