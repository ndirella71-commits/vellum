package com.vellum.reader.data.provider.zlib

import android.content.Context
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.AuthorDao
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.data.local.entity.ImportedFileEntity
import com.vellum.reader.data.vault.VellumVault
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
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface DownloadResult {
    data class Success(val localPath: String, val format: ReaderFormat) : DownloadResult
    data class Failure(
        val message: String,
        val needsLogin: Boolean = false,
        val retryable: Boolean = true,
    ) : DownloadResult
}

/**
 * Device-side Z-Library download: resolve the IP-bound link, fetch it immediately from this
 * device, store the bytes in app-managed storage, and record only the path in Room.
 * A 404/403/410 on the file link re-resolves once; the link itself is never cached or reused.
 */
class ZlibDownloadManager(
    private val context: Context,
    private val provider: ZlibProvider,
    private val store: ZlibSessionStore,
    private val appUserIdProvider: suspend () -> String,
    private val bookDao: BookDao,
    private val authorDao: AuthorDao,
    private val importedFileDao: ImportedFileDao,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val vault: VellumVault? = null,
    private val anonymousQuota: ZlibAnonymousQuota? = null,
    private val clock: TimeProvider = TimeProvider.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun download(book: Book, onProgress: (Float) -> Unit = {}): DownloadResult =
        downloadInternal(book, onProgress, quickRead = false)

    /**
     * "Read externally" path for a non-downloaded Z-Library book: fetch the EAPI /file link into
     * an app cache file and register it only for reading (not in the Vellum library or folder).
     * The download quota is still consumed because Z-Library counts every /file fetch.
     */
    suspend fun readToCache(book: Book, onProgress: (Float) -> Unit = {}): DownloadResult =
        downloadInternal(book, onProgress, quickRead = true)

    private suspend fun downloadInternal(
        book: Book,
        onProgress: (Float) -> Unit,
        quickRead: Boolean,
    ): DownloadResult =
        withContext(ioDispatcher) {
            val (id, hash) = splitSourceId(book.sourceId)
                ?: return@withContext DownloadResult.Failure(
                    "This record is missing its Z-Library reference.",
                    retryable = false,
                )
            val extension = book.formats.firstOrNull()?.lowercase()?.takeIf { it in SUPPORTED_EXTENSIONS } ?: "epub"
            val format = ReaderFormat.fromFileName("book.$extension")
            val booksDir = File(context.filesDir, "books").apply { mkdirs() }
            val cacheDir = File(context.cacheDir, "quickread").apply { mkdirs() }

            var savedFile: File? = null
            var savedBytes = 0L
            var savedSha256 = ""
            var lastFailure: DownloadResult.Failure? = null

            for (attempt in 0 until 2) {
                val request = try {
                    provider.downloadRequest(id, hash)
                } catch (e: ZlibQuotaExceededException) {
                    return@withContext DownloadResult.Failure(
                        ZlibConstants.QUOTA_EXHAUSTED_MESSAGE,
                        retryable = false,
                    )
                } catch (e: ZlibAuthException) {
                    return@withContext DownloadResult.Failure(
                        e.message ?: "Z-Library session expired.",
                        needsLogin = true,
                        retryable = false,
                    )
                } catch (e: Exception) {
                    return@withContext DownloadResult.Failure(
                        e.message ?: "Could not resolve the download link.",
                        retryable = true,
                    )
                }

                val file = if (quickRead) {
                    File(cacheDir, "${UUID.randomUUID()}.$extension")
                } else {
                    vault?.uniqueDownloadTarget(book.title, extension)
                        ?: File(booksDir, "${UUID.randomUUID()}.$extension")
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var copied = 0L
                var expired = false
                var refusedHtml = false
                try {
                    val requestBuilder = Request.Builder()
                        .url(request.url)
                        .header(ZlibConstants.HEADER_USER_AGENT, ZlibConstants.USER_AGENT_MOBILE)
                    request.headers.forEach { (name, value) -> requestBuilder.header(name, value) }
                    httpClient.newBuilder()
                        .callTimeout(180, TimeUnit.SECONDS)
                        .connectTimeout(20, TimeUnit.SECONDS)
                        .readTimeout(180, TimeUnit.SECONDS)
                        .build()
                        .newCall(requestBuilder.get().build())
                        .execute()
                        .use { response ->
                            if (response.code == 404 || response.code == 403 || response.code == 410) {
                                expired = true
                                return@use
                            }
                            if (!response.isSuccessful) throw IOException("Download failed (HTTP ${response.code}).")
                            val contentType = response.header("Content-Type").orEmpty()
                            val peek = response.peekBody(256).string().trimStart()
                            if (contentType.contains("text/html", ignoreCase = true) || peek.startsWith("<")) {
                                refusedHtml = true
                                return@use
                            }
                            val body = response.body ?: throw IOException("Empty download response.")
                            val total = body.contentLength().takeIf { it > 0L }
                            body.byteStream().use { input ->
                                file.outputStream().use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        output.write(buffer, 0, read)
                                        digest.update(buffer, 0, read)
                                        copied += read
                                        if (total != null) {
                                            onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                                        }
                                    }
                                }
                            }
                        }
                } catch (e: Exception) {
                    file.delete()
                    return@withContext DownloadResult.Failure(
                        e.message ?: "Download failed.",
                        retryable = true,
                    )
                }

                if (refusedHtml) {
                    file.delete()
                    return@withContext DownloadResult.Failure(
                        "Z-Library refused the free download (daily limit reached or login required). Sign in for your personal quota or use Read externally.",
                        needsLogin = true,
                        retryable = false,
                    )
                }
                if (expired) {
                    file.delete()
                    lastFailure = DownloadResult.Failure(
                        "The download link expired. Try again to get a fresh link.",
                        retryable = true,
                    )
                    if (attempt == 0) continue
                    return@withContext lastFailure
                }
                if (copied == 0L) {
                    file.delete()
                    return@withContext DownloadResult.Failure(
                        "The downloaded file was empty.",
                        retryable = true,
                    )
                }
                savedFile = file
                savedBytes = copied
                savedSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                break
            }

            val target = savedFile ?: return@withContext (
                lastFailure ?: DownloadResult.Failure("Download failed.", retryable = true)
            )
            val now = clock.nowMs()
            val updated = book.copy(
                formats = listOf(extension),
                size = formatSize(savedBytes),
                sha256 = book.sha256 ?: savedSha256,
                availability = if (quickRead) {
                    book.availability.copy(download = true)
                } else {
                    book.availability.copy(locallyImported = true, download = true)
                },
            )
            bookDao.upsert(updated.toEntity(now))
            authorDao.upsertAll(updated.toAuthorEntities())
            authorDao.upsertCrossRefs(updated.toAuthorRefs())
            importedFileDao.upsert(
                ImportedFileEntity(
                    id = if (quickRead) "quickread:${book.id}" else UUID.randomUUID().toString(),
                    bookId = book.id,
                    sourceUri = if (quickRead) "zlib:quickread" else "zlib",
                    localPath = target.absolutePath,
                    originalName = "${book.title}.$extension",
                    mimeType = format.mimeTypes.firstOrNull(),
                    format = format.name,
                    sizeBytes = savedBytes,
                    sha256 = savedSha256,
                    importedAt = now,
                ),
            )
            // Count the completed download against the signed-in session budget, or the local
            // anonymous (no-login) free allowance when there is no active session.
            val activeSession = store.load(appUserIdProvider())?.takeIf { !it.isExpired }
            if (activeSession != null) {
                store.update(appUserIdProvider()) { session ->
                    session.copy(downloadsUsed = session.downloadsUsed + 1)
                }
            } else {
                anonymousQuota?.increment()
            }
            onProgress(1f)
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
