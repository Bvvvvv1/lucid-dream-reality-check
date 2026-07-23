package com.dreamcheck.assistant.reminder

import com.dreamcheck.assistant.data.db.AppDatabase
import com.dreamcheck.assistant.data.db.toDomain
import com.dreamcheck.assistant.data.db.toEntity
import com.dreamcheck.assistant.domain.DailyStatistics
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.domain.Resolution
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

interface OutcomeRepository {
    suspend fun createPending(event: ReminderEvent): Boolean
    suspend fun discardPendingAfterDeliveryFailure(id: String): Boolean
    suspend fun resolve(id: String, status: ReminderStatus, resolution: Resolution): Boolean
    fun observeToday(date: LocalDate): Flow<List<ReminderEvent>>
    fun observeRange(
        startInclusive: LocalDate,
        endExclusive: LocalDate,
    ): Flow<List<ReminderEvent>> = flowOf(emptyList())
    suspend fun recoverExpiredPending(): Int = 0
    suspend fun dailyStatistics(date: LocalDate): DailyStatistics
}

class RoomOutcomeRepository(
    private val database: AppDatabase,
    private val clock: Clock,
) : OutcomeRepository {
    private val reminderEventDao = database.reminderEventDao()

    override suspend fun createPending(event: ReminderEvent): Boolean =
        if (event.status != ReminderStatus.PENDING || event.resolution != null || event.resolvedAt != null) false
        else reminderEventDao.insert(event.toEntity()) != -1L

    override suspend fun discardPendingAfterDeliveryFailure(id: String): Boolean =
        reminderEventDao.deletePending(id) == 1

    override suspend fun resolve(
        id: String,
        status: ReminderStatus,
        resolution: Resolution,
    ): Boolean = if (!isValidTransition(status, resolution)) false
    else reminderEventDao.resolvePending(
        id = id,
        status = status.name,
        resolution = resolution.name,
        resolvedAtEpochMillis = clock.millis(),
    ) == 1


    override suspend fun recoverExpiredPending(): Int {
        val now = clock.millis()
        return reminderEventDao.recoverExpiredPending(
            expiredBeforeEpochMillis = now - ReminderCoordinator.TIMEOUT_MILLIS,
            resolvedAtEpochMillis = now,
        )
    }
    override fun observeToday(date: LocalDate): Flow<List<ReminderEvent>> =
        reminderEventDao.observeForDate(date).map { events -> events.map { it.toDomain() } }

    override fun observeRange(
        startInclusive: LocalDate,
        endExclusive: LocalDate,
    ): Flow<List<ReminderEvent>> =
        reminderEventDao.observeRange(startInclusive, endExclusive)
            .map { events -> events.map { it.toDomain() } }

    override suspend fun dailyStatistics(date: LocalDate): DailyStatistics =
        reminderEventDao.dailyOutcomeCounts(date).let { DailyStatistics(it.success, it.ignored) }

    private fun isValidTransition(status: ReminderStatus, resolution: Resolution): Boolean =
        (status == ReminderStatus.SUCCESS && resolution in setOf(Resolution.BUTTON, Resolution.SWIPE)) ||
            (status == ReminderStatus.IGNORED && resolution in setOf(Resolution.TIMEOUT, Resolution.PAUSED))
}
