package com.dreamcheck.assistant.reminder

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReminderDismissSignalTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun presenterDismiss_notifiesOnlyTheMatchingRegisteredCard() {
        var firstDismisses = 0
        var secondDismisses = 0
        val first = ReminderDismissController(context, "first") { firstDismisses++ }
        val second = ReminderDismissController(context, "second") { secondDismisses++ }
        first.register()
        second.register()

        try {
            AndroidReminderPresenter(context).dismiss("other")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(0, firstDismisses)
            assertEquals(0, secondDismisses)

            AndroidReminderPresenter(context).dismiss("second")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(0, firstDismisses)
            assertEquals(1, secondDismisses)
        } finally {
            first.unregister()
            second.unregister()
        }
    }

    @Test
    fun unregisteredCard_doesNotReceiveExternalDismiss() {
        var dismisses = 0
        val card = ReminderDismissController(context, "one") { dismisses++ }
        card.register()
        card.unregister()

        AndroidReminderPresenter(context).dismiss("one")
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, dismisses)
    }
}
