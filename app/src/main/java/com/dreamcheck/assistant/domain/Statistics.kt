package com.dreamcheck.assistant.domain

data class DailyStatistics(
    val success: Int,
    val ignored: Int,
) {
    val total: Int = success + ignored
    val successRate: Double = if (total == 0) 0.0 else success.toDouble() / total
}
