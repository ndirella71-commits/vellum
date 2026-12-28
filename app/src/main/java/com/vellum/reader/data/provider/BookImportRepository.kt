package com.vellum.reader.data.provider

import android.net.Uri
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.ImportResult
import kotlinx.coroutines.flow.Flow

/** SAF import boundary. Implementations copy the file into app-managed storage. */
interface BookImportRepository {
    suspend fun importFromUri(uri: Uri): ImportResult
    fun observeImportedBooks(): Flow<List<Book>>
}
