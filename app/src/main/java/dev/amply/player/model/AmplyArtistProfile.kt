package dev.amply.player.model

import androidx.compose.runtime.Immutable

enum class AmplyProfileTab(val label: String) {
    UPLOADS("Треки"),
    PLAYLISTS("Плейлисты"),
    REPOSTS("Репосты"),
    LIKES("Лайки")
}

@Immutable
data class AmplyArtistPlaylist(
    val id: String,
    val title: String,
    val trackCount: Int,
    val artworkUrl: String? = null
)

@Immutable
data class AmplyArtistProfile(
    val id: String,
    val name: String,
    val username: String = "",
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val bio: String = "",
    val city: String = "",
    val country: String = "",
    val isVerified: Boolean = false,
    val isFollowing: Boolean = false,
    val followersCount: Int = 0,
    val followingsCount: Int = 0,
    val trackCount: Int = 0,
    val playlistCount: Int = 0,
    val likesCount: Int = 0,
    val uploads: List<Track> = emptyList(),
    val playlists: List<AmplyArtistPlaylist> = emptyList(),
    val reposts: List<Track> = emptyList(),
    val likes: List<Track> = emptyList(),
    val uploadsNextHref: String? = null,
    val playlistsNextHref: String? = null,
    val repostsNextHref: String? = null,
    val likesNextHref: String? = null,
    val uploadsError: String? = null,
    val playlistsError: String? = null,
    val repostsError: String? = null,
    val likesError: String? = null,
    val likesLoaded: Boolean = false,
    val likesHidden: Boolean = false
)
