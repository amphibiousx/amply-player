package dev.amply.player.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.amply.player.i18n.LocalAmplyStrings
import dev.amply.player.model.Track
import dev.amply.player.player.AmplyThemeMode
import dev.amply.player.player.AmplyUiState
import dev.amply.player.ui.components.AmplyArtwork
import dev.amply.player.ui.components.TrackRow
import dev.amply.player.ui.components.amplyPressScale

private data class SearchPlaylistCardData(
    val id: String,
    val title: String,
    val artworkUrl: String?,
    val trackCount: Int,
    val isScAlbum: Boolean
)

@Composable
fun SearchScreen(
    state: AmplyUiState,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    selectedFilterIndex: Int = 0,
    onFilterIndexChange: (Int) -> Unit = {},
    onRemoveRecentQuery: (String) -> Unit = {},
    onClearRecentQueries: () -> Unit = {},
    onOpenArtistProfile: (String, String, List<Track>) -> Unit = { _, _, _ -> },
    onOpenAlbum: (String) -> Unit = {}
) {
    val strings = LocalAmplyStrings.current
    val isOled = state.themeMode == AmplyThemeMode.OLED
    val hasActiveTrack = state.currentTrack != null
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow
    val softAccentTint = MaterialTheme.colorScheme.secondaryContainer
    val cardBorder: BorderStroke? = null
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.10f else 0.20f)
    val hasQuery = state.searchQuery.isNotBlank()

    val filters = remember(strings) {
        listOf(
            strings.searchFilterTracks,
            strings.searchFilterArtists,
            strings.searchFilterPlaylists
        )
    }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var queryField by remember {
        mutableStateOf(TextFieldValue(text = state.searchQuery, selection = TextRange(state.searchQuery.length)))
    }
    LaunchedEffect(state.searchQuery) {
        if (state.searchQuery != queryField.text) {
            queryField = TextFieldValue(
                text = state.searchQuery,
                selection = TextRange(state.searchQuery.length)
            )
        }
    }
    LaunchedEffect(state.isPlayerExpanded, state.activeOverlay) {
        if (state.isPlayerExpanded || state.activeOverlay != dev.amply.player.model.OverlayRoute.NONE) {
            // Collapse selection range and drop focus so cursor handle never lingers over the player.
            queryField = queryField.copy(selection = TextRange.Zero)
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val dismissSearchFocus: () -> Unit = {
        queryField = queryField.copy(selection = TextRange.Zero)
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = strings.searchTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            OutlinedTextField(
                value = queryField,
                onValueChange = { nextValue ->
                    val textChanged = nextValue.text != queryField.text
                    queryField = nextValue
                    if (textChanged) {
                        onQueryChange(nextValue.text)
                    }
                },
                placeholder = {
                    Text(
                        text = strings.searchPlaceholder,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (queryField.text.isNotEmpty()) {
                        IconButton(onClick = {
                            queryField = TextFieldValue("")
                            onFilterIndexChange(0)
                            onQueryChange("")
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = strings.clearSearch
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.10f else 0.28f)
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        dismissSearchFocus()
                        onSubmitSearch()
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            // Show segmented filter tabs ONLY when a query is entered (clean start screen when empty)
            if (hasQuery) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = cardBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        filters.forEachIndexed { idx, label ->
                            val selected = selectedFilterIndex == idx
                            val pillInteraction = remember { MutableInteractionSource() }
                            val pillBg by androidx.compose.animation.animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    androidx.compose.ui.graphics.Color.Transparent
                                },
                                animationSpec = dev.amply.player.ui.components.AmplyPillColorSpring,
                                label = "search_filter_bg_$idx"
                            )
                            val pillFg by androidx.compose.animation.animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = dev.amply.player.ui.components.AmplyPillColorSpring,
                                label = "search_filter_fg_$idx"
                            )
                            Surface(
                                onClick = { onFilterIndexChange(idx) },
                                interactionSource = pillInteraction,
                                shape = CircleShape,
                                color = pillBg,
                                modifier = Modifier
                                    .weight(1f)
                                    .amplyPressScale(pillInteraction, 0.95f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontSize = 12.5.sp,
                                            letterSpacing = (-0.1).sp
                                        ),
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = pillFg,
                                        maxLines = 1,
                                        softWrap = false,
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

        if (state.isSearching) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }

        if (state.searchError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cardColor,
                    border = cardBorder
                ) {
                    Text(
                        text = state.searchError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(20.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
            return
        }

        val queryLower = state.searchQuery.trim().lowercase()
        val matchingPlaylists = remember(state.albums, state.syncedAlbums, state.allKnownTracks, queryLower) {
            if (queryLower.isEmpty()) emptyList()
            else {
                val localMatches = state.albums
                    .filter {
                        it.title.lowercase().contains(queryLower) ||
                            it.description.lowercase().contains(queryLower)
                    }
                    .map { album ->
                        val cover = album.trackIds
                            .firstNotNullOfOrNull { tid -> state.allKnownTracks[tid]?.artworkUrl?.takeIf { u -> u.isNotBlank() } }
                        SearchPlaylistCardData(
                            id = album.id,
                            title = album.title,
                            artworkUrl = cover,
                            trackCount = album.trackIds.size,
                            isScAlbum = false
                        )
                    }
                val scMatches = state.syncedAlbums
                    .filter {
                        it.title.lowercase().contains(queryLower) ||
                            it.artist.lowercase().contains(queryLower)
                    }
                    .map { sc ->
                        val fallbackTrackArt = sc.trackIds
                            .firstNotNullOfOrNull { tid -> state.allKnownTracks[tid]?.artworkUrl?.takeIf { u -> u.isNotBlank() } }
                        SearchPlaylistCardData(
                            id = "sc_album_${sc.id}",
                            title = sc.title,
                            artworkUrl = sc.artworkUrl.takeIf { it.isNotBlank() } ?: fallbackTrackArt,
                            trackCount = sc.trackCount.coerceAtLeast(sc.trackIds.size),
                            isScAlbum = true
                        )
                    }
                localMatches + scMatches
            }
        }
        val resultArtists = remember(state.searchResults) {
            state.searchResults
                .distinctBy { it.artist.trim().lowercase() }
                .filter { it.artist.isNotBlank() }
        }

        if (!hasQuery || (state.searchResults.isEmpty() && matchingPlaylists.isEmpty())) {
            val hapticsView = LocalView.current
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Separate Expressive section for recent queries (individual tiles, no boxed dividers)
                if (state.recentSearchQueries.isNotEmpty()) {
                    item(key = "recent_queries_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.searchRecentQueries,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.clearAll,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        dev.amply.player.ui.haptics.AmplyHaptics.lightTap(hapticsView)
                                        onClearRecentQueries()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    items(
                        items = state.recentSearchQueries,
                        key = { "recent_q_${it.lowercase()}" },
                        contentType = { "recent_query" }
                    ) { recentQuery ->
                        Surface(
                            onClick = {
                                dev.amply.player.ui.haptics.AmplyHaptics.lightTap(hapticsView)
                                onQueryChange(recentQuery)
                                onSubmitSearch()
                            },
                            shape = RoundedCornerShape(20.dp),
                            color = cardColor,
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = softAccentTint,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = if (hasActiveTrack) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = recentQuery,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        dev.amply.player.ui.haptics.AmplyHaptics.lightTap(hapticsView)
                                        onRemoveRecentQuery(recentQuery)
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = strings.clearSearch,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (selectedFilterIndex == 0) 0.dp else 10.dp)
            ) {
                when (selectedFilterIndex) {
                    // Tracks
                    0 -> {
                        item(key = "res_count_tracks") {
                            Text(
                                text = strings.searchResultsLabel(state.searchResults.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp)
                            )
                        }
                        itemsIndexed(
                            items = state.searchResults,
                            key = { _, track -> "search_t_${track.id}" },
                            contentType = { _, _ -> "track_row" }
                        ) { idx, track ->
                            val rowShape = when {
                                state.searchResults.size <= 1 -> RoundedCornerShape(26.dp)
                                idx == 0 -> RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                                idx == state.searchResults.lastIndex -> RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp)
                                else -> RoundedCornerShape(0.dp)
                            }
                            Surface(
                                shape = rowShape,
                                color = cardColor,
                                border = cardBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    if (idx == 0) Spacer(modifier = Modifier.height(6.dp))
                                    TrackRow(
                                        track = track,
                                        isLiked = track.id in state.favoriteTrackIds,
                                        isCurrent = state.currentTrack?.id == track.id,
                                        onClick = {
                                            dismissSearchFocus()
                                            onPlayTrack(track, listOf(track))
                                        },
                                        onToggleLike = { onToggleLike(track) },
                                        isDownloading = track.id == state.downloadingTrackId,
                                        isDownloaded = track.id in state.downloadedTrackIds
                                    )
                                    if (idx < state.searchResults.lastIndex) {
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

                    // Artists
                    1 -> {
                        if (resultArtists.isEmpty()) {
                            item(key = "res_artists_empty") {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = cardColor,
                                    border = cardBorder,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = strings.searchNoArtists,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(24.dp)
                                    )
                                }
                            }
                        } else {
                            item(key = "res_count_artists") {
                                Text(
                                    text = strings.searchResultsLabel(resultArtists.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                            items(
                                items = resultArtists,
                                key = { "res_artist_${it.id}" },
                                contentType = { "search_artist" }
                            ) { sampleTrack ->
                                val avatar = state.resolveArtistAvatar(sampleTrack.artist, sampleTrack.artistId)
                                Surface(
                                    onClick = {
                                        dismissSearchFocus()
                                        val artistOnlyTracks = state.searchResults.filter {
                                            it.artist.equals(sampleTrack.artist, ignoreCase = true)
                                        }
                                        onOpenArtistProfile(
                                            sampleTrack.artist,
                                            sampleTrack.permalinkUrl,
                                            artistOnlyTracks
                                        )
                                    },
                                    shape = RoundedCornerShape(24.dp),
                                    color = cardColor,
                                    border = cardBorder,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AmplyArtwork(
                                            primaryUrl = avatar,
                                            fallbackUrl = null,
                                            contentDescription = sampleTrack.artist,
                                            preferLarge = false,
                                            placeholderBackground = MaterialTheme.colorScheme.primaryContainer,
                                            placeholderTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            placeholderContent = {
                                                Text(
                                                    text = sampleTrack.artist.firstOrNull()?.uppercase() ?: "A",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = sampleTrack.artist,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = sampleTrack.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Playlists & Albums
                    else -> {
                        if (matchingPlaylists.isEmpty()) {
                            item(key = "res_playlists_empty") {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = cardColor,
                                    border = cardBorder,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = strings.searchNoPlaylists,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(24.dp)
                                    )
                                }
                            }
                        } else {
                            item(key = "res_count_playlists") {
                                Text(
                                    text = strings.searchResultsLabel(matchingPlaylists.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                            items(
                                items = matchingPlaylists,
                                key = { "res_pl_${it.id}" },
                                contentType = { "search_playlist" }
                            ) { pl ->
                                Surface(
                                    onClick = { onOpenAlbum(pl.id) },
                                    shape = RoundedCornerShape(24.dp),
                                    color = cardColor,
                                    border = cardBorder,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AmplyArtwork(
                                            primaryUrl = pl.artworkUrl,
                                            fallbackUrl = null,
                                            contentDescription = pl.title,
                                            preferLarge = false,
                                            placeholderIcon = if (pl.isScAlbum) {
                                                Icons.Rounded.Album
                                            } else {
                                                Icons.AutoMirrored.Rounded.QueueMusic
                                            },
                                            placeholderBackground = if (pl.isScAlbum) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.tertiaryContainer
                                            },
                                            placeholderTint = if (pl.isScAlbum) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = pl.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = strings.formatTrackCount(pl.trackCount),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}
