package com.dreamcheck.assistant.ui

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.dreamcheck.assistant.permission.PermissionItem
import com.dreamcheck.assistant.permission.PermissionKind
import com.dreamcheck.assistant.permission.SettingsIntents

@Composable
fun PermissionScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onTestReminder: () -> Unit,
) {
    val context = LocalContext.current
    val notificationRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var showOriginGuide by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxWidth().testTag(MainScreenTags.PERMISSION_LIST),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onBack) { Text("返回") }
                Text("权限与诊断", style = MaterialTheme.typography.headlineSmall)
                Text("仅在你点击按钮后打开系统设置。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(state.permissionHealth.items.size) { index ->
            val item = state.permissionHealth.items[index]
            PermissionRow(item) {
                if (item.kind == PermissionKind.NOTIFICATIONS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else SettingsIntents.open(context, item.kind)
            }
        }
        item { DiagnosticsCard(state) }
        item {
            NotificationAndBandCard(
                reminderChannelImportance = state.permissionHealth.reminderChannelImportance,
                onChannelSettings = { SettingsIntents.openReminderChannel(context) },
            )
        }
        item {
            FilledTonalButton(
                onClick = onTestReminder,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = MainScreenTags.TEST_REMINDER },
            ) { Text("立即测试提醒") }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("OriginOS 人工检查", style = MaterialTheme.typography.titleMedium)
                    Text("请按照设备系统中的自启动、后台高耗电、锁屏通知、后台弹出和任务锁定逐项检查。")
                    OutlinedButton(onClick = { showOriginGuide = true }) { Text("查看 OriginOS 设置指南") }
                    OutlinedButton(onClick = { SettingsIntents.open(context, PermissionKind.ORIGIN_AUTOSTART) }) { Text("打开应用详情") }
                }
            }
        }
    }
    if (showOriginGuide) {
        AlertDialog(
            onDismissRequest = { showOriginGuide = false },
            confirmButton = {
                TextButton(onClick = { showOriginGuide = false }) { Text("关闭") }
            },
            title = { Text("OriginOS 设置指南") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp).testTag(MainScreenTags.ORIGIN_GUIDE_LIST)) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("请开启自启动，允许应用在重启后恢复提醒。")
                            Text("允许后台高耗电和后台运行，避免系统限制提醒。")
                            Text("允许通知、悬浮通知、锁屏通知和后台弹出，确保解锁与锁屏时都能看到提醒。")
                            Text("在最近任务中锁定本应用（如果系统提供该选项）。")
                            Text("不要强行停止应用；强行停止后必须再次打开应用。")
                            Text("完成设置后请解锁并锁屏测试一次提醒。")
                        }
                    }
                }
            },
        )
    }

}
@Composable
private fun PermissionRow(item: PermissionItem, onSettings: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.kind.title, style = MaterialTheme.typography.titleMedium)
            Text(item.kind.purpose)
            Text(if (item.isManual) "需要手动检查" else if (item.ready == true) "已就绪" else "需要处理")
            if (item.ready != true) OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) { Text("前往设置") }
        }
    }
}

@Composable
private fun NotificationAndBandCard(
    reminderChannelImportance: Int?,
    onChannelSettings: () -> Unit,
) {
    val channelStatus = when {
        reminderChannelImportance == null -> "提醒通道尚未创建"
        reminderChannelImportance == NotificationManager.IMPORTANCE_NONE -> "提醒通道已关闭"
        reminderChannelImportance < NotificationManager.IMPORTANCE_HIGH -> "提醒通道优先级不足"
        else -> "提醒通道已设为高优先级"
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("顶部悬浮与小米手环", style = MaterialTheme.typography.titleMedium)
            Text(channelStatus)
            Text("在 OriginOS 中打开：允许通知、悬浮通知、锁屏通知。")
            Text("在小米运动健康中打开：设备 → 应用通知 → 此刻真实吗。")
            Text("蓝牙、手环连接和小米运动健康内部勾选状态无法由本应用自动检测。")
            Text("完成设置后，请使用下方“立即测试提醒”检查手机顶部通知和手环震动。")
            OutlinedButton(
                onClick = onChannelSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("打开提醒通道设置")
            }
        }
    }
}

@Composable
private fun DiagnosticsCard(state: MainUiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("调度诊断", style = MaterialTheme.typography.titleMedium)
            Text("最近重排：${state.diagnostics.lastRescheduleTime ?: "暂无"}")
            Text("原因：${state.diagnostics.lastRescheduleReason ?: "暂无"}")
            Text("最近投递失败：${state.diagnostics.lastDeliveryFailure ?: "无"}")
            Text(when { state.nextReminder != null -> "下一次计划：${state.nextReminder}"; state.scheduleWarning != null -> "不可用：${state.scheduleWarning}"; else -> "尚未安排" })
        }
    }
}
