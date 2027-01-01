package dev.amply.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.amply.player.model.Track
import dev.amply.player.player.AmplyTab
import dev.amply.player.ui.haptics.AmplyHaptics
import kotlin.math.abs

@Composable
fun AmplyBottomDock(
    currentTrack: Track?,
    isPlaying: Boolean,
    isLiked: Boolean,
    progress: Float = 0f,
    activeTab: AmplyTab,
    isDark: Boolean,
    onExpandPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleLike: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSelectTab: (AmplyTab) -> Unit,
    modifier: Modifier = Modifier,
    progressProvider: () -> Float = { progress }
) {
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    val miniPlayerShape = remember { RoundedCornerShape(22.dp) }
    val miniPlayerArtShape = remember { RoundedCornerShape(12.dp) }
    val miniPlayerSurfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = if (isDark) 0.72f else 0.88f
    )
    val navDockSurfaceColor = MaterialTheme.colorScheme.surfaceContainer.copy(
        alpha = if (isDark) 0.70f else 0.86f
    )
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val dockBorderStroke = remember(isDark, outlineColor) {
        BorderStroke(
            width = Dp.Hairline,
            color = outlineColor.copy(alpha = if (isDark) 0.13f else 0.10f)
        )
    }
    val dockShadowElevation = if (isDark) 0.dp else 1.dp
    val activeProgressColor = MaterialTheme.colorScheme.primary.copy(
        alpha = if (isDark) 0.56f else 0.68f
    )
    val trackProgressColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
        alpha = if (isDark) 0.08f else 0.10f
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (currentTrack != null) {
            val hapticsView = LocalView.current
            var dragSum by remember { mutableFloatStateOf(0f) }
            var isDraggingHoriz by remember { mutableStateOf(false) }
            val settledDragXState = animateFloatAsState(
                targetValue = if (isDraggingHoriz) dragSum else 0f,
                animationSpec = AmplySheetSettleSpring,
                label = "dock_swipe_offset"
            )
            val cardInteraction = remember { MutableInteractionSource() }
            val likeInteraction = remember { MutableInteractionSource() }
            val playInteraction = remember { MutableInteractionSource() }

            Surface(
                onClick = onExpandPlayer,
                interactionSource = cardInteraction,
                shape = miniPlayerShape,
                color = miniPlayerSurfaceColor,
                border = dockBorderStroke,
                tonalElevation = 0.dp,
                shadowElevation = dockShadowElevation,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val visualX = if (isDraggingHoriz) dragSum else settledDragXState.value
                        translationX = visualX
                        alpha = (1f - (abs(visualX) / 480f)).coerceIn(0.80f, 1f)
                    }
                    .amplyPressScale(cardInteraction, 0.990f)
                    .clip(miniPlayerShape)
                    .pointerInput(currentTrack.id) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                isDraggingHoriz = true
                                dragSum = 0f
                            },
                            onHorizontalDrag = { _, delta ->
                                dragSum = (dragSum + delta * 0.55f).coerceIn(-108f, 108f)
                            },
                            onDragCancel = {
                                isDraggingHoriz = false
                                dragSum = 0f
                            },
                            onDragEnd = {
                                val finalDrag = dragSum
                                isDraggingHoriz = false
                                dragSum = 0f
                                if (finalDrag < -54f) {
                                    AmplyHaptics.skip(hapticsView)
                                    onNext()
                                } else if (finalDrag > 54f) {
                                    AmplyHaptics.skip(hapticsView)
                                    onPrevious()
                                }
                            }
                        )
                    }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AmplyArtwork(
                            primaryUrl = currentTrack.artworkUrl,
                            contentDescription = currentTrack.title,
                            preferLarge = false,
                            placeholderBackground = MaterialTheme.colorScheme.primaryContainer,
                            placeholderTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(miniPlayerArtShape)
                        )

                        Spacer(Modifier.width(12.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = currentTrack.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentTrack.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(Modifier.width(2.dp))

                        val likeTint by animateColorAsState(
                            targetValue = if (isLiked) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
                            },
                            animationSpec = AmplyColorFadeSpec,
                            label = "dock_like_tint"
                        )
                        IconButton(
                            onClick = {
                                AmplyHaptics.lightTap(hapticsView)
                                onToggleLike()
                            },
                            interactionSource = likeInteraction,
                            modifier = Modifier
                                .size(36.dp)
                                .amplyPressScale(likeInteraction, 0.92f)
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = strings.likeLabel,
                                tint = likeTint,
                                modifier = Modifier
                                    .size(20.dp)
                                    .amplyIconImpulse(
                                        triggerKey = isLiked,
                                        popScale = if (isLiked) 1.08f else 0.96f
                                    )
                            )
                        }

                        Spacer(Modifier.width(4.dp))

                        FilledIconButton(
                            onClick = {
                                AmplyHaptics.lightTap(hapticsView)
                                onTogglePlayPause()
                            },
                            interactionSource = playInteraction,
                            modifier = Modifier
                                .size(40.dp)
                                .amplyPressScale(playInteraction, 0.93f),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            AnimatedContent(
                                targetState = isPlaying,
                                transitionSpec = { amplyIconSwitchTransform() },
                                label = "dock_play_icon"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) strings.pauseLabel else strings.playLabel,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .amplyIconImpulse(triggerKey = isPlaying, popScale = 1.07f)
                                )
                            }
                        }
                    }

                    // Delicate hairline GPU progress bar aligned inside the rounded bottom edge.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 1.dp)
                            .height(0.75.dp)
                            .drawBehind {
                                val fraction = progressProvider().coerceIn(0f, 1f)
                                val strokePx = size.height
                                val halfStroke = strokePx / 2f
                                val maxX = (size.width - halfStroke).coerceAtLeast(halfStroke)
                                drawLine(
                                    color = trackProgressColor,
                                    start = Offset(halfStroke, halfStroke),
                                    end = Offset(maxX, halfStroke),
                                    strokeWidth = strokePx,
                                    cap = StrokeCap.Round
                                )
                                if (fraction > 0.001f) {
                                    val usableWidth = (maxX - halfStroke).coerceAtLeast(0f)
                                    val activeEndX = (halfStroke + usableWidth * fraction).coerceIn(halfStroke, maxX)
                                    drawLine(
                                        color = activeProgressColor,
                                        start = Offset(halfStroke, halfStroke),
                                        end = Offset(activeEndX, halfStroke),
                                        strokeWidth = strokePx,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = navDockSurfaceColor,
            border = dockBorderStroke,
            tonalElevation = 0.dp,
            shadowElevation = dockShadowElevation
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AmplyTabPill(
                    selected = activeTab == AmplyTab.HOME,
                    icon = Icons.Rounded.Home,
                    label = strings.navHome,
                    onClick = { onSelectTab(AmplyTab.HOME) }
                )
                AmplyTabPill(
                    selected = activeTab == AmplyTab.SEARCH,
                    icon = Icons.Rounded.Search,
                    label = strings.navSearch,
                    onClick = { onSelectTab(AmplyTab.SEARCH) }
                )
            }
        }
    }
}

@Composable
private fun AmplyTabPill(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val hapticsView = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f) else Color.Transparent,
        animationSpec = AmplyColorFadeSpec,
        label = "tab_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
        },
        animationSpec = AmplyColorFadeSpec,
        label = "tab_fg"
    )

    Row(
        modifier = Modifier
            .amplyPressScale(interactionSource, 0.96f)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = {
                    AmplyHaptics.lightTap(hapticsView)
                    onClick()
                }
            )
            .padding(horizontal = 18.dp, vertical = 7.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier
                .size(20.dp)
                .amplyIconImpulse(
                    triggerKey = selected,
                    popScale = if (selected) 1.07f else 0.97f
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor
        )
    }
}
