package com.dreamcheck.assistant.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dreamcheck.assistant.appContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RecoveryReceiver(
    private val schedulerProvider: (Context) -> ReminderScheduler? = { context ->
        context.appContainer.reminderScheduler
    },
    private val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action?.takeIf { it in SYSTEM_RECOVERY_ACTIONS } ?: return

        val pendingResult = goAsync()
        coroutineScope.launch {
            try {
                schedulerProvider(context)?.let { scheduler ->
                    if (action in RESETTING_RECOVERY_ACTIONS) {
                        scheduler.resetAlignmentAndReschedule()
                    } else {
                        scheduler.reschedule()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        val PRESERVING_RECOVERY_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
        val RESETTING_RECOVERY_ACTIONS = setOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
        val SYSTEM_RECOVERY_ACTIONS = PRESERVING_RECOVERY_ACTIONS + RESETTING_RECOVERY_ACTIONS
    }
}
