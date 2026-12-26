package dev.amply.player.ui

import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import dev.amply.player.ui.components.AmplyFloatingSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import dev.amply.player.model.RepeatModeOption
import dev.amply.player.model.Track
import dev.amply.player.player.AmplyThemeMode
import dev.amply.player.player.AmplyUiState
import dev.amply.player.ui.components.AmplyArtwork
import dev.amply.player.ui.components.AmplyExpressiveSeekBar
import dev.amply.player.ui.components.LocalTrackActionHandler
import dev.amply.player.ui.components.shareTrack
import dev.amply.player.ui.haptics.AmplyHaptics

@Composable
fun PlayerScreen(
    state: AmplyUiState,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleLike: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenArtistProfile: (String, String, List<Track>) -> Unit = { _, _, _ -> },
    onToggleShuffle: () -> Unit = {},
    positionMs: Long = state.positionMs,
    onDragProgressChanged: (Float) -> Unit = {}
) {
    val context = LocalContext.current
    val hapticsView = LocalView.current
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    val trackActions = LocalTrackActionHandler.current
    val track = state.currentTrack
    val isLiked = track != null && track.id in state.favoriteTrackIds
    val isOled = state.themeMode == AmplyThemeMode.OLED
    val activeAccent = MaterialTheme.colorScheme.primary
    val coverCornerDp = (state.appearance.sectionCornerDp + 10).coerceIn(18, 32).dp
    val coverShape = RoundedCornerShape(coverCornerDp)
    val subtleBorder = if (isOled) {
        BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.08f))
    } else {
        null
    }

    val shuffleEnabled = state.isShuffleEnabled
    var showMoreSheet by remember { mutableStateOf(false) }
    val likeInteraction = remember { MutableInteractionSource() }
    val likePressed by likeInteraction.collectIsPressedAsState()

    // Smooth expressive Material motion curves with crisp settling and no bounce jitter.
    val coverScale by animateFloatAsState(
        targetValue = if (state.isPlaying && !state.isBuffering) 1.0f else 0.955f,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "player_cover_scale"
    )
    val likePressScale by animateFloatAsState(
        targetValue = if (likePressed) 0.84f else 1.0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "like_press_scale"
    )
    val playButtonCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 20.dp else 34.dp,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "play_button_corner"
    )
    val colorFadeSpec = tween<androidx.compose.ui.graphics.Color>(
        durationMillis = 180,
        easing = FastOutSlowInEasing
    )
    val likeContentColor by animateColorAsState(
        targetValue = if (isLiked) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = colorFadeSpec,
        label = "like_content"
    )
    val shuffleContainerColor by animateColorAsState(
        targetValue = if (shuffleEnabled) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
        animationSpec = colorFadeSpec,
        label = "shuffle_container"
    )
    val shuffleContentColor by animateColorAsState(
        targetValue = if (shuffleEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = colorFadeSpec,
        label = "shuffle_content"
    )
    val repeatActive = state.repeatMode != RepeatModeOption.OFF
    val repeatContainerColor by animateColorAsState(
        targetValue = if (repeatActive) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
        animationSpec = colorFadeSpec,
        label = "repeat_container"
    )
    val repeatContentColor by animateColorAsState(
        targetValue = if (repeatActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = colorFadeSpec,
        label = "repeat_content"
    )

    // Smooth frame-synchronized playback position decoupled from manual scrubbing.
    val safeDurationMs = state.durationMs.coerceAtLeast(1L)
    val hasValidDuration = state.durationMs > 1L
    var isDragging by remember(track?.id) { mutableStateOf(false) }
    var dragFraction by remember(track?.id) { mutableFloatStateOf(0f) }
    var anchorPosMs by remember(track?.id) { mutableLongStateOf(positionMs) }
    var anchorElapsedMs by remember(track?.id) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var smoothPosMs by remember(track?.id) { mutableLongStateOf(positionMs) }

    LaunchedEffect(track?.id, positionMs, state.isPlaying, state.isBuffering, safeDurationMs) {
        anchorPosMs = positionMs.coerceIn(0L, safeDurationMs)
        anchorElapsedMs = SystemClock.elapsedRealtime()
        if (!isDragging) {
            smoothPosMs = anchorPosMs
        }
    }

    LaunchedEffect(track?.id, state.isPlaying, state.isBuffering, isDragging, safeDurationMs) {
        if (!state.isPlaying || state.isBuffering || isDragging) return@LaunchedEffect
        while (true) {
            withFrameNanos {
                val elapsed = (SystemClock.elapsedRealtime() - anchorElapsedMs).coerceAtLeast(0L)
                smoothPosMs = (anchorPosMs + elapsed).coerceIn(0L, safeDurationMs)
            }
        }
    }

    val displayedFraction = if (isDragging) {
        dragFraction
    } else if (hasValidDuration) {
        (smoothPosMs.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val displayedPosMs = if (isDragging) {
        (dragFraction * safeDurationMs).toLong()
    } else {
        smoothPosMs
    }

    val openArtistProfile: () -> Unit = remember(track, state.queue) {
        {
            track?.let {
                onOpenArtistProfile(it.artist, it.permalinkUrl, state.queue)
            }
        }
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 108.dp.toPx() }
    val scrimFadeDistancePx = dismissThresholdPx * 3.8f
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var fullSheetHeightPx by remember { mutableFloatStateOf(with(density) { 800.dp.toPx() }) }
    var isDismissing by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val contentScrollState = rememberScrollState()

    fun reportDragProgress(offsetPx: Float) {
        onDragProgressChanged((offsetPx / scrimFadeDistancePx.coerceAtLeast(1f)).coerceIn(0f, 1f))
    }

    LaunchedEffect(Unit) {
        settleJob?.cancel()
        settleJob = null
        isDismissing = false
        dragOffsetPx = 0f
        onDragProgressChanged(0f)
    }

    fun finishSheetDrag(velocityY: Float) {
        if (isDismissing) return
        settleJob?.cancel()
        val startOffset = dragOffsetPx
        if (startOffset > dismissThresholdPx || velocityY > 950f) {
            isDismissing = true
            val targetOffset = fullSheetHeightPx.coerceAtLeast(dismissThresholdPx * 5f)
            settleJob = scope.launch {
                animate(
                    initialValue = startOffset,
                    targetValue = targetOffset,
                    animationSpec = tween(
                        durationMillis = 180,
                        easing = FastOutLinearInEasing
                    )
                ) { value, _ ->
                    dragOffsetPx = value
                    reportDragProgress(value)
                }
                dragOffsetPx = targetOffset
                onDragProgressChanged(1f)
                onCollapse()
            }
        } else {
            settleJob = scope.launch {
                animate(
                    initialValue = startOffset,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) { value, _ ->
                    dragOffsetPx = value
                    reportDragProgress(value)
                }
                dragOffsetPx = 0f
                onDragProgressChanged(0f)
            }
        }
    }

    val sheetDraggableState = rememberDraggableState { delta ->
        if (!showMoreSheet && !isDismissing) {
            settleJob?.cancel()
            settleJob = null
            val next = (dragOffsetPx + delta).coerceAtLeast(0f)
            dragOffsetPx = next
            reportDragProgress(next)
        }
    }

    val sheetNestedScrollConnection = remember(showMoreSheet, dismissThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (showMoreSheet || isDismissing || source != NestedScrollSource.UserInput) return Offset.Zero
                val currentOffset = dragOffsetPx
                // If user already started pulling sheet down and pushes back up, retract sheet first.
                if (currentOffset > 0f && available.y < 0f) {
                    settleJob?.cancel()
                    settleJob = null
                    val consumedY = available.y.coerceAtLeast(-currentOffset)
                    val next = (currentOffset + consumedY).coerceAtLeast(0f)
                    dragOffsetPx = next
                    reportDragProgress(next)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (showMoreSheet || isDismissing || source != NestedScrollSource.UserInput) return Offset.Zero
                // Start pulling sheet down once inner scroll is at the very top.
                if (available.y > 0f && contentScrollState.value == 0) {
                    settleJob?.cancel()
                    settleJob = null
                    val next = (dragOffsetPx + available.y).coerceAtLeast(0f)
                    dragOffsetPx = next
                    reportDragProgress(next)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!isDismissing && dragOffsetPx > 0f) {
                    finishSheetDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            settleJob?.cancel()
            settleJob = null
            onDragProgressChanged(0f)
        }
    }

    val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            val availWidth = this.maxWidth
            val availHeight = this.maxHeight
            fullSheetHeightPx = with(density) { availHeight.toPx().coerceAtLeast(1f) }
            val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val usableHeight = (availHeight - navBottomInset).coerceAtLeast(360.dp)
            val isCompactHeight = usableHeight < 680.dp
            val minTopPeek = if (isCompactHeight) 14.dp else 20.dp
            val errorReserve = if (state.playbackError != null) 64.dp else 0.dp
            val artSide = if (isCompactHeight) {
                minOf(availWidth - 48.dp, 280.dp).coerceAtLeast(160.dp)
            } else {
                minOf(
                    availWidth - 40.dp,
                    368.dp,
                    usableHeight - minTopPeek - 344.dp - errorReserve
                ).coerceAtLeast(180.dp)
            }

            // Bottom-anchored rounded sheet card wrapping content cleanly with swipe-down-to-dismiss.
            Surface(
                shape = sheetShape,
                color = MaterialTheme.colorScheme.background,
                shadowElevation = 14.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(top = minTopPeek)
                    .graphicsLayer { translationY = dragOffsetPx }
                    .then(
                        if (isCompactHeight) {
                            Modifier.nestedScroll(sheetNestedScrollConnection)
                        } else {
                            Modifier.draggable(
                                state = sheetDraggableState,
                                orientation = Orientation.Vertical,
                                enabled = !showMoreSheet && !isDismissing,
                                onDragStarted = {
                                    if (!isDismissing) {
                                        settleJob?.cancel()
                                        settleJob = null
                                    }
                                },
                                onDragStopped = { velocity -> finishSheetDrag(velocity) }
                            )
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isCompactHeight) {
                                Modifier.verticalScroll(contentScrollState)
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 24.dp)
                        .padding(top = 8.dp)
                        .navigationBarsPadding()
                        .padding(bottom = if (isCompactHeight) 12.dp else 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Subtle drag handle pill reinforcing the sheet affordance and lowering header slightly.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isCompactHeight) {
                                    Modifier.draggable(
                                        state = sheetDraggableState,
                                        orientation = Orientation.Vertical,
                                        enabled = !showMoreSheet && !isDismissing,
                                        onDragStarted = {
                                            if (!isDismissing) {
                                                settleJob?.cancel()
                                                settleJob = null
                                            }
                                        },
                                        onDragStopped = { velocity -> finishSheetDrag(velocity) }
                                    )
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f))
                        )
                    }

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 6.dp))

                    // Minimalist Top Bar tightly paired with artwork below.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(
                            onClick = onCollapse,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = strings.collapse)
                        }
                        Text(
                            text = strings.nowPlaying,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalIconButton(
                            onClick = { showMoreSheet = true },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = strings.actions)
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 10.dp))

                    Surface(
                        shape = coverShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = subtleBorder,
                        modifier = Modifier
                            .size(artSide)
                            .graphicsLayer {
                                scaleX = coverScale
                                scaleY = coverScale
                            }
                    ) {
                        AnimatedContent(
                            targetState = track,
                            transitionSpec = {
                                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                    scaleIn(
                                        initialScale = 0.95f,
                                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                                    )).togetherWith(
                                    fadeOut(tween(140, easing = FastOutLinearInEasing)) +
                                        scaleOut(
                                            targetScale = 0.97f,
                                            animationSpec = tween(140, easing = FastOutLinearInEasing)
                                        )
                                )
                            },
                            contentKey = { it?.id },
                            label = "player_artwork_transition",
                            modifier = Modifier.fillMaxSize()
                        ) { animatedTrack ->
                            AmplyArtwork(
                                primaryUrl = animatedTrack?.artworkUrl,
                                fallbackUrl = null,
                                contentDescription = animatedTrack?.title,
                                preferLarge = true,
                                placeholderIconSize = 72.dp,
                                placeholderBackground = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 16.dp))

                    // Track Info, Timeline, Transport & compact Shuffle/Repeat with crisp even rhythm.
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 12.dp else 14.dp)
                    ) {
                    // Track Info + Like
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = track?.title ?: strings.nothingPlaying,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track?.artist ?: "—",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = activeAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = track != null) { openArtistProfile() }
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer {
                            scaleX = likePressScale
                            scaleY = likePressScale
                        }
                        .clickable(
                            interactionSource = likeInteraction,
                            indication = null,
                            role = Role.Button
                        ) {
                            AmplyHaptics.favorite(hapticsView, !isLiked)
                            onToggleLike()
                        }
                ) {
                    AnimatedContent(
                        targetState = isLiked,
                        transitionSpec = {
                            val enterSpring = if (targetState) {
                                spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
                            } else {
                                spring<Float>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                            }
                            val startScale = if (targetState) 0.60f else 0.78f
                            (fadeIn(tween(150)) + scaleIn(initialScale = startScale, animationSpec = enterSpring))
                                .togetherWith(
                                    fadeOut(tween(110)) + scaleOut(
                                        targetScale = 0.72f,
                                        animationSpec = tween(110, easing = FastOutLinearInEasing)
                                    )
                                )
                                .using(SizeTransform(clip = false))
                        },
                        label = "like_icon_transition"
                    ) { liked ->
                        Icon(
                            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (liked) strings.removeFromFavorites else strings.addToFavorites,
                            tint = likeContentColor,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            if (state.playbackError != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.playbackError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Zero-dead-zone Expressive Timeline + Timestamps
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AmplyExpressiveSeekBar(
                    progress = displayedFraction,
                    enabled = hasValidDuration,
                    isDragging = isDragging,
                    onDragStart = { frac ->
                        isDragging = true
                        dragFraction = frac
                    },
                    onDrag = { frac ->
                        dragFraction = frac
                    },
                    onDragEnd = { frac ->
                        val targetMs = (frac * safeDurationMs).toLong()
                        anchorPosMs = targetMs
                        anchorElapsedMs = SystemClock.elapsedRealtime()
                        smoothPosMs = targetMs
                        isDragging = false
                        onSeek(frac)
                    },
                    activeColor = activeAccent,
                    inactiveColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTime(displayedPosMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatTime(if (hasValidDuration) safeDurationMs else 0L),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Primary Transport Controls (Tighter spacing + spring press + M3 Expressive morph)
            val prevInteraction = remember { MutableInteractionSource() }
            val playInteraction = remember { MutableInteractionSource() }
            val nextInteraction = remember { MutableInteractionSource() }
            val prevPressed by prevInteraction.collectIsPressedAsState()
            val playPressed by playInteraction.collectIsPressedAsState()
            val nextPressed by nextInteraction.collectIsPressedAsState()
            val pressSpring = spring<Float>(
                dampingRatio = 0.72f,
                stiffness = Spring.StiffnessMediumLow
            )
            val prevScale by animateFloatAsState(if (prevPressed) 0.92f else 1f, pressSpring, label = "prev_scale")
            val playScale by animateFloatAsState(if (playPressed) 0.93f else 1f, pressSpring, label = "play_scale")
            val nextScale by animateFloatAsState(if (nextPressed) 0.92f else 1f, pressSpring, label = "next_scale")

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        AmplyHaptics.skip(hapticsView)
                        onPrevious()
                    },
                    interactionSource = prevInteraction,
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = subtleBorder,
                    modifier = Modifier
                        .weight(1f)
                        .height(62.dp)
                        .graphicsLayer { scaleX = prevScale; scaleY = prevScale }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = strings.previousLabel,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Surface(
                    onClick = {
                        AmplyHaptics.lightTap(hapticsView)
                        onTogglePlay()
                    },
                    interactionSource = playInteraction,
                    shape = RoundedCornerShape(playButtonCorner),
                    color = activeAccent,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .weight(1.38f)
                        .height(66.dp)
                        .graphicsLayer { scaleX = playScale; scaleY = playScale }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) strings.pauseLabel else strings.playLabel,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
                Surface(
                    onClick = {
                        AmplyHaptics.skip(hapticsView)
                        onNext()
                    },
                    interactionSource = nextInteraction,
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = subtleBorder,
                    modifier = Modifier
                        .weight(1f)
                        .height(62.dp)
                        .graphicsLayer { scaleX = nextScale; scaleY = nextScale }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = strings.nextLabel,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }

            // Secondary Controls: Compact wide M3 Expressive rounded tile with crisp vertical divider
            val shuffleDesc = if (shuffleEnabled) {
                strings.shuffleOnDesc
            } else {
                strings.shuffleOffDesc
            }
            val repeatDesc = when (state.repeatMode) {
                RepeatModeOption.OFF -> strings.repeatOffDesc
                RepeatModeOption.TWICE -> strings.repeatTwiceDesc
                RepeatModeOption.ALL -> strings.repeatAllDesc
            }
            val shuffleInteraction = remember { MutableInteractionSource() }
            val repeatInteraction = remember { MutableInteractionSource() }
            val shufflePressed by shuffleInteraction.collectIsPressedAsState()
            val repeatPressed by repeatInteraction.collectIsPressedAsState()
            val shuffleScale by animateFloatAsState(if (shufflePressed) 0.94f else 1f, pressSpring, label = "shuffle_scale")
            val repeatScale by animateFloatAsState(if (repeatPressed) 0.94f else 1f, pressSpring, label = "repeat_scale")

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = subtleBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            AmplyHaptics.lightTap(hapticsView)
                            onToggleShuffle()
                        },
                        interactionSource = shuffleInteraction,
                        shape = RoundedCornerShape(16.dp),
                        color = shuffleContainerColor,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .graphicsLayer { scaleX = shuffleScale; scaleY = shuffleScale }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = shuffleDesc,
                                tint = shuffleContentColor,
                                modifier = Modifier.size(21.dp)
                            )
                            if (shuffleEnabled) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 5.dp)
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(shuffleContentColor)
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(
                                MaterialTheme.colorScheme.outlineVariant.copy(
                                    alpha = if (isOled) 0.16f else 0.28f
                                )
                            )
                    )
                    Surface(
                        onClick = {
                            AmplyHaptics.lightTap(hapticsView)
                            onCycleRepeat()
                        },
                        interactionSource = repeatInteraction,
                        shape = RoundedCornerShape(16.dp),
                        color = repeatContainerColor,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .graphicsLayer { scaleX = repeatScale; scaleY = repeatScale }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatModeOption.TWICE) {
                                    Icons.Rounded.RepeatOne
                                } else {
                                    Icons.Rounded.Repeat
                                },
                                contentDescription = repeatDesc,
                                tint = repeatContentColor,
                                modifier = Modifier.size(21.dp)
                            )
                            if (repeatActive) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 5.dp)
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(repeatContentColor)
                                )
                            }
                        }
                    }
                }
            }
                    }
                }
            }
        }

    AmplyFloatingSheet(
        visible = showMoreSheet,
        onDismiss = { showMoreSheet = false },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (track != null) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = subtleBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SheetActionRow(Icons.Rounded.Person, strings.artistProfileSc) {
                            showMoreSheet = false
                            openArtistProfile()
                        }
                        if (trackActions != null) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.10f else 0.18f)
                            )
                            SheetActionRow(Icons.AutoMirrored.Rounded.PlaylistAdd, strings.addToPlaylist) {
                                showMoreSheet = false
                                trackActions.onAddToPlaylist(track)
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.10f else 0.18f)
                            )
                            SheetActionRow(Icons.Rounded.Album, strings.addToAlbum) {
                                showMoreSheet = false
                                trackActions.onAddToAlbum(track)
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.10f else 0.18f)
                            )
                            val isDownloaded = track.id in state.downloadedTrackIds
                            val isThisDownloading = track.id == state.downloadingTrackId
                            if (isDownloaded) {
                                SheetActionRow(
                                    icon = Icons.Rounded.OfflinePin,
                                    label = strings.downloaded,
                                    enabled = false,
                                    activeDisabled = true,
                                    iconTint = MaterialTheme.colorScheme.primary
                                ) {}
                            } else {
                                SheetActionRow(
                                    icon = Icons.Rounded.Download,
                                    label = if (isThisDownloading) strings.downloading else strings.download,
                                    enabled = !state.isDownloadingTrack,
                                    showSpinner = isThisDownloading
                                ) {
                                    trackActions.onDownload(track)
                                }
                                if (track.id == state.downloadErrorTrackId && !state.downloadErrorMessage.isNullOrBlank()) {
                                    Text(
                                        text = state.downloadErrorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 64.dp, end = 16.dp, bottom = 8.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.10f else 0.18f)
                        )
                        SheetActionRow(Icons.Rounded.Share, strings.share) {
                            showMoreSheet = false
                            shareTrack(context, track, strings.share)
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = subtleBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SheetActionRow(Icons.Rounded.Share, strings.share) {
                        showMoreSheet = false
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Amply")
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, strings.share)) }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = subtleBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                SheetActionRow(Icons.Rounded.Settings, strings.allSettingsAndCustomization) {
                    showMoreSheet = false
                    onCollapse()
                    onOpenSettings()
                }
            }
        }
    }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    showSpinner: Boolean = false,
    activeDisabled: Boolean = false,
    iconTint: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit
) {
    val showFullContrast = enabled || activeDisabled || showSpinner
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (showSpinner) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    val baseTint = iconTint ?: MaterialTheme.colorScheme.onSurfaceVariant
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (showFullContrast) baseTint else baseTint.copy(alpha = 0.5f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = if (showFullContrast) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            }
        )
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
