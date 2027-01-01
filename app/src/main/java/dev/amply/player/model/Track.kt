package dev.amply.player.model

import androidx.compose.runtime.Immutable

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val genre: String = "SoundCloud",
    val transcodingUrl: String = "",
    val artworkUrl: String = "",
    val permalinkUrl: String = "",
    val isFromNetwork: Boolean = false,
    val artistId: String = "",
    val isUnavailable: Boolean = false,
    val unavailableReason: String = ""
)

@Immutable
data class PlayEvent(
    val trackId: String,
    val artist: String,
    val genre: String,
    val playedMs: Long,
    val timestampMs: Long,
    val skipped: Boolean = false,
    val isHidden: Boolean = false
)

enum class FavoriteSource {
    LOCAL,
    ONLINE,
    BOTH
}

@Immutable
data class UserAlbum(
    val id: String,
    val title: String,
    val description: String = "",
    val trackIds: List<String> = emptyList(),
    val soundCloudPlaylistId: String? = null,
    val isAlbum: Boolean = false,
    val artworkUrl: String = "",
    val trackAddedAt: Map<String, Long> = emptyMap()
)

@Immutable
data class SoundCloudAlbumSummary(
    val id: String,
    val title: String,
    val artist: String = "",
    val artworkUrl: String = "",
    val trackCount: Int = 0,
    val trackIds: List<String> = emptyList(),
    val description: String = "",
    val trackAddedAt: Map<String, Long> = emptyMap()
)

enum class TrackSortOption {
    DATE_ADDED,
    TITLE,
    ARTIST,
    DURATION
}

enum class SortDirection {
    DESC,
    ASC
}

enum class SortScreenType {
    FAVORITES,
    HISTORY,
    PLAYLIST,
    ALBUM
}

@Immutable
data class SortConfig(
    val option: TrackSortOption = TrackSortOption.DATE_ADDED,
    val direction: SortDirection = SortDirection.DESC
)

fun defaultSortConfigFor(@Suppress("UNUSED_PARAMETER") screen: SortScreenType): SortConfig =
    SortConfig(option = TrackSortOption.DATE_ADDED, direction = SortDirection.DESC)

fun defaultSortDirectionFor(option: TrackSortOption): SortDirection = when (option) {
    TrackSortOption.DATE_ADDED -> SortDirection.DESC
    TrackSortOption.TITLE -> SortDirection.ASC
    TrackSortOption.ARTIST -> SortDirection.ASC
    TrackSortOption.DURATION -> SortDirection.DESC
}

fun nextMonotonicTimestamp(existing: Map<String, Long>): Long {
    val now = System.currentTimeMillis()
    val maxExisting = existing.values.maxOrNull() ?: 0L
    return maxOf(now, maxExisting + 1L)
}

fun sortTracks(
    tracks: List<Track>,
    config: SortConfig,
    timestampsMs: Map<String, Long>
): List<Track> {
    val unique = tracks.distinctBy { it.id }
    if (unique.size <= 1) return unique
    val indexed = unique.withIndex()
    val sorted = when (config.option) {
        TrackSortOption.DATE_ADDED -> {
            if (config.direction == SortDirection.DESC) {
                indexed.sortedWith(
                    compareByDescending<IndexedValue<Track>> { timestampsMs[it.value.id] ?: 0L }
                        .thenBy { it.index }
                )
            } else {
                indexed.sortedWith(
                    compareBy<IndexedValue<Track>> { timestampsMs[it.value.id] ?: 0L }
                        .thenByDescending { it.index }
                )
            }
        }
        TrackSortOption.TITLE -> {
            val base = Comparator<IndexedValue<Track>> { a, b ->
                val cmp = a.value.title.compareTo(b.value.title, ignoreCase = true)
                if (cmp != 0) cmp
                else a.value.artist.compareTo(b.value.artist, ignoreCase = true)
                    .takeIf { it != 0 } ?: a.index.compareTo(b.index)
            }
            indexed.sortedWith(if (config.direction == SortDirection.ASC) base else base.reversed())
        }
        TrackSortOption.ARTIST -> {
            val base = Comparator<IndexedValue<Track>> { a, b ->
                val cmp = a.value.artist.compareTo(b.value.artist, ignoreCase = true)
                if (cmp != 0) cmp
                else a.value.title.compareTo(b.value.title, ignoreCase = true)
                    .takeIf { it != 0 } ?: a.index.compareTo(b.index)
            }
            indexed.sortedWith(if (config.direction == SortDirection.ASC) base else base.reversed())
        }
        TrackSortOption.DURATION -> {
            if (config.direction == SortDirection.DESC) {
                indexed.sortedWith(
                    compareByDescending<IndexedValue<Track>> { it.value.durationMs }
                        .thenBy { it.value.title.lowercase() }
                        .thenBy { it.index }
                )
            } else {
                indexed.sortedWith(
                    compareBy<IndexedValue<Track>> { it.value.durationMs }
                        .thenBy { it.value.title.lowercase() }
                        .thenBy { it.index }
                )
            }
        }
    }
    return sorted.map { it.value }
}

@Immutable
data class AccountState(
    val isLoggedIn: Boolean = false,
    val username: String = "Гость",
    val provider: String = "guest",
    val avatarLetter: String = "Г",
    val userId: String = "",
    val avatarUrl: String = "",
    val bio: String = "",
    val handle: String = "",
    val permalinkUrl: String = "",
    val followersCount: Int = -1,
    val trackCount: Int = -1,
    // Local Amply profile overrides (never pushed to SoundCloud servers).
    val localAvatarPath: String = "",
    val localDisplayName: String = "",
    val localFirstName: String = "",
    val localLastName: String = "",
    val localCity: String = "",
    val localBio: String = ""
) {
    val effectiveDisplayName: String
        get() = localDisplayName.ifBlank { username }

    val effectiveBio: String
        get() = localBio.ifBlank { bio }

    val effectiveAvatarUrl: String
        get() {
            val local = localAvatarPath.trim()
            if (local.isNotEmpty() && java.io.File(local).exists()) {
                return "file://$local"
            }
            return avatarUrl
        }

    val effectiveLetter: String
        get() = effectiveDisplayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: avatarLetter
}

enum class SessionStatus {
    GUEST,
    ACTIVE,
    EXPIRED
}

@Immutable
data class PendingPlaylistOp(
    val id: String,
    val action: String, // "CREATE", "ADD", "REMOVE"
    val localAlbumId: String,
    val soundCloudPlaylistId: String = "",
    val title: String = "",
    val description: String = "",
    val trackId: String = "",
    val timestampMs: Long = 0L
)

enum class RepeatModeOption(val label: String) {
    OFF("Выкл"),
    ONCE("1"),
    INFINITE("∞")
}

enum class OverlayRoute {
    NONE,
    ACCOUNT,
    STATS,
    TRANSFER,
    SETTINGS
}

enum class StatsPeriod(val label: String) {
    WEEK("Неделя"),
    MONTH("Месяц"),
    YEAR("Год"),
    ALL("Всё")
}
