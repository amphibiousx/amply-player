package dev.amply.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.amply.player.model.AmplyArtistPlaylist
import dev.amply.player.model.AmplyArtistProfile
import dev.amply.player.model.AmplyProfileTab
import dev.amply.player.model.Track
import dev.amply.player.ui.components.AmplyArtwork
import dev.amply.player.ui.components.LocalTrackActionHandler
import dev.amply.player.ui.components.amplyIconImpulse
import dev.amply.player.ui.components.amplyPressScale
import dev.amply.player.ui.components.rememberIconImpulseTrigger
import dev.amply.player.ui.haptics.AmplyHaptics
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private enum class ProfileScreenMode { LOADING, ERROR, CONTENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmplyArtistProfileScreen(
    profile: AmplyArtistProfile?,
    isLoading: Boolean,
    errorMessage: String?,
    loadingMoreTabs: Set<AmplyProfileTab>,
    isOled: Boolean,
    onBack: () -> Unit,
    onRetryProfile: () -> Unit,
    onLoadMore: (AmplyProfileTab) -> Unit,
    onRetryTab: (AmplyProfileTab) -> Unit,
    onLoadLikesIfNeeded: () -> Unit = {},
    onRefreshArtworks: (List<Track>) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onOpenPlaylist: (AmplyArtistPlaylist) -> Unit,
    onToggleFollow: (AmplyArtistProfile) -> Unit = {},
    currentTrackId: String? = null,
    isPlaying: Boolean = false,
    onTogglePlayPause: () -> Unit = {},
    bottomBar: @Composable () -> Unit = {}
) {
    val hapticsView = LocalView.current
    var selectedTab by remember(profile?.id) { mutableStateOf(AmplyProfileTab.UPLOADS) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx().coerceAtLeast(1f) }
    val latestScreenWidthPx by rememberUpdatedState(screenWidthPx)
    val latestOnBack by rememberUpdatedState(onBack)

    // Zero-allocation drag offset during swipe-back; animate only on release/cancel.
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }

    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    val cardBorder: BorderStroke? = if (isOled) {
        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.14f))
    } else {
        null
    }

    LaunchedEffect(selectedTab, profile?.id) {
        listState.scrollToItem(0)
        if (selectedTab == AmplyProfileTab.LIKES && profile != null && !profile.likesLoaded) {
            onLoadLikesIfNeeded()
        }
    }

    // Deduplicate lists defensively so LazyColumn keys can never throw IllegalArgumentException.
    val uploads = remember(profile?.uploads) { profile?.uploads.orEmpty().distinctBy { it.id } }
    val playlists = remember(profile?.playlists) { profile?.playlists.orEmpty().distinctBy { it.id } }
    val reposts = remember(profile?.reposts) { profile?.reposts.orEmpty().distinctBy { it.id } }
    val likes = remember(profile?.likes) { profile?.likes.orEmpty().distinctBy { it.id } }

    LaunchedEffect(profile?.id, selectedTab, uploads.size, reposts.size, likes.size) {
        val currentTracks = when (selectedTab) {
            AmplyProfileTab.UPLOADS -> uploads
            AmplyProfileTab.REPOSTS -> reposts
            AmplyProfileTab.LIKES -> likes
            AmplyProfileTab.PLAYLISTS -> emptyList()
        }
        if (currentTracks.isNotEmpty()) {
            onRefreshArtworks(currentTracks)
        }
    }

    val currentTabNextHref = when (selectedTab) {
        AmplyProfileTab.UPLOADS -> profile?.uploadsNextHref
        AmplyProfileTab.PLAYLISTS -> profile?.playlistsNextHref
        AmplyProfileTab.REPOSTS -> profile?.repostsNextHref
        AmplyProfileTab.LIKES -> profile?.likesNextHref
    }
    val currentTabLoadingMore = selectedTab in loadingMoreTabs
    val currentTabError = when (selectedTab) {
        AmplyProfileTab.UPLOADS -> profile?.uploadsError
        AmplyProfileTab.PLAYLISTS -> profile?.playlistsError
        AmplyProfileTab.REPOSTS -> profile?.repostsError
        AmplyProfileTab.LIKES -> profile?.likesError
    }

    LaunchedEffect(listState, selectedTab, currentTabNextHref, currentTabLoadingMore, profile?.id) {
        if (profile == null || currentTabNextHref == null || currentTabLoadingMore) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, totalItems) ->
                if (totalItems > 0 && lastVisible >= totalItems - 6) {
                    onLoadMore(selectedTab)
                }
            }
    }

    val screenMode = when {
        isLoading && profile == null -> ProfileScreenMode.LOADING
        errorMessage != null && profile == null -> ProfileScreenMode.ERROR
        else -> ProfileScreenMode.CONTENT
    }
    val isHeaderScrolledPast by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }
    val topBarTitle = if (
        screenMode == ProfileScreenMode.CONTENT &&
        profile != null &&
        isHeaderScrolledPast
    ) {
        profile.username
            .trim()
            .removePrefix("@")
            .trim()
            .ifEmpty { profile.name }
    } else {
        strings.artistProfileTitle
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        val next = (dragOffsetPx + dragAmount).coerceAtLeast(0f)
                        if (dragAmount > 0f || dragOffsetPx > 0f) {
                            change.consume()
                            dragOffsetPx = next
                        }
                    },
                    onDragEnd = {
                        val width = latestScreenWidthPx
                        if (dragOffsetPx > width * 0.24f) {
                            scope.launch {
                                animate(
                                    initialValue = dragOffsetPx,
                                    targetValue = width,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                ) { value, _ -> dragOffsetPx = value }
                                latestOnBack()
                            }
                        } else {
                            scope.launch {
                                animate(
                                    initialValue = dragOffsetPx,
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ) { value, _ -> dragOffsetPx = value }
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            animate(
                                initialValue = dragOffsetPx,
                                targetValue = 0f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            ) { value, _ -> dragOffsetPx = value }
                        }
                    }
                )
            }
            .graphicsLayer {
                translationX = dragOffsetPx
            }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = bottomBar,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f)
                    ),
                    title = {
                        AnimatedContent(
                            targetState = topBarTitle,
                            transitionSpec = {
                                (fadeIn(tween(180)) + slideInVertically(tween(180)) { height -> height / 3 })
                                    .togetherWith(
                                        fadeOut(tween(140)) + slideOutVertically(tween(140)) { height -> -height / 3 }
                                    )
                                    .using(SizeTransform(clip = true))
                            },
                            label = "artist_topbar_title"
                        ) { titleText ->
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        val (backPulse, bumpBack) = rememberIconImpulseTrigger()
                        IconButton(
                            onClick = {
                                AmplyHaptics.lightTap(hapticsView)
                                bumpBack()
                                onBack()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.backToPlayer,
                                modifier = Modifier.amplyIconImpulse(backPulse, popScale = 1.06f, nudgeXDp = -2.5f)
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            AnimatedContent(
                targetState = screenMode,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(130)) },
                label = "artist_profile_mode"
            ) { mode ->
                when (mode) {
                    ProfileScreenMode.LOADING -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = strings.loadingArtistProfile,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    ProfileScreenMode.ERROR -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = strings.failedLoadProfile,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = onRetryProfile) {
                                Text(strings.retry)
                            }
                        }
                    }

                    ProfileScreenMode.CONTENT -> {
                        val activeProfile = profile ?: return@AnimatedContent
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = innerPadding.calculateTopPadding())
                                .consumeWindowInsets(innerPadding),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = innerPadding.calculateBottomPadding() + 16.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item(key = "header") {
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = cardBorder,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                border = BorderStroke(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (isOled) 0.10f else 0.18f)
                                                ),
                                                modifier = Modifier.size(72.dp)
                                            ) {
                                                AmplyArtwork(
                                                    primaryUrl = activeProfile.avatarUrl,
                                                    contentDescription = activeProfile.name,
                                                    preferLarge = true,
                                                    placeholderIcon = Icons.Rounded.Person,
                                                    placeholderIconSize = 34.dp,
                                                    placeholderBackground = MaterialTheme.colorScheme.secondaryContainer,
                                                    placeholderTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = activeProfile.name,
                                                        style = MaterialTheme.typography.headlineSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (activeProfile.isVerified) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Verified,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                val handle = activeProfile.username.trimStart('@')
                                                if (handle.isNotBlank()) {
                                                    Text(
                                                        text = "@$handle",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                val statsLine = if (activeProfile.followersCount > 0) {
                                                    strings.formatFollowersFull(activeProfile.followersCount)
                                                } else {
                                                    ""
                                                }
                                                if (statsLine.isNotBlank()) {
                                                    Text(
                                                        text = statsLine,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        if (activeProfile.bio.isNotBlank()) {
                                            Text(
                                                text = activeProfile.bio,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val followInteraction = remember { MutableInteractionSource() }
                                        AnimatedContent(
                                            targetState = activeProfile.isFollowing,
                                            transitionSpec = {
                                                (fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)))
                                                    .togetherWith(
                                                        fadeOut(tween(120)) + scaleOut(targetScale = 0.94f, animationSpec = tween(120))
                                                    )
                                            },
                                            label = "artist_follow_toggle"
                                        ) { isFollowing ->
                                            if (isFollowing) {
                                                OutlinedButton(
                                                    onClick = {
                                                        AmplyHaptics.lightTap(hapticsView)
                                                        onToggleFollow(activeProfile)
                                                    },
                                                    interactionSource = followInteraction,
                                                    shape = CircleShape,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .amplyPressScale(followInteraction, 0.965f)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            modifier = Modifier
                                                                .size(18.dp)
                                                                .amplyIconImpulse(activeProfile.isFollowing, popScale = 1.08f)
                                                        )
                                                        Text(strings.followingState, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                                    }
                                                }
                                            } else {
                                                Button(
                                                    onClick = {
                                                        AmplyHaptics.lightTap(hapticsView)
                                                        onToggleFollow(activeProfile)
                                                    },
                                                    interactionSource = followInteraction,
                                                    shape = CircleShape,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .amplyPressScale(followInteraction, 0.965f)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PersonAdd,
                                                            contentDescription = null,
                                                            modifier = Modifier
                                                                .size(18.dp)
                                                                .amplyIconImpulse(activeProfile.isFollowing, popScale = 1.08f)
                                                        )
                                                        Text(strings.follow, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "tabs") {
                                PrimaryScrollableTabRow(
                                    selectedTabIndex = selectedTab.ordinal,
                                    containerColor = MaterialTheme.colorScheme.background,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    edgePadding = 4.dp,
                                    divider = {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                                alpha = if (isOled) 0.14f else 0.24f
                                            )
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, bottom = 2.dp)
                                ) {
                                    AmplyProfileTab.entries.forEach { tab ->
                                        val isSelected = selectedTab == tab
                                        Tab(
                                            selected = isSelected,
                                            onClick = {
                                                AmplyHaptics.lightTap(hapticsView)
                                                selectedTab = tab
                                            },
                                            selectedContentColor = MaterialTheme.colorScheme.primary,
                                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            text = {
                                                val tabLabel = when (tab) {
                                                    AmplyProfileTab.UPLOADS -> strings.artistTabTracks
                                                    AmplyProfileTab.PLAYLISTS -> strings.artistTabPlaylists
                                                    AmplyProfileTab.REPOSTS -> strings.artistTabReposts
                                                    AmplyProfileTab.LIKES -> strings.artistTabLikes
                                                }
                                                Text(
                                                    text = tabLabel,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontSize = 13.sp,
                                                        letterSpacing = (-0.1).sp
                                                    ),
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                    modifier = Modifier.padding(horizontal = 4.dp)
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            when (selectedTab) {
                                AmplyProfileTab.UPLOADS -> {
                                    if (uploads.isEmpty()) {
                                        item(key = "uploads_state") {
                                            TabStateCard(
                                                isLoading = currentTabLoadingMore,
                                                message = currentTabError,
                                                isHardError = currentTabError?.startsWith("Не удалось") == true,
                                                emptyText = strings.artistNoUploads,
                                                cardBorder = cardBorder,
                                                modifier = Modifier.animateItem(
                                                    fadeInSpec = tween(180),
                                                    placementSpec = null,
                                                    fadeOutSpec = tween(120)
                                                ),
                                                onRetry = { onRetryTab(AmplyProfileTab.UPLOADS) }
                                            )
                                        }
                                    } else {
                                        items(
                                            items = uploads,
                                            key = { "u_${it.id}" },
                                            contentType = { "artist_track" }
                                        ) { track ->
                                            ArtistTrackRow(
                                                track = track,
                                                isCurrent = track.id == currentTrackId,
                                                isPlaying = isPlaying,
                                                fallbackAvatar = activeProfile.avatarUrl,
                                                cardBorder = cardBorder,
                                                onClick = { onPlayTrack(track) },
                                                onTogglePlayPause = onTogglePlayPause
                                            )
                                        }
                                    }
                                }

                                AmplyProfileTab.PLAYLISTS -> {
                                    if (playlists.isEmpty()) {
                                        item(key = "playlists_state") {
                                            TabStateCard(
                                                isLoading = currentTabLoadingMore,
                                                message = currentTabError,
                                                isHardError = currentTabError?.startsWith("Не удалось") == true,
                                                emptyText = strings.artistNoPlaylists,
                                                cardBorder = cardBorder,
                                                onRetry = { onRetryTab(AmplyProfileTab.PLAYLISTS) }
                                            )
                                        }
                                    } else {
                                        items(
                                            items = playlists,
                                            key = { "p_${it.id}" },
                                            contentType = { "artist_playlist" }
                                        ) { pl ->
                                            ArtistPlaylistRow(
                                                playlist = pl,
                                                fallbackAvatar = activeProfile.avatarUrl,
                                                cardBorder = cardBorder,
                                                onClick = { onOpenPlaylist(pl) }
                                            )
                                        }
                                    }
                                }

                                AmplyProfileTab.REPOSTS -> {
                                    if (reposts.isEmpty()) {
                                        item(key = "reposts_state") {
                                            TabStateCard(
                                                isLoading = currentTabLoadingMore,
                                                message = currentTabError,
                                                isHardError = currentTabError?.startsWith("Не удалось") == true,
                                                emptyText = strings.artistNoReposts,
                                                cardBorder = cardBorder,
                                                onRetry = { onRetryTab(AmplyProfileTab.REPOSTS) }
                                            )
                                        }
                                    } else {
                                        items(
                                            items = reposts,
                                            key = { "r_${it.id}" },
                                            contentType = { "artist_track" }
                                        ) { track ->
                                            ArtistTrackRow(
                                                track = track,
                                                isCurrent = track.id == currentTrackId,
                                                isPlaying = isPlaying,
                                                fallbackAvatar = activeProfile.avatarUrl,
                                                cardBorder = cardBorder,
                                                onClick = { onPlayTrack(track) },
                                                onTogglePlayPause = onTogglePlayPause
                                            )
                                        }
                                    }
                                }

                                AmplyProfileTab.LIKES -> {
                                    if (likes.isEmpty()) {
                                        item(key = "likes_state") {
                                            val showInitialLoader = currentTabLoadingMore ||
                                                (!activeProfile.likesLoaded && currentTabError == null)
                                            val calmMessage = when {
                                                currentTabError != null -> currentTabError
                                                activeProfile.likesHidden -> strings.artistLikesHidden
                                                else -> null
                                            }
                                            TabStateCard(
                                                isLoading = showInitialLoader,
                                                message = calmMessage,
                                                isHardError = currentTabError != null,
                                                emptyText = strings.artistNoLikes,
                                                cardBorder = cardBorder,
                                                modifier = Modifier.animateItem(
                                                    fadeInSpec = tween(180),
                                                    placementSpec = null,
                                                    fadeOutSpec = tween(120)
                                                ),
                                                onRetry = { onRetryTab(AmplyProfileTab.LIKES) }
                                            )
                                        }
                                    } else {
                                        items(
                                            items = likes,
                                            key = { "l_${it.id}" },
                                            contentType = { "artist_track" }
                                        ) { track ->
                                            ArtistTrackRow(
                                                track = track,
                                                isCurrent = track.id == currentTrackId,
                                                isPlaying = isPlaying,
                                                fallbackAvatar = activeProfile.avatarUrl,
                                                cardBorder = cardBorder,
                                                onClick = { onPlayTrack(track) },
                                                onTogglePlayPause = onTogglePlayPause
                                            )
                                        }
                                    }
                                }
                            }

                            val hasItems = when (selectedTab) {
                                AmplyProfileTab.UPLOADS -> uploads.isNotEmpty()
                                AmplyProfileTab.PLAYLISTS -> playlists.isNotEmpty()
                                AmplyProfileTab.REPOSTS -> reposts.isNotEmpty()
                                AmplyProfileTab.LIKES -> likes.isNotEmpty()
                            }
                            if (hasItems && currentTabLoadingMore) {
                                item(key = "loading_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    }
                                }
                            } else if (hasItems && currentTabError != null) {
                                item(key = "tab_error_footer") {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = currentTabError,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = {
                                                    if (currentTabNextHref != null) {
                                                        onLoadMore(selectedTab)
                                                    } else {
                                                        onRetryTab(selectedTab)
                                                    }
                                                }
                                            ) {
                                                Text(strings.retry)
                                            }
                                        }
                                    }
                                }
                            } else if (hasItems && currentTabNextHref != null) {
                                item(key = "load_more_btn") {
                                    OutlinedButton(
                                        onClick = { onLoadMore(selectedTab) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Text(strings.loadMore)
                                    }
                                }
                            }

                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabStateCard(
    isLoading: Boolean,
    message: String?,
    isHardError: Boolean,
    emptyText: String,
    cardBorder: BorderStroke?,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit
) {
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = cardBorder,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                    Text(
                        text = strings.loadingData,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                message != null -> {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isHardError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isHardError) {
                        Button(onClick = onRetry) { Text(strings.retry) }
                    } else {
                        OutlinedButton(onClick = onRetry) { Text(strings.checkAgain) }
                    }
                }
                else -> {
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistTrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    fallbackAvatar: String?,
    cardBorder: BorderStroke?,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit
) {
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    val trackActions = LocalTrackActionHandler.current
    val haptics = LocalHapticFeedback.current

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (trackActions != null) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        trackActions.onOpenTrackMenu(track)
                    }
                } else {
                    null
                }
            )
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .requiredSize(48.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                AmplyArtwork(
                    primaryUrl = track.artworkUrl,
                    fallbackUrl = fallbackAvatar,
                    contentDescription = track.title,
                    preferLarge = false,
                    contentScale = ContentScale.Crop,
                    placeholderBackground = MaterialTheme.colorScheme.surfaceContainerHigh,
                    placeholderTint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = if (track.isUnavailable) 0.62f else 1f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusSuffix = when {
                    !track.isUnavailable -> ""
                    track.unavailableReason == "geo" -> " • ${strings.trackGeoBlockedLabel}"
                    track.unavailableReason == "preview" -> " • ${strings.trackPreviewOnlyLabel}"
                    else -> " • ${strings.trackUnavailableLabel}"
                }
                Text(
                    text = "${track.artist}$statusSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = (if (track.isUnavailable) 0.62f else 1f) * 0.76f
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (isCurrent) {
                    val hapticsView = LocalView.current
                    val playInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            AmplyHaptics.lightTap(hapticsView)
                            onTogglePlayPause()
                        },
                        interactionSource = playInteraction,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .size(30.dp)
                            .amplyPressScale(playInteraction, 0.90f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AnimatedContent(
                                targetState = isPlaying,
                                transitionSpec = {
                                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.92f, animationSpec = tween(150)))
                                        .togetherWith(
                                            fadeOut(tween(110)) + scaleOut(targetScale = 0.94f, animationSpec = tween(110))
                                        )
                                },
                                label = "artist_track_play_state"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) strings.pauseLabel else strings.playLabel,
                                    modifier = Modifier
                                        .size(17.dp)
                                        .amplyIconImpulse(isPlaying, popScale = 1.07f)
                                )
                            }
                        }
                    }
                }
                if (trackActions != null) {
                    val (menuPulse, bumpMenu) = rememberIconImpulseTrigger()
                    IconButton(
                        onClick = {
                            bumpMenu()
                            trackActions.onOpenTrackMenu(track)
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = strings.trackActions,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                            modifier = Modifier
                                .size(19.dp)
                                .amplyIconImpulse(menuPulse, popScale = 1.07f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistPlaylistRow(
    playlist: AmplyArtistPlaylist,
    fallbackAvatar: String?,
    cardBorder: BorderStroke?,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .requiredSize(48.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                AmplyArtwork(
                    primaryUrl = playlist.artworkUrl,
                    fallbackUrl = fallbackAvatar,
                    contentDescription = playlist.title,
                    preferLarge = false,
                    contentScale = ContentScale.Crop,
                    placeholderIcon = Icons.Rounded.Album,
                    placeholderBackground = MaterialTheme.colorScheme.surfaceContainerHigh,
                    placeholderTint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

