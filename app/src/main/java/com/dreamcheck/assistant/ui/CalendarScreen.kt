package com.dreamcheck.assistant.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dreamcheck.assistant.domain.DailyStatistics
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderStatus
import com.dreamcheck.assistant.ui.calendar.ActivityLevel
import com.dreamcheck.assistant.ui.calendar.CalendarDayCell
import com.dreamcheck.assistant.ui.calendar.buildMonthCells
import com.dreamcheck.assistant.ui.components.bouncyClickable
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun CalendarScreen(
    state: MainUiState,
    onMonthChanged: (YearMonth) -> Unit,
) {
    var selectedDateText by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedDate = selectedDateText?.let(LocalDate::parse)

    AnimatedContent(
        targetState = selectedDate,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally { width -> width / 3 } + fadeIn())
                    .togetherWith(slideOutHorizontally { width -> -width / 4 } + fadeOut())
            } else {
                (slideInHorizontally { width -> -width / 3 } + fadeIn())
                    .togetherWith(slideOutHorizontally { width -> width / 4 } + fadeOut())
            }
        },
        label = "calendar-detail-transition",
    ) { date ->
        if (date == null) {
            MonthCalendar(
                state = state,
                onMonthChanged = onMonthChanged,
                onDateClick = { selectedDateText = it.toString() },
            )
        } else {
            DayDetails(
                date = date,
                events = state.calendarEvents.filter { it.localDate == date },
                onBack = { selectedDateText = null },
            )
        }
    }
}

@Composable
private fun MonthCalendar(
    state: MainUiState,
    onMonthChanged: (YearMonth) -> Unit,
    onDateClick: (LocalDate) -> Unit,
) {
    val successCounts = remember(state.calendarEvents) {
        state.calendarEvents
            .asSequence()
            .filter { it.status == ReminderStatus.SUCCESS }
            .groupingBy(ReminderEvent::localDate)
            .eachCount()
    }
    val today = state.date ?: LocalDate.now()
    val cells = remember(state.calendarMonth, successCounts, today) {
        buildMonthCells(state.calendarMonth, successCounts, today)
    }
    val statistics = remember(state.calendarEvents) {
        DailyStatistics(
            success = state.calendarEvents.count { it.status == ReminderStatus.SUCCESS },
            ignored = state.calendarEvents.count { it.status == ReminderStatus.IGNORED },
        )
    }
    val activeDays = successCounts.values.count { it > 0 }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(MainScreenTags.CALENDAR_LIST),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            PageTitle(
                eyebrow = "CHECK-IN CALENDAR",
                title = "日历",
                subtitle = "圆圈越深，代表那一天完成的有效验梦越多",
            )
        }
        item {
            CalendarCard(
                month = state.calendarMonth,
                activeDays = activeDays,
                cells = cells,
                onPreviousMonth = { onMonthChanged(state.calendarMonth.minusMonths(1)) },
                onNextMonth = { onMonthChanged(state.calendarMonth.plusMonths(1)) },
                onDateClick = onDateClick,
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CalendarMetric(
                    value = statistics.success.toString(),
                    label = "本月成功",
                    modifier = Modifier.weight(1f),
                )
                CalendarMetric(
                    value = statistics.ignored.toString(),
                    label = "本月忽略",
                    modifier = Modifier.weight(1f),
                )
                CalendarMetric(
                    value = (statistics.successRate * 100).toInt().toString() + "%",
                    label = "成功率",
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Text(
                    text = "点击任意日期，可以查看当天次数、成功率和详细记录。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun CalendarCard(
    month: YearMonth,
    activeDays: Int,
    cells: List<CalendarDayCell>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDateClick: (LocalDate) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = month.year.toString() + " 年 " + month.monthValue + " 月",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "本月已有 " + activeDays + " 天完成验梦",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row {
                    IconButton(onClick = onPreviousMonth) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上一个月")
                    }
                    IconButton(onClick = onNextMonth) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下一个月")
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { weekday ->
                    Text(
                        text = weekday,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            cells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { cell ->
                        CalendarDay(
                            cell = cell,
                            onClick = { onDateClick(cell.date) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            HeatLegend()
        }
    }
}

@Composable
private fun CalendarDay(
    cell: CalendarDayCell,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val fill = activityColor(cell.activityLevel)
    val description = cell.date.year.toString() + "年" +
        cell.date.monthValue + "月" + cell.date.dayOfMonth + "日，成功" +
        cell.successCount + "次"
    Box(
        modifier = modifier
            .padding(vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(fill)
                .then(
                    if (cell.isToday) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    } else {
                        Modifier
                    },
                )
                .semantics { contentDescription = description }
                .bouncyClickable(enabled = cell.inCurrentMonth, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = cell.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    !cell.inCurrentMonth -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                    cell.activityLevel == ActivityLevel.DARKEST ->
                        MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSurface
                },
                fontWeight = if (cell.isToday) FontWeight.ExtraBold else FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun activityColor(level: ActivityLevel): Color = when (level) {
    ActivityLevel.NONE -> Color.Transparent
    ActivityLevel.LIGHT -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    ActivityLevel.MEDIUM -> MaterialTheme.colorScheme.primaryContainer
    ActivityLevel.DEEP -> MaterialTheme.colorScheme.primary.copy(alpha = 0.62f)
    ActivityLevel.DARKEST -> MaterialTheme.colorScheme.primary
}

@Composable
private fun HeatLegend() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "有效验梦次数",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("少", style = MaterialTheme.typography.labelSmall)
            listOf(
                ActivityLevel.LIGHT,
                ActivityLevel.MEDIUM,
                ActivityLevel.DEEP,
                ActivityLevel.DARKEST,
            ).forEach { level ->
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(activityColor(level)),
                )
            }
            Text("多", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun CalendarMetric(
    value: String,
    label: String,
    modifier: Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DayDetails(
    date: LocalDate,
    events: List<ReminderEvent>,
    onBack: () -> Unit,
) {
    val statistics = remember(events) {
        DailyStatistics(
            success = events.count { it.status == ReminderStatus.SUCCESS },
            ignored = events.count { it.status == ReminderStatus.IGNORED },
        )
    }
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.SIMPLIFIED_CHINESE)

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(MainScreenTags.CALENDAR_LIST),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回月历")
                }
                Column {
                    Text(
                        text = date.year.toString() + " 年 " + date.monthValue + " 月",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = date.dayOfMonth.toString() + " 日 · " + weekday,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
        item {
            RateCard(
                title = "当日有效验梦率",
                statistics = statistics,
                contentDescriptionPrefix = "当日有效验梦率",
            )
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "当天记录",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (events.isEmpty()) {
                        Text(
                            text = "这一天没有提醒记录",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        events.sortedByDescending { it.scheduledAt }.forEach { event ->
                            HistoryRow(event)
                        }
                    }
                }
            }
        }
    }
}
