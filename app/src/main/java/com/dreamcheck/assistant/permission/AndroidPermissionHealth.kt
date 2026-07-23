package com.dreamcheck.assistant.permission

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import com.dreamcheck.assistant.reminder.AndroidReminderPresenter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class AndroidPermissionHealth(private val context: Context) : PermissionHealth {
    private val mutableHealth = MutableStateFlow(check())
    override val health: StateFlow<PermissionHealthState> = mutableHealth

    override fun refresh() {
        mutableHealth.value = check()
    }

    private fun check(): PermissionHealthState {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val powerManager = context.getSystemService(PowerManager::class.java)
        return PermissionHealthState(
            items = listOf(
                PermissionItem(
                    PermissionKind.NOTIFICATIONS,
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
                ),
                PermissionItem(
                    PermissionKind.EXACT_ALARM,
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms(),
                ),
                PermissionItem(
                    PermissionKind.FULL_SCREEN,
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || notificationManager.canUseFullScreenIntent(),
                ),
                PermissionItem(PermissionKind.BATTERY_OPTIMIZATION, powerManager.isIgnoringBatteryOptimizations(context.packageName)),
                PermissionItem(PermissionKind.ORIGIN_AUTOSTART, null),
                PermissionItem(PermissionKind.ORIGIN_BACKGROUND_POWER, null),
                PermissionItem(PermissionKind.ORIGIN_LOCK_SCREEN_NOTIFICATION, null),
                PermissionItem(PermissionKind.ORIGIN_BACKGROUND_POPUP, null),
                PermissionItem(PermissionKind.ORIGIN_TASK_LOCK, null),
            ),
            reminderChannelImportance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                notificationManager
                    .getNotificationChannel(AndroidReminderPresenter.CHANNEL_ID)
                    ?.importance
            } else {
                NotificationManager.IMPORTANCE_HIGH
            },
        )
    }
}
