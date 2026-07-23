package com.dreamcheck.assistant.alarm

import com.dreamcheck.assistant.domain.DiagnosticType
import java.time.Instant

object AlarmContract {
    const val EXTRA_REMINDER_ID = "com.dreamcheck.assistant.extra.REMINDER_ID"
    const val EXTRA_SCHEDULED_AT_EPOCH_MILLIS = "com.dreamcheck.assistant.extra.SCHEDULED_AT_EPOCH_MILLIS"
    const val CURRENT_ALARM_REQUEST_CODE = 7_218
}

enum class AlarmType {
    RTC_WAKEUP,
}

data class ScheduledAlarm(
    val reminderId: String,
    val triggerAt: Instant,
    val type: AlarmType = AlarmType.RTC_WAKEUP,
)

interface DiagnosticRecorder {
    suspend fun record(type: DiagnosticType)
}
