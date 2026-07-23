package com.dreamcheck.assistant.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderCoordinatorReviewRegressionTest {
    @Test
    fun messageIndexSafety_rejectsRepeatedAndOutOfRangeSelections() {
        val repeated = MessageIndexSafety.validIndex(candidate = 3, lastMessageIndex = 3, size = 24)
        val outOfRange = MessageIndexSafety.validIndex(candidate = 99, lastMessageIndex = 3, size = 24)

        assertTrue(repeated in 0 until 24)
        assertNotEquals(3, repeated)
        assertTrue(outOfRange in 0 until 24)
        assertNotEquals(3, outOfRange)
    }

    @Test
    fun notificationSources_mapToLegalDistinctSuccessResolutions() {
        assertEquals(ResolutionSource.NOTIFICATION_ACTION.resolution, com.dreamcheck.assistant.domain.Resolution.BUTTON)
        assertEquals(ResolutionSource.NOTIFICATION_DELETE.resolution, com.dreamcheck.assistant.domain.Resolution.SWIPE)
    }
}
