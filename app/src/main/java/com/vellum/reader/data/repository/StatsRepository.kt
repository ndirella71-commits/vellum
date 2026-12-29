package com.vellum.reader.data.repository

import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.StatDao
import com.vellum.reader.data.local.entity.ReadingStatEntity
import com.vellum.reader.domain.model.ReadingStat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface StatsRepository {
    fun observeRecent(days: Int = 30): Flow<List<ReadingStat>>
    fun observeTotalMinutes(): Flow<Int>
    fun observeTotalBooksFinished(): Flow<Int>
    suspend fun addReading(minutes: Int, pages: Int, booksFinished: Int = 0)
}

class DefaultStatsRepository(
    private val statDao: StatDao,
    private val clock: TimeProvider = TimeProvider.Default,
) : StatsRepository {

    override fun observeRecent(days: Int): Flow<List<ReadingStat>> =
        statDao.observeRecent(days).map { rows -> rows.map { it.toDomain() } }

    override fun observeTotalMinutes(): Flow<Int> = statDao.observeTotalMinutes()

    override fun observeTotalBooksFinished(): Flow<Int> = statDao.observeTotalBooksFinished()

    override suspend fun addReading(minutes: Int, pages: Int, booksFinished: Int) {
        val epochDay = clock.nowMs() / MILLIS_PER_DAY
        val existing = statDao.getForDay(epochDay)
        val updated = (existing ?: ReadingStatEntity(epochDay = epochDay)).copy(
            minutesRead = (existing?.minutesRead ?: 0) + minutes,
            pagesRead = (existing?.pagesRead ?: 0) + pages,
            booksFinished = (existing?.booksFinished ?: 0) + booksFinished,
        )
        statDao.upsert(updated)
    }

    private fun ReadingStatEntity.toDomain(): ReadingStat = ReadingStat(
        id = id,
        epochDay = epochDay,
        minutesRead = minutesRead,
        pagesRead = pagesRead,
        booksFinished = booksFinished,
    )

    companion object {
        const val MILLIS_PER_DAY = 86_400_000L
    }
}
