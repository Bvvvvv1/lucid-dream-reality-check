package com.dreamcheck.assistant.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.dreamcheck.assistant.ui.components.WheelTimePicker
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WheelTimePickerTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun wheelPicker_exposesIndependentHourAndMinuteWheels() {
        composeRule.setContent {
            WheelTimePicker(
                label = "开始时间",
                value = LocalTime.of(9, 0),
                onValueSettled = {},
            )
        }

        composeRule.onNodeWithContentDescription("开始时间小时").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("开始时间分钟").assertIsDisplayed()
        composeRule.onNodeWithText("09").assertIsDisplayed()
        composeRule.onNodeWithText("00").assertIsDisplayed()
    }

    @Test
    fun oneHourWheelStep_commitsTenOClock() {
        var committed = LocalTime.of(9, 0)
        composeRule.setContent {
            WheelTimePicker(
                label = "开始时间",
                value = LocalTime.of(9, 0),
                onValueSettled = { committed = it },
            )
        }

        composeRule.onNodeWithContentDescription("开始时间小时")
            .performTouchInput { swipeUp(startY = centerY + 30f, endY = centerY - 30f) }
        composeRule.waitForIdle()

        assertEquals(LocalTime.of(10, 0), committed)
    }
}
