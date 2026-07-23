package com.dreamcheck.assistant.reminder

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.dreamcheck.assistant.alarm.AlarmContract
import com.dreamcheck.assistant.alarm.AlarmReceiver
import com.dreamcheck.assistant.alarm.DiagnosticRecorder
import com.dreamcheck.assistant.alarm.ReminderScheduler
import com.dreamcheck.assistant.data.settings.SettingsRepository
import com.dreamcheck.assistant.domain.DailyStatistics
import com.dreamcheck.assistant.domain.DiagnosticType
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderMessages
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.domain.Resolution
import com.dreamcheck.assistant.domain.TimeWindow
import com.dreamcheck.assistant.domain.VibrationIntensity
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReminderDeliveryRegressionTest {
    private val now = Instant.parse("2026-07-18T02:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun timeout_keepsRunningPastItsOwnCancellationPointUntilYieldingSchedulerCompletes() = runTest {
        val fixture = fixture(this, yieldingScheduler = true)

        fixture.coordinator.deliver("timeout", now, testOnly = false)
        advanceTimeBy(ReminderCoordinator.TIMEOUT_MILLIS)
        advanceUntilIdle()

        assertEquals(listOf(Triple("timeout", ReminderStatus.IGNORED, Resolution.TIMEOUT)), fixture.outcomes.resolved)
        assertEquals(1, fixture.vibration.stops)
        assertEquals(1, fixture.presenter.dismisses)
        assertEquals(1, fixture.scheduler.reschedules)
    }

    @Test
    fun action_competingAtPresentReturn_startsThenStopsAndHasOneWinnerCleanup() = runTest {
        val presenter = GatedPresenter()
        val fixture = fixture(this, presenter = presenter)
        val delivery = async { fixture.coordinator.deliver("race", now, testOnly = false) }
        runCurrent()
        assertTrue(presenter.entered.isCompleted)
        val action = async { fixture.coordinator.resolveSuccess("race", Resolution.BUTTON) }
        runCurrent()
        assertFalse(action.isCompleted)

        presenter.release.complete(true)
        advanceUntilIdle()
        delivery.await()
        action.await()

        assertEquals(listOf(Triple("race", ReminderStatus.SUCCESS, Resolution.BUTTON)), fixture.outcomes.resolved)
        assertEquals(listOf("start", "stop"), fixture.vibration.events)
        assertEquals(1, fixture.presenter.dismisses)
        assertEquals(1, fixture.scheduler.reschedules)
    }

    @Test
    fun recreatedCoordinator_withNoActiveMemory_usesRepositoryWinnerAndCleansUpOnce() = runTest {
        val fixture = fixture(this)
        fixture.outcomes.pending += "recreated"

        fixture.coordinator.resolveFrom(ResolutionSource.NOTIFICATION_DELETE, "recreated")
        fixture.coordinator.resolveFrom(ResolutionSource.NOTIFICATION_DELETE, "recreated")

        assertEquals(listOf(Triple("recreated", ReminderStatus.SUCCESS, Resolution.SWIPE)), fixture.outcomes.resolved)
        assertEquals(1, fixture.vibration.stops)
        assertEquals(1, fixture.presenter.dismisses)
        assertEquals(1, fixture.scheduler.reschedules)
    }

    @Test
    fun productionDelivery_givesSelectorTheLastIndexAndNeverPresentsIt() = runTest {
        var receivedLast: Int? = null
        val fixture = fixture(this, selector = { last -> receivedLast = last; last ?: 0 })

        fixture.coordinator.deliver("selection", now, testOnly = false)
        runCurrent()

        assertEquals(3, receivedLast)
        assertNotEquals(3, fixture.presenter.presentations.single().messageIndex)
        assertTrue(fixture.presenter.presentations.single().messageIndex in ReminderMessages.all.indices)
    }

    @Test
    fun reminderNotification_isHeadsUpWearableVisibleAndNotSilentGrouped() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
        val presenter = AndroidReminderPresenter(context)
        val presentation = ReminderPresentation(
            reminderId = "heads-up",
            messageIndex = 0,
            title = ReminderMessages.all.first().title,
            message = ReminderMessages.all.first().body,
            testOnly = true,
        )

        try {
            assertTrue(presenter.present(presentation))
            val notification = manager.activeNotifications.single().notification

            assertEquals(ReminderMessages.all.first().title, notification.extras.getString(Notification.EXTRA_TITLE))
            assertEquals(ReminderMessages.all.first().body, notification.extras.getCharSequence(Notification.EXTRA_TEXT))
            assertEquals(Notification.PRIORITY_HIGH, notification.priority)
            assertEquals(Notification.CATEGORY_ALARM, notification.category)
            assertFalse(NotificationCompat.getLocalOnly(notification))
            assertNotEquals(
                NotificationCompat.GROUP_KEY_SILENT,
                NotificationCompat.getGroup(notification),
            )
        } finally {
            manager.cancelAll()
        }
    }

    @Test
    fun notificationReceiver_parsesSuccessDeleteAndTestOnlyExtrasThroughItsActualBroadcastPath() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixture = fixture(this)
        val receiver = NotificationActionReceiver({ fixture.coordinator }, CoroutineScope(Dispatchers.Unconfined))
        context.registerReceiver(receiver, IntentFilter().apply {
            addAction(AndroidReminderPresenter.ACTION_SUCCESS)
            addAction(AndroidReminderPresenter.ACTION_DELETE)
        }, Context.RECEIVER_NOT_EXPORTED)
        try {
            fixture.coordinator.deliver("success", now, testOnly = false)
            context.sendBroadcast(actionIntent(AndroidReminderPresenter.ACTION_SUCCESS, "success", false))
            shadowOf(Looper.getMainLooper()).idle()
            fixture.outcomes.pending += "delete"
            context.sendBroadcast(actionIntent(AndroidReminderPresenter.ACTION_DELETE, "delete", false))
            shadowOf(Looper.getMainLooper()).idle()
            fixture.coordinator.deliver("test", now, testOnly = true)
            context.sendBroadcast(actionIntent(AndroidReminderPresenter.ACTION_SUCCESS, "test", true))
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            context.unregisterReceiver(receiver)
        }

        assertEquals(
            listOf(
                Triple("success", ReminderStatus.SUCCESS, Resolution.BUTTON),
                Triple("delete", ReminderStatus.SUCCESS, Resolution.SWIPE),
            ),
            fixture.outcomes.resolved,
        )
        assertEquals(2, fixture.scheduler.reschedules)
        assertTrue("test-only action must not resolve a formal row" !in fixture.outcomes.resolved.map { it.first })
    }


    @Test
    fun recreatedFormalPending_testOnlyNotificationAction_doesNotTransitionOrReschedule() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixture = fixture(this)
        fixture.outcomes.pending += "recreated-test-only"
        val receiver = NotificationActionReceiver({ fixture.coordinator }, CoroutineScope(Dispatchers.Unconfined))
        context.registerReceiver(
            receiver,
            IntentFilter(AndroidReminderPresenter.ACTION_SUCCESS),
            Context.RECEIVER_NOT_EXPORTED,
        )
        try {
            context.sendBroadcast(actionIntent(AndroidReminderPresenter.ACTION_SUCCESS, "recreated-test-only", true))
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            context.unregisterReceiver(receiver)
        }

        assertTrue(fixture.outcomes.resolved.isEmpty())
        assertEquals(0, fixture.scheduler.reschedules)
        assertEquals(1, fixture.vibration.stops)
        assertEquals(1, fixture.presenter.dismisses)
    }
    @Test
    fun alarmReceiver_ignoresNullAndBlankIdsThroughItsActualBroadcastPath() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixture = fixture(this)
        val receiver = AlarmReceiver({ fixture.coordinator }, CoroutineScope(Dispatchers.Unconfined))
        context.registerReceiver(receiver, IntentFilter("task6.alarm"), Context.RECEIVER_NOT_EXPORTED)
        try {
            context.sendBroadcast(Intent("task6.alarm").putExtra(AlarmContract.EXTRA_SCHEDULED_AT_EPOCH_MILLIS, now.toEpochMilli()))
            context.sendBroadcast(Intent("task6.alarm")
                .putExtra(AlarmContract.EXTRA_REMINDER_ID, "   ")
                .putExtra(AlarmContract.EXTRA_SCHEDULED_AT_EPOCH_MILLIS, now.toEpochMilli()))
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            context.unregisterReceiver(receiver)
        }

        assertTrue(fixture.outcomes.created.isEmpty())
        assertTrue(fixture.presenter.presentations.isEmpty())
    }

    private fun actionIntent(action: String, id: String, testOnly: Boolean) = Intent(action)
        .putExtra(NotificationActionContract.EXTRA_REMINDER_ID, id)
        .putExtra(NotificationActionContract.EXTRA_ACTION, action)
        .putExtra(NotificationActionContract.EXTRA_TEST_ONLY, testOnly)

    private fun fixture(
        scope: CoroutineScope,
        presenter: FakePresenter = FakePresenter(),
        yieldingScheduler: Boolean = false,
        selector: (Int?) -> Int = { 5 },
    ): Fixture {
        val outcomes = FakeOutcomes()
        val scheduler = FakeScheduler(yieldingScheduler)
        val vibration = FakeVibration()
        val coordinator = ReminderCoordinator(
            settingsRepository = FakeSettings(),
            outcomeRepository = outcomes,
            diagnosticRecorder = FakeDiagnostics(),
            scheduler = scheduler,
            presenter = presenter,
            vibration = vibration,
            clock = Clock.fixed(now, zone),
            zoneId = zone,
            messageSelector = selector,
            coroutineScope = scope,
            dispatcher = if (scope is kotlinx.coroutines.test.TestScope) StandardTestDispatcher(scope.testScheduler) else Dispatchers.Unconfined,
        )
        return Fixture(coordinator, outcomes, presenter, scheduler, vibration)
    }

    private data class Fixture(
        val coordinator: ReminderCoordinator,
        val outcomes: FakeOutcomes,
        val presenter: FakePresenter,
        val scheduler: FakeScheduler,
        val vibration: FakeVibration,
    )

    private class FakeSettings : SettingsRepository {
        override val settings = MutableStateFlow(ReminderSettings(
            enabled = true,
            window = TimeWindow(LocalTime.of(9, 0), LocalTime.of(22, 0)),
            lastMessageIndex = 3,
        ))
        override suspend fun update(settings: ReminderSettings) { this.settings.value = settings }
    }

    private class FakeOutcomes : OutcomeRepository {
        val pending = mutableSetOf<String>()
        val created = mutableListOf<ReminderEvent>()
        val resolved = mutableListOf<Triple<String, ReminderStatus, Resolution>>()
        override suspend fun createPending(event: ReminderEvent) = pending.add(event.id).also { if (it) created += event }
        override suspend fun discardPendingAfterDeliveryFailure(id: String) = pending.remove(id)
        override suspend fun resolve(id: String, status: ReminderStatus, resolution: Resolution) = pending.remove(id).also {
            if (it) resolved += Triple(id, status, resolution)
        }
        override fun observeToday(date: LocalDate): Flow<List<ReminderEvent>> = emptyFlow()
        override suspend fun dailyStatistics(date: LocalDate) = DailyStatistics(0, 0)
    }

    private class FakeDiagnostics : DiagnosticRecorder { override suspend fun record(type: DiagnosticType) = Unit }
    private class FakeScheduler(private val yieldFirst: Boolean = false) : ReminderScheduler {
        var reschedules = 0
        override suspend fun reschedule() { if (yieldFirst) yield(); reschedules++ }
        override suspend fun cancel() = Unit
    }
    private open class FakePresenter : ReminderPresenter {
        val presentations = mutableListOf<ReminderPresentation>()
        var dismisses = 0
        override suspend fun present(presentation: ReminderPresentation): Boolean { presentations += presentation; return true }
        override fun dismiss(reminderId: String) { dismisses++ }
    }
    private class GatedPresenter : FakePresenter() {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Boolean>()
        override suspend fun present(presentation: ReminderPresentation): Boolean {
            presentations += presentation
            entered.complete(Unit)
            return release.await()
        }
    }
    private class FakeVibration : VibrationGateway {
        val events = mutableListOf<String>()
        var stops = 0
        override fun start(reminderId: String, intensity: VibrationIntensity) { events += "start" }
        override fun preview(intensity: VibrationIntensity) = Unit
        override fun stop(reminderId: String) { stops++; events += "stop" }
    }
}
