package com.dreamcheck.assistant.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

interface AlarmGateway {
    fun canScheduleExactAlarms(): Boolean

    fun scheduleExactAndAllowWhileIdle(alarm: ScheduledAlarm)

    fun cancelCurrent()
}

class SystemAlarmGateway(
    private val context: Context,
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java),
) : AlarmGateway {
    override fun canScheduleExactAlarms(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    override fun scheduleExactAndAllowWhileIdle(alarm: ScheduledAlarm) {
        if (!canScheduleExactAlarms()) return

        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            alarm.triggerAt.toEpochMilli(),
            pendingIntent(alarm),
        )
    }

    override fun cancelCurrent() {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            AlarmContract.CURRENT_ALARM_REQUEST_CODE,
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun pendingIntent(alarm: ScheduledAlarm): PendingIntent = PendingIntent.getBroadcast(
        context,
        AlarmContract.CURRENT_ALARM_REQUEST_CODE,
        Intent(context, AlarmReceiver::class.java)
            .putExtra(AlarmContract.EXTRA_REMINDER_ID, alarm.reminderId)
            .putExtra(AlarmContract.EXTRA_SCHEDULED_AT_EPOCH_MILLIS, alarm.triggerAt.toEpochMilli()),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
