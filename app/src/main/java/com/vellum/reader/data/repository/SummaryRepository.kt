package com.vellum.reader.data.repository

import com.vellum.reader.data.local.dao.InterestDao
import com.vellum.reader.data.local.dao.SummaryDao
import com.vellum.reader.data.local.entity.SavedSummaryEntity
import com.vellum.reader.data.local.entity.UserInterestEntity
import com.vellum.reader.domain.model.Summary
import com.vellum.reader.domain.model.UserInterest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface SummaryRepository {
    fun observeSaved(): Flow<List<Summary>>
    suspend fun save(summary: Summary)
    suspend fun remove(id: String)
}

class DefaultSummaryRepository(
    private val summaryDao: SummaryDao,
) : SummaryRepository {
    override fun observeSaved(): Flow<List<Summary>> =
        summaryDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun save(summary: Summary) {
        summaryDao.upsert(
            SavedSummaryEntity(
                id = summary.id,
                bookId = summary.bookId,
                title = summary.title,
                author = summary.author,
                category = summary.category,
                readTimeMinutes = summary.readTimeMinutes,
                content = summary.content,
                savedAt = summary.savedAt,
            ),
        )
    }

    override suspend fun remove(id: String) = summaryDao.delete(id)

    private fun SavedSummaryEntity.toDomain(): Summary = Summary(
        id = id,
        bookId = bookId,
        title = title,
        author = author,
        category = category,
        readTimeMinutes = readTimeMinutes,
        content = content,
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
