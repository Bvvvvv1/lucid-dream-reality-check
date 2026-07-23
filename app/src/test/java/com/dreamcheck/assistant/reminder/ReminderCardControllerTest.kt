package com.dreamcheck.assistant.reminder

import com.dreamcheck.assistant.domain.Resolution
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderCardControllerTest {
    private val start = Instant.parse("2026-07-18T00:00:00Z")

    @Test
    fun countdown_isDerivedFromExpiresAtAndInjectedClock_from60To0() {
        val expiresAt = start.plusSeconds(60)

        assertEquals(60, ReminderCardController.remainingSeconds(expiresAt, fixedClock(start)))
        assertEquals(1, ReminderCardController.remainingSeconds(expiresAt, fixedClock(expiresAt.minusMillis(1))))
        assertEquals(0, ReminderCardController.remainingSeconds(expiresAt, fixedClock(expiresAt)))
        assertEquals(0, ReminderCardController.remainingSeconds(expiresAt, fixedClock(expiresAt.plusSeconds(10))))
    }

    @Test
    fun exitTarget_movesWholeCardAboveScreenWithSafetyMargin() {
        val cardTop = 120f
        val cardHeight = 320f
        val safetyMargin = 24f

        val target = ReminderCardExit.targetTranslationY(cardTop, cardHeight, safetyMargin)

        assertEquals(-(cardTop + cardHeight + safetyMargin), target, 0f)
        assertTrue(target <= -(cardTop + cardHeight + safetyMargin))
    }
    @Test
    fun button_resolvesExactlyOnce() {
        val resolutions = mutableListOf<Resolution>()
        val controller = ReminderCardController(start.plusSeconds(60), fixedClock(start), resolutions::add)

        assertTrue(controller.onButton())
        assertFalse(controller.onButton())
        assertEquals(listOf(Resolution.BUTTON), resolutions)
    }

    @Test
    fun upwardSwipePastThreshold_resolvesOnce() {
        val resolutions = mutableListOf<Resolution>()
        val controller = ReminderCardController(start.plusSeconds(60), fixedClock(start), resolutions::add)

        assertTrue(controller.onSwipeEnd(-121f, thresholdPx = 120f))
        assertFalse(controller.onSwipeEnd(-200f, thresholdPx = 120f))
        assertEquals(listOf(Resolution.SWIPE), resolutions)
    }

    @Test
    fun shortOrDownwardSwipe_doesNotResolveAndReturnsToRest() {
        val resolutions = mutableListOf<Resolution>()
        val controller = ReminderCardController(start.plusSeconds(60), fixedClock(start), resolutions::add)

        assertFalse(controller.onSwipeEnd(-120f, thresholdPx = 120f))
        assertFalse(controller.onSwipeEnd(300f, thresholdPx = 120f))
        assertEquals(0f, controller.restingOffsetAfterRejectedSwipe, 0f)
        assertTrue(resolutions.isEmpty())
    }

    @Test
    fun timeoutAtZero_resolvesOnceAndDoesNotExtendLifecycle() {
        val resolutions = mutableListOf<Resolution>()
        val expired = ReminderCardController(start, fixedClock(start), resolutions::add)

        assertTrue(expired.onTimeoutIfExpired())
        assertFalse(expired.onTimeoutIfExpired())
        assertEquals(listOf(Resolution.TIMEOUT), resolutions)
    }

    private fun fixedClock(instant: Instant): Clock = Clock.fixed(instant, ZoneOffset.UTC)
}
