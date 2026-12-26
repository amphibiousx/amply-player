package dev.amply.player.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import dev.amply.player.ui.haptics.AmplyHaptics

/**
 * Material 3 Expressive seek bar featuring a crisp vertical capsule handle
 * with zero left-edge dead zone: the active track starts cleanly at x = 0 and
 * tracks [progress] linearly from 0:00 to the end of the track.
 */
@Composable
fun AmplyExpressiveSeekBar(
    progress: Float,
    enabled: Boolean,
    isDragging: Boolean,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest
) {
    val view = LocalView.current
    val clampedProgress = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDrag by rememberUpdatedState(onDrag)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    var lastHapticPercent by remember { mutableIntStateOf(-1) }

    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 9.dp else 5.5.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "seek_track_height"
    )
    val handleWidth by animateDpAsState(
        targetValue = if (isDragging) 6.5.dp else 4.5.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "seek_handle_width"
    )
    val handleHeight by animateDpAsState(
        targetValue = if (isDragging) 26.dp else 20.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "seek_handle_height"
    )
    val haloRadius by animateDpAsState(
        targetValue = if (isDragging) 19.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "seek_handle_halo"
    )
    val handleGap by animateDpAsState(
        targetValue = if (isDragging) 5.5.dp else 4.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "seek_handle_gap"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(38.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (!latestEnabled) return@detectTapGestures
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    AmplyHaptics.lightTap(view)
                    latestOnDragStart(frac)
                    latestOnDragEnd(frac)
                }
            }
            .pointerInput(Unit) {
                var currentFrac = 0f
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (!latestEnabled) return@detectHorizontalDragGestures
                        currentFrac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        lastHapticPercent = (currentFrac * 20).toInt()
                        latestOnDragStart(currentFrac)
                    },
                    onHorizontalDrag = { change, _ ->
                        if (!latestEnabled) return@detectHorizontalDragGestures
                        change.consume()
                        currentFrac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val bucket = (currentFrac * 20).toInt()
                        if (bucket != lastHapticPercent) {
                            lastHapticPercent = bucket
                            AmplyHaptics.scrubTick(view, 0.35f)
                        }
                        latestOnDrag(currentFrac)
                    },
                    onDragEnd = {
                        if (!latestEnabled) return@detectHorizontalDragGestures
                        lastHapticPercent = -1
                        latestOnDragEnd(currentFrac)
                    },
                    onDragCancel = {
                        if (!latestEnabled) return@detectHorizontalDragGestures
                        lastHapticPercent = -1
                        latestOnDragEnd(currentFrac)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(38.dp)) {
            val w = size.width
            val h = size.height
            val centerY = h / 2f
            val tHeightPx = trackHeight.toPx()
            val radiusPx = tHeightPx / 2f
            val hwPx = handleWidth.toPx()
            val hhPx = handleHeight.toPx()
            val gapPx = if (enabled) handleGap.toPx() else 0f
            val rawX = (w * clampedProgress).coerceIn(0f, w)
            val handleCenterX = rawX.coerceIn(hwPx / 2f, (w - hwPx / 2f).coerceAtLeast(hwPx / 2f))

            // Active segment from exact x = 0 up to the handle gap (no dead zone at start).
            val activeRight = (handleCenterX - hwPx / 2f - gapPx).coerceAtLeast(0f)
            if (activeRight > 0.5f) {
                drawRoundRect(
                    color = if (enabled) activeColor else activeColor.copy(alpha = 0.4f),
                    topLeft = Offset(0f, centerY - radiusPx),
                    size = Size(activeRight, tHeightPx),
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
            }

            // Inactive segment from right edge of handle gap to exact right edge.
            val inactiveLeft = if (enabled) {
                (handleCenterX + hwPx / 2f + gapPx).coerceAtMost(w)
            } else {
                0f
            }
            val inactiveWidth = (w - inactiveLeft).coerceAtLeast(0f)
            if (inactiveWidth > 0.5f) {
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(inactiveLeft, centerY - radiusPx),
                    size = Size(inactiveWidth, tHeightPx),
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
            }

            // Expressive vertical capsule position indicator.
            if (enabled) {
                val haloPx = haloRadius.toPx()
                if (haloPx > 0.5f) {
                    drawCircle(
                        color = activeColor.copy(alpha = 0.16f),
                        radius = haloPx,
                        center = Offset(handleCenterX, centerY)
                    )
                }
                val capRadius = hwPx / 2f
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(handleCenterX - capRadius, centerY - hhPx / 2f),
                    size = Size(hwPx, hhPx),
                    cornerRadius = CornerRadius(capRadius, capRadius)
                )
            }
        }
    }
}
