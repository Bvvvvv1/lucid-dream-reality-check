package com.dreamcheck.assistant.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.domain.Resolution
import java.time.Instant
import java.time.LocalDate

@Entity(
    tableName = "reminder_events",
    indices = [Index(value = ["localDate"])],
)
data class ReminderEventEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "scheduledAtEpochMillis") val scheduledAt: Instant,
    @ColumnInfo(name = "triggeredAtEpochMillis") val triggeredAt: Instant?,
    @ColumnInfo(name = "resolvedAtEpochMillis") val resolvedAt: Instant?,
    val localDate: LocalDate,
    val messageIndex: Int,
    val status: String,
    val resolution: String?,
)

fun ReminderEvent.toEntity() = ReminderEventEntity(
    id = id,
    scheduledAt = scheduledAt,
    triggeredAt = triggeredAt,
    resolvedAt = resolvedAt,
    localDate = localDate,
    messageIndex = messageIndex,
    status = status.name,
    resolution = resolution?.name,
)

fun ReminderEventEntity.toDomain() = ReminderEvent(
    id = id,
    scheduledAt = scheduledAt,
    triggeredAt = triggeredAt,
    resolvedAt = resolvedAt,
    localDate = localDate,
    messageIndex = messageIndex,
    status = ReminderStatus.valueOf(status),
    resolution = resolution?.let(Resolution::valueOf),
)
