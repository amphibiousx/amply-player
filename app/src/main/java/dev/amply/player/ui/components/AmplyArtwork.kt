package dev.amply.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale

fun sanitizeImageUrl(raw: String?): String? {
    val clean = raw?.trim().orEmpty()
    if (clean.isEmpty() || clean.equals("null", ignoreCase = true)) return null
    return when {
        clean.startsWith("http://", ignoreCase = true) && clean.contains("sndcdn.com", ignoreCase = true) ->
            "https://" + clean.substringAfter("://")
        clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("content://", ignoreCase = true) ||
            clean.startsWith("file://", ignoreCase = true) -> clean
        else -> null
    }
}

private val scSizeRegex = Regex("""-(large|t500x500|t300x300|t200x200|small|mini|badge|tiny)(?=\.[a-zA-Z]+(\?|$))""")

private fun expandSoundCloudVariants(url: String, preferLarge: Boolean): List<String> {
    if (!scSizeRegex.containsMatchIn(url)) return listOf(url)
    val order = if (preferLarge) {
        listOf("-t500x500", "-t300x300", "-large")
    } else {
        listOf("-t300x300", "-large", "-t500x500")
    }
    return buildList {
        order.forEach { suffix -> add(url.replace(scSizeRegex, suffix)) }
        add(url)
    }.distinct()
}

private fun buildArtworkCandidates(
    primaryUrl: String?,
    fallbackUrl: String?,
    preferLarge: Boolean
): List<String> = buildList {
    sanitizeImageUrl(primaryUrl)?.let { addAll(expandSoundCloudVariants(it, preferLarge)) }
    sanitizeImageUrl(fallbackUrl)?.let { addAll(expandSoundCloudVariants(it, preferLarge)) }
}.distinct()

@Composable
fun AmplyArtwork(
    primaryUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    fallbackUrl: String? = null,
    preferLarge: Boolean = false,
    placeholderIcon: ImageVector = Icons.Rounded.MusicNote,
    placeholderIconSize: Dp = 24.dp,
    placeholderBackground: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    placeholderTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    contentScale: ContentScale = ContentScale.Crop,
    placeholderContent: (@Composable () -> Unit)? = null
) {
    val hasSource = !primaryUrl.isNullOrBlank() || !fallbackUrl.isNullOrBlank()
    Box(
        modifier = modifier
            .clipToBounds()
            .background(placeholderBackground),
        contentAlignment = Alignment.Center
    ) {
        if (!hasSource) {
            if (placeholderContent != null) {
                placeholderContent()
            } else {
                Icon(
                    imageVector = placeholderIcon,
                    contentDescription = null,
                    tint = placeholderTint,
                    modifier = Modifier.size(placeholderIconSize)
                )
            }
            return@Box
        }

        val appContext = LocalContext.current.applicationContext
        val candidates = remember(primaryUrl, fallbackUrl, preferLarge) {
            buildArtworkCandidates(primaryUrl, fallbackUrl, preferLarge)
        }
        var candidateIndex by remember(candidates) { mutableIntStateOf(0) }
        val activeUrl = candidates.getOrNull(candidateIndex)

        if (activeUrl != null) {
            val decodeSizePx = if (preferLarge) 720 else 192
            val cacheKey = "${activeUrl}_$decodeSizePx"
            val request = remember(appContext, activeUrl, decodeSizePx, preferLarge) {
                ImageRequest.Builder(appContext)
                    .data(activeUrl)
                    .memoryCacheKey(cacheKey)
                    .diskCacheKey(activeUrl)
                    .size(decodeSizePx, decodeSizePx)
                    .scale(Scale.FILL)
                    .precision(if (preferLarge) Precision.INEXACT else Precision.EXACT)
                    .allowHardware(true)
                    .crossfade(if (preferLarge) 180 else 0)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onError = {
                    if (candidateIndex < candidates.lastIndex) {
                        candidateIndex += 1
                    } else {
                        candidateIndex = candidates.size
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (placeholderContent != null) {
            placeholderContent()
        } else {
            Icon(
                imageVector = placeholderIcon,
                contentDescription = null,
                tint = placeholderTint,
                modifier = Modifier.size(placeholderIconSize)
            )
        }
    }
}
