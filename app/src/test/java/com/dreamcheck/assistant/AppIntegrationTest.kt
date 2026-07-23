package com.dreamcheck.assistant

import com.dreamcheck.assistant.alarm.ReminderScheduler
import com.dreamcheck.assistant.data.settings.SettingsRepository
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.permission.PermissionHealth
import com.dreamcheck.assistant.permission.PermissionHealthState
import com.dreamcheck.assistant.permission.PermissionItem
import com.dreamcheck.assistant.permission.PermissionKind
import com.dreamcheck.assistant.reminder.ReminderActivity
import com.dreamcheck.assistant.ui.MainActivity
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppIntegrationTest {
    private val now = Instant.parse("2026-07-19T02:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun productionContainer_exposesTheSingleProcessDependencies() {
        val dependencyNames = AppContainer::class.java.methods.map { it.name.removePrefix("get").replaceFirstChar { character -> character.lowercase() } }

        assertEquals(
            listOf("database", "mainViewModel", "reminderCoordinator", "reminderScheduler", "settingsRepository"),
            dependencyNames.filter {
                it in setOf("database", "mainViewModel", "reminderCoordinator", "reminderScheduler", "settingsRepository")
            }.sorted(),
        )
    }

    @Test
    fun foreground_repairsMissingFutureScheduleWhenEnabledAndCriticalPermissionsReady() = runTest {
        val settings = FakeSettings(ReminderSettings(enabled = true, nextScheduledAtEpochMillis = null))
        val permissions = FakePermissions(criticalPermissionsReady = true)
        val scheduler = FakeScheduler()

        ForegroundScheduleRepairer(settings, permissions, scheduler, clock).onAppForeground()

        assertEquals(1, permissions.refreshCalls)
        assertEquals(1, scheduler.rescheduleCalls)
        assertEquals(0, scheduler.cancelCalls)
    }

    @Test
    fun foreground_recoversExpiredPendingBeforeRepairingSchedule() = runTest {
        val outcomes = RecoveringOutcomes()

        ForegroundScheduleRepairer(
            settingsRepository = FakeSettings(ReminderSettings(enabled = true, nextScheduledAtEpochMillis = now.plusSeconds(900).toEpochMilli())),
            permissionHealth = FakePermissions(criticalPermissionsReady = true),
            scheduler = FakeScheduler(),
            clock = clock,
            outcomeRepository = outcomes,
        ).onAppForeground()

        assertEquals(1, outcomes.recoveryCalls)
    }

    @Test
    fun foreground_keepsValidFutureScheduleWithoutDuplicateAlarm() = runTest {
        val settings = FakeSettings(ReminderSettings(enabled = true, nextScheduledAtEpochMillis = now.plusSeconds(900).toEpochMilli()))
        val scheduler = FakeScheduler()

        ForegroundScheduleRepairer(settings, FakePermissions(criticalPermissionsReady = true), scheduler, clock).onAppForeground()

        assertEquals(0, scheduler.rescheduleCalls)
        assertEquals(0, scheduler.cancelCalls)
    }

    @Test
    fun foreground_keepsValidScheduleWhenFullScreenPermissionWasRevoked() = runTest {
        val settings = FakeSettings(ReminderSettings(enabled = true, nextScheduledAtEpochMillis = now.plusSeconds(900).toEpochMilli()))
        val scheduler = FakeScheduler()

        ForegroundScheduleRepairer(settings, FakePermissions(criticalPermissionsReady = true, fullScreenReady = false), scheduler, clock).onAppForeground()

        assertEquals(0, scheduler.cancelCalls)
        assertEquals(0, scheduler.rescheduleCalls)
    }

    @Test
    fun foreground_cancelsScheduleWhenCriticalPermissionWasRevoked() = runTest {
        val settings = FakeSettings(ReminderSettings(enabled = true, nextScheduledAtEpochMillis = now.plusSeconds(900).toEpochMilli()))
        val scheduler = FakeScheduler()

        ForegroundScheduleRepairer(settings, FakePermissions(criticalPermissionsReady = false), scheduler, clock).onAppForeground()

        assertEquals(1, scheduler.cancelCalls)
        assertEquals(0, scheduler.rescheduleCalls)
    }

    @Test
    fun concurrentForegroundCalls_scheduleOnlyOnceAfterTheFirstUpdatesSettings() = runTest {
        val settings = FakeSettings(ReminderSettings(enabled = true, nextScheduledAtEpochMillis = null))
        val scheduler = UpdatingScheduler(settings, now.plusSeconds(900).toEpochMilli())
        val repairer = ForegroundScheduleRepairer(settings, FakePermissions(criticalPermissionsReady = true), scheduler, clock)

        coroutineScope {
            listOf(async { repairer.onAppForeground() }, async { repairer.onAppForeground() }).awaitAll()
        }

        assertEquals(1, scheduler.rescheduleCalls)
    }

    @Test
    fun reminderActivityDoesNotStartMainForegroundRecovery() {
        var foregroundTransitions = 0
        val tracker = MainActivityForegroundTracker { foregroundTransitions++ }

        tracker.onActivityStarted(ReminderActivity::class.java)
        tracker.onActivityStarted(MainActivity::class.java)
        tracker.onActivityStarted(MainActivity::class.java)
        tracker.onActivityStopped(MainActivity::class.java)
        tracker.onActivityStopped(MainActivity::class.java)

        assertEquals(1, foregroundTransitions)
    }

    @Test
    fun invalidInterval_usesReadableChineseValidation() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            ReminderSettings(intervalMinutes = 0)
        }

        assertEquals("提醒间隔必须是 1 至 120 分钟之间的整数", error.message)
    }

    private class FakeSettings(initial: ReminderSettings) : SettingsRepository {
        override val settings = MutableStateFlow(initial)
        val current: ReminderSettings get() = settings.value
        override suspend fun update(settings: ReminderSettings) {
            this.settings.value = settings
        }
    }

    private class FakeScheduler : ReminderScheduler {
        var rescheduleCalls = 0
        var cancelCalls = 0
        override suspend fun reschedule() { rescheduleCalls++ }
        override suspend fun cancel() { cancelCalls++ }
    }

    private class UpdatingScheduler(
        private val settings: FakeSettings,
        private val futureEpochMillis: Long,
    ) : ReminderScheduler {
        var rescheduleCalls = 0
        override suspend fun reschedule() {
            rescheduleCalls++
            yield()
            settings.update(settings.current.copy(nextScheduledAtEpochMillis = futureEpochMillis))
        }
        override suspend fun cancel() = Unit
    }

    private class RecoveringOutcomes : com.dreamcheck.assistant.reminder.OutcomeRepository {
        var recoveryCalls = 0
        override suspend fun recoverExpiredPending(): Int = 0.also { recoveryCalls++ }
        override suspend fun createPending(event: com.dreamcheck.assistant.domain.ReminderEvent) = error("unused")
        override suspend fun discardPendingAfterDeliveryFailure(id: String) = error("unused")
        override suspend fun resolve(id: String, status: com.dreamcheck.assistant.domain.ReminderStatus, resolution: com.dreamcheck.assistant.domain.Resolution) = error("unused")
        override fun observeToday(date: java.time.LocalDate): kotlinx.coroutines.flow.Flow<List<com.dreamcheck.assistant.domain.ReminderEvent>> = kotlinx.coroutines.flow.emptyFlow()
        override suspend fun dailyStatistics(date: java.time.LocalDate) = error("unused")
    }

    private class FakePermissions(
        criticalPermissionsReady: Boolean,
        fullScreenReady: Boolean = criticalPermissionsReady,
    ) : PermissionHealth {
        var refreshCalls = 0
        override val health = MutableStateFlow(
            PermissionHealthState(
                PermissionKind.entries.map { kind ->
                    PermissionItem(
                        kind,
                        when (kind) {
                            PermissionKind.NOTIFICATIONS,
                            PermissionKind.EXACT_ALARM -> criticalPermissionsReady
                            PermissionKind.FULL_SCREEN -> fullScreenReady
                            else -> true
                        },
                    )
                },
            ),
        )
        override fun refresh() { refreshCalls++ }
    }
}
