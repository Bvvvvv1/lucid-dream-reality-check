package com.dreamcheck.assistant.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dreamcheck.assistant.data.db.AppDatabase
import com.dreamcheck.assistant.data.db.DiagnosticEventEntity
import com.dreamcheck.assistant.domain.DiagnosticType
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.domain.Resolution
import com.dreamcheck.assistant.reminder.RoomOutcomeRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OutcomeRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: RoomOutcomeRepository
    private val date = LocalDate.of(2026, 7, 18)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomOutcomeRepository(
            database = database,
            clock = Clock.fixed(Instant.parse("2026-07-18T02:03:04Z"), ZoneOffset.UTC),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `create pending inserts one event and rejects duplicate id`() = runTest {
        val event = pending("one")

        assertTrue(repository.createPending(event))
        assertFalse(repository.createPending(event))

        assertEquals(listOf(event), repository.observeToday(date).first())
    }

    @Test
    fun `daily statistics counts only resolved reminder outcomes`() = runTest {
        val pending = pending("pending")
        val success = pending("success")
        val ignored = pending("ignored")
        repository.createPending(pending)
        repository.createPending(success)
        repository.createPending(ignored)
        repository.resolve(success.id, ReminderStatus.SUCCESS, Resolution.BUTTON)
        repository.resolve(ignored.id, ReminderStatus.IGNORED, Resolution.TIMEOUT)
        database.diagnosticEventDao().insert(
            DiagnosticEventEntity(
                id = "delivery-failure",
                type = DiagnosticType.DELIVERY_FAILED,
                occurredAt = Instant.parse("2026-07-18T02:00:00Z"),
            ),
        )

        val statistics = repository.dailyStatistics(date)

        assertEquals(1, statistics.success)
        assertEquals(1, statistics.ignored)
        assertEquals(2, statistics.total)
        assertEquals(0.5, statistics.successRate, 0.0)
    }

    @Test
    fun `range query includes start and excludes end while preserving schedule order`() = runTest {
        val june = pending("june").copy(
            localDate = LocalDate.of(2026, 6, 30),
            scheduledAt = Instant.parse("2026-06-30T02:00:00Z"),
        )
        val julyLate = pending("july-late").copy(
            localDate = LocalDate.of(2026, 7, 20),
            scheduledAt = Instant.parse("2026-07-20T03:00:00Z"),
        )
        val julyEarly = pending("july-early").copy(
            localDate = LocalDate.of(2026, 7, 1),
            scheduledAt = Instant.parse("2026-07-01T01:00:00Z"),
        )
        val august = pending("august").copy(
            localDate = LocalDate.of(2026, 8, 1),
            scheduledAt = Instant.parse("2026-08-01T02:00:00Z"),
        )
        listOf(june, julyLate, julyEarly, august).forEach {
            assertTrue(repository.createPending(it))
        }

        val july = repository.observeRange(
            startInclusive = LocalDate.of(2026, 7, 1),
            endExclusive = LocalDate.of(2026, 8, 1),
        ).first()

        assertEquals(listOf("july-early", "july-late"), july.map(ReminderEvent::id))
    }

    @Test
    fun `create pending rejects a non-pending event or one with a resolution`() = runTest {
        val nonPending = pending("non-pending").copy(status = ReminderStatus.SUCCESS)
        val resolved = pending("resolved").copy(resolution = Resolution.BUTTON)

        assertFalse(repository.createPending(nonPending))
        assertFalse(repository.createPending(resolved))

        assertNull(database.reminderEventDao().eventById(nonPending.id))
        assertNull(database.reminderEventDao().eventById(resolved.id))
    }

    @Test
    fun `resolve rejects pending and invalid status resolution pairs without mutation`() = runTest {
        val event = pending("one")
        repository.createPending(event)

        listOf(
            ReminderStatus.PENDING to Resolution.BUTTON,
            ReminderStatus.SUCCESS to Resolution.TIMEOUT,
            ReminderStatus.IGNORED to Resolution.SWIPE,
        ).forEach { (status, resolution) ->
            assertFalse(repository.resolve(event.id, status, resolution))
        }

        assertEquals(event, repository.observeToday(date).first().single())
    }

    @Test
    fun `button resolves pending event as success`() = runTest {
        assertTransition(Resolution.BUTTON, ReminderStatus.SUCCESS)
    }

    @Test
    fun `swipe resolves pending event as success`() = runTest {
        assertTransition(Resolution.SWIPE, ReminderStatus.SUCCESS)
    }

    @Test
    fun `timeout resolves pending event as ignored`() = runTest {
        assertTransition(Resolution.TIMEOUT, ReminderStatus.IGNORED)
    }

    @Test
    fun `pause resolves pending event as ignored`() = runTest {
        assertTransition(Resolution.PAUSED, ReminderStatus.IGNORED)
    }

    @Test
    fun `second transition loses and preserves first result`() = runTest {
        val event = pending("one")
        repository.createPending(event)

        assertTrue(repository.resolve(event.id, ReminderStatus.SUCCESS, Resolution.BUTTON))
        assertFalse(repository.resolve(event.id, ReminderStatus.IGNORED, Resolution.TIMEOUT))

        val resolved = repository.observeToday(date).first().single()
        assertEquals(ReminderStatus.SUCCESS, resolved.status)
        assertEquals(Resolution.BUTTON, resolved.resolution)
    }

    @Test
    fun `concurrent success and timeout on separate threads have exactly one winner`() {
        val event = pending("one")
        runBlocking { repository.createPending(event) }
        val executor = Executors.newFixedThreadPool(2)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)

        try {
            val results = listOf(
                executor.submit<Boolean> {
                    ready.countDown()
                    check(start.await(5, TimeUnit.SECONDS))
                    runBlocking {
                        repository.resolve(event.id, ReminderStatus.SUCCESS, Resolution.BUTTON)
                    }
                },
                executor.submit<Boolean> {
                    ready.countDown()
                    check(start.await(5, TimeUnit.SECONDS))
                    runBlocking {
                        repository.resolve(event.id, ReminderStatus.IGNORED, Resolution.TIMEOUT)
                    }
                },
            ).also {
                assertTrue(ready.await(5, TimeUnit.SECONDS))
                start.countDown()
            }.map { it.get(10, TimeUnit.SECONDS) }

            assertEquals(1, results.count { it })
            val resolved = runBlocking { repository.observeToday(date).first().single() }
            assertTrue(resolved.status in setOf(ReminderStatus.SUCCESS, ReminderStatus.IGNORED))
            assertTrue(resolved.resolution in setOf(Resolution.BUTTON, Resolution.TIMEOUT))
        } finally {
            executor.shutdownNow()
            executor.awaitTermination(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun `recovery atomically resolves expired pending reminder as ignored timeout`() = runTest {
        val event = pending("expired").copy(
            triggeredAt = Instant.parse("2026-07-18T02:00:00Z"),
        )
        repository.createPending(event)

        assertEquals(1, repository.recoverExpiredPending())
        assertEquals(0, repository.recoverExpiredPending())

        val recovered = repository.observeToday(date).first().single()
        assertEquals(ReminderStatus.IGNORED, recovered.status)
        assertEquals(Resolution.TIMEOUT, recovered.resolution)
        assertEquals(Instant.parse("2026-07-18T02:03:04Z"), recovered.resolvedAt)
    }

    @Test
    fun `recovery and late success race leave exactly one terminal outcome`() {
        val event = pending("recovery-race").copy(
            triggeredAt = Instant.parse("2026-07-18T02:00:00Z"),
        )
        runBlocking { repository.createPending(event) }
        val executor = Executors.newFixedThreadPool(2)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)

        try {
            val winners = listOf(
                executor.submit<Boolean> {
                    ready.countDown()
                    check(start.await(5, TimeUnit.SECONDS))
                    runBlocking { repository.recoverExpiredPending() == 1 }
                },
                executor.submit<Boolean> {
                    ready.countDown()
                    check(start.await(5, TimeUnit.SECONDS))
                    runBlocking {
                        repository.resolve(event.id, ReminderStatus.SUCCESS, Resolution.BUTTON)
                    }
                },
            ).also {
                assertTrue(ready.await(5, TimeUnit.SECONDS))
                start.countDown()
            }.map { it.get(10, TimeUnit.SECONDS) }

            assertEquals(1, winners.count { it })
            val resolved = runBlocking { repository.observeToday(date).first().single() }
            assertTrue(resolved.status in setOf(ReminderStatus.SUCCESS, ReminderStatus.IGNORED))
            assertTrue(resolved.resolution in setOf(Resolution.BUTTON, Resolution.TIMEOUT))
        } finally {
            executor.shutdownNow()
            executor.awaitTermination(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun `delivery failure is diagnostic only and excluded from daily totals`() = runTest {
        database.diagnosticEventDao().insert(
            DiagnosticEventEntity(
                id = "failure",
                type = DiagnosticType.DELIVERY_FAILED,
                occurredAt = Instant.parse("2026-07-18T02:00:00Z"),
            ),
        )

        assertEquals(1, database.diagnosticEventDao().all().size)
        assertEquals(DiagnosticType.DELIVERY_FAILED, database.diagnosticEventDao().all().single().type)
        assertEquals(0, repository.observeToday(date).first().size)
    }

    @Test
    fun `delivery failure discard deletes only a pending event`() = runTest {
        val event = pending("one")
        repository.createPending(event)

        assertTrue(repository.discardPendingAfterDeliveryFailure(event.id))
        assertFalse(repository.discardPendingAfterDeliveryFailure(event.id))
        assertNull(database.reminderEventDao().eventById(event.id))
    }

    private suspend fun assertTransition(resolution: Resolution, status: ReminderStatus) {
        val event = pending(resolution.name)
        repository.createPending(event)

        assertTrue(repository.resolve(event.id, status, resolution))

        val resolved = repository.observeToday(date).first().single()
        assertEquals(status, resolved.status)
        assertEquals(resolution, resolved.resolution)
        assertEquals(Instant.parse("2026-07-18T02:03:04Z"), resolved.resolvedAt)
    }

    private fun pending(id: String) = ReminderEvent(
        id = id,
        scheduledAt = Instant.parse("2026-07-18T02:00:00Z"),
        triggeredAt = Instant.parse("2026-07-18T02:00:01Z"),
        resolvedAt = null,
        localDate = date,
        messageIndex = 4,
        status = ReminderStatus.PENDING,
        resolution = null,
    )
}
