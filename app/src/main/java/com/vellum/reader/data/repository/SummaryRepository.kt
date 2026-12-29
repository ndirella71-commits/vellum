package com.vellum.reader.data.repository

import com.vellum.reader.data.local.dao.InterestDao
import com.vellum.reader.data.local.dao.SummaryDao
import com.vellum.reader.data.local.entity.SavedSummaryEntity
import com.vellum.reader.data.local.entity.SummaryEntity
import com.vellum.reader.data.local.entity.UserInterestEntity
import com.vellum.reader.domain.model.Summary
import com.vellum.reader.domain.model.UserInterest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface SummaryRepository {
    fun observeLibrary(): Flow<List<Summary>>
    fun observeSaved(): Flow<List<Summary>>
    fun observeIsSaved(id: String): Flow<Boolean>
    suspend fun get(id: String): Summary?
    suspend fun save(summary: Summary)
    suspend fun remove(id: String)
    suspend fun seedIfEmpty(seed: List<Summary>)
}

class DefaultSummaryRepository(
    private val summaryDao: SummaryDao,
) : SummaryRepository {

    override fun observeLibrary(): Flow<List<Summary>> =
        summaryDao.observeLibrary().map { rows -> rows.map { it.toDomain() } }

    override fun observeSaved(): Flow<List<Summary>> =
        summaryDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeIsSaved(id: String): Flow<Boolean> = summaryDao.observeIsSaved(id)

    override suspend fun get(id: String): Summary? =
        summaryDao.getLibrarySummary(id)?.toDomain() ?: summaryDao.get(id)?.toDomain()

    override suspend fun save(summary: Summary) {
        summaryDao.upsert(
            SavedSummaryEntity(
                id = summary.id,
                bookId = summary.bookId,
                title = summary.title,
                author = summary.author,
                category = summary.category,
                headline = summary.headline,
                quote = summary.quote,
                readTimeMinutes = summary.readTimeMinutes,
                coverUrl = summary.coverUrl,
                content = summary.body,
                savedAt = summary.savedAt,
            ),
        )
    }

    override suspend fun remove(id: String) = summaryDao.delete(id)

    override suspend fun seedIfEmpty(seed: List<Summary>) {
        if (summaryDao.libraryCount() > 0) return
        summaryDao.upsertLibrary(
            seed.mapIndexed { index, summary ->
                SummaryEntity(
                    id = summary.id,
                    bookTitle = summary.title,
                    author = summary.author,
                    category = summary.category,
                    headline = summary.headline,
                    body = summary.body,
                    quote = summary.quote,
                    readTimeMinutes = summary.readTimeMinutes,
                    coverUrl = summary.coverUrl,
                    orderIndex = index,
                    featured = index == 0,
                )
            },
        )
    }

    private fun SummaryEntity.toDomain(): Summary = Summary(
        id = id,
        title = bookTitle,
        author = author,
        category = category,
        headline = headline,
        body = body,
        quote = quote,
        readTimeMinutes = readTimeMinutes,
        coverUrl = coverUrl,
    )

    private fun SavedSummaryEntity.toDomain(): Summary = Summary(
        id = id,
        bookId = bookId,
        title = title,
        author = author,
        category = category,
        headline = headline,
        body = content,
        quote = quote,
        readTimeMinutes = readTimeMinutes,
        coverUrl = coverUrl,
        savedAt = savedAt,
    )
}

interface InterestRepository {
    fun observeAll(): Flow<List<UserInterest>>
    suspend fun setInterest(topic: String, weight: Float)
    suspend fun remove(id: Long)
}

class DefaultInterestRepository(
    private val interestDao: InterestDao,
) : InterestRepository {
    override fun observeAll(): Flow<List<UserInterest>> =
        interestDao.observeAll().map { rows ->
            rows.map { UserInterest(id = it.id, topic = it.topic, weight = it.weight, updatedAt = it.updatedAt) }
        }

    override suspend fun setInterest(topic: String, weight: Float) {
        interestDao.upsert(UserInterestEntity(topic = topic, weight = weight, updatedAt = System.currentTimeMillis()))
    }

    override suspend fun remove(id: Long) = interestDao.delete(id)
}
