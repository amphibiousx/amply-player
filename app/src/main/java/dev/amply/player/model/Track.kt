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
    val artistId: String = ""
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
    val artworkUrl: String = ""
)

@Immutable
data class SoundCloudAlbumSummary(
    val id: String,
    val title: String,
    val artist: String = "",
    val artworkUrl: String = "",
    val trackCount: Int = 0,
    val trackIds: List<String> = emptyList(),
    val description: String = ""
)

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
    TWICE("2x"),
    ALL("∞")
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
