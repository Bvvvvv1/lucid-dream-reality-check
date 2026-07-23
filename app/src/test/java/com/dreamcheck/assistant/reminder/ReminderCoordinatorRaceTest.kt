package com.dreamcheck.assistant.reminder

import com.dreamcheck.assistant.alarm.DiagnosticRecorder
import com.dreamcheck.assistant.alarm.ReminderScheduler
import com.dreamcheck.assistant.data.settings.SettingsRepository
import com.dreamcheck.assistant.domain.DailyStatistics
import com.dreamcheck.assistant.domain.DiagnosticType
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderMessages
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderCoordinatorRaceTest {
    private val now = Instant.parse("2026-07-18T02:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test fun timeout_reachesYieldingSchedulerAndAllCleanup() = runTest {
        val f = fixture(yieldScheduler = true)
        f.coordinator.deliver("timeout", now, false)
        advanceTimeBy(ReminderCoordinator.TIMEOUT_MILLIS)
        advanceUntilIdle()
        assertEquals(listOf(Triple("timeout", ReminderStatus.IGNORED, Resolution.TIMEOUT)), f.outcomes.resolved)
        assertEquals(1, f.vibration.stops); assertEquals(1, f.presenter.dismisses); assertEquals(1, f.scheduler.reschedules)
    }

    @Test fun presentReturnActionRace_leavesStopAsLastEventAndOneCleanup() = runTest {
        val presenter = GatePresenter(); val f = fixture(presenter = presenter)
        val delivery = async { f.coordinator.deliver("race", now, false) }
        runCurrent(); assertTrue(presenter.entered.isCompleted)
        val action = async { f.coordinator.resolveSuccess("race", Resolution.BUTTON) }
        runCurrent(); assertFalse(action.isCompleted)
        presenter.release.complete(true); advanceUntilIdle(); delivery.await(); action.await()
        assertEquals(listOf("start", "stop"), f.vibration.events)
        assertEquals(1, f.presenter.dismisses); assertEquals(1, f.scheduler.reschedules)
    }

    @Test fun processRecreation_noActiveStillLetsRepositoryChooseOneWinner() = runTest {
        val f = fixture(); f.outcomes.pending += "old"
        f.coordinator.resolveFrom(ResolutionSource.NOTIFICATION_DELETE, "old")
        f.coordinator.resolveFrom(ResolutionSource.NOTIFICATION_DELETE, "old")
        assertEquals(listOf(Triple("old", ReminderStatus.SUCCESS, Resolution.SWIPE)), f.outcomes.resolved)
        assertEquals(1, f.vibration.stops); assertEquals(1, f.presenter.dismisses); assertEquals(1, f.scheduler.reschedules)
    }

    @Test fun delivery_passesLastIndexAndSanitizesRepeatedSelectorResult() = runTest {
        var observed: Int? = null; val f = fixture(selector = { observed = it; it ?: 0 })
        f.coordinator.deliver("selection", now, false); runCurrent()
        assertEquals(3, observed); assertNotEquals(3, f.presenter.items.single().messageIndex)
        assertTrue(f.presenter.items.single().messageIndex in ReminderMessages.all.indices)
    }

    private fun TestScope.fixture(
        presenter: Presenter = Presenter(), yieldScheduler: Boolean = false, selector: (Int?) -> Int = { 5 },
    ): Fixture {
        val outcomes = Outcomes(); val scheduler = Scheduler(yieldScheduler); val vibration = Vibration()
        return Fixture(ReminderCoordinator(Settings(), outcomes, Diagnostic(), scheduler, presenter, vibration,
            Clock.fixed(now, zone), zone, selector, this, StandardTestDispatcher(testScheduler)), outcomes, presenter, scheduler, vibration)
    }
    private data class Fixture(val coordinator: ReminderCoordinator, val outcomes: Outcomes, val presenter: Presenter, val scheduler: Scheduler, val vibration: Vibration)
    private class Settings : SettingsRepository {
        override val settings = MutableStateFlow(ReminderSettings(true, TimeWindow(LocalTime.of(9, 0), LocalTime.of(22, 0)), lastMessageIndex = 3))
        override suspend fun update(settings: ReminderSettings) { this.settings.value = settings }
    }
    private class Outcomes : OutcomeRepository {
        val pending = mutableSetOf<String>(); val resolved = mutableListOf<Triple<String, ReminderStatus, Resolution>>()
        override suspend fun createPending(event: ReminderEvent) = pending.add(event.id)
        override suspend fun discardPendingAfterDeliveryFailure(id: String) = pending.remove(id)
        override suspend fun resolve(id: String, status: ReminderStatus, resolution: Resolution) = pending.remove(id).also { if (it) resolved += Triple(id, status, resolution) }
        override fun observeToday(date: LocalDate): Flow<List<ReminderEvent>> = emptyFlow()
        override suspend fun dailyStatistics(date: LocalDate) = DailyStatistics(0, 0)
    }
    private class Diagnostic : DiagnosticRecorder { override suspend fun record(type: DiagnosticType) = Unit }
    private class Scheduler(private val suspendFirst: Boolean) : ReminderScheduler {
        var reschedules = 0; override suspend fun reschedule() { if (suspendFirst) yield(); reschedules++ }; override suspend fun cancel() = Unit
    }
    private open class Presenter : ReminderPresenter {
        val items = mutableListOf<ReminderPresentation>(); var dismisses = 0
        override suspend fun present(presentation: ReminderPresentation) = true.also { items += presentation }
        override fun dismiss(reminderId: String) { dismisses++ }
    }
    private class GatePresenter : Presenter() {
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Boolean>()
        override suspend fun present(presentation: ReminderPresentation): Boolean { items += presentation; entered.complete(Unit); return release.await() }
    }
    private class Vibration : VibrationGateway {
        val events = mutableListOf<String>(); var stops = 0
        override fun start(reminderId: String, intensity: VibrationIntensity) { events += "start" }
        override fun preview(intensity: VibrationIntensity) = Unit
        override fun stop(reminderId: String) { stops++; events += "stop" }
    }
}
