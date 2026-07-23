package com.dreamcheck.assistant.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

@Composable
fun WheelTimePicker(
    label: String,
    value: LocalTime,
    onValueSettled: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WheelNumberColumn(
                    label = "$label 小时".replace(" ", ""),
                    values = 0..23,
                    selected = value.hour,
                    onValueSettled = { hour ->
                        onValueSettled(value.withHour(hour))
                    },
                )
                Text(
                    text = ":",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                WheelNumberColumn(
                    label = "$label 分钟".replace(" ", ""),
                    values = 0..59,
                    selected = value.minute,
                    onValueSettled = { minute ->
                        onValueSettled(value.withMinute(minute))
                    },
                )
            }
            Text(
                text = "上下滑动小时或分钟，松手后自动保存",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WheelNumberColumn(
    label: String,
    values: IntRange,
    selected: Int,
    onValueSettled: (Int) -> Unit,
) {
    val options = remember(values.first, values.last) { values.toList() }
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val latestSelected by rememberUpdatedState(selected)
    val latestOnValueSettled by rememberUpdatedState(onValueSettled)
    val centeredIndex by rememberCenteredIndex(listState)
    val centeredValue = options.getOrElse(centeredIndex) { selected }

    LaunchedEffect(selectedIndex) {
        if (!listState.isScrollInProgress && centeredValue != selected) {
            listState.animateScrollToItem(selectedIndex)
        }
    }
    LaunchedEffect(listState, options) {
        snapshotFlow { listState.isScrollInProgress }
            .filter { scrolling -> !scrolling }
            .map {
                val center = listState.centeredItemIndex()
                options.getOrElse(center) { latestSelected }
            }
            .distinctUntilChanged()
            .collect { settled ->
                if (settled != latestSelected) latestOnValueSettled(settled)
            }
    }

    Box(
        modifier = Modifier
            .width(92.dp)
            .height(144.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                stateDescription = selected.toString().padStart(2, '0')
                customActions = listOf(
                    CustomAccessibilityAction("增加 1") {
                        options.getOrNull(selectedIndex + 1)?.let(latestOnValueSettled) != null
                    },
                    CustomAccessibilityAction("减少 1") {
                        options.getOrNull(selectedIndex - 1)?.let(latestOnValueSettled) != null
                    },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(48.dp)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                ),
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(options, key = { _, option -> option }) { index, option ->
                val isCentered = index == centeredIndex
                val scale by animateFloatAsState(
                    targetValue = if (isCentered) 1.12f else 0.9f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "wheel-scale",
                )
                val color by animateColorAsState(
                    targetValue = if (isCentered) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "wheel-color",
                )
                Text(
                    text = option.toString().padStart(2, '0'),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = if (isCentered) FontWeight.Bold else FontWeight.Medium,
                    color = color,
                    modifier = Modifier
                        .height(48.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .alpha(if (isCentered) 1f else 0.55f)
                        .padding(top = 9.dp),
                )
            }
        }
    }
}

@Composable
private fun rememberCenteredIndex(
    listState: androidx.compose.foundation.lazy.LazyListState,
): State<Int> = remember(listState) {
    derivedStateOf { listState.centeredItemIndex() }
}

private fun androidx.compose.foundation.lazy.LazyListState.centeredItemIndex(): Int {
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
    return layoutInfo.visibleItemsInfo.minByOrNull { item ->
        kotlin.math.abs((item.offset + item.size / 2) - viewportCenter)
    }?.index ?: firstVisibleItemIndex
}
