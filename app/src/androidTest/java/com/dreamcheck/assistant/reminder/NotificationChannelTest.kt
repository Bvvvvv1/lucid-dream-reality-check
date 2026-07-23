package com.dreamcheck.assistant.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationChannelTest {
    @Test
    fun reminderChannel_isHighImportanceSilentAndMigratesTheLegacyChannel() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                AndroidReminderPresenter.LEGACY_CHANNEL_ID,
                "旧验梦提醒",
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )

        AndroidReminderPresenter(context).ensureChannel()

        val channel = manager.getNotificationChannel(AndroidReminderPresenter.CHANNEL_ID)

        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertNull(channel.sound)
        assertFalse(channel.shouldVibrate())
        assertEquals(false, channel.canBypassDnd())
        assertNull(manager.getNotificationChannel(AndroidReminderPresenter.LEGACY_CHANNEL_ID))
    }
}
