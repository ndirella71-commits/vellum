package com.vellum.reader.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.vellum.reader.data.local.entity.PendingSyncEntity
import com.vellum.reader.data.local.entity.ReadingStatEntity
import com.vellum.reader.data.local.entity.SearchHistoryEntity
import com.vellum.reader.data.local.entity.UserInterestEntity
import com.vellum.reader.data.local.entity.UserPreferenceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PreferenceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(preference: UserPreferenceEntity)

    @Query("SELECT value FROM user_preferences WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Query("SELECT * FROM user_preferences")
    fun observeAll(): Flow<List<UserPreferenceEntity>>
}

@Dao
interface StatDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stat: ReadingStatEntity)

    @Query("SELECT * FROM reading_stats WHERE epochDay = :epochDay LIMIT 1")
    suspend fun getForDay(epochDay: Long): ReadingStatEntity?

    @Query("SELECT * FROM reading_stats ORDER BY epochDay DESC LIMIT :days")
    fun observeRecent(days: Int = 30): Flow<List<ReadingStatEntity>>

    @Query("SELECT * FROM reading_stats ORDER BY epochDay DESC")
    suspend fun getAll(): List<ReadingStatEntity>

    @Query("SELECT COALESCE(SUM(minutesRead), 0) FROM reading_stats")
    fun observeTotalMinutes(): Flow<Int>

    @Query("SELECT COALESCE(SUM(booksFinished), 0) FROM reading_stats")
    fun observeTotalBooksFinished(): Flow<Int>
}

@Dao
interface SearchHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SearchHistoryEntity)

    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC")
    suspend fun getAll(): List<SearchHistoryEntity>

    @Query("DELETE FROM search_history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface InterestDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(interest: UserInterestEntity)

    @Query("SELECT * FROM user_interests ORDER BY weight DESC")
    fun observeAll(): Flow<List<UserInterestEntity>>

    @Query("DELETE FROM user_interests WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(action: PendingSyncEntity): Long

    @Query("SELECT * FROM pending_sync ORDER BY createdAt ASC LIMIT :limit")
    suspend fun pending(limit: Int = 100): List<PendingSyncEntity>

    @Query("SELECT COUNT(*) FROM pending_sync")
    fun observePendingCount(): Flow<Int>

    @Query("DELETE FROM pending_sync WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE pending_sync SET attempts = attempts + 1 WHERE id = :id")
    suspend fun incrementAttempts(id: Long)
}
