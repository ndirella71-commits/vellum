package com.vellum.reader.data.provider

import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability

/** Merges provider-declared capabilities with what actually exists on this device. */
interface BookAvailabilityRepository {
    suspend fun availability(book: Book): BookAvailability
}

class DefaultBookAvailabilityRepository(
    private val importedFileDao: ImportedFileDao,
) : BookAvailabilityRepository {
    override suspend fun availability(book: Book): BookAvailability {
        val imported = importedFileDao.getForBook(book.id) != null
        return book.availability.copy(locallyImported = book.availability.locallyImported || imported)
    }
}
