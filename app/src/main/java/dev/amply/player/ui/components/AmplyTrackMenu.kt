package dev.amply.player.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.amply.player.model.Track
import dev.amply.player.model.UserAlbum

data class TrackCollectionContext(
    val collectionId: String,
    val title: String,
    val isAlbum: Boolean
)

class TrackActionHandler(
    val onOpenTrackMenu: (Track) -> Unit,
    val onAddToPlaylist: (Track) -> Unit,
    val onAddToAlbum: (Track) -> Unit = {},
    val onDownload: (Track) -> Unit,
    val onShare: (Track) -> Unit,
    val onOpenTrackMenuInCollection: (Track, TrackCollectionContext) -> Unit = { track, _ ->
        onOpenTrackMenu(track)
    }
)

val LocalTrackActionHandler = staticCompositionLocalOf<TrackActionHandler?> { null }

fun shareTrack(context: Context, track: Track, chooserTitle: String = "Share") {
    val shareText = track.permalinkUrl.takeIf { it.isNotBlank() }
        ?: "${track.artist} — ${track.title}"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}

@Composable
fun AmplyTrackActionsSheet(
    track: Track,
    isDownloading: Boolean,
    isThisTrackDownloading: Boolean = isDownloading,
    downloadError: String? = null,
    visible: Boolean = true,
    isLiked: Boolean = false,
    isDownloaded: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onAddToPlaylist: () -> Unit,
    onAddToAlbum: (() -> Unit)? = null,
    isInAlbumContext: Boolean? = null,
    removeFromCollectionLabel: String? = null,
    onRemoveFromCollection: (() -> Unit)? = null,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    AmplyFloatingSheet(
        visible = visible,
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AmplyArtwork(
                    primaryUrl = track.artworkUrl,
                    fallbackUrl = null,
                    contentDescription = track.title,
                    preferLarge = false,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.10f)
            )

            when (isInAlbumContext) {
                false -> {
                    // Inside a playlist: Add to album -> Add to playlist -> Remove from this playlist -> remaining items.
                    if (onAddToAlbum != null) {
                        TrackActionRow(
                            icon = Icons.Rounded.Album,
                            label = strings.addToAlbum,
                            onClick = {
                                onDismiss()
                                onAddToAlbum()
                            }
                        )
                    }
                    TrackActionRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = strings.addToPlaylist,
                        onClick = {
                            onDismiss()
                            onAddToPlaylist()
                        }
                    )
                    if (removeFromCollectionLabel != null && onRemoveFromCollection != null) {
                        TrackActionRow(
                            icon = Icons.Rounded.DeleteOutline,
                            label = removeFromCollectionLabel,
                            iconTint = MaterialTheme.colorScheme.error,
                            onClick = {
                                onDismiss()
                                onRemoveFromCollection()
                            }
                        )
                    }
                    if (onToggleLike != null) {
                        TrackActionRow(
                            icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            label = if (isLiked) strings.removeFromFavorites else strings.likeLabel,
                            iconTint = if (isLiked) MaterialTheme.colorScheme.primary else null,
                            onClick = {
                                onDismiss()
                                onToggleLike()
                            }
                        )
                    }
                }
                true -> {
                    // Inside an album: Add to album -> Remove from this album -> Add to playlist -> remaining items.
                    if (onAddToAlbum != null) {
                        TrackActionRow(
                            icon = Icons.Rounded.Album,
                            label = strings.addToAlbum,
                            onClick = {
                                onDismiss()
                                onAddToAlbum()
                            }
                        )
                    }
                    if (removeFromCollectionLabel != null && onRemoveFromCollection != null) {
                        TrackActionRow(
                            icon = Icons.Rounded.DeleteOutline,
                            label = removeFromCollectionLabel,
                            iconTint = MaterialTheme.colorScheme.error,
                            onClick = {
                                onDismiss()
                                onRemoveFromCollection()
                            }
                        )
                    }
                    TrackActionRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = strings.addToPlaylist,
                        onClick = {
                            onDismiss()
                            onAddToPlaylist()
                        }
                    )
                    if (onToggleLike != null) {
                        TrackActionRow(
                            icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            label = if (isLiked) strings.removeFromFavorites else strings.likeLabel,
                            iconTint = if (isLiked) MaterialTheme.colorScheme.primary else null,
                            onClick = {
                                onDismiss()
                                onToggleLike()
                            }
                        )
                    }
                }
                null -> {
                    if (onToggleLike != null) {
                        TrackActionRow(
                            icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            label = if (isLiked) strings.removeFromFavorites else strings.likeLabel,
                            iconTint = if (isLiked) MaterialTheme.colorScheme.primary else null,
                            onClick = {
                                onDismiss()
                                onToggleLike()
                            }
                        )
                    }
                    TrackActionRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = strings.addToPlaylist,
                        onClick = {
                            onDismiss()
                            onAddToPlaylist()
                        }
                    )
                    if (onAddToAlbum != null) {
                        TrackActionRow(
                            icon = Icons.Rounded.Album,
                            label = strings.addToAlbum,
                            onClick = {
                                onDismiss()
                                onAddToAlbum()
                            }
                        )
                    }
                }
            }
            if (isDownloaded) {
                TrackActionRow(
                    icon = Icons.Rounded.OfflinePin,
                    label = strings.downloaded,
                    enabled = false,
                    iconTint = MaterialTheme.colorScheme.primary,
                    activeDisabled = true,
                    onClick = {}
                )
            } else {
                TrackActionRow(
                    icon = Icons.Rounded.Download,
                    label = if (isThisTrackDownloading) strings.downloading else strings.download,
                    enabled = !isDownloading,
                    showSpinner = isThisTrackDownloading,
                    onClick = onDownload
                )
                if (!downloadError.isNullOrBlank()) {
                    Text(
                        text = downloadError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 48.dp, end = 12.dp, bottom = 4.dp)
                    )
                }
            }
            TrackActionRow(
                icon = Icons.Rounded.Share,
                label = strings.share,
                onClick = {
                    onDismiss()
                    onShare()
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmplyPlaylistPickerSheet(
    track: Track,
    albums: List<UserAlbum>,
    visible: Boolean = true,
    isAlbumMode: Boolean = false,
    onSelectAlbum: (UserAlbum) -> Unit,
    onCreateAlbumWithTrack: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    var creatingNew by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }

    LaunchedEffect(visible, track.id, isAlbumMode) {
        if (visible) {
            creatingNew = false
            newTitle = ""
            newDesc = ""
        }
    }

    AmplyFloatingSheet(
        visible = visible,
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isAlbumMode) strings.addToAlbum else strings.addToPlaylist,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Text(
                text = "${track.artist} — ${track.title}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp)
            )

            if (creatingNew) {
                Column(
                    modifier = Modifier.padding(horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text(if (isAlbumMode) strings.albumNameLabel else strings.playlistNameLabel) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text(strings.descOptionalLabel) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { creatingNew = false }) {
                            Text(strings.back)
                        }
                        Button(
                            enabled = newTitle.isNotBlank(),
                            onClick = {
                                onCreateAlbumWithTrack(newTitle, newDesc)
                                onDismiss()
                            }
                        ) {
                            Text(strings.createAndAdd)
                        }
                    }
                }
            } else {
                Surface(
                    onClick = { creatingNew = true },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (isAlbumMode) strings.newAlbumTitle else strings.newPlaylistTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                val availableAlbums = remember(albums, isAlbumMode) {
                    albums
                        .filter { it.id.isNotBlank() && it.isAlbum == isAlbumMode }
                        .distinctBy { it.id }
                }
                if (availableAlbums.isEmpty()) {
                    Text(
                        text = if (isAlbumMode) strings.pickerNoAlbums else strings.pickerNoPlaylists,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            items = availableAlbums,
                            key = { it.id },
                            contentType = { "playlist_picker_row" }
                        ) { album ->
                            val alreadyIn = track.id in album.trackIds
                            Surface(
                                onClick = {
                                    onSelectAlbum(album)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isAlbumMode) Icons.Rounded.Album else Icons.AutoMirrored.Rounded.QueueMusic,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sourceLabel = if (!album.soundCloudPlaylistId.isNullOrBlank()) {
                                            "SoundCloud • ${strings.formatTrackCount(album.trackIds.size)}"
                                        } else {
                                            strings.formatTrackCount(album.trackIds.size)
                                        }
                                        Text(
                                            text = sourceLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (alreadyIn) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = strings.alreadyAdded,
                                            tint = MaterialTheme.colorScheme.primary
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
}

@Composable
private fun TrackActionRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    iconTint: androidx.compose.ui.graphics.Color? = null,
    showSpinner: Boolean = false,
    activeDisabled: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val showFullContrast = enabled || activeDisabled || showSpinner
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .amplyPressScale(interactionSource, 0.98f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val baseTint = iconTint ?: MaterialTheme.colorScheme.onSurfaceVariant
        if (showSpinner) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (showFullContrast) baseTint else baseTint.copy(alpha = 0.5f)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (showFullContrast) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            }
        )
    }
}

@Composable
fun AmplyCreateCollectionSheet(
    visible: Boolean,
    isAlbum: Boolean,
    onCreate: (title: String, description: String, isAlbum: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    LaunchedEffect(visible, isAlbum) {
        if (visible) {
            title = ""
            desc = ""
        }
    }

    AmplyFloatingSheet(
        visible = visible,
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isAlbum) strings.newAlbumTitle else strings.newPlaylistTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(strings.nameLabel) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            )
            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text(strings.descOptionalLabel) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(strings.cancel)
                }
                Button(
                    enabled = title.isNotBlank(),
                    shape = RoundedCornerShape(20.dp),
                    onClick = {
                        onCreate(title, desc, isAlbum)
                        onDismiss()
                    }
                ) {
                    Text(strings.create)
                }
            }
        }
    }
}

