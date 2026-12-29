package com.vellum.reader.data.provider

import android.content.Context
import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.data.provider.zlib.DownloadResult
import com.vellum.reader.data.provider.zlib.ZlibAnonymousQuota
import com.vellum.reader.data.provider.zlib.ZlibAuthException
import com.vellum.reader.data.provider.zlib.ZlibConstants
import com.vellum.reader.data.provider.zlib.ZlibDownloadManager
import com.vellum.reader.data.provider.zlib.ZlibProvider
import com.vellum.reader.data.provider.zlib.ZlibQuotaExceededException
import com.vellum.reader.data.provider.zlib.ZlibSessionStore
import com.vellum.reader.domain.model.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class SourceState { AVAILABLE, DOWNLOADED }

/** One free provider row on the book detail screen. */
data class BookSource(
    val providerId: String,
    val providerName: String,
    val state: SourceState = SourceState.AVAILABLE,
    val format: String? = null,
    val size: String? = null,
    val zlibId: String? = null,
    val zlibHash: String? = null,
    val downloadUrl: String? = null,
    val downloadHeaders: Map<String, String> = emptyMap(),
    val fallbackUrl: String? = null,
    val fallbackFormat: String? = null,
    val archiveIdentifier: String? = null,
    val readUrl: String? = null,
)

sealed interface SourceActionResult {
    data class Downloaded(val localPath: String) : SourceActionResult
    data class Failure(val message: String, val needsLogin: Boolean = false) : SourceActionResult
    data class OpenNative(val bookId: String) : SourceActionResult
    data class OpenWeb(val url: String, val title: String, val bookId: String?) : SourceActionResult
}

/**
 * Resolves one selected book (title, author, ISBN…) against every free provider and exposes
 * per-provider Download / Read actions. Z-Library is always listed first.
 */
