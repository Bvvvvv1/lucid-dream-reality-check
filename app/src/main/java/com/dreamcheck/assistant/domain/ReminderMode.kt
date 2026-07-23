package com.dreamcheck.assistant.domain

enum class ReminderMode {
    ALIGNED,
    CONTINUOUS;

    val intervalChoices: List<Int>
        get() = when (this) {
            ALIGNED -> ALIGNED_INTERVAL_CHOICES
            CONTINUOUS -> CONTINUOUS_INTERVAL_CHOICES
        }

    fun supports(minutes: Int): Boolean = minutes in intervalChoices

    fun normalize(minutes: Int): Int {
        val safeMinutes = minutes.coerceIn(1, 120)
        return intervalChoices.minWith(
            compareBy<Int>({ kotlin.math.abs(it - safeMinutes) }, { it }),
        )
    }

    private companion object {
        val ALIGNED_INTERVAL_CHOICES =
            listOf(1, 2, 3, 4, 5, 6, 10, 12, 15, 20, 30, 60, 70, 80, 90, 100, 110, 120)
        val CONTINUOUS_INTERVAL_CHOICES = (1..120).toList()
    }
}
