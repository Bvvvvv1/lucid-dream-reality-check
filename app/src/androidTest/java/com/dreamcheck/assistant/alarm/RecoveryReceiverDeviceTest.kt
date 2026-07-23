package com.dreamcheck.assistant.alarm

import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dreamcheck.assistant.DreamCheckApplication
import com.dreamcheck.assistant.appContainer
import com.dreamcheck.assistant.domain.ReminderSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecoveryReceiverDeviceTest {
    @Test
    fun defaultProductionProviderHandlesManifestRegisteredRecoveryAction() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<DreamCheckApplication>()
        val context = application.applicationContext
        val receiverName = RecoveryReceiver::class.java.name
        val registered = context.packageManager.queryBroadcastReceivers(
            Intent(Intent.ACTION_BOOT_COMPLETED).setPackage(context.packageName),
            PackageManager.GET_META_DATA,
        ).any { it.activityInfo?.name == receiverName }
        assertTrue(registered)

        val settings = application.appContainer.settingsRepository
        val original = settings.settings.first()
        try {
            settings.update(ReminderSettings(enabled = false, nextScheduledAtEpochMillis = System.currentTimeMillis() + 60_000L))
            RecoveryReceiver(coroutineScope = CoroutineScope(Dispatchers.Unconfined)).onReceive(
                context,
                Intent(Intent.ACTION_BOOT_COMPLETED),
            )
            withTimeout(2_000L) {
                settings.settings.filter { it.nextScheduledAtEpochMillis == null }.first()
            }
        } finally {
            settings.update(original.copy(nextScheduledAtEpochMillis = null))
            if (original.enabled) {
                application.appContainer.reminderScheduler.reschedule()
            } else {
                application.appContainer.reminderScheduler.cancel()
            }
        }
    }
}