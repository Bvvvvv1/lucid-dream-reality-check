package com.dreamcheck.assistant.alarm

import com.dreamcheck.assistant.data.settings.SettingsRepository
import com.dreamcheck.assistant.domain.DiagnosticType
import com.dreamcheck.assistant.domain.ReminderSettings
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidReminderSchedulerTest {
    private val now = Instant.parse("2026-07-18T02:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("Asia/Shanghai"))

    @Test
    fun `available permission schedules one exact wakeup alarm with a UUID reminder id`() = runTest {
        val settings = FakeSettingsRepository(ReminderSettings(enabled = true))
        val alarms = FakeAlarmGateway(exactAlarmPermissionAvailable = true)
        val scheduler = scheduler(settings, alarms)

        scheduler.reschedule()

        assertEquals(1, alarms.scheduled.size)
        val scheduled = alarms.scheduled.single()
        assertEquals(AlarmType.RTC_WAKEUP, scheduled.type)
        assertEquals(Instant.parse("2026-07-18T02:15:00Z"), scheduled.triggerAt)
        assertTrue(runCatching { UUID.fromString(scheduled.reminderId) }.isSuccess)
        assertEquals(scheduled.triggerAt.toEpochMilli(), settings.current.nextScheduledAtEpochMillis)
    }

    @Test
    fun `settings reschedule cancels the old alarm before scheduling replacement`() = runTest {
        val settings = FakeSettingsRepository(ReminderSettings(enabled = true))
        val alarms = FakeAlarmGateway(exactAlarmPermissionAvailable = true)
        val scheduler = scheduler(settings, alarms)

        scheduler.reschedule()
        scheduler.reschedule()

        assertEquals(listOf("schedule", "cancel", "schedule"), alarms.calls)
    }

    @Test
    fun `missing exact alarm access records diagnostic clears next time and avoids alarm API`() = runTest {
        val settings = FakeSettingsRepository(
            ReminderSettings(enabled = true, nextScheduledAtEpochMillis = now.plusSeconds(900).toEpochMilli()),
        )
        val alarms = FakeAlarmGateway(exactAlarmPermissionAvailable = false)
        val diagnostics = FakeDiagnosticRecorder()
        val scheduler = scheduler(settings, alarms, diagnostics)

        scheduler.reschedule()

        assertEquals(listOf(DiagnosticType.EXACT_ALARM_PERMISSION_MISSING), diagnostics.types)
        assertNull(settings.current.nextScheduledAtEpochMillis)
        assertTrue(alarms.calls.isEmpty())
    }

    @Test
    fun `disabled settings cancel the current alarm and clear next time`() = runTest {
        val settings = FakeSettingsRepository(
            ReminderSettings(enabled = false, nextScheduledAtEpochMillis = now.plusSeconds(900).toEpochMilli()),
        )
        val alarms = FakeAlarmGateway(exactAlarmPermissionAvailable = true)

        scheduler(settings, alarms).reschedule()

        assertEquals(listOf("cancel"), alarms.calls)
        assertNull(settings.current.nextScheduledAtEpochMillis)
    }

    @Test
    fun `reschedule reads the current zone from its provider`() = runTest {
        val settings = FakeSettingsRepository(ReminderSettings(enabled = true))
        val alarms = FakeAlarmGateway(exactAlarmPermissionAvailable = true)
        var currentZone = ZoneId.of("Asia/Shanghai")
        val scheduler = AndroidReminderScheduler(
            settingsRepository = settings,
            alarmGateway = alarms,
            diagnosticRecorder = FakeDiagnosticRecorder(),
            clock = clock,
            zoneProvider = { currentZone },
        )

        scheduler.reschedule()
        currentZone = ZoneId.of("UTC")
        scheduler.reschedule()

        assertEquals(Instant.parse("2026-07-18T02:15:00Z"), alarms.scheduled.first().triggerAt)
        assertEquals(Instant.parse("2026-07-18T09:00:00Z"), alarms.scheduled.last().triggerAt)
    }

    @Test
    fun `long aligned reschedule persists and reuses one anchor`() = runTest {
        val settings = FakeSettingsRepository(
            ReminderSettings(enabled = true, intervalMinutes = 90),
        )
        val alarms = FakeAlarmGateway(exactAlarmPermissionAvailable = true)

        scheduler(settings, alarms, instant = Instant.parse("2026-07-18T03:30:00Z")).reschedule()
        val anchor = Instant.parse("2026-07-18T04:00:00Z").toEpochMilli()
        assertEquals(anchor, settings.current.alignmentAnchorAtEpochMillis)
        assertEquals(anchor, settings.current.nextScheduledAtEpochMillis)

        scheduler(settings, alarms, instant = Instant.parse("2026-07-18T03:45:00Z")).reschedule()
        assertEquals(anchor, alarms.scheduled.last().triggerAt.toEpochMilli())

        scheduler(settings, alarms, instant = Instant.parse("2026-07-18T04:05:00Z")).reschedule()
        assertEquals(Instant.parse("2026-07-18T05:30:00Z"), alarms.scheduled.last().triggerAt)
        assertEquals(anchor, settings.current.alignmentAnchorAtEpochMillis)
    }

    @Test
    fun `missing exact alarm permission keeps anchor but clears next trigger`() = runTest {
        val anchor = Instant.parse("2026-07-18T04:00:00Z").toEpochMilli()
        val settings = FakeSettingsRepository(
            ReminderSettings(
                enabled = true,
                intervalMinutes = 90,
                alignmentAnchorAtEpochMillis = anchor,
                nextScheduledAtEpochMillis = anchor,
            ),
        )

        scheduler(settings, FakeAlarmGateway(exactAlarmPermissionAvailable = false)).reschedule()

        assertEquals(anchor, settings.current.alignmentAnchorAtEpochMillis)
        assertNull(settings.current.nextScheduledAtEpochMillis)
    }

    @Test
    fun `clock reset clears old anchor before scheduling a new whole hour`() = runTest {
        val oldAnchor = Instant.parse("2026-07-18T01:00:00Z").toEpochMilli()
        val settings = FakeSettingsRepository(
            ReminderSettings(
                enabled = true,
                intervalMinutes = 90,
                alignmentAnchorAtEpochMillis = oldAnchor,
                nextScheduledAtEpochMillis = Instant.parse("2026-07-18T02:30:00Z").toEpochMilli(),
            ),
        )
        val alarms = FakeAlarmGateway(exactAlarmPermissionAvailable = true)

        scheduler(settings, alarms).resetAlignmentAndReschedule()

        val newAnchor = Instant.parse("2026-07-18T03:00:00Z").toEpochMilli()
        assertEquals(newAnchor, settings.current.alignmentAnchorAtEpochMillis)
        assertEquals(newAnchor, settings.current.nextScheduledAtEpochMillis)
    }

    private fun scheduler(
        settings: FakeSettingsRepository,
        alarms: FakeAlarmGateway,
        diagnostics: FakeDiagnosticRecorder = FakeDiagnosticRecorder(),
        instant: Instant = now,
    ) = AndroidReminderScheduler(
        settingsRepository = settings,
        alarmGateway = alarms,
        diagnosticRecorder = diagnostics,
        clock = Clock.fixed(instant, ZoneId.of("Asia/Shanghai")),
        zoneProvider = { ZoneId.of("Asia/Shanghai") },
    )

    private class FakeSettingsRepository(initial: ReminderSettings) : SettingsRepository {
        private val state = MutableStateFlow(initial)
        val current: ReminderSettings get() = state.value
        override val settings: Flow<ReminderSettings> = state

        override suspend fun update(settings: ReminderSettings) {
            state.value = settings
        }
    }

    private class FakeAlarmGateway(
        private val exactAlarmPermissionAvailable: Boolean,
    ) : AlarmGateway {
        val scheduled = mutableListOf<ScheduledAlarm>()
        val calls = mutableListOf<String>()

        override fun canScheduleExactAlarms(): Boolean = exactAlarmPermissionAvailable

        override fun scheduleExactAndAllowWhileIdle(alarm: ScheduledAlarm) {
            calls += "schedule"
            scheduled += alarm
        }

        override fun cancelCurrent() {
            calls += "cancel"
        }
    }

    private class FakeDiagnosticRecorder : DiagnosticRecorder {
        val types = mutableListOf<DiagnosticType>()

        override suspend fun record(type: DiagnosticType) {
            types += type
        }
    }
}
