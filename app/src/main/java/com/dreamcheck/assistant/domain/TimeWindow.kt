package com.dreamcheck.assistant.domain

import java.time.LocalTime

data class TimeWindow(
    val start: LocalTime,
    val endExclusive: LocalTime,
) {
    init {
        require(start != endExclusive) { "寮€濮嬫椂闂翠笌缁撴潫鏃堕棿涓嶈兘鐩稿悓" }
    }

    val crossesMidnight: Boolean = start > endExclusive
}
