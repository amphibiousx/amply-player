package dev.amply.player.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import dev.amply.player.ui.haptics.AmplyHaptics
import kotlin.math.PI
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()
private const val WAVE_SPEED_RAD_PER_SEC = 2.1f
private val SeekTrackSizeSpring = spring<androidx.compose.ui.unit.Dp>(
    dampingRatio = 0.88f,
    stiffness = Spring.StiffnessMediumLow
)
private val SeekHaloSpring = spring<androidx.compose.ui.unit.Dp>(
    dampingRatio = 0.90f,
    stiffness = Spring.StiffnessMediumLow
)

private class ReusableWaveStroke {
    private var lastWidthPx: Float = -1f
    var stroke: Stroke = Stroke(width = 0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        private set

    fun get(widthPx: Float): Stroke {
        if (widthPx != lastWidthPx) {
            lastWidthPx = widthPx
            stroke = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }
        return stroke
    }
}

/**
 * Android Media Player–style squiggly seek bar featuring a smooth animated sine wave on the
 * played segment, a clean straight inactive line, and a vertical capsule thumb with zero
 * left-edge dead zone. All wave sampling runs strictly in the draw phase with a reused [Path]
 * and stops ticking automatically once paused or dragging finishes flattening the wave.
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
    isPlaying: Boolean = false,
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

    val waveActive = enabled && isPlaying && !isDragging
    val wavePhase = remember { mutableFloatStateOf(0f) }
    val waveAmpState = animateFloatAsState(
        targetValue = if (waveActive) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (waveActive) 200 else 300,
            easing = FastOutSlowInEasing
        ),
        label = "seek_wave_amp"
    )

    LaunchedEffect(waveActive) {
        if (!waveActive && waveAmpState.value <= 0.005f) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (waveActive || waveAmpState.value > 0.005f) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dtSec = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    wavePhase.floatValue = (wavePhase.floatValue + WAVE_SPEED_RAD_PER_SEC * dtSec) % TWO_PI
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    val trackHeightState = animateDpAsState(
        targetValue = if (isDragging) 3.6.dp else 2.2.dp,
        animationSpec = SeekTrackSizeSpring,
        label = "seek_track_height"
    )
    val inactiveTrackHeightState = animateDpAsState(
        targetValue = if (isDragging) 3.2.dp else 2.0.dp,
        animationSpec = SeekTrackSizeSpring,
        label = "seek_inactive_track_height"
    )
    val handleWidthState = animateDpAsState(
        targetValue = if (isDragging) 4.8.dp else 3.2.dp,
        animationSpec = SeekTrackSizeSpring,
        label = "seek_handle_width"
    )
    val handleHeightState = animateDpAsState(
        targetValue = if (isDragging) 21.dp else 15.dp,
        animationSpec = SeekTrackSizeSpring,
        label = "seek_handle_height"
    )
    val haloRadiusState = animateDpAsState(
        targetValue = if (isDragging) 17.dp else 0.dp,
        animationSpec = SeekHaloSpring,
        label = "seek_handle_halo"
    )
    val handleGapState = animateDpAsState(
        targetValue = if (isDragging) 4.2.dp else 3.2.dp,
        animationSpec = SeekTrackSizeSpring,
        label = "seek_handle_gap"
    )

    val wavePath = remember { Path() }
    val strokeCache = remember { ReusableWaveStroke() }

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
            val tHeightPx = trackHeightState.value.toPx()
            val halfTrackPx = tHeightPx / 2f
            val inactiveHeightPx = inactiveTrackHeightState.value.toPx()
            val halfInactivePx = inactiveHeightPx / 2f
            val hwPx = handleWidthState.value.toPx()
            val hhPx = handleHeightState.value.toPx()
            val gapPx = if (enabled) handleGapState.value.toPx() else 0f
            val rawX = (w * clampedProgress).coerceIn(0f, w)
            val handleCenterX = rawX.coerceIn(hwPx / 2f, (w - hwPx / 2f).coerceAtLeast(hwPx / 2f))

            val activeTint = if (enabled) activeColor else activeColor.copy(alpha = 0.4f)
            // Keep the active segment and wave readable from the earliest seconds by opening
            // the gap behind the thumb gently and using a very short left-edge taper.
            val thumbLeftEdge = (handleCenterX - hwPx / 2f).coerceAtLeast(0f)
            val activeGapPx = if (enabled) gapPx.coerceAtMost(thumbLeftEdge * 0.30f) else 0f
            val activeRight = (thumbLeftEdge - activeGapPx).coerceAtLeast(0f)

            if (activeRight > 0.25f || (enabled && (clampedProgress > 0f || isPlaying))) {
                val maxAmpPx = 2.2.dp.toPx()
                val effectiveAmpPx = maxAmpPx * waveAmpState.value
                val rawEndX = if (activeRight > 0.25f) {
                    (activeRight - halfTrackPx).coerceAtLeast(halfTrackPx)
                } else {
                    halfTrackPx
                }

                if (effectiveAmpPx <= 0.12f || rawEndX <= halfTrackPx + 0.5f) {
                    drawLine(
                        color = activeTint,
                        start = Offset(halfTrackPx, centerY),
                        end = Offset(rawEndX, centerY),
                        strokeWidth = tHeightPx,
                        cap = StrokeCap.Round
                    )
                } else {
                    val wavelengthPx = 22.dp.toPx()
                    val stepPx = 1.25.dp.toPx()
                    val k = TWO_PI / wavelengthPx
                    val phase = wavePhase.floatValue
                    val leftTaperPx = 2.dp.toPx()
                    val rightTaperPx = 4.5.dp.toPx()

                    wavePath.reset()
                    wavePath.moveTo(halfTrackPx, centerY)
                    var x = halfTrackPx + stepPx
                    while (x < rawEndX) {
                        val leftT = ((x - halfTrackPx) / leftTaperPx).coerceIn(0f, 1f)
                        val rightT = ((rawEndX - x) / rightTaperPx).coerceIn(0f, 1f)
                        val t = if (leftT < rightT) leftT else rightT
                        val taper = t * t * (3f - 2f * t)
                        val distanceFromThumb = handleCenterX - x
                        wavePath.lineTo(x, centerY + sin(distanceFromThumb * k - phase) * effectiveAmpPx * taper)
                        x += stepPx
                    }
                    wavePath.lineTo(rawEndX, centerY)
                    drawPath(
                        path = wavePath,
                        color = activeTint,
                        style = strokeCache.get(tHeightPx)
                    )
                }
            }

            // Inactive unplayed segment: sleek straight rounded line.
            val inactiveLeft = if (enabled) {
                (handleCenterX + hwPx / 2f + gapPx + halfInactivePx).coerceAtMost(w)
            } else {
                halfInactivePx
            }
            val inactiveEnd = (w - halfInactivePx).coerceAtLeast(inactiveLeft)
            if (inactiveEnd - inactiveLeft > 0.5f) {
                drawLine(
                    color = inactiveColor,
                    start = Offset(inactiveLeft, centerY),
                    end = Offset(inactiveEnd, centerY),
                    strokeWidth = inactiveHeightPx,
                    cap = StrokeCap.Round
                )
            }

            // Vertical capsule thumb matching Android Media Player.
            if (enabled) {
                val haloPx = haloRadiusState.value.toPx()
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
