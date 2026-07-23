package com.dreamcheck.assistant.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.Clock

class AndroidReminderPresenter(
    private val context: Context,
    private val notificationManager: NotificationManager = context.getSystemService(NotificationManager::class.java),
    private val clock: Clock = Clock.systemUTC(),
) : ReminderPresenter {
    override suspend fun present(presentation: ReminderPresentation): Boolean {
        ensureChannel()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(presentation.title)
            .setContentText(presentation.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(presentation.message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setLocalOnly(false)
            .setAutoCancel(true)
            .setTimeoutAfter(ReminderCoordinator.TIMEOUT_MILLIS)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent(presentation))
            .setDeleteIntent(actionIntent(presentation, ACTION_DELETE))
            .addAction(0, "我已完成验梦", actionIntent(presentation, ACTION_SUCCESS))
            .apply {
                if (canUseFullScreenIntent()) setFullScreenIntent(contentIntent(presentation), true)
            }
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(notificationId(presentation.reminderId), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun dismiss(reminderId: String) {
        NotificationManagerCompat.from(context).cancel(notificationId(reminderId))
        ReminderDismissSignal.send(context, reminderId)
    }

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "验梦提醒", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(false)
        }
        notificationManager.createNotificationChannel(channel)
        notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
    }

    private fun contentIntent(presentation: ReminderPresentation): PendingIntent = PendingIntent.getActivity(
        context,
        notificationId(presentation.reminderId),
        Intent(context, ReminderActivity::class.java)
            .putExtra(ReminderActivity.EXTRA_REMINDER_ID, presentation.reminderId)
            .putExtra(ReminderActivity.EXTRA_MESSAGE_INDEX, presentation.messageIndex)
            .putExtra(ReminderActivity.EXTRA_TEST_ONLY, presentation.testOnly)
            .putExtra(ReminderActivity.EXTRA_EXPIRES_AT_EPOCH_MILLIS, clock.millis() + ReminderCoordinator.TIMEOUT_MILLIS),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun actionIntent(presentation: ReminderPresentation, action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        notificationId(presentation.reminderId),
        Intent(context, NotificationActionReceiver::class.java)
            .setAction(action)
            .putExtra(NotificationActionContract.EXTRA_REMINDER_ID, presentation.reminderId)
            .putExtra(NotificationActionContract.EXTRA_ACTION, action)
            .putExtra(NotificationActionContract.EXTRA_TEST_ONLY, presentation.testOnly),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun canUseFullScreenIntent(): Boolean =
        Build.VERSION.SDK_INT < 34 || notificationManager.canUseFullScreenIntent()

    private fun notificationId(reminderId: String): Int = reminderId.hashCode()

    companion object {
        const val CHANNEL_ID = "dream_check_alerts_v2"
        const val LEGACY_CHANNEL_ID = "dream_check_reminders"
        const val ACTION_SUCCESS = "com.dreamcheck.assistant.action.SUCCESS"
        const val ACTION_DELETE = "com.dreamcheck.assistant.action.DELETE"
    }
}
