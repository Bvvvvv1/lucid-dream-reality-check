package com.dreamcheck.assistant.ui.calendar

import java.time.LocalDate
import java.time.YearMonth

enum class ActivityLevel {
    NONE,
    LIGHT,
    MEDIUM,
    DEEP,
    DARKEST,
    ;

    companion object {
        fun fromSuccessCount(count: Int): ActivityLevel = when (count) {
            in Int.MIN_VALUE..0 -> NONE
            in 1..2 -> LIGHT
            in 3..5 -> MEDIUM
            in 6..8 -> DEEP
            else -> DARKEST
        }
    }
}

data class CalendarDayCell(
    val date: LocalDate,
    val inCurrentMonth: Boolean,
    val isToday: Boolean,
    val successCount: Int,
    val activityLevel: ActivityLevel,
)

fun buildMonthCells(
    month: YearMonth,
    successCounts: Map<LocalDate, Int>,
    today: LocalDate,
): List<CalendarDayCell> {
    val firstOfMonth = month.atDay(1)
    val leadingDays = firstOfMonth.dayOfWeek.value - 1
    val gridStart = firstOfMonth.minusDays(leadingDays.toLong())
    val occupiedCells = leadingDays + month.lengthOfMonth()
    val totalCells = ((occupiedCells + 6) / 7) * 7

    return List(totalCells) { offset ->
        val date = gridStart.plusDays(offset.toLong())
        val successCount = successCounts[date]?.coerceAtLeast(0) ?: 0
        CalendarDayCell(
            date = date,
            inCurrentMonth = YearMonth.from(date) == month,
            isToday = date == today,
            successCount = successCount,
            activityLevel = ActivityLevel.fromSuccessCount(successCount),
        )
    }
}
