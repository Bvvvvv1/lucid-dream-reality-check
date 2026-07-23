package com.dreamcheck.assistant.ui.calendar

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarModelsTest {
    @Test
    fun `activity level boundaries are stable`() {
        assertEquals(
            listOf(
                ActivityLevel.NONE,
                ActivityLevel.LIGHT,
                ActivityLevel.LIGHT,
                ActivityLevel.MEDIUM,
                ActivityLevel.MEDIUM,
                ActivityLevel.DEEP,
                ActivityLevel.DEEP,
                ActivityLevel.DARKEST,
            ),
            listOf(0, 1, 2, 3, 5, 6, 8, 9).map(ActivityLevel::fromSuccessCount),
        )
    }

    @Test
    fun `negative activity count is treated as no activity`() {
        assertEquals(ActivityLevel.NONE, ActivityLevel.fromSuccessCount(-1))
    }

    @Test
    fun `july 2026 grid starts monday june 29 and ends sunday august 2`() {
        val cells = buildMonthCells(
            month = YearMonth.of(2026, 7),
            successCounts = mapOf(LocalDate.of(2026, 7, 20) to 8),
            today = LocalDate.of(2026, 7, 20),
        )

        assertEquals(35, cells.size)
        assertEquals(LocalDate.of(2026, 6, 29), cells.first().date)
        assertEquals(LocalDate.of(2026, 8, 2), cells.last().date)
        val july20 = cells.single { it.date == LocalDate.of(2026, 7, 20) }
        assertTrue(july20.inCurrentMonth)
        assertTrue(july20.isToday)
        assertEquals(ActivityLevel.DEEP, july20.activityLevel)
        assertFalse(cells.first().inCurrentMonth)
    }

    @Test
    fun `month that needs six rows finishes on sunday`() {
        val cells = buildMonthCells(
            month = YearMonth.of(2026, 8),
            successCounts = emptyMap(),
            today = LocalDate.of(2026, 7, 20),
        )

        assertEquals(42, cells.size)
        assertEquals(LocalDate.of(2026, 7, 27), cells.first().date)
        assertEquals(LocalDate.of(2026, 9, 6), cells.last().date)
    }
}
