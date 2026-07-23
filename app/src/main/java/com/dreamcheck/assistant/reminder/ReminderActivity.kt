package com.dreamcheck.assistant.reminder

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.dreamcheck.assistant.DreamCheckApplication
import com.dreamcheck.assistant.domain.ReminderMessages
import com.dreamcheck.assistant.domain.Resolution
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ReminderActivity : ComponentActivity() {
    private var dismissController: ReminderDismissController? = null
    private val clock: Clock = Clock.systemUTC()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID)?.takeIf { it.isNotBlank() } ?: run {
            finish()
            return
        }
        val messageIndex = intent.getIntExtra(EXTRA_MESSAGE_INDEX, 0).takeIf { it in ReminderMessages.all.indices } ?: 0
        val expiresAt = intent.getLongExtra(EXTRA_EXPIRES_AT_EPOCH_MILLIS, 0L).takeIf { it > 0L }?.let(Instant::ofEpochMilli) ?: run {
            finish()
            return
        }
        val testOnly = intent.getBooleanExtra(EXTRA_TEST_ONLY, false)

        dismissController = ReminderDismissController(this, reminderId, ::finish).also { it.register() }

        setContent {
            val copy = ReminderMessages.all[messageIndex]
            ReminderCard(
                title = copy.title,
                message = copy.body,
                expiresAt = expiresAt,
                clock = clock,
                onResolution = { resolution -> resolve(reminderId, testOnly, resolution) },
            )
        }
    }

    override fun onDestroy() {
        dismissController?.unregister()
        super.onDestroy()
    }

    private fun resolve(reminderId: String, testOnly: Boolean, resolution: Resolution) {
        lifecycleScope.launch {
            val coordinator = (application as DreamCheckApplication).appContainer.reminderCoordinator
            when (resolution) {
                Resolution.BUTTON -> coordinator.resolveFrom(ResolutionSource.BUTTON, reminderId, testOnly)
                Resolution.SWIPE -> coordinator.resolveFrom(ResolutionSource.SWIPE, reminderId, testOnly)
                Resolution.TIMEOUT -> coordinator.resolveTimeout(reminderId)
                Resolution.PAUSED -> Unit
            }
            if (resolution == Resolution.SWIPE) delay(ReminderCardMotion.EXIT_ANIMATION_MILLIS.toLong())
            finish()
        }
    }

    companion object {
        const val EXTRA_REMINDER_ID = "com.dreamcheck.assistant.extra.REMINDER_ID"
        const val EXTRA_MESSAGE_INDEX = "com.dreamcheck.assistant.extra.MESSAGE_INDEX"
        const val EXTRA_TEST_ONLY = "com.dreamcheck.assistant.extra.TEST_ONLY"
        const val EXTRA_EXPIRES_AT_EPOCH_MILLIS = "com.dreamcheck.assistant.extra.EXPIRES_AT_EPOCH_MILLIS"
    }
}
