package com.dreamcheck.assistant.ui

import com.dreamcheck.assistant.alarm.ReminderScheduler
import com.dreamcheck.assistant.data.settings.SettingsRepository
import com.dreamcheck.assistant.domain.DailyStatistics
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderMode
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.domain.TimeWindow
import com.dreamcheck.assistant.domain.VibrationIntensity
import com.dreamcheck.assistant.permission.PermissionHealth
import com.dreamcheck.assistant.permission.PermissionHealthState
import com.dreamcheck.assistant.reminder.OutcomeRepository
import com.dreamcheck.assistant.reminder.VibrationPreviewer
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel

data class DiagnosticsSnapshot(
    val lastRescheduleTime: Instant? = null,
    val lastRescheduleReason: String? = null,
    val lastDeliveryFailure: String? = null,
)

fun interface DiagnosticsSource {
    fun snapshots(): Flow<DiagnosticsSnapshot>
}

interface ReminderCommands {
    suspend fun pause()
    suspend fun deliverTestReminder()
}

data class MainUiState(
    val date: LocalDate? = null,
    val settings: ReminderSettings = ReminderSettings(),
    val startTime: LocalTime = LocalTime.of(9, 0),
    val endTime: LocalTime = LocalTime.of(22, 0),
    val todayEvents: List<ReminderEvent> = emptyList(),
    val statistics: DailyStatistics = DailyStatistics(0, 0),
    val permissionHealth: PermissionHealthState = PermissionHealthState(),
    val diagnostics: DiagnosticsSnapshot = DiagnosticsSnapshot(),
    val nextReminder: Instant? = null,
    val calendarMonth: YearMonth = YearMonth.now(),
    val calendarEvents: List<ReminderEvent> = emptyList(),
    val scheduleWarning: String? = null,
    val validationError: String? = null,
    val operationWarning: String? = null,
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val settingsRepository: SettingsRepository,
    private val outcomeRepository: OutcomeRepository,
    private val scheduler: ReminderScheduler,
    private val reminderCommands: ReminderCommands,
    private val vibrationPreviewer: VibrationPreviewer,
    private val permissionHealth: PermissionHealth,
    private val diagnostics: DiagnosticsSource,
    private val clock: Clock,
    private val zoneId: ZoneId,
    private val zoneProvider: () -> ZoneId = { zoneId },
    dates: Flow<LocalDate> = localDates(clock, zoneProvider),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val scope: CoroutineScope,
) {
    private val draftWindow = MutableStateFlow<TimeDraft?>(null)
    private val validationError = MutableStateFlow<String?>(null)
    private val operationWarning = MutableStateFlow<String?>(null)
    private val selectedCalendarMonth = MutableStateFlow(
        YearMonth.from(clock.instant().atZone(zoneProvider()).toLocalDate()),
    )
    private val mutations = Channel<suspend () -> Unit>(
        capacity = Channel.UNLIMITED,
        onUndeliveredElement = { reportUndeliveredMutation() },
    )
    private val actor: Job

    init {
        scope.coroutineContext[Job]?.invokeOnCompletion(::cancelMutations)
        actor = scope.launch(dispatcher) {
            for (mutation in mutations) execute(mutation)
        }
        actor.invokeOnCompletion(::cancelMutations)
    }

    val uiState: StateFlow<MainUiState> = combine(
        settingsRepository.settings,
        draftWindow,
        dates,
        selectedCalendarMonth,
    ) { settings, draft, date, calendarMonth ->
        Inputs(
            settings = settings,
            draft = draft ?: TimeDraft(settings.window.start, settings.window.endExclusive),
            date = date,
            calendarMonth = calendarMonth,
        )
    }.flatMapLatest { input ->
        val calendarStart = input.calendarMonth.atDay(1)
        val events = combine(
            outcomeRepository.observeToday(input.date),
            outcomeRepository.observeRange(calendarStart, input.calendarMonth.plusMonths(1).atDay(1)),
        ) { today, calendar -> EventInputs(today, calendar) }
        combine(
            events,
            permissionHealth.health,
            diagnostics.snapshots(),
            validationError,
            operationWarning,
        ) { eventInputs, health, diagnostic, error, warning ->
            val statistics = DailyStatistics(
                success = eventInputs.today.count { it.status == ReminderStatus.SUCCESS },
                ignored = eventInputs.today.count { it.status == ReminderStatus.IGNORED },
            )
            val next = input.settings.nextScheduledAtEpochMillis?.let(Instant::ofEpochMilli)
            MainUiState(
                date = input.date,
                settings = input.settings,
                startTime = input.draft.start,
                endTime = input.draft.end,
                todayEvents = eventInputs.today,
                statistics = statistics,
                permissionHealth = health,
                diagnostics = diagnostic,
                nextReminder = next?.takeIf { health.exactAlarmReady },
                calendarMonth = input.calendarMonth,
                calendarEvents = eventInputs.calendar,
                scheduleWarning = if (!health.exactAlarmReady) "需要允许精确闹钟，才能安排下一次提醒" else null,
                validationError = error,
                operationWarning = warning,
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, MainUiState())

    fun onEnabledChanged(enabled: Boolean) = mutate {
        val current = settingsRepository.settings.firstValue()
        val draft = draftWindow.value ?: TimeDraft(current.window.start, current.window.endExclusive)
        if (enabled && draft.start == draft.end) {
            validationError.value = "开始时间和结束时间不能相同"
            return@mutate
        }
        validationError.value = null
        settingsRepository.update(
            current.copy(
                enabled = enabled,
                window = TimeWindow(draft.start, draft.end),
                alignmentAnchorAtEpochMillis = null,
            ),
        )
        draftWindow.value = null
        if (enabled) scheduler.reschedule() else {
            scheduler.cancel()
            reminderCommands.pause()
        }
    }

    fun onStartTimeChanged(time: LocalTime) = updateDraft { it.copy(start = time) }
    fun onEndTimeChanged(time: LocalTime) = updateDraft { it.copy(end = time) }

    fun onCalendarMonthChanged(month: YearMonth) {
        selectedCalendarMonth.value = month
    }

    fun onReminderModeChanged(mode: ReminderMode) = mutate {
        val current = settingsRepository.settings.firstValue()
        val updated = current.copy(
            reminderMode = mode,
            intervalMinutes = mode.normalize(current.intervalMinutes),
            alignmentAnchorAtEpochMillis = null,
        )
        settingsRepository.update(updated)
        replaceScheduleIfEnabled(updated)
    }

    fun onIntervalChanged(minutes: Int) {
        require(minutes in 1..120) { "间隔必须是 1 到 120 分钟之间的整数" }
        mutate {
            val current = settingsRepository.settings.firstValue()
            require(current.reminderMode.supports(minutes)) { "当前提醒模式不支持 $minutes 分钟" }
            val updated = current.copy(
                intervalMinutes = minutes,
                alignmentAnchorAtEpochMillis = null,
            )
            settingsRepository.update(updated)
            replaceScheduleIfEnabled(updated)
        }
    }

    fun onVibrationIntensityChanged(intensity: VibrationIntensity) = mutate {
        val current = settingsRepository.settings.firstValue()
        settingsRepository.update(current.copy(vibrationIntensity = intensity))
        vibrationPreviewer.preview(intensity)
    }

    fun onTestReminder() = mutate { reminderCommands.deliverTestReminder() }

    private fun updateDraft(transform: (TimeDraft) -> TimeDraft) = mutate {
        val current = settingsRepository.settings.firstValue()
        val newDraft = transform(draftWindow.value ?: TimeDraft(current.window.start, current.window.endExclusive))
        draftWindow.value = newDraft
        validationError.value = null
        if (newDraft.start != newDraft.end) {
            val updated = current.copy(
                window = TimeWindow(newDraft.start, newDraft.end),
                alignmentAnchorAtEpochMillis = null,
            )
            settingsRepository.update(updated)
            draftWindow.value = null
            replaceScheduleIfEnabled(updated)
        }
    }

    private suspend fun replaceScheduleIfEnabled(settings: ReminderSettings) {
        if (!settings.enabled) return
        scheduler.cancel()
        scheduler.reschedule()
    }


    private fun cancelMutations(cause: Throwable?) {
        val cancellation = cause as? kotlinx.coroutines.CancellationException
            ?: kotlinx.coroutines.CancellationException("Settings actor stopped").also { cancellationCause ->
                cause?.let(cancellationCause::initCause)
            }
        mutations.cancel(cancellation)
    }

    private fun reportUndeliveredMutation() {
        runCatching { operationWarning.value = "设置操作失败" }
    }
    private fun mutate(block: suspend () -> Unit) {
        if (mutations.trySend(block).isFailure) {
            reportUndeliveredMutation()
        }
    }

    private suspend fun execute(block: suspend () -> Unit) {
        try {
            block()
            operationWarning.value = null
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            operationWarning.value = "设置操作失败"
        }

    }
    private data class Inputs(
        val settings: ReminderSettings,
        val draft: TimeDraft,
        val date: LocalDate,
        val calendarMonth: YearMonth,
    )
    private data class EventInputs(
        val today: List<ReminderEvent>,
        val calendar: List<ReminderEvent>,
    )
    private data class TimeDraft(val start: LocalTime, val end: LocalTime)
}

private suspend fun Flow<ReminderSettings>.firstValue(): ReminderSettings = first()

private fun localDates(clock: Clock, zoneProvider: () -> ZoneId): Flow<LocalDate> = flow {
    var last = clock.instant().atZone(zoneProvider()).toLocalDate()
    emit(last)
    while (true) {
        kotlinx.coroutines.delay(60_000L)
        val now = clock.instant().atZone(zoneProvider()).toLocalDate()
        if (now != last) {
            last = now
            emit(now)
        }
    }
}
