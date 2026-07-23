package com.dreamcheck.assistant.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

object ReminderDismissSignal {
    const val ACTION_DISMISS = "com.dreamcheck.assistant.action.DISMISS_REMINDER_CARD"
    const val EXTRA_REMINDER_ID = "com.dreamcheck.assistant.extra.REMINDER_ID"

    fun send(context: Context, reminderId: String) {
        context.sendBroadcast(
            Intent(ACTION_DISMISS)
                .setPackage(context.packageName)
                .putExtra(EXTRA_REMINDER_ID, reminderId),
        )
    }
}

class ReminderDismissController(
    private val context: Context,
    private val reminderId: String,
    private val onDismiss: () -> Unit,
) {
    private var registered = false
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == ReminderDismissSignal.ACTION_DISMISS &&
                intent.getStringExtra(ReminderDismissSignal.EXTRA_REMINDER_ID) == reminderId
            ) {
                onDismiss()
            }
        }
    }

    fun register() {
        if (registered) return
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(ReminderDismissSignal.ACTION_DISMISS),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        registered = true
    }

    fun unregister() {
        if (!registered) return
        context.unregisterReceiver(receiver)
        registered = false
    }
}
