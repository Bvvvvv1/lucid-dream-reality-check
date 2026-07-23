package com.dreamcheck.assistant.ui

import com.dreamcheck.assistant.alarm.ReminderScheduler
import com.dreamcheck.assistant.data.settings.SettingsRepository
import com.dreamcheck.assistant.domain.DiagnosticType
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderMode
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.domain.Resolution
import com.dreamcheck.assistant.domain.TimeWindow
import com.dreamcheck.assistant.domain.VibrationIntensity
import com.dreamcheck.assistant.permission.PermissionHealth
import com.dreamcheck.assistant.permission.PermissionHealthState
import com.dreamcheck.assistant.permission.PermissionItem
import com.dreamcheck.assistant.permission.PermissionKind
import com.dreamcheck.assistant.reminder.OutcomeRepository
import com.dreamcheck.assistant.reminder.VibrationPreviewer
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZoneId
import java.time.YearMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val date = LocalDate.of(2026, 7, 18)
    private val clock = Clock.fixed(Instant.parse("2026-07-18T02:00:00Z"), ZoneOffset.UTC)

    @Test
    fun initialState_combinesSettingsTodayEventsStatisticsPermissionAndDiagnostics() = runTest {
        val outcomes = FakeOutcomes(listOf(event("success", ReminderStatus.SUCCESS, Resolution.BUTTON)))
        val permissions = FakePermissions(exactAlarmReady = true)
        val diagnostics = MutableStateFlow(
            DiagnosticsSnapshot(lastRescheduleReason = "设置已更新", lastDeliveryFailure = "无"),
        )
        val viewModel = viewModel(outcomes = outcomes, permissions = permissions, diagnostics = diagnostics)

        advanceUntilIdle()

        with(viewModel.uiState.value) {
            assertTrue(settings.enabled)
            assertEquals(1, todayEvents.size)
            assertEquals(1, statistics.success)
            assertEquals(0, statistics.ignored)
            assertTrue(permissionHealth.exactAlarmReady)
            assertEquals("设置已更新", this.diagnostics.lastRescheduleReason)
        }
    }

    @Test
    fun calendar_startsOnLocalCurrentMonthAndObservesItsHalfOpenRange() = runTest {
        val outcomes = FakeOutcomes(emptyList())
        val viewModel = viewModel(outcomes = outcomes)

        advanceUntilIdle()

        assertEquals(YearMonth.of(2026, 7), viewModel.uiState.value.calendarMonth)
        assertEquals(
            listOf(LocalDate.of(2026, 7, 1) to LocalDate.of(2026, 8, 1)),
            outcomes.observedRanges,
        )
    }

    @Test
    fun calendarMonthChange_switchesRepositoryRangeWithoutChangingToday() = runTest {
        val outcomes = FakeOutcomes(emptyList())
        val viewModel = viewModel(outcomes = outcomes)
        advanceUntilIdle()

        viewModel.onCalendarMonthChanged(YearMonth.of(2026, 8))
        advanceUntilIdle()

        assertEquals(YearMonth.of(2026, 8), viewModel.uiState.value.calendarMonth)
        assertEquals(
            LocalDate.of(2026, 8, 1) to LocalDate.of(2026, 9, 1),
            outcomes.observedRanges.last(),
        )
        assertEquals(listOf(date, date), outcomes.observedDates)
    }

    @Test
    fun enabling_equalStartAndEnd_isRejectedWithChineseValidation() = runTest {
        val viewModel = viewModel(settings = ReminderSettings(enabled = false))

        viewModel.onStartTimeChanged(LocalTime.of(9, 0))
        viewModel.onEndTimeChanged(LocalTime.of(9, 0))
        viewModel.onEnabledChanged(true)
        advanceUntilIdle()

        assertEquals("开始时间和结束时间不能相同", viewModel.uiState.value.validationError)
        assertFalse(viewModel.uiState.value.settings.enabled)
    }

    @Test
    fun intervalChange_cancelsAndReschedulesImmediately_andUsesExactChoices() = runTest {
        val scheduler = FakeScheduler()
        val viewModel = viewModel(scheduler = scheduler)

        viewModel.onIntervalChanged(30)
        advanceUntilIdle()

        assertEquals(1, scheduler.cancelCalls)
        assertEquals(1, scheduler.rescheduleCalls)
        assertEquals(30, viewModel.uiState.value.settings.intervalMinutes)
    }

    @Test
    fun switchingToAligned_normalizesSeventeenAndReschedulesOnce() = runTest {
        val settings = FakeSettings(
            ReminderSettings(
                enabled = true,
                reminderMode = ReminderMode.CONTINUOUS,
                intervalMinutes = 17,
                alignmentAnchorAtEpochMillis = null,
            ),
        )
        val scheduler = FakeScheduler()
        val viewModel = viewModel(settingsRepository = settings, scheduler = scheduler)

        viewModel.onReminderModeChanged(ReminderMode.ALIGNED)
        advanceUntilIdle()

        assertEquals(ReminderMode.ALIGNED, settings.settings.value.reminderMode)
        assertEquals(15, settings.settings.value.intervalMinutes)
        assertEquals(listOf("cancel", "reschedule"), scheduler.operations)
    }

    @Test
    fun switchingModeWhileDisabled_savesWithoutScheduling() = runTest {
        val settings = FakeSettings(
            ReminderSettings(
                enabled = false,
                reminderMode = ReminderMode.CONTINUOUS,
                intervalMinutes = 17,
            ),
        )
        val scheduler = FakeScheduler()
        val viewModel = viewModel(settingsRepository = settings, scheduler = scheduler)

        viewModel.onReminderModeChanged(ReminderMode.ALIGNED)
        advanceUntilIdle()

        assertEquals(15, settings.settings.value.intervalMinutes)
        assertTrue(scheduler.operations.isEmpty())
    }

    @Test
    fun alignedModeRejectsSeventeen_withoutChangingSettingsOrScheduling() = runTest {
        val settings = FakeSettings(ReminderSettings(reminderMode = ReminderMode.ALIGNED))
        val scheduler = FakeScheduler()
        val viewModel = viewModel(settingsRepository = settings, scheduler = scheduler)

        viewModel.onIntervalChanged(17)
        advanceUntilIdle()

        assertEquals(15, settings.settings.value.intervalMinutes)
        assertEquals("设置操作失败", viewModel.uiState.value.operationWarning)
        assertTrue(scheduler.operations.isEmpty())
    }

    @Test
    fun intervalChange_clearsLongAlignmentAnchor() = runTest {
        val settings = FakeSettings(
            ReminderSettings(
                enabled = true,
                intervalMinutes = 90,
                alignmentAnchorAtEpochMillis = 1_784_342_400_000L,
            ),
        )
        val viewModel = viewModel(settingsRepository = settings)

        viewModel.onIntervalChanged(100)
        advanceUntilIdle()

        assertNull(settings.settings.value.alignmentAnchorAtEpochMillis)
    }

    @Test
    fun disabling_clearsAnchorAndDoesNotReschedule() = runTest {
        val settings = FakeSettings(
            ReminderSettings(
                enabled = true,
                intervalMinutes = 90,
                alignmentAnchorAtEpochMillis = 1_784_342_400_000L,
            ),
        )
        val scheduler = FakeScheduler()
        val viewModel = viewModel(settingsRepository = settings, scheduler = scheduler)

        viewModel.onEnabledChanged(false)
        advanceUntilIdle()

        assertNull(settings.settings.value.alignmentAnchorAtEpochMillis)
        assertEquals(1, scheduler.cancelCalls)
        assertEquals(0, scheduler.rescheduleCalls)
    }

    @Test
    fun vibrationSelection_isPersistedAndPreviewedOnce() = runTest {
        val settings = FakeSettings(
            ReminderSettings(vibrationIntensity = VibrationIntensity.LIGHT),
        )
        val previewer = FakePreviewer()
        val viewModel = viewModel(settingsRepository = settings, previewer = previewer)

        viewModel.onVibrationIntensityChanged(VibrationIntensity.STRONG)
        advanceUntilIdle()

        assertEquals(
            VibrationIntensity.STRONG,
            settings.settings.value.vibrationIntensity,
        )
        assertEquals(listOf(VibrationIntensity.STRONG), previewer.intensities)
    }


    @Test
    fun intervalChanges_areCommittedInFifoOrderWithoutConcurrentOverwrite() = runTest {
        val settings = BlockingSettings(ReminderSettings(enabled = true, intervalMinutes = 15))
        val scheduler = FakeScheduler()
        val viewModel = viewModel(settingsRepository = settings, scheduler = scheduler)

        viewModel.onIntervalChanged(20)
        runCurrent()
        viewModel.onIntervalChanged(120)
        runCurrent()

        assertTrue(settings.firstUpdateStarted.isCompleted)
        assertEquals(1, settings.maxConcurrentUpdates)
        assertEquals(listOf(20), settings.updatedIntervals)

        settings.releaseFirstUpdate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(20, 120), settings.updatedIntervals)
        assertEquals(120, viewModel.uiState.value.settings.intervalMinutes)
        assertEquals(listOf("cancel", "reschedule", "cancel", "reschedule"), scheduler.operations)
        assertEquals(1, settings.maxConcurrentUpdates)
    }

    @Test
    fun successfulSettingsOperation_clearsPreviousOperationWarning() = runTest {
        val scheduler = FakeScheduler(rescheduleFailures = ArrayDeque(listOf(IllegalStateException("boom"))))
        val viewModel = viewModel(scheduler = scheduler)

        viewModel.onIntervalChanged(20)
        advanceUntilIdle()
        assertEquals("设置操作失败", viewModel.uiState.value.operationWarning)

        viewModel.onIntervalChanged(30)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.operationWarning)
    }

    @Test
    fun pausing_cancelsAndResolvesActiveReminderAsIgnoredPaused() = runTest {
        val scheduler = FakeScheduler()
        val commands = FakeCommands()
        val viewModel = viewModel(scheduler = scheduler, commands = commands)

        viewModel.onEnabledChanged(false)
        advanceUntilIdle()

        assertEquals(1, scheduler.cancelCalls)
        assertEquals(1, commands.pauseCalls)
    }

    @Test
    fun missingExactAlarm_hidesNextReminderAndShowsActionableWarning() = runTest {
        val viewModel = viewModel(
            permissions = FakePermissions(exactAlarmReady = false),
            settings = ReminderSettings(enabled = true, nextScheduledAtEpochMillis = 1_784_338_800_000),
        )

        advanceUntilIdle()

        assertNull(viewModel.uiState.value.nextReminder)
        assertEquals("需要允许精确闹钟，才能安排下一次提醒", viewModel.uiState.value.scheduleWarning)
    }

    @Test
    fun testReminder_callsTestDeliveryWithoutChangingFormalCounts() = runTest {
        val outcomes = FakeOutcomes(listOf(event("success", ReminderStatus.SUCCESS, Resolution.BUTTON)))
        val commands = FakeCommands()
        val viewModel = viewModel(outcomes = outcomes, commands = commands)
        advanceUntilIdle()
        val before = viewModel.uiState.value.statistics

        viewModel.onTestReminder()
        advanceUntilIdle()

        assertEquals(1, commands.testDeliveryCalls)
        assertEquals(before, viewModel.uiState.value.statistics)
    }

    @Test
    fun failedTestDelivery_isReportedAsAnOperationWarning() = runTest {
        val viewModel = viewModel(commands = FakeCommands(testFailure = IllegalStateException("boom")))

        viewModel.onTestReminder()
        advanceUntilIdle()

        assertEquals("设置操作失败", viewModel.uiState.value.operationWarning)
    }

    @Test
    fun bufferedMutation_cancelledWithActor_isReportedAsUndelivered() = runTest {
        val actorParent = SupervisorJob()
        val settings = FakeSettings(ReminderSettings(intervalMinutes = 15))
        val scheduler = FakeScheduler()
        val commands = BlockingCancellationCommands()
        val viewModel = viewModel(
            settingsRepository = settings,
            scheduler = scheduler,
            commands = commands,
            scope = CoroutineScope(actorParent + StandardTestDispatcher(testScheduler)),
        )

        viewModel.onTestReminder()
        runCurrent()
        assertTrue(commands.started.isCompleted)

        viewModel.onIntervalChanged(20)
        runCurrent()
        assertEquals(15, viewModel.uiState.value.settings.intervalMinutes)

        commands.release.complete(Unit)
        advanceUntilIdle()

        assertEquals(15, viewModel.uiState.value.settings.intervalMinutes)
        assertEquals(0, scheduler.cancelCalls)
        assertEquals(0, scheduler.rescheduleCalls)
        assertEquals("设置操作失败", viewModel.uiState.value.operationWarning)
        actorParent.cancel()
    }
    @Test
    fun actorCancellation_closesQueueAndRejectsLaterIntervalMutation() = runTest {
        val actorParent = SupervisorJob()
        val settings = FakeSettings(ReminderSettings(intervalMinutes = 15))
        val scheduler = FakeScheduler()
        val commands = FakeCommands(testFailure = kotlinx.coroutines.CancellationException("cancel actor"))
        val viewModel = viewModel(
            settingsRepository = settings,
            scheduler = scheduler,
            commands = commands,
            scope = CoroutineScope(actorParent + StandardTestDispatcher(testScheduler)),
        )

        viewModel.onTestReminder()
        advanceUntilIdle()
        assertEquals(1, commands.testDeliveryCalls)
        assertTrue(actorParent.isActive)

        viewModel.onIntervalChanged(20)
        advanceUntilIdle()

        assertEquals(15, viewModel.uiState.value.settings.intervalMinutes)
        assertEquals(0, scheduler.cancelCalls)
        assertEquals(0, scheduler.rescheduleCalls)
        assertEquals("设置操作失败", viewModel.uiState.value.operationWarning)
        actorParent.cancel()
    }
    @Test
    fun dateRollover_switchesObservedLocalDate() = runTest {
        val dates = MutableStateFlow(date)
        val outcomes = FakeOutcomes(emptyList())
        val viewModel = viewModel(outcomes = outcomes, dates = dates)
        advanceUntilIdle()

        dates.value = date.plusDays(1)
        advanceUntilIdle()

        assertEquals(date.plusDays(1), viewModel.uiState.value.date)
        assertEquals(listOf(date, date.plusDays(1)), outcomes.observedDates)
    }

    @Test
    fun zoneProviderChange_emitsTheNewLocalDateOnTheNextTick() = runTest {
        var currentZone: ZoneId = ZoneOffset.UTC
        val outcomes = FakeOutcomes(emptyList())
        val viewModel = MainViewModel(
            settingsRepository = FakeSettings(ReminderSettings()),
            outcomeRepository = outcomes,
            scheduler = FakeScheduler(),
            reminderCommands = FakeCommands(),
            vibrationPreviewer = FakePreviewer(),
            permissionHealth = FakePermissions(exactAlarmReady = true),
            diagnostics = DiagnosticsSource { MutableStateFlow(DiagnosticsSnapshot()) },
            clock = clock,
            zoneId = ZoneOffset.UTC,
            zoneProvider = { currentZone },
            dispatcher = StandardTestDispatcher(testScheduler),
            scope = backgroundScope,
        )

        runCurrent()
        assertEquals(date, viewModel.uiState.value.date)

        currentZone = ZoneId.of("America/Los_Angeles")
        advanceTimeBy(60_000L)
        runCurrent()

        assertEquals(date.minusDays(1), viewModel.uiState.value.date)
        assertEquals(listOf(date, date.minusDays(1)), outcomes.observedDates)
    }
    private fun TestScope.viewModel(
        settings: ReminderSettings = ReminderSettings(
            enabled = true,
            window = TimeWindow(LocalTime.of(9, 0), LocalTime.of(22, 0)),
            nextScheduledAtEpochMillis = 1_784_338_800_000,
        ),
        outcomes: FakeOutcomes = FakeOutcomes(emptyList()),
        scheduler: FakeScheduler = FakeScheduler(),
        commands: ReminderCommands = FakeCommands(),
        permissions: FakePermissions = FakePermissions(exactAlarmReady = true),
        diagnostics: StateFlow<DiagnosticsSnapshot> = MutableStateFlow(DiagnosticsSnapshot()),
        dates: Flow<LocalDate> = MutableStateFlow(date),
        settingsRepository: SettingsRepository = FakeSettings(settings),
        previewer: VibrationPreviewer = FakePreviewer(),
        scope: CoroutineScope = CoroutineScope(StandardTestDispatcher(testScheduler)),
    ): MainViewModel = MainViewModel(
        settingsRepository = settingsRepository,
        outcomeRepository = outcomes,
        scheduler = scheduler,
        reminderCommands = commands,
        vibrationPreviewer = previewer,
        permissionHealth = permissions,
        diagnostics = DiagnosticsSource { diagnostics },
        clock = clock,
        zoneId = ZoneOffset.UTC,
        dates = dates,
        dispatcher = StandardTestDispatcher(testScheduler),
        scope = scope,
    )

    private fun event(id: String, status: ReminderStatus, resolution: Resolution) = ReminderEvent(
        id = id,
        scheduledAt = Instant.parse("2026-07-18T02:00:00Z"),
        triggeredAt = Instant.parse("2026-07-18T02:00:00Z"),
        resolvedAt = Instant.parse("2026-07-18T02:01:00Z"),
        localDate = date,
        messageIndex = 0,
        status = status,
        resolution = resolution,
    )

    private class FakeSettings(initial: ReminderSettings) : SettingsRepository {
        override val settings = MutableStateFlow(initial)
        override suspend fun update(settings: ReminderSettings) {
            this.settings.value = settings
        }
    }

    private class FakeOutcomes(initial: List<ReminderEvent>) : OutcomeRepository {
        private val events = MutableStateFlow(initial)
        val observedDates = mutableListOf<LocalDate>()
        val observedRanges = mutableListOf<Pair<LocalDate, LocalDate>>()
        override suspend fun createPending(event: ReminderEvent) = false
        override suspend fun discardPendingAfterDeliveryFailure(id: String) = false
        override suspend fun resolve(id: String, status: ReminderStatus, resolution: Resolution) = false
        override fun observeToday(date: LocalDate): Flow<List<ReminderEvent>> {
            observedDates += date
            return events
        }
        override fun observeRange(
            startInclusive: LocalDate,
            endExclusive: LocalDate,
        ): Flow<List<ReminderEvent>> {
            observedRanges += startInclusive to endExclusive
            return events
        }
        override suspend fun dailyStatistics(date: LocalDate) = error("derived by the view model")
    }

    private class FakeScheduler(
        private val rescheduleFailures: ArrayDeque<Throwable> = ArrayDeque(),
    ) : ReminderScheduler {
        var cancelCalls = 0
        var rescheduleCalls = 0
        val operations = mutableListOf<String>()
        override suspend fun reschedule() {
            rescheduleCalls++
            operations += "reschedule"
            rescheduleFailures.removeFirstOrNull()?.let { throw it }
        }
        override suspend fun cancel() {
            cancelCalls++
            operations += "cancel"
        }
    }

    private class FakeCommands(
        private val testFailure: Throwable? = null,
    ) : ReminderCommands {
        var pauseCalls = 0
        var testDeliveryCalls = 0
        override suspend fun pause() { pauseCalls++ }
        override suspend fun deliverTestReminder() {
            testDeliveryCalls++
            testFailure?.let { throw it }
        }
    }

    private class BlockingCancellationCommands : ReminderCommands {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()

        override suspend fun pause() = Unit
        override suspend fun deliverTestReminder() {
            started.complete(Unit)
            release.await()
            throw kotlinx.coroutines.CancellationException("cancel actor")
        }
    }

    private class FakePreviewer : VibrationPreviewer {
        val intensities = mutableListOf<VibrationIntensity>()
        override fun preview(intensity: VibrationIntensity) {
            intensities += intensity
        }
    }

    private class FakePermissions(exactAlarmReady: Boolean) : PermissionHealth {
        override val health = MutableStateFlow(
            PermissionHealthState(
                items = PermissionKind.entries.map { kind ->
                    PermissionItem(kind, ready = kind != PermissionKind.EXACT_ALARM || exactAlarmReady)
                },
            ),
        )
        override fun refresh() = Unit
    }
}

    private class BlockingSettings(initial: ReminderSettings) : SettingsRepository {
        override val settings = MutableStateFlow(initial)
        val firstUpdateStarted = CompletableDeferred<Unit>()
        val releaseFirstUpdate = CompletableDeferred<Unit>()
        val updatedIntervals = mutableListOf<Int>()
        var concurrentUpdates = 0
        var maxConcurrentUpdates = 0

        override suspend fun update(settings: ReminderSettings) {
            concurrentUpdates++
            maxConcurrentUpdates = maxOf(maxConcurrentUpdates, concurrentUpdates)
            try {
                updatedIntervals += settings.intervalMinutes
                if (updatedIntervals.size == 1) {
                    firstUpdateStarted.complete(Unit)
                    releaseFirstUpdate.await()
                }
                this.settings.value = settings
            } finally {
                concurrentUpdates--
            }
        }
    }
