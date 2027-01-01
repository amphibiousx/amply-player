package dev.amply.player.ui.screens

import androidx.compose.ui.unit.sp

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.amply.player.i18n.AmplyStrings
import dev.amply.player.i18n.LocalAmplyStrings
import dev.amply.player.model.SessionStatus
import dev.amply.player.model.SortConfig
import dev.amply.player.model.SortDirection
import dev.amply.player.model.SortScreenType
import dev.amply.player.model.SoundCloudAlbumSummary
import dev.amply.player.model.Track
import dev.amply.player.model.TrackSortOption
import dev.amply.player.model.UserAlbum
import dev.amply.player.model.sortTracks
import dev.amply.player.player.AmplyThemeMode
import dev.amply.player.player.AmplyUiState
import dev.amply.player.ui.components.AmplyArtwork
import dev.amply.player.ui.components.AmplySortBottomSheet
import dev.amply.player.ui.components.LocalTrackActionHandler
import dev.amply.player.ui.components.TrackActionHandler
import dev.amply.player.ui.components.TrackCollectionContext
import dev.amply.player.ui.components.TrackRow
import dev.amply.player.ui.components.amplyIconImpulse
import dev.amply.player.ui.components.amplyPressScale
import dev.amply.player.ui.components.rememberIconImpulseTrigger
import kotlinx.coroutines.launch

enum class LibrarySection {
    RECENT,
    FAVORITES,
    PLAYLISTS,
    ALBUMS,
    SUBSCRIPTIONS,
    UPLOADS
}

