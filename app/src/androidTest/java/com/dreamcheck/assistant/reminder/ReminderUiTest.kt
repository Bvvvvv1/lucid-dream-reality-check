package com.dreamcheck.assistant.reminder

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.down
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.up
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dreamcheck.assistant.domain.Resolution
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun card_showsApprovedMessageExactButtonAndNoStatisticsOrHistory() {
        setReminderCard()

        composeRule.onNodeWithText(APPROVED_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithText(ReminderUiStrings.CONFIRM).assertIsDisplayed()
        composeRule.onAllNodesWithText("今日成功").assertCountEquals(0)
        composeRule.onAllNodesWithText("历史").assertCountEquals(0)
    }

    @Test
    fun card_isCenteredAndDoesNotFillTheWindow() {
        setReminderCard()

        val cardWidth = composeRule.onNodeWithTag(ReminderUiTags.CARD).getBoundsInRoot().let { it.right - it.left }
        val windowWidth = composeRule.onNodeWithTag(ReminderUiTags.SCRIM).getBoundsInRoot().let { it.right - it.left }
        val expectedWidth = minOf(windowWidth * 0.82f, 420.dp)
        assertEquals(expectedWidth.value, cardWidth.value, 2f)
    }

    @Test
    fun buttonEmitsButtonOnlyOnce() {
        val resolutions = mutableListOf<Resolution>()
        setReminderCard(resolutions)

        composeRule.onNodeWithTag(ReminderUiTags.CONFIRM_BUTTON).performClick()
        composeRule.onNodeWithTag(ReminderUiTags.CONFIRM_BUTTON).performClick()

        assertEquals(listOf(Resolution.BUTTON), resolutions)
    }

    @Test
    fun upwardSwipePastThreshold_emitsSwipeOnlyOnce() {
        val resolutions = mutableListOf<Resolution>()
        setReminderCard(resolutions)

        composeRule.onNodeWithTag(ReminderUiTags.CARD).performTouchInput { swipeUp() }
        composeRule.waitForIdle()

        assertEquals(listOf(Resolution.SWIPE), resolutions)
    }

    @Test
    fun countdown_usesComposeClock_from60To0_andEmitsTimeoutOnce() {
        val resolutions = mutableListOf<Resolution>()
        setLiveReminderCard(resolutions)

        composeRule.onAllNodesWithText("60", substring = true).assertCountEquals(1)
        composeRule.mainClock.advanceTimeBy(60_000)
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("0", substring = true).assertCountEquals(1)
        assertEquals(listOf(Resolution.TIMEOUT), resolutions)
    }

    @Test
    fun shortAndDownwardDrags_doNotResolve_andReturnCardToInitialBounds() {
        val resolutions = mutableListOf<Resolution>()
        setLiveReminderCard(resolutions)
        val initialTop = composeRule.onNodeWithTag(ReminderUiTags.CARD).getBoundsInRoot().top

        composeRule.onNodeWithTag(ReminderUiTags.CARD).performTouchInput {
            down(center)
            moveBy(Offset(0f, -24f))
            up()
        }
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithTag(ReminderUiTags.CARD).performTouchInput {
            down(center)
            moveBy(Offset(0f, 120f))
            up()
        }
        composeRule.mainClock.advanceTimeBy(200)

        assertTrue(resolutions.isEmpty())
        assertEquals(initialTop.value, composeRule.onNodeWithTag(ReminderUiTags.CARD).getBoundsInRoot().top.value, 2f)
    }

    @Test
    fun acceptedSwipe_exitsAboveWindow_andIgnoresSecondTouch() {
        val resolutions = mutableListOf<Resolution>()
        setLiveReminderCard(resolutions)

        composeRule.onNodeWithTag(ReminderUiTags.CARD).performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(1)
        composeRule.onNodeWithTag(ReminderUiTags.CARD).performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(ReminderCardMotion.EXIT_ANIMATION_MILLIS.toLong() + 1)

        assertEquals(listOf(Resolution.SWIPE), resolutions)
        assertTrue(composeRule.onNodeWithTag(ReminderUiTags.CARD).getBoundsInRoot().bottom.value <= 0f)
    }
    private fun setReminderCard(resolutions: MutableList<Resolution> = mutableListOf()) {
        composeRule.setContent {
            ReminderCard(
                title = "停下，验梦",
                message = APPROVED_MESSAGE,
                expiresAt = Instant.parse("2026-07-18T00:01:00Z"),
                clock = Clock.fixed(Instant.parse("2026-07-18T00:00:00Z"), ZoneOffset.UTC),
                onResolution = resolutions::add,
            )
        }
    }

    private fun setLiveReminderCard(resolutions: MutableList<Resolution>) {
        val start = Instant.parse("2026-07-18T00:00:00Z")
        composeRule.mainClock.autoAdvance = false
        val clock = object : Clock() {
            override fun getZone(): ZoneOffset = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId): Clock = this
            override fun instant(): Instant = start.plusMillis(composeRule.mainClock.currentTime)
        }
        composeRule.setContent {
            ReminderCard(
                title = "停下，验梦",
                message = APPROVED_MESSAGE,
                expiresAt = start.plusSeconds(60),
                clock = clock,
                onResolution = resolutions::add,
            )
        }
    }
    private companion object {
        const val APPROVED_MESSAGE = "等等——你现在真的醒着吗？掰一掰手指，确认一下。"
    }
}
