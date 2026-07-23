package com.dreamcheck.assistant.domain

import java.time.LocalTime

data class ReminderSettings(
    val enabled: Boolean = false,
    val window: TimeWindow = TimeWindow(LocalTime.of(9, 0), LocalTime.of(22, 0)),
    val reminderMode: ReminderMode = ReminderMode.ALIGNED,
    val intervalMinutes: Int = 15,
    val alignmentAnchorAtEpochMillis: Long? = null,
    val lastMessageIndex: Int? = null,
    val nextScheduledAtEpochMillis: Long? = null,
    val vibrationIntensity: VibrationIntensity = VibrationIntensity.MEDIUM,
) {
    init {
        require(intervalMinutes in 1..120) {
            "提醒间隔必须是 1 至 120 分钟之间的整数"
        }
        require(reminderMode.supports(intervalMinutes)) {
            "当前提醒模式不支持 $intervalMinutes 分钟"
        }
        require(alignmentAnchorAtEpochMillis == null || alignmentAnchorAtEpochMillis >= 0L) {
            "整点锚点不能为负数"
        }
    }
}
