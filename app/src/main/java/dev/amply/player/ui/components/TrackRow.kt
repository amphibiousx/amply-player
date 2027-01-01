package dev.amply.player.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.amply.player.model.Track

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: Track,
    isLiked: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier,
    showPlayingHighlight: Boolean = true,
    showLikeButton: Boolean = true,
    showLikeOnlyWhenLiked: Boolean = false,
    horizontalPadding: Dp = 16.dp,
    trailingEndPadding: Dp = 6.dp,
    artworkSize: Dp = 48.dp,
    isDownloading: Boolean = false,
    isDownloaded: Boolean = false
) {
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    val trackActions = LocalTrackActionHandler.current
    val haptics = LocalHapticFeedback.current
    val highlight = isCurrent && showPlayingHighlight
    val contentAlpha = if (track.isUnavailable) 0.62f else 1f
    val statusSuffix = when {
        !track.isUnavailable -> ""
        track.unavailableReason == "geo" -> " • ${strings.trackGeoBlockedLabel}"
        track.unavailableReason == "preview" -> " • ${strings.trackPreviewOnlyLabel}"
        else -> " • ${strings.trackUnavailableLabel}"
    }
    val renderLike = showLikeButton && (!showLikeOnlyWhenLiked || isLiked)

    Row(
        modifier = modifier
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
            .padding(start = horizontalPadding, end = trailingEndPadding, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .requiredSize(artworkSize)
                .clip(RoundedCornerShape(12.dp))
        ) {
            AmplyArtwork(
                primaryUrl = track.artworkUrl,
                contentDescription = track.title,
                preferLarge = false,
                contentScale = ContentScale.Crop,
                placeholderBackground = if (highlight) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                placeholderTint = if (highlight) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
                color = if (highlight) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onBackground.copy(alpha = contentAlpha)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isDownloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.6.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (isDownloaded) {
                    Icon(
                        imageVector = Icons.Rounded.OfflinePin,
                        contentDescription = strings.downloaded,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.80f),
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = "${track.artist}$statusSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha * 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (renderLike) {
            IconButton(
                onClick = onToggleLike,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = strings.likeLabel,
                    tint = if (isLiked) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (trackActions != null) {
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