fun formatCollectionShareHeader(
    album: UserAlbum,
    strings: dev.amply.player.i18n.AmplyStrings
): String {
    val prefix = if (album.isAlbum) strings.albumSharePrefix else strings.playlistSharePrefix
    return "$prefix: ${album.title.trim()}"
}

fun formatCollectionShareText(
    album: UserAlbum,
    allKnownTracks: Map<String, Track>,
    strings: dev.amply.player.i18n.AmplyStrings
): String {
    val tracks = album.trackIds.distinct().mapNotNull { allKnownTracks[it] }
    val count = tracks.size.coerceAtLeast(album.trackIds.distinct().size)
    val header = buildString {
        append(formatCollectionShareHeader(album, strings))
        if (count > 0) {
            append(" (")
            append(strings.formatTrackCount(count))
            append(")")
        }
    }
    val headerBlock = buildList {
        add(header)
        val cleanDesc = album.description.trim()
        if (cleanDesc.isNotEmpty()) {
            add(cleanDesc)
        }
    }
    if (tracks.isEmpty()) {
        return headerBlock.joinToString("\n")
    }
    val trackLines = tracks.mapIndexed { idx, track ->
        val artist = track.artist.trim()
        val title = track.title.trim()
        val trackLabel = when {
            artist.isNotEmpty() && title.isNotEmpty() -> "$artist — $title"
            title.isNotEmpty() -> title
            else -> artist
        }
        val url = track.permalinkUrl.trim().takeIf { it.startsWith("http") }
        buildString {
            append("${idx + 1}. ")
            append(trackLabel)
            if (url != null) {
                append("\n   ")
                append(url)
            }
        }
    }
    return buildString {
        append(headerBlock.joinToString("\n"))
        append("\n\n")
        append(trackLines.joinToString("\n"))
    }
}

