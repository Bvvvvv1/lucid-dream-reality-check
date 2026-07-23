package com.dreamcheck.assistant.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StatisticsTest {
    @Test
    fun `daily statistics calculates success ignored total and rate`() {
        val statistics = DailyStatistics(success = 3, ignored = 2)

        assertEquals(3, statistics.success)
        assertEquals(2, statistics.ignored)
        assertEquals(5, statistics.total)
        assertEquals(0.6, statistics.successRate, 0.0)
    }

    @Test
    fun `daily statistics has zero rate when no reminders are resolved`() {
        assertEquals(0.0, DailyStatistics(success = 0, ignored = 0).successRate, 0.0)
    }
}
