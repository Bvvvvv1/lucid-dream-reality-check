package com.dreamcheck.assistant.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dreamcheck.assistant.appContainer
import com.dreamcheck.assistant.reminder.ReminderCoordinator
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AlarmReceiver(
    private val coordinatorProvider: (Context) -> ReminderCoordinator? = { context ->
        context.appContainer.reminderCoordinator
    },
    private val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        coroutineScope.launch {
            try {
                val reminderId = intent.getStringExtra(AlarmContract.EXTRA_REMINDER_ID)?.takeIf { it.isNotBlank() } ?: return@launch
                val scheduledAt = intent.getLongExtra(AlarmContract.EXTRA_SCHEDULED_AT_EPOCH_MILLIS, -1L)
                    .takeIf { it >= 0L }?.let(Instant::ofEpochMilli) ?: return@launch
                coordinatorProvider(context)?.deliver(reminderId, scheduledAt, testOnly = false)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