class BookSourceRepository(
    context: Context,
    private val zlibProvider: ZlibProvider,
    private val zlibDownloadManager: ZlibDownloadManager,
    private val zlibSessionStore: ZlibSessionStore,
    private val appUserIdProvider: suspend () -> String,
    private val anonymousQuota: ZlibAnonymousQuota?,
    private val libGen: LibGenProvider,
    private val gutenbergSearch: GutenbergSearch,
    private val archiveDownloader: ArchiveDownloader,
    private val externalDownloader: ExternalBookDownloader,
    private val importedFileDao: ImportedFileDao,
) {
    private val appContext = context.applicationContext
    private val cache = ConcurrentHashMap<String, List<BookSource>>()

    suspend fun resolve(book: Book, isbn: String? = null, force: Boolean = false): List<BookSource> {
        val key = cacheKey(book)
        if (!force) {
            cache[key]?.let { return withDownloadedStates(book, it) }
        }
        val query = buildString {
            append(book.title.trim())
            book.authors.firstOrNull()?.takeIf { it.isNotBlank() }?.let {
                append(' ')
                append(it.trim())
            }
        }
        val sources = mutableListOf<BookSource>()

        // 1. Z-Library (primary).
        val zlibBook = if (book.source == ZlibConstants.SOURCE_ID) {
            book
        } else {
            runCatching { zlibProvider.search(query, page = 1, limit = 6) }.getOrNull()?.bestMatch(book)
        }
        if (zlibBook != null) {
            val parts = ZlibDownloadManager.splitSourceId(zlibBook.sourceId)
            if (parts != null) {
                sources += BookSource(
                    providerId = "zlib",
                    providerName = "Z-Library",
                    format = zlibBook.formats.firstOrNull(),
                    size = zlibBook.size,
                    zlibId = parts.first,
                    zlibHash = parts.second,
                )
            }
        }

        // 2. LibGen.
        runCatching { libGen.search(query, isbn) }.getOrNull()
            ?.bestMatch(book)
            ?.let { hit ->
                sources += BookSource(
                    providerId = "libgen",
                    providerName = "LibGen",
                    format = hit.extension,
                    size = hit.size,
                    downloadUrl = hit.downloadUrl,
                )
            }

        // 3. Project Gutenberg.
        runCatching { gutenbergSearch.search(query) }.getOrNull()
            ?.bestMatch(book)
            ?.let { hit ->
                sources += BookSource(
                    providerId = "gutenberg",
                    providerName = "Project Gutenberg",
                    format = "epub",
                    downloadUrl = hit.epubUrl,
                    fallbackUrl = hit.txtUrl,
                    fallbackFormat = "txt",
                )
            }

        // 4. Internet Archive open files.
        val archiveId = runCatching {
            archiveDownloader.findOpenIdentifier(book.title, book.authors.firstOrNull())
        }.getOrNull()
        if (!archiveId.isNullOrBlank()) {
            sources += BookSource(
                providerId = "internet_archive",
                providerName = "Internet Archive",
                archiveIdentifier = archiveId,
                readUrl = book.readUrl,
            )
        }

        cache[key] = sources
        return withDownloadedStates(book, sources)
    }

    suspend fun download(
        book: Book,
        source: BookSource,
        onProgress: (Float) -> Unit = {},
    ): SourceActionResult = withContext(Dispatchers.IO) {
        when (source.providerId) {
            "zlib" -> {
                val id = source.zlibId ?: return@withContext SourceActionResult.Failure("Missing Z-Library reference.")
                val hash = source.zlibHash ?: return@withContext SourceActionResult.Failure("Missing Z-Library reference.")
                val request = try {
                    zlibProvider.downloadRequest(id, hash)
                } catch (e: ZlibQuotaExceededException) {
                    return@withContext SourceActionResult.Failure(ZlibConstants.QUOTA_EXHAUSTED_MESSAGE)
                } catch (e: ZlibAuthException) {
                    return@withContext SourceActionResult.Failure(
                        e.message ?: "Z-Library refused the download.",
                        needsLogin = true,
                    )
                } catch (e: Exception) {
                    return@withContext SourceActionResult.Failure(
                        e.message ?: "Could not resolve the Z-Library download.",
                    )
                }
                val ext = (source.format ?: book.formats.firstOrNull() ?: "epub").lowercase()
                when (val result = externalDownloader.download(book, "zlib", listOf(request.url to ext), request.headers, onProgress)) {
                    is DownloadResult.Success -> {
                        val session = zlibSessionStore.load(appUserIdProvider())?.takeIf { !it.isExpired }
                        if (session != null) {
                            zlibSessionStore.update(appUserIdProvider()) { it.copy(downloadsUsed = it.downloadsUsed + 1) }
                        } else {
                            anonymousQuota?.increment()
                        }
                        cache.clear()
                        SourceActionResult.Downloaded(result.localPath)
                    }
                    is DownloadResult.Failure -> SourceActionResult.Failure(
                        result.message,
                        needsLogin = result.needsLogin || result.message.contains("refused", ignoreCase = true),
                    )
                }
            }

            "libgen" -> {
                val url = source.downloadUrl ?: return@withContext SourceActionResult.Failure("LibGen download link is missing.")
                val ext = source.format ?: "epub"
                when (val result = externalDownloader.download(book, "libgen", listOf(url to ext), onProgress = onProgress)) {
                    is DownloadResult.Success -> {
                        cache.clear()
                        SourceActionResult.Downloaded(result.localPath)
                    }
                    is DownloadResult.Failure -> SourceActionResult.Failure(result.message)
                }
            }

            "gutenberg" -> {
                val urls = buildList {
                    source.downloadUrl?.let { add(it to (source.format ?: "epub")) }
                    source.fallbackUrl?.let { add(it to (source.fallbackFormat ?: "txt")) }
                }
                when (val result = externalDownloader.download(book, "gutenberg", urls, onProgress = onProgress)) {
                    is DownloadResult.Success -> {
                        cache.clear()
                        SourceActionResult.Downloaded(result.localPath)
                    }
                    is DownloadResult.Failure -> SourceActionResult.Failure(result.message)
                }
            }

            "internet_archive" -> {
                val identifier = source.archiveIdentifier
                    ?: return@withContext SourceActionResult.Failure("Internet Archive identifier is missing.")
                runCatching { archiveDownloader.download(book, identifier) }.fold(
                    onSuccess = {
                        cache.clear()
                        SourceActionResult.Downloaded(book.id)
                    },
                    onFailure = { SourceActionResult.Failure(it.message ?: "Internet Archive download failed.") },
                )
            }

            else -> SourceActionResult.Failure("Unknown provider.")
        }
    }

    suspend fun read(
        book: Book,
        source: BookSource,
        onProgress: (Float) -> Unit = {},
    ): SourceActionResult = withContext(Dispatchers.IO) {
        if (source.state == SourceState.DOWNLOADED) {
            return@withContext SourceActionResult.OpenNative(book.id)
        }
        when (source.providerId) {
            "zlib" -> {
                val id = source.zlibId ?: return@withContext SourceActionResult.Failure("Missing Z-Library reference.")
                val hash = source.zlibHash ?: return@withContext SourceActionResult.Failure("Missing Z-Library reference.")
                val hasSession = zlibSessionStore.load(appUserIdProvider())?.let { !it.isExpired } == true
                if (hasSession) {
                    val zlibBook = Book(
                        id = Book.stableId(ZlibConstants.SOURCE_ID, "$id:$hash"),
                        source = ZlibConstants.SOURCE_ID,
                        sourceId = "$id:$hash",
                        title = book.title,
                        authors = book.authors,
                        formats = book.formats,
                        coverUrl = book.coverUrl,
                    )
                    when (val result = zlibDownloadManager.readToCache(zlibBook, onProgress)) {
                        is DownloadResult.Success -> return@withContext SourceActionResult.OpenNative(zlibBook.id)
                        is DownloadResult.Failure -> Unit
                    }
                }
                val readerUrl = runCatching { zlibProvider.anonymousReaderUrl(id, hash) }.getOrNull()
                if (readerUrl != null) {
                    SourceActionResult.OpenWeb(readerUrl, book.title, book.id)
                } else {
                    SourceActionResult.Failure("Could not open Z-Library's online reader. Sign in or try another provider.")
                }
            }

            "libgen" -> {
                val url = source.downloadUrl ?: return@withContext SourceActionResult.Failure("LibGen link is missing.")
                val ext = source.format ?: "epub"
                when (val result = externalDownloader.quickRead(book, "libgen", listOf(url to ext), onProgress = onProgress)) {
                    is DownloadResult.Success -> SourceActionResult.OpenNative(book.id)
                    is DownloadResult.Failure -> SourceActionResult.Failure(result.message)
                }
            }

            "gutenberg" -> {
                val urls = buildList {
                    source.downloadUrl?.let { add(it to (source.format ?: "epub")) }
                    source.fallbackUrl?.let { add(it to (source.fallbackFormat ?: "txt")) }
                }
                when (val result = externalDownloader.quickRead(book, "gutenberg", urls, onProgress = onProgress)) {
                    is DownloadResult.Success -> SourceActionResult.OpenNative(book.id)
                    is DownloadResult.Failure -> SourceActionResult.Failure(result.message)
                }
            }

            "internet_archive" -> {
                val readUrl = source.readUrl
                if (!readUrl.isNullOrBlank()) {
                    SourceActionResult.OpenWeb(readUrl, book.title, book.id)
                } else {
                    SourceActionResult.Failure("No online reader link for this Internet Archive item.")
                }
            }

            else -> SourceActionResult.Failure("Unknown provider.")
        }
    }

    private suspend fun withDownloadedStates(book: Book, sources: List<BookSource>): List<BookSource> {
        val files = runCatching { importedFileDao.getAllForBook(book.id) }.getOrDefault(emptyList())
            .filter { File(it.localPath).exists() }
        val downloaded = files.mapNotNull { file ->
            providerOf(file.sourceUri, file.localPath)
        }.toSet()
        return sources.map { source ->
            source.copy(
                state = if (source.providerId in downloaded) SourceState.DOWNLOADED else SourceState.AVAILABLE,
            )
        }
    }

    private fun providerOf(sourceUri: String, localPath: String): String? {
        if (sourceUri.startsWith("quickread:")) return null
        if (sourceUri.contains("quickread", ignoreCase = true)) return null
        if (localPath.contains("/quickread/")) return null
        if (sourceUri.startsWith("provider:")) return sourceUri.removePrefix("provider:").substringBefore(':')
        return when {
            sourceUri == "zlib" -> "zlib"
            sourceUri.contains("archive.org", ignoreCase = true) -> "internet_archive"
            sourceUri.contains("gutenberg.org", ignoreCase = true) -> "gutenberg"
            sourceUri.contains("libgen", ignoreCase = true) || sourceUri.contains("booksdl", ignoreCase = true) -> "libgen"
            else -> null
        }
    }

    private fun cacheKey(book: Book): String = "${book.id}|${book.title}|${book.authors.joinToString(",")}"

    private fun List<Book>.bestMatch(book: Book): Book? {
        val wanted = book.title.trim().lowercase()
        return firstOrNull { it.title.trim().lowercase() == wanted }
            ?: firstOrNull { candidate ->
                val candidateTitle = candidate.title.trim().lowercase()
                candidateTitle.isNotBlank() && (wanted.contains(candidateTitle) || candidateTitle.contains(wanted))
            }
            ?: firstOrNull()
    }

    private fun List<LibGenHit>.bestMatch(book: Book): LibGenHit? {
        val wanted = book.title.trim().lowercase()
        return firstOrNull { it.title.trim().lowercase() == wanted }
            ?: firstOrNull { hit ->
                val t = hit.title.trim().lowercase()
                t.isNotBlank() && (wanted.contains(t) || t.contains(wanted))
            }
            ?: firstOrNull()
    }

    private fun List<GutenbergHit>.bestMatch(book: Book): GutenbergHit? {
        val wanted = book.title.trim().lowercase()
        return firstOrNull { it.title.trim().lowercase() == wanted }
            ?: firstOrNull { hit ->
                val t = hit.title.trim().lowercase()
                t.isNotBlank() && (wanted.contains(t) || t.contains(wanted))
            }
            ?: firstOrNull()
    }
}
