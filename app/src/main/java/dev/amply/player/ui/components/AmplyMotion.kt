package dev.amply.player.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

const val AmplyEnterDurationMs = 220
const val AmplyExitDurationMs = 160

val AmplyPressSpring = spring<Float>(
    dampingRatio = 0.94f,
    stiffness = 650f
)

val AmplyPillColorSpring = spring<Color>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
)

val AmplyColorFadeSpec = tween<Color>(
    durationMillis = 160,
    easing = FastOutSlowInEasing
)

val AmplyScreenSlideSpring = spring<IntOffset>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 520f
)

val AmplySheetSettleSpring = spring<Float>(
    dampingRatio = 0.94f,
    stiffness = 560f
)

val AmplySheetEnterSpec = tween<IntOffset>(
    durationMillis = 240,
    easing = FastOutSlowInEasing
)

val AmplySheetExitSpec = tween<IntOffset>(
    durationMillis = 175,
    easing = FastOutLinearInEasing
)

private val IconSoftSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 620f
)

fun amplySharedAxisTabTransform(forward: Boolean): ContentTransform =
    (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
        slideInHorizontally(
            initialOffsetX = { if (forward) it / 16 else -it / 16 },
            animationSpec = AmplyScreenSlideSpring
        ))
        .togetherWith(
            fadeOut(tween(125, easing = FastOutLinearInEasing)) +
                slideOutHorizontally(
                    targetOffsetX = { if (forward) -it / 20 else it / 20 },
                    animationSpec = AmplyScreenSlideSpring
                )
        )

fun amplyOverlayEnter(fullSlide: Boolean = false): EnterTransition =
    slideInHorizontally(
        initialOffsetX = { if (fullSlide) it else it / 6 },
        animationSpec = AmplyScreenSlideSpring
    ) + fadeIn(tween(AmplyEnterDurationMs, easing = FastOutSlowInEasing))

fun amplyOverlayExit(fullSlide: Boolean = false): ExitTransition =
    slideOutHorizontally(
        targetOffsetX = { if (fullSlide) it else it / 6 },
        animationSpec = AmplyScreenSlideSpring
    ) + fadeOut(tween(AmplyExitDurationMs, easing = FastOutLinearInEasing))

fun amplyIconSwitchTransform(): ContentTransform =
    (fadeIn(tween(140, easing = FastOutSlowInEasing)) +
        scaleIn(initialScale = 0.94f, animationSpec = tween(140, easing = FastOutSlowInEasing)))
        .togetherWith(
            fadeOut(tween(95, easing = FastOutLinearInEasing)) +
                scaleOut(targetScale = 0.96f, animationSpec = tween(95, easing = FastOutLinearInEasing))
        )

/**
 * Lightweight press-scale modifier evaluated strictly in the graphicsLayer draw phase
 * so scrolling lists avoid layout invalidation and unnecessary recompositions.
 */
@Composable
fun Modifier.amplyPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.965f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = AmplyPressSpring,
        label = "amply_press_scale"
    )
    return this.graphicsLayer {
        val currentScale = scaleState.value
        scaleX = currentScale
        scaleY = currentScale
    }
}

/**
 * Gentle GPU-only icon feedback (subtle scale and optional tiny directional nudge,
 * with no rotations or bouncy overshoot) triggered only after initial composition.
 */
@Composable
fun Modifier.amplyIconImpulse(
    triggerKey: Any?,
    popScale: Float = 1.07f,
    nudgeXDp: Float = 0f,
    nudgeYDp: Float = 0f
): Modifier {
    val density = LocalDensity.current
    val scaleAnim = remember { Animatable(1f) }
    val hasNudgeX = nudgeXDp != 0f
    val hasNudgeY = nudgeYDp != 0f
    val transXAnim = remember(hasNudgeX) { if (hasNudgeX) Animatable(0f) else null }
    val transYAnim = remember(hasNudgeY) { if (hasNudgeY) Animatable(0f) else null }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(triggerKey) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        val safeScale = popScale.coerceIn(0.92f, 1.12f)
        launch {
            scaleAnim.snapTo(safeScale)
            scaleAnim.animateTo(1f, IconSoftSpring)
        }
        if (transXAnim != null) {
            val px = with(density) { nudgeXDp.coerceIn(-4f, 4f).dp.toPx() }
            launch {
                transXAnim.snapTo(px)
                transXAnim.animateTo(0f, IconSoftSpring)
            }
        }
        if (transYAnim != null) {
            val px = with(density) { nudgeYDp.coerceIn(-4f, 4f).dp.toPx() }
            launch {
                transYAnim.snapTo(px)
                transYAnim.animateTo(0f, IconSoftSpring)
            }
        }
    }

    return this.graphicsLayer {
        val currentScale = scaleAnim.value
        scaleX = currentScale
        scaleY = currentScale
        translationX = transXAnim?.value ?: 0f
        translationY = transYAnim?.value ?: 0f
    }
}

/**
 * Convenience trigger counter for stateless button icon impulses.
 */
@Composable
fun rememberIconImpulseTrigger(): Pair<Int, () -> Unit> {
    var count by remember { mutableIntStateOf(0) }
    return count to { count += 1 }
}
