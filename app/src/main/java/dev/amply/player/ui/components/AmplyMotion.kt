package dev.amply.player.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

val AmplyPressSpring = spring<Float>(
    dampingRatio = 0.78f,
    stiffness = Spring.StiffnessMedium
)

val AmplyPillColorSpring = spring<androidx.compose.ui.graphics.Color>(
    stiffness = Spring.StiffnessMediumLow
)

/**
 * Lightweight press-scale modifier evaluated strictly in the graphicsLayer draw phase
 * so scrolling lists avoid layout invalidation and unnecessary recompositions.
 */
@Composable
fun Modifier.amplyPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = AmplyPressSpring,
        label = "amply_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
