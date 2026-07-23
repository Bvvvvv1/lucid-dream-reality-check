package com.dreamcheck.assistant.alarm

interface ReminderScheduler {
    suspend fun reschedule()

    suspend fun resetAlignmentAndReschedule() = reschedule()

    suspend fun cancel()
}
