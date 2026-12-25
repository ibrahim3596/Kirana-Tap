package com.retailpos.app.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(tableName = "sync_outbox")
data class SyncOutboxEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String,
    val createdAtEpochMs: Long,
    val attempts: Int = 0,
    val lastError: String? = null,
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val key: String,
    val value: String,
)

@Dao
interface SyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun enqueue(item: SyncOutboxEntity)

    @Query("SELECT * FROM sync_outbox WHERE attempts < :maxAttempts ORDER BY createdAtEpochMs ASC LIMIT :limit")
    fun pending(limit: Int = 100, maxAttempts: Int = 5): List<SyncOutboxEntity>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE attempts < 5")
    fun pendingCount(): Int

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE attempts >= :maxAttempts")
    fun deadLetterCount(maxAttempts: Int = 5): Int

    @Query("DELETE FROM sync_outbox WHERE id IN (:ids)")
    fun deleteByIds(ids: List<String>)

    @Query("UPDATE sync_outbox SET attempts = attempts + 1, lastError = :error WHERE id = :id")
    fun markFailed(id: String, error: String)

    @Query("UPDATE sync_outbox SET attempts = :maxAttempts, lastError = :error WHERE id = :id")
    fun markPermanentlyFailed(id: String, error: String, maxAttempts: Int = 5)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun putState(state: SyncStateEntity)

    @Query("SELECT value FROM sync_state WHERE key = :key LIMIT 1")
    fun getState(key: String): String?

    @Query("DELETE FROM sync_state WHERE key = :key")
    fun clearState(key: String)

    @Query("DELETE FROM sync_state WHERE key LIKE 'last_pull_%' OR key LIKE 'lww_%'")
    fun clearPullAndLwwCursors()

    @Query("DELETE FROM sync_outbox")
    fun clearOutbox()

    @Query("DELETE FROM sync_state")
    fun clearAllState()
}
