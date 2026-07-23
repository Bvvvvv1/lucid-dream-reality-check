package com.dreamcheck.assistant.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DiagnosticEventDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: DiagnosticEventEntity)

    @Query("SELECT * FROM diagnostic_events ORDER BY occurredAtEpochMillis")
    suspend fun all(): List<DiagnosticEventEntity>
}
