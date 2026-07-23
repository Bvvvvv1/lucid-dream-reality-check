package com.dreamcheck.assistant.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ReminderModeTest {
    @Test
    fun alignedModeExposesOnlyApprovedIntervals() {
        assertEquals(
            listOf(1, 2, 3, 4, 5, 6, 10, 12, 15, 20, 30, 60, 70, 80, 90, 100, 110, 120),
            ReminderMode.ALIGNED.intervalChoices,
        )
    }

    @Test
    fun continuousModeExposesEveryWholeMinute() {
        assertEquals((1..120).toList(), ReminderMode.CONTINUOUS.intervalChoices)
    }

    @Test
    fun alignedNormalizationUsesNearestChoiceAndLowerTie() {
        assertEquals(15, ReminderMode.ALIGNED.normalize(17))
        assertEquals(10, ReminderMode.ALIGNED.normalize(11))
    }

    @Test
    fun settingsRejectUnsupportedAlignedInterval() {
        assertThrows(IllegalArgumentException::class.java) {
            ReminderSettings(reminderMode = ReminderMode.ALIGNED, intervalMinutes = 17)
        }
    }

    @Test
    fun settingsAcceptSeventeenMinutesInContinuousMode() {
        assertEquals(
            17,
            ReminderSettings(
                reminderMode = ReminderMode.CONTINUOUS,
                intervalMinutes = 17,
            ).intervalMinutes,
        )
    }
}