private fun LibrarySection.localizedTitle(s: AmplyStrings): String = when (this) {
    LibrarySection.RECENT -> s.sectionRecent
    LibrarySection.FAVORITES -> s.sectionFavorites
    LibrarySection.PLAYLISTS -> s.sectionPlaylists
    LibrarySection.ALBUMS -> s.sectionAlbums
    LibrarySection.SUBSCRIPTIONS -> s.sectionFollowing
    LibrarySection.UPLOADS -> s.sectionUploads
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: AmplyUiState,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onCreateAlbum: (String, String, Boolean) -> Unit,
    onRequestCreate: (Boolean) -> Unit = { _ -> },
    @Suppress("UNUSED_PARAMETER")
    onOpenStats: () -> Unit,
    onGoToSearch: () -> Unit,
    onGoToSearchWithFilter: (Int) -> Unit = { _ -> onGoToSearch() },
    onOpenArtistProfile: (String, String, List<Track>) -> Unit = { _, _, _ -> },
    onRefreshArtistAvatars: (List<String>) -> Unit = {},
    openSection: LibrarySection? = null,
    onOpenSectionChange: (LibrarySection?) -> Unit = {},
    openAlbumId: String? = null,
    onOpenAlbumChange: (String?) -> Unit = {},
    onRemoveTrackFromAlbum: (String, Track) -> Unit = { _, _ -> },
    onOpenAlbumMenu: (UserAlbum) -> Unit = {},
    onToggleCollectionPlayback: (String, List<Track>) -> Unit = { _, tracks -> tracks.firstOrNull()?.let { onPlayTrack(it, tracks) } },
    onPlayTrackInCollection: (String, Track, List<Track>) -> Unit = { _, track, tracks -> onPlayTrack(track, tracks) },
    onHydrateAlbum: (String) -> Unit = {},
    onToggleFollowArtist: (String, String) -> Unit = { _, _ -> },
    onClearHistory: () -> Unit = {},
    onUpdateSortConfig: (SortScreenType, SortConfig) -> Unit = { _, _ -> },
    onShuffleCollection: (String, List<Track>) -> Unit = { _, tracks ->
        val shuffled = tracks.shuffled()
        shuffled.firstOrNull()?.let { onPlayTrack(it, shuffled) }
    },
    onDownloadAll: (List<Track>) -> Unit = {},
    onCancelBatchDownload: () -> Unit = {},
    onDismissBatchDownloadStatus: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER")
    onOpenAccount: () -> Unit = {}
) {
    val strings = LocalAmplyStrings.current
    var displayedSection by remember { mutableStateOf(openSection ?: LibrarySection.RECENT) }
    var displayedAlbumId by remember { mutableStateOf(openAlbumId) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var activeSortScreen by remember { mutableStateOf<SortScreenType?>(null) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx().coerceAtLeast(1f) }
    val latestScreenWidthPx by rememberUpdatedState(screenWidthPx)
    val latestOnCloseSection by rememberUpdatedState { onOpenSectionChange(null) }
    val latestOnCloseAlbum by rememberUpdatedState { onOpenAlbumChange(null) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var albumDragOffsetPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(openSection) {
        if (openSection != null) {
            displayedSection = openSection
            dragOffsetPx = 0f
        }
    }
    LaunchedEffect(openAlbumId) {
        if (openAlbumId != null) {
            displayedAlbumId = openAlbumId
            albumDragOffsetPx = 0f
        }
    }

    val isOled = state.themeMode == AmplyThemeMode.OLED
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow
    val outlineVariantColor = MaterialTheme.colorScheme.outlineVariant
    // Hairline 0.5dp border strictly in OLED mode to gently define elevated surfaces against true black.
    val cardBorder: BorderStroke? = remember(isOled, outlineVariantColor) {
        if (isOled) {
            BorderStroke(0.5.dp, outlineVariantColor.copy(alpha = 0.20f))
        } else {
            null
        }
    }
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.12f else 0.20f)
    val previewDividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.09f else 0.16f)
    val sectionShape = GroupedCardSingle26

    val favoritesSortConfig = state.sortConfigFor(SortScreenType.FAVORITES)
    val playlistSortConfig = state.sortConfigFor(SortScreenType.PLAYLIST)
    val albumSortConfig = state.sortConfigFor(SortScreenType.ALBUM)

    val recentTracks = remember(state.recentlyPlayed) {
        state.recentlyPlayed.distinctBy { it.id }
    }
    val favoriteTracks = remember(state.favoriteTrackIds, state.allKnownTracks, state.favoriteLikedAt) {
        sortTracks(
            tracks = state.favoriteTrackIds.mapNotNull { state.allKnownTracks[it] },
            config = SortConfig(TrackSortOption.DATE_ADDED, SortDirection.DESC),
            timestampsMs = state.favoriteLikedAt
        )
    }
    val sortedFavoriteTracks = remember(favoriteTracks, favoritesSortConfig, state.favoriteLikedAt) {
        if (favoritesSortConfig.option == TrackSortOption.DATE_ADDED &&
            favoritesSortConfig.direction == SortDirection.DESC
        ) {
            favoriteTracks
        } else {
            sortTracks(favoriteTracks, favoritesSortConfig, state.favoriteLikedAt)
        }
    }
    val albums = remember(state.albums) {
        state.albums.distinctBy { it.id }
    }
    val userPlaylists = remember(albums) {
        albums.filter { !it.isAlbum }
    }
    val localAlbums = remember(albums) {
        albums.filter { it.isAlbum }
    }
    val syncedAlbums = remember(state.syncedAlbums) {
        state.syncedAlbums.distinctBy { it.id }
    }
    val totalAlbumsCount = localAlbums.size + syncedAlbums.size
    val uploadedTracks = remember(state.downloadedTrackIds, state.uploadedTrackIds, state.allKnownTracks) {
        (state.downloadedTracks + state.uploadedTracks).distinctBy { it.id }
    }
    val offlineTracks = remember(state.allKnownTracks) {
        state.allKnownTracks.values.filter { !it.isFromNetwork && it.transcodingUrl.isNotBlank() }
    }
    // Strictly show ONLY artists the user has actually followed (never mix in listening history).
    val subscriptionArtists = remember(state.followingArtists, state.unfollowedArtists) {
        state.followingArtists
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase() !in state.unfollowedArtists }
            .distinct()
    }
    val subscriptionRows = remember(subscriptionArtists) { subscriptionArtists.chunked(2) }
    val openAlbumAction: (String) -> Unit = { albumId ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        displayedAlbumId = albumId
        albumDragOffsetPx = 0f
        onOpenAlbumChange(albumId)
    }
    val knownTrackByArtist = remember(state.allKnownTracks, recentTracks, state.queue) {
        buildMap<String, Track> {
            state.queue.forEach { putIfAbsent(it.artist.trim().lowercase(), it) }
            recentTracks.forEach { putIfAbsent(it.artist.trim().lowercase(), it) }
            state.allKnownTracks.values.forEach { putIfAbsent(it.artist.trim().lowercase(), it) }
        }
    }

    LaunchedEffect(subscriptionArtists) {
        if (subscriptionArtists.isNotEmpty()) {
            onRefreshArtistAvatars(subscriptionArtists)
        }
    }

    val openLibrarySection: (LibrarySection) -> Unit = { section ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        displayedSection = section
        dragOffsetPx = 0f
        onOpenSectionChange(section)
    }

    val sectionEnterSpec = tween<IntOffset>(
        durationMillis = dev.amply.player.ui.components.AmplyEnterDurationMs,
        easing = FastOutSlowInEasing
    )
    val sectionExitSpec = tween<IntOffset>(
        durationMillis = dev.amply.player.ui.components.AmplyExitDurationMs,
        easing = FastOutLinearInEasing
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Main vertical library feed (stays mounted underneath to preserve scroll position)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 1. Недавно звучало / Recently played
            item(key = "section_recent") {
                val preview = remember(recentTracks) { recentTracks.take(3) }
                LibrarySectionTile(
                    title = LibrarySection.RECENT.localizedTitle(strings),
                    icon = Icons.Rounded.History,
                    cardColor = cardColor,
                    cardBorder = cardBorder,
                    shape = sectionShape,
                    onOpen = { openLibrarySection(LibrarySection.RECENT) }
                ) {
                    if (preview.isEmpty()) {
                        Text(
                            text = strings.emptyRecentPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            preview.forEachIndexed { index, track ->
                                LibraryPreviewTrackRow(
                                    track = track,
                                    onClick = { onPlayTrack(track, recentTracks) }
                                )
                                if (index < preview.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = previewDividerColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Избранное / Your likes
            item(key = "section_favorites") {
                val preview = remember(favoriteTracks) { favoriteTracks.take(3) }
                LibrarySectionTile(
                    title = LibrarySection.FAVORITES.localizedTitle(strings),
                    icon = Icons.Rounded.Favorite,
                    cardColor = cardColor,
                    cardBorder = cardBorder,
                    shape = sectionShape,
                    onOpen = { openLibrarySection(LibrarySection.FAVORITES) }
                ) {
                    if (preview.isEmpty()) {
                        Text(
                            text = strings.emptyFavoritesPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            preview.forEachIndexed { index, track ->
                                LibraryPreviewTrackRow(
                                    track = track,
                                    onClick = { onPlayTrackInCollection("favorites", track, favoriteTracks) }
                                )
                                if (index < preview.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = previewDividerColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Плейлисты / Playlists
            item(key = "section_playlists") {
                val preview = remember(userPlaylists) { userPlaylists.take(3) }
                LibrarySectionTile(
                    title = LibrarySection.PLAYLISTS.localizedTitle(strings),
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    cardColor = cardColor,
                    cardBorder = cardBorder,
                    shape = sectionShape,
                    onOpen = { openLibrarySection(LibrarySection.PLAYLISTS) }
                ) {
                    if (preview.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.emptyPlaylistsPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.size(12.dp))
                            val emptyCreateInteraction = remember { MutableInteractionSource() }
                            Surface(
                                onClick = { onRequestCreate(false) },
                                interactionSource = emptyCreateInteraction,
                                shape = CircleShape,
                                color = Color.Transparent,
                                border = BorderStroke(
                                    width = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.30f else 0.44f)
                                ),
                                modifier = Modifier.amplyPressScale(emptyCreateInteraction, 0.96f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = strings.createPlus,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            preview.forEachIndexed { index, album ->
                                val fallbackCover = album.trackIds.firstNotNullOfOrNull { tid ->
                                    state.allKnownTracks[tid]?.artworkUrl?.takeIf { it.isNotBlank() }
                                }.orEmpty()
                                LibraryPreviewAlbumRow(
                                    album = album,
                                    coverUrl = album.artworkUrl.ifBlank { fallbackCover },
                                    onClick = { openAlbumAction(album.id) },
                                    onMenuClick = { onOpenAlbumMenu(album) }
                                )
                                if (index < preview.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = previewDividerColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Альбомы / Albums
            item(key = "section_albums") {
                val localPreview = remember(localAlbums) { localAlbums.take(3) }
                val scPreview = remember(syncedAlbums, localPreview) {
                    syncedAlbums.take((3 - localPreview.size).coerceAtLeast(0))
                }
                LibrarySectionTile(
                    title = LibrarySection.ALBUMS.localizedTitle(strings),
                    icon = Icons.Rounded.Album,
                    cardColor = cardColor,
                    cardBorder = cardBorder,
                    shape = sectionShape,
                    onOpen = { openLibrarySection(LibrarySection.ALBUMS) }
                ) {
                    if (localPreview.isEmpty() && scPreview.isEmpty()) {
                        Text(
                            text = strings.emptyAlbumsPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val totalPreviewCount = localPreview.size + scPreview.size
                            localPreview.forEachIndexed { index, album ->
                                val fallbackCover = album.trackIds.firstNotNullOfOrNull { tid ->
                                    state.allKnownTracks[tid]?.artworkUrl?.takeIf { it.isNotBlank() }
                                }.orEmpty()
                                LibraryPreviewAlbumRow(
                                    album = album,
                                    coverUrl = album.artworkUrl.ifBlank { fallbackCover },
                                    onClick = { openAlbumAction(album.id) },
                                    onMenuClick = { onOpenAlbumMenu(album) }
                                )
                                if (index < totalPreviewCount - 1) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = previewDividerColor
                                    )
                                }
                            }
                            scPreview.forEachIndexed { index, scAlbum ->
                                LibraryPreviewSoundCloudAlbumRow(
                                    album = scAlbum,
                                    onClick = { openAlbumAction("sc_album_${scAlbum.id}") }
                                )
                                if (localPreview.size + index < totalPreviewCount - 1) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = previewDividerColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Подписки / Following
            item(key = "section_subscriptions") {
                LibrarySectionTile(
                    title = LibrarySection.SUBSCRIPTIONS.localizedTitle(strings),
                    icon = Icons.Rounded.Person,
                    cardColor = cardColor,
                    cardBorder = cardBorder,
                    shape = sectionShape,
                    onOpen = { openLibrarySection(LibrarySection.SUBSCRIPTIONS) }
                ) {
                    if (subscriptionArtists.isEmpty()) {
                        Text(
                            text = strings.emptyFollowingPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    } else {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(
                                items = subscriptionArtists,
                                key = { "sub_home_$it" },
                                contentType = { "home_subscription" }
                            ) { artist ->
                                val knownTrack = knownTrackByArtist[artist.lowercase()]
                                val avatarPrimary = state.resolveArtistAvatar(artist, knownTrack?.artistId.orEmpty())
                                Surface(
                                    onClick = {
                                        onOpenArtistProfile(
                                            artist,
                                            knownTrack?.permalinkUrl.orEmpty(),
                                            state.queue
                                        )
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color.Transparent
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .widthIn(min = 72.dp, max = 104.dp)
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = if (isOled) 0.10f else 0.18f)
                                            ),
                                            modifier = Modifier.size(56.dp)
                                        ) {
                                            AmplyArtwork(
                                                primaryUrl = avatarPrimary,
                                                fallbackUrl = null,
                                                contentDescription = artist,
                                                preferLarge = false,
                                                placeholderBackground = MaterialTheme.colorScheme.primaryContainer,
                                                placeholderTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                placeholderContent = {
                                                    Text(
                                                        text = artist.first().uppercaseChar().toString(),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                },
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = artist,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (offlineTracks.isNotEmpty()) {
                item(key = "offline_pill") {
                    Surface(
                        onClick = { onPlayTrack(offlineTracks.first(), offlineTracks) },
                        shape = RoundedCornerShape(24.dp),
                        color = cardColor,
                        border = cardBorder,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OfflinePin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = strings.availableOffline,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // 6. Загрузки / Your uploads — always at the very bottom
            item(key = "section_uploads") {
                val preview = remember(uploadedTracks) { uploadedTracks.take(3) }
                LibrarySectionTile(
                    title = LibrarySection.UPLOADS.localizedTitle(strings),
                    icon = Icons.Rounded.CloudUpload,
                    cardColor = cardColor,
                    cardBorder = cardBorder,
                    shape = sectionShape,
                    onOpen = { openLibrarySection(LibrarySection.UPLOADS) }
                ) {
                    val activeDownloadTrack = state.downloadingTrackId?.let { id -> state.allKnownTracks[id] }
                    if (activeDownloadTrack != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${strings.downloading} ${activeDownloadTrack.title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (preview.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                    if (preview.isEmpty() && activeDownloadTrack == null) {
                        Text(
                            text = when {
                                !state.account.isLoggedIn -> strings.emptyUploadsGuestSub
                                state.sessionStatus == SessionStatus.EXPIRED -> strings.emptyUploadsExpiredSub
                                else -> strings.emptyUploadsPreview
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    } else if (preview.isNotEmpty()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            preview.forEachIndexed { index, track ->
                                LibraryPreviewTrackRow(
                                    track = track,
                                    onClick = { onPlayTrack(track, uploadedTracks) }
                                )
                                if (index < preview.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = previewDividerColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Full section screen overlay with horizontal slide animation & swipe-back gesture
        AnimatedVisibility(
            visible = openSection != null,
            enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = sectionEnterSpec),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = sectionExitSpec),
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .zIndex(1f)
        ) {
            val section = openSection ?: displayedSection
            val listState = rememberLazyListState()
            LaunchedEffect(section) {
                listState.scrollToItem(0)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(section) {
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
                                        latestOnCloseSection()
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
                    .graphicsLayer { translationX = dragOffsetPx }
                    .background(MaterialTheme.colorScheme.background)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Section header with back button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { onOpenSectionChange(null) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.backToLibrary,
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f)
                            )
                        }
                        Text(
                            text = section.localizedTitle(strings),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.94f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (section == LibrarySection.RECENT && recentTracks.isNotEmpty()) {
                            val (trashPulse, bumpTrash) = rememberIconImpulseTrigger()
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    bumpTrash()
                                    showClearHistoryDialog = true
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = strings.clearHistoryDesc,
                                    tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                                    modifier = Modifier.amplyIconImpulse(trashPulse, popScale = 1.07f)
                                )
                            }
                        }
                        if (section == LibrarySection.FAVORITES && favoriteTracks.isNotEmpty()) {
                            CompositionLocalProvider(
                                LocalMinimumInteractiveComponentSize provides Dp.Unspecified
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val actionButtonSize = 30.dp
                                    val actionIconSize = 19.dp
                                    val downloadInteraction = remember { MutableInteractionSource() }
                                    val (downloadPulse, bumpDownload) = rememberIconImpulseTrigger()
                                    val downloadPressed by downloadInteraction.collectIsPressedAsState()
                                    val downloadContainer by animateColorAsState(
                                        targetValue = if (downloadPressed) {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        } else {
                                            Color.Transparent
                                        },
                                        animationSpec = tween(durationMillis = 160),
                                        label = "fav_download_container"
                                    )
                                    val dlTooltip = if (state.isBatchDownloading) {
                                        strings.cancelDownloadDesc
                                    } else {
                                        strings.downloadAllLabel
                                    }
                                    AmplyTooltipIconButton(
                                        tooltipText = dlTooltip,
                                        contentDescription = dlTooltip,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            bumpDownload()
                                            if (state.isBatchDownloading) {
                                                onCancelBatchDownload()
                                            } else {
                                                onDownloadAll(sortedFavoriteTracks)
                                            }
                                        },
                                        icon = if (state.isBatchDownloading) {
                                            Icons.Rounded.Close
                                        } else {
                                            Icons.Rounded.Download
                                        },
                                        containerColor = downloadContainer,
                                        contentColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                        buttonSize = actionButtonSize,
                                        iconSize = actionIconSize,
                                        interactionSource = downloadInteraction,
                                        iconModifier = Modifier.amplyIconImpulse(
                                            triggerKey = downloadPulse,
                                            popScale = 1.07f,
                                            nudgeYDp = 2f
                                        ),
                                        iconContent = if (state.isBatchDownloading) {
                                            {
                                                Box(
                                                    modifier = Modifier.requiredSize(actionButtonSize),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(22.dp),
                                                        strokeWidth = 2.dp,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = strings.cancelDownloadDesc,
                                                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            null
                                        }
                                    )

                                    val shuffleInteraction = remember { MutableInteractionSource() }
                                    val (shufflePulse, bumpShuffle) = rememberIconImpulseTrigger()
                                    val shufflePressed by shuffleInteraction.collectIsPressedAsState()
                                    val isFavoritesShuffleActive = state.isShuffleEnabled && state.activeCollectionId == "favorites"
                                    val shuffleLit = shufflePressed || isFavoritesShuffleActive
                                    val shuffleContainer by animateColorAsState(
                                        targetValue = if (shuffleLit) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        },
                                        animationSpec = tween(durationMillis = 200),
                                        label = "fav_shuffle_container"
                                    )
                                    val shuffleContent by animateColorAsState(
                                        targetValue = if (shuffleLit) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f)
                                        },
                                        animationSpec = tween(durationMillis = 200),
                                        label = "fav_shuffle_content"
                                    )
                                    AmplyTooltipIconButton(
                                        tooltipText = if (isFavoritesShuffleActive) strings.shuffleOnDesc else strings.shuffleOffDesc,
                                        contentDescription = if (isFavoritesShuffleActive) strings.shuffleOnDesc else strings.shuffleOffDesc,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            bumpShuffle()
                                            onShuffleCollection("favorites", sortedFavoriteTracks)
                                        },
                                        icon = Icons.Rounded.Shuffle,
                                        containerColor = shuffleContainer,
                                        contentColor = shuffleContent,
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                        buttonSize = actionButtonSize,
                                        iconSize = actionIconSize,
                                        interactionSource = shuffleInteraction,
                                        iconModifier = Modifier.amplyIconImpulse(
                                            triggerKey = shufflePulse,
                                            popScale = 1.08f
                                        )
                                    )

                                    val (sortPulse, bumpSort) = rememberIconImpulseTrigger()
                                    AmplyTooltipIconButton(
                                        tooltipText = strings.sortDesc,
                                        contentDescription = strings.sortDesc,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            bumpSort()
                                            activeSortScreen = SortScreenType.FAVORITES
                                        },
                                        icon = Icons.AutoMirrored.Rounded.Sort,
                                        containerColor = Color.Transparent,
                                        contentColor = if (favoritesSortConfig != SortConfig()) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f)
                                        },
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                        buttonSize = actionButtonSize,
                                        iconSize = actionIconSize,
                                        iconModifier = Modifier.amplyIconImpulse(
                                            triggerKey = sortPulse,
                                            popScale = 1.07f
                                        )
                                    )
                                }
                            }
                        }
                        val showHeaderCreate = when (section) {
                            LibrarySection.PLAYLISTS -> userPlaylists.isNotEmpty()
                            LibrarySection.ALBUMS -> totalAlbumsCount > 0
                            else -> false
                        }
                        if (showHeaderCreate) {
                            Spacer(modifier = Modifier.size(6.dp))
                            val headerCreateInteraction = remember { MutableInteractionSource() }
                            val (createPulse, bumpCreate) = rememberIconImpulseTrigger()
                            Surface(
                                onClick = {
                                    bumpCreate()
                                    onRequestCreate(section == LibrarySection.ALBUMS)
                                },
                                interactionSource = headerCreateInteraction,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.amplyPressScale(headerCreateInteraction, 0.95f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = if (section == LibrarySection.ALBUMS) strings.createAlbum else strings.createPlaylist,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .amplyIconImpulse(createPulse, popScale = 1.08f),
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f)
                                    )
                                    Text(
                                        text = strings.create,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f)
                                    )
                                }
                            }
                        }
                    }

                    val sectionVerticalGap = when (section) {
                        LibrarySection.RECENT,
                        LibrarySection.FAVORITES,
                        LibrarySection.UPLOADS -> 0.dp
                        LibrarySection.PLAYLISTS,
                        LibrarySection.ALBUMS,
                        LibrarySection.SUBSCRIPTIONS -> 12.dp
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(sectionVerticalGap)
                    ) {
                        when (section) {
                            LibrarySection.RECENT -> {
                                if (recentTracks.isEmpty()) {
                                    item(key = "full_recent_empty") {
                                        Surface(
                                            shape = sectionShape,
                                            color = cardColor,
                                            border = cardBorder,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 18.dp, vertical = 18.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.History,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = strings.emptyRecentTitle,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = strings.emptyRecentSub,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    itemsIndexed(
                                        items = recentTracks,
                                        key = { _, track -> "full_recent_${track.id}" },
                                        contentType = { _, _ -> "track_row" }
                                    ) { index, track ->
                                        Surface(
                                            shape = groupedCardShape(index, recentTracks.size, 26.dp),
                                            color = cardColor,
                                            border = cardBorder,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                        ) {
                                            Column {
                                                if (index == 0) Spacer(modifier = Modifier.height(6.dp))
                                                TrackRow(
                                                    track = track,
                                                    isLiked = track.id in state.favoriteTrackIds,
                                                    isCurrent = state.currentTrack?.id == track.id,
                                                    onClick = { onPlayTrack(track, recentTracks) },
                                                    onToggleLike = { onToggleLike(track) },
                                                    showLikeButton = false,
                                                    trailingEndPadding = 8.dp,
                                                    isDownloading = track.id == state.downloadingTrackId,
                                                    isDownloaded = track.id in state.downloadedTrackIds
                                                )
                                                if (index < recentTracks.lastIndex) {
                                                    HorizontalDivider(
                                                        modifier = Modifier.padding(horizontal = 16.dp),
                                                        color = dividerColor
                                                    )
                                                } else {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            LibrarySection.FAVORITES -> {
                                if (sortedFavoriteTracks.isEmpty()) {
                                    item(key = "full_favs_empty") {
                                        SectionEmptyCard(
                                            icon = Icons.Rounded.Favorite,
                                            title = strings.emptyFavoritesTitle,
                                            subtitle = strings.emptyFavoritesSub,
                                            cardColor = cardColor,
                                            cardBorder = cardBorder,
                                            shape = sectionShape
                                        )
                                    }
                                } else {
                                    if (state.isBatchDownloading || state.batchDownloadStatus != null) {
                                        item(key = "full_favs_download_status") {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp)
                                                    .padding(bottom = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                AnimatedVisibility(visible = state.isBatchDownloading) {
                                                    val total = state.batchDownloadTotal.coerceAtLeast(1)
                                                    val done = state.batchDownloadCompleted.coerceIn(0, total)
                                                    Surface(
                                                        shape = RoundedCornerShape(18.dp),
                                                        color = cardColor,
                                                        border = BorderStroke(
                                                            0.75.dp,
                                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.14f)
                                                        ),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Column(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.SpaceBetween
                                                            ) {
                                                                Text(
                                                                    text = strings.batchDownloadProgress(done, total),
                                                                    style = MaterialTheme.typography.labelLarge,
                                                                    fontWeight = FontWeight.Medium,
                                                                    color = MaterialTheme.colorScheme.onSurface
                                                                )
                                                                Text(
                                                                    text = "${(done * 100) / total}%",
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                            }
                                                            LinearProgressIndicator(
                                                                progress = { done.toFloat() / total.toFloat() },
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(5.dp)
                                                                    .clip(CircleShape)
                                                            )
                                                        }
                                                    }
                                                }

                                                AnimatedVisibility(visible = !state.isBatchDownloading && state.batchDownloadStatus != null) {
                                                    val statusText = state.batchDownloadStatus.orEmpty()
                                                    Surface(
                                                        shape = RoundedCornerShape(18.dp),
                                                        color = cardColor,
                                                        border = BorderStroke(
                                                            0.75.dp,
                                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.14f)
                                                        ),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Text(
                                                                text = statusText,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                            IconButton(
                                                                onClick = onDismissBatchDownloadStatus,
                                                                modifier = Modifier.size(30.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Close,
                                                                    contentDescription = strings.close,
                                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    itemsIndexed(
                                        items = sortedFavoriteTracks,
                                        key = { _, track -> "full_fav_${track.id}" },
                                        contentType = { _, _ -> "track_row" }
                                    ) { index, track ->
                                        Surface(
                                            shape = groupedCardShape(index, sortedFavoriteTracks.size, 26.dp),
                                            color = cardColor,
                                            border = cardBorder,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                        ) {
                                            Column {
                                                if (index == 0) Spacer(modifier = Modifier.height(6.dp))
                                                TrackRow(
                                                    track = track,
                                                    isLiked = true,
                                                    isCurrent = state.currentTrack?.id == track.id,
                                                    onClick = { onPlayTrackInCollection("favorites", track, sortedFavoriteTracks) },
                                                    onToggleLike = { onToggleLike(track) },
                                                    showLikeButton = false,
                                                    trailingEndPadding = 8.dp,
                                                    isDownloading = track.id == state.downloadingTrackId,
                                                    isDownloaded = track.id in state.downloadedTrackIds
                                                )
                                                if (index < sortedFavoriteTracks.lastIndex) {
                                                    HorizontalDivider(
                                                        modifier = Modifier.padding(horizontal = 16.dp),
                                                        color = dividerColor
                                                    )
                                                } else {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            LibrarySection.PLAYLISTS -> {
                                if (userPlaylists.isEmpty()) {
                                    item(key = "full_playlists_empty") {
                                        SectionEmptyCard(
                                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                            title = strings.emptyPlaylistsTitle,
                                            subtitle = strings.emptyPlaylistsSub,
                                            cardColor = cardColor,
                                            cardBorder = cardBorder,
                                            shape = sectionShape,
                                            actionLabel = strings.createPlaylist,
                                            onAction = { onRequestCreate(false) }
                                        )
                                    }
                                } else {
                                    items(
                                        items = userPlaylists,
                                        key = { "full_album_${it.id}" },
                                        contentType = { "playlist_card" }
                                    ) { album ->
                                        Surface(
                                            shape = RoundedCornerShape(24.dp),
                                            color = cardColor,
                                            border = cardBorder,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                                .clip(RoundedCornerShape(24.dp))
                                                .combinedClickable(
                                                    onClick = { openAlbumAction(album.id) },
                                                    onLongClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onOpenAlbumMenu(album)
                                                    }
                                                )
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 14.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                val plCover = album.artworkUrl.takeIf { it.isNotBlank() }
                                                    ?: album.trackIds.firstNotNullOfOrNull { tid ->
                                                        state.allKnownTracks[tid]?.artworkUrl?.takeIf { it.isNotBlank() }
                                                    }
                                                if (plCover != null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .requiredSize(48.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                    ) {
                                                        AmplyArtwork(
                                                            primaryUrl = plCover,
                                                            fallbackUrl = null,
                                                            contentDescription = album.title,
                                                            preferLarge = false,
                                                            contentScale = ContentScale.Crop,
                                                            placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                                                            placeholderBackground = MaterialTheme.colorScheme.tertiaryContainer,
                                                            placeholderTint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                } else {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                                        modifier = Modifier.requiredSize(48.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                                modifier = Modifier.size(22.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = album.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val subtitle = album.description.trim()
                                                    if (subtitle.isNotEmpty()) {
                                                        Text(
                                                            text = subtitle,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.76f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { onOpenAlbumMenu(album) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.MoreVert,
                                                        contentDescription = strings.playlistActionsDesc,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            LibrarySection.ALBUMS -> {
                                if (localAlbums.isEmpty() && syncedAlbums.isEmpty()) {
                                    item(key = "full_sc_albums_empty") {
                                        SectionEmptyCard(
                                            icon = Icons.Rounded.Album,
                                            title = strings.emptyAlbumsTitle,
                                            subtitle = strings.emptyAlbumsSub,
                                            cardColor = cardColor,
                                            cardBorder = cardBorder,
                                            shape = sectionShape,
                                            actionLabel = strings.createAlbum,
                                            onAction = { onRequestCreate(true) },
                                            secondaryActionLabel = strings.findAlbum,
                                            onSecondaryAction = { onGoToSearchWithFilter(2) }
                                        )
                                    }
                                } else {
                                    items(
                                        items = localAlbums,
                                        key = { "full_local_album_${it.id}" },
                                        contentType = { "local_album_card" }
                                    ) { localAlb ->
                                        Surface(
                                            shape = RoundedCornerShape(24.dp),
                                            color = cardColor,
                                            border = cardBorder,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                                .clip(RoundedCornerShape(24.dp))
                                                .combinedClickable(
                                                    onClick = { openAlbumAction(localAlb.id) },
                                                    onLongClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onOpenAlbumMenu(localAlb)
                                                    }
                                                )
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 14.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                    modifier = Modifier.requiredSize(48.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Album,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(22.dp)
                                                        )
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = localAlb.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val meta = localAlb.description.trim()
                                                    if (meta.isNotEmpty()) {
                                                        Text(
                                                            text = meta,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.76f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { onOpenAlbumMenu(localAlb) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.MoreVert,
                                                        contentDescription = strings.albumActionsDesc,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    items(
                                        items = syncedAlbums,
                                        key = { "full_sc_album_${it.id}" },
                                        contentType = { "sc_album_card" }
                                    ) { scAlbum ->
                                        Surface(
                                            onClick = { openAlbumAction("sc_album_${scAlbum.id}") },
                                            shape = RoundedCornerShape(24.dp),
                                            color = cardColor,
                                            border = cardBorder,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .requiredSize(48.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                ) {
                                                    AmplyArtwork(
                                                        primaryUrl = scAlbum.artworkUrl,
                                                        fallbackUrl = null,
                                                        contentDescription = scAlbum.title,
                                                        preferLarge = false,
                                                        contentScale = ContentScale.Crop,
                                                        placeholderIcon = Icons.Rounded.Album,
                                                        placeholderBackground = MaterialTheme.colorScheme.secondaryContainer,
                                                        placeholderTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = scAlbum.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val meta = scAlbum.artist.trim()
                                                    if (meta.isNotEmpty()) {
                                                        Text(
                                                            text = meta,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.76f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            LibrarySection.SUBSCRIPTIONS -> {
                                if (subscriptionArtists.isEmpty()) {
                                    item(key = "full_subs_empty") {
                                        SectionEmptyCard(
                                            icon = Icons.Rounded.Person,
                                            title = strings.emptyFollowingTitle,
                                            subtitle = strings.emptyFollowingSub,
                                            cardColor = cardColor,
                                            cardBorder = cardBorder,
                                            shape = sectionShape,
                                            actionLabel = strings.findArtist,
                                            onAction = { onGoToSearchWithFilter(1) }
                                        )
                                    }
                                } else {
                                    items(
                                        items = subscriptionRows,
                                        key = { row -> "full_sub_row_${row.joinToString("\u001F")}" },
                                        contentType = { "subscription_row" }
                                    ) { rowArtists ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            rowArtists.forEach { artist ->
                                                val knownTrack = knownTrackByArtist[artist.lowercase()]
                                                val avatarPrimary = state.resolveArtistAvatar(artist, knownTrack?.artistId.orEmpty())
                                                val followers = (state.artistFollowers[artist] ?: 0).coerceAtLeast(0)
                                                val subtitle = strings.formatFollowersFull(followers)
                                                Surface(
                                                    onClick = {
                                                        onOpenArtistProfile(
                                                            artist,
                                                            knownTrack?.permalinkUrl.orEmpty(),
                                                            state.queue
                                                        )
                                                    },
                                                    shape = RoundedCornerShape(24.dp),
                                                    color = cardColor,
                                                    border = cardBorder,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 12.dp, vertical = 16.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = MaterialTheme.colorScheme.primaryContainer,
                                                            border = BorderStroke(
                                                                width = 1.dp,
                                                                color = MaterialTheme.colorScheme.primary.copy(alpha = if (isOled) 0.10f else 0.18f)
                                                            ),
                                                            modifier = Modifier.size(76.dp)
                                                        ) {
                                                            AmplyArtwork(
                                                                primaryUrl = avatarPrimary,
                                                                fallbackUrl = null,
                                                                contentDescription = artist,
                                                                preferLarge = true,
                                                                placeholderBackground = MaterialTheme.colorScheme.primaryContainer,
                                                                placeholderTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                placeholderContent = {
                                                                    Text(
                                                                        text = artist.first().uppercaseChar().toString(),
                                                                        style = MaterialTheme.typography.headlineSmall,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                                    )
                                                                },
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                        }
                                                        Column(
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                                        ) {
                                                            Text(
                                                                text = artist,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                textAlign = TextAlign.Center
                                                            )
                                                            Text(
                                                                text = subtitle,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                textAlign = TextAlign.Center
                                                            )
                                                        }
                                                        val isFollowingArtist = state.followingArtists.any {
                                                            it.trim().equals(artist, ignoreCase = true)
                                                        }
                                                        Surface(
                                                            onClick = {
                                                                onToggleFollowArtist(artist, knownTrack?.artistId.orEmpty())
                                                            },
                                                            shape = CircleShape,
                                                            color = if (isFollowingArtist) {
                                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                                            } else {
                                                                MaterialTheme.colorScheme.primaryContainer
                                                            }
                                                        ) {
                                                            Text(
                                                                text = if (isFollowingArtist) strings.unfollow else strings.follow,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = if (isFollowingArtist) {
                                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                                } else {
                                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                                },
                                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            if (rowArtists.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            LibrarySection.UPLOADS -> {
                                val activeDownloadTrack = state.downloadingTrackId?.let { id -> state.allKnownTracks[id] }
                                if (activeDownloadTrack != null) {
                                    item(key = "full_uploads_active_dl") {
                                        Surface(
                                            shape = sectionShape,
                                            color = cardColor,
                                            border = cardBorder,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "${strings.downloading} ${activeDownloadTrack.title}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (!state.downloadErrorMessage.isNullOrBlank()) {
                                    item(key = "full_uploads_dl_error") {
                                        Surface(
                                            shape = sectionShape,
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                        ) {
                                            Text(
                                                text = state.downloadErrorMessage,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                            )
                                        }
                                    }
                                }
                                if (uploadedTracks.isEmpty() && activeDownloadTrack == null) {
                                    item(key = "full_uploads_empty") {
                                        SectionEmptyCard(
                                            icon = Icons.Rounded.CloudUpload,
                                            title = strings.emptyUploadsTitle,
                                            subtitle = strings.emptyUploadsSub,
                                            cardColor = cardColor,
                                            cardBorder = cardBorder,
                                            shape = sectionShape
                                        )
                                    }
                                } else if (uploadedTracks.isNotEmpty()) {
                                    itemsIndexed(
                                        items = uploadedTracks,
                                        key = { _, track -> "full_upload_${track.id}" },
                                        contentType = { _, _ -> "track_row" }
                                    ) { index, track ->
                                        Surface(
                                            shape = groupedCardShape(index, uploadedTracks.size, 26.dp),
                                            color = cardColor,
                                            border = cardBorder,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                        ) {
                                            Column {
                                                if (index == 0) Spacer(modifier = Modifier.height(6.dp))
                                                TrackRow(
                                                    track = track,
                                                    isLiked = track.id in state.favoriteTrackIds,
                                                    isCurrent = state.currentTrack?.id == track.id,
                                                    onClick = { onPlayTrack(track, uploadedTracks) },
                                                    onToggleLike = { onToggleLike(track) },
                                                    showLikeButton = false,
                                                    trailingEndPadding = 8.dp,
                                                    isDownloading = track.id == state.downloadingTrackId,
                                                    isDownloaded = track.id in state.downloadedTrackIds
                                                )
                                                if (index < uploadedTracks.lastIndex) {
                                                    HorizontalDivider(
                                                        modifier = Modifier.padding(horizontal = 16.dp),
                                                        color = dividerColor
                                                    )
                                                } else {
                                                    Spacer(modifier = Modifier.height(6.dp))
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
        }

        // Full playlist / album detail overlay (above sections, below player/artist profile)
        AnimatedVisibility(
            visible = openAlbumId != null,
            enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = sectionEnterSpec),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = sectionExitSpec),
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .zIndex(2f)
        ) {
            val activeAlbumId = openAlbumId ?: displayedAlbumId
            val isScAlbum = activeAlbumId?.startsWith("sc_album_") == true
            val scAlbumSummary = if (isScAlbum) {
                syncedAlbums.firstOrNull { "sc_album_${it.id}" == activeAlbumId }
            } else {
                null
            }
            val activeAlbum = albums.firstOrNull { it.id == activeAlbumId }
                ?: scAlbumSummary?.let { sa ->
                    UserAlbum(
                        id = "sc_album_${sa.id}",
                        title = sa.title,
                        description = sa.description.ifBlank { sa.artist },
                        trackIds = sa.trackIds,
                        soundCloudPlaylistId = sa.id,
                        isAlbum = true,
                        artworkUrl = sa.artworkUrl,
                        trackAddedAt = sa.trackAddedAt
                    )
                }
            val isAlbumCollection = isScAlbum || activeAlbum?.isAlbum == true
            val collectionSortType = if (isAlbumCollection) SortScreenType.ALBUM else SortScreenType.PLAYLIST
            val collectionSortConfig = if (isAlbumCollection) albumSortConfig else playlistSortConfig
            val rawPlaylistTracks = remember(activeAlbum?.id, activeAlbum?.trackIds, state.allKnownTracks) {
                activeAlbum?.trackIds.orEmpty().mapNotNull { state.allKnownTracks[it] }.distinctBy { it.id }
            }
            val playlistTracks = remember(rawPlaylistTracks, collectionSortConfig, activeAlbum?.trackAddedAt) {
                val timestamps = activeAlbum?.trackAddedAt.orEmpty()
                val effectiveTimestamps = if (rawPlaylistTracks.all { it.id in timestamps }) {
                    timestamps
                } else {
                    buildMap<String, Long> {
                        putAll(timestamps)
                        rawPlaylistTracks.forEachIndexed { idx, track ->
                            if (track.id !in this) {
                                put(track.id, (rawPlaylistTracks.size - idx).toLong().coerceAtLeast(1L))
                            }
                        }
                    }
                }
                sortTracks(rawPlaylistTracks, collectionSortConfig, effectiveTimestamps)
            }
            var playlistSearchQuery by remember(activeAlbumId) { mutableStateOf("") }
            val playlistQueryTrimmed = playlistSearchQuery.trim()
            val filteredPlaylistTracks = remember(playlistTracks, playlistQueryTrimmed) {
                if (playlistQueryTrimmed.isEmpty()) {
                    playlistTracks
                } else {
                    val q = playlistQueryTrimmed.lowercase()
                    playlistTracks.filter {
                        it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
                    }
                }
            }
            LaunchedEffect(activeAlbum?.id, activeAlbum?.soundCloudPlaylistId) {
                if (activeAlbum != null && !activeAlbum.soundCloudPlaylistId.isNullOrBlank()) {
                    onHydrateAlbum(activeAlbum.id)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(activeAlbumId) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, dragAmount ->
                                val next = (albumDragOffsetPx + dragAmount).coerceAtLeast(0f)
                                if (dragAmount > 0f || albumDragOffsetPx > 0f) {
                                    change.consume()
                                    albumDragOffsetPx = next
                                }
                            },
                            onDragEnd = {
                                val width = latestScreenWidthPx
                                if (albumDragOffsetPx > width * 0.24f) {
                                    scope.launch {
                                        animate(
                                            initialValue = albumDragOffsetPx,
                                            targetValue = width,
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                        ) { value, _ -> albumDragOffsetPx = value }
                                        latestOnCloseAlbum()
                                    }
                                } else {
                                    scope.launch {
                                        animate(
                                            initialValue = albumDragOffsetPx,
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        ) { value, _ -> albumDragOffsetPx = value }
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    animate(
                                        initialValue = albumDragOffsetPx,
                                        targetValue = 0f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    ) { value, _ -> albumDragOffsetPx = value }
                                }
                            }
                        )
                    }
                    .graphicsLayer { translationX = albumDragOffsetPx }
                    .background(MaterialTheme.colorScheme.background)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { onOpenAlbumChange(null) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.back,
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f)
                            )
                        }
                        Text(
                            text = activeAlbum?.title ?: if (isScAlbum) strings.albumTitleFallback else strings.playlistTitleFallback,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.94f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val deletableAlbum = activeAlbum?.takeIf { alb -> state.albums.any { it.id == alb.id } }
                        val showAlbumSort = activeAlbum != null && playlistTracks.isNotEmpty()
                        if (showAlbumSort || deletableAlbum != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (showAlbumSort) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                activeSortScreen = collectionSortType
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                                            contentDescription = strings.sortDesc,
                                            tint = if (collectionSortConfig != SortConfig()) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f)
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                if (deletableAlbum != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable { onOpenAlbumMenu(deletableAlbum) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = if (deletableAlbum.isAlbum) {
                                                strings.albumActionsDesc
                                            } else {
                                                strings.playlistActionsDesc
                                            },
                                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val isEditableLocalCollection = activeAlbum != null && !isScAlbum && state.albums.any { it.id == activeAlbum.id }
                    val baseTrackActions = LocalTrackActionHandler.current
                    val collectionTrackActions = remember(baseTrackActions, activeAlbum, isEditableLocalCollection) {
                        if (baseTrackActions != null && activeAlbum != null && isEditableLocalCollection) {
                            val ctx = TrackCollectionContext(
                                collectionId = activeAlbum.id,
                                title = activeAlbum.title,
                                isAlbum = activeAlbum.isAlbum
                            )
                            TrackActionHandler(
                                onOpenTrackMenu = { t -> baseTrackActions.onOpenTrackMenuInCollection(t, ctx) },
                                onAddToPlaylist = baseTrackActions.onAddToPlaylist,
                                onAddToAlbum = baseTrackActions.onAddToAlbum,
                                onDownload = baseTrackActions.onDownload,
                                onShare = baseTrackActions.onShare,
                                onOpenTrackMenuInCollection = baseTrackActions.onOpenTrackMenuInCollection
                            )
                        } else {
                            baseTrackActions
                        }
                    }

                    if (activeAlbum == null) {
                        SectionEmptyCard(
                            icon = if (isAlbumCollection) Icons.Rounded.Album else Icons.AutoMirrored.Rounded.QueueMusic,
                            title = if (isAlbumCollection) strings.albumNotFound else strings.playlistNotFound,
                            subtitle = if (isAlbumCollection) strings.backToAlbums else strings.playlistNotFoundSub,
                            cardColor = cardColor,
                            cardBorder = cardBorder,
                            shape = sectionShape
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            item(key = "pl_header_${activeAlbum.id}") {
                                Surface(
                                    shape = sectionShape,
                                    color = cardColor,
                                    border = cardBorder,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val firstCover = activeAlbum.artworkUrl.takeIf { it.isNotBlank() }
                                                ?: scAlbumSummary?.artworkUrl?.takeIf { it.isNotBlank() }
                                                ?: playlistTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl
                                            if (firstCover != null) {
                                                AmplyArtwork(
                                                    primaryUrl = firstCover,
                                                    fallbackUrl = null,
                                                    contentDescription = activeAlbum.title,
                                                    preferLarge = false,
                                                    modifier = Modifier
                                                        .size(64.dp)
                                                        .clip(RoundedCornerShape(16.dp))
                                                )
                                            } else {
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = if (isScAlbum) {
                                                        MaterialTheme.colorScheme.secondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.tertiaryContainer
                                                    },
                                                    modifier = Modifier.size(64.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = if (isScAlbum) Icons.Rounded.Album else Icons.AutoMirrored.Rounded.QueueMusic,
                                                            contentDescription = null,
                                                            tint = if (isScAlbum) {
                                                                MaterialTheme.colorScheme.onSecondaryContainer
                                                            } else {
                                                                MaterialTheme.colorScheme.onTertiaryContainer
                                                            },
                                                            modifier = Modifier.size(28.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = activeAlbum.title,
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (!activeAlbum.soundCloudPlaylistId.isNullOrBlank()) {
                                                    Text(
                                                        text = "SoundCloud",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (activeAlbum.description.isNotBlank()) {
                                                    Text(
                                                        text = activeAlbum.description,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        if (playlistTracks.isNotEmpty()) {
                                            val isThisCollectionActive =
                                                state.activeCollectionId == activeAlbum.id &&
                                                    state.currentTrack?.let { cur -> playlistTracks.any { it.id == cur.id } } == true
                                            val isThisCollectionPlaying = isThisCollectionActive && state.isPlaying
                                            val playBtnInteraction = remember { MutableInteractionSource() }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                val (colShufflePulse, bumpColShuffle) = rememberIconImpulseTrigger()
                                                Button(
                                                    onClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onToggleCollectionPlayback(activeAlbum.id, playlistTracks)
                                                    },
                                                    interactionSource = playBtnInteraction,
                                                    shape = CircleShape,
                                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .amplyPressScale(playBtnInteraction, 0.965f)
                                                ) {
                                                    AnimatedContent(
                                                        targetState = isThisCollectionPlaying,
                                                        transitionSpec = {
                                                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180)))
                                                                .togetherWith(
                                                                    fadeOut(tween(120)) + scaleOut(targetScale = 0.92f, animationSpec = tween(120))
                                                                )
                                                        },
                                                        label = "collection_play_toggle"
                                                    ) { playing ->
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                                                        ) {
                                                            Icon(
                                                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                                contentDescription = null,
                                                                modifier = Modifier
                                                                    .size(20.dp)
                                                                    .amplyIconImpulse(isThisCollectionPlaying, popScale = 1.07f)
                                                            )
                                                            Text(
                                                                text = if (playing) strings.pauseLabel else strings.listen,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                textAlign = TextAlign.Center
                                                            )
                                                        }
                                                    }
                                                }
                                                val colShuffleInteraction = remember { MutableInteractionSource() }
                                                val colShufflePressed by colShuffleInteraction.collectIsPressedAsState()
                                                val isColShuffleActive = state.isShuffleEnabled && state.activeCollectionId == activeAlbum.id
                                                val colShuffleLit = colShufflePressed || isColShuffleActive
                                                val colShuffleContainer by animateColorAsState(
                                                    targetValue = if (colShuffleLit) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        Color.Transparent
                                                    },
                                                    animationSpec = tween(durationMillis = 180),
                                                    label = "col_shuffle_container"
                                                )
                                                val colShuffleContent by animateColorAsState(
                                                    targetValue = if (colShuffleLit) {
                                                        MaterialTheme.colorScheme.onPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onBackground
                                                    },
                                                    animationSpec = tween(durationMillis = 180),
                                                    label = "col_shuffle_content"
                                                )
                                                val colShuffleDesc = if (isColShuffleActive) strings.shuffleOnDesc else strings.shuffleOffDesc
                                                AmplyTooltipIconButton(
                                                    tooltipText = colShuffleDesc,
                                                    contentDescription = colShuffleDesc,
                                                    onClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        bumpColShuffle()
                                                        onShuffleCollection(activeAlbum.id, playlistTracks)
                                                    },
                                                    icon = Icons.Rounded.Shuffle,
                                                    containerColor = colShuffleContainer,
                                                    contentColor = colShuffleContent,
                                                    border = if (colShuffleLit) {
                                                        null
                                                    } else {
                                                        BorderStroke(
                                                            0.75.dp,
                                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                                                        )
                                                    },
                                                    buttonSize = 48.dp,
                                                    iconSize = 21.dp,
                                                    interactionSource = colShuffleInteraction,
                                                    iconModifier = Modifier.amplyIconImpulse(
                                                        triggerKey = colShufflePulse,
                                                        popScale = 1.08f
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (playlistTracks.isNotEmpty()) {
                                item(key = "pl_search_gap_${activeAlbum.id}") {
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                                item(key = "pl_search_${activeAlbum.id}") {
                                    Column(
                                        modifier = Modifier.padding(vertical = 2.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = playlistSearchQuery,
                                            onValueChange = { playlistSearchQuery = it },
                                            placeholder = {
                                                Text(
                                                    text = if (isAlbumCollection) strings.albumSearchPlaceholder else strings.playlistSearchPlaceholder,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Search,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            trailingIcon = {
                                                if (playlistSearchQuery.isNotEmpty()) {
                                                    IconButton(onClick = { playlistSearchQuery = "" }) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = strings.clearSearch,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(20.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.10f else 0.28f)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        if (playlistQueryTrimmed.isNotEmpty()) {
                                            Text(
                                                text = strings.playlistFoundLabel(filteredPlaylistTracks.size, playlistTracks.size),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (playlistTracks.isEmpty()) {
                                item(key = "pl_empty_gap_${activeAlbum.id}") {
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                                item(key = "pl_empty_${activeAlbum.id}") {
                                    val isTrulyEmpty = activeAlbum.trackIds.isEmpty()
                                    SectionEmptyCard(
                                        icon = if (isAlbumCollection) Icons.Rounded.Album else Icons.AutoMirrored.Rounded.QueueMusic,
                                        title = when {
                                            isTrulyEmpty && isAlbumCollection -> strings.albumEmpty
                                            isTrulyEmpty -> strings.playlistEmpty
                                            isAlbumCollection -> strings.albumLoading
                                            else -> strings.playlistLoading
                                        },
                                        subtitle = when {
                                            isTrulyEmpty && isAlbumCollection -> strings.albumEmptySub
                                            isTrulyEmpty -> strings.playlistEmptySub
                                            else -> strings.playlistLoadingSub
                                        },
                                        cardColor = cardColor,
                                        cardBorder = cardBorder,
                                        shape = sectionShape,
                                        actionLabel = if (isTrulyEmpty && !isScAlbum) strings.addLabel else null,
                                        onAction = if (isTrulyEmpty && !isScAlbum) {
                                            {
                                                onOpenAlbumChange(null)
                                                if (favoriteTracks.isNotEmpty()) {
                                                    openLibrarySection(LibrarySection.FAVORITES)
                                                } else {
                                                    onGoToSearch()
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        horizontalPadding = 0.dp
                                    )
                                }
                            } else if (filteredPlaylistTracks.isEmpty()) {
                                item(key = "pl_search_empty_gap_${activeAlbum.id}") {
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                                item(key = "pl_search_empty_${activeAlbum.id}") {
                                    SectionEmptyCard(
                                        icon = Icons.Rounded.Search,
                                        title = strings.playlistSearchEmptyTitle,
                                        subtitle = strings.playlistSearchEmptySub,
                                        cardColor = cardColor,
                                        cardBorder = cardBorder,
                                        shape = sectionShape,
                                        actionLabel = strings.clearSearch,
                                        onAction = { playlistSearchQuery = "" },
                                        horizontalPadding = 0.dp
                                    )
                                }
                            } else {
                                item(key = "pl_tracks_gap_${activeAlbum.id}") {
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                                itemsIndexed(
                                    items = filteredPlaylistTracks,
                                    key = { _, track -> "pl_t_${activeAlbum.id}_${track.id}" },
                                    contentType = { _, _ -> "track_row" }
                                ) { index, track ->
                                    Surface(
                                        shape = groupedCardShape(index, filteredPlaylistTracks.size, 26.dp),
                                        color = cardColor,
                                        border = cardBorder,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column {
                                            if (index == 0) Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(modifier = Modifier.weight(1f)) {
                                                    CompositionLocalProvider(
                                                        LocalTrackActionHandler provides collectionTrackActions
                                                    ) {
                                                        TrackRow(
                                                            track = track,
                                                            isLiked = track.id in state.favoriteTrackIds,
                                                            isCurrent = state.currentTrack?.id == track.id,
                                                            onClick = { onPlayTrackInCollection(activeAlbum.id, track, playlistTracks) },
                                                            onToggleLike = { onToggleLike(track) },
                                                            horizontalPadding = 14.dp,
                                                            trailingEndPadding = if (!isScAlbum) 0.dp else 8.dp,
                                                            isDownloading = track.id == state.downloadingTrackId,
                                                            isDownloaded = track.id in state.downloadedTrackIds
                                                        )
                                                    }
                                                }
                                                if (!isScAlbum) {
                                                    IconButton(
                                                        onClick = { onRemoveTrackFromAlbum(activeAlbum.id, track) },
                                                        modifier = Modifier
                                                            .padding(end = 6.dp)
                                                            .size(34.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = strings.clear,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (index < filteredPlaylistTracks.lastIndex) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(horizontal = 16.dp),
                                                    color = dividerColor
                                                )
                                            } else {
                                                Spacer(modifier = Modifier.height(6.dp))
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

        if (showClearHistoryDialog) {
            AlertDialog(
                onDismissRequest = { showClearHistoryDialog = false },
                shape = RoundedCornerShape(28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                title = {
                    Text(
                        text = strings.clearHistoryConfirmTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = strings.clearHistoryConfirmSub,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                dismissButton = {
                    TextButton(onClick = { showClearHistoryDialog = false }) {
                        Text(strings.cancel)
                    }
                },
                confirmButton = {
                    Button(
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        onClick = {
                            showClearHistoryDialog = false
                            onClearHistory()
                        }
                    ) {
                        Text(strings.clear)
                    }
                }
            )
        }

        val currentSortTarget = activeSortScreen
        if (currentSortTarget != null) {
            val sortScreenLabel = when (currentSortTarget) {
                SortScreenType.FAVORITES -> strings.sectionFavorites
                SortScreenType.HISTORY -> strings.sectionRecent
                SortScreenType.PLAYLIST -> strings.sectionPlaylists
                SortScreenType.ALBUM -> strings.sectionAlbums
            }
            AmplySortBottomSheet(
                visible = true,
                screenLabel = sortScreenLabel,
                config = state.sortConfigFor(currentSortTarget),
                onConfigChange = { nextConfig ->
                    onUpdateSortConfig(currentSortTarget, nextConfig)
                },
                onDismiss = { activeSortScreen = null }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmplyTooltipIconButton(
    tooltipText: String,
    contentDescription: String,
    onClick: () -> Unit,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    border: BorderStroke? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    iconModifier: Modifier = Modifier,
    iconContent: (@Composable () -> Unit)? = null
) {
    CompositionLocalProvider(
        LocalMinimumInteractiveComponentSize provides Dp.Unspecified
    ) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = {
                PlainTooltip(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = tooltipText,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            },
            state = rememberTooltipState(),
            modifier = modifier.requiredSize(buttonSize)
        ) {
            Surface(
                shape = CircleShape,
                color = containerColor,
                contentColor = contentColor,
                border = border,
                modifier = Modifier
                    .requiredSize(buttonSize)
                    .amplyPressScale(interactionSource, 0.92f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onClick
                    )
            ) {
                Box(
                    modifier = Modifier.requiredSize(buttonSize),
                    contentAlignment = Alignment.Center
                ) {
                    if (iconContent != null) {
                        iconContent()
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = contentDescription,
                            tint = contentColor,
                            modifier = iconModifier.size(iconSize)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibrarySectionTile(
    title: String,
    icon: ImageVector,
    cardColor: Color,
    cardBorder: BorderStroke?,
    shape: RoundedCornerShape,
    onOpen: () -> Unit,
    content: @Composable () -> Unit
) {
    val view = androidx.compose.ui.platform.LocalView.current
    val headerInteraction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Minimal editorial header: bare muted icon + tracked title + whisper-thin chevron.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(
                    interactionSource = headerInteraction,
                    indication = null
                ) {
                    dev.amply.player.ui.haptics.AmplyHaptics.lightTap(view)
                    onOpen()
                }
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.45.sp),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.90f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = LocalAmplyStrings.current.openSectionDesc(title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(17.dp)
            )
        }

        Surface(
            onClick = {
                dev.amply.player.ui.haptics.AmplyHaptics.lightTap(view)
                onOpen()
            },
            shape = shape,
            color = cardColor,
            border = cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                content()
            }
        }
    }
}

private val GroupedCardSingle26 = RoundedCornerShape(26.dp)
private val GroupedCardTop26 = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
private val GroupedCardBottom26 = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp)
private val GroupedCardMiddle = RoundedCornerShape(0.dp)

private fun groupedCardShape(
    index: Int,
    count: Int,
    radius: Dp
): RoundedCornerShape = if (radius == 26.dp) {
    when {
        count <= 1 -> GroupedCardSingle26
        index == 0 -> GroupedCardTop26
        index == count - 1 -> GroupedCardBottom26
        else -> GroupedCardMiddle
    }
} else {
    when {
        count <= 1 -> RoundedCornerShape(radius)
        index == 0 -> RoundedCornerShape(topStart = radius, topEnd = radius)
        index == count - 1 -> RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
        else -> GroupedCardMiddle
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryPreviewTrackRow(
    track: Track,
    onClick: () -> Unit,
    showMenuIcon: Boolean = false
) {
    val trackActions = LocalTrackActionHandler.current
    val haptics = LocalHapticFeedback.current
    val strings = LocalAmplyStrings.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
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
            .padding(
                start = 16.dp,
                end = if (showMenuIcon && trackActions != null) 8.dp else 16.dp,
                top = 7.dp,
                bottom = 7.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .requiredSize(48.dp)
                .clip(RoundedCornerShape(12.dp))
        ) {
            AmplyArtwork(
                primaryUrl = track.artworkUrl,
                fallbackUrl = null,
                contentDescription = track.title,
                preferLarge = false,
                contentScale = ContentScale.Crop,
                placeholderBackground = MaterialTheme.colorScheme.surfaceContainerHigh,
                placeholderTint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showMenuIcon && trackActions != null) {
            IconButton(
                onClick = { trackActions.onOpenTrackMenu(track) },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = strings.trackActions,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryPreviewAlbumRow(
    album: UserAlbum,
    coverUrl: String = album.artworkUrl,
    onClick: () -> Unit,
    onMenuClick: (() -> Unit)? = null,
    showMenuIcon: Boolean = false
) {
    val strings = LocalAmplyStrings.current
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (onMenuClick != null) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onMenuClick()
                    }
                } else {
                    null
                }
            )
            .padding(
                start = 16.dp,
                end = if (showMenuIcon && onMenuClick != null) 8.dp else 16.dp,
                top = 7.dp,
                bottom = 7.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (coverUrl.isNotBlank()) {
            Box(
                modifier = Modifier
                    .requiredSize(48.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                AmplyArtwork(
                    primaryUrl = coverUrl,
                    fallbackUrl = null,
                    contentDescription = album.title,
                    preferLarge = false,
                    contentScale = ContentScale.Crop,
                    placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                    placeholderBackground = MaterialTheme.colorScheme.surfaceContainerHigh,
                    placeholderTint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.requiredSize(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = album.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showMenuIcon && onMenuClick != null) {
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = if (album.isAlbum) {
                        strings.albumActionsDesc
                    } else {
                        strings.playlistActionsDesc
                    },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryPreviewSoundCloudAlbumRow(
    album: SoundCloudAlbumSummary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .requiredSize(48.dp)
                .clip(RoundedCornerShape(12.dp))
        ) {
            AmplyArtwork(
                primaryUrl = album.artworkUrl,
                fallbackUrl = null,
                contentDescription = album.title,
                preferLarge = false,
                contentScale = ContentScale.Crop,
                placeholderIcon = Icons.Rounded.Album,
                placeholderBackground = MaterialTheme.colorScheme.secondaryContainer,
                placeholderTint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = album.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = album.artist.trim()
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SectionEmptyCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    cardColor: Color,
    cardBorder: BorderStroke?,
    shape: RoundedCornerShape,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    horizontalPadding: Dp = 16.dp
) {
    Surface(
        shape = shape,
        color = cardColor,
        border = cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(2.dp))
                val actionInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onAction,
                    interactionSource = actionInteraction,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    modifier = Modifier.amplyPressScale(actionInteraction, 0.96f)
                ) {
                    Text(text = actionLabel, textAlign = TextAlign.Center)
                }
            }
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                val secondaryInteraction = remember { MutableInteractionSource() }
                FilledTonalButton(
                    onClick = onSecondaryAction,
                    interactionSource = secondaryInteraction,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    modifier = Modifier.amplyPressScale(secondaryInteraction, 0.96f)
                ) {
                    Text(text = secondaryActionLabel, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
