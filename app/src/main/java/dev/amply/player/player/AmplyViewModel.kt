package dev.amply.player.player

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dev.amply.player.auth.AmplyAuthHelper
import dev.amply.player.auth.AmplySessionRefresher
import dev.amply.player.auth.AmplySessionStore
import dev.amply.player.data.AmplyStorage
import dev.amply.player.data.AmplyDataDomeChallenge
import dev.amply.player.data.AmplyTrackCache
import dev.amply.player.data.AmplyUnavailableReason
import dev.amply.player.data.AmplyUnavailableTrackStore
import dev.amply.player.data.AmplyWebViewWriteBridge
import dev.amply.player.data.SoundCloudClient
import dev.amply.player.i18n.AmplyLanguageMode
import dev.amply.player.model.AccountState
import dev.amply.player.model.FavoriteSource
import dev.amply.player.model.OverlayRoute
import dev.amply.player.model.PendingPlaylistOp
import dev.amply.player.model.SessionStatus
import dev.amply.player.model.SoundCloudAlbumSummary
import dev.amply.player.ui.theme.AmplyAppearanceSettings
import dev.amply.player.model.PlayEvent
import dev.amply.player.model.RepeatModeOption
import dev.amply.player.model.SortConfig
import dev.amply.player.model.SortDirection
import dev.amply.player.model.SortScreenType
import dev.amply.player.model.Track
import dev.amply.player.model.TrackSortOption
import dev.amply.player.model.UserAlbum
import dev.amply.player.model.defaultSortConfigFor
import dev.amply.player.model.nextMonotonicTimestamp
import dev.amply.player.model.sortTracks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class AmplyTab(val label: String) {
    HOME("Главная"),
    SEARCH("Поиск")
}

enum class AmplyThemeMode(val label: String) {
    SYSTEM("Как в системе"),
    LIGHT("Светлая"),
    DARK("Тёмная"),
    OLED("OLED (чёрная)")
}

data class AmplyUiState(
    val selectedTab: AmplyTab = AmplyTab.HOME,
    val activeOverlay: OverlayRoute = OverlayRoute.NONE,
    val queue: List<Track> = emptyList(),
    val recentlyPlayed: List<Track> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<Track> = emptyList(),
    val searchTracksNextHref: String? = null,
    val searchArtistsResults: List<SoundCloudClient.SearchArtistItem> = emptyList(),
    val searchArtistsNextHref: String? = null,
    val searchCollectionsResults: List<SoundCloudClient.SearchPlaylistItem> = emptyList(),
    val searchCollectionsNextHref: String? = null,
    val isSearching: Boolean = false,
    val isLoadingMoreSearch: Boolean = false,
    val searchError: String? = null,
    val searchLoadMoreError: String? = null,
    val favoriteTrackIds: Set<String> = emptySet(),
    val favoriteLikedAt: Map<String, Long> = emptyMap(),
    val favoriteSources: Map<String, FavoriteSource> = emptyMap(),
    val pendingLikeOps: Map<String, Boolean> = emptyMap(),
    val sortConfigs: Map<SortScreenType, SortConfig> = SortScreenType.entries.associateWith(::defaultSortConfigFor),
    val allKnownTracks: Map<String, Track> = emptyMap(),
    val albums: List<UserAlbum> = emptyList(),
    val syncedAlbums: List<SoundCloudAlbumSummary> = emptyList(),
    val deletedAlbumIds: Set<String> = emptySet(),
    val deletedSoundCloudPlaylistIds: Set<String> = emptySet(),
    val uploadedTrackIds: List<String> = emptyList(),
    val downloadedTrackIds: List<String> = emptyList(),
    val recentSearchQueries: List<String> = emptyList(),
    val languageMode: AmplyLanguageMode = AmplyLanguageMode.SYSTEM,
    val isReadOnlyBlocked: Boolean = false,
    val readOnlyReason: String? = null,
    val activeMixQueueTag: String? = null,
    val activeCollectionId: String? = null,
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 1L,
    val statsVersion: Int = AmplyStorage.CURRENT_STATS_VERSION,
    val totalListeningMs: Long = 0L,
    val listeningByDay: Map<String, Long> = emptyMap(),
    val sessionTracksPlayed: Int = 0,
    val genreCounts: Map<String, Int> = emptyMap(),
    val artistPlayCounts: Map<String, Int> = emptyMap(),
    val playHistory: List<PlayEvent> = emptyList(),
    val artistArtworks: Map<String, String> = emptyMap(),
    val artistAvatarsById: Map<String, String> = emptyMap(),
    val artistIdByName: Map<String, String> = emptyMap(),
    val artistAvatarCacheVersion: Int = AmplyStorage.CURRENT_ARTIST_AVATAR_VERSION,
    val artistFollowers: Map<String, Int> = emptyMap(),
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val isShuffleEnabled: Boolean = false,
    val playCountForCurrent: Int = 0,
    val transferStatus: String? = null,
    val isImporting: Boolean = false,
    val isDownloadingTrack: Boolean = false,
    val downloadingTrackId: String? = null,
    val downloadErrorTrackId: String? = null,
    val downloadErrorMessage: String? = null,
    val isBatchDownloading: Boolean = false,
    val batchDownloadCompleted: Int = 0,
    val batchDownloadTotal: Int = 0,
    val batchDownloadFailed: Int = 0,
    val batchDownloadStatus: String? = null,
    val isSigningIn: Boolean = false,
    val authError: String? = null,
    val isSyncingLibrary: Boolean = false,
    val syncStatus: String? = null,
    val onlineLikesSyncEnabled: Boolean = true,
    val followingArtists: List<String> = emptyList(),
    val unfollowedArtists: Set<String> = emptySet(),
    val pendingFollowOps: Map<String, Boolean> = emptyMap(),
    val pendingPlaylistOps: List<PendingPlaylistOp> = emptyList(),
    val sessionStatus: SessionStatus = SessionStatus.GUEST,
    val sessionMessage: String? = null,
    val isLoadingSession: Boolean = false,
    val outboxStatus: String? = null,
    val syncedPlaylistTitles: List<String> = emptyList(),
    val playbackError: String? = null,
    val isLoadingAutoMix: Boolean = false,
    val autoMixStatus: String? = null,
    val isPlayerExpanded: Boolean = false,
    val account: AccountState = AccountState(),
    val themeMode: AmplyThemeMode = AmplyThemeMode.DARK,
    val dynamicColorEnabled: Boolean = false,
    val linkPromptDismissed: Boolean = false,
    val accentPresetIndex: Int = 4,
    val appearance: AmplyAppearanceSettings = AmplyAppearanceSettings(),
    val highQualityAudio: Boolean = true,
    val gaplessPlayback: Boolean = true,
    val crossfadeEnabled: Boolean = false,
    val crossfadeSeconds: Float = 3f,
    val delayBetweenTracksSec: Int = 0,
    val hapticScrubEnabled: Boolean = true
) {
    val progress: Float
        get() = (positionMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)

    val favoriteTracks: List<Track>
        get() = sortTracks(
            tracks = favoriteTrackIds.mapNotNull { allKnownTracks[it] },
            config = SortConfig(TrackSortOption.DATE_ADDED, SortDirection.DESC),
            timestampsMs = favoriteLikedAt
        )

    fun sortConfigFor(screen: SortScreenType): SortConfig =
        sortConfigs[screen] ?: defaultSortConfigFor(screen)

    val uploadedTracks: List<Track>
        get() = uploadedTrackIds.mapNotNull { allKnownTracks[it] }

    val downloadedTracks: List<Track>
        get() = downloadedTrackIds.mapNotNull { allKnownTracks[it] }

    val pendingOutboxCount: Int
        get() = pendingLikeOps.size

    /**
     * Resolves strictly real SoundCloud profile avatar URLs (never track artwork).
     * Lookup priority: explicit artistId -> cached name->artistId -> cached profile avatar by name.
     */
    fun resolveArtistAvatar(artistName: String, artistId: String = ""): String? {
        val cleanId = artistId.trim()
        if (cleanId.isNotEmpty()) {
            artistAvatarsById[cleanId]?.takeIf { it.isNotBlank() && !it.equals("null", true) }?.let { return it }
        }
        val mappedId = artistIdByName[artistName.trim().lowercase()]
        if (!mappedId.isNullOrBlank()) {
            artistAvatarsById[mappedId]?.takeIf { it.isNotBlank() && !it.equals("null", true) }?.let { return it }
        }
        return artistArtworks[artistName]?.takeIf { it.isNotBlank() && !it.equals("null", true) }
    }
}

class AmplyViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionStore = AmplySessionStore(application)
    private val dataDomeChallenge = AmplyDataDomeChallenge(sessionStore)
    private val trackCache = AmplyTrackCache(application)
    private val unavailableTrackStore = AmplyUnavailableTrackStore(application)
    val writeBridge = AmplyWebViewWriteBridge(
        sessionStore = sessionStore,
        dataDomeChallenge = dataDomeChallenge
    )

    private val soundCloudClient: SoundCloudClient = SoundCloudClient(
        onRefreshSessionBlocking = { rejectedToken, _, accountRejected ->
            kotlinx.coroutines.runBlocking {
                when (
                    val res = sessionRefresher.refresh(
                        force = false,
                        rejectedToken = rejectedToken,
                        accountRejected = accountRejected
                    )
                ) {
                    is AmplySessionRefresher.RefreshResult.Refreshed -> {
                        currentOAuthToken = res.oauthToken
                        currentRawCookies = res.rawCookies
                        if (res.userId > 0L) currentUserId = res.userId
                        lastSessionCheckMs = System.currentTimeMillis()
                        res.oauthToken
                    }
                    else -> null
                }
            }
        },
        onDataDomeDetected = { challengeUrl, isWrite ->
            if (isWrite) {
                dataDomeChallenge.reportChallenge(challengeUrl, afterRecovery = true)
            }
        },
        onWriteOutcome = { code, body, afterSolve ->
            dataDomeChallenge.recordWrite(code, body, afterSolve)
        },
        onTrackRestricted = { trackId, reason ->
            val label = when (reason) {
                AmplyUnavailableReason.PREVIEW -> "Превью (SNIP) — недоступен целиком"
                AmplyUnavailableReason.DRM -> "Защищён DRM или заблокирован"
                AmplyUnavailableReason.DELETED -> "Трек удалён"
            }
            unavailableTrackStore.markUnavailable(
                trackId = trackId,
                reason = label,
                ttlMs = AmplyUnavailableTrackStore.PERMANENT_TTL_MS,
                kind = reason
            )
        }
    ).also { it.writeBridge = writeBridge }

    private val sessionRefresher: AmplySessionRefresher by lazy {
        AmplySessionRefresher(
            sessionStore = sessionStore,
            clientIdProvider = soundCloudClient.clientIdProvider,
            verifyMe = { token, cookies ->
                soundCloudClient.fetchMeProfile(token, cookies).map { it.id }
            }
        )
    }

    private val soundCloud: SoundCloudClient
        get() = soundCloudClient
    private val storage = AmplyStorage(application)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    @Volatile private var mediaController: MediaController? = null

    private val _uiState = MutableStateFlow(
        (storage.load() ?: AmplyUiState(sortConfigs = storage.loadSortConfigs())).copy(
            isSigningIn = false,
            authError = null,
            syncStatus = null,
            sessionMessage = null,
            searchQuery = "",
            searchResults = emptyList(),
            isSearching = false,
            searchError = null,
            isBatchDownloading = false,
            batchDownloadCompleted = 0,
            batchDownloadTotal = 0,
            batchDownloadFailed = 0,
            batchDownloadStatus = null
        )
    )
    val uiState: StateFlow<AmplyUiState> = _uiState.asStateFlow()

    // Dedicated high-frequency position flow so 100ms playback ticks never recompose
    // HomeScreen, SearchScreen, TopBar, or SettingsScreen.
    private val _positionMs = MutableStateFlow(_uiState.value.positionMs)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    fun retryAfterReadOnly() {
        writeBridge.resetReadOnlyState(clearSpamCooldown = true)
        _uiState.update { it.copy(isReadOnlyBlocked = false, readOnlyReason = null, outboxStatus = null) }
        val token = ensureActiveTokenOrRestore()
        if (!token.isNullOrBlank()) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                flushAllOutbox(token)
            }
        }
    }

    private val persistLock = Any()
    private var playJob: kotlinx.coroutines.Job? = null
    private var autoMixJob: kotlinx.coroutines.Job? = null
    private var pendingTrackDelayJob: kotlinx.coroutines.Job? = null
    private var batchDownloadJob: kotlinx.coroutines.Job? = null
    private var unshuffledQueueTail: List<Track>? = null
    @Volatile private var autoMixSeedTrackId: String? = null
    @Volatile private var autoMixPlayWhenReady: Boolean = false
    private var autoMixFailedStreak: Int = 0
    private val sessionPlayedTrackIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val sessionSkippedTrackIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val sessionSkippedArtistIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    @Volatile private var lastSeekTargetMs: Long = -1L
    @Volatile private var lastSeekAtMs: Long = 0L
    @Volatile private var optimisticIsPlaying: Boolean? = null
    @Volatile private var optimisticPlayToggleAtMs: Long = 0L
    private val optimisticPlayGuardMs: Long = 350L
    private var persistJob: kotlinx.coroutines.Job? = null

    private fun currentStrings(): dev.amply.player.i18n.AmplyStrings {
        val sysLocale = getApplication<Application>().resources.configuration.locales.get(0)
            ?: java.util.Locale.getDefault()
        return dev.amply.player.i18n.resolveAmplyStrings(_uiState.value.languageMode, sysLocale)
    }

    private fun formatUserError(
        err: Throwable? = null,
        rawMessage: String? = null,
        fallback: String
    ): String {
        val s = currentStrings()
        val isTimeout = SoundCloudClient.isTimeoutError(err) ||
            rawMessage?.contains("timed out", ignoreCase = true) == true
        if (isTimeout) return s.networkTimeoutError
        if (SoundCloudClient.isDnsOrOfflineError(err) || SoundCloudClient.isDnsOrOfflineMessage(rawMessage)) {
            return s.networkHostUnreachable
        }
        return rawMessage?.takeIf { it.isNotBlank() }
            ?: err?.message?.takeIf { it.isNotBlank() }
            ?: fallback
    }

    private val skipNextBridge: () -> Unit = {
        viewModelScope.launch {
            runCatching { playNext() }
                .onFailure { err -> android.util.Log.e("AmplyViewModel", "skipNextBridge failed", err) }
        }
    }
    private val skipPrevBridge: () -> Unit = {
        viewModelScope.launch {
            runCatching { playPrevious() }
                .onFailure { err -> android.util.Log.e("AmplyViewModel", "skipPrevBridge failed", err) }
        }
    }
    private val toggleLikeBridge: () -> Unit = {
        val current = _uiState.value.currentTrack
        if (current != null && current.id.isNotBlank()) {
            // Immediate local-only toggle so notification shade likes never trigger network writes/captcha.
            toggleFavoriteLocalOnly(current)
        }
    }

    private fun syncMediaSessionLikeState() {
        val state = _uiState.value
        val s = currentStrings()
        AmplyPlaybackBridge.updateLikeLabels(s.likeLabel, s.removeFromFavorites)
        val liked = state.currentTrack?.let { it.id in state.favoriteTrackIds } ?: false
        AmplyPlaybackBridge.updateLiked(liked)
    }

    private fun toExoPlayerRepeatMode(mode: RepeatModeOption): Int = when (mode) {
        RepeatModeOption.OFF,
        RepeatModeOption.ONCE -> Player.REPEAT_MODE_OFF
        RepeatModeOption.INFINITE -> Player.REPEAT_MODE_ONE
    }

    private fun syncMediaSessionRepeatMode(mode: RepeatModeOption = _uiState.value.repeatMode) {
        val exoMode = toExoPlayerRepeatMode(mode)
        AmplyPlaybackBridge.updateRepeatMode(exoMode)
        mediaController?.takeIf(::isControllerUsable)?.let { mc ->
            runCatching {
                if (mc.repeatMode != exoMode) {
                    mc.repeatMode = exoMode
                }
            }
        }
    }

    private fun syncMediaSessionShuffleMode(enabled: Boolean = _uiState.value.isShuffleEnabled) {
        AmplyPlaybackBridge.updateShuffleEnabled(enabled)
        mediaController?.takeIf(::isControllerUsable)?.let { mc ->
            runCatching {
                if (mc.shuffleModeEnabled != enabled) {
                    mc.shuffleModeEnabled = enabled
                }
            }
        }
    }

    private var lastPlayHistorySyncMs: Long = 0L

    private fun syncCloudPlayHistoryIfPossible(token: String) {
        if (token.isBlank()) return
        val now = System.currentTimeMillis()
        if (now - lastPlayHistorySyncMs < 15 * 60_000L) return
        lastPlayHistorySyncMs = now
        viewModelScope.launch(Dispatchers.IO) {
            val res = soundCloudClient.fetchMyPlayHistory(
                oauthToken = token,
                limit = 50,
                rawCookies = currentRawCookies,
                userId = currentUserId
            )
            res.onSuccess { remoteTracks ->
                if (remoteTracks.isEmpty()) return@onSuccess
                _uiState.update { state ->
                    val mergedKnown = state.allKnownTracks.toMutableMap()
                    remoteTracks.forEach { mergedKnown.putIfAbsent(it.id, it) }
                    // Preserve all local entries first; append remote SoundCloud history entries not yet present.
                    val mergedRecent = (state.recentlyPlayed + remoteTracks)
                        .distinctBy { it.id }
                        .take(AmplyStorage.MAX_RECENTLY_PLAYED)
                    state.copy(
                        recentlyPlayed = mergedRecent,
                        allKnownTracks = mergedKnown
                    )
                }
                persistState()
            }
        }
    }

    private fun buildTrackMediaMetadata(track: Track): MediaMetadata {
        val safeArt = dev.amply.player.ui.components.sanitizeImageUrl(track.artworkUrl)
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
        return MediaMetadata.Builder()
            .setTitle(track.title)
            .setDisplayTitle(track.title)
            .setArtist(track.artist)
            .setSubtitle(track.artist)
            .setGenre(track.genre)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .apply { if (safeArt != null) setArtworkUri(safeArt) }
            .build()
    }

    private val prefetchedStreamUrls = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()
    private val prefetchedUrlTtlMs = 4 * 60_000L
    private var prefetchJob: kotlinx.coroutines.Job? = null
    private var prefetchingTrackId: String? = null
    private var crossfadeAutoTriggeredForId: String? = null

    private val streamRetryAttempts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private var streamRecoveryJob: kotlinx.coroutines.Job? = null
    @Volatile private var recoveringTrackId: String? = null
    private val maxStreamRecoveryAttempts = 4
    private var reconnectJob: kotlinx.coroutines.Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var pendingAutoResumeOnNetwork: Boolean = false
    @Volatile private var pendingAutoResumePositionMs: Long = 0L
    @Volatile private var lastHandledEndTrackId: String? = null
    @Volatile private var lastHandledEndAtMs: Long = 0L

    private fun ensurePlaybackServiceStarted(app: Application) {
        runCatching {
            ContextCompat.startForegroundService(app, Intent(app, AmplyPlaybackService::class.java))
        }.onFailure { err ->
            android.util.Log.w("AmplyViewModel", "startForegroundService skipped: ${err.message}")
        }
    }

    private fun trackFromMediaItem(item: MediaItem): Track? {
        val id = item.mediaId.trim()
        if (id.isEmpty()) return null
        val state = _uiState.value
        state.allKnownTracks[id]?.let { return it }
        state.recentlyPlayed.firstOrNull { it.id == id }?.let { return it }
        state.favoriteTracks.firstOrNull { it.id == id }?.let { return it }
        val meta = item.mediaMetadata
        val title = meta.title?.toString()?.takeIf { it.isNotBlank() }
            ?: meta.displayTitle?.toString()?.takeIf { it.isNotBlank() }
            ?: return null
        val artist = meta.artist?.toString()?.takeIf { it.isNotBlank() }
            ?: meta.subtitle?.toString().orEmpty()
        val art = meta.artworkUri?.toString().orEmpty()
        val genre = meta.genre?.toString().orEmpty().ifBlank { "SoundCloud" }
        return Track(
            id = id,
            title = title,
            artist = artist,
            durationMs = state.durationMs.coerceAtLeast(0L),
            genre = genre,
            artworkUrl = art,
            isFromNetwork = true
        )
    }

    private val trackEndedBridge: () -> Unit = {
        handleTrackEnded()
    }

    private val playbackMonitorTickBridge: (String, Long, Long) -> Unit = { mediaId, posMs, durMs ->
        val st = _uiState.value
        val currentTrack = st.currentTrack
        if (currentTrack != null && currentTrack.id == mediaId && durMs > 1_500L && posMs > 0L) {
            val remainingMs = (durMs - posMs).coerceAtLeast(0L)
            val requestedCrossfadeMs = effectiveCrossfadeDurationMs(st)
            val effectiveFadeMs = computeEffectiveCrossfadeMs(requestedCrossfadeMs, durMs)
            val preloadWindowMs = maxOf(45_000L, effectiveFadeMs + 15_000L)
            val idx = st.queue.indexOfFirst { it.id == mediaId }
            val shouldHoldForRepeat = st.repeatMode == RepeatModeOption.INFINITE ||
                (st.repeatMode == RepeatModeOption.ONCE && st.playCountForCurrent < 1)
            if (remainingMs in 1L..preloadWindowMs && !shouldHoldForRepeat) {
                if (st.queue.size > 1 && idx in 0 until st.queue.lastIndex) {
                    prefetchNextTrackStream(currentTrack, st.queue, st.repeatMode)
                } else if (idx == st.queue.lastIndex) {
                    loadAndPlayAutoMix(currentTrack, playImmediately = false)
                }
            }
            if (
                effectiveFadeMs >= 300L &&
                !AmplyPlaybackBridge.isCrossfadeActive &&
                crossfadeAutoTriggeredForId != mediaId &&
                !shouldHoldForRepeat &&
                remainingMs in 1L..(effectiveFadeMs + 250L)
            ) {
                val nextTrack = if (idx in 0 until st.queue.lastIndex) {
                    st.queue.getOrNull(idx + 1)
                } else {
                    null
                }
                if (nextTrack != null) {
                    crossfadeAutoTriggeredForId = mediaId
                    playTrackInternal(nextTrack, st.queue, isAutoTransition = true, preserveCollection = true)
                }
            }
        }
    }

    private fun registerNetworkCallback(app: Application) {
        if (networkCallback != null) return
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                maybeResumeAfterNetworkRestored()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (online) {
                    maybeResumeAfterNetworkRestored()
                }
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            cm.registerNetworkCallback(request, callback)
            networkCallback = callback
        }.onFailure { err ->
            android.util.Log.w("AmplyViewModel", "Failed to register network callback: ${err.message}")
        }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        networkCallback = null
        runCatching {
            val cm = getApplication<Application>().getSystemService(ConnectivityManager::class.java)
            cm?.unregisterNetworkCallback(cb)
        }
    }

    private fun maybeResumeAfterNetworkRestored() {
        if (!pendingAutoResumeOnNetwork) return
        val current = _uiState.value.currentTrack ?: return
        val resumePos = pendingAutoResumePositionMs.coerceAtLeast(0L)
        pendingAutoResumeOnNetwork = false
        viewModelScope.launch {
            delay(600L)
            if (_uiState.value.currentTrack?.id != current.id) return@launch
            if (_uiState.value.isPlaying) return@launch
            streamRetryAttempts.remove(current.id)
            tryScheduleStreamRecovery(
                mediaId = current.id,
                positionMs = resumePos,
                errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                httpStatus = null,
                message = null
            )
        }
    }

    private fun hasFreshPrefetchedUrl(trackId: String): Boolean {
        val entry = prefetchedStreamUrls[trackId] ?: return false
        val ageMs = android.os.SystemClock.elapsedRealtime() - entry.second
        return if (ageMs in 0L..prefetchedUrlTtlMs && entry.first.isNotBlank()) {
            true
        } else {
            prefetchedStreamUrls.remove(trackId)
            false
        }
    }

    private fun takeFreshPrefetchedUrl(trackId: String): String? {
        val entry = prefetchedStreamUrls.remove(trackId) ?: return null
        val ageMs = android.os.SystemClock.elapsedRealtime() - entry.second
        return if (ageMs in 0L..prefetchedUrlTtlMs && entry.first.isNotBlank()) {
            entry.first
        } else {
            null
        }
    }

    private val streamSourceErrorBridge: (String, Long, Int, Int?, String?) -> Boolean = { mediaId, positionMs, errorCode, httpStatus, message ->
        tryScheduleStreamRecovery(
            mediaId = mediaId,
            positionMs = positionMs,
            errorCode = errorCode,
            httpStatus = httpStatus,
            message = message
        )
    }

    private fun isRecoverableSourceError(errorCode: Int, httpStatus: Int?): Boolean {
        return when (errorCode) {
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
                httpStatus == null || httpStatus in listOf(401, 403, 404, 408, 410, 429) || httpStatus >= 500
            }
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> true
            else -> false
        }
    }

    private fun tryScheduleStreamRecovery(
        mediaId: String,
        positionMs: Long,
        errorCode: Int,
        httpStatus: Int?,
        message: String?
    ): Boolean {
        val stateSnap = _uiState.value
        val current = stateSnap.currentTrack ?: return false
        if (mediaId.isNotBlank() && mediaId != current.id) return false
        if (!isRecoverableSourceError(errorCode, httpStatus)) return false
        // Deduplicate concurrent Binder + service error callbacks for the same track.
        if (recoveringTrackId == current.id && streamRecoveryJob?.isActive == true) {
            return true
        }

        val initialAttempt = (streamRetryAttempts[current.id] ?: 0) + 1
        if (initialAttempt > maxStreamRecoveryAttempts) {
            return false
        }
        streamRetryAttempts[current.id] = initialAttempt
        recoveringTrackId = current.id
        prefetchedStreamUrls.remove(current.id)
        streamRecoveryJob?.cancel()

        val savedPositionMs = positionMs.coerceAtLeast(_positionMs.value).coerceAtLeast(0L)
        android.util.Log.w(
            "AmplyViewModel",
            "Auto-recovering stream for ${current.id} (starting attempt $initialAttempt/$maxStreamRecoveryAttempts, code=$errorCode, http=$httpStatus, pos=${savedPositionMs}ms)"
        )
        AmplyPlaybackBridge.updateTransitioning(true)
        _uiState.update { it.copy(isBuffering = true, playbackError = null) }

        streamRecoveryJob = viewModelScope.launch {
            var handedOffToPlayer = false
            try {
                var effective = current
                var attempt = initialAttempt
                var lastErr: Exception? = null
                while (attempt <= maxStreamRecoveryAttempts) {
                    streamRetryAttempts[current.id] = attempt
                    val backoffMs = when (attempt) {
                        1 -> 500L
                        2 -> 1_500L
                        3 -> 3_000L
                        else -> 5_000L
                    }
                    delay(backoffMs)
                    if (_uiState.value.currentTrack?.id != current.id) return@launch

                    // Fallback directly to verified local cache if stream dropped (e.g. DNS/network loss).
                    val cachedFallback = trackCache.getCachedFile(current.id)
                    if (cachedFallback != null) {
                        val mc = awaitMediaController()
                        if (_uiState.value.currentTrack?.id == current.id && mc != null) {
                            val cachedItem = MediaItem.Builder()
                                .setMediaId(current.id)
                                .setUri(Uri.fromFile(cachedFallback))
                                .setMediaMetadata(buildTrackMediaMetadata(current))
                                .build()
                            startMediaItemWithTransition(
                                mc = mc,
                                mediaItem = cachedItem,
                                useCrossfade = false,
                                fadeDurationMs = 0L,
                                startPositionMs = savedPositionMs
                            )
                            handedOffToPlayer = true
                            pendingAutoResumeOnNetwork = false
                            return@launch
                        }
                    }

                    try {
                        val shouldForceClientId = httpStatus in listOf(401, 403, 404, 410) ||
                            (!SoundCloudClient.isDnsOrOfflineMessage(message) && attempt >= 2)
                        if (shouldForceClientId) {
                            withContext(Dispatchers.IO) {
                                runCatching { soundCloudClient.clientIdProvider.getBlocking(forceRefresh = true) }
                            }
                        }

                        val shouldRefreshMeta = httpStatus in listOf(401, 403, 404, 410) ||
                            attempt >= 2 ||
                            effective.transcodingUrl.isBlank()
                        if (shouldRefreshMeta) {
                            val refreshedTrack = withTimeoutOrNull(8_000L) {
                                if (effective.permalinkUrl.startsWith("http")) {
                                    soundCloud.resolveByUrl(effective.permalinkUrl).getOrNull()?.firstOrNull()
                                } else {
                                    soundCloudClient.fetchTracksByIds(
                                        listOf(effective.id),
                                        currentOAuthToken,
                                        currentRawCookies
                                    )[effective.id]
                                }
                            }
                            if (refreshedTrack != null && refreshedTrack.transcodingUrl.isNotBlank()) {
                                effective = effective.copy(
                                    transcodingUrl = refreshedTrack.transcodingUrl,
                                    artworkUrl = effective.artworkUrl.ifBlank { refreshedTrack.artworkUrl },
                                    durationMs = if (effective.durationMs > 0L) effective.durationMs else refreshedTrack.durationMs,
                                    artistId = effective.artistId.ifBlank { refreshedTrack.artistId }
                                )
                                _uiState.update { st ->
                                    val patch: (Track) -> Track = { if (it.id == current.id) effective else it }
                                    st.copy(
                                        currentTrack = st.currentTrack?.let(patch),
                                        queue = st.queue.map(patch),
                                        allKnownTracks = st.allKnownTracks + (current.id to effective)
                                    )
                                }
                            }
                        }

                        if (_uiState.value.currentTrack?.id != current.id) return@launch
                        if (effective.transcodingUrl.isBlank()) {
                            throw IllegalStateException("Пустая ссылка транскодинга после обновления")
                        }

                        val freshUrl = soundCloud.resolveStreamUrl(
                            transcodingUrl = effective.transcodingUrl,
                            oauthToken = currentOAuthToken,
                            rawCookies = currentRawCookies
                        ).getOrThrow()

                        if (!freshUrl.startsWith("http://", ignoreCase = true) && !freshUrl.startsWith("https://", ignoreCase = true)) {
                            throw IllegalStateException("Получена некорректная ссылка на поток")
                        }

                        val mediaItem = MediaItem.Builder()
                            .setMediaId(effective.id)
                            .setUri(freshUrl)
                            .setMediaMetadata(buildTrackMediaMetadata(effective))
                            .build()

                        val mc = awaitMediaController()
                        if (_uiState.value.currentTrack?.id != current.id) return@launch
                        if (mc == null) {
                            throw IllegalStateException("Плеер не успел переподключиться")
                        }
                        startMediaItemWithTransition(
                            mc = mc,
                            mediaItem = mediaItem,
                            useCrossfade = false,
                            fadeDurationMs = 0L,
                            startPositionMs = savedPositionMs
                        )
                        handedOffToPlayer = true
                        pendingAutoResumeOnNetwork = false
                        return@launch
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (err: Exception) {
                        lastErr = err
                        android.util.Log.w(
                            "AmplyViewModel",
                            "Stream recovery attempt $attempt/$maxStreamRecoveryAttempts failed for ${current.id}: ${err.message}"
                        )
                        if (attempt >= maxStreamRecoveryAttempts) break
                        attempt += 1
                    }
                }

                if (_uiState.value.currentTrack?.id == current.id) {
                    val offlineFallback = trackCache.getCachedFile(current.id)
                    if (offlineFallback != null) {
                        val mc = awaitMediaController()
                        if (mc != null && _uiState.value.currentTrack?.id == current.id) {
                            val cachedItem = MediaItem.Builder()
                                .setMediaId(current.id)
                                .setUri(Uri.fromFile(offlineFallback))
                                .setMediaMetadata(buildTrackMediaMetadata(current))
                                .build()
                            if (runCatching {
                                    startMediaItemWithTransition(
                                        mc = mc,
                                        mediaItem = cachedItem,
                                        useCrossfade = false,
                                        fadeDurationMs = 0L,
                                        startPositionMs = savedPositionMs
                                    )
                                }.isSuccess
                            ) {
                                handedOffToPlayer = true
                                pendingAutoResumeOnNetwork = false
                                return@launch
                            }
                        }
                    }
                    val err = lastErr
                    val s = currentStrings()
                    val friendly = formatUserError(err, message, s.playbackNetworkError)
                    val isNetworkIssue = SoundCloudClient.isDnsOrOfflineError(err) ||
                        SoundCloudClient.isDnsOrOfflineMessage(message) ||
                        SoundCloudClient.isTimeoutError(err) ||
                        errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                        errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                    if (isNetworkIssue) {
                        pendingAutoResumeOnNetwork = true
                        pendingAutoResumePositionMs = savedPositionMs
                    }
                    val statusTag = httpStatus?.let { "HTTP $it" } ?: s.playbackSourceError
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            playbackError = if (isNetworkIssue) {
                                friendly
                            } else {
                                s.playbackRecoverFailed(statusTag, friendly)
                            }
                        )
                    }
                }
            } finally {
                if (recoveringTrackId == current.id) {
                    recoveringTrackId = null
                }
                if (!handedOffToPlayer) {
                    AmplyPlaybackBridge.updateTransitioning(false)
                }
            }
        }
        return true
    }

    private fun cancelPendingTrackDelay() {
        pendingTrackDelayJob?.cancel()
        pendingTrackDelayJob = null
        AmplyPlaybackBridge.updatePendingTrackDelay(false)
    }

    private fun scheduleDelayedAutoNext(nextTrack: Track, queue: List<Track>, delaySec: Int) {
        cancelPendingTrackDelay()
        AmplyPlaybackBridge.updatePendingTrackDelay(true)
        _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
        val current = _uiState.value.currentTrack
        if (current != null) {
            prefetchNextTrackStream(current, queue, _uiState.value.repeatMode)
        }
        pendingTrackDelayJob = viewModelScope.launch {
            try {
                delay(delaySec.coerceIn(1, 12) * 1_000L)
                AmplyPlaybackBridge.updatePendingTrackDelay(false)
                playTrackInternal(nextTrack, queue, isAutoTransition = false, preserveCollection = true)
            } finally {
                pendingTrackDelayJob = null
                AmplyPlaybackBridge.updatePendingTrackDelay(false)
            }
        }
    }

    private fun prefetchNextTrackStream(currentTrack: Track, queue: List<Track>, repeatMode: RepeatModeOption) {
        if (repeatMode == RepeatModeOption.INFINITE) return
        if (repeatMode == RepeatModeOption.ONCE && _uiState.value.playCountForCurrent < 1) return
        if (queue.size <= 1) return
        val idx = queue.indexOfFirst { it.id == currentTrack.id }
        val nextTrack = if (idx in 0 until queue.lastIndex) {
            queue.getOrNull(idx + 1)
        } else {
            null
        } ?: return
        if (nextTrack.id == prefetchingTrackId) return
        if (hasFreshPrefetchedUrl(nextTrack.id)) return
        prefetchingTrackId = nextTrack.id
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                // Local cache fast-path: preload directly into service standby player with zero network wait.
                val cachedFile = trackCache.getCachedFile(nextTrack.id)
                if (cachedFile != null) {
                    val item = MediaItem.Builder()
                        .setMediaId(nextTrack.id)
                        .setUri(Uri.fromFile(cachedFile))
                        .setMediaMetadata(buildTrackMediaMetadata(nextTrack))
                        .build()
                    AmplyPlaybackBridge.prepareNext(item)
                    return@launch
                }
                var effective = nextTrack
                val permalink = effective.permalinkUrl
                if (effective.transcodingUrl.isBlank() && permalink.startsWith("http")) {
                    val resolved = withTimeoutOrNull(6_000L) {
                        soundCloud.resolveByUrl(permalink).getOrNull()?.firstOrNull()
                    }
                    if (resolved != null && resolved.transcodingUrl.isNotBlank()) {
                        effective = effective.copy(
                            transcodingUrl = resolved.transcodingUrl,
                            artworkUrl = effective.artworkUrl.ifBlank { resolved.artworkUrl }
                        )
                    }
                }
                if (effective.transcodingUrl.isBlank()) return@launch
                val res = soundCloud.resolveStreamUrl(
                    transcodingUrl = effective.transcodingUrl,
                    oauthToken = currentOAuthToken,
                    rawCookies = currentRawCookies
                )
                res.onSuccess { url ->
                    if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
                        prefetchedStreamUrls[nextTrack.id] = url to android.os.SystemClock.elapsedRealtime()
                        val item = MediaItem.Builder()
                            .setMediaId(nextTrack.id)
                            .setUri(url)
                            .setMediaMetadata(buildTrackMediaMetadata(effective))
                            .build()
                        AmplyPlaybackBridge.prepareNext(item)
                    }
                }
            } finally {
                if (prefetchingTrackId == nextTrack.id) {
                    prefetchingTrackId = null
                }
            }
        }
    }

    private fun isControllerUsable(mc: MediaController?): Boolean {
        if (mc == null) return false
        return runCatching { mc.isConnected }.getOrDefault(false)
    }

    private fun syncPlayerProgress(mc: MediaController, ignoreSeekGuard: Boolean = false) {
        if (!isControllerUsable(mc)) return
        val existingTrack = _uiState.value.currentTrack
        val mediaItem = runCatching { mc.currentMediaItem }.getOrNull()
        val mediaId = mediaItem?.mediaId?.takeIf { it.isNotBlank() }
        val isSwitching = playJob?.isActive == true || recoveringTrackId != null
        if (mediaItem != null && mediaId != null && (existingTrack == null || (mediaId != existingTrack.id && !isSwitching && runCatching { mc.isPlaying || mc.playWhenReady }.getOrDefault(false)))) {
            trackFromMediaItem(mediaItem)?.let { restored ->
                _uiState.update { st ->
                    st.copy(
                        currentTrack = restored,
                        allKnownTracks = st.allKnownTracks + (restored.id to restored),
                        durationMs = runCatching { mc.duration.takeIf { it > 0L } }.getOrNull()
                            ?: st.durationMs.coerceAtLeast(restored.durationMs)
                    )
                }
            }
        }
        val currentTrackId = _uiState.value.currentTrack?.id ?: return
        val snapshot = runCatching {
            if (mediaId != null && mediaId != currentTrackId) return
            val suppressed = mc.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
            val actuallyPlaying = mc.isPlaying && !suppressed
            Triple(
                mc.currentPosition.coerceAtLeast(0L),
                mc.duration.takeIf { it > 0L },
                actuallyPlaying to (mc.playbackState == Player.STATE_BUFFERING)
            )
        }.getOrElse { err ->
            android.util.Log.w("AmplyViewModel", "syncPlayerProgress ignored error: ${err.message}")
            return
        }

        val (rawPos, rawDur, playFlags) = snapshot
        val (isPlayingNow, isBufferingNow) = playFlags
        val now = android.os.SystemClock.elapsedRealtime()
        val suppressedNow = runCatching {
            mc.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
        }.getOrDefault(false)
        val resolvedIsPlaying = if (suppressedNow) {
            optimisticIsPlaying = null
            false
        } else {
            val pendingPlay = optimisticIsPlaying
            if (pendingPlay != null && (now - optimisticPlayToggleAtMs) < optimisticPlayGuardMs) {
                if (isPlayingNow == pendingPlay) {
                    optimisticIsPlaying = null
                }
                pendingPlay
            } else {
                optimisticIsPlaying = null
                isPlayingNow
            }
        }
        val inSeekGuard = !ignoreSeekGuard && lastSeekTargetMs >= 0L && (now - lastSeekAtMs) < 750L
        val resolvedPos = if (inSeekGuard) {
            if (kotlin.math.abs(rawPos - lastSeekTargetMs) < 1200L) {
                lastSeekTargetMs = -1L
                rawPos
            } else {
                lastSeekTargetMs
            }
        } else {
            rawPos
        }

        val durNow = rawDur ?: _uiState.value.durationMs
        val clampedPos = if (durNow > 0L) resolvedPos.coerceIn(0L, durNow) else resolvedPos
        if (_positionMs.value != clampedPos) {
            _positionMs.value = clampedPos
        }

        _uiState.update { state ->
            val dur = rawDur ?: state.durationMs
            if (
                state.durationMs == dur &&
                state.isPlaying == resolvedIsPlaying &&
                state.isBuffering == isBufferingNow
            ) {
                state
            } else {
                state.copy(
                    positionMs = clampedPos,
                    durationMs = dur,
                    isPlaying = resolvedIsPlaying,
                    isBuffering = isBufferingNow
                )
            }
        }
    }

    // Single-source-of-truth playback tracker: credits only real forward unique playback.
    private var trackedTrackId: String? = null
    private var trackedPlayedMs: Long = 0L
    private var trackedUniqueMaxPosMs: Long = 0L
    private var trackedLastPosMs: Long = -1L
    private var trackedCounted: Boolean = false
    private var trackedEventTimestampMs: Long = 0L

    private fun playThresholdMs(durationMs: Long): Long {
        if (durationMs <= 0L) return 30_000L
        return if (durationMs < 30_000L) {
            (durationMs * 0.8f).toLong().coerceAtLeast(1_000L)
        } else {
            30_000L
        }
    }

    private fun resetPlaybackTracker(trackId: String?) {
        trackedTrackId = trackId
        trackedPlayedMs = 0L
        trackedUniqueMaxPosMs = 0L
        trackedLastPosMs = -1L
        trackedCounted = false
        trackedEventTimestampMs = 0L
    }

    private fun recordQualifiedPlay(track: Track, playedMs: Long) {
        val ts = System.currentTimeMillis()
        trackedEventTimestampMs = ts
        val artistKey = track.artist.ifBlank { "Неизвестный артист" }
        val genreKey = track.genre.ifBlank { "SoundCloud" }
        val event = PlayEvent(
            trackId = track.id,
            artist = artistKey,
            genre = genreKey,
            playedMs = playedMs.coerceAtLeast(1_000L),
            timestampMs = ts
        )
        _uiState.update { state ->
            val updatedGenres = state.genreCounts.toMutableMap().apply {
                this[genreKey] = (this[genreKey] ?: 0) + 1
            }
            val updatedArtists = state.artistPlayCounts.toMutableMap().apply {
                this[artistKey] = (this[artistKey] ?: 0) + 1
            }
            val updatedHistory = (state.playHistory + event).takeLast(AmplyStorage.MAX_PLAY_HISTORY)
            state.copy(
                sessionTracksPlayed = state.sessionTracksPlayed + 1,
                genreCounts = updatedGenres,
                artistPlayCounts = updatedArtists,
                playHistory = updatedHistory
            )
        }
        persistState()
    }

    private fun syncActivePlayEventDuration(trackId: String, playedMs: Long) {
        if (!trackedCounted || trackedEventTimestampMs <= 0L) return
        val targetTs = trackedEventTimestampMs
        _uiState.update { state ->
            val lastIdx = state.playHistory.lastIndex
            if (lastIdx < 0) return@update state
            val last = state.playHistory[lastIdx]
            if (last.trackId != trackId || last.timestampMs != targetTs || playedMs <= last.playedMs) {
                state
            } else {
                val updated = state.playHistory.toMutableList()
                updated[lastIdx] = last.copy(playedMs = playedMs)
                state.copy(playHistory = updated)
            }
        }
    }

    private fun trackPlaybackProgress(mc: MediaController, deltaElapsedMs: Long, isEnded: Boolean = false) {
        val currentTrack = _uiState.value.currentTrack ?: return
        val mediaId = mc.currentMediaItem?.mediaId
        if (mediaId != null && mediaId != currentTrack.id) return
        if (trackedTrackId != currentTrack.id) {
            resetPlaybackTracker(currentTrack.id)
        }

        val currentPos = mc.currentPosition.coerceAtLeast(0L)
        val durationMs = mc.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
        val isActivelyPlaying = mc.isPlaying && mc.playbackState == Player.STATE_READY

        if (isActivelyPlaying && trackedLastPosMs >= 0L) {
            val posDelta = currentPos - trackedLastPosMs
            val isRealForwardStep = posDelta in 1L..2_000L
            if (isRealForwardStep && currentPos >= trackedUniqueMaxPosMs) {
                val credited = minOf(deltaElapsedMs.coerceIn(0L, 1_000L), posDelta)
                trackedPlayedMs += credited
                trackedUniqueMaxPosMs = currentPos
            } else if (posDelta > 2_000L) {
                // Forward seek jump: advance watermark without crediting skipped audio.
                trackedUniqueMaxPosMs = maxOf(trackedUniqueMaxPosMs, currentPos)
            }
        }
        trackedLastPosMs = currentPos

        val threshold = playThresholdMs(durationMs)
        val qualifiedShortEnd = isEnded &&
            durationMs in 1_000L..29_999L &&
            trackedPlayedMs >= (durationMs * 0.8f).toLong().coerceAtLeast(1_000L)

        if (!trackedCounted && (trackedPlayedMs >= threshold || qualifiedShortEnd)) {
            trackedCounted = true
            recordQualifiedPlay(currentTrack, trackedPlayedMs)
        }
    }

    @Volatile
    private var lastSessionCheckMs: Long = 0L
    private val resumeSyncInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun isCloudAccount(state: AmplyUiState = _uiState.value): Boolean =
        state.account.isLoggedIn && state.account.provider == "soundcloud_oauth"

    private fun isAuthFailure(err: Throwable?): Boolean {
        val msg = err?.message.orEmpty()
        // Never treat DataDome captcha-delivery or rate-limit spam_warning as an expired session!
        if (msg.contains("captcha-delivery", ignoreCase = true) ||
            msg.contains("spam_warning", ignoreCase = true) ||
            msg.contains("HTTP 429")
        ) {
            return false
        }
        return msg.contains("HTTP 401") ||
            msg.contains("HTTP 403") ||
            msg.contains("Сессия недействительна") ||
            msg.contains("Сессия истекла") ||
            msg.contains("Нет доступа") ||
            msg.contains("Токен сессии")
    }

    private fun ensureActiveTokenOrRestore(): String? {
        if (currentUserId <= 0L) {
            _uiState.value.account.userId.toLongOrNull()?.takeIf { it > 0L }?.let { currentUserId = it }
        }
        currentOAuthToken?.takeIf { it.isNotBlank() }?.let { return it }
        val saved = sessionStore.load() ?: return null
        currentOAuthToken = saved.oauthToken
        currentRawCookies = saved.rawCookies
        if (currentUserId <= 0L && saved.userId > 0L) currentUserId = saved.userId
        return saved.oauthToken
    }

    private fun markSessionExpired(reason: String, rejectedToken: String? = null) {
        val target = rejectedToken?.takeIf { it.isNotBlank() } ?: currentOAuthToken.orEmpty()
        if (target.isNotBlank()) {
            val expired = sessionStore.expireIfCurrent(target)
            if (!expired) {
                // A newer token was already stored concurrently; keep the active session.
                return
            }
        } else {
            sessionStore.expireIfCurrent("")
        }
        currentOAuthToken = null
        currentRawCookies = null
        lastSessionCheckMs = 0L
        val msg = reason.ifBlank {
            "Сессия SoundCloud истекла — изменения не сохраняются на сервере. Перезайдите в браузере для синхронизации."
        }
        _uiState.update { state ->
            state.copy(
                sessionStatus = if (state.account.isLoggedIn) SessionStatus.EXPIRED else SessionStatus.GUEST,
                sessionMessage = if (state.account.isLoggedIn) msg else null,
                syncStatus = if (state.account.isLoggedIn) msg else state.syncStatus
            )
        }
    }

    fun onAppBackgrounded() {
        persistState(sync = true)
    }

    /**
     * Automatically validates session health and retries any queued SoundCloud outbox operations
     * when the app returns to the foreground in signed-in mode.
     */
    fun onAppResumed() {
        // Always resync playback state / reconnect controller when returning from background
        // so the player UI matches the notification shade and actual audio focus state.
        val mc = mediaController
        if (mc != null && isControllerUsable(mc)) {
            runCatching { syncPlayerProgress(mc, ignoreSeekGuard = true) }
        } else {
            if (mc != null) {
                mediaController = null
            }
            connectMediaSession(getApplication())
        }

        val state = _uiState.value
        if (!isCloudAccount(state) || state.isLoadingSession || state.isSigningIn) return
        val hasOutbox = state.pendingOutboxCount > 0
        val staleCheck = System.currentTimeMillis() - lastSessionCheckMs > 5 * 60_000L
        if (!hasOutbox && !staleCheck) return
        if (!resumeSyncInFlight.compareAndSet(false, true)) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val token = ensureActiveTokenOrRestore()
                if (token.isNullOrBlank()) {
                    markSessionExpired("Сессия SoundCloud истекла — перезайдите в браузере, чтобы изменения сохранялись на сервере")
                    return@launch
                }
                if (staleCheck) {
                    val meRes = soundCloudClient.fetchMeProfile(token, currentRawCookies)
                    meRes.onSuccess { profile ->
                        lastSessionCheckMs = System.currentTimeMillis()
                        currentUserId = profile.id.takeIf { it > 0L } ?: currentUserId
                        sessionStore.save(token, currentRawCookies, currentUserId)
                        _uiState.update { it.copy(sessionStatus = SessionStatus.ACTIVE, sessionMessage = null) }
                    }.onFailure { err ->
                        if (isAuthFailure(err)) {
                            val refreshRes = sessionRefresher.refresh(
                                force = true,
                                rejectedToken = token,
                                accountRejected = true
                            )
                            when (refreshRes) {
                                is AmplySessionRefresher.RefreshResult.Refreshed -> {
                                    currentOAuthToken = refreshRes.oauthToken
                                    currentRawCookies = refreshRes.rawCookies
                                    if (refreshRes.userId > 0L) currentUserId = refreshRes.userId
                                    lastSessionCheckMs = System.currentTimeMillis()
                                    _uiState.update { it.copy(sessionStatus = SessionStatus.ACTIVE, sessionMessage = null) }
                                }
                                is AmplySessionRefresher.RefreshResult.NetworkError -> {
                                    _uiState.update {
                                        it.copy(sessionMessage = "Нет связи с SoundCloud — изменения ждут авто-синхронизации")
                                    }
                                    return@launch
                                }
                                else -> {
                                    markSessionExpired(
                                        "Сессия SoundCloud истекла (${err.message ?: "401/403"}) — перезайдите в браузере, чтобы изменения сохранялись на сервере",
                                        rejectedToken = token
                                    )
                                    return@launch
                                }
                            }
                        } else {
                            _uiState.update {
                                it.copy(sessionMessage = "Нет связи с SoundCloud — изменения ждут авто-синхронизации")
                            }
                            return@launch
                        }
                    }
                }
                val activeToken = currentOAuthToken ?: token
                if (!_uiState.value.isReadOnlyBlocked && _uiState.value.pendingOutboxCount > 0 && activeToken.isNotBlank()) {
                    flushAllOutbox(activeToken)
                }
                if (activeToken.isNotBlank()) {
                    syncCloudPlayHistoryIfPossible(activeToken)
                }
            } finally {
                resumeSyncInFlight.set(false)
            }
        }
    }

    private fun restoreSessionAndSync(app: Application) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _uiState.update { it.copy(isLoadingSession = true) }
            try {
                val saved = sessionStore.load()
                if (saved != null) {
                    currentOAuthToken = saved.oauthToken
                    currentRawCookies = saved.rawCookies
                    currentUserId = saved.userId
                    _uiState.update {
                        it.copy(
                            sessionStatus = SessionStatus.ACTIVE,
                            sessionMessage = null
                        )
                    }
                    val meRes = soundCloudClient.fetchMeProfile(saved.oauthToken, saved.rawCookies)
                    meRes.onSuccess { profile ->
                        lastSessionCheckMs = System.currentTimeMillis()
                        currentUserId = profile.id.takeIf { it > 0L } ?: saved.userId
                        sessionStore.save(saved.oauthToken, saved.rawCookies, currentUserId)
                        val letter = profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
                        _uiState.update { state ->
                            state.copy(
                                account = state.account.copy(
                                    isLoggedIn = true,
                                    username = profile.displayName,
                                    provider = "soundcloud_oauth",
                                    avatarLetter = letter,
                                    userId = profile.id.takeIf { id -> id > 0L }?.toString() ?: state.account.userId,
                                    avatarUrl = profile.avatarUrl.ifBlank { state.account.avatarUrl },
                                    bio = profile.bio.ifBlank { state.account.bio },
                                    handle = profile.username.trimStart('@').ifBlank { state.account.handle },
                                    permalinkUrl = profile.permalinkUrl.ifBlank { state.account.permalinkUrl },
                                    followersCount = if (profile.followersCount >= 0) profile.followersCount else state.account.followersCount,
                                    trackCount = if (profile.trackCount >= 0) profile.trackCount else state.account.trackCount
                                ),
                                sessionStatus = SessionStatus.ACTIVE,
                                sessionMessage = null
                            )
                        }
                        persistState()
                        flushAllOutbox(saved.oauthToken)
                    }.onFailure { err ->
                        if (isAuthFailure(err)) {
                            markSessionExpired("Сессия SoundCloud истекла — перезайдите в браузере, чтобы изменения сохранялись на сервере")
                        } else {
                            _uiState.update {
                                it.copy(
                                    sessionStatus = SessionStatus.ACTIVE,
                                    sessionMessage = "Нет связи с SoundCloud — изменения ждут авто-синхронизации"
                                )
                            }
                        }
                    }
                    return@launch
                }

                // Migration fallback: recover alive session cookie from WebView CookieManager if present.
                val accountState = _uiState.value.account
                if (accountState.isLoggedIn && accountState.provider == "soundcloud_oauth") {
                    val cookies = runCatching { AmplyAuthHelper.readSoundCloudCookies() }.getOrDefault("")
                    val token = AmplyAuthHelper.extractTokenFromCookies(cookies)
                    if (!token.isNullOrBlank()) {
                        val meRes = soundCloudClient.fetchMeProfile(token, cookies)
                        meRes.onSuccess { profile ->
                            lastSessionCheckMs = System.currentTimeMillis()
                            currentOAuthToken = token
                            currentRawCookies = cookies
                            currentUserId = profile.id
                            sessionStore.save(token, cookies, profile.id)
                            val letter = profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
                            _uiState.update { state ->
                                state.copy(
                                    account = state.account.copy(
                                        isLoggedIn = true,
                                        username = profile.displayName,
                                        avatarLetter = letter,
                                        userId = profile.id.takeIf { id -> id > 0L }?.toString() ?: state.account.userId,
                                        avatarUrl = profile.avatarUrl.ifBlank { state.account.avatarUrl },
                                        bio = profile.bio.ifBlank { state.account.bio },
                                        handle = profile.username.trimStart('@').ifBlank { state.account.handle },
                                        permalinkUrl = profile.permalinkUrl.ifBlank { state.account.permalinkUrl },
                                        followersCount = if (profile.followersCount >= 0) profile.followersCount else state.account.followersCount,
                                        trackCount = if (profile.trackCount >= 0) profile.trackCount else state.account.trackCount
                                    ),
                                    sessionStatus = SessionStatus.ACTIVE,
                                    sessionMessage = null
                                )
                            }
                            persistState()
                            writeBridge.reloadForLoginChange(cookies, token)
                            flushAllOutbox(token)
                            return@launch
                        }
                    }
                    // Account claims logged in, but no valid token exists anywhere -> explicitly flag EXPIRED.
                    markSessionExpired("Сессия SoundCloud истекла — перезайдите в браузере, чтобы изменения сохранялись на сервере")
                } else {
                    // Guest mode: strictly local, clear any stale leftover web cookies safely now.
                    writeBridge.clearStaleWebSessionIfGuest()
                    _uiState.update {
                        it.copy(
                            sessionStatus = SessionStatus.GUEST,
                            sessionMessage = null,
                            outboxStatus = null,
                            pendingLikeOps = emptyMap(),
                            pendingFollowOps = emptyMap(),
                            pendingPlaylistOps = emptyList()
                        )
                    }
                }
            } finally {
                _uiState.update { it.copy(isLoadingSession = false) }
            }
        }
    }

    init {
        soundCloudClient.clientIdProvider.attachPrefs(application)
        AmplyPlaybackBridge.onSkipNext = skipNextBridge
        AmplyPlaybackBridge.onSkipPrevious = skipPrevBridge
        AmplyPlaybackBridge.onToggleLike = toggleLikeBridge
        AmplyPlaybackBridge.onStreamSourceError = streamSourceErrorBridge
        AmplyPlaybackBridge.onTrackEnded = trackEndedBridge
        AmplyPlaybackBridge.onPlaybackMonitorTick = playbackMonitorTickBridge
        AmplyPlaybackBridge.hasNextOrAutoMix = true
        AmplyPlaybackBridge.updateTransitionSettings(
            crossfadeMs = effectiveCrossfadeDurationMs(_uiState.value),
            gapless = _uiState.value.gaplessPlayback && !_uiState.value.crossfadeEnabled && _uiState.value.delayBetweenTracksSec <= 0,
            delayMs = _uiState.value.delayBetweenTracksSec.coerceIn(0, 12) * 1_000L
        )
        dev.amply.player.ui.haptics.AmplyHaptics.enabled = _uiState.value.hapticScrubEnabled
        syncMediaSessionLikeState()
        syncMediaSessionRepeatMode(_uiState.value.repeatMode)
        syncMediaSessionShuffleMode(_uiState.value.isShuffleEnabled)
        registerNetworkCallback(application)
        connectMediaSession(application)
        restoreSessionAndSync(application)
        viewModelScope.launch {
            var lastLiked: Boolean? = null
            _uiState.collect { state ->
                val liked = state.currentTrack?.let { it.id in state.favoriteTrackIds } ?: false
                if (liked != lastLiked) {
                    lastLiked = liked
                    AmplyPlaybackBridge.updateLiked(liked)
                }
            }
        }
        viewModelScope.launch {
            sessionStore.sessionExpired.collect { expired ->
                if (expired && _uiState.value.account.isLoggedIn && _uiState.value.sessionStatus != SessionStatus.EXPIRED) {
                    _uiState.update { state ->
                        state.copy(
                            sessionStatus = SessionStatus.EXPIRED,
                            sessionMessage = state.sessionMessage
                                ?: "Сессия SoundCloud истекла — перезайдите в браузере, чтобы изменения сохранялись на сервере"
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            writeBridge.isReadOnlyBlocked.collect { blocked ->
                _uiState.update {
                    it.copy(
                        isReadOnlyBlocked = blocked,
                        readOnlyReason = if (blocked) writeBridge.readOnlyReason.value else null
                    )
                }
            }
        }
        viewModelScope.launch {
            val tickMs = 100L
            var listeningAccMs = 0L
            var saveAccMs = 0L
            var lastTickElapsed = android.os.SystemClock.elapsedRealtime()
            while (true) {
                delay(tickMs)
                val now = android.os.SystemClock.elapsedRealtime()
                val delta = (now - lastTickElapsed).coerceIn(0L, 1000L)
                lastTickElapsed = now
                val mc = mediaController ?: continue
                if (!isControllerUsable(mc)) {
                    mediaController = null
                    if (_uiState.value.isPlaying || _uiState.value.isBuffering) {
                        _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                    }
                    continue
                }
                val isPlayingSafe = runCatching {
                    mc.isPlaying && mc.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
                }.getOrDefault(false)
                if (isPlayingSafe) {
                    val currentTrack = _uiState.value.currentTrack
                    val currentTrackId = currentTrack?.id
                    val mediaId = runCatching { mc.currentMediaItem?.mediaId }.getOrNull()
                    if (currentTrackId != null && (mediaId == null || mediaId == currentTrackId)) {
                        runCatching {
                            syncPlayerProgress(mc)
                            trackPlaybackProgress(mc, delta)
                            if (mc.playbackState == Player.STATE_READY) {
                                listeningAccMs += delta
                                saveAccMs += delta
                                val st = _uiState.value
                                val dur = st.durationMs
                                val pos = _positionMs.value
                                if (dur > 1_500L && pos > 0L) {
                                    val remainingMs = (dur - pos).coerceAtLeast(0L)
                                    val requestedCrossfadeMs = effectiveCrossfadeDurationMs(st)
                                    val effectiveFadeMs = computeEffectiveCrossfadeMs(requestedCrossfadeMs, dur)
                                    val preloadWindowMs = maxOf(45_000L, effectiveFadeMs + 15_000L)
                                    val idx = st.queue.indexOfFirst { it.id == currentTrackId }
                                    val shouldHoldForRepeat = st.repeatMode == RepeatModeOption.INFINITE ||
                                        (st.repeatMode == RepeatModeOption.ONCE && st.playCountForCurrent < 1)
                                    if (remainingMs in 1L..preloadWindowMs && !shouldHoldForRepeat) {
                                        if (st.queue.size > 1 && idx in 0 until st.queue.lastIndex) {
                                            prefetchNextTrackStream(currentTrack, st.queue, st.repeatMode)
                                        } else if (idx == st.queue.lastIndex) {
                                            loadAndPlayAutoMix(currentTrack, playImmediately = false)
                                        }
                                    }
                                    // Strict priority: when crossfade > 0, it overrides gapless and triggers
                                    // the real preloaded overlap right at remainingMs <= effectiveFadeMs.
                                    if (
                                        effectiveFadeMs >= 300L &&
                                        !AmplyPlaybackBridge.isCrossfadeActive &&
                                        crossfadeAutoTriggeredForId != currentTrackId &&
                                        !shouldHoldForRepeat &&
                                        remainingMs in 1L..(effectiveFadeMs + 150L)
                                    ) {
                                        val nextTrack = if (idx in 0 until st.queue.lastIndex) {
                                            st.queue.getOrNull(idx + 1)
                                        } else {
                                            null
                                        }
                                        if (nextTrack != null) {
                                            crossfadeAutoTriggeredForId = currentTrackId
                                            playTrackInternal(nextTrack, st.queue, isAutoTransition = true, preserveCollection = true)
                                        }
                                    }
                                }
                            }
                        }.onFailure { err ->
                            android.util.Log.w("AmplyViewModel", "Tick loop ignored error: ${err.message}")
                        }
                        if (listeningAccMs >= 5000L) {
                            val addMs = listeningAccMs
                            listeningAccMs = 0L
                            syncActivePlayEventDuration(currentTrackId, trackedPlayedMs)
                            _uiState.update {
                                it.copy(
                                    totalListeningMs = it.totalListeningMs + addMs,
                                    listeningByDay = it.listeningByDay.toMutableMap().apply {
                                        val k = currentDayKey()
                                        put(k, (this[k] ?: 0L) + addMs)
                                    }
                                )
                            }
                        }
                        if (saveAccMs >= 5000L) {
                            saveAccMs = 0L
                            persistState()
                        }
                    }
                } else if (_uiState.value.isPlaying) {
                    // Sync immediately if playback paused or lost audio focus externally.
                    runCatching { syncPlayerProgress(mc) }
                }
            }
        }
    }

    private fun persistState(sync: Boolean = false) {
        if (sync) {
            persistJob?.cancel()
            persistJob = null
            val snapshot = _uiState.value
            synchronized(persistLock) { storage.save(snapshot) }
        } else {
            persistJob?.cancel()
            persistJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                delay(150L)
                if (!isActive) return@launch
                val snapshot = _uiState.value
                synchronized(persistLock) { storage.save(snapshot) }
            }
        }
    }

    private fun connectMediaSession(app: Application) {
        reconnectJob?.cancel()
        reconnectJob = null
        controllerFuture?.let { previous ->
            runCatching { MediaController.releaseFuture(previous) }
        }
        val token = SessionToken(app, ComponentName(app, AmplyPlaybackService::class.java))
        val newFuture = MediaController.Builder(app, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    android.util.Log.w("AmplyViewModel", "MediaController disconnected; scheduling reconnect")
                    if (mediaController === controller) {
                        mediaController = null
                    }
                    // Keep currentTrack intact so the mini-player never disappears on transient disconnects.
                    reconnectJob?.cancel()
                    reconnectJob = viewModelScope.launch {
                        delay(1_000L)
                        if (!isControllerUsable(mediaController)) {
                            connectMediaSession(app)
                        }
                    }
                }
            })
            .buildAsync()
        controllerFuture = newFuture
        newFuture.addListener({
            runCatching {
                mediaController = newFuture.get().apply {
                    addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            runCatching { syncPlayerProgress(this@apply) }
                            if (!isPlaying) persistState()
                        }

                        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                            runCatching { syncPlayerProgress(this@apply) }
                            if (!playWhenReady) persistState()
                        }

                        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                            runCatching { syncPlayerProgress(this@apply) }
                        }

                        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                                val repeatedId = mediaItem?.mediaId ?: _uiState.value.currentTrack?.id
                                if (repeatedId != null) {
                                    runCatching { trackPlaybackProgress(this@apply, 0L, isEnded = true) }
                                    syncActivePlayEventDuration(repeatedId, trackedPlayedMs)
                                    resetPlaybackTracker(repeatedId)
                                }
                                lastHandledEndTrackId = null
                                lastHandledEndAtMs = 0L
                                crossfadeAutoTriggeredForId = null
                                _positionMs.value = 0L
                            } else if (mediaItem != null && mediaItem.mediaId.isNotBlank() && playJob?.isActive != true && recoveringTrackId == null) {
                                val currentId = _uiState.value.currentTrack?.id
                                if (mediaItem.mediaId != currentId) {
                                    trackFromMediaItem(mediaItem)?.let { restored ->
                                        _uiState.update { st ->
                                            st.copy(
                                                currentTrack = restored,
                                                allKnownTracks = st.allKnownTracks + (restored.id to restored),
                                                durationMs = duration.takeIf { it > 0L }
                                                    ?: st.durationMs.coerceAtLeast(restored.durationMs)
                                            )
                                        }
                                    }
                                }
                            }
                            syncMediaSessionLikeState()
                            runCatching { syncPlayerProgress(this@apply, ignoreSeekGuard = true) }
                        }

                        override fun onPositionDiscontinuity(
                            oldPosition: Player.PositionInfo,
                            newPosition: Player.PositionInfo,
                            reason: Int
                        ) {
                            runCatching { syncPlayerProgress(this@apply) }
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            runCatching { syncPlayerProgress(this@apply) }
                            if (playbackState == Player.STATE_READY) {
                                autoMixFailedStreak = 0
                                pendingAutoResumeOnNetwork = false
                                pendingAutoResumePositionMs = 0L
                                AmplyPlaybackBridge.updateTransitioning(false)
                                _uiState.value.currentTrack?.id?.let { tid ->
                                    streamRetryAttempts.remove(tid)
                                    if (recoveringTrackId == tid) recoveringTrackId = null
                                }
                            }
                            if (playbackState == Player.STATE_ENDED) {
                                handleTrackEnded()
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            val currentId = _uiState.value.currentTrack?.id.orEmpty()
                            if (recoveringTrackId == currentId && streamRecoveryJob?.isActive == true) {
                                android.util.Log.i(
                                    "AmplyViewModel",
                                    "Suppressing transient error banner during stream recovery for $currentId [${error.errorCodeName}]"
                                )
                                return
                            }
                            val savedPos = runCatching { this@apply.currentPosition.coerceAtLeast(0L) }.getOrDefault(_positionMs.value)
                            if (tryScheduleStreamRecovery(currentId, savedPos, error.errorCode, null, error.message)) {
                                return
                            }
                            android.util.Log.e(
                                "AmplyViewModel",
                                "Playback error [${error.errorCodeName}]: ${error.message}",
                                error
                            )
                            val s = currentStrings()
                            _uiState.update {
                                it.copy(
                                    isPlaying = false,
                                    isBuffering = false,
                                    playbackError = s.playbackStreamFailed(error.errorCodeName, error.message ?: s.playbackUnavailableStream)
                                )
                            }
                        }
                    })
                    runCatching {
                        currentMediaItem?.let { item ->
                            val current = _uiState.value.currentTrack
                            if (current == null || (isPlaying && item.mediaId.isNotBlank() && item.mediaId != current.id)) {
                                trackFromMediaItem(item)?.let { restored ->
                                    _uiState.update { st ->
                                        st.copy(
                                            currentTrack = restored,
                                            allKnownTracks = st.allKnownTracks + (restored.id to restored),
                                            durationMs = duration.takeIf { it > 0L } ?: st.durationMs.coerceAtLeast(restored.durationMs)
                                        )
                                    }
                                }
                            }
                        }
                        syncMediaSessionLikeState()
                        syncMediaSessionRepeatMode(_uiState.value.repeatMode)
                        syncMediaSessionShuffleMode(_uiState.value.isShuffleEnabled)
                        syncPlayerProgress(this, ignoreSeekGuard = true)
                    }
                }
            }.onFailure { err ->
                android.util.Log.e("AmplyViewModel", "Failed to connect MediaController", err)
            }
        }, ContextCompat.getMainExecutor(app))
    }

    private suspend fun awaitMediaController(timeoutMs: Long = 3500L): MediaController? {
        mediaController?.let { existing ->
            if (isControllerUsable(existing)) return existing
            mediaController = null
        }
        val app = getApplication<Application>()
        val existingDoneCtrl = controllerFuture?.takeIf { !it.isCancelled && it.isDone }?.let {
            runCatching { it.get() }.getOrNull()
        }
        val activeFuture = if (
            controllerFuture != null &&
            controllerFuture?.isCancelled == false &&
            (controllerFuture?.isDone == false || isControllerUsable(existingDoneCtrl))
        ) {
            controllerFuture
        } else {
            connectMediaSession(app)
            controllerFuture
        } ?: return null

        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                activeFuture.addListener({
                    val ctrl = runCatching { activeFuture.get() }.getOrNull()
                    if (isControllerUsable(ctrl)) {
                        mediaController = ctrl
                        if (cont.isActive) cont.resume(ctrl)
                    } else {
                        if (cont.isActive) cont.resume(null)
                    }
                }, ContextCompat.getMainExecutor(app))
            }
        }
    }

    private fun handleTrackEnded() {
        val currentSnap = _uiState.value.currentTrack
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        if (
            currentSnap != null &&
            lastHandledEndTrackId == currentSnap.id &&
            (nowElapsed - lastHandledEndAtMs) < 1_500L
        ) {
            return
        }
        lastHandledEndTrackId = currentSnap?.id
        lastHandledEndAtMs = nowElapsed
        // Post outside ExoPlayer's listener callback stack to avoid re-entrant MediaController crashes.
        viewModelScope.launch {
            runCatching {
                val state = _uiState.value
                val current = state.currentTrack
                val mc = mediaController
                val itemMediaId = mc?.takeIf(::isControllerUsable)?.let {
                    runCatching { it.currentMediaItem?.mediaId }.getOrNull()
                }
                // Guard against stale STATE_ENDED firing while an auto-crossfade ramp, delay timer, or manual skip is active.
                if (
                    current != null && (
                        (crossfadeAutoTriggeredForId == current.id && AmplyPlaybackBridge.isCrossfadeActive) ||
                            AmplyPlaybackBridge.isPendingTrackDelay ||
                            (itemMediaId != null && itemMediaId != current.id)
                        )
                ) {
                    return@launch
                }
                if (mc != null && isControllerUsable(mc) && current != null) {
                    runCatching { trackPlaybackProgress(mc, 0L, isEnded = true) }
                    syncActivePlayEventDuration(current.id, trackedPlayedMs)
                }
                when (state.repeatMode) {
                    RepeatModeOption.INFINITE -> {
                        // Safety net: ExoPlayer loops natively via REPEAT_MODE_ONE; never advance away from current track.
                        lastHandledEndTrackId = null
                        lastHandledEndAtMs = 0L
                        crossfadeAutoTriggeredForId = null
                        resetPlaybackTracker(current?.id)
                        runCatching {
                            mediaController?.takeIf(::isControllerUsable)?.apply {
                                repeatMode = Player.REPEAT_MODE_ONE
                                seekTo(0L)
                                play()
                            }
                        }
                    }
                    RepeatModeOption.ONCE -> {
                        if (state.playCountForCurrent < 1) {
                            lastHandledEndTrackId = null
                            lastHandledEndAtMs = 0L
                            crossfadeAutoTriggeredForId = null
                            resetPlaybackTracker(current?.id)
                            _uiState.update { it.copy(playCountForCurrent = state.playCountForCurrent + 1) }
                            runCatching {
                                mediaController?.takeIf(::isControllerUsable)?.apply {
                                    repeatMode = Player.REPEAT_MODE_OFF
                                    seekTo(0L)
                                    play()
                                }
                            }
                        } else {
                            advanceAfterNaturalTrackEnd(state)
                        }
                    }
                    RepeatModeOption.OFF -> advanceAfterNaturalTrackEnd(state)
                }
            }.onFailure { err ->
                android.util.Log.e("AmplyViewModel", "handleTrackEnded failed", err)
            }
        }
    }

    private fun advanceAfterNaturalTrackEnd(state: AmplyUiState, wrapQueue: Boolean = false) {
        val current = state.currentTrack ?: return
        val delaySec = state.delayBetweenTracksSec
        val queue = state.queue
        val idx = queue.indexOfFirst { it.id == current.id }
        val next = when {
            idx in 0 until queue.lastIndex -> queue.getOrNull(idx + 1)
            wrapQueue && queue.size > 1 -> queue.firstOrNull { it.id != current.id }
            idx == -1 -> queue.firstOrNull { it.id != current.id }
            else -> null
        }
        if (delaySec > 0) {
            if (next != null) {
                scheduleDelayedAutoNext(next, queue, delaySec)
            } else {
                loadAndPlayAutoMix(current, playImmediately = true)
            }
            return
        }
        if (next != null) {
            playTrackInternal(
                track = next,
                newQueue = queue,
                isAutoTransition = false,
                preserveCollection = true,
                isNaturalAdvance = true
            )
        } else {
            loadAndPlayAutoMix(current, playImmediately = true)
        }
    }

    fun selectTab(tab: AmplyTab) {
        if (tab == AmplyTab.SEARCH && _uiState.value.selectedTab != AmplyTab.SEARCH) {
            searchJob?.cancel()
            searchJob = null
            searchGeneration.incrementAndGet()
            _uiState.update {
                it.copy(
                    selectedTab = tab,
                    activeOverlay = OverlayRoute.NONE,
                    searchQuery = "",
                    searchResults = emptyList(),
                    searchTracksNextHref = null,
                    searchArtistsResults = emptyList(),
                    searchArtistsNextHref = null,
                    searchCollectionsResults = emptyList(),
                    searchCollectionsNextHref = null,
                    isSearching = false,
                    isLoadingMoreSearch = false,
                    searchError = null,
                    searchLoadMoreError = null
                )
            }
            return
        }
        _uiState.update { it.copy(selectedTab = tab, activeOverlay = OverlayRoute.NONE) }
    }
    fun openOverlay(route: OverlayRoute) = _uiState.update { state ->
        state.copy(
            activeOverlay = route,
            transferStatus = null,
            authError = null,
            syncStatus = if (route == OverlayRoute.ACCOUNT && state.syncStatus == "Вход не завершён") null else state.syncStatus
        )
    }
    fun closeOverlay() = _uiState.update { state ->
        state.copy(
            activeOverlay = OverlayRoute.NONE,
            authError = null,
            syncStatus = if (state.syncStatus == "Вход не завершён") null else state.syncStatus
        )
    }

    private var searchJob: kotlinx.coroutines.Job? = null
    private val searchGeneration = java.util.concurrent.atomic.AtomicLong(0L)

    fun onSearchQueryChange(query: String) {
        searchJob?.cancel()
        searchJob = null
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            searchGeneration.incrementAndGet()
            _uiState.update {
                it.copy(
                    searchQuery = query,
                    searchResults = emptyList(),
                    searchTracksNextHref = null,
                    searchArtistsResults = emptyList(),
                    searchArtistsNextHref = null,
                    searchCollectionsResults = emptyList(),
                    searchCollectionsNextHref = null,
                    isSearching = false,
                    isLoadingMoreSearch = false,
                    searchError = null,
                    searchLoadMoreError = null
                )
            }
            return
        }
        _uiState.update { it.copy(searchQuery = query, searchError = null, searchLoadMoreError = null) }
        if (trimmed.length >= 2) {
            val reqGen = searchGeneration.incrementAndGet()
            searchJob = viewModelScope.launch {
                delay(300L)
                executeSearchInternal(trimmed, reqGen, saveToHistory = false)
            }
        }
    }

    fun submitSearch() {
        val q = _uiState.value.searchQuery.trim()
        searchJob?.cancel()
        searchJob = null
        if (q.isEmpty()) {
            searchGeneration.incrementAndGet()
            _uiState.update {
                it.copy(
                    searchResults = emptyList(),
                    searchTracksNextHref = null,
                    searchArtistsResults = emptyList(),
                    searchArtistsNextHref = null,
                    searchCollectionsResults = emptyList(),
                    searchCollectionsNextHref = null,
                    isSearching = false,
                    isLoadingMoreSearch = false,
                    searchError = null,
                    searchLoadMoreError = null
                )
            }
            return
        }
        val reqGen = searchGeneration.incrementAndGet()
        searchJob = viewModelScope.launch {
            executeSearchInternal(q, reqGen, saveToHistory = true)
        }
    }

    private suspend fun executeSearchInternal(
        q: String,
        reqGen: Long,
        saveToHistory: Boolean
    ) {
        if (saveToHistory) {
            _uiState.update { state ->
                val updatedQueries = (listOf(q) + state.recentSearchQueries.filterNot { it.equals(q, ignoreCase = true) }).take(8)
                state.copy(recentSearchQueries = updatedQueries)
            }
            persistState()
        }
        _uiState.update {
            it.copy(
                isSearching = true,
                isLoadingMoreSearch = false,
                searchError = null,
                searchLoadMoreError = null
            )
        }
        try {
            val (tracksResult, artistsResult, collectionsResult) = coroutineScope {
                val tDef = async { soundCloud.searchTracksWithAvatars(q, limit = 50) }
                val aDef = async { soundCloud.searchUsers(q, limit = 50) }
                val cDef = async { soundCloud.searchCollections(q, limit = 50) }
                Triple(tDef.await(), aDef.await(), cDef.await())
            }
            if (reqGen != searchGeneration.get() || !_uiState.value.searchQuery.trim().equals(q, ignoreCase = true)) {
                return
            }
            val anySuccess = tracksResult.isSuccess || artistsResult.isSuccess || collectionsResult.isSuccess
            if (anySuccess) {
                val tracksPayload = tracksResult.getOrNull()
                val artistsPayload = artistsResult.getOrNull()
                val collectionsPayload = collectionsResult.getOrNull()
                val tracks = tracksPayload?.tracks.orEmpty().distinctBy { it.id }
                val artists = artistsPayload?.items.orEmpty().distinctBy { it.id }
                val collections = collectionsPayload?.items.orEmpty().distinctBy { it.id }
                _uiState.update { state ->
                    if (reqGen != searchGeneration.get() || !state.searchQuery.trim().equals(q, ignoreCase = true)) {
                        return@update state
                    }
                    val merged = state.allKnownTracks.toMutableMap()
                    tracks.forEach { merged[it.id] = it }
                    val extraAvatarsById = artists.mapNotNull { a ->
                        a.avatarUrl.takeIf { it.isNotBlank() }?.let { a.id to it }
                    }.toMap()
                    val extraAvatarsByName = artists.mapNotNull { a ->
                        a.avatarUrl.takeIf { it.isNotBlank() }?.let { a.name to it }
                    }.toMap()
                    val extraIdsByName = artists.associate { it.name.trim().lowercase() to it.id }
                    val isTotallyEmpty = tracks.isEmpty() && artists.isEmpty() && collections.isEmpty()
                    state.copy(
                        isSearching = false,
                        searchResults = tracks,
                        searchTracksNextHref = tracksPayload?.nextHref,
                        searchArtistsResults = artists,
                        searchArtistsNextHref = artistsPayload?.nextHref,
                        searchCollectionsResults = collections,
                        searchCollectionsNextHref = collectionsPayload?.nextHref,
                        allKnownTracks = merged,
                        artistAvatarsById = state.artistAvatarsById + tracksPayload?.artistAvatarsById.orEmpty() + extraAvatarsById,
                        artistArtworks = state.artistArtworks + tracksPayload?.artistAvatarsByName.orEmpty() + extraAvatarsByName,
                        artistIdByName = state.artistIdByName + tracksPayload?.artistIdsByName.orEmpty() + extraIdsByName,
                        searchError = if (isTotallyEmpty) currentStrings().searchNoResultsFor(q) else null
                    )
                }
                persistState()
            } else {
                val err = tracksResult.exceptionOrNull()
                    ?: artistsResult.exceptionOrNull()
                    ?: collectionsResult.exceptionOrNull()
                    ?: IllegalStateException("Search failed")
                _uiState.update { state ->
                    if (reqGen != searchGeneration.get() || !state.searchQuery.trim().equals(q, ignoreCase = true)) {
                        return@update state
                    }
                    val s = currentStrings()
                    state.copy(
                        isSearching = false,
                        searchError = if (SoundCloudClient.isDnsOrOfflineError(err)) {
                            formatUserError(err, fallback = s.searchCheckInternet)
                        } else {
                            s.searchError(formatUserError(err, fallback = s.searchCheckInternet))
                        }
                    )
                }
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        }
    }

    fun loadMoreSearch(filterIndex: Int) {
        val state = _uiState.value
        if (state.isSearching || state.isLoadingMoreSearch) return
        val reqGen = searchGeneration.get()
        val querySnapshot = state.searchQuery.trim()
        if (querySnapshot.isEmpty()) return

        val nextUrl = when (filterIndex) {
            0 -> state.searchTracksNextHref
            1 -> state.searchArtistsNextHref
            else -> state.searchCollectionsNextHref
        } ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreSearch = true, searchLoadMoreError = null) }
            try {
                when (filterIndex) {
                    0 -> {
                        val res = soundCloud.searchTracksPage(nextUrl)
                        if (reqGen != searchGeneration.get()) return@launch
                        res.onSuccess { page ->
                            _uiState.update { cur ->
                                val mergedTracks = (cur.searchResults + page.tracks).distinctBy { it.id }
                                val mergedKnown = cur.allKnownTracks.toMutableMap()
                                page.tracks.forEach { mergedKnown[it.id] = it }
                                cur.copy(
                                    searchResults = mergedTracks,
                                    searchTracksNextHref = page.nextHref?.takeIf { it != nextUrl },
                                    allKnownTracks = mergedKnown,
                                    artistAvatarsById = cur.artistAvatarsById + page.artistAvatarsById,
                                    artistArtworks = cur.artistArtworks + page.artistAvatarsByName,
                                    artistIdByName = cur.artistIdByName + page.artistIdsByName,
                                    searchLoadMoreError = null
                                )
                            }
                        }.onFailure { err ->
                            val s = currentStrings()
                            _uiState.update {
                                it.copy(searchLoadMoreError = formatUserError(err, fallback = s.searchLoadMoreError))
                            }
                        }
                    }
                    1 -> {
                        val res = soundCloud.searchUsersPage(nextUrl)
                        if (reqGen != searchGeneration.get()) return@launch
                        res.onSuccess { page ->
                            _uiState.update { cur ->
                                val mergedArtists = (cur.searchArtistsResults + page.items).distinctBy { it.id }
                                val extraAvatarsById = page.items.mapNotNull { a ->
                                    a.avatarUrl.takeIf { it.isNotBlank() }?.let { a.id to it }
                                }.toMap()
                                val extraAvatarsByName = page.items.mapNotNull { a ->
                                    a.avatarUrl.takeIf { it.isNotBlank() }?.let { a.name to it }
                                }.toMap()
                                val extraIdsByName = page.items.associate { it.name.trim().lowercase() to it.id }
                                cur.copy(
                                    searchArtistsResults = mergedArtists,
                                    searchArtistsNextHref = page.nextHref?.takeIf { it != nextUrl },
                                    artistAvatarsById = cur.artistAvatarsById + extraAvatarsById,
                                    artistArtworks = cur.artistArtworks + extraAvatarsByName,
                                    artistIdByName = cur.artistIdByName + extraIdsByName,
                                    searchLoadMoreError = null
                                )
                            }
                        }.onFailure { err ->
                            val s = currentStrings()
                            _uiState.update {
                                it.copy(searchLoadMoreError = formatUserError(err, fallback = s.searchLoadMoreError))
                            }
                        }
                    }
                    else -> {
                        val res = soundCloud.searchCollectionsPage(nextUrl)
                        if (reqGen != searchGeneration.get()) return@launch
                        res.onSuccess { page ->
                            _uiState.update { cur ->
                                val mergedCols = (cur.searchCollectionsResults + page.items).distinctBy { it.id }
                                cur.copy(
                                    searchCollectionsResults = mergedCols,
                                    searchCollectionsNextHref = page.nextHref?.takeIf { it != nextUrl },
                                    searchLoadMoreError = null
                                )
                            }
                        }.onFailure { err ->
                            val s = currentStrings()
                            _uiState.update {
                                it.copy(searchLoadMoreError = formatUserError(err, fallback = s.searchLoadMoreError))
                            }
                        }
                    }
                }
            } finally {
                _uiState.update { it.copy(isLoadingMoreSearch = false) }
            }
        }
    }

    fun removeRecentSearchQuery(query: String) {
        _uiState.update { state ->
            state.copy(recentSearchQueries = state.recentSearchQueries.filterNot { it.equals(query, ignoreCase = true) })
        }
        persistState()
    }

    fun clearRecentSearchQueries() {
        _uiState.update { it.copy(recentSearchQueries = emptyList()) }
        persistState()
    }

    fun clearListeningHistory() {
        _uiState.update { it.copy(recentlyPlayed = emptyList()) }
        persistState()
    }

    fun updateSortConfig(screen: SortScreenType, config: SortConfig) {
        _uiState.update { state ->
            state.copy(sortConfigs = state.sortConfigs + (screen to config))
        }
        storage.saveSortConfig(screen, config)
    }

    fun playTrack(track: Track, newQueue: List<Track>? = null) {
        playTrackInternal(track = track, newQueue = newQueue, isAutoTransition = false)
    }

    private fun playTrackInternal(
        track: Track,
        newQueue: List<Track>? = null,
        isAutoTransition: Boolean,
        collectionId: String? = null,
        preserveCollection: Boolean = false,
        keepShuffle: Boolean = false,
        isNaturalAdvance: Boolean = false
    ) {
        if (track.id.isBlank()) return
        if (track.isUnavailable || (track.transcodingUrl.isBlank() && !track.permalinkUrl.startsWith("http") && trackCache.getCachedFile(track.id) == null)) {
            _uiState.update { it.copy(playbackError = currentStrings().trackUnavailableTapError) }
            return
        }
        val isAutoOrAdvance = isAutoTransition || isNaturalAdvance
        if (!isAutoOrAdvance) {
            pendingAutoResumeOnNetwork = false
            pendingAutoResumePositionMs = 0L
        }
        lastHandledEndTrackId = null
        lastHandledEndAtMs = 0L
        cancelPendingTrackDelay()
        streamRecoveryJob?.cancel()
        streamRecoveryJob = null
        recoveringTrackId = null
        streamRetryAttempts.remove(track.id)
        playJob?.cancel()
        sessionPlayedTrackIds.add(track.id)
        if (newQueue != null) {
            unshuffledQueueTail = null
        }
        if (autoMixSeedTrackId != null && autoMixSeedTrackId != track.id) {
            autoMixJob?.cancel()
            autoMixJob = null
            autoMixSeedTrackId = null
            autoMixPlayWhenReady = false
        }
        val dedupedQueue = (newQueue ?: _uiState.value.queue.ifEmpty { listOf(track) })
            .distinctBy { it.id }
            .let { list -> if (list.any { it.id == track.id }) list else list + track }

        val prevTrackId = _uiState.value.currentTrack?.id
        if (prevTrackId != null) {
            if (!trackedCounted && trackedPlayedMs in 1_000L until 30_000L) {
                val prevTrack = _uiState.value.allKnownTracks[prevTrackId]
                if (prevTrack != null) {
                    val skippedEv = PlayEvent(
                        trackId = prevTrack.id,
                        artist = prevTrack.artist.ifBlank { "Неизвестный артист" },
                        genre = prevTrack.genre.ifBlank { "SoundCloud" },
                        playedMs = trackedPlayedMs,
                        timestampMs = System.currentTimeMillis(),
                        skipped = true
                    )
                    _uiState.update { s ->
                        s.copy(playHistory = (s.playHistory + skippedEv).takeLast(AmplyStorage.MAX_PLAY_HISTORY))
                    }
                }
            } else {
                syncActivePlayEventDuration(prevTrackId, trackedPlayedMs)
            }
        }
        resetPlaybackTracker(track.id)

        _uiState.update { state ->
            val updatedRecent = (listOf(track) + state.recentlyPlayed.filterNot { it.id == track.id })
                .take(AmplyStorage.MAX_RECENTLY_PLAYED)
            val merged = state.allKnownTracks + (track.id to track)
            // Never write track.artworkUrl into artistArtworks/artistAvatarsById!
            // Only record name -> artistId mapping when SoundCloud provided a numeric user ID.
            val cleanArtistId = track.artistId.trim()
            val updatedArtistIds = if (cleanArtistId.isNotEmpty() && track.artist.isNotBlank()) {
                state.artistIdByName + (track.artist.trim().lowercase() to cleanArtistId)
            } else {
                state.artistIdByName
            }
            val keepMixTag = newQueue == null && state.activeMixQueueTag != null
            val nextCollectionId = when {
                collectionId != null -> collectionId
                preserveCollection -> state.activeCollectionId
                else -> null
            }
            // Keep Shuffle enabled across manual skips, track switches, and auto-advances until user turns it off.
            val nextShuffleEnabled = state.isShuffleEnabled
            val finalQueue = if (newQueue != null && nextShuffleEnabled && !isAutoOrAdvance && !keepShuffle && dedupedQueue.size > 1) {
                val trackPos = dedupedQueue.indexOfFirst { it.id == track.id }
                if (trackPos in 0 until dedupedQueue.lastIndex) {
                    val prefix = dedupedQueue.subList(0, trackPos + 1)
                    val tail = dedupedQueue.subList(trackPos + 1, dedupedQueue.size)
                    unshuffledQueueTail = tail.toList()
                    prefix + tail.shuffled()
                } else {
                    dedupedQueue
                }
            } else {
                dedupedQueue
            }

            state.copy(
                currentTrack = track,
                queue = finalQueue,
                recentlyPlayed = updatedRecent,
                allKnownTracks = merged,
                artistIdByName = updatedArtistIds,
                positionMs = 0L,
                durationMs = track.durationMs.coerceAtLeast(1L),
                playCountForCurrent = 0,
                playbackError = null,
                autoMixStatus = null,
                activeMixQueueTag = if (keepMixTag) state.activeMixQueueTag else null,
                activeCollectionId = nextCollectionId,
                isShuffleEnabled = nextShuffleEnabled,
                isBuffering = true
            )
        }
        syncMediaSessionShuffleMode(_uiState.value.isShuffleEnabled)
        _positionMs.value = 0L
        persistState()

        lastSeekTargetMs = -1L
        optimisticIsPlaying = null
        crossfadeAutoTriggeredForId = null
        val fadeDurationMs = if (isAutoTransition) {
            effectiveCrossfadeDurationMs(_uiState.value)
        } else {
            0L
        }
        val useCrossfade = isAutoTransition && fadeDurationMs >= 300L

        // Manual switch / skip: immediately cancel any in-flight prefetch and crossfade so
        // rapid taps never pile up competing coroutines or leave a smeared fade tail.
        // Natural track advance preserves prefetched URLs and avoids pausing the foreground service.
        if (!isAutoOrAdvance) {
            prefetchJob?.cancel()
            prefetchingTrackId = null
            AmplyPlaybackBridge.cancelCrossfade()
            runCatching {
                mediaController?.takeIf(::isControllerUsable)?.let { ctrl ->
                    ctrl.volume = 1f
                    if (ctrl.isPlaying) {
                        ctrl.pause()
                    }
                }
            }
        }

        // Prefetch related tracks quietly when entering the last item in the queue (unless repeating).
        val trackIdx = dedupedQueue.indexOfFirst { it.id == track.id }
        if (
            trackIdx >= 0 &&
            trackIdx == dedupedQueue.lastIndex &&
            _uiState.value.repeatMode == RepeatModeOption.OFF
        ) {
            loadAndPlayAutoMix(track, playImmediately = false)
        }

        if (isAutoOrAdvance || _uiState.value.isPlaying) {
            ensurePlaybackServiceStarted(getApplication())
        }
        syncMediaSessionLikeState()
        AmplyPlaybackBridge.updateTransitioning(true)
        playJob = viewModelScope.launch {
            var startedPlayer = false
            try {
                // Fast path: play directly from verified atomic TrackCache when available.
                val cachedLocal = trackCache.getCachedFile(track.id)
                if (cachedLocal != null) {
                    val mc = awaitMediaController()
                    if (_uiState.value.currentTrack?.id == track.id && mc != null) {
                        val mediaItem = MediaItem.Builder()
                            .setMediaId(track.id)
                            .setUri(Uri.fromFile(cachedLocal))
                            .setMediaMetadata(buildTrackMediaMetadata(track))
                            .build()
                        runCatching {
                            startMediaItemWithTransition(mc, mediaItem, useCrossfade, fadeDurationMs)
                            startedPlayer = true
                        }.onFailure { err ->
                            runCatching { mc.volume = 1f }
                            android.util.Log.e("AmplyViewModel", "Failed to start cached MediaItem for ${track.id}", err)
                            val s = currentStrings()
                            _uiState.update {
                                it.copy(
                                    isBuffering = false,
                                    isPlaying = false,
                                    playbackError = s.playbackTrackStartFailed(err.message ?: s.playbackPlayerError)
                                )
                            }
                        }
                        return@launch
                    }
                }

                var effectiveTrack = track
                if (effectiveTrack.transcodingUrl.isBlank() && effectiveTrack.permalinkUrl.startsWith("http")) {
                    val resolved = withTimeoutOrNull(8_000L) {
                        soundCloud.resolveByUrl(effectiveTrack.permalinkUrl).getOrNull()?.firstOrNull()
                    }
                    if (resolved != null && resolved.transcodingUrl.isNotBlank()) {
                        effectiveTrack = effectiveTrack.copy(
                            transcodingUrl = resolved.transcodingUrl,
                            artworkUrl = effectiveTrack.artworkUrl.ifBlank { resolved.artworkUrl },
                            durationMs = if (effectiveTrack.durationMs > 0L) effectiveTrack.durationMs else resolved.durationMs,
                            artistId = effectiveTrack.artistId.ifBlank { resolved.artistId }
                        )
                    }
                }
                if (_uiState.value.currentTrack?.id != track.id) return@launch
                if (effectiveTrack.transcodingUrl.isBlank()) {
                    unavailableTrackStore.markUnavailable(track.id, "Empty transcoding URL")
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            playbackError = currentStrings().playbackStreamUnavailableFor(track.title)
                        )
                    }
                    return@launch
                }

                val prefetchedUrl = takeFreshPrefetchedUrl(track.id)
                var streamResult = if (!prefetchedUrl.isNullOrBlank()) {
                    Result.success(prefetchedUrl)
                } else {
                    soundCloud.resolveStreamUrl(
                        transcodingUrl = effectiveTrack.transcodingUrl,
                        oauthToken = currentOAuthToken,
                        rawCookies = currentRawCookies
                    )
                }

                // Retry once with a fresh transcoding URL if a persisted/stale URL expired (skip when DNS/offline).
                if (
                    streamResult.isFailure &&
                    !SoundCloudClient.isDnsOrOfflineError(streamResult.exceptionOrNull()) &&
                    effectiveTrack.permalinkUrl.startsWith("http")
                ) {
                    val freshTrack = soundCloud.resolveByUrl(effectiveTrack.permalinkUrl).getOrNull()?.firstOrNull()
                    if (freshTrack != null && freshTrack.transcodingUrl.isNotBlank()) {
                        effectiveTrack = effectiveTrack.copy(
                            transcodingUrl = freshTrack.transcodingUrl,
                            artworkUrl = effectiveTrack.artworkUrl.ifBlank { freshTrack.artworkUrl },
                            durationMs = if (effectiveTrack.durationMs > 0L) effectiveTrack.durationMs else freshTrack.durationMs,
                            artistId = effectiveTrack.artistId.ifBlank { freshTrack.artistId }
                        )
                        _uiState.update { state ->
                            val patch: (Track) -> Track = { if (it.id == track.id) effectiveTrack else it }
                            state.copy(
                                currentTrack = state.currentTrack?.let(patch),
                                queue = state.queue.map(patch),
                                allKnownTracks = state.allKnownTracks + (track.id to effectiveTrack)
                            )
                        }
                        streamResult = soundCloud.resolveStreamUrl(
                            transcodingUrl = effectiveTrack.transcodingUrl,
                            oauthToken = currentOAuthToken,
                            rawCookies = currentRawCookies
                        )
                    }
                }

                if (_uiState.value.currentTrack?.id != track.id) return@launch

                streamResult.onSuccess { url ->
                    if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                        _uiState.update {
                            it.copy(
                                isBuffering = false,
                                isPlaying = false,
                                playbackError = currentStrings().playbackInvalidStreamUrl
                            )
                        }
                        return@onSuccess
                    }

                    val mediaItem = MediaItem.Builder()
                        .setMediaId(effectiveTrack.id)
                        .setUri(url)
                        .setMediaMetadata(buildTrackMediaMetadata(effectiveTrack))
                        .build()

                    val mc = awaitMediaController()
                    if (_uiState.value.currentTrack?.id != track.id) return@onSuccess
                    if (mc == null) {
                        _uiState.update {
                            it.copy(
                                isBuffering = false,
                                isPlaying = false,
                                playbackError = currentStrings().playbackPlayerNotReady
                            )
                        }
                        return@onSuccess
                    }

                    runCatching {
                        startMediaItemWithTransition(mc, mediaItem, useCrossfade, fadeDurationMs)
                        startedPlayer = true
                    }.onFailure { err ->
                        runCatching { mc.volume = 1f }
                        android.util.Log.e("AmplyViewModel", "Failed to start MediaItem for ${track.id}", err)
                        val s = currentStrings()
                        _uiState.update {
                            it.copy(
                                isBuffering = false,
                                isPlaying = false,
                                playbackError = s.playbackTrackStartFailed(err.message ?: s.playbackPlayerError)
                            )
                        }
                    }
                }.onFailure { err ->
                    val lateCached = trackCache.getCachedFile(track.id)
                    if (lateCached != null && _uiState.value.currentTrack?.id == track.id) {
                        val mc = awaitMediaController()
                        if (mc != null && _uiState.value.currentTrack?.id == track.id) {
                            val cachedItem = MediaItem.Builder()
                                .setMediaId(track.id)
                                .setUri(Uri.fromFile(lateCached))
                                .setMediaMetadata(buildTrackMediaMetadata(effectiveTrack))
                                .build()
                            if (runCatching { startMediaItemWithTransition(mc, cachedItem, useCrossfade, fadeDurationMs) }.isSuccess) {
                                startedPlayer = true
                                return@onFailure
                            }
                        }
                    }
                    val isTransientNetwork = SoundCloudClient.isDnsOrOfflineError(err) || SoundCloudClient.isTimeoutError(err)
                    if (isAutoOrAdvance && isTransientNetwork && _uiState.value.currentTrack?.id == track.id) {
                        if (tryScheduleStreamRecovery(
                                mediaId = track.id,
                                positionMs = 0L,
                                errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                                httpStatus = null,
                                message = err.message
                            )
                        ) {
                            startedPlayer = true
                            return@onFailure
                        }
                        pendingAutoResumeOnNetwork = true
                        pendingAutoResumePositionMs = 0L
                    }
                    android.util.Log.w("AmplyViewModel", "Stream resolve failed for ${track.id}: ${err.message}")
                    val s = currentStrings()
                    val friendly = formatUserError(err, fallback = s.playbackNetworkError)
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            playbackError = if (SoundCloudClient.isDnsOrOfflineError(err)) {
                                friendly
                            } else {
                                s.playbackStreamLoadFailed(friendly)
                            }
                        )
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Exception) {
                android.util.Log.e("AmplyViewModel", "Unexpected error in playTrack for ${track.id}", err)
                val s = currentStrings()
                val friendly = formatUserError(err, fallback = s.playbackTryAgain)
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        playbackError = if (SoundCloudClient.isDnsOrOfflineError(err)) {
                            friendly
                        } else {
                            s.playbackSwitchFailed(friendly)
                        }
                    )
                }
            } finally {
                if (!startedPlayer && recoveringTrackId == null && _uiState.value.currentTrack?.id == track.id) {
                    AmplyPlaybackBridge.updateTransitioning(false)
                }
            }
        }
    }

    /**
     * Handles clicking a track row inside any list:
     * - first tap on an inactive track starts playback;
     * - repeated tap on the already active track opens the fullscreen player.
     */
    fun onTrackItemClicked(track: Track, newQueue: List<Track>? = null) {
        if (track.id.isBlank()) return
        val current = _uiState.value.currentTrack
        if (current != null && current.id == track.id) {
            setPlayerExpanded(true)
        } else {
            playTrack(track, newQueue)
        }
    }

    fun onTrackItemClickedInCollection(collectionId: String, track: Track, tracks: List<Track>) {
        if (track.id.isBlank()) return
        val current = _uiState.value.currentTrack
        if (current != null && current.id == track.id && _uiState.value.activeCollectionId == collectionId) {
            setPlayerExpanded(true)
        } else {
            playTrackInternal(
                track = track,
                newQueue = tracks,
                isAutoTransition = false,
                collectionId = collectionId
            )
        }
    }

    fun toggleCollectionPlayback(collectionId: String, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val state = _uiState.value
        val isThisCollectionActive =
            state.activeCollectionId == collectionId &&
                state.currentTrack?.let { cur -> tracks.any { it.id == cur.id } } == true
        if (isThisCollectionActive) {
            togglePlayPause()
        } else {
            playTrackInternal(
                track = tracks.first(),
                newQueue = tracks,
                isAutoTransition = false,
                collectionId = collectionId
            )
        }
    }

    fun toggleCollectionShuffle(collectionId: String, tracks: List<Track>) {
        val unique = tracks.distinctBy { it.id }
        if (unique.isEmpty()) return
        val state = _uiState.value
        val isThisCollectionActive = state.activeCollectionId == collectionId &&
            state.currentTrack?.let { cur -> unique.any { it.id == cur.id } } == true
        if (state.isShuffleEnabled && isThisCollectionActive) {
            toggleShuffle()
            return
        }
        if (state.isShuffleEnabled && state.activeCollectionId == collectionId) {
            _uiState.update { it.copy(isShuffleEnabled = false) }
            unshuffledQueueTail = null
            syncMediaSessionShuffleMode(false)
            persistState()
            return
        }
        val currentId = state.currentTrack?.id
        if (isThisCollectionActive && currentId != null && state.queue.any { it.id == currentId }) {
            toggleShuffle()
            return
        }
        playShuffledCollection(collectionId, unique)
    }

    fun playShuffledCollection(collectionId: String, tracks: List<Track>) {
        val unique = tracks.distinctBy { it.id }
        if (unique.isEmpty()) return
        val shuffled = unique.shuffled()
        val first = shuffled.first()
        _uiState.update { it.copy(isShuffleEnabled = true) }
        syncMediaSessionShuffleMode(true)
        playTrackInternal(
            track = first,
            newQueue = shuffled,
            isAutoTransition = false,
            collectionId = collectionId,
            keepShuffle = true
        )
        unshuffledQueueTail = unique.filterNot { it.id == first.id }
    }

    fun onTrackItemClickedKeepingQueue(track: Track) {
        if (track.id.isBlank()) return
        val current = _uiState.value.currentTrack
        if (current != null && current.id == track.id) {
            setPlayerExpanded(true)
        } else {
            playTrackKeepingQueue(track)
        }
    }

    fun playTrackKeepingQueue(track: Track) {
        val currentQueue = _uiState.value.queue
        val preservedQueue = if (currentQueue.any { it.id == track.id }) {
            currentQueue
        } else {
            currentQueue + track
        }
        playTrack(track, preservedQueue)
    }

    private fun startMediaItemWithTransition(
        mc: MediaController,
        mediaItem: MediaItem,
        useCrossfade: Boolean,
        fadeDurationMs: Long,
        startPositionMs: Long = 0L
    ) {
        val isActivelyPlaying = runCatching {
            mc.isPlaying && mc.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
        }.getOrDefault(false)
        // Crossfade overlap applies strictly to automatic end-of-track transitions.
        if (useCrossfade && fadeDurationMs >= 300L && isActivelyPlaying) {
            val effectiveMs = computeEffectiveCrossfadeMs(fadeDurationMs, mc.duration.takeIf { it > 0L } ?: 0L)
            if (effectiveMs >= 300L && AmplyPlaybackBridge.crossfadeTo(mediaItem, effectiveMs)) {
                return
            }
        }
        // Instant zero-overlap swap (manual switches, gapless, first track, recovery, or fallback).
        AmplyPlaybackBridge.cancelCrossfade()
        if (startPositionMs <= 0L && AmplyPlaybackBridge.playPreloadedIfReady(mediaItem)) {
            syncMediaSessionLikeState()
            ensurePlaybackServiceStarted(getApplication())
            return
        }
        runCatching { mc.volume = 1f }
        mc.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
        mc.prepare()
        mc.play()
        syncMediaSessionLikeState()
        ensurePlaybackServiceStarted(getApplication())
    }

    /**
     * Toggles shuffle strictly over the **remaining tail** of the queue (including any prefetched
     * auto-mix tracks). NEVER skips, seeks, prepares, or replaces the currently playing MediaItem,
     * and NEVER resets the auto-mix queue tag.
     */
    fun toggleShuffle() {
        _uiState.update { state ->
            val nextEnabled = !state.isShuffleEnabled
            val queue = state.queue.distinctBy { it.id }
            val current = state.currentTrack
            if (current == null || queue.size <= 1) {
                return@update state.copy(isShuffleEnabled = nextEnabled)
            }
            val currentIdx = queue.indexOfFirst { it.id == current.id }
            if (currentIdx < 0 || currentIdx >= queue.lastIndex) {
                return@update state.copy(isShuffleEnabled = nextEnabled)
            }
            val prefix = queue.subList(0, currentIdx + 1)
            val tail = queue.subList(currentIdx + 1, queue.size)
            val updatedTail = if (nextEnabled) {
                unshuffledQueueTail = tail.toList()
                tail.shuffled()
            } else {
                val saved = unshuffledQueueTail
                unshuffledQueueTail = null
                if (saved != null) {
                    val tailById = tail.associateBy { it.id }
                    val restored = saved.mapNotNull { tailById[it.id] }
                    val newlyAdded = tail.filter { t -> restored.none { it.id == t.id } }
                    restored + newlyAdded
                } else {
                    tail
                }
            }
            state.copy(
                isShuffleEnabled = nextEnabled,
                queue = prefix + updatedTail
            )
        }
        syncMediaSessionShuffleMode(_uiState.value.isShuffleEnabled)
        persistState()
    }

    fun loadAndPlayAutoMix(seed: Track, playImmediately: Boolean = true) {
        if (autoMixJob?.isActive == true) {
            if (autoMixSeedTrackId == seed.id) {
                // Promote in-flight prefetch to immediate playback when user hits Next or track ends.
                if (playImmediately) {
                    autoMixPlayWhenReady = true
                }
                return
            } else if (playImmediately) {
                autoMixJob?.cancel()
            } else {
                return
            }
        }
        if (autoMixFailedStreak >= 2 && !playImmediately) return

        autoMixSeedTrackId = seed.id
        autoMixPlayWhenReady = playImmediately
        autoMixJob = viewModelScope.launch {
            try {
                // Debounce background prefetch so rapid skips never spam related-tracks requests.
                if (!autoMixPlayWhenReady) {
                    delay(900L)
                    if (_uiState.value.currentTrack?.id != seed.id) return@launch
                }
                _uiState.update { it.copy(isLoadingAutoMix = true, autoMixStatus = null) }
                // Build genre & artist affinity scores from play history with penalties for fast skips.
                val historySnapshot = _uiState.value.playHistory.filterNot { it.isHidden }
                val genreScores = mutableMapOf<String, Int>()
                val artistPenalties = mutableMapOf<String, Int>()
                historySnapshot.forEach { ev ->
                    val g = ev.genre.trim().lowercase()
                    val a = ev.artist.trim().lowercase()
                    val isFastSkip = ev.skipped || ev.playedMs < 10_000L
                    if (g.isNotEmpty() && g != "soundcloud") {
                        genreScores[g] = (genreScores[g] ?: 0) + if (isFastSkip) -3 else if (ev.playedMs >= 20_000L) 2 else 1
                    }
                    if (a.isNotEmpty() && isFastSkip) {
                        artistPenalties[a] = (artistPenalties[a] ?: 0) - 2
                    }
                }
                val seedGenreLower = seed.genre.trim().lowercase()
                    .takeIf { it.isNotEmpty() && it != "soundcloud" }

                val res = withTimeoutOrNull(8_000L) {
                    soundCloudClient.fetchRelatedTracks(
                        seedTrack = seed,
                        limit = 20,
                        oauthToken = currentOAuthToken,
                        rawCookies = currentRawCookies
                    )
                } ?: Result.failure(IllegalStateException("Таймаут подбора микса"))

                val candidates = res.getOrDefault(emptyList()).toMutableList()
                val stateNow = _uiState.value

                // Step 3 (safe local fallback ONLY when artist profile + /related returned nothing):
                // use local favorites / already-loaded entities filtered by genre — NEVER /search!
                if (candidates.isEmpty()) {
                    val localPool = (stateNow.favoriteTracks + stateNow.allKnownTracks.values)
                        .distinctBy { it.id }
                        .filter {
                            it.id != seed.id &&
                                it.transcodingUrl.isNotBlank() &&
                                !unavailableTrackStore.isUnavailable(it.id)
                        }
                    val matchingGenreLocal = if (seedGenreLower != null) {
                        localPool.filter { it.genre.trim().lowercase() == seedGenreLower }
                    } else {
                        emptyList()
                    }
                    candidates.addAll(matchingGenreLocal.ifEmpty { localPool })
                }

                val existingIds = stateNow.queue.map { it.id }.toSet()
                val playedSet = sessionPlayedTrackIds.toSet()
                val skippedSet = sessionSkippedTrackIds.toSet()
                val skippedArtists = sessionSkippedArtistIds.toSet()

                val availableCandidates = candidates
                    .filterNot { unavailableTrackStore.isUnavailable(it.id) }
                    .filter { it.id != seed.id && it.id !in existingIds && it.id !in skippedSet }

                // Deduplicate same-title/artist reuploads or duplicate remixes in the mix pool.
                val seenTitleArtistKeys = mutableSetOf<String>()
                fun dedupKey(t: Track): String {
                    val normTitle = t.title.trim().lowercase()
                        .replace(Regex("""\([^)]*\)|\[[^]]*]"""), "")
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                    val normArtist = t.artist.trim().lowercase()
                    return "$normArtist|$normTitle"
                }

                val filteredUnplayed = availableCandidates
                    .filter { it.id !in playedSet }
                    .filter { seenTitleArtistKeys.add(dedupKey(it)) }
                val rawFresh = filteredUnplayed.ifEmpty {
                    seenTitleArtistKeys.clear()
                    availableCandidates.filter { seenTitleArtistKeys.add(dedupKey(it)) }
                }

                // Rank by same artist first, then genre match + playHistory genre profile + skip penalties (never by title).
                val fresh = rawFresh.sortedByDescending { candidate ->
                    val g = candidate.genre.trim().lowercase()
                    val a = candidate.artist.trim().lowercase()
                    var score = 0
                    val isSameArtist = (candidate.artistId.isNotBlank() && candidate.artistId == seed.artistId) ||
                        candidate.artist.equals(seed.artist, ignoreCase = true)
                    if (isSameArtist) score += 12
                    if (seedGenreLower != null && g == seedGenreLower) score += 6
                    score += (genreScores[g] ?: 0)
                    score += (artistPenalties[a] ?: 0)
                    if (!isSameArtist && candidate.artistId.isNotBlank() && candidate.artistId in skippedArtists) {
                        score -= 6
                    }
                    score
                }

                if (fresh.isEmpty()) {
                    autoMixFailedStreak += 1
                    _uiState.update { it.copy(isLoadingAutoMix = false, autoMixStatus = null) }
                    return@launch
                }

                autoMixFailedStreak = 0
                val existingQueue = stateNow.queue
                val freshForQueue = if (stateNow.isShuffleEnabled) {
                    unshuffledQueueTail = (unshuffledQueueTail.orEmpty() + fresh).distinctBy { it.id }
                    fresh.shuffled()
                } else {
                    fresh
                }
                val updatedQueue = (existingQueue + freshForQueue).distinctBy { it.id }
                val shouldPlayNow = autoMixPlayWhenReady && _uiState.value.currentTrack?.id == seed.id
                _uiState.update { state ->
                    val merged = state.allKnownTracks.toMutableMap()
                    fresh.forEach { merged[it.id] = it }
                    state.copy(
                        queue = updatedQueue,
                        allKnownTracks = merged,
                        isLoadingAutoMix = false,
                        activeMixQueueTag = "auto_mix:${seed.id}",
                        autoMixStatus = null
                    )
                }
                persistState()
                if (shouldPlayNow) {
                    val nextTrack = fresh.firstOrNull()
                    if (nextTrack != null) {
                        playTrack(nextTrack, updatedQueue)
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Exception) {
                autoMixFailedStreak += 1
                android.util.Log.w("AmplyViewModel", "Auto-mix failed: ${err.message}")
                _uiState.update { it.copy(isLoadingAutoMix = false, autoMixStatus = null) }
            } finally {
                if (autoMixSeedTrackId == seed.id) {
                    autoMixSeedTrackId = null
                    autoMixPlayWhenReady = false
                }
            }
        }
    }

    fun playNext() {
        cancelPendingTrackDelay()
        val state = _uiState.value
        val current = state.currentTrack ?: return
        // Record fast skips into session anti-duplicate / penalty sets.
        if (_positionMs.value in 1L..14_999L) {
            sessionSkippedTrackIds.add(current.id)
            if (current.artistId.isNotBlank()) sessionSkippedArtistIds.add(current.artistId)
        }
        val queue = state.queue
        if (queue.isEmpty()) {
            loadAndPlayAutoMix(current, playImmediately = true)
            return
        }
        val idx = queue.indexOfFirst { it.id == current.id }
        val next = when {
            idx in 0 until queue.lastIndex -> queue.getOrNull(idx + 1)
            idx == -1 -> queue.firstOrNull { it.id != current.id }
            else -> null
        }
        if (next != null) {
            playTrackInternal(next, queue, isAutoTransition = false, preserveCollection = true)
        } else {
            loadAndPlayAutoMix(current, playImmediately = true)
        }
    }

    fun playPrevious() {
        cancelPendingTrackDelay()
        val state = _uiState.value
        if (_positionMs.value > 4000L) {
            seekTo(0f)
            return
        }
        val current = state.currentTrack ?: return
        val queue = state.queue
        val idx = queue.indexOfFirst { it.id == current.id }
        val prev = if (idx > 0 && idx <= queue.lastIndex) queue.getOrNull(idx - 1) else null
        if (prev != null) {
            playTrackInternal(prev, queue, isAutoTransition = false, preserveCollection = true)
        } else {
            seekTo(0f)
        }
    }

    fun togglePlayPause() {
        cancelPendingTrackDelay()
        val mc = mediaController
        val current = _uiState.value.currentTrack ?: return
        val usable = isControllerUsable(mc)
        val hasItem = usable && runCatching { mc?.currentMediaItem != null }.getOrDefault(false)
        if (mc != null && hasItem) {
            val targetPlaying = !_uiState.value.isPlaying
            optimisticIsPlaying = targetPlaying
            optimisticPlayToggleAtMs = android.os.SystemClock.elapsedRealtime()
            _uiState.update { state ->
                state.copy(
                    isPlaying = targetPlaying,
                    isBuffering = if (!targetPlaying) false else state.isBuffering
                )
            }
            runCatching {
                if (!targetPlaying) {
                    pendingAutoResumeOnNetwork = false
                    pendingAutoResumePositionMs = 0L
                    AmplyPlaybackBridge.cancelCrossfade()
                    AmplyPlaybackBridge.updateTransitioning(false)
                    mc.volume = 1f
                    mc.pause()
                } else {
                    mc.volume = 1f
                    if (mc.playbackState == Player.STATE_ENDED) {
                        mc.seekTo(0L)
                    }
                    mc.play()
                    ensurePlaybackServiceStarted(getApplication())
                }
            }.onFailure { err ->
                optimisticIsPlaying = null
                android.util.Log.e("AmplyViewModel", "togglePlayPause failed", err)
                playTrackInternal(current, isAutoTransition = false, preserveCollection = true)
            }
        } else {
            playTrackInternal(current, isAutoTransition = false, preserveCollection = true)
        }
    }

    fun seekTo(fraction: Float) {
        cancelPendingTrackDelay()
        val dur = _uiState.value.durationMs
        if (dur <= 0L || !fraction.isFinite()) return
        val target = (dur * fraction.coerceIn(0f, 1f)).toLong().coerceIn(0L, dur)
        lastSeekTargetMs = target
        lastSeekAtMs = android.os.SystemClock.elapsedRealtime()
        runCatching {
            mediaController?.seekTo(target)
        }.onFailure { err ->
            android.util.Log.w("AmplyViewModel", "seekTo failed", err)
        }
        _positionMs.value = target
        _uiState.update { it.copy(positionMs = target) }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatModeOption.OFF -> RepeatModeOption.ONCE
            RepeatModeOption.ONCE -> RepeatModeOption.INFINITE
            RepeatModeOption.INFINITE -> RepeatModeOption.OFF
        }
        _uiState.update { state ->
            state.copy(repeatMode = next, playCountForCurrent = 0)
        }
        if (next != RepeatModeOption.OFF) {
            cancelPendingTrackDelay()
            crossfadeAutoTriggeredForId = null
            if (next == RepeatModeOption.INFINITE) {
                prefetchJob?.cancel()
                prefetchingTrackId = null
                AmplyPlaybackBridge.cancelCrossfade()
            }
        }
        syncMediaSessionRepeatMode(next)
        persistState()
    }

    fun setPlayerExpanded(expanded: Boolean) = _uiState.update { it.copy(isPlayerExpanded = expanded) }

    /**
     * Beta read-only cloud mode: likes and library edits stay strictly local on device
     * and are never pushed back to SoundCloud servers.
     */
    fun toggleFavorite(track: Track) {
        toggleFavoriteLocalOnly(track)
    }

    /**
     * Local-only favorite toggle used by the system media notification / shade button.
     * Updates favorites immediately without firing cloud write requests or triggering DataDome captcha.
     */
    fun toggleFavoriteLocalOnly(track: Track) {
        if (track.id.isBlank()) return
        var desiredLiked = true
        _uiState.update { state ->
            val merged = state.allKnownTracks + (track.id to track)
            desiredLiked = track.id !in state.favoriteTrackIds
            val updatedFavs = if (desiredLiked) {
                linkedSetOf(track.id).apply { addAll(state.favoriteTrackIds) }
            } else {
                state.favoriteTrackIds - track.id
            }
            val updatedLikedAt = if (desiredLiked) {
                state.favoriteLikedAt + (track.id to nextMonotonicTimestamp(state.favoriteLikedAt))
            } else {
                state.favoriteLikedAt - track.id
            }
            val updatedSources = if (desiredLiked) {
                val existingSrc = state.favoriteSources[track.id]
                val nextSrc = if (existingSrc == FavoriteSource.ONLINE || existingSrc == FavoriteSource.BOTH) {
                    FavoriteSource.BOTH
                } else {
                    FavoriteSource.LOCAL
                }
                state.favoriteSources + (track.id to nextSrc)
            } else {
                state.favoriteSources - track.id
            }
            state.copy(
                favoriteTrackIds = updatedFavs,
                favoriteLikedAt = updatedLikedAt,
                favoriteSources = updatedSources,
                allKnownTracks = merged
            )
        }
        AmplyPlaybackBridge.updateLiked(desiredLiked)
        persistState()
    }

    fun setOnlineLikesSyncEnabled(enabled: Boolean) {
        _uiState.update { it.copy(onlineLikesSyncEnabled = enabled) }
        persistState()
    }

    private fun flushPendingLikeOps(): List<String> {
        // Beta read-only cloud mode: likes stay local on device; never push likes/unlikes to SoundCloud.
        return emptyList()
    }

    fun createAlbum(title: String, description: String, isAlbum: Boolean = false) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val prefix = if (isAlbum) "local_album_" else "local_pl_"
        val newAlbum = UserAlbum(
            id = "$prefix${UUID.randomUUID()}",
            title = clean,
            description = description.trim(),
            isAlbum = isAlbum
        )
        _uiState.update { it.copy(albums = listOf(newAlbum) + it.albums) }
        persistState()
    }

    fun addTrackToAlbum(albumId: String, track: Track) {
        val snap = _uiState.value
        if (albumId in snap.deletedAlbumIds) return
        val target = snap.albums.firstOrNull { it.id == albumId } ?: return
        if (track.id in target.trackIds) return
        _uiState.update { state ->
            if (albumId in state.deletedAlbumIds) return@update state
            val mergedKnown = state.allKnownTracks + (track.id to track)
            val updatedAlbums = state.albums.map { album ->
                if (album.id == albumId) {
                    val ts = nextMonotonicTimestamp(album.trackAddedAt)
                    album.copy(
                        trackIds = (listOf(track.id) + album.trackIds).distinct(),
                        trackAddedAt = album.trackAddedAt + (track.id to ts)
                    )
                } else {
                    album
                }
            }
            state.copy(allKnownTracks = mergedKnown, albums = updatedAlbums)
        }
        persistState()
    }

    fun removeTrackFromAlbum(albumId: String, track: Track) {
        val snap = _uiState.value
        if (albumId in snap.deletedAlbumIds) return
        val target = snap.albums.firstOrNull { it.id == albumId } ?: return
        if (track.id !in target.trackIds) return
        _uiState.update { state ->
            state.copy(
                albums = state.albums.map { album ->
                    if (album.id == albumId) {
                        album.copy(
                            trackIds = album.trackIds.filterNot { it == track.id },
                            trackAddedAt = album.trackAddedAt - track.id
                        )
                    } else {
                        album
                    }
                }
            )
        }
        persistState()
    }

    fun renameAlbum(albumId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        val snap = _uiState.value
        if (albumId in snap.deletedAlbumIds) return
        val target = snap.albums.firstOrNull { it.id == albumId } ?: return
        if (target.title == clean) return
        _uiState.update { state ->
            state.copy(
                albums = state.albums.map { album ->
                    if (album.id == albumId) album.copy(title = clean) else album
                }
            )
        }
        persistState(sync = true)
    }

    fun deleteAlbum(albumId: String) {
        val snap = _uiState.value
        val targetUserAlbum = snap.albums.firstOrNull { it.id == albumId }
        val targetScAlbum = if (targetUserAlbum == null && albumId.startsWith("sc_album_")) {
            val rawId = albumId.removePrefix("sc_album_")
            snap.syncedAlbums.firstOrNull { it.id == rawId }
        } else {
            null
        }
        if (targetUserAlbum == null && targetScAlbum == null) return
        val scPid = targetUserAlbum?.soundCloudPlaylistId?.trim()?.takeIf { it.isNotEmpty() }
            ?: targetScAlbum?.id?.trim()?.takeIf { it.isNotEmpty() }

        hydratedPlaylistIds.remove(albumId)
        if (scPid != null) {
            hydratedPlaylistIds.remove(scPid)
            hydratedPlaylistIds.remove("sc_$scPid")
            hydratedPlaylistIds.remove("sc_album_$scPid")
        }

        _uiState.update { state ->
            val nextDeletedAlbumIds = buildSet {
                addAll(state.deletedAlbumIds)
                add(albumId)
                if (scPid != null) {
                    add("sc_$scPid")
                    add("sc_album_$scPid")
                }
            }
            val nextDeletedScIds = if (scPid != null) {
                state.deletedSoundCloudPlaylistIds + scPid
            } else {
                state.deletedSoundCloudPlaylistIds
            }
            val remainingAlbums = state.albums.filterNot {
                it.id in nextDeletedAlbumIds || (scPid != null && it.soundCloudPlaylistId == scPid)
            }
            val remainingSyncedAlbums = state.syncedAlbums.filterNot {
                (scPid != null && it.id == scPid) || "sc_album_${it.id}" in nextDeletedAlbumIds
            }
            val remainingPendingOps = state.pendingPlaylistOps.filterNot {
                it.localAlbumId == albumId ||
                    it.localAlbumId in nextDeletedAlbumIds ||
                    (scPid != null && it.soundCloudPlaylistId == scPid)
            }
            val remainingSyncedTitles = remainingAlbums
                .filter { !it.soundCloudPlaylistId.isNullOrBlank() }
                .map { it.title }
                .distinct()

            // Preserve active queue and currentTrack so deletion never interrupts or crashes playback.
            state.copy(
                albums = remainingAlbums,
                syncedAlbums = remainingSyncedAlbums,
                pendingPlaylistOps = remainingPendingOps,
                syncedPlaylistTitles = remainingSyncedTitles,
                deletedAlbumIds = nextDeletedAlbumIds,
                deletedSoundCloudPlaylistIds = nextDeletedScIds,
                activeCollectionId = if (state.activeCollectionId == albumId || state.activeCollectionId in nextDeletedAlbumIds) null else state.activeCollectionId
            )
        }
        persistState(sync = true)
    }

    private val hydratedPlaylistIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun hydrateAlbumTracksIfMissing(albumId: String) {
        val stateSnap = _uiState.value
        val userAlbum = stateSnap.albums.firstOrNull { it.id == albumId }
        val scAlbum = if (userAlbum == null && albumId.startsWith("sc_album_")) {
            val rawId = albumId.removePrefix("sc_album_")
            stateSnap.syncedAlbums.firstOrNull { it.id == rawId }
        } else {
            null
        }
        val scPid = userAlbum?.soundCloudPlaylistId?.takeIf { it.isNotBlank() } ?: scAlbum?.id ?: return
        if (albumId in stateSnap.deletedAlbumIds || scPid in stateSnap.deletedSoundCloudPlaylistIds) return
        val existingTrackIds = userAlbum?.trackIds ?: scAlbum?.trackIds.orEmpty()
        val missingCover = (userAlbum != null && userAlbum.artworkUrl.isBlank()) ||
            (scAlbum != null && scAlbum.artworkUrl.isBlank())
        val hasMissing = existingTrackIds.any { it !in stateSnap.allKnownTracks } || existingTrackIds.isEmpty() || missingCover
        if (!hasMissing || !hydratedPlaylistIds.add(scPid)) return
        viewModelScope.launch(Dispatchers.IO) {
            val res = soundCloudClient.fetchPlaylistDetails(
                playlistId = scPid,
                oauthToken = currentOAuthToken,
                rawCookies = currentRawCookies
            )
            res.onSuccess { details ->
                val newIds = details.orderedTrackIds.ifEmpty { details.tracks.map { it.id } }
                _uiState.update { state ->
                    if (albumId in state.deletedAlbumIds || scPid in state.deletedSoundCloudPlaylistIds) {
                        return@update state
                    }
                    val mergedKnown = state.allKnownTracks.toMutableMap()
                    details.tracks.forEach { mergedKnown[it.id] = it }
                    val updatedAlbums = if (userAlbum != null) {
                        state.albums.map { a ->
                            if (a.id == albumId) {
                                val mergedIds = (newIds + a.trackIds).distinct()
                                val nextAddedAt = a.trackAddedAt.toMutableMap()
                                newIds.forEachIndexed { idx, tid ->
                                    if (tid !in nextAddedAt) {
                                        nextAddedAt[tid] = (newIds.size - idx).toLong().coerceAtLeast(1L)
                                    }
                                }
                                a.copy(
                                    trackIds = mergedIds,
                                    artworkUrl = details.artworkUrl.ifBlank { a.artworkUrl },
                                    trackAddedAt = nextAddedAt
                                )
                            } else {
                                a
                            }
                        }
                    } else {
                        state.albums
                    }
                    val updatedSyncedAlbums = if (scAlbum != null) {
                        state.syncedAlbums.map { sa ->
                            if (sa.id == scAlbum.id) {
                                val mergedIds = (newIds + sa.trackIds).distinct()
                                val nextAddedAt = sa.trackAddedAt.toMutableMap()
                                newIds.forEachIndexed { idx, tid ->
                                    if (tid !in nextAddedAt) {
                                        nextAddedAt[tid] = (newIds.size - idx).toLong().coerceAtLeast(1L)
                                    }
                                }
                                sa.copy(
                                    trackIds = mergedIds,
                                    trackCount = sa.trackCount.coerceAtLeast(details.totalTrackCount).coerceAtLeast(mergedIds.size),
                                    artworkUrl = details.artworkUrl.ifBlank { sa.artworkUrl },
                                    trackAddedAt = nextAddedAt
                                )
                            } else {
                                sa
                            }
                        }
                    } else {
                        state.syncedAlbums
                    }
                    state.copy(
                        allKnownTracks = mergedKnown,
                        albums = updatedAlbums,
                        syncedAlbums = updatedSyncedAlbums
                    )
                }
                persistState()
            }.onFailure { err ->
                hydratedPlaylistIds.remove(scPid)
                android.util.Log.w("AmplyViewModel", "Failed to hydrate playlist/album $scPid: ${err.message}")
            }
        }
    }

    fun toggleFollowArtist(artistName: String, artistId: String = "") {
        val cleanName = artistName.trim()
        if (cleanName.isEmpty()) return
        val lower = cleanName.lowercase()
        val stateSnap = _uiState.value
        val resolvedId = artistId.trim()
            .ifBlank { stateSnap.artistIdByName[lower].orEmpty() }
            .ifBlank {
                stateSnap.allKnownTracks.values
                    .firstOrNull { it.artist.trim().equals(cleanName, ignoreCase = true) && it.artistId.isNotBlank() }
                    ?.artistId.orEmpty()
            }
        val currentlyFollowing =
            (resolvedId.isNotEmpty() && resolvedId in _followedArtistIds.value) ||
                stateSnap.followingArtists.any { it.trim().equals(cleanName, ignoreCase = true) }
        val desiredFollow = !currentlyFollowing

        // 1. Optimistic local update immediately across subscriptions, artist profile, and pending queue.
        _uiState.update { state ->
            val nextFollowings = if (desiredFollow) {
                if (state.followingArtists.any { it.trim().equals(cleanName, ignoreCase = true) }) {
                    state.followingArtists
                } else {
                    listOf(cleanName) + state.followingArtists
                }
            } else {
                state.followingArtists.filterNot { it.trim().equals(cleanName, ignoreCase = true) }
            }
            val nextUnfollowed = if (desiredFollow) {
                state.unfollowedArtists - lower
            } else {
                state.unfollowedArtists + lower
            }
            val nextPending = if (isCloudAccount(state) && resolvedId.toLongOrNull()?.let { it > 0L } == true) {
                state.pendingFollowOps + (resolvedId to desiredFollow)
            } else {
                state.pendingFollowOps
            }
            val nextIdMap = if (resolvedId.isNotEmpty()) {
                state.artistIdByName + (lower to resolvedId)
            } else {
                state.artistIdByName
            }
            state.copy(
                followingArtists = nextFollowings,
                unfollowedArtists = nextUnfollowed,
                pendingFollowOps = nextPending,
                artistIdByName = nextIdMap
            )
        }
        if (resolvedId.isNotEmpty()) {
            _followedArtistIds.value = if (desiredFollow) {
                _followedArtistIds.value + resolvedId
            } else {
                _followedArtistIds.value - resolvedId
            }
        }
        _activeArtistProfile.update { prof ->
            if (prof != null && (
                    (resolvedId.isNotEmpty() && prof.id == resolvedId) ||
                        prof.name.trim().equals(cleanName, ignoreCase = true) ||
                        prof.username.trim().equals(cleanName, ignoreCase = true)
                    )
            ) {
                prof.copy(isFollowing = desiredFollow)
            } else {
                prof
            }
        }
        persistState()
    }

    fun createAlbumAndAddTrack(title: String, description: String, track: Track, isAlbum: Boolean = false) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val prefix = if (isAlbum) "local_album_" else "local_pl_"
        val localId = "$prefix${UUID.randomUUID()}"
        val newAlbum = UserAlbum(
            id = localId,
            title = clean,
            description = description.trim(),
            trackIds = listOf(track.id),
            isAlbum = isAlbum,
            trackAddedAt = mapOf(track.id to System.currentTimeMillis())
        )
        _uiState.update { state ->
            state.copy(
                allKnownTracks = state.allKnownTracks + (track.id to track),
                albums = listOf(newAlbum) + state.albums
            )
        }
        persistState(sync = true)
    }

    private suspend fun flushAllOutbox(token: String) {
        val likeErrors = if (_uiState.value.onlineLikesSyncEnabled) {
            flushPendingLikeOps()
        } else {
            emptyList()
        }
        val issues = likeErrors.distinct().toMutableList()
        val remainingLikes = _uiState.value.pendingLikeOps.size
        if (remainingLikes > 0 && likeErrors.isEmpty() && _uiState.value.onlineLikesSyncEnabled) {
            issues.add("Лайки не отправлены: $remainingLikes")
        }
        _uiState.update {
            it.copy(
                pendingFollowOps = emptyMap(),
                pendingPlaylistOps = emptyList(),
                outboxStatus = issues.takeIf { list -> list.isNotEmpty() }?.joinToString("\n")
            )
        }
    }

    fun retryOutboxNow() {
        writeBridge.resetReadOnlyState(clearSpamCooldown = true)
        _uiState.update { it.copy(isReadOnlyBlocked = false, readOnlyReason = null) }
        val token = ensureActiveTokenOrRestore()
        if (token.isNullOrBlank()) {
            markSessionExpired("Сессия SoundCloud истекла — перезайдите в браузере, чтобы синхронизировать облачные данные")
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _uiState.update { it.copy(isSyncingLibrary = true, outboxStatus = "Повторная отправка…") }
            flushAllOutbox(token)
            val remaining = _uiState.value.pendingOutboxCount
            _uiState.update {
                it.copy(
                    isSyncingLibrary = false,
                    outboxStatus = if (remaining == 0) {
                        currentStrings().toastOutboxSynced
                    } else {
                        currentStrings().toastOutboxRemaining(remaining)
                    }
                )
            }
        }
    }

    fun clearStuckOutbox() {
        _uiState.update {
            it.copy(
                pendingLikeOps = emptyMap(),
                pendingFollowOps = emptyMap(),
                pendingPlaylistOps = emptyList(),
                outboxStatus = null
            )
        }
        persistState()
    }

    fun downloadTrack(track: Track) {
        if (_uiState.value.isDownloadingTrack) {
            return
        }
        if (track.transcodingUrl.isBlank() && !track.permalinkUrl.startsWith("http")) {
            _uiState.update {
                it.copy(
                    downloadErrorTrackId = track.id,
                    downloadErrorMessage = currentStrings().toastNoDownloadStream
                )
            }
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    allKnownTracks = it.allKnownTracks + (track.id to track),
                    isDownloadingTrack = true,
                    downloadingTrackId = track.id,
                    downloadErrorTrackId = null,
                    downloadErrorMessage = null
                )
            }
            try {
                var effective = track
                if (effective.transcodingUrl.isBlank() && effective.permalinkUrl.startsWith("http")) {
                    val resolved = soundCloudClient.resolveByUrl(effective.permalinkUrl).getOrNull()?.firstOrNull()
                    if (resolved != null && resolved.transcodingUrl.isNotBlank()) {
                        effective = effective.copy(transcodingUrl = resolved.transcodingUrl)
                    }
                }
                val res = soundCloudClient.downloadTrackToDownloads(
                    context = getApplication(),
                    track = effective,
                    oauthToken = currentOAuthToken,
                    rawCookies = currentRawCookies
                )
                res.onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            allKnownTracks = state.allKnownTracks + (effective.id to effective),
                            downloadedTrackIds = (listOf(effective.id) + state.downloadedTrackIds.filterNot { it == effective.id }),
                            downloadErrorTrackId = null,
                            downloadErrorMessage = null
                        )
                    }
                    persistState()
                }
                    .onFailure { err ->
                        val msg = when (err) {
                            is SecurityException -> currentStrings().toastDownloadNoPermission
                            else -> formatUserError(
                                err,
                                fallback = currentStrings().toastDownloadFailed(currentStrings().toastDownloadErrorFallback)
                            )
                        }
                        _uiState.update {
                            it.copy(
                                downloadErrorTrackId = track.id,
                                downloadErrorMessage = msg
                            )
                        }
                    }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Exception) {
                android.util.Log.e("AmplyViewModel", "downloadTrack failed", err)
                val s = currentStrings()
                _uiState.update {
                    it.copy(
                        downloadErrorTrackId = track.id,
                        downloadErrorMessage = formatUserError(
                            err,
                            fallback = s.toastDownloadFailed(s.toastDownloadErrorFallback)
                        )
                    )
                }
            } finally {
                _uiState.update {
                    it.copy(
                        isDownloadingTrack = false,
                        downloadingTrackId = null
                    )
                }
            }
        }
    }

    fun dismissBatchDownloadStatus() {
        _uiState.update { it.copy(batchDownloadStatus = null) }
    }

    fun cancelBatchDownload() {
        batchDownloadJob?.cancel()
        batchDownloadJob = null
        _uiState.update {
            it.copy(
                isBatchDownloading = false,
                isDownloadingTrack = false,
                downloadingTrackId = null,
                batchDownloadStatus = currentStrings().batchDownloadCancelled
            )
        }
    }

    fun downloadAllTracks(tracks: List<Track>) {
        if (_uiState.value.isBatchDownloading) return
        val uniqueTracks = tracks.distinctBy { it.id }.filter { it.id.isNotBlank() }
        if (uniqueTracks.isEmpty()) return
        val alreadyDownloaded = _uiState.value.downloadedTrackIds.toSet()
        val pending = uniqueTracks.filterNot { it.id in alreadyDownloaded }
        val initialDone = uniqueTracks.size - pending.size
        if (pending.isEmpty()) {
            _uiState.update {
                it.copy(batchDownloadStatus = currentStrings().batchDownloadAllAlready)
            }
            return
        }
        batchDownloadJob?.cancel()
        val launchedJob = viewModelScope.launch(
            context = Dispatchers.IO,
            start = kotlinx.coroutines.CoroutineStart.LAZY
        ) {
            val thisJob = coroutineContext[kotlinx.coroutines.Job]
            var completed = initialDone
            var failed = 0
            val total = uniqueTracks.size
            _uiState.update { state ->
                val merged = state.allKnownTracks.toMutableMap()
                pending.forEach { merged[it.id] = it }
                state.copy(
                    allKnownTracks = merged,
                    isBatchDownloading = true,
                    isDownloadingTrack = true,
                    downloadingTrackId = pending.first().id,
                    batchDownloadCompleted = completed,
                    batchDownloadTotal = total,
                    batchDownloadFailed = 0,
                    batchDownloadStatus = null,
                    downloadErrorTrackId = null,
                    downloadErrorMessage = null
                )
            }
            var cancelled = false
            try {
                for (track in pending) {
                    ensureActive()
                    _uiState.update {
                        it.copy(
                            downloadingTrackId = track.id,
                            batchDownloadCompleted = completed,
                            batchDownloadFailed = failed
                        )
                    }
                    if (track.transcodingUrl.isBlank() && !track.permalinkUrl.startsWith("http")) {
                        failed++
                        continue
                    }
                    var effective = track
                    if (effective.transcodingUrl.isBlank() && effective.permalinkUrl.startsWith("http")) {
                        val resolved = soundCloudClient.resolveByUrl(effective.permalinkUrl).getOrNull()?.firstOrNull()
                        if (resolved != null && resolved.transcodingUrl.isNotBlank()) {
                            effective = effective.copy(transcodingUrl = resolved.transcodingUrl)
                        }
                    }
                    ensureActive()
                    val res = soundCloudClient.downloadTrackToDownloads(
                        context = getApplication(),
                        track = effective,
                        oauthToken = currentOAuthToken,
                        rawCookies = currentRawCookies
                    )
                    res.onSuccess {
                        completed++
                        _uiState.update { state ->
                            state.copy(
                                allKnownTracks = state.allKnownTracks + (effective.id to effective),
                                downloadedTrackIds = listOf(effective.id) + state.downloadedTrackIds.filterNot { it == effective.id },
                                batchDownloadCompleted = completed,
                                downloadErrorTrackId = null,
                                downloadErrorMessage = null
                            )
                        }
                        persistState()
                    }.onFailure { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        failed++
                        val msg = when (err) {
                            is SecurityException -> currentStrings().toastDownloadNoPermission
                            else -> formatUserError(
                                err,
                                fallback = currentStrings().toastDownloadFailed(currentStrings().toastDownloadErrorFallback)
                            )
                        }
                        _uiState.update {
                            it.copy(
                                batchDownloadFailed = failed,
                                downloadErrorTrackId = track.id,
                                downloadErrorMessage = msg
                            )
                        }
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                cancelled = true
                throw ce
            } finally {
                if (batchDownloadJob === thisJob) {
                    val s = currentStrings()
                    _uiState.update {
                        it.copy(
                            isBatchDownloading = false,
                            isDownloadingTrack = false,
                            downloadingTrackId = null,
                            batchDownloadCompleted = completed,
                            batchDownloadTotal = total,
                            batchDownloadFailed = failed,
                            batchDownloadStatus = if (cancelled) {
                                s.batchDownloadCancelled
                            } else {
                                s.batchDownloadFinished(completed, total, failed)
                            }
                        )
                    }
                    batchDownloadJob = null
                }
            }
        }
        batchDownloadJob = launchedJob
        launchedJob.start()
    }

    fun importFromUrl(url: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, transferStatus = null) }
            val res = soundCloud.resolveByUrl(url)
            res.onSuccess { tracks ->
                if (tracks.isEmpty()) {
                    _uiState.update { it.copy(isImporting = false, transferStatus = currentStrings().transferNotFound) }
                    return@onSuccess
                }
                val s = currentStrings()
                _uiState.update { state ->
                    val merged = state.allKnownTracks.toMutableMap()
                    tracks.forEach { merged[it.id] = it }
                    val newIds = tracks.map { it.id }
                    val baseTs = nextMonotonicTimestamp(state.favoriteLikedAt)
                    val addedMap = buildMap<String, Long> {
                        newIds.forEachIndexed { idx, tid ->
                            put(tid, baseTs + (newIds.size - idx))
                        }
                    }
                    val importedAlbum = UserAlbum(
                        id = UUID.randomUUID().toString(),
                        title = s.importScTitle(tracks.size),
                        description = url.trim(),
                        trackIds = newIds,
                        trackAddedAt = addedMap
                    )
                    state.copy(
                        isImporting = false,
                        allKnownTracks = merged,
                        favoriteTrackIds = linkedSetOf<String>().apply {
                            addAll(newIds)
                            addAll(state.favoriteTrackIds)
                        },
                        favoriteLikedAt = state.favoriteLikedAt + addedMap,
                        albums = listOf(importedAlbum) + state.albums,
                        transferStatus = s.transferImportedCount(tracks.size)
                    )
                }
                persistState()
            }.onFailure { err ->
                _uiState.update { it.copy(isImporting = false, transferStatus = currentStrings().transferImportFailed(err.message.orEmpty())) }
            }
        }
    }

    fun importFromJson(jsonText: String) {
        runCatching {
            val root = JSONObject(jsonText.trim())
            val arr = root.optJSONArray("tracks") ?: JSONArray()
            val imported = mutableListOf<Track>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").ifBlank { UUID.randomUUID().toString() }
                imported.add(
                    Track(
                        id = id,
                        title = o.optString("title", "Без названия"),
                        artist = o.optString("artist", "—"),
                        durationMs = o.optLong("durationMs", 0L),
                        genre = o.optString("genre", "SoundCloud"),
                        transcodingUrl = o.optString("transcodingUrl", ""),
                        artworkUrl = o.optString("artworkUrl", ""),
                        permalinkUrl = o.optString("permalinkUrl", ""),
                        isFromNetwork = o.optString("transcodingUrl", "").isNotBlank()
                    )
                )
            }
            _uiState.update { state ->
                val merged = state.allKnownTracks.toMutableMap()
                imported.forEach { merged[it.id] = it }
                val importedIds = imported.map { it.id }
                val baseTs = nextMonotonicTimestamp(state.favoriteLikedAt)
                val addedMap = buildMap<String, Long> {
                    importedIds.forEachIndexed { idx, tid ->
                        put(tid, baseTs + (importedIds.size - idx))
                    }
                }
                state.copy(
                    allKnownTracks = merged,
                    favoriteTrackIds = linkedSetOf<String>().apply {
                        addAll(importedIds)
                        addAll(state.favoriteTrackIds)
                    },
                    favoriteLikedAt = state.favoriteLikedAt + addedMap,
                    transferStatus = currentStrings().transferRestoredJson(imported.size)
                )
            }
            persistState()
        }.onFailure {
            _uiState.update { it.copy(transferStatus = currentStrings().transferInvalidJson) }
        }
    }

    fun buildExportPayload(format: String): String {
        val state = _uiState.value
        val tracks = state.favoriteTracks.ifEmpty { state.recentlyPlayed }
        return when (format) {
            "M3U" -> buildString {
                appendLine("#EXTM3U")
                tracks.forEach { t ->
                    appendLine("#EXTINF:${t.durationMs / 1000},${t.artist} - ${t.title}")
                    appendLine(t.permalinkUrl.ifBlank { "soundcloud://track/${t.id}" })
                }
            }
            "JSON" -> {
                val arr = JSONArray()
                tracks.forEach { t ->
                    arr.put(
                        JSONObject()
                            .put("id", t.id)
                            .put("title", t.title)
                            .put("artist", t.artist)
                            .put("durationMs", t.durationMs)
                            .put("genre", t.genre)
                            .put("transcodingUrl", t.transcodingUrl)
                            .put("artworkUrl", t.artworkUrl)
                            .put("permalinkUrl", t.permalinkUrl)
                    )
                }
                JSONObject().put("app", "Amply").put("tracks", arr).toString(2)
            }
            else -> buildString {
                val s = currentStrings()
                append("${s.playlistSharePrefix}: Amply (${s.formatTrackCount(tracks.size)})")
                if (tracks.isNotEmpty()) {
                    append("\n\n")
                    tracks.forEachIndexed { i, t ->
                        val artist = t.artist.trim()
                        val title = t.title.trim()
                        val trackLabel = when {
                            artist.isNotEmpty() && title.isNotEmpty() -> "$artist — $title"
                            title.isNotEmpty() -> title
                            else -> artist
                        }
                        append("${i + 1}. $trackLabel")
                        val url = t.permalinkUrl.trim().takeIf { it.startsWith("http") }
                        if (url != null) {
                            append("\n   ")
                            append(url)
                        }
                        if (i < tracks.lastIndex) append("\n")
                    }
                }
            }
        }
    }

    fun buildStatsShareText(): String {
        val s = _uiState.value
        val mins = s.totalListeningMs / 60_000L
        val topArtist = s.artistPlayCounts.entries.maxByOrNull { it.value }?.key ?: "—"
        val topGenre = s.genreCounts.entries.maxByOrNull { it.value }?.key ?: "—"
        return currentStrings().statsShareSummary(mins, s.sessionTracksPlayed, topArtist, topGenre)
    }

    fun signInAccount(username: String, password: String) {
        val cleanUser = username.trim()
        if (cleanUser.isEmpty() || password.isBlank()) {
            _uiState.update { it.copy(authError = "Введи имя пользователя и пароль") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSigningIn = true, authError = null) }
            val result = soundCloud.verifyCredentials(cleanUser, password)
            result.onSuccess { displayName ->
                _uiState.update {
                    it.copy(
                        isSigningIn = false,
                        authError = null,
                        account = AccountState(
                            isLoggedIn = true,
                            username = displayName,
                            provider = "soundcloud",
                            avatarLetter = displayName.first().uppercase()
                        ),
                        activeOverlay = OverlayRoute.NONE
                    )
                }
                persistState()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSigningIn = false,
                        authError = err.message ?: "Неверное имя пользователя или пароль"
                    )
                }
            }
        }
    }

    private var currentOAuthToken: String? = null
    private var currentUserId: Long = 0L

    fun exchangeAuthCodeAndBindSession(
        code: String,
        redirectUri: String = AmplyAuthHelper.REDIRECT_URI
    ) {
        if (code.isBlank()) {
            onBrowserAuthCancelled()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSigningIn = true, authError = null) }
            val clientId = runCatching { soundCloudClient.clientIdProvider.get() }.getOrDefault("")
            if (clientId.isBlank()) {
                _uiState.update {
                    it.copy(
                        isSigningIn = false,
                        authError = "Не удалось получить client_id SoundCloud для обмена кода."
                    )
                }
                return@launch
            }
            val exchangeRes = AmplyAuthHelper.exchangeCodeForToken(
                code = code,
                clientId = clientId,
                redirectUri = redirectUri
            )
            exchangeRes.onSuccess { result ->
                AmplyAuthHelper.persistTokenToCookieManager(result.accessToken)
                sessionStore.save(
                    oauthToken = result.accessToken,
                    rawCookies = "oauth_token=${result.accessToken}",
                    userId = currentUserId,
                    refreshToken = result.refreshToken
                )
                verifyAndBindSoundCloudSession("oauth_token=${result.accessToken}")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSigningIn = false,
                        authError = err.message ?: "Не удалось завершить обмен кода авторизации SoundCloud."
                    )
                }
            }
        }
    }

    fun verifyAndBindSoundCloudSession(rawCookies: String?) {
        val token = soundCloudClient.extractOAuthTokenFromCookies(rawCookies)
        if (token.isNullOrBlank()) {
            _uiState.update { state ->
                state.copy(
                    isSigningIn = false,
                    authError = "Сессия SoundCloud не обнаружена. Войдите в аккаунт в окне браузера и нажмите «Повторить».",
                    sessionStatus = if (state.account.isLoggedIn) SessionStatus.EXPIRED else SessionStatus.GUEST,
                    sessionMessage = if (state.account.isLoggedIn) {
                        "Сессия SoundCloud истекла — перезайдите в браузере, чтобы изменения сохранялись на сервере"
                    } else {
                        null
                    }
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSigningIn = true, authError = null) }
            var meResult = soundCloudClient.fetchMeProfile(token, rawCookies)
            if (meResult.isFailure && !isAuthFailure(meResult.exceptionOrNull())) {
                delay(700L)
                meResult = soundCloudClient.fetchMeProfile(token, rawCookies)
            }
            meResult.onSuccess { profile ->
                val username = profile.displayName
                lastSessionCheckMs = System.currentTimeMillis()
                currentOAuthToken = token
                currentUserId = profile.id
                currentRawCookies = rawCookies
                sessionStore.save(token, rawCookies, profile.id)
                val letter = username.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
                _uiState.update { state ->
                    val sameUser = state.account.userId.isBlank() || state.account.userId == profile.id.toString()
                    state.copy(
                        account = state.account.copy(
                            isLoggedIn = true,
                            username = username,
                            provider = "soundcloud_oauth",
                            avatarLetter = letter,
                            userId = profile.id.takeIf { id -> id > 0L }?.toString() ?: state.account.userId,
                            avatarUrl = profile.avatarUrl.ifBlank { if (sameUser) state.account.avatarUrl else "" },
                            bio = profile.bio.ifBlank { if (sameUser) state.account.bio else "" },
                            handle = profile.username.trimStart('@').ifBlank { if (sameUser) state.account.handle else "" },
                            permalinkUrl = profile.permalinkUrl.ifBlank { if (sameUser) state.account.permalinkUrl else "" },
                            followersCount = if (profile.followersCount >= 0) profile.followersCount else if (sameUser) state.account.followersCount else -1,
                            trackCount = if (profile.trackCount >= 0) profile.trackCount else if (sameUser) state.account.trackCount else -1
                        ),
                        sessionStatus = SessionStatus.ACTIVE,
                        sessionMessage = null,
                        isSigningIn = false,
                        authError = null,
                        syncStatus = "Вход выполнен, запускаем синхронизацию…"
                    )
                }
                persistState()
                writeBridge.reloadForLoginChange(rawCookies, token)
                syncSoundCloudLibrary()
            }.onFailure { err ->
                currentOAuthToken = null
                currentRawCookies = null
                sessionStore.clear()
                _uiState.update {
                    it.copy(
                        isSigningIn = false,
                        sessionStatus = if (it.account.isLoggedIn) SessionStatus.EXPIRED else SessionStatus.GUEST,
                        sessionMessage = if (it.account.isLoggedIn) {
                            "Сессия SoundCloud истекла — перезайдите в браузере, чтобы изменения сохранялись на сервере"
                        } else {
                            null
                        },
                        authError = err.message ?: "Не удалось подтвердить сессию SoundCloud (401/пустой ответ)."
                    )
                }
            }
        }
    }

    private fun isOwnProfile(
        profile: dev.amply.player.model.AmplyArtistProfile,
        account: AccountState
    ): Boolean {
        if (!account.isLoggedIn) return false
        if (account.userId.isNotBlank() && profile.id == account.userId) return true
        val accHandle = account.handle.trimStart('@').lowercase()
        val profHandle = profile.username.trimStart('@').lowercase()
        return accHandle.isNotEmpty() && profHandle == accHandle
    }

    private var currentRawCookies: String? = null

    private data class SyncFetchBundle(
        val likes: Result<List<Track>>?,
        val playlists: Result<List<SoundCloudClient.SyncedPlaylistSummary>>,
        val albums: Result<List<SoundCloudAlbumSummary>>,
        val uploads: Result<List<Track>>,
        val followings: Result<List<SoundCloudClient.ArtistSummary>>
    )

    fun syncSoundCloudLibrary() {
        val token = ensureActiveTokenOrRestore()
        if (token.isNullOrBlank()) {
            markSessionExpired("Сессия SoundCloud истекла — перезайдите в браузере, чтобы изменения сохранялись на сервере")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingLibrary = true, syncStatus = currentStrings().syncInProgress) }
            val syncLikesOnline = _uiState.value.onlineLikesSyncEnabled
            flushAllOutbox(token)
            if (currentOAuthToken.isNullOrBlank()) {
                _uiState.update { it.copy(isSyncingLibrary = false) }
                return@launch
            }

            val meResult = soundCloudClient.fetchMeProfile(token, currentRawCookies)
            val resolvedUid = meResult.getOrNull()?.id?.takeIf { it > 0L } ?: currentUserId
            if (resolvedUid > 0L) currentUserId = resolvedUid
            val (likesResult, playlistsResult, albumsResult, uploadsResult, followingsResult) = coroutineScope {
                val likesDef = if (syncLikesOnline) {
                    async(Dispatchers.IO) {
                        soundCloudClient.fetchMyLikes(token, rawCookies = currentRawCookies, userId = resolvedUid)
                    }
                } else {
                    null
                }
                val playlistsDef = async(Dispatchers.IO) {
                    soundCloudClient.fetchMyPlaylistsDetailed(token, rawCookies = currentRawCookies, userId = resolvedUid)
                }
                val albumsDef = async(Dispatchers.IO) {
                    soundCloudClient.fetchMyAlbums(token, rawCookies = currentRawCookies, userId = resolvedUid)
                }
                val uploadsDef = async(Dispatchers.IO) {
                    soundCloudClient.fetchMyUploads(token, rawCookies = currentRawCookies, userId = resolvedUid)
                }
                val followingsDef = async(Dispatchers.IO) {
                    soundCloudClient.fetchMyFollowingsDetailed(token, rawCookies = currentRawCookies, userId = resolvedUid)
                }
                SyncFetchBundle(
                    likes = likesDef?.await(),
                    playlists = playlistsDef.await(),
                    albums = albumsDef.await(),
                    uploads = uploadsDef.await(),
                    followings = followingsDef.await()
                )
            }
            if (playlistsResult.isSuccess) {
                hydratedPlaylistIds.clear()
            }

            val authErr = listOfNotNull(
                meResult.exceptionOrNull(),
                likesResult?.exceptionOrNull(),
                playlistsResult.exceptionOrNull(),
                albumsResult.exceptionOrNull(),
                uploadsResult.exceptionOrNull(),
                followingsResult.exceptionOrNull()
            ).firstOrNull(::isAuthFailure)
            if (authErr != null) {
                markSessionExpired("Сессия SoundCloud истекла (${authErr.message ?: "401/403"}) — перезайдите в браузере, чтобы изменения сохранялись на сервере")
                _uiState.update { it.copy(isSyncingLibrary = false) }
                return@launch
            }
            if (meResult.isSuccess) {
                lastSessionCheckMs = System.currentTimeMillis()
            }

            val s = currentStrings()
            val statusParts = mutableListOf<String>()
            if (likesResult != null) {
                likesResult.fold(
                    onSuccess = { statusParts.add("${s.syncLikes}: ${it.size}") },
                    onFailure = { statusParts.add("${s.syncLikes}: ${it.message ?: s.syncErrorWord}") }
                )
            } else {
                statusParts.add("${s.syncLikes}: ${s.syncLocalOnly}")
            }
            playlistsResult.fold(
                onSuccess = { statusParts.add("${s.syncPlaylists}: ${it.size}") },
                onFailure = { statusParts.add("${s.syncPlaylists}: ${it.message ?: s.syncErrorWord}") }
            )
            albumsResult.fold(
                onSuccess = { statusParts.add("${s.syncAlbums}: ${it.size}") },
                onFailure = { statusParts.add("${s.syncAlbums}: ${it.message ?: s.syncErrorWord}") }
            )
            uploadsResult.fold(
                onSuccess = { statusParts.add("${s.syncUploads}: ${it.size}") },
                onFailure = { statusParts.add("${s.syncUploads}: ${it.message ?: s.syncErrorWord}") }
            )
            followingsResult.fold(
                onSuccess = { statusParts.add("${s.syncFollowing}: ${it.size}") },
                onFailure = { statusParts.add("${s.syncFollowing}: ${it.message ?: s.syncErrorWord}") }
            )

            _uiState.update { state ->
                val likes = likesResult?.getOrNull()
                val mergedKnown = state.allKnownTracks.toMutableMap()
                val pending = state.pendingLikeOps
                val mergedFavIds = if (likes != null) {
                    likes.forEach { mergedKnown[it.id] = it }
                    val remoteIds = likes.map { it.id }.toSet()
                    val combined = (remoteIds + state.favoriteTrackIds).toMutableSet()
                    // Preserve un-synced local like/unlike decisions over stale server response.
                    pending.forEach { (tid, desiredLiked) ->
                        if (desiredLiked) combined.add(tid) else combined.remove(tid)
                    }
                    combined
                } else {
                    state.favoriteTrackIds
                }
                val mergedFavLikedAt = if (likes != null) {
                    val nextLikedAt = state.favoriteLikedAt.toMutableMap()
                    likes.forEachIndexed { idx, track ->
                        if (track.id in mergedFavIds && track.id !in nextLikedAt) {
                            nextLikedAt[track.id] = (likes.size - idx).toLong().coerceAtLeast(1L)
                        }
                    }
                    nextLikedAt.keys.retainAll(mergedFavIds)
                    nextLikedAt
                } else {
                    state.favoriteLikedAt
                }
                val syncedPlaylists = playlistsResult.getOrNull()
                val mergedAlbums = if (syncedPlaylists != null) {
                    val activeLocal = state.albums.filterNot {
                        it.id in state.deletedAlbumIds ||
                            (it.soundCloudPlaylistId != null && it.soundCloudPlaylistId in state.deletedSoundCloudPlaylistIds)
                    }
                    val existingByScId = activeLocal
                        .mapNotNull { a -> a.soundCloudPlaylistId?.let { it to a } }
                        .toMap()
                    val updatedLocal = activeLocal.map { local ->
                        val scId = local.soundCloudPlaylistId ?: return@map local
                        val remote = syncedPlaylists.firstOrNull { it.id == scId } ?: return@map local
                        val nextAddedAt = local.trackAddedAt.toMutableMap()
                        remote.trackIds.forEachIndexed { idx, tid ->
                            if (tid !in nextAddedAt) {
                                nextAddedAt[tid] = (remote.trackIds.size - idx).toLong().coerceAtLeast(1L)
                            }
                        }
                        local.copy(
                            title = remote.title.ifBlank { local.title },
                            description = remote.description.ifBlank { local.description },
                            trackIds = (remote.trackIds + local.trackIds).distinct(),
                            artworkUrl = remote.artworkUrl.ifBlank { local.artworkUrl },
                            trackAddedAt = nextAddedAt
                        )
                    }
                    val newRemote = syncedPlaylists
                        .filter { it.id !in existingByScId }
                        .filterNot { it.id in state.deletedSoundCloudPlaylistIds || "sc_${it.id}" in state.deletedAlbumIds }
                        .map { remote ->
                            val remoteAddedAt = buildMap<String, Long> {
                                remote.trackIds.forEachIndexed { idx, tid ->
                                    put(tid, (remote.trackIds.size - idx).toLong().coerceAtLeast(1L))
                                }
                            }
                            UserAlbum(
                                id = "sc_${remote.id}",
                                title = remote.title,
                                description = remote.description,
                                trackIds = remote.trackIds,
                                soundCloudPlaylistId = remote.id,
                                artworkUrl = remote.artworkUrl,
                                trackAddedAt = remoteAddedAt
                            )
                        }
                    updatedLocal + newRemote
                } else {
                    state.albums.filterNot {
                        it.id in state.deletedAlbumIds ||
                            (it.soundCloudPlaylistId != null && it.soundCloudPlaylistId in state.deletedSoundCloudPlaylistIds)
                    }
                }
                val playlists = if (syncedPlaylists != null) {
                    mergedAlbums.filter { !it.soundCloudPlaylistId.isNullOrBlank() }.map { it.title }.distinct()
                } else {
                    state.syncedPlaylistTitles
                }
                val followingsDetailed = followingsResult.getOrNull()
                val nextAvatarsById = state.artistAvatarsById.toMutableMap()
                val nextIdByName = state.artistIdByName.toMutableMap()
                val nextArts = state.artistArtworks.toMutableMap()
                val nextFollowers = state.artistFollowers.toMutableMap()
                val pendingFollow = state.pendingFollowOps
                val syncedFollowedIds = _followedArtistIds.value.toMutableSet()
                val followings = if (followingsDetailed != null) {
                    val names = linkedSetOf<String>()
                    followingsDetailed.forEach { summary ->
                        val name = summary.name?.trim().orEmpty()
                        val id = summary.id?.trim().orEmpty()
                        if (id.isNotEmpty()) syncedFollowedIds.add(id)
                        val pendingOverride = if (id.isNotEmpty()) pendingFollow[id] else null
                        if (pendingOverride == false) {
                            if (id.isNotEmpty()) syncedFollowedIds.remove(id)
                        } else if (name.isNotEmpty() && name.lowercase() !in state.unfollowedArtists) {
                            names.add(name)
                        }
                    }
                    state.followingArtists.forEach { local ->
                        val aid = state.artistIdByName[local.trim().lowercase()]
                        if (aid != null && pendingFollow[aid] == true) names.add(local)
                    }
                    _followedArtistIds.value = syncedFollowedIds
                    names.toList()
                } else {
                    state.followingArtists
                }
                followingsDetailed?.forEach { summary ->
                    val name = summary.name?.trim().orEmpty()
                    val id = summary.id?.trim().orEmpty()
                    val avatar = summary.avatarUrl?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", true) }
                    val followers = summary.followersCount?.takeIf { it > 0 }
                    if (id.isNotEmpty() && name.isNotEmpty()) {
                        nextIdByName[name.lowercase()] = id
                    }
                    if (avatar != null) {
                        if (id.isNotEmpty()) nextAvatarsById[id] = avatar
                        if (name.isNotEmpty()) nextArts[name] = avatar
                    }
                    if (followers != null && name.isNotEmpty()) {
                        nextFollowers[name] = followers
                    }
                }
                likes?.forEach { t ->
                    val tid = t.artistId.trim()
                    if (tid.isNotEmpty() && t.artist.isNotBlank()) {
                        nextIdByName.putIfAbsent(t.artist.trim().lowercase(), tid)
                    }
                }
                val meProfile = meResult.getOrNull()
                val nextAccount = if (meProfile != null) {
                    val letter = meProfile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
                    state.account.copy(
                        isLoggedIn = true,
                        username = meProfile.displayName,
                        avatarLetter = letter,
                        userId = meProfile.id.takeIf { it > 0L }?.toString() ?: state.account.userId,
                        avatarUrl = meProfile.avatarUrl.ifBlank { state.account.avatarUrl },
                        bio = meProfile.bio,
                        handle = meProfile.username.trimStart('@').ifBlank { state.account.handle },
                        permalinkUrl = meProfile.permalinkUrl.ifBlank { state.account.permalinkUrl },
                        followersCount = if (meProfile.followersCount >= 0) meProfile.followersCount else state.account.followersCount,
                        trackCount = if (meProfile.trackCount >= 0) meProfile.trackCount else state.account.trackCount
                    )
                } else {
                    state.account
                }
                val uploads = uploadsResult.getOrNull()
                uploads?.forEach { mergedKnown[it.id] = it }
                val nextUploadedIds = uploads?.map { it.id }?.distinct() ?: state.uploadedTrackIds
                val nextSyncedAlbums = (albumsResult.getOrNull() ?: state.syncedAlbums)
                    .filterNot { it.id in state.deletedSoundCloudPlaylistIds || "sc_album_${it.id}" in state.deletedAlbumIds }
                    .map { sa ->
                        val existing = state.syncedAlbums.firstOrNull { it.id == sa.id }
                        val nextAddedAt = (existing?.trackAddedAt ?: sa.trackAddedAt).toMutableMap()
                        sa.trackIds.forEachIndexed { idx, tid ->
                            if (tid !in nextAddedAt) {
                                nextAddedAt[tid] = (sa.trackIds.size - idx).toLong().coerceAtLeast(1L)
                            }
                        }
                        sa.copy(trackAddedAt = nextAddedAt)
                    }
                state.copy(
                    account = nextAccount,
                    allKnownTracks = mergedKnown,
                    favoriteTrackIds = mergedFavIds,
                    favoriteLikedAt = mergedFavLikedAt,
                    albums = mergedAlbums,
                    syncedAlbums = nextSyncedAlbums,
                    uploadedTrackIds = nextUploadedIds,
                    syncedPlaylistTitles = playlists,
                    followingArtists = followings,
                    artistAvatarsById = nextAvatarsById,
                    artistIdByName = nextIdByName,
                    artistArtworks = nextArts,
                    artistFollowers = nextFollowers,
                    sessionStatus = if (meProfile != null) SessionStatus.ACTIVE else state.sessionStatus,
                    sessionMessage = if (meProfile != null) null else state.sessionMessage,
                    isSyncingLibrary = false,
                    syncStatus = statusParts.joinToString(" • ")
                )
            }
            persistState()
        }
    }

    /**
     * Clears the persisted and in-memory SoundCloud OAuth session before opening a fresh browser
     * login flow, while preserving local profile overrides and pending offline outbox operations.
     * Returns the previous token so WebView can reject stale cookie replays.
     */
    fun beginBrowserRelogin(): String? {
        val previousToken = currentOAuthToken ?: sessionStore.load()?.oauthToken
        currentOAuthToken = null
        currentUserId = 0L
        currentRawCookies = null
        sessionStore.clear()
        _uiState.update { state ->
            state.copy(
                sessionStatus = if (state.account.isLoggedIn) SessionStatus.EXPIRED else SessionStatus.GUEST,
                sessionMessage = if (state.account.isLoggedIn) {
                    "Сессия сброшена — завершите вход в браузере, чтобы возобновить синхронизацию с SoundCloud. Локальный профиль сохранён."
                } else {
                    null
                },
                isSigningIn = false,
                authError = null,
                syncStatus = "Старая сессия очищена. Войдите в аккаунт."
            )
        }
        return previousToken?.takeIf { it.isNotBlank() && !it.equals("deleted", ignoreCase = true) }
    }

    fun onBrowserAuthCancelled() {
        if (!currentOAuthToken.isNullOrBlank()) return
        _uiState.update { state ->
            state.copy(
                isSigningIn = false,
                sessionStatus = if (state.account.isLoggedIn) SessionStatus.EXPIRED else SessionStatus.GUEST,
                sessionMessage = null,
                authError = null,
                syncStatus = null
            )
        }
    }

    fun switchSoundCloudAccount(clearCookiesCallback: () -> Unit) {
        currentOAuthToken = null
        currentUserId = 0L
        currentRawCookies = null
        lastSessionCheckMs = 0L
        sessionStore.clear()
        writeBridge.resetReadOnlyState(clearSpamCooldown = true)
        AmplyAuthHelper.clearSoundCloudWebSession(getApplication()) {
            writeBridge.clearStaleWebSessionIfGuest()
            clearCookiesCallback()
        }
        _uiState.update {
            it.copy(
                account = AccountState(),
                sessionStatus = SessionStatus.GUEST,
                sessionMessage = null,
                isSigningIn = false,
                isSyncingLibrary = false,
                isReadOnlyBlocked = false,
                readOnlyReason = null,
                outboxStatus = null,
                authError = null,
                syncStatus = null
            )
        }
        persistState(sync = true)
    }

    fun signOutAccount() {
        currentOAuthToken = null
        currentUserId = 0L
        currentRawCookies = null
        lastSessionCheckMs = 0L
        sessionStore.clear()
        writeBridge.resetReadOnlyState(clearSpamCooldown = true)
        AmplyAuthHelper.clearSoundCloudWebSession(getApplication()) {
            writeBridge.clearStaleWebSessionIfGuest()
        }
        _uiState.value.account.localAvatarPath.takeIf { it.isNotBlank() }?.let {
            runCatching { java.io.File(it).delete() }
        }
        _uiState.update {
            it.copy(
                account = AccountState(),
                syncedAlbums = emptyList(),
                syncedPlaylistTitles = emptyList(),
                deletedSoundCloudPlaylistIds = emptySet(),
                deletedAlbumIds = it.deletedAlbumIds.filterNot { id -> id.startsWith("sc_") }.toSet(),
                uploadedTrackIds = emptyList(),
                sessionStatus = SessionStatus.GUEST,
                sessionMessage = null,
                outboxStatus = null,
                syncStatus = null,
                authError = null,
                isSigningIn = false,
                isSyncingLibrary = false,
                isLoadingSession = false,
                isReadOnlyBlocked = false,
                readOnlyReason = null,
                pendingLikeOps = emptyMap(),
                pendingFollowOps = emptyMap(),
                pendingPlaylistOps = emptyList(),
                activeOverlay = OverlayRoute.ACCOUNT
            )
        }
        persistState(sync = true)
    }

    fun toggleDynamicColor(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                dynamicColorEnabled = enabled,
                themeMode = if (state.themeMode == AmplyThemeMode.OLED) AmplyThemeMode.DARK else state.themeMode
            )
        }
        persistState()
    }
    fun setLanguageMode(mode: AmplyLanguageMode) {
        _uiState.update { it.copy(languageMode = mode) }
        syncMediaSessionLikeState()
        persistState(sync = true)
    }
    fun dismissLinkPrompt() { _uiState.update { it.copy(linkPromptDismissed = true) }; persistState() }
    fun setAccentPreset(index: Int) {
        // Atomic update: selecting any fixed preset (including Monochrome) disables dynamicColor in one shot.
        _uiState.update { state ->
            state.copy(
                dynamicColorEnabled = false,
                accentPresetIndex = index,
                themeMode = if (state.themeMode == AmplyThemeMode.OLED) AmplyThemeMode.DARK else state.themeMode
            )
        }
        persistState()
    }

    private val _activeArtistProfile = MutableStateFlow<dev.amply.player.model.AmplyArtistProfile?>(null)
    val activeArtistProfile: StateFlow<dev.amply.player.model.AmplyArtistProfile?> = _activeArtistProfile.asStateFlow()

    private val artworkAttemptedIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val artistAvatarAttempted = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val artworkSemaphore = kotlinx.coroutines.sync.Semaphore(permits = 3)

    fun refreshMissingArtistAvatars(artists: List<String>) {
        val stateSnap = _uiState.value
        val knownIdByLowerName = buildMap<String, String> {
            stateSnap.artistIdByName.forEach { (k, v) -> if (v.isNotBlank()) put(k.lowercase(), v) }
            stateSnap.allKnownTracks.values.forEach { t ->
                val aid = t.artistId.trim()
                if (aid.isNotEmpty() && t.artist.isNotBlank()) putIfAbsent(t.artist.trim().lowercase(), aid)
            }
        }
        val missing = artists
            .map { it.trim() }
            .filter { name ->
                val artistId = knownIdByLowerName[name.lowercase()].orEmpty()
                val resolvedArt = stateSnap.resolveArtistAvatar(name, artistId)
                val missingArt = dev.amply.player.ui.components.sanitizeImageUrl(resolvedArt) == null
                val missingFollowers = (stateSnap.artistFollowers[name] ?: 0) <= 0
                val cacheKey = if (artistId.isNotEmpty()) "id:$artistId" else "name:${name.lowercase()}"
                name.isNotEmpty() &&
                    (missingArt || missingFollowers) &&
                    artistAvatarAttempted.add(cacheKey)
            }
            .distinct()
        if (missing.isEmpty()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            var updatedAny = false
            for (artist in missing) {
                artworkSemaphore.acquire()
                try {
                    val artistId = knownIdByLowerName[artist.lowercase()].orEmpty()
                    var summary = soundCloudClient.fetchArtistSummary(
                        artistName = artist,
                        artistId = artistId,
                        oauthToken = currentOAuthToken,
                        rawCookies = currentRawCookies
                    )
                    if (summary == null || (summary.avatarUrl.isNullOrBlank() && summary.followersCount == null)) {
                        delay(400L)
                        summary = soundCloudClient.fetchArtistSummary(
                            artistName = artist,
                            artistId = artistId,
                            oauthToken = currentOAuthToken,
                            rawCookies = currentRawCookies
                        )
                    }
                    if (summary != null) {
                        val resolvedId = summary.id?.takeIf { it.isNotBlank() } ?: artistId.takeIf { it.isNotBlank() }
                        val art = summary.avatarUrl?.takeIf { it.isNotBlank() && !it.equals("null", true) }
                        val followers = summary.followersCount?.takeIf { it > 0 }
                        if (resolvedId != null || art != null || followers != null) {
                            updatedAny = true
                            _uiState.update { state ->
                                val nextById = if (resolvedId != null && art != null) {
                                    state.artistAvatarsById + (resolvedId to art)
                                } else {
                                    state.artistAvatarsById
                                }
                                val nextIdMap = if (resolvedId != null) {
                                    state.artistIdByName + (artist.lowercase() to resolvedId)
                                } else {
                                    state.artistIdByName
                                }
                                val nextArts = if (art != null) {
                                    state.artistArtworks + (artist to art)
                                } else {
                                    state.artistArtworks
                                }
                                val nextFollowers = if (followers != null) {
                                    state.artistFollowers + (artist to followers)
                                } else {
                                    state.artistFollowers
                                }
                                state.copy(
                                    artistAvatarsById = nextById,
                                    artistIdByName = nextIdMap,
                                    artistArtworks = nextArts,
                                    artistFollowers = nextFollowers
                                )
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Best-effort metadata lookup; falls back cleanly to initials without showing 0.
                } finally {
                    artworkSemaphore.release()
                }
            }
            if (updatedAny) {
                persistState()
            }
        }
    }

    fun refreshMissingArtworks(tracks: List<Track>) {
        val missing = tracks.filter { t ->
            val raw = t.artworkUrl.trim()
            (raw.isEmpty() || raw.equals("null", ignoreCase = true)) &&
                t.id.isNotBlank() &&
                artworkAttemptedIds.add(t.id)
        }
        if (missing.isEmpty()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            for (track in missing) {
                artworkSemaphore.acquire()
                try {
                    var resolved = soundCloudClient.fetchTrackArtwork(
                        trackId = track.id,
                        permalinkUrl = track.permalinkUrl,
                        oauthToken = currentOAuthToken,
                        rawCookies = currentRawCookies
                    )
                    if (resolved.isNullOrBlank()) {
                        delay(450L)
                        resolved = soundCloudClient.fetchTrackArtwork(
                            trackId = track.id,
                            permalinkUrl = track.permalinkUrl,
                            oauthToken = currentOAuthToken,
                            rawCookies = currentRawCookies
                        )
                    }
                    if (!resolved.isNullOrBlank()) {
                        val art = resolved
                        _uiState.update { state ->
                            val patch: (Track) -> Track = { if (it.id == track.id) it.copy(artworkUrl = art) else it }
                            // Strictly update track.artworkUrl only; never write into artist avatar caches.
                            state.copy(
                                currentTrack = state.currentTrack?.let(patch),
                                queue = state.queue.map(patch),
                                recentlyPlayed = state.recentlyPlayed.map(patch),
                                searchResults = state.searchResults.map(patch),
                                allKnownTracks = state.allKnownTracks[track.id]?.let { existing ->
                                    state.allKnownTracks + (track.id to existing.copy(artworkUrl = art))
                                } ?: state.allKnownTracks
                            )
                        }
                        _activeArtistProfile.update { profile ->
                            profile?.copy(
                                uploads = profile.uploads.map { if (it.id == track.id) it.copy(artworkUrl = art) else it },
                                reposts = profile.reposts.map { if (it.id == track.id) it.copy(artworkUrl = art) else it },
                                likes = profile.likes.map { if (it.id == track.id) it.copy(artworkUrl = art) else it }
                            )
                        }
                    }
                } catch (_: Exception) {
                    // Best-effort background refresh; never crash on transient network failure.
                } finally {
                    artworkSemaphore.release()
                }
            }
        }
    }

    private val _isArtistProfileOpen = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isArtistProfileOpen: kotlinx.coroutines.flow.StateFlow<Boolean> = _isArtistProfileOpen.asStateFlow()

    private val _isLoadingArtistProfile = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isLoadingArtistProfile: kotlinx.coroutines.flow.StateFlow<Boolean> = _isLoadingArtistProfile.asStateFlow()

    private val _loadingMoreArtistTabs = kotlinx.coroutines.flow.MutableStateFlow<Set<dev.amply.player.model.AmplyProfileTab>>(emptySet())
    val loadingMoreArtistTabs: kotlinx.coroutines.flow.StateFlow<Set<dev.amply.player.model.AmplyProfileTab>> = _loadingMoreArtistTabs.asStateFlow()

    private val _artistProfileError = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val artistProfileError: kotlinx.coroutines.flow.StateFlow<String?> = _artistProfileError.asStateFlow()

    private val _followedArtistIds = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val followedArtistIds: kotlinx.coroutines.flow.StateFlow<Set<String>> = _followedArtistIds.asStateFlow()

    private var lastLoadedArtistKey: String? = null
    private var lastRequestedArtistName: String = ""
    private var lastRequestedArtistPermalink: String = ""
    private var lastRequestedArtistFallback: List<Track> = emptyList()

    private data class CachedArtistLikes(
        val items: List<Track>,
        val nextHref: String?,
        val isHidden: Boolean,
        val cachedAtMs: Long = android.os.SystemClock.elapsedRealtime()
    )

    private val artistLikesCacheTtlMs = 5 * 60_000L

    private val artistLikesCache = object : LinkedHashMap<String, CachedArtistLikes>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedArtistLikes>?): Boolean = size > 12
    }

    fun openArtistProfile(
        artistName: String,
        trackPermalinkUrl: String = "",
        fallbackTracks: List<Track> = emptyList()
    ) {
        _uiState.update { it.copy(isPlayerExpanded = false) }
        _isArtistProfileOpen.value = true
        lastRequestedArtistName = artistName
        lastRequestedArtistPermalink = trackPermalinkUrl
        lastRequestedArtistFallback = fallbackTracks
        val key = "${artistName.trim().lowercase()}|${trackPermalinkUrl.trim()}"
        val active = _activeArtistProfile.value
        val hasTabErrors = active != null && (active.uploadsError != null || active.playlistsError != null || active.repostsError != null)
        if (active != null && lastLoadedArtistKey == key && !hasTabErrors) return
        loadSoundCloudArtistProfile(artistName, trackPermalinkUrl, fallbackTracks)
    }

    fun retryArtistProfile() {
        val name = lastRequestedArtistName.ifBlank { _uiState.value.currentTrack?.artist.orEmpty() }
        if (name.isBlank()) return
        val permalink = if (lastRequestedArtistName.isNotBlank()) lastRequestedArtistPermalink else _uiState.value.currentTrack?.permalinkUrl.orEmpty()
        val fallback = if (lastRequestedArtistName.isNotBlank()) lastRequestedArtistFallback else _uiState.value.queue
        loadSoundCloudArtistProfile(name, permalink, fallback)
    }

    fun closeArtistProfile() {
        _isArtistProfileOpen.value = false
    }

    fun loadSoundCloudArtistProfile(
        artistName: String,
        trackPermalinkUrl: String = "",
        fallbackTracks: List<Track> = emptyList()
    ) {
        val key = "${artistName.trim().lowercase()}|${trackPermalinkUrl.trim()}"
        lastLoadedArtistKey = key
        viewModelScope.launch {
            _activeArtistProfile.value = null
            _artistProfileError.value = null
            _loadingMoreArtistTabs.value = emptySet()
            _isLoadingArtistProfile.value = true
            val res = soundCloudClient.fetchArtistProfile(
                artistName = artistName,
                trackPermalinkUrl = trackPermalinkUrl,
                fallbackTracks = fallbackTracks,
                oauthToken = currentOAuthToken,
                rawCookies = currentRawCookies
            )
            res.onSuccess { profile ->
                val stateSnap = _uiState.value
                val isFollowingNow = (profile.id in _followedArtistIds.value) ||
                    stateSnap.followingArtists.any {
                        it.trim().equals(profile.name.trim(), ignoreCase = true) ||
                            it.trim().equals(profile.username.trim(), ignoreCase = true) ||
                            it.trim().equals(artistName.trim(), ignoreCase = true)
                    }
                val acc = _uiState.value.account
                val mergedProfile = if (isOwnProfile(profile, acc)) {
                    profile.copy(
                        isFollowing = isFollowingNow,
                        name = acc.effectiveDisplayName,
                        avatarUrl = acc.effectiveAvatarUrl.ifBlank { profile.avatarUrl },
                        bio = acc.effectiveBio,
                        city = acc.localCity.ifBlank { profile.city }
                    )
                } else {
                    profile.copy(isFollowing = isFollowingNow)
                }
                _activeArtistProfile.value = mergedProfile
                _artistProfileError.value = null
                val art = profile.avatarUrl?.takeIf { it.isNotBlank() && !it.equals("null", true) }
                val followers = profile.followersCount.takeIf { it > 0 }
                val pid = profile.id.trim()
                if (pid.isNotEmpty() || art != null || followers != null) {
                    _uiState.update { state ->
                        val nextById = if (pid.isNotEmpty() && art != null) {
                            state.artistAvatarsById + (pid to art)
                        } else {
                            state.artistAvatarsById
                        }
                        val nextIdMap = if (pid.isNotEmpty()) {
                            state.artistIdByName +
                                (artistName.trim().lowercase() to pid) +
                                (profile.name.trim().lowercase() to pid) +
                                (if (profile.username.isNotBlank()) mapOf(profile.username.trim().lowercase() to pid) else emptyMap())
                        } else {
                            state.artistIdByName
                        }
                        val nextArts = if (art != null) {
                            state.artistArtworks + (artistName to art) + (profile.name to art)
                        } else {
                            state.artistArtworks
                        }
                        val nextFollowers = if (followers != null) {
                            state.artistFollowers + (artistName to followers) + (profile.name to followers)
                        } else {
                            state.artistFollowers
                        }
                        state.copy(
                            artistAvatarsById = nextById,
                            artistIdByName = nextIdMap,
                            artistArtworks = nextArts,
                            artistFollowers = nextFollowers
                        )
                    }
                    persistState()
                }
            }.onFailure { err ->
                lastLoadedArtistKey = null
                _activeArtistProfile.value = null
                _artistProfileError.value = formatUserError(
                    err,
                    fallback = if (currentStrings().languageCode == "ru") {
                        "Не удалось загрузить профиль артиста."
                    } else {
                        "Failed to load artist profile."
                    }
                )
            }
            _isLoadingArtistProfile.value = false
        }
    }

    fun ensureArtistLikesLoaded() {
        val profile = _activeArtistProfile.value ?: return
        val userId = profile.id.trim()
        if (userId.isEmpty() || profile.likesLoaded) return
        val likesTab = dev.amply.player.model.AmplyProfileTab.LIKES
        if (likesTab in _loadingMoreArtistTabs.value) return

        artistLikesCache[userId]?.let { cached ->
            val ageMs = android.os.SystemClock.elapsedRealtime() - cached.cachedAtMs
            val isFresh = ageMs in 0L..artistLikesCacheTtlMs
            val isValidCache = cached.items.isNotEmpty() || cached.isHidden
            if (isFresh && isValidCache) {
                _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == userId }?.copy(
                    likes = cached.items,
                    likesNextHref = cached.nextHref,
                    likesError = null,
                    likesLoaded = true,
                    likesHidden = cached.isHidden
                )
                return
            } else {
                artistLikesCache.remove(userId)
            }
        }

        viewModelScope.launch {
            _loadingMoreArtistTabs.value = _loadingMoreArtistTabs.value + likesTab
            try {
                val result = soundCloudClient.fetchArtistLikesWithFallbacks(
                    userId = userId,
                    fallbackAvatar = profile.avatarUrl,
                    oauthToken = currentOAuthToken,
                    rawCookies = currentRawCookies
                )
                if (result.error == null) {
                    val distinctItems = result.page.items.distinctBy { it.id }
                    if (distinctItems.isNotEmpty() || result.isHidden) {
                        artistLikesCache[userId] = CachedArtistLikes(
                            items = distinctItems,
                            nextHref = result.page.nextHref,
                            isHidden = result.isHidden
                        )
                    }
                    _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == userId }?.copy(
                        likes = distinctItems,
                        likesNextHref = result.page.nextHref,
                        likesError = null,
                        likesLoaded = true,
                        likesHidden = result.isHidden
                    )
                } else {
                    val s = currentStrings()
                    _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == userId }?.copy(
                        likesError = formatUserError(result.error, fallback = s.playbackNetworkError),
                        likesLoaded = true,
                        likesHidden = false
                    )
                }
            } finally {
                _loadingMoreArtistTabs.value = _loadingMoreArtistTabs.value - likesTab
            }
        }
    }

    fun loadMoreArtistTab(tab: dev.amply.player.model.AmplyProfileTab) {
        val profile = _activeArtistProfile.value ?: return
        if (tab in _loadingMoreArtistTabs.value) return
        val nextHref = when (tab) {
            dev.amply.player.model.AmplyProfileTab.UPLOADS -> profile.uploadsNextHref
            dev.amply.player.model.AmplyProfileTab.PLAYLISTS -> profile.playlistsNextHref
            dev.amply.player.model.AmplyProfileTab.REPOSTS -> profile.repostsNextHref
            dev.amply.player.model.AmplyProfileTab.LIKES -> profile.likesNextHref
        } ?: return

        viewModelScope.launch {
            _loadingMoreArtistTabs.value = _loadingMoreArtistTabs.value + tab
            try {
                when (tab) {
                    dev.amply.player.model.AmplyProfileTab.UPLOADS -> {
                        val res = soundCloudClient.fetchArtistUploadsPage(
                            nextHref,
                            profile.avatarUrl,
                            currentOAuthToken,
                            currentRawCookies
                        )
                        res.onSuccess { page ->
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == profile.id }?.let { cur ->
                                cur.copy(
                                    uploads = (cur.uploads + page.items).distinctBy { it.id },
                                    uploadsNextHref = page.nextHref,
                                    uploadsError = null
                                )
                            }
                        }.onFailure { err ->
                            val s = currentStrings()
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == profile.id }?.copy(
                                uploadsError = formatUserError(err, fallback = s.playbackNetworkError)
                            )
                        }
                    }
                    dev.amply.player.model.AmplyProfileTab.PLAYLISTS -> {
                        val res = soundCloudClient.fetchArtistPlaylistsPage(
                            nextHref,
                            profile.avatarUrl,
                            currentOAuthToken,
                            currentRawCookies
                        )
                        res.onSuccess { page ->
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == profile.id }?.let { cur ->
                                cur.copy(
                                    playlists = (cur.playlists + page.items).distinctBy { it.id },
                                    playlistsNextHref = page.nextHref,
                                    playlistsError = null
                                )
                            }
                        }.onFailure { err ->
                            val s = currentStrings()
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == profile.id }?.copy(
                                playlistsError = formatUserError(err, fallback = s.playbackNetworkError)
                            )
                        }
                    }
                    dev.amply.player.model.AmplyProfileTab.REPOSTS -> {
                        val res = soundCloudClient.fetchArtistRepostsPage(
                            nextHref,
                            profile.avatarUrl,
                            currentOAuthToken,
                            currentRawCookies
                        )
                        res.onSuccess { page ->
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == profile.id }?.let { cur ->
                                cur.copy(
                                    reposts = (cur.reposts + page.items).distinctBy { it.id },
                                    repostsNextHref = page.nextHref,
                                    repostsError = null
                                )
                            }
                        }.onFailure { err ->
                            val s = currentStrings()
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == profile.id }?.copy(
                                repostsError = formatUserError(err, fallback = s.playbackNetworkError)
                            )
                        }
                    }
                    dev.amply.player.model.AmplyProfileTab.LIKES -> {
                        val res = soundCloudClient.fetchArtistLikesPage(
                            nextHref,
                            profile.avatarUrl,
                            currentOAuthToken,
                            currentRawCookies
                        )
                        res.onSuccess { page ->
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == profile.id }?.let { cur ->
                                val merged = (cur.likes + page.items).distinctBy { it.id }
                                artistLikesCache[profile.id] = CachedArtistLikes(
                                    items = merged,
                                    nextHref = page.nextHref,
                                    isHidden = false
                                )
                                cur.copy(
                                    likes = merged,
                                    likesNextHref = page.nextHref,
                                    likesError = null,
                                    likesLoaded = true,
                                    likesHidden = false
                                )
                            }
                        }.onFailure { err ->
                            val s = currentStrings()
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == profile.id }?.copy(
                                likesError = formatUserError(err, fallback = s.playbackNetworkError)
                            )
                        }
                    }
                }
            } finally {
                _loadingMoreArtistTabs.value = _loadingMoreArtistTabs.value - tab
            }
        }
    }

    fun retryArtistTab(tab: dev.amply.player.model.AmplyProfileTab) {
        val profile = _activeArtistProfile.value ?: return
        if (profile.id.isBlank() || tab in _loadingMoreArtistTabs.value) return
        val userId = profile.id
        viewModelScope.launch {
            _loadingMoreArtistTabs.value = _loadingMoreArtistTabs.value + tab
            try {
                when (tab) {
                    dev.amply.player.model.AmplyProfileTab.UPLOADS -> {
                        val res = soundCloudClient.fetchArtistUploadsPage(
                            "https://api-v2.soundcloud.com/users/$userId/tracks?limit=50&linked_partitioning=1&app_locale=en",
                            profile.avatarUrl,
                            currentOAuthToken,
                            currentRawCookies
                        )
                        res.onSuccess { page ->
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == userId }?.copy(
                                uploads = page.items,
                                uploadsNextHref = page.nextHref,
                                uploadsError = null
                            )
                        }.onFailure { err ->
                            val s = currentStrings()
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == userId }?.copy(
                                uploadsError = formatUserError(err, fallback = s.playbackNetworkError)
                            )
                        }
                    }
                    dev.amply.player.model.AmplyProfileTab.PLAYLISTS -> {
                        val (page, errMsg) = soundCloudClient.fetchArtistPlaylistsWithFallbacks(
                            userId = userId,
                            expectedCount = profile.playlistCount,
                            fallbackAvatar = profile.avatarUrl,
                            oauthToken = currentOAuthToken,
                            rawCookies = currentRawCookies
                        )
                        _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == userId }?.copy(
                            playlists = page.items,
                            playlistsNextHref = page.nextHref,
                            playlistsError = errMsg?.let { formatUserError(rawMessage = it, fallback = it) }
                        )
                    }
                    dev.amply.player.model.AmplyProfileTab.REPOSTS -> {
                        val res = soundCloudClient.fetchArtistRepostsPage(
                            "https://api-v2.soundcloud.com/stream/users/$userId/reposts?limit=50&app_locale=en",
                            profile.avatarUrl,
                            currentOAuthToken,
                            currentRawCookies
                        )
                        res.onSuccess { page ->
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == userId }?.copy(
                                reposts = page.items,
                                repostsNextHref = page.nextHref,
                                repostsError = null
                            )
                        }.onFailure { err ->
                            val s = currentStrings()
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == userId }?.copy(
                                repostsError = formatUserError(err, fallback = s.playbackNetworkError)
                            )
                        }
                    }
                    dev.amply.player.model.AmplyProfileTab.LIKES -> {
                        artistLikesCache.remove(userId)
                        val result = soundCloudClient.fetchArtistLikesWithFallbacks(
                            userId = userId,
                            fallbackAvatar = profile.avatarUrl,
                            oauthToken = currentOAuthToken,
                            rawCookies = currentRawCookies
                        )
                        if (result.error == null) {
                            val distinctItems = result.page.items.distinctBy { it.id }
                            if (distinctItems.isNotEmpty() || result.isHidden) {
                                artistLikesCache[userId] = CachedArtistLikes(
                                    items = distinctItems,
                                    nextHref = result.page.nextHref,
                                    isHidden = result.isHidden
                                )
                            }
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == userId }?.copy(
                                likes = distinctItems,
                                likesNextHref = result.page.nextHref,
                                likesError = null,
                                likesLoaded = true,
                                likesHidden = result.isHidden
                            )
                        } else {
                            val s = currentStrings()
                            _activeArtistProfile.value = _activeArtistProfile.value?.takeIf { it.id == userId }?.copy(
                                likesError = formatUserError(result.error, fallback = s.playbackNetworkError),
                                likesLoaded = true,
                                likesHidden = false
                            )
                        }
                    }
                }
            } finally {
                _loadingMoreArtistTabs.value = _loadingMoreArtistTabs.value - tab
            }
        }
    }

    fun openArtistPlaylist(playlistId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val res = soundCloudClient.fetchPlaylistDetails(
                playlistId = playlistId,
                oauthToken = currentOAuthToken,
                rawCookies = currentRawCookies
            )
            res.onSuccess { details ->
                val tracks = details.tracks
                if (tracks.isEmpty()) {
                    val emptyMsg = "Плейлист пуст или треки недоступны."
                    if (_activeArtistProfile.value != null) {
                        _activeArtistProfile.value = _activeArtistProfile.value?.copy(playlistsError = emptyMsg)
                    } else {
                        _uiState.update { it.copy(playbackError = emptyMsg) }
                    }
                } else {
                    _uiState.update { state ->
                        val mergedKnown = state.allKnownTracks.toMutableMap()
                        tracks.forEach { mergedKnown[it.id] = it }
                        state.copy(allKnownTracks = mergedKnown)
                    }
                    playTrack(tracks.first(), tracks)
                    onSuccess()
                }
            }.onFailure { err ->
                val s = currentStrings()
                val msg = formatUserError(err, fallback = s.playbackNetworkError)
                if (_activeArtistProfile.value != null) {
                    _activeArtistProfile.value = _activeArtistProfile.value?.copy(playlistsError = msg)
                } else {
                    _uiState.update { it.copy(playbackError = msg) }
                }
            }
        }
    }

    private fun effectiveCrossfadeDurationMs(state: AmplyUiState): Long {
        if (!state.crossfadeEnabled || state.delayBetweenTracksSec > 0) return 0L
        return (state.crossfadeSeconds * 1000f).toLong().coerceIn(1_000L, 12_000L)
    }

    fun toggleHighQuality(enabled: Boolean) { _uiState.update { it.copy(highQualityAudio = enabled) }; persistState() }
    fun toggleHapticScrub(enabled: Boolean) {
        dev.amply.player.ui.haptics.AmplyHaptics.enabled = enabled
        _uiState.update { it.copy(hapticScrubEnabled = enabled) }
        persistState()
    }

    fun toggleGapless(enabled: Boolean) {
        if (enabled) {
            cancelPendingTrackDelay()
            crossfadeAutoTriggeredForId = null
            AmplyPlaybackBridge.cancelCrossfade()
        }
        _uiState.update { state ->
            state.copy(
                gaplessPlayback = enabled,
                crossfadeEnabled = if (enabled) false else state.crossfadeEnabled,
                delayBetweenTracksSec = if (enabled) 0 else state.delayBetweenTracksSec
            )
        }
        val next = _uiState.value
        AmplyPlaybackBridge.updateTransitionSettings(
            crossfadeMs = effectiveCrossfadeDurationMs(next),
            gapless = next.gaplessPlayback && !next.crossfadeEnabled && next.delayBetweenTracksSec <= 0,
            delayMs = next.delayBetweenTracksSec.coerceIn(0, 12) * 1_000L
        )
        persistState()
    }

    fun toggleCrossfadeEnabled(enabled: Boolean) {
        if (enabled) cancelPendingTrackDelay()
        _uiState.update { state ->
            val safeSeconds = if (state.crossfadeSeconds < 1f) 3f else state.crossfadeSeconds.coerceIn(1f, 12f)
            state.copy(
                crossfadeEnabled = enabled,
                crossfadeSeconds = safeSeconds,
                gaplessPlayback = if (enabled) false else state.gaplessPlayback,
                delayBetweenTracksSec = if (enabled) 0 else state.delayBetweenTracksSec
            )
        }
        val nextState = _uiState.value
        if (!AmplyPlaybackBridge.isCrossfadeActive) {
            crossfadeAutoTriggeredForId = null
        }
        val crossfadeMs = effectiveCrossfadeDurationMs(nextState)
        AmplyPlaybackBridge.updateTransitionSettings(
            crossfadeMs = crossfadeMs,
            gapless = nextState.gaplessPlayback && !nextState.crossfadeEnabled && nextState.delayBetweenTracksSec <= 0,
            delayMs = nextState.delayBetweenTracksSec.coerceIn(0, 12) * 1_000L
        )
        if (!enabled) {
            AmplyPlaybackBridge.cancelCrossfade()
        }
        persistState()
    }

    fun setCrossfadeSeconds(seconds: Float) {
        cancelPendingTrackDelay()
        val rounded = kotlin.math.round(seconds).coerceIn(1f, 12f)
        _uiState.update {
            it.copy(
                crossfadeEnabled = true,
                crossfadeSeconds = rounded,
                gaplessPlayback = false,
                delayBetweenTracksSec = 0
            )
        }
        val nextState = _uiState.value
        if (!AmplyPlaybackBridge.isCrossfadeActive) {
            crossfadeAutoTriggeredForId = null
        }
        AmplyPlaybackBridge.updateTransitionSettings(
            crossfadeMs = effectiveCrossfadeDurationMs(nextState),
            gapless = false,
            delayMs = 0L
        )
        persistState()
    }

    fun setDelayBetweenTracksSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, 12)
        if (clamped == 0) {
            cancelPendingTrackDelay()
        }
        _uiState.update { state ->
            state.copy(
                delayBetweenTracksSec = clamped,
                crossfadeEnabled = if (clamped > 0) false else state.crossfadeEnabled,
                gaplessPlayback = if (clamped > 0) false else state.gaplessPlayback
            )
        }
        val next = _uiState.value
        if (clamped > 0) {
            crossfadeAutoTriggeredForId = null
            AmplyPlaybackBridge.cancelCrossfade()
        }
        AmplyPlaybackBridge.updateTransitionSettings(
            crossfadeMs = effectiveCrossfadeDurationMs(next),
            gapless = next.gaplessPlayback && !next.crossfadeEnabled && clamped == 0,
            delayMs = clamped * 1_000L
        )
        persistState()
    }

    override fun onCleared() {
        super.onCleared()
        cancelPendingTrackDelay()
        reconnectJob?.cancel()
        reconnectJob = null
        streamRecoveryJob?.cancel()
        prefetchJob?.cancel()
        persistJob?.cancel()
        unregisterNetworkCallback()
        AmplyPlaybackBridge.cancelCrossfade()
        if (AmplyPlaybackBridge.onSkipNext === skipNextBridge) {
            AmplyPlaybackBridge.onSkipNext = null
        }
        if (AmplyPlaybackBridge.onSkipPrevious === skipPrevBridge) {
            AmplyPlaybackBridge.onSkipPrevious = null
        }
        if (AmplyPlaybackBridge.onToggleLike === toggleLikeBridge) {
            AmplyPlaybackBridge.onToggleLike = null
        }
        if (AmplyPlaybackBridge.onStreamSourceError === streamSourceErrorBridge) {
            AmplyPlaybackBridge.onStreamSourceError = null
        }
        if (AmplyPlaybackBridge.onTrackEnded === trackEndedBridge) {
            AmplyPlaybackBridge.onTrackEnded = null
        }
        if (AmplyPlaybackBridge.onPlaybackMonitorTick === playbackMonitorTickBridge) {
            AmplyPlaybackBridge.onPlaybackMonitorTick = null
        }
        persistState(sync = true)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    private fun currentDayKey(offsetDays: Int = 0): String {
        val cal = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, offsetDays)
        }
        val y = cal.get(java.util.Calendar.YEAR)
        val d = cal.get(java.util.Calendar.DAY_OF_YEAR)
        return "%04d-%03d".format(java.util.Locale.US, y, d)
    }

    fun setThemeMode(mode: AmplyThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        persistState()
    }
}
