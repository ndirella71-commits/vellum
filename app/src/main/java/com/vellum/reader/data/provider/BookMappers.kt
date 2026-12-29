package com.vellum.reader.data.provider

import com.vellum.reader.data.local.entity.AuthorEntity
import com.vellum.reader.data.local.entity.BookAuthorCrossRef
import com.vellum.reader.data.local.entity.BookEditionEntity
import com.vellum.reader.data.local.entity.BookEntity
import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability
import com.vellum.reader.domain.model.BookDetails
import com.vellum.reader.domain.model.BookEdition

fun BookEntity.toDomain(authors: List<String> = emptyList()): Book = Book(
    id = id,
    source = source,
    sourceId = sourceId,
    title = title,
    authors = authors,
    year = year,
    language = language,
    formats = formats,
    size = size,
    md5 = md5,
    sha256 = sha256,
    coverUrl = coverUrl,
    description = description,
    sourceUrl = sourceUrl,
    readUrl = readUrl,
    availability = BookAvailability(
        metadata = metadataAvailable,
        preview = previewAvailable,
        borrow = borrowAvailable,
        download = downloadAvailable,
        locallyImported = locallyImported,
    ),
    license = license,
)

fun Book.toEntity(now: Long): BookEntity = BookEntity(
    id = id,
    source = source,
    sourceId = sourceId,
    title = title,
    year = year,
    language = language,
    formats = formats,
    size = size,
    md5 = md5,
    sha256 = sha256,
    coverUrl = coverUrl,
    description = description,
    sourceUrl = sourceUrl,
    readUrl = readUrl,
    metadataAvailable = availability.metadata,
    previewAvailable = availability.preview,
    borrowAvailable = availability.borrow,
    downloadAvailable = availability.download,
    locallyImported = availability.locallyImported,
    license = license,
    createdAt = now,
    updatedAt = now,
)

fun authorIdFor(name: String): String = "author:" + name.trim().lowercase().replace(Regex("\\s+"), "-")

fun Book.toAuthorEntities(): List<AuthorEntity> = authors.map { AuthorEntity(id = authorIdFor(it), name = it.trim()) }

fun Book.toAuthorRefs(): List<BookAuthorCrossRef> = authors.mapIndexed { index, name ->
    BookAuthorCrossRef(bookId = id, authorId = authorIdFor(name), position = index)
}

fun BookEdition.toEntity(): BookEditionEntity = BookEditionEntity(
    id = id,
    bookId = bookId,
    format = format,
    publisher = publisher,
    year = year,
    isbn = isbn,
    language = language,
    size = size,
)

fun BookEditionEntity.toDomain(): BookEdition = BookEdition(
    id = id,
    bookId = bookId,
    format = format,
    publisher = publisher,
    year = year,
    isbn = isbn,
    language = language,
    size = size,
)

fun BookDetails.toEntities(now: Long): Triple<BookEntity, List<AuthorEntity>, List<BookEditionEntity>> =
    Triple(book.toEntity(now), book.toAuthorEntities(), editions.map { it.toEntity() })
