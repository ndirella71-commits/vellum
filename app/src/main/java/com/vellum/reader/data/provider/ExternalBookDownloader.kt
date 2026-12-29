package com.vellum.reader.data.provider

import android.content.Context
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.AuthorDao
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.data.local.entity.ImportedFileEntity
import com.vellum.reader.data.provider.zlib.DownloadResult
import com.vellum.reader.data.provider.zlib.ZlibConstants
import com.vellum.reader.data.vault.VellumVault
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.ReaderFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Downloads a book file from any free provider (Z-Library, LibGen, Project Gutenberg) into the
 * Vellum folder and attaches it to the book record the user is viewing. Also supports a
 * cache-only "quick read" that never marks the book as downloaded.
 */
class ExternalBookDownloader(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val bookDao: BookDao,
    private val authorDao: AuthorDao,
    private val importedFileDao: ImportedFileDao,
    private val vault: VellumVault? = null,
    private val clock: TimeProvider = TimeProvider.Default,
) {
    suspend fun download(
        book: Book,
        providerId: String,
        urls: List<Pair<String, String>>,
        headers: Map<String, String> = emptyMap(),
        onProgress: (Float) -> Unit = {},
    ): DownloadResult = withContext(Dispatchers.IO) {
        stream(book, providerId, urls, headers, quickRead = false, onProgress = onProgress)
    }

    suspend fun quickRead(
        book: Book,
        providerId: String,
        urls: List<Pair<String, String>>,
        headers: Map<String, String> = emptyMap(),
        onProgress: (Float) -> Unit = {},
    ): DownloadResult = withContext(Dispatchers.IO) {
        stream(book, providerId, urls, headers, quickRead = true, onProgress = onProgress)
    }

    private suspend fun stream(
        book: Book,
        providerId: String,
        urls: List<Pair<String, String>>,
        headers: Map<String, String>,
        quickRead: Boolean,
        onProgress: (Float) -> Unit,
    ): DownloadResult {
        val fallbackDir = File(context.filesDir, "books").apply { mkdirs() }
        val cacheDir = File(context.cacheDir, "quickread").apply { mkdirs() }
        var lastError = "Download failed."
        for ((url, extension) in urls) {
            val ext = extension.lowercase().ifBlank { "epub" }
            val target = if (quickRead) {
                File(cacheDir, "${UUID.randomUUID()}.$ext")
            } else {
                vault?.uniqueDownloadTarget(book.title, ext)
                    ?: File(fallbackDir, "${UUID.randomUUID()}.$ext")
            }
            try {
                val builder = Request.Builder()
                    .url(url)
                    .header(ZlibConstants.HEADER_USER_AGENT, ZlibConstants.USER_AGENT_MOBILE)
                    .header("Accept", "*/*")
                headers.forEach { (name, value) -> builder.header(name, value) }
                val client = httpClient.newBuilder()
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .callTimeout(180, TimeUnit.SECONDS)
                    .connectTimeout(20, TimeUnit.SECONDS)
                    .readTimeout(180, TimeUnit.SECONDS)
                    .build()
                var copied = 0L
                client.newCall(builder.get().build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Download failed (HTTP ${response.code}).")
                    val contentType = response.header("Content-Type").orEmpty()
                    val peek = response.peekBody(512).string().trimStart()
                    if (contentType.contains("text/html", ignoreCase = true) || peek.startsWith("<")) {
                        throw IOException("The provider refused the download (login or daily limit required).")
                    }
                    val body = response.body ?: throw IOException("Empty download response.")
                    val total = body.contentLength().takeIf { it > 0L }
                    body.byteStream().use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                copied += read
                                if (total != null) onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                if (copied < 256L) throw IOException("The downloaded file was empty.")

                val format = ReaderFormat.fromFileName("book.$ext")
                val now = clock.nowMs()
                val existing = bookDao.getById(book.id)
                val updated = book.copy(
                    formats = listOf(ext),
                    size = formatSize(target.length()),
                    availability = book.availability.copy(
                        locallyImported = if (quickRead) book.availability.locallyImported else true,
                        download = true,
                    ),
                )
                val entity = updated.toEntity(now).let { e ->
                    if (existing == null) {
                        e
                    } else {
                        e.copy(
                            locallyImported = if (quickRead) existing.locallyImported else true,
                            readUrl = e.readUrl ?: existing.readUrl,
                            sourceUrl = e.sourceUrl ?: existing.sourceUrl,
                            createdAt = existing.createdAt,
                            updatedAt = now,
                        )
                    }
                }
                bookDao.upsert(entity)
                authorDao.upsertAll(updated.toAuthorEntities())
                authorDao.upsertCrossRefs(updated.toAuthorRefs())
                importedFileDao.upsert(
                    ImportedFileEntity(
                        id = if (quickRead) "quickread:${book.id}" else "provider:$providerId:${book.id}",
                        bookId = book.id,
                        sourceUri = if (quickRead) "quickread:$providerId" else "provider:$providerId",
                        localPath = target.absolutePath,
                        originalName = "${book.title}.$ext",
                        mimeType = format.mimeTypes.firstOrNull(),
                        format = format.name,
                        sizeBytes = target.length(),
                        sha256 = null,
                        importedAt = now,
                    ),
                )
                onProgress(1f)
                return DownloadResult.Success(target.absolutePath, format)
            } catch (e: Exception) {
                target.delete()
                lastError = e.message ?: lastError
            }
        }
        return DownloadResult.Failure(lastError, retryable = true)
    }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}
