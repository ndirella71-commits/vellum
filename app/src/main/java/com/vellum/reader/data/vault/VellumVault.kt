package com.vellum.reader.data.vault

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.VellumDatabase
import com.vellum.reader.data.local.entity.BookmarkEntity
import com.vellum.reader.data.local.entity.CollectionBookCrossRef
import com.vellum.reader.data.local.entity.CollectionEntity
import com.vellum.reader.data.local.entity.ImportedFileEntity
import com.vellum.reader.data.local.entity.LikeEntity
import com.vellum.reader.data.local.entity.ReadingHistoryEntity
import com.vellum.reader.data.local.entity.ReadingProgressEntity
import com.vellum.reader.data.local.entity.ReadingStatEntity
import com.vellum.reader.data.local.entity.SavedBookEntity
import com.vellum.reader.data.local.entity.SavedSummaryEntity
import com.vellum.reader.data.local.entity.SearchHistoryEntity
import com.vellum.reader.data.provider.toAuthorEntities
import com.vellum.reader.data.provider.toAuthorRefs
import com.vellum.reader.data.provider.toDomain
import com.vellum.reader.data.provider.toEntity
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability
import com.vellum.reader.domain.model.ReaderFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One library entry in `Vellum/library.json`. */
data class VaultBook(
    val book: Book,
    val localPath: String? = null,
    val format: String? = null,
    val sizeBytes: Long = 0L,
    val sha256: String? = null,
    val rawFile: String? = null,
)

/** Pure JSON mapping for `Vellum/library.json` (unit-testable without Android). */
object VaultCodec {
    const val VERSION = 1

    fun encodeBook(entry: VaultBook): JSONObject {
        val book = entry.book
        val json = JSONObject()
        json.put("id", book.id)
        json.put("source", book.source)
        json.put("sourceId", book.sourceId)
        json.put("title", book.title)
        json.put("authors", JSONArray(book.authors))
        json.put("year", book.year ?: JSONObject.NULL)
        json.put("language", book.language ?: JSONObject.NULL)
        json.put("formats", JSONArray(book.formats))
        json.put("size", book.size ?: JSONObject.NULL)
        json.put("md5", book.md5 ?: JSONObject.NULL)
        json.put("sha256", book.sha256 ?: JSONObject.NULL)
        json.put("coverUrl", book.coverUrl ?: JSONObject.NULL)
        json.put("description", book.description ?: JSONObject.NULL)
        json.put("sourceUrl", book.sourceUrl ?: JSONObject.NULL)
        json.put("readUrl", book.readUrl ?: JSONObject.NULL)
        json.put("license", book.license)
        json.put(
            "availability",
            JSONObject()
                .put("metadata", book.availability.metadata)
                .put("preview", book.availability.preview)
                .put("borrow", book.availability.borrow)
                .put("download", book.availability.download)
                .put("locallyImported", book.availability.locallyImported),
        )
        json.put("localFile", entry.localPath ?: JSONObject.NULL)
        json.put("format", entry.format ?: JSONObject.NULL)
        json.put("fileSizeBytes", entry.sizeBytes)
        json.put("fileSha256", entry.sha256 ?: JSONObject.NULL)
        json.put("rawFile", entry.rawFile ?: JSONObject.NULL)
        return json
    }

    fun encodeLibrary(books: List<VaultBook>, updatedAt: Long, folder: String): String =
        JSONObject()
            .put("version", VERSION)
            .put("updatedAt", updatedAt)
            .put("folder", folder)
            .put("books", JSONArray().apply { books.forEach { put(encodeBook(it)) } })
            .toString(2)

