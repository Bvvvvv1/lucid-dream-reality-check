package com.dreamcheck.assistant.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dreamcheck.assistant.domain.DailyStatistics
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderMode
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.domain.Resolution
import com.dreamcheck.assistant.domain.VibrationIntensity
import com.dreamcheck.assistant.permission.PermissionHealthState
import com.dreamcheck.assistant.permission.PermissionItem
import com.dreamcheck.assistant.permission.PermissionKind
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun mainScreen_hasFourTopLevelDestinations() {
        setMain()

        listOf("今天", "调整", "统计", "日历").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        composeRule.onNodeWithTag(MainScreenTags.NAV_TODAY).assertIsSelected()
    }

    @Test
    fun horizontalSwipe_updatesBottomNavigationSelection() {
        setMain()

        composeRule.onNodeWithTag(MainScreenTags.MAIN_PAGER)
            .performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(MainScreenTags.NAV_ADJUST).assertIsSelected()
    }

    @Test
    fun adjustPage_hasTimeWheelsIntervalAndVibrationControls() {
        setMain()
        navigateTo("调整")

        composeRule.onNodeWithContentDescription("开始时间小时").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("开始时间分钟").assertIsDisplayed()
        scrollPageTo(hasContentDescription("结束时间小时"))
        composeRule.onNodeWithContentDescription("结束时间小时").assertIsDisplayed()
        scrollPageTo(hasContentDescription(MainScreenTags.INTERVAL_SLIDER))
        composeRule.onNodeWithContentDescription(MainScreenTags.INTERVAL_SLIDER).assertIsDisplayed()
        scrollPageTo(hasContentDescription(MainScreenTags.VIBRATION_STRONG))
        composeRule.onNodeWithContentDescription(MainScreenTags.VIBRATION_LIGHT).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(MainScreenTags.VIBRATION_MEDIUM).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(MainScreenTags.VIBRATION_STRONG).assertIsDisplayed()
    }

    @Test
    fun vibrationSelection_isDeliveredFromAdjustPage() {
        var selected: VibrationIntensity? = null
        setMain(onVibrationIntensityChanged = { selected = it })
        navigateTo("调整")

        scrollPageTo(hasContentDescription(MainScreenTags.VIBRATION_STRONG))
        composeRule.onNodeWithContentDescription(MainScreenTags.VIBRATION_STRONG).performClick()

        assertEquals(VibrationIntensity.STRONG, selected)
    }

    @Test
    fun adjustPage_showsAlignedSelectedAndDispatchesContinuousMode() {
        var selected: ReminderMode? = null
        setMain(
            state = MainUiState(settings = ReminderSettings(reminderMode = ReminderMode.ALIGNED)),
            onReminderModeChanged = { selected = it },
        )
        navigateTo("调整")

        scrollPageTo(hasContentDescription(MainScreenTags.MODE_ALIGNED))
        composeRule.onNodeWithContentDescription(MainScreenTags.MODE_ALIGNED)
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        composeRule.onNodeWithContentDescription(MainScreenTags.MODE_CONTINUOUS).performClick()

        assertEquals(ReminderMode.CONTINUOUS, selected)
    }

    @Test
    fun alignedAdjustment_showsCurrentFixedInterval() {
        setMain(
            state = MainUiState(settings = ReminderSettings(intervalMinutes = 90)),
        )
        navigateTo("调整")

        scrollPageTo(hasText("90 分钟"))
        composeRule.onNodeWithText("90 分钟").assertIsDisplayed()
    }

    @Test
    fun statisticsPage_hasRateRingAndNoPermissionHealth() {
        setMain(
            state = MainUiState(
                statistics = DailyStatistics(success = 8, ignored = 3),
            ),
        )
        navigateTo("统计")

        composeRule.onNodeWithContentDescription("今日有效验梦率 72%").assertIsDisplayed()
        composeRule.onNodeWithText("8 / 11").assertIsDisplayed()
        composeRule.onNodeWithText("权限健康").assertDoesNotExist()
    }

    @Test
    fun calendarPage_showsGregorianHeatAndSelectedDayDetails() {
        setMain(state = julyCalendarState())
        navigateTo("日历")

        composeRule.onNodeWithText("2026 年 7 月").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("2026年7月20日，成功8次").performClick()
        composeRule.onNodeWithText("20 日 · 星期一").assertIsDisplayed()
        composeRule.onNodeWithText("8 / 10").assertIsDisplayed()
    }

    @Test
    fun settingsHub_hidesPermissionDetailsBehindSecondaryEntry() {
        composeRule.setContent {
            SettingsHubScreen(
                onBack = {},
                onPermissionsClick = {},
                onTestReminder = {},
            )
        }

        composeRule.onNodeWithText("更多设置").assertIsDisplayed()
        composeRule.onNodeWithText("权限与诊断").assertIsDisplayed()
        composeRule.onNodeWithText("精确闹钟").assertDoesNotExist()
    }

    @Test
    fun primaryControlsRemainReachableAtTwoHundredPercentFontScale() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                MainScreen(
                    state = MainUiState(),
                    onEnabledChanged = {},
                    onStartTimeChanged = {},
                    onEndTimeChanged = {},
                    onReminderModeChanged = {},
                    onIntervalChanged = {},
                    onSettingsClick = {},
                    onVibrationIntensityChanged = {},
                    onCalendarMonthChanged = {},
                )
            }
        }

        navigateTo("调整")
        composeRule.onNodeWithContentDescription("开始时间小时").assertIsDisplayed()
        scrollPageTo(hasContentDescription(MainScreenTags.INTERVAL_SLIDER))
        composeRule.onNodeWithContentDescription(MainScreenTags.INTERVAL_SLIDER).assertIsDisplayed()
    }

    @Test
    fun permissionScreen_stillExposesOriginOsAndWearableDiagnostics() {
        composeRule.setContent {
            PermissionScreen(
                state = MainUiState(permissionHealth = missingExactAlarm()),
                onBack = {},
                onTestReminder = {},
            )
        }

        scrollPermissionTo(hasText("顶部悬浮与小米手环"))
        composeRule.onNodeWithText("顶部悬浮与小米手环").assertIsDisplayed()
        scrollPermissionTo(hasText("立即测试提醒"))
        composeRule.onNodeWithText("立即测试提醒").assertIsDisplayed()
    }

    private fun setMain(
        state: MainUiState = MainUiState(),
        onVibrationIntensityChanged: (VibrationIntensity) -> Unit = {},
        onReminderModeChanged: (ReminderMode) -> Unit = {},
    ) {
        composeRule.setContent {
            MainScreen(
                state = state,
                onEnabledChanged = {},
                onStartTimeChanged = {},
                onEndTimeChanged = {},
                onReminderModeChanged = onReminderModeChanged,
                onIntervalChanged = {},
                onSettingsClick = {},
                onVibrationIntensityChanged = onVibrationIntensityChanged,
                onCalendarMonthChanged = {},
            )
        }
    }

    private fun navigateTo(label: String) {
        composeRule.onNodeWithText(label).performClick()
        composeRule.waitForIdle()
    }

    private fun scrollPageTo(matcher: SemanticsMatcher) {
        composeRule.onNodeWithTag(MainScreenTags.PAGE_LIST).performScrollToNode(matcher)
    }

    private fun scrollPermissionTo(matcher: SemanticsMatcher) {
        composeRule.onNodeWithTag(MainScreenTags.PERMISSION_LIST).performScrollToNode(matcher)
    }

    private fun julyCalendarState(): MainUiState {
        val date = LocalDate.of(2026, 7, 20)
        val successes = (1..8).map { index ->
            event("success-" + index, date, ReminderStatus.SUCCESS, Resolution.BUTTON, index)
        }
        val ignored = (1..2).map { index ->
            event("ignored-" + index, date, ReminderStatus.IGNORED, Resolution.TIMEOUT, index + 8)
        }
        return MainUiState(
            date = date,
            calendarMonth = YearMonth.of(2026, 7),
            calendarEvents = successes + ignored,
        )
    }

    private fun event(
        id: String,
        date: LocalDate,
        status: ReminderStatus,
        resolution: Resolution,
        minute: Int,
    ): ReminderEvent {
        val minuteText = minute.toString().padStart(2, '0')
        return ReminderEvent(
            id = id,
            scheduledAt = Instant.parse("2026-07-20T01:" + minuteText + ":00Z"),
            triggeredAt = Instant.parse("2026-07-20T01:" + minuteText + ":00Z"),
            resolvedAt = Instant.parse("2026-07-20T01:" + minuteText + ":30Z"),
            localDate = date,
            messageIndex = 0,
            status = status,
            resolution = resolution,
        )
    }

    private fun missingExactAlarm() = PermissionHealthState(
        PermissionKind.entries.map { kind ->
            PermissionItem(
                kind = kind,
                ready = if (kind.name.startsWith("ORIGIN_")) null else kind != PermissionKind.EXACT_ALARM,
            )
        },
    )
}
