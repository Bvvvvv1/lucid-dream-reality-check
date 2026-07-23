package com.dreamcheck.assistant.alarm

import com.dreamcheck.assistant.domain.ReminderMode
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.domain.TimeWindow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

sealed interface NextSchedule {
    data object Disabled : NextSchedule

    data class At(
        val instant: Instant,
        val alignmentAnchorAtEpochMillis: Long? = null,
    ) : NextSchedule
}

class ScheduleCalculator {
    @Suppress("UNUSED_PARAMETER")
    fun next(
        now: Instant,
        settings: ReminderSettings,
        zoneId: ZoneId,
        firstAfterEnable: Boolean = false,
    ): NextSchedule {
        if (!settings.enabled) return NextSchedule.Disabled
        return when (settings.reminderMode) {
            ReminderMode.CONTINUOUS -> continuous(now, settings, zoneId)
            ReminderMode.ALIGNED -> aligned(now, settings, zoneId)
        }
    }

    private fun continuous(
        now: Instant,
        settings: ReminderSettings,
        zoneId: ZoneId,
    ): NextSchedule.At {
        val localNow = now.atZone(zoneId)
        val occurrence = currentOccurrence(localNow, settings.window)
            ?: return NextSchedule.At(nextOccurrence(localNow, settings.window).start.toInstant())
        val candidate = now.plusSeconds(settings.intervalMinutes * 60L)
        return if (candidate < occurrence.endExclusive.toInstant()) {
            NextSchedule.At(candidate)
        } else {
            NextSchedule.At(nextOccurrenceAfter(occurrence).start.toInstant())
        }
    }

    private fun aligned(
        now: Instant,
        settings: ReminderSettings,
        zoneId: ZoneId,
    ): NextSchedule.At {
        val localNow = now.atZone(zoneId)
        val current = currentOccurrence(localNow, settings.window)
        val occurrence = current ?: nextOccurrence(localNow, settings.window)
        val first = alignedWithin(
            now = now,
            reference = if (current == null) occurrence.start else localNow,
            inclusive = current == null,
            occurrence = occurrence,
            settings = settings,
        )
        if (first != null) return first

        val next = nextOccurrenceAfter(occurrence)
        return alignedWithin(
            now = now,
            reference = next.start,
            inclusive = true,
            occurrence = next,
            settings = settings,
        ) ?: NextSchedule.At(
            instant = next.start.toInstant(),
            alignmentAnchorAtEpochMillis = next.start.toInstant().toEpochMilli()
                .takeIf { settings.intervalMinutes > 60 },
        )
    }

    private fun alignedWithin(
        now: Instant,
        reference: ZonedDateTime,
        inclusive: Boolean,
        occurrence: WindowOccurrence,
        settings: ReminderSettings,
    ): NextSchedule.At? {
        if (settings.intervalMinutes <= 60) {
            val candidate = nextClockSlot(reference, settings.intervalMinutes, inclusive).toInstant()
            return candidate.takeIf(occurrence::contains)?.let(NextSchedule::At)
        }

        val storedAnchor = settings.alignmentAnchorAtEpochMillis
            ?.let(Instant::ofEpochMilli)
            ?.takeIf(occurrence::contains)
            ?.takeIf { it.isExactLocalHour(occurrence.start.zone) }
        val anchor = storedAnchor
            ?: nextClockSlot(reference, intervalMinutes = 60, inclusive = inclusive).toInstant()
        if (!occurrence.contains(anchor)) return null

        val candidate = nextFromAnchor(now, anchor, settings.intervalMinutes)
        return candidate.takeIf(occurrence::contains)?.let {
            NextSchedule.At(it, anchor.toEpochMilli())
        }
    }

    private fun nextClockSlot(
        reference: ZonedDateTime,
        intervalMinutes: Int,
        inclusive: Boolean,
    ): ZonedDateTime {
        var candidate = reference.withSecond(0).withNano(0)
        val remainder = candidate.minute % intervalMinutes
        if (remainder != 0) candidate = candidate.plusMinutes((intervalMinutes - remainder).toLong())
        val eligible = if (inclusive) !candidate.isBefore(reference) else candidate.isAfter(reference)
        if (!eligible) candidate = candidate.plusMinutes(intervalMinutes.toLong())
        return candidate
    }

    private fun nextFromAnchor(
        now: Instant,
        anchor: Instant,
        intervalMinutes: Int,
    ): Instant {
        if (now < anchor) return anchor
        val intervalMillis = intervalMinutes * 60_000L
        val elapsedMillis = now.toEpochMilli() - anchor.toEpochMilli()
        val steps = elapsedMillis / intervalMillis + 1L
        return Instant.ofEpochMilli(anchor.toEpochMilli() + steps * intervalMillis)
    }

    private fun currentOccurrence(
        localNow: ZonedDateTime,
        window: TimeWindow,
    ): WindowOccurrence? {
        if (!window.contains(localNow)) return null
        val startDate = if (window.crossesMidnight && localNow.toLocalTime() < window.endExclusive) {
            localNow.toLocalDate().minusDays(1)
        } else {
            localNow.toLocalDate()
        }
        return occurrence(startDate, window, localNow.zone)
    }

    private fun nextOccurrence(
        localNow: ZonedDateTime,
        window: TimeWindow,
    ): WindowOccurrence {
        val startDate = when {
            window.crossesMidnight -> localNow.toLocalDate()
            localNow.toLocalTime() < window.start -> localNow.toLocalDate()
            else -> localNow.toLocalDate().plusDays(1)
        }
        return occurrence(startDate, window, localNow.zone)
    }

    private fun nextOccurrenceAfter(occurrence: WindowOccurrence): WindowOccurrence = WindowOccurrence(
        start = occurrence.start.plusDays(1),
        endExclusive = occurrence.endExclusive.plusDays(1),
    )

    private fun occurrence(
        startDate: LocalDate,
        window: TimeWindow,
        zoneId: ZoneId,
    ): WindowOccurrence {
        val endDate = if (window.crossesMidnight) startDate.plusDays(1) else startDate
        return WindowOccurrence(
            start = resolveBoundary(startDate, window.start, zoneId, preferLaterOffset = false),
            endExclusive = resolveBoundary(endDate, window.endExclusive, zoneId, preferLaterOffset = true),
        )
    }

    private fun resolveBoundary(
        date: LocalDate,
        time: java.time.LocalTime,
        zoneId: ZoneId,
        preferLaterOffset: Boolean,
    ): ZonedDateTime {
        val localDateTime = LocalDateTime.of(date, time)
        val validOffsets = zoneId.rules.getValidOffsets(localDateTime)
        val preferredOffset = if (preferLaterOffset) validOffsets.lastOrNull() else validOffsets.firstOrNull()
        return ZonedDateTime.ofLocal(localDateTime, zoneId, preferredOffset)
    }

    private fun Instant.isExactLocalHour(zoneId: ZoneId): Boolean = atZone(zoneId).let {
        it.minute == 0 && it.second == 0 && it.nano == 0
    }

    private fun TimeWindow.contains(now: ZonedDateTime): Boolean = if (crossesMidnight) {
        now.toLocalTime() >= start || now.toLocalTime() < endExclusive
    } else {
        now.toLocalTime() >= start && now.toLocalTime() < endExclusive
    }

    private data class WindowOccurrence(
        val start: ZonedDateTime,
        val endExclusive: ZonedDateTime,
    ) {
        fun contains(instant: Instant): Boolean =
            instant >= start.toInstant() && instant < endExclusive.toInstant()
    }
}
