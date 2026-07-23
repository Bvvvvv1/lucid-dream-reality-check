package com.dreamcheck.assistant.permission

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.dreamcheck.assistant.reminder.AndroidReminderPresenter
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsIntentsTest {
    @Test
    fun reminderChannelIntent_targetsThisAppAndTheV2Channel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = SettingsIntents.reminderChannelIntent(context)

        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(
            context.packageName,
            intent.getStringExtra(Settings.EXTRA_APP_PACKAGE),
        )
        assertEquals(
            AndroidReminderPresenter.CHANNEL_ID,
            intent.getStringExtra(Settings.EXTRA_CHANNEL_ID),
        )
    }
}
