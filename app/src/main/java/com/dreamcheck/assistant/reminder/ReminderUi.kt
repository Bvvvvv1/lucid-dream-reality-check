package com.dreamcheck.assistant.reminder

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dreamcheck.assistant.domain.Resolution
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ReminderCardMotion {
    const val EXIT_ANIMATION_MILLIS = 220
}

object ReminderCardExit {
    fun targetTranslationY(cardTopPx: Float, cardHeightPx: Float, safetyMarginPx: Float): Float =
        -(cardTopPx + cardHeightPx + safetyMarginPx)
}
object ReminderUiStrings {
    const val CONFIRM = "我已完成验梦"
}

object ReminderUiTags {
    const val SCRIM = "reminder_scrim"
    const val CARD = "reminder_card"
    const val CONFIRM_BUTTON = "reminder_confirm_button"
    const val COUNTDOWN = "reminder_countdown"
}

/** Keeps reminder actions idempotent even when a gesture, timer, and tap race. */
class ReminderCardController(
    private val expiresAt: Instant,
    private val clock: Clock,
    private val onResolution: (Resolution) -> Unit,
) {
    private val resolved = AtomicBoolean(false)

    val restingOffsetAfterRejectedSwipe: Float = 0f

    fun onButton(): Boolean = resolve(Resolution.BUTTON)

    fun onSwipeEnd(totalVerticalDragPx: Float, thresholdPx: Float): Boolean =
        totalVerticalDragPx < -thresholdPx && resolve(Resolution.SWIPE)

    fun onTimeoutIfExpired(): Boolean =
        remainingSeconds(expiresAt, clock) == 0 && resolve(Resolution.TIMEOUT)

    fun remainingSecondsNow(): Int = remainingSeconds(expiresAt, clock)

    private fun resolve(resolution: Resolution): Boolean =
        resolved.compareAndSet(false, true).also { if (it) onResolution(resolution) }

    companion object {
        fun remainingSeconds(expiresAt: Instant, clock: Clock): Int {
            val millisRemaining = Duration.between(clock.instant(), expiresAt).toMillis()
            return ((millisRemaining.coerceAtLeast(0) + 999L) / 1_000L).toInt()
        }
    }
}

@Composable
fun ReminderCard(
    title: String,
    message: String,
    expiresAt: Instant,
    clock: Clock,
    onResolution: (Resolution) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestResolution by rememberUpdatedState(onResolution)
    var completedResolution by remember { mutableStateOf<Resolution?>(null) }
    val controller = remember(expiresAt, clock) {
        ReminderCardController(expiresAt, clock) { resolved ->
            completedResolution = resolved
            latestResolution(resolved)
        }
    }
    var remainingSeconds by remember(controller) { mutableIntStateOf(controller.remainingSecondsNow()) }
    var cardTopPx by remember { mutableFloatStateOf(0f) }
    var cardHeightPx by remember { mutableFloatStateOf(0f) }
    val offsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val thresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
    val exitMarginPx = with(LocalDensity.current) { 24.dp.toPx() }
    val exitTargetY = ReminderCardExit.targetTranslationY(cardTopPx, cardHeightPx, exitMarginPx)

    LaunchedEffect(controller) {
        while (true) {
            remainingSeconds = controller.remainingSecondsNow()
            if (controller.onTimeoutIfExpired()) break
            delay(250)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ReminderColors.scrim)
            .semantics { testTag = ReminderUiTags.SCRIM },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .widthIn(max = 420.dp)
                .onGloballyPositioned { coordinates ->
                    cardTopPx = coordinates.positionInRoot().y
                    cardHeightPx = coordinates.size.height.toFloat()
                }
                .graphicsLayer { translationY = offsetY.value }
                .then(if (completedResolution == null) Modifier.pointerInput(controller, thresholdPx) {
                    var totalVerticalDrag = 0f
                    detectVerticalDragGestures(
                        onDragStart = {
                            totalVerticalDrag = 0f
                            scope.launch { offsetY.stop() }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            totalVerticalDrag += dragAmount
                            scope.launch { offsetY.snapTo(offsetY.value + dragAmount) }
                        },
                        onDragEnd = {
                            if (controller.onSwipeEnd(totalVerticalDrag, thresholdPx)) {
                                scope.launch {
                                    offsetY.animateTo(exitTargetY, tween(ReminderCardMotion.EXIT_ANIMATION_MILLIS))
                                }
                            } else {
                                scope.launch { offsetY.animateTo(0f, tween(180)) }
                            }
                        },
                        onDragCancel = { scope.launch { offsetY.animateTo(0f, tween(180)) } },
                    )
                } else Modifier)
                .semantics {
                    testTag = ReminderUiTags.CARD
                    stateDescription = if (completedResolution == Resolution.SWIPE) "exiting" else "idle"
                },
            shape = RoundedCornerShape(24.dp),
            color = ReminderColors.card,
            contentColor = ReminderColors.onCard,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = ReminderColors.accent)
                Spacer(Modifier.height(20.dp))
                Text(message, style = MaterialTheme.typography.headlineSmall, lineHeight = 30.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                Text("剩余 $remainingSeconds 秒", modifier = Modifier.semantics { testTag = ReminderUiTags.COUNTDOWN }, style = MaterialTheme.typography.bodyMedium, color = ReminderColors.secondaryText)
                Spacer(Modifier.height(28.dp))
                Button(
                    onClick = { controller.onButton() },
                    modifier = Modifier.fillMaxWidth().semantics { testTag = ReminderUiTags.CONFIRM_BUTTON },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ReminderColors.accent, contentColor = ReminderColors.onAccent),
                ) {
                    Text(ReminderUiStrings.CONFIRM, modifier = Modifier.padding(vertical = 5.dp))
                }
            }
        }
    }
}

private object ReminderColors {
    val scrim = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.70f)
    val card = androidx.compose.ui.graphics.Color(0xFF172554)
    val onCard = androidx.compose.ui.graphics.Color(0xFFF8FAFC)
    val secondaryText = androidx.compose.ui.graphics.Color(0xFFBFDBFE)
    val accent = androidx.compose.ui.graphics.Color(0xFF60A5FA)
    val onAccent = androidx.compose.ui.graphics.Color(0xFF0F172A)
}
