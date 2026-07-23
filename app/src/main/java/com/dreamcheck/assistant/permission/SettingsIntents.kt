package com.dreamcheck.assistant.permission

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.dreamcheck.assistant.reminder.AndroidReminderPresenter

object SettingsIntents {
    fun open(context: Context, kind: PermissionKind) {
        val intent = when (kind) {
            PermissionKind.EXACT_ALARM -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, appUri(context)) else appDetails(context)
            PermissionKind.FULL_SCREEN -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, appUri(context))
            } else appDetails(context)
            PermissionKind.BATTERY_OPTIMIZATION -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, appUri(context))
            PermissionKind.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            else -> appDetails(context)
        }
        context.startActivity(if (intent.resolveActivity(context.packageManager) != null) intent else appDetails(context))
    }

    internal fun reminderChannelIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(
                    Settings.EXTRA_CHANNEL_ID,
                    AndroidReminderPresenter.CHANNEL_ID,
                )
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }

    fun openReminderChannel(context: Context) {
        val intent = reminderChannelIntent(context)
        context.startActivity(
            if (intent.resolveActivity(context.packageManager) != null) intent else appDetails(context),
        )
    }

    fun appDetails(context: Context): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri(context))
    private fun appUri(context: Context): Uri = Uri.parse("package:${context.packageName}")
}
