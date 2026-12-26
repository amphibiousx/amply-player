package dev.amply.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.amply.player.model.Track
import dev.amply.player.player.AmplyTab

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
    val miniPlayerCorner = 18.dp
    val miniPlayerShape = RoundedCornerShape(miniPlayerCorner)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = if (isDark) 0.92f else 0.96f
    )
    val border = BorderStroke(
        width = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.16f else 0.12f)
    )
    val activeProgressColor = MaterialTheme.colorScheme.primary.copy(
        alpha = if (isDark) 0.62f else 0.72f
    )
    val trackProgressColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
        alpha = if (isDark) 0.16f else 0.18f
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (currentTrack != null) {
            var dragSum by remember { mutableFloatStateOf(0f) }
            val cardInteraction = remember { MutableInteractionSource() }
            val likeInteraction = remember { MutableInteractionSource() }
            val playInteraction = remember { MutableInteractionSource() }

            Surface(
                onClick = onExpandPlayer,
                interactionSource = cardInteraction,
                shape = miniPlayerShape,
                color = surfaceColor,
                border = border,
                tonalElevation = 2.dp,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .amplyPressScale(cardInteraction, 0.988f)
                    .clip(miniPlayerShape)
                    .pointerInput(currentTrack.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragSum = 0f },
                            onHorizontalDrag = { _, delta -> dragSum += delta },
                            onDragEnd = {
                                if (dragSum < -80f) onNext()
                                else if (dragSum > 80f) onPrevious()
                                dragSum = 0f
                            }
                        )
                    }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Soft, whisper-thin GPU draw-phase progress bar well inside the rounded corners.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp)
                            .padding(top = 4.dp)
                            .height(1.5.dp)
                            .drawBehind {
                                val fraction = progressProvider().coerceIn(0f, 1f)
                                val strokePx = size.height
                                val halfStroke = strokePx / 2f
                                val centerY = halfStroke
                                val maxX = (size.width - halfStroke).coerceAtLeast(halfStroke)
                                drawLine(
                                    color = trackProgressColor,
                                    start = Offset(halfStroke, centerY),
                                    end = Offset(maxX, centerY),
                                    strokeWidth = strokePx,
                                    cap = StrokeCap.Round
                                )
                                if (fraction > 0.001f) {
                                    val usableWidth = (maxX - halfStroke).coerceAtLeast(0f)
                                    val activeEndX = (halfStroke + usableWidth * fraction).coerceIn(halfStroke, maxX)
                                    drawLine(
                                        color = activeProgressColor,
                                        start = Offset(halfStroke, centerY),
                                        end = Offset(activeEndX, centerY),
                                        strokeWidth = strokePx,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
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
                                .clip(RoundedCornerShape(12.dp))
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

                        Spacer(Modifier.width(4.dp))

                        val likeTint by animateColorAsState(
                            targetValue = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = AmplyPillColorSpring,
                            label = "dock_like_tint"
                        )
                        IconButton(
                            onClick = onToggleLike,
                            interactionSource = likeInteraction,
                            modifier = Modifier
                                .size(38.dp)
                                .amplyPressScale(likeInteraction, 0.88f)
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = strings.likeLabel,
                                tint = likeTint,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Spacer(Modifier.width(4.dp))

                        FilledIconButton(
                            onClick = onTogglePlayPause,
                            interactionSource = playInteraction,
                            modifier = Modifier
                                .size(40.dp)
                                .amplyPressScale(playInteraction, 0.90f),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            AnimatedContent(
                                targetState = isPlaying,
                                transitionSpec = {
                                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.82f, animationSpec = tween(150)))
                                        .togetherWith(
                                            fadeOut(tween(110)) + scaleOut(targetScale = 0.82f, animationSpec = tween(110))
                                        )
                                },
                                label = "dock_play_icon"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) strings.pauseLabel else strings.playLabel,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = surfaceColor,
            border = border,
            tonalElevation = 2.dp,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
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
    val interactionSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = AmplyPillColorSpring,
        label = "tab_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = AmplyPillColorSpring,
        label = "tab_fg"
    )

    Row(
        modifier = Modifier
            .amplyPressScale(interactionSource, 0.95f)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor
        )
    }
}
