package com.dreamcheck.assistant.alarm

import com.dreamcheck.assistant.domain.ReminderMode
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.domain.TimeWindow
import java.time.Instant
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ScheduleCalculatorTest {
    private val zoneId = ZoneId.of("Asia/Shanghai")
    private val calculator = ScheduleCalculator()

    @Test
    fun insideSameDayWindow_addsInterval() {
        val result = calculator.next(
            now = Instant.parse("2026-07-18T02:00:00Z"),
            settings = settings(window = sameDayWindow),
            zoneId = zoneId,
            firstAfterEnable = false,
        )

        assertEquals(NextSchedule.At(Instant.parse("2026-07-18T02:15:00Z")), result)
    }

    @Test
    fun beforeSameDayWindow_usesTodaysStart() {
        val result = calculator.next(
            now = Instant.parse("2026-07-18T00:30:00Z"),
            settings = settings(window = sameDayWindow),
            zoneId = zoneId,
            firstAfterEnable = false,
        )

        assertEquals(NextSchedule.At(Instant.parse("2026-07-18T01:00:00Z")), result)
    }

    @Test
    fun afterSameDayWindow_usesTomorrowsStart() {
        val result = calculator.next(
            now = Instant.parse("2026-07-18T15:00:00Z"),
            settings = settings(window = sameDayWindow),
            zoneId = zoneId,
            firstAfterEnable = false,
        )

        assertEquals(NextSchedule.At(Instant.parse("2026-07-19T01:00:00Z")), result)
    }

    @Test
    fun insideCrossMidnightEvening_addsInterval() {
        val result = calculator.next(
            now = Instant.parse("2026-07-18T15:00:00Z"),
            settings = settings(window = crossMidnightWindow),
            zoneId = zoneId,
            firstAfterEnable = false,
        )

        assertEquals(NextSchedule.At(Instant.parse("2026-07-18T15:15:00Z")), result)
    }

    @Test
    fun insideCrossMidnightMorning_addsInterval() {
        val result = calculator.next(
            now = Instant.parse("2026-07-17T21:00:00Z"),
            settings = settings(window = crossMidnightWindow),
            zoneId = zoneId,
            firstAfterEnable = false,
        )

        assertEquals(NextSchedule.At(Instant.parse("2026-07-17T21:15:00Z")), result)
    }

    @Test
    fun crossMidnightCandidatePastEnd_usesNextEveningStart() {
        val result = calculator.next(
            now = Instant.parse("2026-07-17T21:45:00Z"),
            settings = settings(window = crossMidnightWindow),
            zoneId = zoneId,
            firstAfterEnable = false,
        )

        assertEquals(NextSchedule.At(Instant.parse("2026-07-18T14:00:00Z")), result)
    }

    @Test
    fun sameStartAndEnd_isInvalid() {
        assertThrows(IllegalArgumentException::class.java) {
            TimeWindow(LocalTime.of(9, 0), LocalTime.of(9, 0))
        }
    }

    @Test
    fun intervalBelow1_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            settings(intervalMinutes = 0)
        }
    }

    @Test
    fun intervalAbove120_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            settings(intervalMinutes = 121)
        }
    }

    @Test
    fun intervalCanBeAnyWholeMinuteFrom1Through120() {
        assertEquals(1, settings(intervalMinutes = 1).intervalMinutes)
        assertEquals(17, settings(intervalMinutes = 17).intervalMinutes)
        assertEquals(120, settings(intervalMinutes = 120).intervalMinutes)
    }

    @Test
    fun oneMinuteIntervalSchedulesOneMinuteLater() {
        val result = calculator.next(
            now = Instant.parse("2026-07-18T02:00:00Z"),
            settings = settings(intervalMinutes = 1),
            zoneId = zoneId,
            firstAfterEnable = false,
        )

        assertEquals(NextSchedule.At(Instant.parse("2026-07-18T02:01:00Z")), result)
    }

    @Test
    fun disabled_returnsDisabled() {
        val result = calculator.next(
            now = Instant.parse("2026-07-18T02:00:00Z"),
            settings = settings(enabled = false),
            zoneId = zoneId,
            firstAfterEnable = false,
        )

        assertEquals(NextSchedule.Disabled, result)
    }

    @Test
    fun candidateEqualToEndBoundary_usesNextWindowStart() {
        val result = calculator.next(
            now = Instant.parse("2026-07-18T13:45:00Z"),
            settings = settings(window = sameDayWindow),
            zoneId = zoneId,
            firstAfterEnable = false,
        )

        assertEquals(NextSchedule.At(Instant.parse("2026-07-19T01:00:00Z")), result)
    }

    @Test
    fun firstEnableAndNormalTrigger_agreeInsideActiveWindow() {
        val now = Instant.parse("2026-07-18T02:00:00Z")
        val settings = settings(window = sameDayWindow)

        assertEquals(
            calculator.next(now, settings, zoneId, firstAfterEnable = false),
            calculator.next(now, settings, zoneId, firstAfterEnable = true),
        )
    }

    @Test
    fun alignedFifteenAt0340_schedules0345() {
        assertAlignedSchedule("2026-07-18T03:40:00+08:00", 15, "2026-07-18T03:45:00+08:00")
    }

    @Test
    fun alignedFifteenOnExactSlot_schedulesNextSlot() {
        assertAlignedSchedule("2026-07-18T03:45:00+08:00", 15, "2026-07-18T04:00:00+08:00")
    }

    @Test
    fun alignedOneWithSeconds_schedulesNextMinuteBoundary() {
        assertAlignedSchedule("2026-07-18T03:40:30+08:00", 1, "2026-07-18T03:41:00+08:00")
    }

    @Test
    fun alignedTwoTenAndSixty_useClockSlots() {
        assertAlignedSchedule("2026-07-18T03:41:00+08:00", 2, "2026-07-18T03:42:00+08:00")
        assertAlignedSchedule("2026-07-18T03:51:00+08:00", 10, "2026-07-18T04:00:00+08:00")
        assertAlignedSchedule(
            "2026-07-18T23:30:00+08:00",
            60,
            "2026-07-19T00:00:00+08:00",
            crossMidnightWindow,
        )
    }

    @Test
    fun alignedNinety_createsNoonAnchorThenUsesItsSequence() {
        val first = alignedResult("2026-07-18T11:30:00+08:00", 90)
        assertEquals(Instant.parse("2026-07-18T04:00:00Z"), first.instant)
        assertEquals(first.instant.toEpochMilli(), first.alignmentAnchorAtEpochMillis)

        val beforeAnchor = alignedResult(
            localNow = "2026-07-18T11:45:00+08:00",
            minutes = 90,
            anchor = first.alignmentAnchorAtEpochMillis,
        )
        assertEquals(first.instant, beforeAnchor.instant)

        val second = alignedResult(
            localNow = "2026-07-18T12:05:00+08:00",
            minutes = 90,
            anchor = first.alignmentAnchorAtEpochMillis,
        )
        assertEquals(Instant.parse("2026-07-18T05:30:00Z"), second.instant)
        assertEquals(first.alignmentAnchorAtEpochMillis, second.alignmentAnchorAtEpochMillis)
    }

    @Test
    fun alignedHundredAt0800_anchorsAt0900ThenSchedules1040() {
        val first = alignedResult("2026-07-18T08:00:00+08:00", 100)
        assertEquals(Instant.parse("2026-07-18T01:00:00Z"), first.instant)

        val second = alignedResult(
            localNow = "2026-07-18T09:05:00+08:00",
            minutes = 100,
            anchor = first.alignmentAnchorAtEpochMillis,
        )
        assertEquals(Instant.parse("2026-07-18T02:40:00Z"), second.instant)
    }

    @Test
    fun alignedFutureWindow_usesFirstEligibleClockSlot() {
        assertAlignedSchedule(
            "2026-07-18T08:30:00+08:00",
            15,
            "2026-07-18T09:15:00+08:00",
            TimeWindow(LocalTime.of(9, 7), LocalTime.of(22, 0)),
        )
    }

    @Test
    fun alignedCrossMidnight_respectsExclusiveEndAndRestartsNextEvening() {
        assertAlignedSchedule(
            "2026-07-18T05:50:00+08:00",
            15,
            "2026-07-18T22:00:00+08:00",
            crossMidnightWindow,
        )
    }

    @Test
    fun alignedNinetyWithoutRoom_reanchorsAtNextCrossMidnightWindowStart() {
        val result = alignedResult(
            "2026-07-18T05:30:00+08:00",
            90,
            window = crossMidnightWindow,
        )

        assertEquals(Instant.parse("2026-07-18T14:00:00Z"), result.instant)
        assertEquals(result.instant.toEpochMilli(), result.alignmentAnchorAtEpochMillis)
    }

    @Test
    fun corruptedLongIntervalAnchor_rebuildsAtNextWholeHour() {
        val result = alignedResult(
            localNow = "2026-07-18T12:20:00+08:00",
            minutes = 90,
            anchor = OffsetDateTime.parse("2026-07-18T12:17:00+08:00").toInstant().toEpochMilli(),
        )

        assertEquals(Instant.parse("2026-07-18T05:00:00Z"), result.instant)
        assertEquals(result.instant.toEpochMilli(), result.alignmentAnchorAtEpochMillis)
    }

    @Test
    fun continuousMode_staysInsideSecondOccurrenceOfDstOverlap() {
        val dstZone = ZoneId.of("America/New_York")
        val overlapWindow = TimeWindow(LocalTime.of(0, 30), LocalTime.of(1, 50))

        val result = calculator.next(
            now = OffsetDateTime.parse("2026-11-01T01:30:00-05:00").toInstant(),
            settings = settings(window = overlapWindow, intervalMinutes = 5),
            zoneId = dstZone,
        )

        assertEquals(
            NextSchedule.At(OffsetDateTime.parse("2026-11-01T01:35:00-05:00").toInstant()),
            result,
        )
    }

    @Test
    fun alignedMode_staysInsideSecondOccurrenceOfDstOverlap() {
        val result = alignedResult(
            localNow = "2026-11-01T01:31:00-05:00",
            minutes = 5,
            window = TimeWindow(LocalTime.of(0, 30), LocalTime.of(1, 50)),
            zone = ZoneId.of("America/New_York"),
        )

        assertEquals(OffsetDateTime.parse("2026-11-01T01:35:00-05:00").toInstant(), result.instant)
    }

    @Test
    fun bothModes_skipSpringForwardGapWithoutLeavingWindow() {
        val dstZone = ZoneId.of("America/New_York")
        val gapWindow = TimeWindow(LocalTime.of(1, 30), LocalTime.of(3, 30))
        val now = OffsetDateTime.parse("2026-03-08T01:50:00-05:00").toInstant()

        val continuous = calculator.next(
            now = now,
            settings = settings(window = gapWindow, intervalMinutes = 15),
            zoneId = dstZone,
        )
        val aligned = alignedResult(
            localNow = "2026-03-08T01:50:00-05:00",
            minutes = 15,
            window = gapWindow,
            zone = dstZone,
        )

        assertEquals(
            NextSchedule.At(OffsetDateTime.parse("2026-03-08T03:05:00-04:00").toInstant()),
            continuous,
        )
        assertEquals(OffsetDateTime.parse("2026-03-08T03:00:00-04:00").toInstant(), aligned.instant)
    }

    private fun assertAlignedSchedule(
        localNow: String,
        minutes: Int,
        expected: String,
        window: TimeWindow = wideWindow,
    ) {
        assertEquals(
            OffsetDateTime.parse(expected).toInstant(),
            alignedResult(localNow, minutes, window = window).instant,
        )
    }

    private fun alignedResult(
        localNow: String,
        minutes: Int,
        anchor: Long? = null,
        window: TimeWindow = wideWindow,
        zone: ZoneId = zoneId,
    ): NextSchedule.At = calculator.next(
        now = OffsetDateTime.parse(localNow).toInstant(),
        settings = ReminderSettings(
            enabled = true,
            window = window,
            reminderMode = ReminderMode.ALIGNED,
            intervalMinutes = minutes,
            alignmentAnchorAtEpochMillis = anchor,
        ),
        zoneId = zone,
    ) as NextSchedule.At

    private fun settings(
        enabled: Boolean = true,
        window: TimeWindow = sameDayWindow,
        intervalMinutes: Int = 15,
    ) = ReminderSettings(
        enabled = enabled,
        window = window,
        reminderMode = ReminderMode.CONTINUOUS,
        intervalMinutes = intervalMinutes,
    )

    private companion object {
        val sameDayWindow = TimeWindow(LocalTime.of(9, 0), LocalTime.of(22, 0))
        val crossMidnightWindow = TimeWindow(LocalTime.of(22, 0), LocalTime.of(6, 0))
        val wideWindow = TimeWindow(LocalTime.MIDNIGHT, LocalTime.of(23, 59))
    }
}
