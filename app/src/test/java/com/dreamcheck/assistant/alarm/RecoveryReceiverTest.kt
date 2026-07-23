package com.dreamcheck.assistant.alarm

import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class RecoveryReceiverTest {
    @Test
    fun `boot package and permission recovery preserve alignment anchor`() {
        val scheduler = FakeReminderScheduler()
        val receiver = RecoveryReceiver(
            schedulerProvider = { _ -> scheduler },
            coroutineScope = CoroutineScope(Dispatchers.Unconfined),
        )
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val filter = IntentFilter().apply {
            RecoveryReceiver.SYSTEM_RECOVERY_ACTIONS.forEach(::addAction)
        }
        context.registerReceiver(receiver, filter)

        try {
            RecoveryReceiver.PRESERVING_RECOVERY_ACTIONS.forEach { action ->
                context.sendBroadcast(Intent(action))
            }
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            context.unregisterReceiver(receiver)
        }

        assertEquals(RecoveryReceiver.PRESERVING_RECOVERY_ACTIONS.size, scheduler.rescheduleCalls)
        assertEquals(0, scheduler.resetCalls)
    }

    @Test
    fun `clock and timezone recovery reset alignment anchor`() {
        val scheduler = FakeReminderScheduler()
        val receiver = RecoveryReceiver(
            schedulerProvider = { _ -> scheduler },
            coroutineScope = CoroutineScope(Dispatchers.Unconfined),
        )
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val filter = IntentFilter().apply {
            RecoveryReceiver.RESETTING_RECOVERY_ACTIONS.forEach(::addAction)
        }
        context.registerReceiver(receiver, filter)

        try {
            RecoveryReceiver.RESETTING_RECOVERY_ACTIONS.forEach { action ->
                context.sendBroadcast(Intent(action))
            }
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            context.unregisterReceiver(receiver)
        }

        assertEquals(0, scheduler.rescheduleCalls)
        assertEquals(2, scheduler.resetCalls)
    }

    private class FakeReminderScheduler : ReminderScheduler {
        var rescheduleCalls = 0
            private set
        var resetCalls = 0
            private set

        override suspend fun reschedule() {
            rescheduleCalls += 1
        }

        override suspend fun resetAlignmentAndReschedule() {
            resetCalls += 1
        }

        override suspend fun cancel() = Unit
    }
}
