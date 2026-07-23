package com.dreamcheck.assistant.permission

import kotlinx.coroutines.flow.StateFlow

enum class PermissionKind(val title: String, val purpose: String) {
    NOTIFICATIONS("通知权限", "用于显示锁屏提醒通知"),
    EXACT_ALARM("精确闹钟", "用于按设定时间可靠安排下一次提醒"),
    FULL_SCREEN("全屏提醒", "用于锁屏时显示提醒卡片"),
    BATTERY_OPTIMIZATION("电池优化", "减少系统过早停止提醒服务的可能"),
    ORIGIN_AUTOSTART("自启动", "在 OriginOS 上允许应用自启动"),
    ORIGIN_BACKGROUND_POWER("后台高耗电", "允许后台高耗电或后台运行"),
    ORIGIN_LOCK_SCREEN_NOTIFICATION("锁屏通知", "允许在锁屏显示通知"),
    ORIGIN_BACKGROUND_POPUP("后台弹出", "允许后台弹出提醒界面"),
    ORIGIN_TASK_LOCK("任务锁定", "在最近任务中锁定应用（如系统提供）"),
}

data class PermissionItem(
    val kind: PermissionKind,
    val ready: Boolean?,
) {
    val isManual: Boolean get() = ready == null
}

data class PermissionHealthState(
    val items: List<PermissionItem> = PermissionKind.entries.map { kind ->
        PermissionItem(kind, ready = if (kind.name.startsWith("ORIGIN_")) null else true)
    },
    val reminderChannelImportance: Int? = null,
) {
    val exactAlarmReady: Boolean get() = items.first { it.kind == PermissionKind.EXACT_ALARM }.ready == true
    val missingItems: List<PermissionItem> get() = items.filter { it.ready == false }
    val isReady: Boolean get() = missingItems.isEmpty()
    val criticalSchedulingReady: Boolean get() = items
        .filter {
            it.kind in setOf(
                PermissionKind.NOTIFICATIONS,
                PermissionKind.EXACT_ALARM,
            )
        }
        .all { it.ready == true }
}

interface PermissionHealth {
    val health: StateFlow<PermissionHealthState>
    fun refresh()
}
