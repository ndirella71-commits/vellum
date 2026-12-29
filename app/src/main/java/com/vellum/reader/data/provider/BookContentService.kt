package com.vellum.reader.data.provider

import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.data.provider.zlib.DownloadResult
import com.vellum.reader.data.provider.zlib.ZlibDownloadManager
import com.vellum.reader.data.provider.zlib.ZlibProvider
import com.vellum.reader.domain.model.Book
import java.io.File

sealed interface ContentResult {
    data class Ready(val bookId: String) : ContentResult
    data class NeedsLogin(val message: String) : ContentResult
    data class Unavailable(val message: String, val previewUrl: String?) : ContentResult
}

/**
 * Resolves a book to local content for the single built-in reader:
 * Z-Library download, Internet Archive open file, or an Internet Archive lookup by title/author
 * for Google Books / Open Library records. When an open archive has no readable file, the same
 * title is tried on Z-Library (when signed in) before giving up to the in-app web preview.
 */
class BookContentService(
    private val importedFileDao: ImportedFileDao,
    private val bookDao: BookDao,
    private val zlibDownloadManager: ZlibDownloadManager,
    private val zlibProvider: ZlibProvider,
    private val archiveDownloader: ArchiveDownloader,
    private val clock: TimeProvider = TimeProvider.Default,
) {
    suspend fun ensureLocal(book: Book): ContentResult {
        val existing = importedFileDao.getForBook(book.id)
        if (existing != null && File(existing.localPath).exists()) {
            return ContentResult.Ready(book.id)
        }
        return when (book.source) {
            "local" -> ContentResult.Ready(book.id)
            "zlib" -> zlibDownload(book)
            "internet_archive" -> withZlibFallback(book, downloadFromArchive(book, book.sourceId, book.readUrl))
            "open_library" -> {
                val identifier = extractArchiveIdentifier(book.readUrl)
                val first = if (identifier != null) {
                    downloadFromArchive(book, identifier, book.readUrl)
                } else {
                    findAndDownload(book)
                }
                withZlibFallback(book, first)
            }
            "google_books" -> withZlibFallback(book, findAndDownload(book))
            "gutenberg" -> ContentResult.Unavailable(
                "The public-domain file is missing. Open the summary again.",
                null,
            )
            else -> ContentResult.Unavailable("No in-app edition is available for this book.", book.readUrl)
        }
    }

    private suspend fun zlibDownload(book: Book): ContentResult =
        when (val result = zlibDownloadManager.download(book)) {
            is DownloadResult.Success -> ContentResult.Ready(book.id)
            is DownloadResult.Failure -> if (result.needsLogin) {
                ContentResult.NeedsLogin(result.message)
            } else {
                ContentResult.Unavailable(result.message, null)
            }
        }

    private suspend fun findAndDownload(book: Book): ContentResult {
        val identifier = archiveDownloader.findOpenIdentifier(book.title, book.authors.firstOrNull())
            ?: return ContentResult.Unavailable(
                "No downloadable edition was found in the open archives.",
                book.readUrl,
            )
        return downloadFromArchive(book, identifier, book.readUrl)
    }

    private suspend fun downloadFromArchive(
        book: Book,
        identifier: String,
        previewUrl: String?,
    ): ContentResult = runCatching { archiveDownloader.download(book, identifier) }.fold(
        onSuccess = { ContentResult.Ready(book.id) },
        onFailure = { ContentResult.Unavailable(it.message ?: "Download failed.", previewUrl ?: book.readUrl) },
    )

    private suspend fun withZlibFallback(book: Book, result: ContentResult): ContentResult {
        if (result !is ContentResult.Unavailable) return result
        return zlibFallback(book, result)
    }

    /** Tries the same title on Z-Library; returns the Z-Library book id on success. */
    private suspend fun zlibFallback(book: Book, previous: ContentResult.Unavailable): ContentResult {
        val query = listOf(book.title, book.authors.firstOrNull().orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val results = runCatching { zlibProvider.search(query, page = 1, limit = 5) }.getOrNull()
            ?: return previous
        val match = results.firstOrNull { it.title.trim().equals(book.title.trim(), ignoreCase = true) }
            ?: results.firstOrNull()
            ?: return previous
        bookDao.upsert(match.toEntity(clock.nowMs()))
        return when (val result = zlibDownloadManager.download(match)) {
            is DownloadResult.Success -> ContentResult.Ready(match.id)
            is DownloadResult.Failure -> previous.copy(
                message = "${previous.message} Z-Library: ${result.message}",
            )
        }
    }

    companion object {
        fun extractArchiveIdentifier(url: String?): String? {
            if (url.isNullOrBlank()) return null
            return Regex("archive\\.org/embed/([^/?#]+)").find(url)?.groupValues?.getOrNull(1)
        }
    }
}
