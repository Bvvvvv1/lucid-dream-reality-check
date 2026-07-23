package com.dreamcheck.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dreamcheck.assistant.domain.ReminderMode
import com.dreamcheck.assistant.domain.VibrationIntensity
import com.dreamcheck.assistant.ui.components.WheelTimePicker
import com.dreamcheck.assistant.ui.components.bouncyClickable
import java.time.LocalTime
import kotlin.math.roundToInt

@Composable
fun AdjustScreen(
    state: MainUiState,
    onStartTimeChanged: (LocalTime) -> Unit,
    onEndTimeChanged: (LocalTime) -> Unit,
    onReminderModeChanged: (ReminderMode) -> Unit,
    onIntervalChanged: (Int) -> Unit,
    onVibrationIntensityChanged: (VibrationIntensity) -> Unit,
) {
    var intervalDraft by remember(state.settings.reminderMode, state.settings.intervalMinutes) {
        mutableIntStateOf(state.settings.intervalMinutes)
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(MainScreenTags.ADJUST_LIST),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            PageTitle(
                eyebrow = "REMINDER PLAN",
                title = "提醒计划",
                subtitle = "上下滑动时间，轻松安排每天的验梦节奏",
            )
        }
        item {
            WheelTimePicker(
                label = "开始时间",
                value = state.startTime,
                onValueSettled = onStartTimeChanged,
                modifier = Modifier
                    .testTag(MainScreenTags.START_TIME)
                    .semantics { contentDescription = MainScreenTags.START_TIME },
            )
        }
        item {
            WheelTimePicker(
                label = "结束时间",
                value = state.endTime,
                onValueSettled = onEndTimeChanged,
                modifier = Modifier
                    .testTag(MainScreenTags.END_TIME)
                    .semantics { contentDescription = MainScreenTags.END_TIME },
            )
        }
        state.validationError?.let { error ->
            item {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item {
            IntervalCard(
                reminderMode = state.settings.reminderMode,
                intervalDraft = intervalDraft,
                onReminderModeChanged = onReminderModeChanged,
                onDraftChanged = { intervalDraft = it },
                onValueCommitted = onIntervalChanged,
            )
        }
        item {
            VibrationCard(
                selected = state.settings.vibrationIntensity,
                onSelected = onVibrationIntensityChanged,
            )
        }
        item {
            Text(
                text = "选择震动档位后会立即播放两次预览；正式提醒仍保持无声音。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun IntervalCard(
    reminderMode: ReminderMode,
    intervalDraft: Int,
    onReminderModeChanged: (ReminderMode) -> Unit,
    onDraftChanged: (Int) -> Unit,
    onValueCommitted: (Int) -> Unit,
) {
    val intervalChoices = reminderMode.intervalChoices
    val selectedIndex = intervalChoices.indexOf(intervalDraft).coerceAtLeast(0)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "提醒间隔",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = intervalDraft.toString() + " 分钟",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
            ReminderModeSelector(
                selectedMode = reminderMode,
                onSelected = onReminderModeChanged,
            )
            Text(
                text = when (reminderMode) {
                    ReminderMode.ALIGNED -> "按钟表刻度提醒，只提供整齐的固定档位"
                    ReminderMode.CONTINUOUS -> "从当前时刻开始，按间隔连续倒计时"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = selectedIndex.toFloat(),
                onValueChange = { rawIndex ->
                    val index = rawIndex.roundToInt().coerceIn(intervalChoices.indices)
                    onDraftChanged(intervalChoices[index])
                },
                onValueChangeFinished = { onValueCommitted(intervalDraft) },
                valueRange = 0f..intervalChoices.lastIndex.toFloat(),
                steps = (intervalChoices.size - 2).coerceAtLeast(0),
                modifier = Modifier.semantics {
                    contentDescription = MainScreenTags.INTERVAL_SLIDER
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(intervalChoices.first().toString() + " 分钟", style = MaterialTheme.typography.labelMedium)
                Text(intervalChoices.last().toString() + " 分钟", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ReminderModeSelector(
    selectedMode: ReminderMode,
    onSelected: (ReminderMode) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReminderMode.entries.forEach { mode ->
            val isSelected = mode == selectedMode
            val label = when (mode) {
                ReminderMode.ALIGNED -> "整点模式"
                ReminderMode.CONTINUOUS -> "连续模式"
            }
            val tag = when (mode) {
                ReminderMode.ALIGNED -> MainScreenTags.MODE_ALIGNED
                ReminderMode.CONTINUOUS -> MainScreenTags.MODE_CONTINUOUS
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = tag
                        role = Role.RadioButton
                        selected = isSelected
                    }
                    .bouncyClickable {
                        if (!isSelected) onSelected(mode)
                    },
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (isSelected) "$label ✓" else label,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun VibrationCard(
    selected: VibrationIntensity,
    onSelected: (VibrationIntensity) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "震动强度",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "按下档位会立即震动两次供你判断",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VibrationIntensity.entries.forEach { intensity ->
                    val label = when (intensity) {
                        VibrationIntensity.LIGHT -> "轻柔"
                        VibrationIntensity.MEDIUM -> "中等"
                        VibrationIntensity.STRONG -> "加强"
                    }
                    val tag = when (intensity) {
                        VibrationIntensity.LIGHT -> MainScreenTags.VIBRATION_LIGHT
                        VibrationIntensity.MEDIUM -> MainScreenTags.VIBRATION_MEDIUM
                        VibrationIntensity.STRONG -> MainScreenTags.VIBRATION_STRONG
                    }
                    val isSelected = intensity == selected
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .semantics { contentDescription = tag }
                            .bouncyClickable { onSelected(intensity) },
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (isSelected) label + " ✓" else label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PageTitle(
    eyebrow: String,
    title: String,
    subtitle: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
