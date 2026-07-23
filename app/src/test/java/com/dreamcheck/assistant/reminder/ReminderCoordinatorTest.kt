package com.dreamcheck.assistant.reminder

import com.dreamcheck.assistant.alarm.DiagnosticRecorder
import com.dreamcheck.assistant.alarm.ReminderScheduler
import com.dreamcheck.assistant.data.settings.SettingsRepository
import com.dreamcheck.assistant.domain.DiagnosticType
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.domain.Resolution
import com.dreamcheck.assistant.domain.TimeWindow
import com.dreamcheck.assistant.domain.VibrationIntensity
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderCoordinatorTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = Instant.parse("2026-07-18T02:00:00Z")

    @Test
    fun validFormalReminder_persistsPresentsVibratesAndTimesOut() = runTest {
        val fixture = fixture()

        fixture.coordinator.deliver("r-1", now, testOnly = false)
        runCurrent()

        assertEquals(listOf("r-1"), fixture.outcomes.created.map { it.id })
        assertEquals(1, fixture.presenter.presented.size)
        assertEquals(1, fixture.vibration.started.size)
        assertEquals(5, fixture.presenter.presented.single().messageIndex)
        assertEquals(5, fixture.settings.settings.value.lastMessageIndex)
        assertEquals(1, fixture.scheduler.rescheduleCalls)

        advanceTimeBy(ReminderCoordinator.TIMEOUT_MILLIS)
        runCurrent()

        assertEquals(listOf(Triple("r-1", ReminderStatus.IGNORED, Resolution.TIMEOUT)), fixture.outcomes.resolved)
        assertEquals(1, fixture.vibration.stopCalls)
        assertEquals(1, fixture.presenter.dismissCalls)
        assertEquals(1, fixture.scheduler.rescheduleCalls)
    }

    @Test
    fun delivery_usesThePersistedVibrationIntensity() = runTest {
        val fixture = fixture(
            settings = ReminderSettings(
                enabled = true,
                window = TimeWindow(LocalTime.of(9, 0), LocalTime.of(22, 0)),
                vibrationIntensity = VibrationIntensity.STRONG,
            ),
        )

        fixture.coordinator.deliver("strong", now, testOnly = true)

        assertEquals(
            listOf("strong" to VibrationIntensity.STRONG),
            fixture.vibration.started,
        )
    }

    @Test
    fun delivery_recoversExpiredPendingBeforeHandlingTheNewAlarm() = runTest {
        val fixture = fixture()

        fixture.coordinator.deliver("r-1", now, testOnly = false)

        assertEquals(1, fixture.outcomes.recoveryCalls)
    }

    @Test
    fun disabledOrOutOfWindowReminder_isNotPresentedAndReschedules() = runTest {
        val disabled = fixture(settings = ReminderSettings(enabled = false))
        disabled.coordinator.deliver("disabled", now, testOnly = false)
        runCurrent()

        assertTrue(disabled.presenter.presented.isEmpty())
        assertEquals(1, disabled.scheduler.rescheduleCalls)

        val outside = fixture(
            settings = ReminderSettings(
                enabled = true,
                window = TimeWindow(LocalTime.of(9, 0), LocalTime.of(10, 0)),
            ),
        )
        outside.coordinator.deliver("outside", now, testOnly = false)
        runCurrent()

        assertTrue(outside.presenter.presented.isEmpty())
        assertEquals(1, outside.scheduler.rescheduleCalls)
    }

    @Test
    fun changingZoneProvider_changesWindowDecisionAndEventLocalDate() = runTest {
        var currentZone = ZoneId.of("America/Los_Angeles")
        val instant = Instant.parse("2026-07-18T01:30:00Z")
        val fixture = fixture(
            settings = ReminderSettings(
                enabled = true,
                window = TimeWindow(LocalTime.of(9, 0), LocalTime.of(10, 0)),
            ),
            clock = Clock.fixed(instant, ZoneOffset.UTC),
            zoneProvider = { currentZone },
        )

        fixture.coordinator.deliver("outside", instant, testOnly = false)
        runCurrent()
        assertTrue(fixture.presenter.presented.isEmpty())
        assertEquals(1, fixture.scheduler.rescheduleCalls)

        currentZone = zone
        fixture.coordinator.deliver("inside", instant, testOnly = false)
        runCurrent()

        assertEquals(1, fixture.presenter.presented.size)
        assertEquals(LocalDate.of(2026, 7, 18), fixture.outcomes.created.single().localDate)
    }
    @Test
    fun deliveryFailure_discardsPendingRecordsDiagnosticAndDoesNotResolve() = runTest {
        val fixture = fixture(presentSucceeds = false)

        fixture.coordinator.deliver("undeliverable", now, testOnly = false)
        runCurrent()

        assertEquals(listOf("undeliverable"), fixture.outcomes.discarded)
        assertEquals(listOf(DiagnosticType.DELIVERY_FAILED), fixture.diagnostics.types)
        assertTrue(fixture.outcomes.resolved.isEmpty())
        assertEquals(1, fixture.scheduler.rescheduleCalls)
    }

    @Test
    fun successSourcesResolveOnlyOnceAndCleanupOnlyForWinner() = runTest {
        val fixture = fixture()
        fixture.coordinator.deliver("r-1", now, testOnly = false)
        runCurrent()

        fixture.coordinator.resolveSuccess("r-1", Resolution.BUTTON)
        fixture.coordinator.resolveSuccess("r-1", Resolution.SWIPE)
        fixture.coordinator.resolveSuccess("r-1", Resolution.BUTTON)
        runCurrent()

        assertEquals(listOf(Triple("r-1", ReminderStatus.SUCCESS, Resolution.BUTTON)), fixture.outcomes.resolved)
        assertEquals(1, fixture.vibration.stopCalls)
        assertEquals(1, fixture.presenter.dismissCalls)
        assertEquals(1, fixture.scheduler.rescheduleCalls)
    }

    @Test
    fun pause_resolvesActiveFormalReminderAsIgnoredPaused() = runTest {
        val fixture = fixture()
        fixture.coordinator.deliver("r-1", now, testOnly = false)
        runCurrent()

        fixture.coordinator.pauseActiveReminder()
        runCurrent()

        assertEquals(listOf(Triple("r-1", ReminderStatus.IGNORED, Resolution.PAUSED)), fixture.outcomes.resolved)
        assertEquals(1, fixture.scheduler.rescheduleCalls)
    }

    @Test
    fun recreatedCoordinatorWithFutureSchedule_doesNotPushReminderBack() = runTest {
        val fixture = fixture(
            settings = ReminderSettings(
                enabled = true,
                window = TimeWindow(LocalTime.of(9, 0), LocalTime.of(22, 0)),
                nextScheduledAtEpochMillis = now.plusSeconds(15 * 60).toEpochMilli(),
            ),
        )
        fixture.outcomes.seedPending("recreated")

        fixture.coordinator.resolveFrom(ResolutionSource.NOTIFICATION_DELETE, "recreated")

        assertEquals(0, fixture.scheduler.rescheduleCalls)
        assertEquals(
            listOf(Triple("recreated", ReminderStatus.SUCCESS, Resolution.SWIPE)),
            fixture.outcomes.resolved,
        )
    }
    @Test
    fun testOnlyReminder_doesNotCreateOrResolveFormalEvent() = runTest {
        val fixture = fixture()

        fixture.coordinator.deliver("test-1", now, testOnly = true)
        fixture.coordinator.resolveSuccess("test-1", Resolution.BUTTON)
        runCurrent()

        assertTrue(fixture.outcomes.created.isEmpty())
        assertTrue(fixture.outcomes.resolved.isEmpty())
        assertEquals(1, fixture.presenter.presented.size)
    }

    private fun TestScope.fixture(
        settings: ReminderSettings = ReminderSettings(
            enabled = true,
            window = TimeWindow(LocalTime.of(9, 0), LocalTime.of(22, 0)),
            lastMessageIndex = 3,
        ),
        presentSucceeds: Boolean = true,
        clock: Clock = Clock.fixed(now, zone),
        zoneProvider: () -> ZoneId = { zone },
    ): Fixture {
        val presenter = FakePresenter(presentSucceeds)
        val outcomes = FakeOutcomes()
        val scheduler = FakeScheduler()
        val vibration = FakeVibration()
        val settingsRepository = FakeSettings(settings)
        val diagnostics = FakeDiagnostics()
        val dispatcher = StandardTestDispatcher(testScheduler)
        return Fixture(
            coordinator = ReminderCoordinator(
                settingsRepository = settingsRepository,
                outcomeRepository = outcomes,
                diagnosticRecorder = diagnostics,
                scheduler = scheduler,
                presenter = presenter,
                vibration = vibration,
                clock = clock,
                zoneId = zone,
                messageSelector = { 5 },
                coroutineScope = this,
                dispatcher = dispatcher,
                zoneProvider = zoneProvider,
            ),
            presenter = presenter,
            outcomes = outcomes,
            scheduler = scheduler,
            vibration = vibration,
            settings = settingsRepository,
            diagnostics = diagnostics,
        )
    }

    private data class Fixture(
        val coordinator: ReminderCoordinator,
        val presenter: FakePresenter,
        val outcomes: FakeOutcomes,
        val scheduler: FakeScheduler,
        val vibration: FakeVibration,
        val settings: FakeSettings,
        val diagnostics: FakeDiagnostics,
    )

    private class FakeSettings(initial: ReminderSettings) : SettingsRepository {
        override val settings = MutableStateFlow(initial)
        override suspend fun update(settings: ReminderSettings) {
            this.settings.value = settings
        }
    }

    private class FakeOutcomes : OutcomeRepository {
        val created = mutableListOf<ReminderEvent>()
        val discarded = mutableListOf<String>()
        val resolved = mutableListOf<Triple<String, ReminderStatus, Resolution>>()
        var recoveryCalls = 0
        override suspend fun recoverExpiredPending(): Int = 0.also { recoveryCalls++ }
        private val pending = mutableSetOf<String>()
        fun seedPending(id: String) { pending += id }
        override suspend fun createPending(event: ReminderEvent): Boolean = pending.add(event.id).also { if (it) created += event }
        override suspend fun discardPendingAfterDeliveryFailure(id: String): Boolean = pending.remove(id).also { if (it) discarded += id }
        override suspend fun resolve(id: String, status: ReminderStatus, resolution: Resolution): Boolean =
            pending.remove(id).also { if (it) resolved += Triple(id, status, resolution) }
        override fun observeToday(date: LocalDate): Flow<List<ReminderEvent>> = emptyFlow()
        override suspend fun dailyStatistics(date: LocalDate) = error("not needed")
    }

    private class FakeDiagnostics : DiagnosticRecorder {
        val types = mutableListOf<DiagnosticType>()
        override suspend fun record(type: DiagnosticType) { types += type }
    }

    private class FakeScheduler : ReminderScheduler {
        var rescheduleCalls = 0
        override suspend fun reschedule() { rescheduleCalls++ }
        override suspend fun cancel() = Unit
    }

    private class FakePresenter(private val succeeds: Boolean) : ReminderPresenter {
        val presented = mutableListOf<ReminderPresentation>()
        var dismissCalls = 0
        override suspend fun present(presentation: ReminderPresentation): Boolean {
            presented += presentation
            return succeeds
        }
        override fun dismiss(reminderId: String) { dismissCalls++ }
    }

    private class FakeVibration : VibrationGateway {
        val started = mutableListOf<Pair<String, VibrationIntensity>>()
        var stopCalls = 0
        override fun start(reminderId: String, intensity: VibrationIntensity) {
            started += reminderId to intensity
        }
        override fun preview(intensity: VibrationIntensity) = Unit
        override fun stop(reminderId: String) { stopCalls++ }
    }
}
