package com.dreamcheck.assistant.reminder

import com.dreamcheck.assistant.alarm.DiagnosticRecorder
import com.dreamcheck.assistant.alarm.ReminderScheduler
import com.dreamcheck.assistant.data.settings.SettingsRepository
import com.dreamcheck.assistant.domain.DiagnosticType
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderMessages
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.domain.Resolution
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ReminderCoordinator(private val settingsRepository: SettingsRepository, private val outcomeRepository: OutcomeRepository, private val diagnosticRecorder: DiagnosticRecorder, private val scheduler: ReminderScheduler, private val presenter: ReminderPresenter, private val vibration: VibrationGateway, private val clock: Clock, private val zoneId: ZoneId, private val messageSelector: (Int?) -> Int, private val coroutineScope: CoroutineScope, private val dispatcher: CoroutineDispatcher, private val zoneProvider: () -> ZoneId = { zoneId }) {
    private val mutex = Mutex()
    private val active = mutableMapOf<String, ActiveReminder>()
    suspend fun deliver(reminderId: String, scheduledAt: Instant, testOnly: Boolean) = mutex.withLock {
        if (!testOnly) outcomeRepository.recoverExpiredPending()
        val settings = settingsRepository.settings.first()
        val currentZone = zoneProvider()
        if (!testOnly && (!settings.enabled || !settings.window.contains(clock.instant().atZone(currentZone).toLocalTime()))) { scheduler.reschedule(); return@withLock }
        val index = MessageIndexSafety.validIndex(messageSelector(settings.lastMessageIndex), settings.lastMessageIndex)
        val copy = ReminderMessages.all[index]
        val presentation = ReminderPresentation(reminderId, index, copy.title, copy.body, testOnly)
        if (!testOnly) {
            if (!outcomeRepository.createPending(ReminderEvent(reminderId, scheduledAt, clock.instant(), null, clock.instant().atZone(currentZone).toLocalDate(), index, ReminderStatus.PENDING, null))) return@withLock
            settingsRepository.update(settings.copy(lastMessageIndex = index))
        }
        if (!presenter.present(presentation)) { if (!testOnly) { outcomeRepository.discardPendingAfterDeliveryFailure(reminderId); diagnosticRecorder.record(DiagnosticType.DELIVERY_FAILED); scheduler.reschedule() }; return@withLock }
        if (!testOnly) scheduler.reschedule()
        val item = ActiveReminder(testOnly); active[reminderId] = item; vibration.start(reminderId, settings.vibrationIntensity)
        item.timeoutJob = coroutineScope.launch(dispatcher) { delay(TIMEOUT_MILLIS); resolve(reminderId, ReminderStatus.IGNORED, Resolution.TIMEOUT) }
    }
    suspend fun resolveSuccess(reminderId: String, resolution: Resolution) { require(resolution == Resolution.BUTTON || resolution == Resolution.SWIPE); resolve(reminderId, ReminderStatus.SUCCESS, resolution) }
    suspend fun resolveTimeout(reminderId: String) { resolve(reminderId, ReminderStatus.IGNORED, Resolution.TIMEOUT) }
    suspend fun resolveFrom(source: ResolutionSource, reminderId: String, testOnly: Boolean = false) { if (testOnly) mutex.withLock { active.remove(reminderId)?.timeoutJob?.cancel(); vibration.stop(reminderId); presenter.dismiss(reminderId) } else resolveSuccess(reminderId, source.resolution) }
    suspend fun pauseActiveReminder() { mutex.withLock { active.filterValues { !it.testOnly }.keys.toList() }.forEach { resolve(it, ReminderStatus.IGNORED, Resolution.PAUSED) } }
    private suspend fun resolve(id: String, status: ReminderStatus, resolution: Resolution) = mutex.withLock {
        val item = active[id]
        if (item?.testOnly == true) { active.remove(id)?.timeoutJob?.cancel(); vibration.stop(id); presenter.dismiss(id); return@withLock }
        if (!outcomeRepository.resolve(id, status, resolution)) return@withLock
        active.remove(id)?.timeoutJob?.let { if (it != currentCoroutineContext()[Job]) it.cancel() }
        vibration.stop(id); presenter.dismiss(id)
        if (item == null) {
            val settings = settingsRepository.settings.first()
            val nextScheduledAt = settings.nextScheduledAtEpochMillis
            if (settings.enabled && (nextScheduledAt == null || nextScheduledAt <= clock.millis())) {
                scheduler.reschedule()
            }
        }
    }
    private data class ActiveReminder(val testOnly: Boolean, var timeoutJob: Job? = null)
    companion object { const val TIMEOUT_MILLIS = 60_000L }
}
private fun com.dreamcheck.assistant.domain.TimeWindow.contains(time: java.time.LocalTime): Boolean = if (crossesMidnight) time >= start || time < endExclusive else time >= start && time < endExclusive
