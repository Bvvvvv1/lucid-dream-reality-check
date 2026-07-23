package com.dreamcheck.assistant.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

data class DailyOutcomeCounts(
    val success: Int,
    val ignored: Int,
)

@Dao
interface ReminderEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: ReminderEventEntity): Long

    @Query(
        """
        UPDATE reminder_events
        SET status = :status,
            resolution = :resolution,
            resolvedAtEpochMillis = :resolvedAtEpochMillis
        WHERE id = :id AND status = 'PENDING'
        """,
    )
    suspend fun resolvePending(
        id: String,
        status: String,
        resolution: String,
        resolvedAtEpochMillis: Long,
    ): Int

    @Query("DELETE FROM reminder_events WHERE id = :id AND status = 'PENDING'")
    suspend fun deletePending(id: String): Int

    @Query(
        """
        UPDATE reminder_events
        SET status = 'IGNORED',
            resolution = 'TIMEOUT',
            resolvedAtEpochMillis = :resolvedAtEpochMillis
        WHERE status = 'PENDING'
          AND triggeredAtEpochMillis IS NOT NULL
          AND triggeredAtEpochMillis <= :expiredBeforeEpochMillis
        """,
    )
    suspend fun recoverExpiredPending(
        expiredBeforeEpochMillis: Long,
        resolvedAtEpochMillis: Long,
    ): Int

    @Query("SELECT * FROM reminder_events WHERE localDate = :date ORDER BY scheduledAtEpochMillis")
    fun observeForDate(date: LocalDate): Flow<List<ReminderEventEntity>>

    @Query(
        """
        SELECT * FROM reminder_events
        WHERE localDate >= :startInclusive AND localDate < :endExclusive
        ORDER BY scheduledAtEpochMillis
        """,
    )
    fun observeRange(
        startInclusive: LocalDate,
        endExclusive: LocalDate,
    ): Flow<List<ReminderEventEntity>>

    @Query("SELECT * FROM reminder_events WHERE id = :id")
    suspend fun eventById(id: String): ReminderEventEntity?

    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN status = 'SUCCESS' THEN 1 ELSE 0 END), 0) AS success,
               COALESCE(SUM(CASE WHEN status = 'IGNORED' THEN 1 ELSE 0 END), 0) AS ignored
        FROM reminder_events
        WHERE localDate = :date AND status IN ('SUCCESS', 'IGNORED')
        """,
    )
    suspend fun dailyOutcomeCounts(date: LocalDate): DailyOutcomeCounts
}
