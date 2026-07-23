package com.dreamcheck.assistant.ui

import com.dreamcheck.assistant.alarm.DiagnosticRecorder
import com.dreamcheck.assistant.alarm.ReminderScheduler
import com.dreamcheck.assistant.data.settings.SettingsRepository
import com.dreamcheck.assistant.domain.DiagnosticType
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.domain.TimeWindow
import com.dreamcheck.assistant.domain.Resolution
import com.dreamcheck.assistant.domain.VibrationIntensity
import com.dreamcheck.assistant.reminder.OutcomeRepository
import com.dreamcheck.assistant.reminder.ReminderCoordinator
import com.dreamcheck.assistant.reminder.ReminderPresentation
import com.dreamcheck.assistant.reminder.ReminderPresenter
import com.dreamcheck.assistant.reminder.VibrationGateway
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordinatorReminderCommandsTest {
    @Test fun adapter_pausesFormalReminderAndTestDeliveryDoesNotCreateFormalOutcome() = runTest {
        val outcomes = Outcomes()
        val settings = Settings()
        val coordinator = ReminderCoordinator(settings, outcomes, Diagnostics(), Scheduler(), Presenter(), Vibration(), Clock.fixed(Instant.parse("2026-07-18T02:00:00Z"), ZoneOffset.UTC), ZoneOffset.UTC, { 0 }, TestScope(testScheduler), StandardTestDispatcher(testScheduler))
        val commands = CoordinatorReminderCommands(coordinator, Clock.fixed(Instant.parse("2026-07-18T02:00:00Z"), ZoneOffset.UTC))

        coordinator.deliver("formal", Instant.parse("2026-07-18T02:00:00Z"), false)
        commands.pause()
        commands.deliverTestReminder()
        advanceUntilIdle()

        assertEquals(listOf(Triple("formal", ReminderStatus.IGNORED, Resolution.PAUSED)), outcomes.resolved)
        assertEquals(1, outcomes.created.size)
        assertTrue(outcomes.created.none { it.id == "test" })
    }
    private class Settings : SettingsRepository { override val settings = MutableStateFlow(ReminderSettings(enabled = true, window = TimeWindow(java.time.LocalTime.MIDNIGHT, java.time.LocalTime.of(23, 0)))); override suspend fun update(settings: ReminderSettings) { this.settings.value = settings } }
    private class Outcomes : OutcomeRepository { val created=mutableListOf<ReminderEvent>(); val resolved=mutableListOf<Triple<String,ReminderStatus,Resolution>>(); override suspend fun createPending(event: ReminderEvent)=true.also { created+=event }; override suspend fun discardPendingAfterDeliveryFailure(id:String)=false; override suspend fun resolve(id:String,status:ReminderStatus,resolution:Resolution)=true.also { resolved+=Triple(id,status,resolution) }; override fun observeToday(date:LocalDate):Flow<List<ReminderEvent>> = emptyFlow(); override suspend fun dailyStatistics(date:LocalDate)=error("unused") }
    private class Scheduler: ReminderScheduler { override suspend fun reschedule()=Unit; override suspend fun cancel()=Unit }
    private class Diagnostics: DiagnosticRecorder { override suspend fun record(type:DiagnosticType)=Unit }
    private class Presenter: ReminderPresenter { override suspend fun present(presentation:ReminderPresentation)=true; override fun dismiss(reminderId:String)=Unit }
    private class Vibration: VibrationGateway { override fun start(reminderId:String,intensity:VibrationIntensity)=Unit; override fun preview(intensity:VibrationIntensity)=Unit; override fun stop(reminderId:String)=Unit }
}
