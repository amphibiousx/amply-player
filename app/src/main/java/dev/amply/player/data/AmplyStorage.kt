package dev.amply.player.data

import android.content.Context
import dev.amply.player.i18n.AmplyLanguageMode
import dev.amply.player.model.AccountState
import dev.amply.player.model.FavoriteSource
import dev.amply.player.model.PendingPlaylistOp
import dev.amply.player.model.PlayEvent
import dev.amply.player.model.RepeatModeOption
import dev.amply.player.model.SortConfig
import dev.amply.player.model.SortDirection
import dev.amply.player.model.SortScreenType
import dev.amply.player.model.SoundCloudAlbumSummary
import dev.amply.player.model.Track
import dev.amply.player.model.TrackSortOption
import dev.amply.player.model.UserAlbum
import dev.amply.player.model.defaultSortConfigFor
import dev.amply.player.player.AmplyThemeMode
import dev.amply.player.player.AmplyUiState
import dev.amply.player.ui.theme.AmplyAppearanceSettings
import dev.amply.player.ui.theme.AmplyDividerStyle
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class AmplyStorage(context: Context) {

    private val stateFile = File(context.filesDir, "amply_state.json")
    private val backupManager = AmplyBackupManager(stateFile)
    private val prefs = context.getSharedPreferences("amply_prefs", Context.MODE_PRIVATE)

    fun isOnboardingCompleted(): Boolean =
        prefs.getBoolean("onboarding_completed", false)

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean("onboarding_completed", completed).apply()
    }

    fun loadSortConfigs(): Map<SortScreenType, SortConfig> = buildMap {
        SortScreenType.entries.forEach { screen ->
            val fallback = defaultSortConfigFor(screen)
            val option = prefs.getString("sort_${screen.name}_option", null)
                ?.let { runCatching { TrackSortOption.valueOf(it) }.getOrNull() }
                ?: fallback.option
            val direction = prefs.getString("sort_${screen.name}_direction", null)
                ?.let { runCatching { SortDirection.valueOf(it) }.getOrNull() }
                ?: fallback.direction
            put(screen, SortConfig(option = option, direction = direction))
        }
    }

    fun saveSortConfig(screen: SortScreenType, config: SortConfig) {
        prefs.edit()
            .putString("sort_${screen.name}_option", config.option.name)
            .putString("sort_${screen.name}_direction", config.direction.name)
            .apply()
    }


    fun save(state: AmplyUiState) {
        runCatching {
            val root = JSONObject()

            root.put("account", JSONObject().apply {
                put("isLoggedIn", state.account.isLoggedIn)
                put("username", state.account.username)
                put("provider", state.account.provider)
                put("avatarLetter", state.account.avatarLetter)
                put("userId", state.account.userId)
                put("avatarUrl", state.account.avatarUrl)
                put("bio", state.account.bio)
                put("handle", state.account.handle)
                put("permalinkUrl", state.account.permalinkUrl)
                put("followersCount", state.account.followersCount)
                put("trackCount", state.account.trackCount)
                put("localAvatarPath", state.account.localAvatarPath)
                put("localDisplayName", state.account.localDisplayName)
                put("localFirstName", state.account.localFirstName)
                put("localLastName", state.account.localLastName)
                put("localCity", state.account.localCity)
                put("localBio", state.account.localBio)
            })
            root.put("onlineLikesSyncEnabled", state.onlineLikesSyncEnabled)
            root.put("languageMode", state.languageMode.name)
            root.put("themeMode", state.themeMode.name)
            root.put("dynamicColorEnabled", state.dynamicColorEnabled)
            root.put("linkPromptDismissed", state.linkPromptDismissed)
            root.put("accentPresetIndex", state.accentPresetIndex)
            root.put("sectionCornerDp", state.appearance.sectionCornerDp)
            root.put("separateHeaders", state.appearance.separateHeaders)
            root.put("dividerStyle", state.appearance.dividerStyle.name)
            root.put("highQualityAudio", state.highQualityAudio)
            root.put("gaplessPlayback", state.gaplessPlayback)
            root.put("crossfadeEnabled", state.crossfadeEnabled)
            root.put("crossfadeSeconds", state.crossfadeSeconds.toDouble())
            root.put("delayBetweenTracksSec", state.delayBetweenTracksSec)
            root.put("hapticScrubEnabled", state.hapticScrubEnabled)
            root.put("repeatMode", state.repeatMode.name)
            root.put("isShuffleEnabled", state.isShuffleEnabled)

            root.put("statsVersion", state.statsVersion)
            root.put("totalListeningMs", state.totalListeningMs)
            root.put("sessionTracksPlayed", state.sessionTracksPlayed)

            val byDayObj = JSONObject()
            state.listeningByDay.forEach { (k, v) -> byDayObj.put(k, v) }
            root.put("listeningByDay", byDayObj)

            val historyArr = JSONArray()
            state.playHistory.takeLast(MAX_PLAY_HISTORY).forEach { ev ->
                historyArr.put(
                    JSONObject()
                        .put("trackId", ev.trackId)
                        .put("artist", ev.artist)
                        .put("genre", ev.genre)
                        .put("playedMs", ev.playedMs)
                        .put("timestampMs", ev.timestampMs)
                        .put("skipped", ev.skipped)
                        .put("isHidden", ev.isHidden)
                )
            }
            root.put("playHistory", historyArr)

            val genresObj = JSONObject()
            state.genreCounts.forEach { (k, v) -> genresObj.put(k, v) }
            root.put("genreCounts", genresObj)

            val artistsObj = JSONObject()
            state.artistPlayCounts.forEach { (k, v) -> artistsObj.put(k, v) }
            root.put("artistPlayCounts", artistsObj)

            root.put("artistAvatarCacheVersion", state.artistAvatarCacheVersion)

            val artistArtsObj = JSONObject()
            state.artistArtworks.forEach { (k, v) ->
                if (v.isNotBlank() && !v.equals("null", ignoreCase = true)) artistArtsObj.put(k, v)
            }
            root.put("artistArtworks", artistArtsObj)

            val artistAvatarsByIdObj = JSONObject()
            state.artistAvatarsById.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank() && !v.equals("null", ignoreCase = true)) {
                    artistAvatarsByIdObj.put(k, v)
                }
            }
            root.put("artistAvatarsById", artistAvatarsByIdObj)

            val artistIdByNameObj = JSONObject()
            state.artistIdByName.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) artistIdByNameObj.put(k, v)
            }
            root.put("artistIdByName", artistIdByNameObj)

            val artistFollowersObj = JSONObject()
            state.artistFollowers.forEach { (k, v) -> if (v > 0) artistFollowersObj.put(k, v) }
            root.put("artistFollowers", artistFollowersObj)

            val knownArr = JSONArray()
            state.allKnownTracks.values.forEach { knownArr.put(trackToJson(it)) }
            root.put("allKnownTracks", knownArr)

            val favArr = JSONArray()
            state.favoriteTrackIds.forEach { favArr.put(it) }
            root.put("favoriteTrackIds", favArr)

            val favLikedAtObj = JSONObject()
            state.favoriteLikedAt.forEach { (tid, ts) ->
                if (tid.isNotBlank() && ts > 0L) favLikedAtObj.put(tid, ts)
            }
            root.put("favoriteLikedAt", favLikedAtObj)

            val favSourcesObj = JSONObject()
            state.favoriteSources.forEach { (tid, src) ->
                if (tid.isNotBlank()) favSourcesObj.put(tid, src.name)
            }
            root.put("favoriteSources", favSourcesObj)

            val pendingLikesObj = JSONObject()
            state.pendingLikeOps.forEach { (tid, desiredLiked) ->
                if (tid.isNotBlank()) pendingLikesObj.put(tid, desiredLiked)
            }
            root.put("pendingLikeOps", pendingLikesObj)

            val recentArr = JSONArray()
            state.recentlyPlayed.distinctBy { it.id }.take(MAX_RECENTLY_PLAYED).forEach { recentArr.put(it.id) }
            root.put("recentlyPlayedIds", recentArr)

            val queueArr = JSONArray()
            state.queue.forEach { queueArr.put(it.id) }
            root.put("queueIds", queueArr)

            state.currentTrack?.let { root.put("currentTrackId", it.id) }

            val albumsArr = JSONArray()
            state.albums.forEach { album ->
                val tids = JSONArray()
                album.trackIds.forEach { tids.put(it) }
                val addedAtObj = JSONObject()
                album.trackAddedAt.forEach { (tid, ts) ->
                    if (tid.isNotBlank() && ts > 0L) addedAtObj.put(tid, ts)
                }
                albumsArr.put(
                    JSONObject()
                        .put("id", album.id)
                        .put("title", album.title)
                        .put("description", album.description)
                        .put("trackIds", tids)
                        .put("trackAddedAt", addedAtObj)
                        .put("isAlbum", album.isAlbum)
                        .put("artworkUrl", album.artworkUrl)
                        .apply {
                            album.soundCloudPlaylistId?.takeIf { it.isNotBlank() }?.let {
                                put("soundCloudPlaylistId", it)
                            }
                        }
                )
            }
            root.put("albums", albumsArr)

            val syncedAlbumsArr = JSONArray()
            state.syncedAlbums.forEach { album ->
                val tids = JSONArray()
                album.trackIds.forEach { tids.put(it) }
                val addedAtObj = JSONObject()
                album.trackAddedAt.forEach { (tid, ts) ->
                    if (tid.isNotBlank() && ts > 0L) addedAtObj.put(tid, ts)
                }
                syncedAlbumsArr.put(
                    JSONObject()
                        .put("id", album.id)
                        .put("title", album.title)
                        .put("artist", album.artist)
                        .put("artworkUrl", album.artworkUrl)
                        .put("trackCount", album.trackCount)
                        .put("description", album.description)
                        .put("trackIds", tids)
                        .put("trackAddedAt", addedAtObj)
                )
            }
            root.put("syncedAlbums", syncedAlbumsArr)

            val deletedAlbumIdsArr = JSONArray()
            state.deletedAlbumIds.forEach { if (it.isNotBlank()) deletedAlbumIdsArr.put(it) }
            root.put("deletedAlbumIds", deletedAlbumIdsArr)

            val deletedScPlaylistIdsArr = JSONArray()
            state.deletedSoundCloudPlaylistIds.forEach { if (it.isNotBlank()) deletedScPlaylistIdsArr.put(it) }
            root.put("deletedSoundCloudPlaylistIds", deletedScPlaylistIdsArr)

            val uploadedIdsArr = JSONArray()
            state.uploadedTrackIds.forEach { if (it.isNotBlank()) uploadedIdsArr.put(it) }
            root.put("uploadedTrackIds", uploadedIdsArr)

            val downloadedIdsArr = JSONArray()
            state.downloadedTrackIds.forEach { if (it.isNotBlank()) downloadedIdsArr.put(it) }
            root.put("downloadedTrackIds", downloadedIdsArr)

            val recentSearchesArr = JSONArray()
            state.recentSearchQueries.take(8).forEach { if (it.isNotBlank()) recentSearchesArr.put(it) }
            root.put("recentSearchQueries", recentSearchesArr)

            val followingArr = JSONArray()
            state.followingArtists.forEach { if (it.isNotBlank()) followingArr.put(it) }
            root.put("followingArtists", followingArr)

            val unfollowedArr = JSONArray()
            state.unfollowedArtists.forEach { if (it.isNotBlank()) unfollowedArr.put(it) }
            root.put("unfollowedArtists", unfollowedArr)

            val pendingFollowObj = JSONObject()
            state.pendingFollowOps.forEach { (aid, desired) ->
                if (aid.isNotBlank()) pendingFollowObj.put(aid, desired)
            }
            root.put("pendingFollowOps", pendingFollowObj)

            val pendingPlaylistArr = JSONArray()
            state.pendingPlaylistOps.forEach { op ->
                pendingPlaylistArr.put(
                    JSONObject()
                        .put("id", op.id)
                        .put("action", op.action)
                        .put("localAlbumId", op.localAlbumId)
                        .put("soundCloudPlaylistId", op.soundCloudPlaylistId)
                        .put("title", op.title)
                        .put("description", op.description)
                        .put("trackId", op.trackId)
                        .put("timestampMs", op.timestampMs)
                )
            }
            root.put("pendingPlaylistOps", pendingPlaylistArr)

            val stateScore = state.allKnownTracks.size +
                state.favoriteTrackIds.size +
                state.albums.size +
                state.playHistory.size +
                state.followingArtists.size +
                state.downloadedTrackIds.size
            backupManager.writeAtomicWithBackup(root.toString(), precomputedScore = stateScore)
        }
    }

    fun load(): AmplyUiState? {
        val rawText = backupManager.loadPrimaryOrRecover() ?: return null
        return runCatching {
            val root = JSONObject(rawText)

            val accObj = root.optJSONObject("account")
            val account = if (accObj != null) {
                AccountState(
                    isLoggedIn = accObj.optBoolean("isLoggedIn", false),
                    username = accObj.optString("username", "Гость"),
                    provider = accObj.optString("provider", "guest"),
                    avatarLetter = accObj.optString("avatarLetter", "Г"),
                    userId = accObj.optString("userId", ""),
                    avatarUrl = accObj.optString("avatarUrl", ""),
                    bio = accObj.optString("bio", ""),
                    handle = accObj.optString("handle", ""),
                    permalinkUrl = accObj.optString("permalinkUrl", ""),
                    followersCount = accObj.optInt("followersCount", -1),
                    trackCount = accObj.optInt("trackCount", -1),
                    localAvatarPath = accObj.optString("localAvatarPath", ""),
                    localDisplayName = accObj.optString("localDisplayName", ""),
                    localFirstName = accObj.optString("localFirstName", ""),
                    localLastName = accObj.optString("localLastName", ""),
                    localCity = accObj.optString("localCity", ""),
                    localBio = accObj.optString("localBio", "")
                )
            } else AccountState()

            val knownMap = mutableMapOf<String, Track>()
            val knownArr = root.optJSONArray("allKnownTracks") ?: JSONArray()
            for (i in 0 until knownArr.length()) {
                val t = jsonToTrack(knownArr.optJSONObject(i) ?: continue)
                knownMap[t.id] = t
            }

            val favIds = mutableSetOf<String>()
            val favArr = root.optJSONArray("favoriteTrackIds") ?: JSONArray()
            for (i in 0 until favArr.length()) {
                favArr.optString(i).takeIf { it.isNotBlank() }?.let(favIds::add)
            }

            val favLikedAt = mutableMapOf<String, Long>()
            root.optJSONObject("favoriteLikedAt")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val ts = obj.optLong(k, 0L)
                    if (k.isNotBlank() && ts > 0L) favLikedAt[k] = ts
                }
            }
            // Backfill legacy favorites without timestamps (prior append order: last = newest).
            var favSeq = 1L
            favIds.forEach { tid ->
                if (tid !in favLikedAt) {
                    favLikedAt[tid] = favSeq++
                }
            }

            val favSources = mutableMapOf<String, FavoriteSource>()
            root.optJSONObject("favoriteSources")?.let { fsObj ->
                val keys = fsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = runCatching { FavoriteSource.valueOf(fsObj.optString(k)) }.getOrNull()
                    if (k.isNotBlank() && v != null) favSources[k] = v
                }
            }
            // Backfill missing source entries as LOCAL for older snapshots.
            favIds.forEach { tid -> favSources.putIfAbsent(tid, FavoriteSource.LOCAL) }

            val pendingLikeOps = mutableMapOf<String, Boolean>()
            root.optJSONObject("pendingLikeOps")?.let { pObj ->
                val keys = pObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k.isNotBlank()) pendingLikeOps[k] = pObj.optBoolean(k, true)
                }
            }

            val recent = mutableListOf<Track>()
            val recentSeen = mutableSetOf<String>()
            val recentArr = root.optJSONArray("recentlyPlayedIds") ?: JSONArray()
            for (i in 0 until recentArr.length()) {
                val rid = recentArr.optString(i)
                if (rid.isNotBlank() && recentSeen.add(rid)) {
                    knownMap[rid]?.let(recent::add)
                    if (recent.size >= MAX_RECENTLY_PLAYED) break
                }
            }

            val queue = mutableListOf<Track>()
            val queueArr = root.optJSONArray("queueIds") ?: JSONArray()
            for (i in 0 until queueArr.length()) {
                knownMap[queueArr.optString(i)]?.let(queue::add)
            }

            val currentTrack = root.optString("currentTrackId").takeIf { it.isNotBlank() }?.let { knownMap[it] }

            val deletedAlbumIds = mutableSetOf<String>()
            root.optJSONArray("deletedAlbumIds")?.let { daArr ->
                for (i in 0 until daArr.length()) {
                    daArr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(deletedAlbumIds::add)
                }
            }
            val deletedSoundCloudPlaylistIds = mutableSetOf<String>()
            root.optJSONArray("deletedSoundCloudPlaylistIds")?.let { dsArr ->
                for (i in 0 until dsArr.length()) {
                    dsArr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(deletedSoundCloudPlaylistIds::add)
                }
            }

            val albums = mutableListOf<UserAlbum>()
            val albumsArr = root.optJSONArray("albums") ?: JSONArray()
            for (i in 0 until albumsArr.length()) {
                val ao = albumsArr.optJSONObject(i) ?: continue
                val albumId = ao.optString("id").trim()
                if (albumId.isEmpty() || albumId in deletedAlbumIds) continue
                val tids = mutableListOf<String>()
                val tArr = ao.optJSONArray("trackIds") ?: JSONArray()
                for (j in 0 until tArr.length()) {
                    tArr.optString(j).takeIf { it.isNotBlank() }?.let(tids::add)
                }
                val scPlaylistId = ao.optString("soundCloudPlaylistId", "")
                    .trim()
                    .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                if (scPlaylistId != null && scPlaylistId in deletedSoundCloudPlaylistIds) continue
                val addedAt = mutableMapOf<String, Long>()
                ao.optJSONObject("trackAddedAt")?.let { mapObj ->
                    val keys = mapObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val ts = mapObj.optLong(k, 0L)
                        if (k.isNotBlank() && ts > 0L) addedAt[k] = ts
                    }
                }
                if (scPlaylistId == null) {
                    var seq = 1L
                    tids.forEach { tid ->
                        if (tid !in addedAt) addedAt[tid] = seq++
                    }
                } else {
                    tids.forEachIndexed { idx, tid ->
                        if (tid !in addedAt) addedAt[tid] = (tids.size - idx).toLong().coerceAtLeast(1L)
                    }
                }
                albums.add(
                    UserAlbum(
                        id = albumId,
                        title = ao.optString("title"),
                        description = ao.optString("description", ""),
                        trackIds = tids,
                        soundCloudPlaylistId = scPlaylistId,
                        isAlbum = ao.optBoolean("isAlbum", false),
                        artworkUrl = ao.optString("artworkUrl", ""),
                        trackAddedAt = addedAt
                    )
                )
            }

            val storedStatsVersion = root.optInt("statsVersion", 1)
            val isLegacyStats = storedStatsVersion < CURRENT_STATS_VERSION

            val listeningByDay = mutableMapOf<String, Long>()
            root.optJSONObject("listeningByDay")?.let { dObj ->
                val keys = dObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    listeningByDay[k] = dObj.optLong(k, 0L)
                }
            }

            val genres = mutableMapOf<String, Int>()
            val artists = mutableMapOf<String, Int>()
            val playHistory = mutableListOf<PlayEvent>()

            if (isLegacyStats) {
                android.util.Log.i(
                    "AmplyStorage",
                    "Migrated legacy click-based play counts (v$storedStatsVersion -> v$CURRENT_STATS_VERSION)"
                )
            } else {
                root.optJSONArray("playHistory")?.let { hArr ->
                    for (i in 0 until hArr.length()) {
                        val eo = hArr.optJSONObject(i) ?: continue
                        val tid = eo.optString("trackId").takeIf { it.isNotBlank() } ?: continue
                        val artist = eo.optString("artist", "Неизвестный артист")
                        val genre = eo.optString("genre", "SoundCloud")
                        val playedMs = eo.optLong("playedMs", 0L).coerceAtLeast(0L)
                        val ts = eo.optLong("timestampMs", 0L)
                        val skipped = eo.optBoolean("skipped", false)
                        val isHidden = eo.optBoolean("isHidden", false)
                        if (ts > 0L) {
                            playHistory.add(PlayEvent(tid, artist, genre, playedMs, ts, skipped, isHidden))
                        }
                    }
                }
                root.optJSONObject("genreCounts")?.let { gObj ->
                    val keys = gObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        genres[k] = gObj.optInt(k, 0)
                    }
                }
                root.optJSONObject("artistPlayCounts")?.let { aObj ->
                    val keys = aObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        artists[k] = aObj.optInt(k, 0)
                    }
                }
            }

            val storedAvatarVersion = root.optInt("artistAvatarCacheVersion", 1)
            val isLegacyArtistArtCache = storedAvatarVersion < CURRENT_ARTIST_AVATAR_VERSION

            val artistArts = mutableMapOf<String, String>()
            val artistAvatarsById = mutableMapOf<String, String>()
            val artistIdByName = mutableMapOf<String, String>()
            if (isLegacyArtistArtCache) {
                // Purge legacy artistArtworks cache previously polluted by track artworkUrl on playTrack().
                android.util.Log.i(
                    "AmplyStorage",
                    "Purged legacy polluted artistArtworks cache (v$storedAvatarVersion -> v$CURRENT_ARTIST_AVATAR_VERSION)"
                )
            } else {
                root.optJSONObject("artistArtworks")?.let { aaObj ->
                    val keys = aaObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = aaObj.optString(k, "").trim()
                        if (v.isNotEmpty() && !v.equals("null", ignoreCase = true)) artistArts[k] = v
                    }
                }
                root.optJSONObject("artistAvatarsById")?.let { idObj ->
                    val keys = idObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = idObj.optString(k, "").trim()
                        if (k.isNotBlank() && v.isNotEmpty() && !v.equals("null", ignoreCase = true)) {
                            artistAvatarsById[k] = v
                        }
                    }
                }
                root.optJSONObject("artistIdByName")?.let { mapObj ->
                    val keys = mapObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = mapObj.optString(k, "").trim()
                        if (k.isNotBlank() && v.isNotBlank()) artistIdByName[k] = v
                    }
                }
            }

            val artistFollowers = mutableMapOf<String, Int>()
            root.optJSONObject("artistFollowers")?.let { afObj ->
                val keys = afObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val count = afObj.optInt(k, -1)
                    if (count > 0) artistFollowers[k] = count
                }
            }

            val repeatName = root.optString("repeatMode", RepeatModeOption.OFF.name)
            val repeatMode = when (repeatName) {
                "TWICE" -> RepeatModeOption.ONCE
                "ONE" -> RepeatModeOption.INFINITE
                "ALL" -> RepeatModeOption.OFF
                else -> runCatching { RepeatModeOption.valueOf(repeatName) }.getOrDefault(RepeatModeOption.OFF)
            }

            val followingArtists = mutableListOf<String>()
            root.optJSONArray("followingArtists")?.let { fArr ->
                for (i in 0 until fArr.length()) {
                    fArr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(followingArtists::add)
                }
            }

            val unfollowedArtists = mutableSetOf<String>()
            root.optJSONArray("unfollowedArtists")?.let { uArr ->
                for (i in 0 until uArr.length()) {
                    uArr.optString(i).trim().lowercase().takeIf { it.isNotEmpty() }?.let(unfollowedArtists::add)
                }
            }

            val pendingFollowOps = mutableMapOf<String, Boolean>()
            root.optJSONObject("pendingFollowOps")?.let { pfObj ->
                val keys = pfObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k.isNotBlank()) pendingFollowOps[k] = pfObj.optBoolean(k, true)
                }
            }

            val pendingPlaylistOps = mutableListOf<PendingPlaylistOp>()
            root.optJSONArray("pendingPlaylistOps")?.let { ppArr ->
                for (i in 0 until ppArr.length()) {
                    val o = ppArr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    pendingPlaylistOps.add(
                        PendingPlaylistOp(
                            id = id,
                            action = o.optString("action"),
                            localAlbumId = o.optString("localAlbumId"),
                            soundCloudPlaylistId = o.optString("soundCloudPlaylistId"),
                            title = o.optString("title"),
                            description = o.optString("description"),
                            trackId = o.optString("trackId"),
                            timestampMs = o.optLong("timestampMs", 0L)
                        )
                    )
                }
            }

            val syncedAlbums = mutableListOf<SoundCloudAlbumSummary>()
            val syncedAlbumsArr = root.optJSONArray("syncedAlbums") ?: JSONArray()
            for (i in 0 until syncedAlbumsArr.length()) {
                val ao = syncedAlbumsArr.optJSONObject(i) ?: continue
                val id = ao.optString("id").takeIf { it.isNotBlank() } ?: continue
                val tids = mutableListOf<String>()
                val tArr = ao.optJSONArray("trackIds") ?: JSONArray()
                for (j in 0 until tArr.length()) {
                    tArr.optString(j).takeIf { it.isNotBlank() }?.let(tids::add)
                }
                val addedAt = mutableMapOf<String, Long>()
                ao.optJSONObject("trackAddedAt")?.let { mapObj ->
                    val keys = mapObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val ts = mapObj.optLong(k, 0L)
                        if (k.isNotBlank() && ts > 0L) addedAt[k] = ts
                    }
                }
                tids.forEachIndexed { idx, tid ->
                    if (tid !in addedAt) addedAt[tid] = (tids.size - idx).toLong().coerceAtLeast(1L)
                }
                syncedAlbums.add(
                    SoundCloudAlbumSummary(
                        id = id,
                        title = ao.optString("title"),
                        artist = ao.optString("artist", ""),
                        artworkUrl = ao.optString("artworkUrl", ""),
                        trackCount = ao.optInt("trackCount", tids.size),
                        trackIds = tids,
                        description = ao.optString("description", ""),
                        trackAddedAt = addedAt
                    )
                )
            }

            val uploadedTrackIds = mutableListOf<String>()
            val uploadedArr = root.optJSONArray("uploadedTrackIds") ?: JSONArray()
            for (i in 0 until uploadedArr.length()) {
                uploadedArr.optString(i).takeIf { it.isNotBlank() }?.let(uploadedTrackIds::add)
            }

            val downloadedTrackIds = mutableListOf<String>()
            val downloadedArr = root.optJSONArray("downloadedTrackIds") ?: JSONArray()
            for (i in 0 until downloadedArr.length()) {
                downloadedArr.optString(i).takeIf { it.isNotBlank() }?.let(downloadedTrackIds::add)
            }

            val recentSearchQueries = mutableListOf<String>()
            val recentSearchesArr = root.optJSONArray("recentSearchQueries") ?: JSONArray()
            for (i in 0 until recentSearchesArr.length()) {
                recentSearchesArr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(recentSearchQueries::add)
            }

            val languageMode = runCatching {
                AmplyLanguageMode.valueOf(root.optString("languageMode", AmplyLanguageMode.SYSTEM.name))
            }.getOrDefault(AmplyLanguageMode.SYSTEM)

            AmplyUiState(
                account = account,
                allKnownTracks = knownMap,
                favoriteTrackIds = favIds,
                favoriteLikedAt = favLikedAt,
                favoriteSources = favSources,
                sortConfigs = loadSortConfigs(),
                pendingLikeOps = pendingLikeOps,
                followingArtists = followingArtists.distinct(),
                unfollowedArtists = unfollowedArtists,
                pendingFollowOps = pendingFollowOps,
                pendingPlaylistOps = pendingPlaylistOps,
                recentlyPlayed = recent,
                queue = queue,
                currentTrack = currentTrack,
                durationMs = currentTrack?.durationMs?.coerceAtLeast(1L) ?: 1L,
                albums = albums,
                syncedAlbums = syncedAlbums.filterNot {
                    it.id in deletedSoundCloudPlaylistIds || "sc_album_${it.id}" in deletedAlbumIds
                },
                deletedAlbumIds = deletedAlbumIds,
                deletedSoundCloudPlaylistIds = deletedSoundCloudPlaylistIds,
                uploadedTrackIds = uploadedTrackIds.distinct(),
                downloadedTrackIds = downloadedTrackIds.distinct(),
                recentSearchQueries = recentSearchQueries.distinct().take(8),
                languageMode = languageMode,
                statsVersion = CURRENT_STATS_VERSION,
                totalListeningMs = root.optLong("totalListeningMs", 0L),
                listeningByDay = listeningByDay,
                sessionTracksPlayed = if (isLegacyStats) 0 else root.optInt("sessionTracksPlayed", 0),
                genreCounts = genres,
                artistPlayCounts = artists,
                playHistory = playHistory,
                artistArtworks = artistArts,
                artistAvatarsById = artistAvatarsById,
                artistIdByName = artistIdByName,
                artistAvatarCacheVersion = CURRENT_ARTIST_AVATAR_VERSION,
                artistFollowers = artistFollowers,
                repeatMode = repeatMode,
                onlineLikesSyncEnabled = root.optBoolean("onlineLikesSyncEnabled", true),
                themeMode = runCatching {
                    val loaded = AmplyThemeMode.valueOf(root.optString("themeMode", AmplyThemeMode.DARK.name))
                    if (loaded == AmplyThemeMode.OLED) AmplyThemeMode.DARK else loaded
                }.getOrDefault(AmplyThemeMode.DARK),
                dynamicColorEnabled = root.optBoolean("dynamicColorEnabled", false),
                linkPromptDismissed = root.optBoolean("linkPromptDismissed", false),
                accentPresetIndex = root.optInt("accentPresetIndex", 4),
                appearance = AmplyAppearanceSettings(
                    sectionCornerDp = root.optInt("sectionCornerDp", 20).coerceIn(0, 28),
                    separateHeaders = root.optBoolean("separateHeaders", false),
                    dividerStyle = runCatching {
                        AmplyDividerStyle.valueOf(root.optString("dividerStyle", AmplyDividerStyle.SEGMENTS.name))
                    }.getOrDefault(AmplyDividerStyle.SEGMENTS),
),
                highQualityAudio = root.optBoolean("highQualityAudio", true),
                gaplessPlayback = run {
                    val delay = root.optInt("delayBetweenTracksSec", 0).coerceIn(0, 12)
                    val crossfade = root.optBoolean("crossfadeEnabled", false)
                    if (delay > 0 || crossfade) false else root.optBoolean("gaplessPlayback", true)
                },
                crossfadeEnabled = run {
                    val delay = root.optInt("delayBetweenTracksSec", 0).coerceIn(0, 12)
                    if (delay > 0) false else root.optBoolean("crossfadeEnabled", false)
                },
                crossfadeSeconds = root.optDouble("crossfadeSeconds", 3.0).toFloat().coerceIn(1f, 12f),
                delayBetweenTracksSec = root.optInt("delayBetweenTracksSec", 0).coerceIn(0, 12),
                hapticScrubEnabled = root.optBoolean("hapticScrubEnabled", true),
                isShuffleEnabled = root.optBoolean("isShuffleEnabled", false)
            )
        }.getOrNull()
    }

    private fun trackToJson(t: Track): JSONObject = JSONObject()
        .put("id", t.id)
        .put("title", t.title)
        .put("artist", t.artist)
        .put("durationMs", t.durationMs)
        .put("genre", t.genre)
        .put("transcodingUrl", t.transcodingUrl)
        .put("artworkUrl", t.artworkUrl)
        .put("permalinkUrl", t.permalinkUrl)
        .put("isFromNetwork", t.isFromNetwork)
        .put("artistId", t.artistId)

    private fun jsonToTrack(o: JSONObject): Track = Track(
        id = o.optString("id"),
        title = o.optString("title", "Без названия"),
        artist = o.optString("artist", "—"),
        durationMs = o.optLong("durationMs", 0L),
        genre = o.optString("genre", "SoundCloud"),
        transcodingUrl = o.optString("transcodingUrl", ""),
        artworkUrl = o.optString("artworkUrl", ""),
        permalinkUrl = o.optString("permalinkUrl", ""),
        isFromNetwork = o.optBoolean("isFromNetwork", false),
        artistId = o.optString("artistId", "")
    )

    companion object {
        const val CURRENT_STATS_VERSION = 2
        const val CURRENT_ARTIST_AVATAR_VERSION = 2
        const val MAX_PLAY_HISTORY = 1000
        const val MAX_RECENTLY_PLAYED = 200
    }
}