    fun decodeBook(json: JSONObject): VaultBook? {
        val id = json.optString("id")
        val source = json.optString("source")
        val sourceId = json.optString("sourceId")
        if (id.isBlank() || source.isBlank() || sourceId.isBlank()) return null
        val availability = json.optJSONObject("availability")
        val authors = buildList {
            val array = json.optJSONArray("authors")
            if (array != null) for (i in 0 until array.length()) add(array.optString(i))
        }
        val formats = buildList {
            val array = json.optJSONArray("formats")
            if (array != null) for (i in 0 until array.length()) add(array.optString(i))
        }
        val book = Book(
            id = id,
            source = source,
            sourceId = sourceId,
            title = json.optString("title"),
            authors = authors,
            year = json.optIntOrNull("year"),
            language = json.optStringOrNull("language"),
            formats = formats,
            size = json.optStringOrNull("size"),
            md5 = json.optStringOrNull("md5"),
            sha256 = json.optStringOrNull("sha256"),
            coverUrl = json.optStringOrNull("coverUrl"),
            description = json.optStringOrNull("description"),
            sourceUrl = json.optStringOrNull("sourceUrl"),
            readUrl = json.optStringOrNull("readUrl"),
            availability = BookAvailability(
                metadata = availability?.optBoolean("metadata", true) ?: true,
                preview = availability?.optBoolean("preview", false) ?: false,
                borrow = availability?.optBoolean("borrow", false) ?: false,
                download = availability?.optBoolean("download", false) ?: false,
                locallyImported = availability?.optBoolean("locallyImported", false) ?: false,
            ),
            license = json.optString("license").ifBlank { "unknown" },
        )
        return VaultBook(
            book = book,
            localPath = json.optStringOrNull("localFile"),
            format = json.optStringOrNull("format"),
            sizeBytes = json.optLong("fileSizeBytes", 0L),
            sha256 = json.optStringOrNull("fileSha256"),
            rawFile = json.optStringOrNull("rawFile"),
        )
    }

    fun decodeLibrary(json: String): List<VaultBook> {
        if (json.isBlank()) return emptyList()
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("books") ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                array.optJSONObject(i)?.let { decodeBook(it) }?.let { add(it) }
            }
        }
    }

    private fun JSONObject.optStringOrNull(name: String): String? {
        if (!has(name) || isNull(name)) return null
        return optString(name).takeIf { it.isNotBlank() }
    }

    private fun JSONObject.optIntOrNull(name: String): Int? {
        if (!has(name) || isNull(name)) return null
        val value = optString(name).toIntOrNull()
        return value ?: optInt(name, 0).takeIf { it != 0 }
    }
}

/**
 * Persistent, machine-readable Vellum folder on shared storage (`/sdcard/Vellum`).
 *
 * - `library.json` — every book the user downloaded, saved, liked, is reading, bookmarked or
 *   shelved, with its provider id and local file reference so the book can be fetched again.
 * - `activity.json` — likes, saves, bookmarks, reading progress, history, collections, saved
 *   summaries, search history and reading stats.
 * - `raw/<bookId>.json` — raw provider payloads (e.g. Z-Library EAPI book JSON) when known.
 * - downloaded book files — directly in the `Vellum/` root folder.
 *
 * The folder is the durable source of truth: on a fresh install or after app data is cleared,
 * [restoreIfNeeded] rebuilds Room from it. Nothing is deleted until the user explicitly chooses
 * "Remove all data" in Profile.
 */
