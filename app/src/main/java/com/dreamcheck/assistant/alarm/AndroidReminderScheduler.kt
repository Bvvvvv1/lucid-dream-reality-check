package com.dreamcheck.assistant.alarm

import com.dreamcheck.assistant.data.settings.SettingsRepository
import java.time.Clock
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.first

class AndroidReminderScheduler(
    private val settingsRepository: SettingsRepository,
    private val alarmGateway: AlarmGateway,
    private val diagnosticRecorder: DiagnosticRecorder,
    private val clock: Clock,
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val scheduleCalculator: ScheduleCalculator = ScheduleCalculator(),
) : ReminderScheduler {
    override suspend fun reschedule() {
        val settings = settingsRepository.settings.first()
        if (!settings.enabled) {
            cancel()
            return
        }
        if (!alarmGateway.canScheduleExactAlarms()) {
            diagnosticRecorder.record(com.dreamcheck.assistant.domain.DiagnosticType.EXACT_ALARM_PERMISSION_MISSING)
            settingsRepository.update(settings.copy(nextScheduledAtEpochMillis = null))
            return
        }

        if (settings.nextScheduledAtEpochMillis != null) {
            alarmGateway.cancelCurrent()
        }
        when (val next = scheduleCalculator.next(clock.instant(), settings, zoneProvider())) {
            NextSchedule.Disabled -> cancel()
            is NextSchedule.At -> {
                val alarm = ScheduledAlarm(reminderId = UUID.randomUUID().toString(), triggerAt = next.instant)
                alarmGateway.scheduleExactAndAllowWhileIdle(alarm)
                settingsRepository.update(
                    settings.copy(
                        nextScheduledAtEpochMillis = alarm.triggerAt.toEpochMilli(),
                        alignmentAnchorAtEpochMillis = next.alignmentAnchorAtEpochMillis,
                    ),
                )
            }
        }
    }

    override suspend fun resetAlignmentAndReschedule() {
        val settings = settingsRepository.settings.first()
        if (settings.alignmentAnchorAtEpochMillis != null) {
            settingsRepository.update(settings.copy(alignmentAnchorAtEpochMillis = null))
        }
        reschedule()
    }

    override suspend fun cancel() {
        alarmGateway.cancelCurrent()
        val settings = settingsRepository.settings.first()
        if (settings.nextScheduledAtEpochMillis != null) {
            settingsRepository.update(settings.copy(nextScheduledAtEpochMillis = null))
        }
    }
}
