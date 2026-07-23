package com.dreamcheck.assistant.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.dreamcheck.assistant.domain.DiagnosticType
import java.time.Instant

@Entity(tableName = "diagnostic_events")
data class DiagnosticEventEntity(
    @PrimaryKey val id: String,
    val type: DiagnosticType,
    @ColumnInfo(name = "occurredAtEpochMillis") val occurredAt: Instant,
)
