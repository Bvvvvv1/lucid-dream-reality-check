package com.dreamcheck.assistant.ui

import com.dreamcheck.assistant.reminder.ReminderCoordinator
import java.time.Clock
import java.util.UUID

class CoordinatorReminderCommands(
    private val coordinator: ReminderCoordinator,
    private val clock: Clock,
) : ReminderCommands {
    override suspend fun pause() = coordinator.pauseActiveReminder()
    override suspend fun deliverTestReminder() = coordinator.deliver(UUID.randomUUID().toString(), clock.instant(), testOnly = true)
}
