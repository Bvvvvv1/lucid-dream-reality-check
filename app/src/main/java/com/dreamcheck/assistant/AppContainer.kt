package com.dreamcheck.assistant

import android.content.Context
import androidx.room.Room
import com.dreamcheck.assistant.alarm.AndroidReminderScheduler
import com.dreamcheck.assistant.alarm.DiagnosticRecorder
import com.dreamcheck.assistant.alarm.ReminderScheduler
import com.dreamcheck.assistant.alarm.SystemAlarmGateway
import com.dreamcheck.assistant.data.db.AppDatabase
import com.dreamcheck.assistant.data.db.DiagnosticEventEntity
import com.dreamcheck.assistant.data.settings.DataStoreSettingsRepository
import com.dreamcheck.assistant.data.settings.SettingsRepository
import com.dreamcheck.assistant.domain.DiagnosticType
import com.dreamcheck.assistant.domain.MessageSelector
import com.dreamcheck.assistant.permission.AndroidPermissionHealth
import com.dreamcheck.assistant.permission.PermissionHealth
import com.dreamcheck.assistant.reminder.AndroidReminderPresenter
import com.dreamcheck.assistant.reminder.AndroidVibrationGateway
import com.dreamcheck.assistant.reminder.ReminderCoordinator
import com.dreamcheck.assistant.reminder.RoomOutcomeRepository
import com.dreamcheck.assistant.ui.CoordinatorReminderCommands
import com.dreamcheck.assistant.ui.DiagnosticsSnapshot
import com.dreamcheck.assistant.ui.DiagnosticsSource
import com.dreamcheck.assistant.ui.MainViewModel
import java.time.Clock
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Manual process-wide dependency graph, owned by [DreamCheckApplication]. */
class AppContainer(
    context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: Clock = Clock.systemUTC(),
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    val database: AppDatabase = Room.databaseBuilder(appContext, AppDatabase::class.java, DATABASE_NAME).build()
    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(appContext)
    private val reminderPresenter = AndroidReminderPresenter(appContext, clock = clock).also {
        it.ensureChannel()
    }
    val permissionHealth: PermissionHealth = AndroidPermissionHealth(appContext)
    private val diagnostics = RoomDiagnostics(database, clock, scope, dispatcher)
    private val vibrationGateway = AndroidVibrationGateway(appContext)

    val outcomeRepository = RoomOutcomeRepository(database, clock)
    val reminderScheduler: ReminderScheduler = AndroidReminderScheduler(
        settingsRepository = settingsRepository,
        alarmGateway = SystemAlarmGateway(appContext),
        diagnosticRecorder = diagnostics,
        clock = clock,
        zoneProvider = zoneProvider,
    )
    val reminderCoordinator = ReminderCoordinator(
        settingsRepository = settingsRepository,
        outcomeRepository = outcomeRepository,
        diagnosticRecorder = diagnostics,
        scheduler = reminderScheduler,
        presenter = reminderPresenter,
        vibration = vibrationGateway,
        clock = clock,
        zoneId = zoneId,
        messageSelector = MessageSelector()::select,
        coroutineScope = scope,
        dispatcher = dispatcher,
        zoneProvider = zoneProvider,
    )
    val foregroundScheduleRepairer = ForegroundScheduleRepairer(
        settingsRepository = settingsRepository,
        permissionHealth = permissionHealth,
        scheduler = reminderScheduler,
        clock = clock,
        outcomeRepository = outcomeRepository,
    )
    val mainViewModel = MainViewModel(
        settingsRepository = settingsRepository,
        outcomeRepository = outcomeRepository,
        scheduler = reminderScheduler,
        reminderCommands = CoordinatorReminderCommands(reminderCoordinator, clock),
        vibrationPreviewer = vibrationGateway,
        permissionHealth = permissionHealth,
        diagnostics = diagnostics,
        clock = clock,
        zoneId = zoneId,
        zoneProvider = zoneProvider,
        dispatcher = dispatcher,
        scope = scope,
    )

    internal suspend fun closeForTest() {
        scope.coroutineContext[Job]?.cancelAndJoin()
        database.close()
    }

    private class RoomDiagnostics(
        private val database: AppDatabase,
        private val clock: Clock,
        scope: CoroutineScope,
        private val dispatcher: CoroutineDispatcher,
    ) : DiagnosticRecorder, DiagnosticsSource {
        private val snapshots = MutableStateFlow(DiagnosticsSnapshot())

        init {
            scope.launch(dispatcher) { refresh() }
        }

        override suspend fun record(type: DiagnosticType) {
            withContext(dispatcher) {
                database.diagnosticEventDao().insert(
                    DiagnosticEventEntity(UUID.randomUUID().toString(), type, clock.instant()),
                )
                refresh()
            }
        }

        override fun snapshots() = snapshots

        private suspend fun refresh() {
            val latest = database.diagnosticEventDao().all().lastOrNull()
            snapshots.value = DiagnosticsSnapshot(
                lastDeliveryFailure = latest
                    ?.takeIf { it.type == DiagnosticType.DELIVERY_FAILED }
                    ?.occurredAt
                    ?.toString(),
            )
        }
    }

    private companion object {
        const val DATABASE_NAME = "dream_check.db"
    }
}

class ForegroundScheduleRepairer(
    private val settingsRepository: SettingsRepository,
    private val permissionHealth: PermissionHealth,
    private val scheduler: ReminderScheduler,
    private val clock: Clock,
    private val outcomeRepository: com.dreamcheck.assistant.reminder.OutcomeRepository? = null,
) {
    private val repairMutex = Mutex()

    suspend fun onAppForeground() = repairMutex.withLock {
        permissionHealth.refresh()
        val settings = settingsRepository.settings.first()
        outcomeRepository?.recoverExpiredPending()
        if (!settings.enabled) return@withLock

        if (!permissionHealth.health.value.criticalSchedulingReady) {
            scheduler.cancel()
            return@withLock
        }

        val nextScheduledAt = settings.nextScheduledAtEpochMillis
        if (nextScheduledAt == null || nextScheduledAt <= clock.millis()) {
            scheduler.reschedule()
        }
    }
}