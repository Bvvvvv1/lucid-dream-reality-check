package com.dreamcheck.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize

@Composable
fun DreamCheckApp(viewModel: MainViewModel) {
    var route by rememberSaveable { mutableStateOf(AppRoute.MAIN) }
    val state by viewModel.uiState.collectAsState()
    BackHandler(enabled = route != AppRoute.MAIN) {
        route = when (route) {
            AppRoute.PERMISSIONS -> AppRoute.SETTINGS
            AppRoute.SETTINGS -> AppRoute.MAIN
            AppRoute.MAIN -> AppRoute.MAIN
        }
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (route) {
            AppRoute.MAIN -> MainScreen(
                state = state,
                onEnabledChanged = viewModel::onEnabledChanged,
                onStartTimeChanged = viewModel::onStartTimeChanged,
                onEndTimeChanged = viewModel::onEndTimeChanged,
                onReminderModeChanged = viewModel::onReminderModeChanged,
                onIntervalChanged = viewModel::onIntervalChanged,
                onSettingsClick = { route = AppRoute.SETTINGS },
                onVibrationIntensityChanged = viewModel::onVibrationIntensityChanged,
                onCalendarMonthChanged = viewModel::onCalendarMonthChanged,
            )
            AppRoute.SETTINGS -> SettingsHubScreen(
                onBack = { route = AppRoute.MAIN },
                onPermissionsClick = { route = AppRoute.PERMISSIONS },
                onTestReminder = viewModel::onTestReminder,
            )
            AppRoute.PERMISSIONS -> PermissionScreen(
                state = state,
                onBack = { route = AppRoute.SETTINGS },
                onTestReminder = viewModel::onTestReminder,
            )
        }
    }
}

private enum class AppRoute {
    MAIN,
    SETTINGS,
    PERMISSIONS,
}
