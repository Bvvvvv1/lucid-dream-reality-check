package com.dreamcheck.assistant.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dreamcheck.assistant.appContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object NotificationActionContract {
    const val EXTRA_REMINDER_ID = "com.dreamcheck.assistant.extra.REMINDER_ID"
    const val EXTRA_ACTION = "com.dreamcheck.assistant.extra.ACTION"
    const val EXTRA_TEST_ONLY = "com.dreamcheck.assistant.extra.TEST_ONLY"
}

class NotificationActionReceiver(
    private val coordinatorProvider: (Context) -> ReminderCoordinator? = { context ->
        context.appContainer.reminderCoordinator
    },
    private val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        coroutineScope.launch {
            try {
                val reminderId = intent.getStringExtra(NotificationActionContract.EXTRA_REMINDER_ID) ?: return@launch
                val action = intent.getStringExtra(NotificationActionContract.EXTRA_ACTION) ?: intent.action ?: return@launch
                val source = when (action) {
                    AndroidReminderPresenter.ACTION_SUCCESS -> ResolutionSource.NOTIFICATION_ACTION
                    AndroidReminderPresenter.ACTION_DELETE -> ResolutionSource.NOTIFICATION_DELETE
                    else -> return@launch
                }
                coordinatorProvider(context)?.resolveFrom(source, reminderId, intent.getBooleanExtra(NotificationActionContract.EXTRA_TEST_ONLY, false))            } finally {
                pendingResult.finish()
            }
        }
    }
}
