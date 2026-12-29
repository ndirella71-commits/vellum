package com.vellum.reader.data.provider.zlib

import android.content.Context
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.AuthorDao
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.data.local.entity.ImportedFileEntity
import com.vellum.reader.data.provider.toAuthorEntities
import com.vellum.reader.data.provider.toAuthorRefs
import com.vellum.reader.data.provider.toEntity
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.ReaderFormat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface DownloadResult {
    data class Success(val localPath: String, val format: ReaderFormat) : DownloadResult
    data class Failure(val message: String, val needsLogin: Boolean = false) : DownloadResult
}

/**
 * Device-side Z-Library download: resolve the IP-bound link, fetch it immediately from this
 * device, store the bytes in app-managed storage, and record only the path in Room.
 */
class ZlibDownloadManager(
    private val context: Context,
    private val provider: ZlibProvider,
    private val bookDao: BookDao,
    private val authorDao: AuthorDao,
    private val importedFileDao: ImportedFileDao,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val clock: TimeProvider = TimeProvider.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun download(book: Book): DownloadResult = withContext(ioDispatcher) {
        val (id, hash) = splitSourceId(book.sourceId)
            ?: return@withContext DownloadResult.Failure("This record is missing its Z-Library reference.")

        val link = try {
            provider.downloadUrl(id, hash)
        } catch (e: ZlibQuotaExceededException) {
            return@withContext DownloadResult.Failure(ZlibConstants.QUOTA_EXHAUSTED_MESSAGE)
        } catch (e: ZlibAuthException) {
            return@withContext DownloadResult.Failure(
                e.message ?: "Z-Library session expired.",
                needsLogin = true,
            )
        } catch (e: Exception) {
            return@withContext DownloadResult.Failure(e.message ?: "Could not resolve the download link.")
        }

        val extension = book.formats.firstOrNull()?.lowercase()?.takeIf { it in SUPPORTED_EXTENSIONS } ?: "epub"
        val format = ReaderFormat.fromFileName("book.$extension")
        val booksDir = File(context.filesDir, "books").apply { mkdirs() }
        val target = File(booksDir, "${UUID.randomUUID()}.$extension")
        val digest = MessageDigest.getInstance("SHA-256")
        var bytes = 0L
        try {
            val request = Request.Builder()
                .url(link)
                .header("User-Agent", ZlibConstants.USER_AGENT_MOBILE)
                .get()
                .build()
            httpClient.newBuilder()
                .callTimeout(120, TimeUnit.SECONDS)
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .build()
                .newCall(request)
                .execute()
                .use { response ->
                    if (!response.isSuccessful) {
                        target.delete()
                        return@withContext DownloadResult.Failure("Download failed (HTTP ${response.code}).")
                    }
                    val body = response.body
                    if (body == null) {
                        target.delete()
                        return@withContext DownloadResult.Failure("Empty download response.")
                    }
                    body.byteStream().use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                bytes += read
                            }
                        }
                    }
                }
        } catch (e: Exception) {
            target.delete()
            return@withContext DownloadResult.Failure(e.message ?: "Download failed.")
        }
        if (bytes == 0L) {
            target.delete()
            return@withContext DownloadResult.Failure("The downloaded file was empty.")
        }

        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
        val now = clock.nowMs()
        val updated = book.copy(
            formats = listOf(extension),
            size = formatSize(bytes),
            sha256 = book.sha256 ?: sha256,
            availability = book.availability.copy(locallyImported = true),
        )
        bookDao.upsert(updated.toEntity(now))
        authorDao.upsertAll(updated.toAuthorEntities())
        authorDao.upsertCrossRefs(updated.toAuthorRefs())
        importedFileDao.upsert(
            ImportedFileEntity(
                id = UUID.randomUUID().toString(),
                bookId = book.id,
                sourceUri = "zlib",
                localPath = target.absolutePath,
                originalName = "${book.title}.$extension",
                mimeType = null,
                format = format.name,
                sizeBytes = bytes,
                sha256 = sha256,
                importedAt = now,
            ),
        )
        DownloadResult.Success(localPath = target.absolutePath, format = format)
    }

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf("epub", "pdf", "txt", "cbz", "cbr", "mobi")

        fun splitSourceId(sourceId: String): Pair<String, String>? {
            val index = sourceId.indexOf(':')
            if (index <= 0 || index >= sourceId.length - 1) return null
            return sourceId.substring(0, index) to sourceId.substring(index + 1)
        }

        private fun formatSize(bytes: Long): String = when {
            bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
