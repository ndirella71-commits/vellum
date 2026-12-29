package com.vellum.reader.data.importfile

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.importfile.reader.BookSource
import com.vellum.reader.data.importfile.reader.ReaderEngineRegistry
import com.vellum.reader.data.local.dao.AuthorDao
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.data.local.entity.ImportedFileEntity
import com.vellum.reader.data.provider.BookImportRepository
import com.vellum.reader.data.provider.toAuthorEntities
import com.vellum.reader.data.provider.toAuthorRefs
import com.vellum.reader.data.provider.toDomain
import com.vellum.reader.data.provider.toEntity
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability
import com.vellum.reader.domain.model.ImportResult
import com.vellum.reader.domain.model.ReaderFormat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/**
 * Copies a SAF document into app-managed storage (filesDir/books), hashes it, extracts
 * metadata through a registered reader engine when one exists, and records only the path
 * in Room. The original document is never modified.
 */
class BookFileImporter(
    private val context: Context,
    private val bookDao: BookDao,
    private val authorDao: AuthorDao,
    private val importedFileDao: ImportedFileDao,
    private val engineRegistry: ReaderEngineRegistry,
    private val clock: TimeProvider = TimeProvider.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BookImportRepository {

    override suspend fun importFromUri(uri: Uri): ImportResult = withContext(ioDispatcher) {
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri)
            var displayName = "Untitled"
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0) displayName = cursor.getString(nameIndex) ?: displayName
                }
            }

            val format = ReaderFormat.fromFileName(displayName)
                .takeIf { it != ReaderFormat.UNKNOWN }
                ?: ReaderFormat.fromMimeType(mimeType)
            if (format == ReaderFormat.UNKNOWN) {
                return@withContext ImportResult.Failure(
                    "Unsupported file type. Supported: EPUB, PDF, TXT, CBZ, CBR, MOBI.",
                )
            }

            val booksDir = File(context.filesDir, "books").apply { mkdirs() }
            val localFile = File(booksDir, "${UUID.randomUUID()}.${format.extension}")
            val digest = MessageDigest.getInstance("SHA-256")
            var bytesCopied = 0L
            val input = resolver.openInputStream(uri)
                ?: return@withContext ImportResult.Failure("Could not open the selected file.")
            input.use { source ->
                localFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = source.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        bytesCopied += read
                    }
                }
            }
            if (bytesCopied == 0L) {
                localFile.delete()
                return@withContext ImportResult.Failure("The selected file is empty.")
            }

            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            val now = clock.nowMs()
            val bookId = Book.stableId(SOURCE_LOCAL, sha256)
            val baseTitle = displayName.substringBeforeLast('.').ifBlank { "Untitled" }
            val source = BookSource(
                bookId = bookId,
                localPath = localFile.absolutePath,
                format = format,
                mimeType = mimeType,
            )
            val extracted = engineRegistry.engineFor(format)?.let { engine ->
                runCatching { engine.extractMetadata(source) }.getOrNull()
            }
            val title = extracted?.title?.takeIf { it.isNotBlank() } ?: baseTitle
            val authors = extracted?.authors?.filter { it.isNotBlank() }.orEmpty()

            val book = Book(
                id = bookId,
                source = SOURCE_LOCAL,
                sourceId = sha256,
                title = title,
                authors = authors,
                language = extracted?.language,
                formats = listOf(format.extension),
                size = formatSize(bytesCopied),
                sha256 = sha256,
                coverUrl = extracted?.coverPath,
                description = extracted?.description,
                availability = BookAvailability(metadata = true, locallyImported = true),
                license = "local",
            )
            bookDao.upsert(book.toEntity(now))
            authorDao.upsertAll(book.toAuthorEntities())
            authorDao.upsertCrossRefs(book.toAuthorRefs())
            importedFileDao.upsert(
                ImportedFileEntity(
                    id = UUID.randomUUID().toString(),
                    bookId = bookId,
                    sourceUri = uri.toString(),
                    localPath = localFile.absolutePath,
                    originalName = displayName,
                    mimeType = mimeType,
                    format = format.name,
                    sizeBytes = bytesCopied,
                    sha256 = sha256,
                    importedAt = now,
                ),
            )
            ImportResult.Success(bookId = bookId, format = format)
        } catch (e: Exception) {
            ImportResult.Failure(e.message ?: "Import failed.")
        }
    }

    override fun observeImportedBooks(): Flow<List<Book>> =
        bookDao.observeImported().map { entities ->
            entities.map { entity ->
                entity.toDomain(authorDao.getForBook(entity.id).map { it.name })
            }
        }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }

    companion object {
        const val SOURCE_LOCAL = "local"
    }
}