fun shareCollectionText(
    context: Context,
    text: String,
    subject: String,
    chooserTitle: String = "Share"
) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TITLE, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}

private enum class CollectionSheetStep {
    MENU,
    RENAME,
    SHARE_PREVIEW,
    CONFIRM_DELETE
}

@Composable
fun AmplyCollectionActionsSheet(
    visible: Boolean,
    album: UserAlbum,
    allKnownTracks: Map<String, Track>,
    onRename: (String) -> Unit,
    onShare: (text: String, subject: String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    var step by remember { mutableStateOf(CollectionSheetStep.MENU) }
    var renameText by remember { mutableStateOf(album.title) }
    val shareSubject = remember(album.title, album.isAlbum, strings.languageCode) {
        formatCollectionShareHeader(album, strings)
    }
    val shareText = remember(album, allKnownTracks, strings.languageCode) {
        formatCollectionShareText(album, allKnownTracks, strings)
    }

    LaunchedEffect(visible, album.id) {
        if (visible) {
            step = CollectionSheetStep.MENU
            renameText = album.title
        }
    }

    AmplyFloatingSheet(
        visible = visible,
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                (fadeIn(tween(170)) togetherWith fadeOut(tween(120)))
                    .using(SizeTransform(clip = false))
            },
            label = "collection_sheet_step"
        ) { currentStep ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (currentStep) {
                CollectionSheetStep.MENU -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (album.isAlbum) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = if (album.isAlbum) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = album.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = strings.formatTrackCount(album.trackIds.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.10f)
                    )

                    TrackActionRow(
                        icon = Icons.Rounded.Edit,
                        label = strings.renameAction,
                        onClick = {
                            renameText = album.title
                            step = CollectionSheetStep.RENAME
                        }
                    )
                    TrackActionRow(
                        icon = Icons.Rounded.Share,
                        label = strings.share,
                        onClick = { step = CollectionSheetStep.SHARE_PREVIEW }
                    )
                    TrackActionRow(
                        icon = Icons.Rounded.DeleteOutline,
                        label = if (album.isAlbum) strings.deleteAlbumAction else strings.deletePlaylistAction,
                        iconTint = MaterialTheme.colorScheme.error,
                        onClick = { step = CollectionSheetStep.CONFIRM_DELETE }
                    )
                }

                CollectionSheetStep.RENAME -> {
                    Text(
                        text = if (album.isAlbum) strings.renameAlbumTitle else strings.renamePlaylistTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text(strings.nameLabel) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    )
                    val trimmed = renameText.trim()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { step = CollectionSheetStep.MENU }) {
                            Text(strings.cancel)
                        }
                        Button(
                            enabled = trimmed.isNotEmpty() && trimmed != album.title,
                            shape = RoundedCornerShape(20.dp),
                            onClick = {
                                onDismiss()
                                onRename(trimmed)
                            }
                        ) {
                            Text(strings.save)
                        }
                    }
                }

                CollectionSheetStep.SHARE_PREVIEW -> {
                    Text(
                        text = strings.sharePreviewTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .padding(horizontal = 4.dp)
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            item {
                                Text(
                                    text = shareText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { step = CollectionSheetStep.MENU }) {
                            Text(strings.back)
                        }
                        Button(
                            shape = RoundedCornerShape(20.dp),
                            onClick = {
                                onDismiss()
                                onShare(shareText, shareSubject)
                            }
                        ) {
                            Text(strings.share)
                        }
                    }
                }

                CollectionSheetStep.CONFIRM_DELETE -> {
                    Text(
                        text = strings.deleteCollectionConfirmTitle(album.title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    Text(
                        text = strings.deleteCollectionConfirmSub,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { step = CollectionSheetStep.MENU }) {
                            Text(strings.cancel)
                        }
                        Button(
                            shape = RoundedCornerShape(20.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            onClick = {
                                onDismiss()
                                onDelete()
                            }
                        ) {
                            Text(strings.delete)
                        }
                    }
                }
                }
            }
        }
    }
}
