package com.dreamcheck.assistant

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppContainerRobolectricIntegrationTest {
    @Test
    fun dreamCheckApplicationAndApplicationContextShareTheRealSingletonContainer() {
        val application = ApplicationProvider.getApplicationContext<DreamCheckApplication>()
        val fromContext = application.applicationContext.appContainer
        val container = application.appContainer

        try {
            assertSame(container, fromContext)
            assertSame(container.database, fromContext.database)
            assertSame(container.settingsRepository, fromContext.settingsRepository)
            assertSame(container.reminderScheduler, fromContext.reminderScheduler)
            assertSame(container.reminderCoordinator, fromContext.reminderCoordinator)
        } finally {
            runBlocking { container.closeForTest() }
        }
    }
}