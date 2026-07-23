package com.dreamcheck.assistant.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dreamcheck.assistant.domain.DailyStatistics
import com.dreamcheck.assistant.domain.ReminderEvent
import com.dreamcheck.assistant.domain.ReminderStatus

@Composable
fun StatisticsScreen(state: MainUiState) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(MainScreenTags.STATISTICS_LIST),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            PageTitle(
                eyebrow = "TODAY INSIGHT",
                title = "今日统计",
                subtitle = "认真完成的每一次验梦，都会在这里留下痕迹",
            )
        }
        item {
            RateCard(
                title = "今日有效验梦率",
                statistics = state.statistics,
                contentDescriptionPrefix = "今日有效验梦率",
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatisticMetric(
                    value = state.statistics.success.toString(),
                    label = "成功",
                    modifier = Modifier.weight(1f),
                )
                StatisticMetric(
                    value = state.statistics.ignored.toString(),
                    label = "忽略",
                    modifier = Modifier.weight(1f),
                )
                StatisticMetric(
                    value = state.statistics.total.toString(),
                    label = "总提醒",
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item { FullEventHistory(state.todayEvents) }
    }
}

@Composable
internal fun RateCard(
    title: String,
    statistics: DailyStatistics,
    contentDescriptionPrefix: String,
) {
    val percent = (statistics.successRate * 100).toInt()
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RateRing(
                rate = statistics.successRate.toFloat(),
                percent = percent,
                contentDescription = contentDescriptionPrefix + " " + percent + "%",
            )
            Text(
                text = statistics.success.toString() + " / " + statistics.total,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = "成功 " + statistics.success + " 次 · 忽略 " + statistics.ignored + " 次",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun RateRing(
    rate: Float,
    percent: Int,
    contentDescription: String,
) {
    val animatedRate by animateFloatAsState(
        targetValue = rate.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "rate-ring",
    )
    Box(
        modifier = Modifier
            .size(132.dp)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            progress = { animatedRate },
            modifier = Modifier.size(126.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeWidth = 14.dp,
            gapSize = 3.dp,
        )
        Text(
            text = percent.toString() + "%",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun StatisticMetric(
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FullEventHistory(events: List<ReminderEvent>) {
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
                    text = "今天还没有提醒记录",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                events.asReversed().forEach { event ->
                    HistoryRow(event)
                }
            }
        }
    }
}

@Composable
internal fun HistoryRow(event: ReminderEvent) {
    val statusText = when (event.status) {
        ReminderStatus.SUCCESS -> "成功"
        ReminderStatus.IGNORED -> "忽略"
        ReminderStatus.PENDING -> "进行中"
    }
    val statusContainer = when (event.status) {
        ReminderStatus.SUCCESS -> MaterialTheme.colorScheme.primaryContainer
        ReminderStatus.IGNORED -> MaterialTheme.colorScheme.tertiaryContainer
        ReminderStatus.PENDING -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val statusContent = when (event.status) {
        ReminderStatus.SUCCESS -> MaterialTheme.colorScheme.onPrimaryContainer
        ReminderStatus.IGNORED -> MaterialTheme.colorScheme.onTertiaryContainer
        ReminderStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatInstant(event.triggeredAt ?: event.scheduledAt),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = when (event.status) {
                ReminderStatus.SUCCESS -> "完成验梦"
                ReminderStatus.IGNORED -> "60 秒未处理"
                ReminderStatus.PENDING -> "等待处理"
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Surface(
            color = statusContainer,
            contentColor = statusContent,
            shape = RoundedCornerShape(999.dp),
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
    }
}