class VellumVault(
    context: Context,
    private val database: VellumDatabase,
    private val clock: TimeProvider = TimeProvider.Default,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var mirroring = false
    private var restored = false

    val rootDir: File get() = File(Environment.getExternalStorageDirectory(), "Vellum")

    fun rootPath(): String = rootDir.absolutePath

    fun hasAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            appContext.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    fun ensureDir(): Boolean = runCatching {
        rootDir.mkdirs()
        rootDir.isDirectory
    }.getOrDefault(false)

    /** The Vellum root folder when storage access is granted, otherwise null. */
    fun downloadDirectory(): File? {
        if (!hasAccess()) return null
        return if (ensureDir()) rootDir else null
    }

    /** A unique file in the Vellum root folder named after the book, or null without access. */
    fun uniqueDownloadTarget(title: String, extension: String): File? {
        val dir = downloadDirectory() ?: return null
        val base = sanitizeFileName(title).ifBlank { "book" }
        var candidate = File(dir, "$base.$extension")
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, "$base-$index.$extension")
            index++
        }
        return candidate
    }

    fun resolveLocalFile(path: String): File =
        if (path.startsWith("/")) File(path) else File(rootDir, path)

    fun relativePath(file: File): String {
        val root = rootDir.absolutePath
        return if (file.absolutePath.startsWith(root + File.separator)) {
            file.absolutePath.removePrefix(root + File.separator)
        } else {
            file.absolutePath
        }
    }

    /** Called when storage access is first granted or after returning from system settings. */
    suspend fun onAccessGranted() {
        if (!hasAccess()) return
        ensureDir()
        restoreIfNeeded()
        startMirroring()
    }

    fun startMirroring() {
        if (mirroring || !hasAccess()) return
        mirroring = true
        scope.launch {
            val triggers: List<Flow<Unit>> = listOf(
                database.bookDao().observeAll().map { Unit },
                database.importedFileDao().observeAll().map { Unit },
                database.likeDao().observeLikedBookIds().map { Unit },
                database.savedBookDao().observeSavedBookIds().map { Unit },
                database.progressDao().observeAll().map { Unit },
                database.historyDao().observeAll().map { Unit },
                database.bookmarkDao().observeAll().map { Unit },
                database.collectionDao().observeAll().map { Unit },
                database.collectionDao().observeAllBooks().map { Unit },
                database.summaryDao().observeAll().map { Unit },
                database.searchHistoryDao().observeRecent(200).map { Unit },
                database.statDao().observeRecent(3650).map { Unit },
            )
            merge(*triggers.toTypedArray())
                .debounce(400)
                .collect { runCatching { writeSnapshot() } }
        }
    }

    suspend fun writeSnapshot() = withContext(Dispatchers.IO) {
        if (!hasAccess() || !ensureDir()) return@withContext
        mutex.withLock {
            val now = clock.nowMs()
            val books = database.bookDao().getAll()
            val imported = database.importedFileDao().getAll().associateBy { it.bookId }
            val likes = database.likeDao().getAll().associateBy { it.bookId }
            val saved = database.savedBookDao().getAll().associateBy { it.bookId }
            val progress = database.progressDao().getAll().associateBy { it.bookId }
            val history = database.historyDao().getAll()
            val bookmarks = database.bookmarkDao().getAll()
            val collections = database.collectionDao().getAll()
            val collectionBooks = database.collectionDao().getAllBooks()

            val historyIds = history.map { it.bookId }.toSet()
            val bookmarkIds = bookmarks.map { it.bookId }.toSet()
            val collectionIds = collectionBooks.map { it.bookId }.toSet()
            val libraryBooks = books.filter { book ->
                book.locallyImported || book.id in likes || book.id in saved ||
                    book.id in progress || book.id in historyIds ||
                    book.id in bookmarkIds || book.id in collectionIds
            }

            val entries = buildList {
                for (entity in libraryBooks) {
                    val names = database.authorDao().getForBook(entity.id).map { it.name }
                    val book = entity.toDomain(names)
                    val file = imported[entity.id]
                    val rawFile = rawFileName(book.id).takeIf { File(rootDir, it).exists() }
                    add(
                        VaultBook(
                            book = book,
                            localPath = file?.let { relativePath(File(it.localPath)) },
                            format = file?.format,
                            sizeBytes = file?.sizeBytes ?: 0L,
                            sha256 = file?.sha256,
                            rawFile = rawFile,
                        ),
                    )
                }
            }
            writeFile("library.json", VaultCodec.encodeLibrary(entries, now, rootDir.absolutePath))

            val activity = JSONObject()
                .put("version", VaultCodec.VERSION)
                .put("updatedAt", now)
                .put(
                    "liked",
                    JSONArray().apply {
                        likes.values.forEach {
                            put(JSONObject().put("bookId", it.bookId).put("likedAt", it.likedAt))
                        }
                    },
                )
                .put(
                    "saved",
                    JSONArray().apply {
                        saved.values.forEach {
                            put(JSONObject().put("bookId", it.bookId).put("savedAt", it.savedAt))
                        }
                    },
                )
                .put(
                    "bookmarks",
                    JSONArray().apply {
                        bookmarks.forEach {
                            put(
                                JSONObject()
                                    .put("bookId", it.bookId)
                                    .put("pageIndex", it.pageIndex)
                                    .put("label", it.label)
                                    .put("createdAt", it.createdAt),
                            )
                        }
                    },
                )
                .put(
                    "progress",
                    JSONArray().apply {
                        progress.values.forEach {
                            put(
                                JSONObject()
                                    .put("bookId", it.bookId)
                                    .put("currentPage", it.currentPage)
                                    .put("totalPages", it.totalPages)
                                    .put("percent", it.percent.toDouble())
                                    .put("position", it.position ?: JSONObject.NULL)
                                    .put("updatedAt", it.updatedAt),
                            )
                        }
                    },
                )
                .put(
                    "history",
                    JSONArray().apply {
                        history.forEach {
                            put(
                                JSONObject()
                                    .put("bookId", it.bookId)
                                    .put("openedAt", it.openedAt)
                                    .put("durationSeconds", it.durationSeconds),
                            )
                        }
                    },
                )
                .put(
                    "collections",
                    JSONArray().apply {
                        collections.forEach { collection ->
                            put(
                                JSONObject()
                                    .put("id", collection.id)
                                    .put("name", collection.name)
                                    .put("description", collection.description ?: JSONObject.NULL)
                                    .put("coverUrl", collection.coverUrl ?: JSONObject.NULL)
                                    .put("createdAt", collection.createdAt)
                                    .put("updatedAt", collection.updatedAt)
                                    .put(
                                        "bookIds",
                                        JSONArray(
                                            collectionBooks
                                                .filter { it.collectionId == collection.id }
                                                .map { it.bookId },
                                        ),
                                    ),
                            )
                        }
                    },
                )
                .put(
                    "savedSummaries",
                    JSONArray().apply {
                        database.summaryDao().getAllSaved().forEach { summary ->
                            put(
                                JSONObject()
                                    .put("id", summary.id)
                                    .put("bookId", summary.bookId ?: JSONObject.NULL)
                                    .put("title", summary.title)
                                    .put("author", summary.author ?: JSONObject.NULL)
                                    .put("category", summary.category ?: JSONObject.NULL)
                                    .put("headline", summary.headline)
                                    .put("quote", summary.quote)
                                    .put("readTimeMinutes", summary.readTimeMinutes ?: JSONObject.NULL)
                                    .put("coverUrl", summary.coverUrl ?: JSONObject.NULL)
                                    .put("content", summary.content)
                                    .put("savedAt", summary.savedAt),
                            )
                        }
                    },
                )
                .put(
                    "searchHistory",
                    JSONArray().apply {
                        database.searchHistoryDao().getAll().forEach {
                            put(JSONObject().put("query", it.query).put("searchedAt", it.searchedAt))
                        }
                    },
                )
                .put(
                    "stats",
                    JSONArray().apply {
                        database.statDao().getAll().forEach {
                            put(
                                JSONObject()
                                    .put("epochDay", it.epochDay)
                                    .put("minutesRead", it.minutesRead)
                                    .put("pagesRead", it.pagesRead)
                                    .put("booksFinished", it.booksFinished),
                            )
                        }
                    },
                )
            writeFile("activity.json", activity.toString(2))
        }
    }

    /**
     * Rebuilds Room from the Vellum folder when the local database has no library data
     * (fresh install or cleared app data). Existing local data is never overwritten.
     */
    suspend fun restoreIfNeeded() = withContext(Dispatchers.IO) {
        if (!hasAccess() || restored) return@withContext
        mutex.withLock {
            if (restored) return@withLock
            val libraryFile = File(rootDir, "library.json")
            val activityFile = File(rootDir, "activity.json")
            if (!libraryFile.exists() && !activityFile.exists()) {
                restored = true
                return@withLock
            }
            val dbEmpty = database.bookDao().getAll().isEmpty() &&
                database.likeDao().getAll().isEmpty() &&
                database.savedBookDao().getAll().isEmpty() &&
                database.progressDao().getAll().isEmpty() &&
                database.historyDao().getAll().isEmpty() &&
                database.bookmarkDao().getAll().isEmpty() &&
                database.collectionDao().getAll().isEmpty()
            restored = true
            if (!dbEmpty) return@withLock

            val now = clock.nowMs()
            val entries = runCatching {
                VaultCodec.decodeLibrary(if (libraryFile.exists()) libraryFile.readText() else "")
            }.getOrDefault(emptyList())
            for (entry in entries) {
                val book = entry.book
                val localFile = entry.localPath?.let { resolveLocalFile(it) }?.takeIf { it.exists() }
                runCatching {
                    val entity = book.toEntity(now).copy(
                        locallyImported = book.availability.locallyImported || localFile != null,
                        createdAt = now,
                        updatedAt = now,
                    )
                    database.bookDao().upsert(entity)
                    database.authorDao().upsertAll(book.toAuthorEntities())
                    database.authorDao().upsertCrossRefs(book.toAuthorRefs())
                    if (localFile != null) {
                        val format = entry.format
                            ?.let { runCatching { ReaderFormat.valueOf(it) }.getOrNull() }
                            ?: ReaderFormat.fromFileName(localFile.name)
                        database.importedFileDao().upsert(
                            ImportedFileEntity(
                                id = "vault:${book.id}",
                                bookId = book.id,
                                sourceUri = entry.localPath,
                                localPath = localFile.absolutePath,
                                originalName = localFile.name,
                                mimeType = format.mimeTypes.firstOrNull(),
                                format = format.name,
                                sizeBytes = entry.sizeBytes.takeIf { it > 0L } ?: localFile.length(),
                                sha256 = entry.sha256 ?: book.sha256,
                                importedAt = now,
                            ),
                        )
                    }
                }
            }

            if (!activityFile.exists()) return@withLock
            val root = runCatching { JSONObject(activityFile.readText()) }.getOrNull() ?: return@withLock
            val bookIds = entries.map { it.book.id }.toSet()
            suspend fun known(id: String): Boolean = id in bookIds || database.bookDao().getById(id) != null

            root.optJSONArray("liked")?.let { array ->
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("bookId")
                    if (id.isNotBlank() && known(id)) {
                        runCatching { database.likeDao().like(LikeEntity(id, o.optLong("likedAt", now))) }
                    }
                }
            }
            root.optJSONArray("saved")?.let { array ->
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("bookId")
                    if (id.isNotBlank() && known(id)) {
                        runCatching { database.savedBookDao().save(SavedBookEntity(id, o.optLong("savedAt", now))) }
                    }
                }
            }
            root.optJSONArray("bookmarks")?.let { array ->
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("bookId")
                    if (id.isNotBlank() && known(id)) {
                        runCatching {
                            database.bookmarkDao().upsert(
                                BookmarkEntity(
                                    bookId = id,
                                    pageIndex = o.optInt("pageIndex"),
                                    label = o.optString("label"),
                                    createdAt = o.optLong("createdAt", now),
                                ),
                            )
                        }
                    }
                }
            }
            root.optJSONArray("progress")?.let { array ->
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("bookId")
                    if (id.isNotBlank() && known(id)) {
                        runCatching {
                            database.progressDao().upsert(
                                ReadingProgressEntity(
                                    bookId = id,
                                    currentPage = o.optInt("currentPage"),
                                    totalPages = o.optInt("totalPages"),
                                    percent = o.optDouble("percent", 0.0).toFloat(),
                                    position = if (o.isNull("position")) null else o.optString("position"),
                                    updatedAt = o.optLong("updatedAt", now),
                                ),
                            )
                        }
                    }
                }
            }
            root.optJSONArray("history")?.let { array ->
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("bookId")
                    if (id.isNotBlank() && known(id)) {
                        runCatching {
                            database.historyDao().insert(
                                ReadingHistoryEntity(
                                    bookId = id,
                                    openedAt = o.optLong("openedAt", now),
                                    durationSeconds = o.optLong("durationSeconds", 0L),
                                ),
                            )
                        }
                    }
                }
            }
            root.optJSONArray("collections")?.let { array ->
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    runCatching {
                        database.collectionDao().upsert(
                            CollectionEntity(
                                id = id,
                                name = o.optString("name"),
                                description = if (o.isNull("description")) null else o.optString("description"),
                                coverUrl = if (o.isNull("coverUrl")) null else o.optString("coverUrl"),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now),
                            ),
                        )
                    }
                    val ids = o.optJSONArray("bookIds")
                    if (ids != null) {
                        for (j in 0 until ids.length()) {
                            val bookId = ids.optString(j)
                            if (bookId.isNotBlank() && known(bookId)) {
                                runCatching {
                                    database.collectionDao().addBook(
                                        CollectionBookCrossRef(collectionId = id, bookId = bookId, addedAt = now),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            root.optJSONArray("savedSummaries")?.let { array ->
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    runCatching {
                        database.summaryDao().upsert(
                            SavedSummaryEntity(
                                id = id,
                                bookId = if (o.isNull("bookId")) null else o.optString("bookId"),
                                title = o.optString("title"),
                                author = if (o.isNull("author")) null else o.optString("author"),
                                category = if (o.isNull("category")) null else o.optString("category"),
                                headline = o.optString("headline"),
                                quote = o.optString("quote"),
                                readTimeMinutes = if (o.isNull("readTimeMinutes")) null else o.optInt("readTimeMinutes"),
                                coverUrl = if (o.isNull("coverUrl")) null else o.optString("coverUrl"),
                                content = o.optString("content"),
                                savedAt = o.optLong("savedAt", now),
                            ),
                        )
                    }
                }
            }
            root.optJSONArray("searchHistory")?.let { array ->
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val query = o.optString("query")
                    if (query.isNotBlank()) {
                        runCatching {
                            database.searchHistoryDao().insert(
                                SearchHistoryEntity(query = query, searchedAt = o.optLong("searchedAt", now)),
                            )
                        }
                    }
                }
            }
            root.optJSONArray("stats")?.let { array ->
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    runCatching {
                        database.statDao().upsert(
                            ReadingStatEntity(
                                epochDay = o.optLong("epochDay"),
                                minutesRead = o.optInt("minutesRead"),
                                pagesRead = o.optInt("pagesRead"),
                                booksFinished = o.optInt("booksFinished"),
                            ),
                        )
                    }
                }
            }
        }
    }

    suspend fun saveRawPayload(book: Book) = withContext(Dispatchers.IO) {
        val raw = book.rawJson ?: return@withContext
        if (!hasAccess()) return@withContext
        mutex.withLock {
            if (!ensureDir()) return@withLock
            val dir = File(rootDir, "raw").apply { mkdirs() }
            runCatching { File(dir, "${safeFileId(book.id)}.json").writeText(raw) }
        }
    }

    fun readRawPayload(bookId: String): String? {
        if (!hasAccess()) return null
        val file = File(rootDir, rawFileName(bookId))
        return if (file.exists()) runCatching { file.readText() }.getOrNull() else null
    }

    /** Explicit "Remove all data": wipes the Vellum folder contents and every library table. */
    suspend fun removeAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (hasAccess()) {
                runCatching { rootDir.listFiles()?.forEach { it.deleteRecursively() } }
            }
            database.clearAllTables()
            restored = true
        }
    }

    private fun writeFile(name: String, content: String) {
        runCatching {
            val target = File(rootDir, name)
            val temp = File(rootDir, "$name.tmp")
            temp.writeText(content)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                target.writeText(content)
                temp.delete()
            }
        }
    }

    private fun rawFileName(bookId: String): String = "raw/${safeFileId(bookId)}.json"

    private fun safeFileId(bookId: String): String =
        bookId.map { if (it.isLetterOrDigit() || it == '-' || it == '_' || it == '.') it else '_' }
            .joinToString("")
            .take(120)
            .ifBlank { "book" }

    private fun sanitizeFileName(title: String): String =
        title.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .take(80)

    companion object {
        const val FOLDER_NAME = "Vellum"
    }
}
