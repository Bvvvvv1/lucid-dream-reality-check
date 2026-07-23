package com.dreamcheck.assistant.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.dreamcheck.assistant.domain.ReminderMode
import com.dreamcheck.assistant.domain.VibrationIntensity
import java.time.LocalTime
import java.time.YearMonth

object MainScreenTags {
    const val MASTER_SWITCH = "master_switch"
    const val TEST_REMINDER = "test_reminder"
    const val INTERVAL_SLIDER = "interval_slider"
    const val START_TIME = "start_time"
    const val END_TIME = "end_time"
    const val PERMISSION_ENTRY = "permission_entry"
    const val PERMISSION_LIST = "permission_list"
    const val ORIGIN_GUIDE_LIST = "origin_guide_list"
    const val VIBRATION_LIGHT = "vibration_light"
    const val VIBRATION_MEDIUM = "vibration_medium"
    const val VIBRATION_STRONG = "vibration_strong"
    const val MODE_ALIGNED = "mode_aligned"
    const val MODE_CONTINUOUS = "mode_continuous"
    const val MAIN_PAGER = "main_pager"
    const val TODAY_LIST = "today_list"
    const val ADJUST_LIST = "adjust_list"
    const val STATISTICS_LIST = "statistics_list"
    const val CALENDAR_LIST = "calendar_list"
    const val PAGE_LIST = ADJUST_LIST
    const val NAV_TODAY = "nav_today"
    const val NAV_ADJUST = "nav_adjust"
    const val NAV_STATISTICS = "nav_statistics"
    const val NAV_CALENDAR = "nav_calendar"
}

enum class MainDestination(
    val label: String,
    val contentDescription: String,
    val icon: ImageVector,
    val testTag: String,
) {
    TODAY("今天", "今天页面", Icons.Filled.Home, MainScreenTags.NAV_TODAY),
    ADJUST("调整", "调整页面", Icons.Filled.Edit, MainScreenTags.NAV_ADJUST),
    STATISTICS("统计", "统计页面", Icons.AutoMirrored.Filled.List, MainScreenTags.NAV_STATISTICS),
    CALENDAR("日历", "日历页面", Icons.Filled.DateRange, MainScreenTags.NAV_CALENDAR),
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MainScreen(
    state: MainUiState,
    onEnabledChanged: (Boolean) -> Unit,
    onStartTimeChanged: (LocalTime) -> Unit,
    onEndTimeChanged: (LocalTime) -> Unit,
    onReminderModeChanged: (ReminderMode) -> Unit,
    onIntervalChanged: (Int) -> Unit,
    onSettingsClick: () -> Unit,
    onVibrationIntensityChanged: (VibrationIntensity) -> Unit,
    onCalendarMonthChanged: (YearMonth) -> Unit,
) {
    val destinations = MainDestination.entries
    val pagerState = rememberPagerState(pageCount = { destinations.size })
    val scope = rememberCoroutineScope()
    val navigationJobs = remember(scope) { NavigationJobController(scope) }
    DisposableEffect(navigationJobs) {
        onDispose(navigationJobs::cancel)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp,
            ) {
                destinations.forEachIndexed { index, destination ->
                    NavigationBarItem(
                        modifier = Modifier.testTag(destination.testTag),
                        selected = pagerState.currentPage == index,
                        onClick = {
                            navigationJobs.navigateTo(
                                page = index,
                                snapToPage = pagerState::scrollToPage,
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = destination.contentDescription,
                            )
                        },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .testTag(MainScreenTags.MAIN_PAGER),
            contentPadding = innerPadding,
            beyondViewportPageCount = NavigationMotion.preloadPageCount(destinations.size),
            key = { page -> destinations[page].name },
        ) { page ->
            when (destinations[page]) {
                MainDestination.TODAY -> TodayScreen(
                    state = state,
                    onEnabledChanged = onEnabledChanged,
                    onSettingsClick = onSettingsClick,
                )
                MainDestination.ADJUST -> AdjustScreen(
                    state = state,
                    onStartTimeChanged = onStartTimeChanged,
                    onEndTimeChanged = onEndTimeChanged,
                    onReminderModeChanged = onReminderModeChanged,
                    onIntervalChanged = onIntervalChanged,
                    onVibrationIntensityChanged = onVibrationIntensityChanged,
                )
                MainDestination.STATISTICS -> StatisticsScreen(state)
                MainDestination.CALENDAR -> CalendarScreen(
                    state = state,
                    onMonthChanged = onCalendarMonthChanged,
                )
            }
        }
    }
}
