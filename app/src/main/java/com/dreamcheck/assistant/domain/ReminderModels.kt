package com.dreamcheck.assistant.domain

import java.time.Instant
import java.time.LocalDate

data class ReminderEvent(
    val id: String,
    val scheduledAt: Instant,
    val triggeredAt: Instant?,
    val resolvedAt: Instant?,
    val localDate: LocalDate,
    val messageIndex: Int,
    val status: ReminderStatus,
    val resolution: Resolution?,
)

enum class ReminderStatus {
    PENDING,
    SUCCESS,
    IGNORED,
}

enum class Resolution {
    BUTTON,
    SWIPE,
    TIMEOUT,
    PAUSED,
}

data class DiagnosticEvent(
    val id: String,
    val type: DiagnosticType,
    val occurredAt: Instant,
)

enum class DiagnosticType {
    DELIVERY_FAILED,
    EXACT_ALARM_PERMISSION_MISSING,
}
