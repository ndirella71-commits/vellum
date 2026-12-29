package com.vellum.reader.data.sync

import com.vellum.reader.core.result.AppResult
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.local.dao.SyncDao
import com.vellum.reader.data.local.entity.PendingSyncEntity
import com.vellum.reader.data.sync.supabase.SupabaseClient
import com.vellum.reader.domain.model.SyncOperation
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

data class SyncResult(
    val pushed: Int,
    val failed: Int,
    val skipped: Boolean = false,
)

/**
 * Offline-first outbox. Writes are queued locally and drained when a Supabase session exists.
 * Z-Library credentials are never enqueued here — the session store is device-only.
 */
interface SyncRepository {
    suspend fun enqueue(entityType: String, entityId: String, operation: SyncOperation, payload: JSONObject)
    suspend fun syncNow(accessToken: String?): SyncResult
    fun observePendingCount(): Flow<Int>
}

class DefaultSyncRepository(
    private val syncDao: SyncDao,
    private val client: SupabaseClient,
    private val clock: TimeProvider = TimeProvider.Default,
) : SyncRepository {

    override suspend fun enqueue(
        entityType: String,
        entityId: String,
        operation: SyncOperation,
        payload: JSONObject,
    ) {
        syncDao.enqueue(
            PendingSyncEntity(
                entityType = entityType,
                entityId = entityId,
                operation = operation.name,
                payload = payload.toString(),
                createdAt = clock.nowMs(),
            ),
        )
    }

    override suspend fun syncNow(accessToken: String?): SyncResult {
        if (!client.isConfigured || accessToken.isNullOrBlank()) {
            return SyncResult(pushed = 0, failed = 0, skipped = true)
        }
        val pending = syncDao.pending()
        var pushed = 0
        var failed = 0
        for (action in pending) {
            val table = tableFor(action.entityType) ?: continue
            val payload = runCatching { JSONObject(action.payload) }.getOrNull() ?: continue
            when (client.upsert(table, payload, onConflict = "id", accessToken = accessToken)) {
                is AppResult.Success -> {
                    syncDao.delete(action.id)
                    pushed++
                }
                is AppResult.Failure -> {
                    syncDao.incrementAttempts(action.id)
                    failed++
                }
            }
        }
        return SyncResult(pushed = pushed, failed = failed)
    }

    override fun observePendingCount(): Flow<Int> = syncDao.observePendingCount()

    private fun tableFor(entityType: String): String? = when (entityType) {
        "book" -> "books"
        "like" -> "likes"
        "saved_book" -> "saved_books"
        "collection" -> "collections"
        "reading_progress" -> "reading_progress"
        "reading_stat" -> "reading_stats"
        "user_interest" -> "user_interests"
        else -> null
    }
}
