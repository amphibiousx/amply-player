package dev.amply.player.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import dev.amply.player.MainActivity
import dev.amply.player.R
import dev.amply.player.auth.AmplyClientIdProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Computes a safe crossfade duration for a track so short tracks never cut off early
 * or produce negative remaining time.
 */
fun computeEffectiveCrossfadeMs(requestedMs: Long, trackDurationMs: Long): Long {
    if (requestedMs < 300L) return 0L
    val clampedRequested = requestedMs.coerceIn(300L, 12_000L)
    if (trackDurationMs <= 0L) return clampedRequested
    val maxForTrack = (trackDurationMs * 0.4f).toLong()
    return if (maxForTrack < 300L) 0L else clampedRequested.coerceAtMost(maxForTrack)
}

/**
 * Single authoritative bridge between AmplyViewModel and AmplyPlaybackService for
 * transport controls, local-only notification likes, next-track preloading, and
 * real overlapping dual-ExoPlayer crossfade.
 */
object AmplyPlaybackBridge {
    const val ACTION_TOGGLE_LIKE = "dev.amply.player.action.TOGGLE_LIKE"

    @Volatile var onSkipNext: (() -> Unit)? = null
    @Volatile var onSkipPrevious: (() -> Unit)? = null
    @Volatile var onToggleLike: (() -> Unit)? = null
    @Volatile var onTrackEnded: (() -> Unit)? = null
    @Volatile var onPlaybackMonitorTick: ((mediaId: String, positionMs: Long, durationMs: Long) -> Unit)? = null
    @Volatile var isCurrentTrackLiked: Boolean = false
    @Volatile var likeActionLabel: String = "Like"
    @Volatile var removeLikeActionLabel: String = "Remove from likes"
    @Volatile var onLikeStateChanged: ((Boolean) -> Unit)? = null
    @Volatile var hasNextOrAutoMix: Boolean = true
    @Volatile var repeatMode: Int = Player.REPEAT_MODE_OFF
    @Volatile var onRepeatModeChanged: ((Int) -> Unit)? = null
    @Volatile var shuffleEnabled: Boolean = false
    @Volatile var onShuffleModeChanged: ((Boolean) -> Unit)? = null

    @Volatile var crossfadeDurationMs: Long = 3_000L
    @Volatile var gaplessEnabled: Boolean = true
    @Volatile var delayBetweenTracksMs: Long = 0L

    @Volatile var onPrepareNext: ((MediaItem) -> Unit)? = null
    @Volatile var onCrossfadeTo: ((MediaItem, Long) -> Boolean)? = null
    @Volatile var onPlayPreloadedIfReady: ((MediaItem) -> Boolean)? = null
    @Volatile var onCancelCrossfade: (() -> Unit)? = null
    @Volatile var onPendingTrackDelayChanged: ((Boolean) -> Unit)? = null
    @Volatile var onTransitioningChanged: ((Boolean) -> Unit)? = null
    /**
     * Called directly from ExoPlayer's error callback with the real underlying HTTP status code
     * (which is not always preserved across Binder IPC to MediaController).
     * Return true when auto-recovery has been scheduled.
     */
    @Volatile var onStreamSourceError: ((mediaId: String, positionMs: Long, errorCode: Int, httpStatus: Int?, message: String?) -> Boolean)? = null
    /** True while an equal-power fade ramp is actively adjusting player volumes. */
    @Volatile var isCrossfadeActive: Boolean = false
    /** True while waiting during a configured silent pause between tracks. */
    @Volatile var isPendingTrackDelay: Boolean = false
    /** True while resolving/buffering the next track or recovering from a transient stream drop. */
    @Volatile var isTransitioningTrack: Boolean = false

    fun updateRepeatMode(mode: Int) {
        val safeMode = when (mode) {
            Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL -> mode
            else -> Player.REPEAT_MODE_OFF
        }
        repeatMode = safeMode
        onRepeatModeChanged?.invoke(safeMode)
    }

    fun updateShuffleEnabled(enabled: Boolean) {
        shuffleEnabled = enabled
        onShuffleModeChanged?.invoke(enabled)
    }

    fun updateTransitionSettings(crossfadeMs: Long, gapless: Boolean, delayMs: Long = 0L) {
        crossfadeDurationMs = crossfadeMs.coerceIn(0L, 12_000L)
        gaplessEnabled = gapless
        delayBetweenTracksMs = delayMs.coerceIn(0L, 12_000L)
    }

    fun updatePendingTrackDelay(pending: Boolean) {
        isPendingTrackDelay = pending
        onPendingTrackDelayChanged?.invoke(pending)
    }

    fun updateTransitioning(active: Boolean) {
        if (isTransitioningTrack == active) return
        isTransitioningTrack = active
        onTransitioningChanged?.invoke(active)
    }

    fun updateLiked(liked: Boolean) {
        isCurrentTrackLiked = liked
        onLikeStateChanged?.invoke(liked)
    }

    fun updateLikeLabels(likeLabel: String, removeLikeLabel: String) {
        if (likeActionLabel == likeLabel && removeLikeActionLabel == removeLikeLabel) return
        likeActionLabel = likeLabel
        removeLikeActionLabel = removeLikeLabel
        onLikeStateChanged?.invoke(isCurrentTrackLiked)
    }

    fun prepareNext(item: MediaItem) {
        onPrepareNext?.invoke(item)
    }

    fun crossfadeTo(item: MediaItem, durationMs: Long): Boolean {
        val handler = onCrossfadeTo ?: return false
        return handler(item, durationMs)
    }

    fun playPreloadedIfReady(item: MediaItem): Boolean {
        val handler = onPlayPreloadedIfReady ?: return false
        return handler(item)
    }

    fun cancelCrossfade() {
        onCancelCrossfade?.invoke()
    }
}

class AmplyPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var releaseArtworkLoader: (() -> Unit)? = null
    private var activePlayer: ExoPlayer? = null
    private var outgoingPlayer: ExoPlayer? = null
    private var standbyPlayer: ExoPlayer? = null
    private var preloadedPlayer: ExoPlayer? = null
    private var preloadedMediaId: String? = null
    private var preloadListener: Player.Listener? = null

    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var crossfadeJob: Job? = null
    private var volumeWatchdogJob: Job? = null
    private var transitionTimeoutJob: Job? = null

    private fun beginTransitionLock() {
        AmplyPlaybackBridge.isTransitioningTrack = true
        transitionTimeoutJob?.cancel()
        transitionTimeoutJob = serviceScope.launch {
            delay(MAX_TRANSITION_LOCK_MS)
            if (AmplyPlaybackBridge.isTransitioningTrack) {
                Log.w(TAG, "Transition wake lock lease expired; releasing")
                AmplyPlaybackBridge.isTransitioningTrack = false
                updatePowerLocks()
            }
        }
        updatePowerLocks()
    }

    private fun endTransitionLock() {
        transitionTimeoutJob?.cancel()
        transitionTimeoutJob = null
        if (AmplyPlaybackBridge.isTransitioningTrack) {
            AmplyPlaybackBridge.isTransitioningTrack = false
        }
        updatePowerLocks()
    }

    private val toggleLikeCommand = SessionCommand(AmplyPlaybackBridge.ACTION_TOGGLE_LIKE, Bundle.EMPTY)

    private val musicAudioAttributes = AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    private fun shouldHoldLocks(): Boolean {
        val player = activePlayer
        // Keep wake/network locks held across buffering, transient audio-focus suppression,
        // and track transitions so the CPU does not sleep between tracks when screen is off.
        val activePlayback = (
            player != null &&
                player.playWhenReady &&
                player.playbackState != Player.STATE_ENDED
            )
        return activePlayback ||
            AmplyPlaybackBridge.isCrossfadeActive ||
            AmplyPlaybackBridge.isPendingTrackDelay ||
            AmplyPlaybackBridge.isTransitioningTrack
    }

    private fun updatePowerLocks() {
        if (shouldHoldLocks()) {
            acquireLocks()
            ensureVolumeWatchdogRunning()
        } else {
            stopVolumeWatchdog()
            releaseLocks()
        }
    }

    private fun renewCpuWakeLockIfHeld() {
        runCatching {
            val wake = cpuWakeLock
            if (wake != null && wake.isHeld) {
                wake.acquire(MAX_WAKE_LOCK_MS)
            }
        }
    }

    private fun acquireLocks() {
        runCatching {
            val wake = cpuWakeLock ?: run {
                val pm = getSystemService(POWER_SERVICE) as? PowerManager ?: return@run null
                pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:playback_cpu").apply {
                    setReferenceCounted(false)
                }.also { cpuWakeLock = it }
            }
            if (wake != null && !wake.isHeld) {
                wake.acquire(MAX_WAKE_LOCK_MS)
            }
        }.onFailure { Log.w(TAG, "Failed to acquire CPU wake lock: ${it.message}") }

        runCatching {
            val wifi = wifiLock ?: run {
                val wm = applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager ?: return@run null
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                val created = runCatching {
                    wm.createWifiLock(mode, "$packageName:playback_wifi")
                }.getOrElse {
                    @Suppress("DEPRECATION")
                    wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "$packageName:playback_wifi")
                }
                created.apply { setReferenceCounted(false) }.also { wifiLock = it }
            }
            if (wifi != null && !wifi.isHeld) {
                wifi.acquire()
            }
        }.onFailure { Log.w(TAG, "Failed to acquire Wi-Fi lock: ${it.message}") }
    }

    private fun releaseLocks() {
        runCatching {
            cpuWakeLock?.let { if (it.isHeld) it.release() }
        }.onFailure { Log.w(TAG, "Failed to release CPU wake lock: ${it.message}") }
        runCatching {
            wifiLock?.let { if (it.isHeld) it.release() }
        }.onFailure { Log.w(TAG, "Failed to release Wi-Fi lock: ${it.message}") }
    }

    private fun ensureFullVolumeIfNotCrossfading(reason: String) {
        if (AmplyPlaybackBridge.isCrossfadeActive) return
        val player = activePlayer ?: return
        if (player.volume <= 0.05f) {
            Log.w(TAG, "Recovered stuck muted volume (${player.volume}) -> 1.0 [$reason]")
            runCatching { player.volume = 1f }
        }
    }

    private fun ensureVolumeWatchdogRunning() {
        if (volumeWatchdogJob?.isActive == true) return
        volumeWatchdogJob = serviceScope.launch {
            while (shouldHoldLocks()) {
                delay(1_000L)
                val player = activePlayer ?: break
                val suppressed = player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
                if (suppressed) {
                    // Stay alive across transient audio focus interruptions (e.g., notification chimes).
                    cancelCrossfadeInternal(restoreVolume = true)
                    continue
                }
                if (player.isPlaying && !AmplyPlaybackBridge.isCrossfadeActive && player.volume <= 0.05f) {
                    Log.w(TAG, "Watchdog restored muted active player volume (${player.volume}) -> 1.0")
                    runCatching { player.volume = 1f }
                }
                if (player.isPlaying && player.playbackState == Player.STATE_READY) {
                    val mediaId = runCatching { player.currentMediaItem?.mediaId }.getOrNull().orEmpty()
                    val posMs = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                    val durMs = runCatching { player.duration.takeIf { it > 0L } }.getOrNull() ?: 0L
                    if (mediaId.isNotBlank() && durMs > 0L) {
                        AmplyPlaybackBridge.onPlaybackMonitorTick?.invoke(mediaId, posMs, durMs)
                    }
                }
            }
        }
    }

    private fun stopVolumeWatchdog() {
        volumeWatchdogJob?.cancel()
        volumeWatchdogJob = null
    }

    private fun refreshSessionNotification(forceForeground: Boolean) {
        val session = mediaSession ?: return
        runCatching {
            session.setCustomLayout(listOf(buildLikeCommandButton(AmplyPlaybackBridge.isCurrentTrackLiked)))
            onUpdateNotification(session, forceForeground)
        }
    }

    private val activePlayerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            renewCpuWakeLockIfHeld()
            refreshSessionNotification(forceForeground = shouldHoldLocks())
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                ensureFullVolumeIfNotCrossfading("onIsPlayingChanged")
                refreshSessionNotification(forceForeground = true)
            }
            updatePowerLocks()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) {
                ensureFullVolumeIfNotCrossfading("onPlayWhenReadyChanged")
            } else {
                cancelCrossfadeInternal(restoreVolume = true)
                if (!AmplyPlaybackBridge.isPendingTrackDelay && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                    endTransitionLock()
                }
            }
            updatePowerLocks()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                cancelCrossfadeInternal(restoreVolume = true)
                if (activePlayer?.repeatMode == Player.REPEAT_MODE_ONE) {
                    activePlayer?.seekTo(0L)
                    activePlayer?.play()
                    updatePowerLocks()
                    return
                }
                if (AmplyPlaybackBridge.hasNextOrAutoMix && AmplyPlaybackBridge.onTrackEnded != null) {
                    // Hold CPU/network wake locks while resolving and buffering the next track on lockscreen.
                    beginTransitionLock()
                    AmplyPlaybackBridge.onTrackEnded?.invoke()
                } else {
                    updatePowerLocks()
                }
            } else if (playbackState == Player.STATE_IDLE) {
                cancelCrossfadeInternal(restoreVolume = true)
                updatePowerLocks()
            } else if (playbackState == Player.STATE_READY) {
                endTransitionLock()
                renewCpuWakeLockIfHeld()
                ensureFullVolumeIfNotCrossfading("onPlaybackStateChanged(READY)")
                refreshSessionNotification(forceForeground = shouldHoldLocks())
            } else {
                updatePowerLocks()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val httpStatus = extractHttpStatusCode(error)
            val player = activePlayer
            val mediaId = runCatching { player?.currentMediaItem?.mediaId }.getOrNull().orEmpty()
            val positionMs = runCatching { player?.currentPosition?.coerceAtLeast(0L) }.getOrNull() ?: 0L
            Log.e(
                TAG,
                "ExoPlayer error [${error.errorCodeName}] http=$httpStatus mediaId=$mediaId pos=${positionMs}ms: ${error.message}",
                error
            )
            cancelCrossfadeInternal(restoreVolume = true)
            val handledByRecovery = try {
                AmplyPlaybackBridge.onStreamSourceError?.invoke(
                    mediaId,
                    positionMs,
                    error.errorCode,
                    httpStatus,
                    error.message
                ) == true
            } catch (err: Exception) {
                Log.w(TAG, "Stream error recovery callback failed: ${err.message}")
                false
            }
            if (handledByRecovery) {
                beginTransitionLock()
            } else {
                endTransitionLock()
                activePlayer?.playWhenReady = false
                updatePowerLocks()
            }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                Log.i(TAG, "Playback suppressed (reason=$playbackSuppressionReason)")
                cancelCrossfadeInternal(restoreVolume = true)
            } else {
                ensureFullVolumeIfNotCrossfading("suppression_cleared")
            }
            updatePowerLocks()
        }
    }

    private fun extractHttpStatusCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        var depth = 0
        while (cause != null && depth < 10) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
            depth++
        }
        return null
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun createMediaSourceFactory(): DefaultMediaSourceFactory {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(AmplyClientIdProvider.DEFAULT_UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
            .setDefaultRequestProperties(
                mapOf(
                    "Origin" to "https://soundcloud.com",
                    "Referer" to "https://soundcloud.com/"
                )
            )
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)
        return DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(MIN_LOADABLE_RETRY_COUNT))
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun createExoPlayer(handleAudioFocus: Boolean): ExoPlayer {
        return ExoPlayer.Builder(this)
            .setMediaSourceFactory(createMediaSourceFactory())
            .setAudioAttributes(musicAudioAttributes, handleAudioFocus)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setHandleAudioBecomingNoisy(handleAudioFocus)
            .build()
            .also {
                it.repeatMode = if (handleAudioFocus) AmplyPlaybackBridge.repeatMode else Player.REPEAT_MODE_OFF
                it.shuffleModeEnabled = handleAudioFocus && AmplyPlaybackBridge.shuffleEnabled
            }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun wrapSessionPlayer(backing: ExoPlayer): ForwardingPlayer {
        return object : ForwardingPlayer(backing) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands()
                    .buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun play() {
                ensureFullVolumeIfNotCrossfading("ForwardingPlayer.play")
                super.play()
                updatePowerLocks()
            }

            override fun pause() {
                cancelCrossfadeInternal(restoreVolume = true)
                super.pause()
                updatePowerLocks()
            }

            override fun setPlayWhenReady(playWhenReady: Boolean) {
                if (playWhenReady) {
                    ensureFullVolumeIfNotCrossfading("setPlayWhenReady(true)")
                } else {
                    cancelCrossfadeInternal(restoreVolume = true)
                }
                super.setPlayWhenReady(playWhenReady)
                updatePowerLocks()
            }

            override fun hasNextMediaItem(): Boolean = AmplyPlaybackBridge.onSkipNext != null || super.hasNextMediaItem()

            override fun hasPreviousMediaItem(): Boolean = AmplyPlaybackBridge.onSkipPrevious != null || super.hasPreviousMediaItem()

            override fun seekToNext() {
                val handler = AmplyPlaybackBridge.onSkipNext
                if (handler != null) handler() else super.seekToNext()
            }

            override fun seekToNextMediaItem() {
                val handler = AmplyPlaybackBridge.onSkipNext
                if (handler != null) handler() else super.seekToNextMediaItem()
            }

            override fun seekToPrevious() {
                val handler = AmplyPlaybackBridge.onSkipPrevious
                if (handler != null) handler() else super.seekToPrevious()
            }

            override fun seekToPreviousMediaItem() {
                val handler = AmplyPlaybackBridge.onSkipPrevious
                if (handler != null) handler() else super.seekToPreviousMediaItem()
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun buildLikeCommandButton(isLiked: Boolean): CommandButton {
        val iconConst = if (isLiked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        val iconRes = if (isLiked) R.drawable.ic_media_heart_filled else R.drawable.ic_media_heart_outline
        val label = if (isLiked) {
            AmplyPlaybackBridge.removeLikeActionLabel
        } else {
            AmplyPlaybackBridge.likeActionLabel
        }
        return CommandButton.Builder(iconConst)
            .setDisplayName(label)
            .setSessionCommand(toggleLikeCommand)
            .setIconResId(iconRes)
            .setEnabled(true)
            .build()
    }

    private fun releaseAuxiliaryPlayer(player: ExoPlayer?) {
        if (player == null) return
        runCatching {
            player.removeListener(activePlayerListener)
            player.stop()
            player.clearMediaItems()
            player.release()
        }
    }

    private fun clearPreloadedPlayer() {
        val existing = preloadedPlayer
        val listener = preloadListener
        if (existing != null && listener != null) {
            runCatching { existing.removeListener(listener) }
        }
        preloadListener = null
        releaseAuxiliaryPlayer(existing)
        preloadedPlayer = null
        preloadedMediaId = null
    }

    private fun cancelCrossfadeInternal(restoreVolume: Boolean) {
        crossfadeJob?.cancel()
        crossfadeJob = null
        AmplyPlaybackBridge.isCrossfadeActive = false
        releaseAuxiliaryPlayer(standbyPlayer)
        standbyPlayer = null
        releaseAuxiliaryPlayer(outgoingPlayer)
        outgoingPlayer = null
        if (restoreVolume) {
            runCatching { activePlayer?.volume = 1f }
        }
    }

    private fun needsMetadataRefresh(existing: MediaItem?, target: MediaItem): Boolean {
        if (existing == null || existing.mediaId != target.mediaId) return true
        val oldMeta = existing.mediaMetadata
        val newMeta = target.mediaMetadata
        return oldMeta.title != newMeta.title ||
            oldMeta.artist != newMeta.artist ||
            oldMeta.displayTitle != newMeta.displayTitle ||
            oldMeta.subtitle != newMeta.subtitle ||
            oldMeta.artworkUri != newMeta.artworkUri
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun prepareNextInternal(item: MediaItem) {
        if (item.mediaId.isBlank()) return
        if (preloadedMediaId == item.mediaId && preloadedPlayer != null) return
        if (AmplyPlaybackBridge.isCrossfadeActive) return
        clearPreloadedPlayer()
        val preload = createExoPlayer(handleAudioFocus = false)
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Log.w(TAG, "Clearing failed preloaded player for ${item.mediaId}: ${error.message}")
                if (preloadedPlayer === preload) {
                    clearPreloadedPlayer()
                }
            }
        }
        preloadListener = listener
        preload.addListener(listener)
        preload.volume = 0f
        preload.playWhenReady = false
        preload.setMediaItem(item, 0L)
        preload.prepare()
        preloadedPlayer = preload
        preloadedMediaId = item.mediaId
    }

    private fun takePreloadedPlayerIfMatches(mediaId: String): ExoPlayer? {
        val candidate = preloadedPlayer ?: return null
        if (preloadedMediaId != mediaId) return null
        preloadListener?.let { listener ->
            runCatching { candidate.removeListener(listener) }
        }
        preloadListener = null
        preloadedPlayer = null
        preloadedMediaId = null
        return candidate
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun playPreloadedIfReadyInternal(newItem: MediaItem): Boolean {
        val session = mediaSession ?: return false
        val old = activePlayer ?: return false
        val candidate = preloadedPlayer ?: return false
        if (preloadedMediaId != newItem.mediaId) return false
        if (candidate.playbackState != Player.STATE_READY) return false

        preloadListener?.let { listener ->
            runCatching { candidate.removeListener(listener) }
        }
        preloadListener = null
        preloadedPlayer = null
        preloadedMediaId = null
        cancelCrossfadeInternal(restoreVolume = false)

        if (needsMetadataRefresh(candidate.currentMediaItem, newItem)) {
            runCatching { candidate.replaceMediaItem(0, newItem) }
        }

        activePlayer = candidate
        candidate.addListener(activePlayerListener)
        candidate.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ true)
        candidate.setHandleAudioBecomingNoisy(true)
        candidate.repeatMode = AmplyPlaybackBridge.repeatMode
        candidate.shuffleModeEnabled = AmplyPlaybackBridge.shuffleEnabled
        candidate.volume = 1f
        candidate.play()

        old.removeListener(activePlayerListener)
        old.repeatMode = Player.REPEAT_MODE_OFF
        old.shuffleModeEnabled = false
        session.player = wrapSessionPlayer(candidate)
        releaseAuxiliaryPlayer(old)
        refreshSessionNotification(forceForeground = true)
        updatePowerLocks()
        return true
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun startRealCrossfade(newItem: MediaItem, requestedDurationMs: Long): Boolean {
        val current = activePlayer ?: return false
        val session = mediaSession ?: return false
        val rawRequestedMs = if (requestedDurationMs > 0L) requestedDurationMs else AmplyPlaybackBridge.crossfadeDurationMs
        val dur = current.duration.takeIf { it > 0L } ?: 0L
        val pos = current.currentPosition.coerceAtLeast(0L)
        val remainingMs = if (dur > 0L) (dur - pos).coerceAtLeast(0L) else 0L
        var effectiveDurationMs = computeEffectiveCrossfadeMs(rawRequestedMs, dur)
        if (remainingMs in 1L until effectiveDurationMs) {
            effectiveDurationMs = remainingMs
        }

        // Crossfade has strict priority over gapless when >= 300ms; otherwise swap instantaneously.
        if (
            effectiveDurationMs < 300L ||
            !current.isPlaying ||
            current.mediaItemCount == 0 ||
            current.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
        ) {
            if (playPreloadedIfReadyInternal(newItem)) {
                return true
            }
            cancelCrossfadeInternal(restoreVolume = true)
            clearPreloadedPlayer()
            current.volume = 1f
            current.setMediaItem(newItem, 0L)
            current.prepare()
            current.play()
            refreshSessionNotification(forceForeground = true)
            updatePowerLocks()
            return true
        }

        crossfadeJob?.cancel()
        releaseAuxiliaryPlayer(standbyPlayer)
        standbyPlayer = null
        releaseAuxiliaryPlayer(outgoingPlayer)
        outgoingPlayer = null
        runCatching { current.volume = 1f }

        // Reuse the pre-buffered player immediately if it matches the target track (zero wait!).
        val reusedPreload = takePreloadedPlayerIfMatches(newItem.mediaId)
        if (reusedPreload == null) {
            clearPreloadedPlayer()
        }

        AmplyPlaybackBridge.isCrossfadeActive = true
        updatePowerLocks()

        crossfadeJob = serviceScope.launch {
            val next = reusedPreload ?: createExoPlayer(handleAudioFocus = false).apply {
                volume = 0f
                setMediaItem(newItem, 0L)
                playWhenReady = false
                prepare()
            }
            if (reusedPreload != null && needsMetadataRefresh(next.currentMediaItem, newItem)) {
                runCatching { next.replaceMediaItem(0, newItem) }
            }
            standbyPlayer = next
            var swapped = false
            try {
                val ready = awaitPlayerReady(next, timeoutMs = 6_500L)
                val suppressed = current.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
                val naturallyFinishedDuringBuffer = current.playWhenReady &&
                    current.playbackState == Player.STATE_ENDED &&
                    !suppressed
                val currentStillAudible = current.playWhenReady &&
                    current.isPlaying &&
                    !suppressed
                if (!currentStillAudible && !naturallyFinishedDuringBuffer) {
                    // User paused or lost audio focus while prebuffering: abort cleanly without auto-resuming.
                    releaseAuxiliaryPlayer(next)
                    standbyPlayer = null
                    AmplyPlaybackBridge.isCrossfadeActive = false
                    if (activePlayer === current) runCatching { current.volume = 1f }
                    updatePowerLocks()
                    return@launch
                }
                if (!ready) {
                    releaseAuxiliaryPlayer(next)
                    standbyPlayer = null
                    AmplyPlaybackBridge.isCrossfadeActive = false
                    current.volume = 1f
                    current.setMediaItem(newItem, 0L)
                    current.prepare()
                    current.play()
                    refreshSessionNotification(forceForeground = true)
                    updatePowerLocks()
                    return@launch
                }

                // Clamp overlap to remaining time AFTER buffering finishes so old track never ends mid-ramp.
                val liveDur = current.duration.takeIf { it > 0L } ?: 0L
                val liveRemaining = if (liveDur > 0L) (liveDur - current.currentPosition.coerceAtLeast(0L)).coerceAtLeast(0L) else 0L
                val finalFadeMs = when {
                    naturallyFinishedDuringBuffer -> 0L
                    liveRemaining in 300L until effectiveDurationMs -> liveRemaining
                    else -> effectiveDurationMs
                }

                // Promote next BEFORE demoting old so Android never sees an AudioFocus abandonment gap.
                standbyPlayer = null
                outgoingPlayer = current
                activePlayer = next
                swapped = true

                next.addListener(activePlayerListener)
                next.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ true)
                next.setHandleAudioBecomingNoisy(true)
                next.repeatMode = AmplyPlaybackBridge.repeatMode
                next.shuffleModeEnabled = AmplyPlaybackBridge.shuffleEnabled
                next.volume = if (finalFadeMs == 0L) 1f else 0f
                next.play()

                current.removeListener(activePlayerListener)
                current.repeatMode = Player.REPEAT_MODE_OFF
                current.shuffleModeEnabled = false
                current.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ false)
                current.setHandleAudioBecomingNoisy(false)

                session.player = wrapSessionPlayer(next)
                refreshSessionNotification(forceForeground = true)

                if (finalFadeMs > 0L) {
                    val fadeStartMs = SystemClock.elapsedRealtime()
                    while (true) {
                        val nextSuppressed = next.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
                        if (nextSuppressed || !next.playWhenReady) {
                            break
                        }
                        val elapsed = (SystemClock.elapsedRealtime() - fadeStartMs).coerceAtLeast(0L)
                        val t = (elapsed.toFloat() / finalFadeMs.toFloat()).coerceIn(0f, 1f)
                        val angle = t.toDouble() * (PI / 2.0)
                        current.volume = cos(angle).toFloat().coerceIn(0f, 1f)
                        next.volume = sin(angle).toFloat().coerceIn(0f, 1f)
                        if (t >= 1f) break
                        delay(40L)
                    }
                }
            } finally {
                if (swapped) {
                    if (outgoingPlayer === current) {
                        outgoingPlayer = null
                    }
                    releaseAuxiliaryPlayer(current)
                    runCatching {
                        if (activePlayer === next) next.volume = 1f
                    }
                } else {
                    if (standbyPlayer === next) {
                        standbyPlayer = null
                    }
                    releaseAuxiliaryPlayer(next)
                    runCatching { activePlayer?.volume = 1f }
                }
                AmplyPlaybackBridge.isCrossfadeActive = false
                updatePowerLocks()
            }
        }
        return true
    }

    private suspend fun awaitPlayerReady(player: ExoPlayer, timeoutMs: Long): Boolean {
        if (player.playbackState == Player.STATE_READY) return true
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            player.removeListener(this)
                            if (cont.isActive) cont.resume(true)
                        } else if (playbackState == Player.STATE_ENDED) {
                            player.removeListener(this)
                            if (cont.isActive) cont.resume(false)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.w(TAG, "Standby crossfade player error: ${error.message}")
                        player.removeListener(this)
                        if (cont.isActive) cont.resume(false)
                    }
                }
                player.addListener(listener)
                cont.invokeOnCancellation { player.removeListener(listener) }
            }
        } ?: false
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val exoPlayer = createExoPlayer(handleAudioFocus = true).also {
            it.addListener(activePlayerListener)
        }
        activePlayer = exoPlayer

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(toggleLikeCommand)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setCustomLayout(listOf(buildLikeCommandButton(AmplyPlaybackBridge.isCurrentTrackLiked)))
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == AmplyPlaybackBridge.ACTION_TOGGLE_LIKE) {
                    AmplyPlaybackBridge.onToggleLike?.invoke()
                    session.setCustomLayout(listOf(buildLikeCommandButton(AmplyPlaybackBridge.isCurrentTrackLiked)))
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        val loader = AmplyArtworkBitmapLoader(applicationContext).also { releaseArtworkLoader = it::release }
        mediaSession = MediaSession.Builder(this, wrapSessionPlayer(exoPlayer))
            .setSessionActivity(sessionActivityIntent)
            .setCallback(callback)
            .setBitmapLoader(loader)
            .setCustomLayout(listOf(buildLikeCommandButton(AmplyPlaybackBridge.isCurrentTrackLiked)))
            .build()

        AmplyPlaybackBridge.onLikeStateChanged = { liked ->
            mainHandler.post {
                mediaSession?.setCustomLayout(listOf(buildLikeCommandButton(liked)))
            }
        }
        AmplyPlaybackBridge.onPrepareNext = { item ->
            if (Looper.myLooper() == Looper.getMainLooper()) {
                prepareNextInternal(item)
            } else {
                mainHandler.post { prepareNextInternal(item) }
            }
        }
        AmplyPlaybackBridge.onCrossfadeTo = { item, durationMs ->
            if (Looper.myLooper() == Looper.getMainLooper()) {
                startRealCrossfade(item, durationMs)
            } else {
                mainHandler.post { startRealCrossfade(item, durationMs) }
                true
            }
        }
        AmplyPlaybackBridge.onPlayPreloadedIfReady = { item ->
            if (Looper.myLooper() == Looper.getMainLooper()) {
                playPreloadedIfReadyInternal(item)
            } else {
                false
            }
        }
        AmplyPlaybackBridge.onCancelCrossfade = {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                cancelCrossfadeInternal(restoreVolume = true)
            } else {
                mainHandler.post { cancelCrossfadeInternal(restoreVolume = true) }
            }
        }
        AmplyPlaybackBridge.onPendingTrackDelayChanged = { _ ->
            if (Looper.myLooper() == Looper.getMainLooper()) {
                updatePowerLocks()
            } else {
                mainHandler.post { updatePowerLocks() }
            }
        }
        AmplyPlaybackBridge.onTransitioningChanged = { active ->
            val apply = {
                if (active) beginTransitionLock() else endTransitionLock()
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                apply()
            } else {
                mainHandler.post(apply)
            }
        }
        AmplyPlaybackBridge.onRepeatModeChanged = { mode ->
            val apply = {
                activePlayer?.repeatMode = mode
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                apply()
            } else {
                mainHandler.post(apply)
            }
        }
        AmplyPlaybackBridge.onShuffleModeChanged = { enabled ->
            val apply = {
                activePlayer?.shuffleModeEnabled = enabled
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                apply()
            } else {
                mainHandler.post(apply)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        updatePowerLocks()
        return START_STICKY
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val keepForeground = startInForegroundRequired ||
            AmplyPlaybackBridge.isTransitioningTrack ||
            AmplyPlaybackBridge.isCrossfadeActive ||
            AmplyPlaybackBridge.isPendingTrackDelay
        super.onUpdateNotification(session, keepForeground)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching {
            val player = activePlayer
            if (
                !AmplyPlaybackBridge.isPendingTrackDelay &&
                !AmplyPlaybackBridge.isTransitioningTrack &&
                !AmplyPlaybackBridge.isCrossfadeActive && (
                    player == null ||
                        !player.playWhenReady ||
                        player.mediaItemCount == 0 ||
                        player.playbackState == Player.STATE_ENDED
                    )
            ) {
                cancelCrossfadeInternal(restoreVolume = false)
                clearPreloadedPlayer()
                endTransitionLock()
                stopVolumeWatchdog()
                releaseLocks()
                player?.playWhenReady = false
                stopSelf()
            }
        }.onFailure { err ->
            Log.e(TAG, "Error in onTaskRemoved", err)
            cancelCrossfadeInternal(restoreVolume = false)
            clearPreloadedPlayer()
            endTransitionLock()
            stopVolumeWatchdog()
            releaseLocks()
            stopSelf()
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onDestroy() {
        AmplyPlaybackBridge.onLikeStateChanged = null
        AmplyPlaybackBridge.onPrepareNext = null
        AmplyPlaybackBridge.onCrossfadeTo = null
        AmplyPlaybackBridge.onPlayPreloadedIfReady = null
        AmplyPlaybackBridge.onCancelCrossfade = null
        AmplyPlaybackBridge.onPendingTrackDelayChanged = null
        AmplyPlaybackBridge.onTransitioningChanged = null
        AmplyPlaybackBridge.onRepeatModeChanged = null
        AmplyPlaybackBridge.onShuffleModeChanged = null
        AmplyPlaybackBridge.isPendingTrackDelay = false
        AmplyPlaybackBridge.isTransitioningTrack = false
        transitionTimeoutJob?.cancel()
        transitionTimeoutJob = null
        cancelCrossfadeInternal(restoreVolume = false)
        clearPreloadedPlayer()
        stopVolumeWatchdog()
        releaseLocks()
        serviceScope.cancel()
        releaseArtworkLoader?.invoke()
        releaseArtworkLoader = null
        try {
            mediaSession?.release()
            activePlayer?.let {
                it.removeListener(activePlayerListener)
                it.release()
            }
        } catch (err: Exception) {
            Log.e(TAG, "Error releasing MediaSession", err)
        } finally {
            activePlayer = null
            mediaSession = null
        }
        super.onDestroy()
    }

    private companion object {
        const val TAG = "AmplyPlaybackService"
        const val MAX_WAKE_LOCK_MS = 4 * 60 * 60 * 1000L
        const val MAX_TRANSITION_LOCK_MS = 90_000L
        const val MIN_LOADABLE_RETRY_COUNT = 5
    }
}

@UnstableApi
private class AmplyArtworkBitmapLoader(
    private val context: Context
) : BitmapLoader {

    private val maxSizePx = 512
    private val executor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "amply-media-artwork").apply { isDaemon = true }
    }
    private val cache = LruCache<String, Bitmap>(16)
    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
    private val sizeRegex = Regex("""-(large|t500x500|t300x300|t200x200|small|mini|badge|tiny)(?=\.[a-zA-Z]+(\?|$))""")

    override fun supportsMimeType(mimeType: String): Boolean {
        val lower = mimeType.lowercase()
        return lower.startsWith("image/")
    }

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        executor.execute {
            runCatching {
                decodeSampled(data) ?: throw IOException("Unable to decode artwork bytes")
            }.onSuccess { bmp ->
                future.set(bmp)
            }.onFailure { err ->
                future.setException(err)
            }
        }
        return future
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        val key = uri.toString()
        synchronized(cache) {
            cache.get(key)?.takeIf { !it.isRecycled }?.let { cached ->
                future.set(cached)
                return future
            }
        }
        executor.execute {
            runCatching {
                val bitmap = when (uri.scheme?.lowercase()) {
                    "content", "file" -> {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IOException("Cannot open artwork stream for $uri")
                        decodeSampled(bytes) ?: throw IOException("Invalid local artwork for $uri")
                    }
                    else -> fetchHttpArtwork(key)
                }
                synchronized(cache) {
                    cache.put(key, bitmap)
                }
                bitmap
            }.onSuccess { bmp ->
                future.set(bmp)
            }.onFailure { err ->
                future.setException(err)
            }
        }
        return future
    }

    private fun fetchHttpArtwork(rawUrl: String): Bitmap {
        val clean = if (rawUrl.startsWith("http://", ignoreCase = true) && rawUrl.contains("sndcdn.com", ignoreCase = true)) {
            "https://" + rawUrl.substringAfter("://")
        } else {
            rawUrl
        }
        val candidates = if (sizeRegex.containsMatchIn(clean)) {
            listOf("-t500x500", "-t300x300", "-large")
                .map { suffix -> clean.replace(sizeRegex, suffix) }
                .plus(clean)
                .distinct()
        } else {
            listOf(clean)
        }
        var lastError: Throwable? = null
        for (url in candidates) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", AmplyClientIdProvider.DEFAULT_UA)
                    .header("Origin", "https://soundcloud.com")
                    .header("Referer", "https://soundcloud.com/")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code} for artwork")
                    }
                    val body = response.body ?: throw IOException("Empty artwork response")
                    val bytes = body.bytes()
                    val decoded = decodeSampled(bytes) ?: throw IOException("Failed to decode artwork")
                    return decoded
                }
            } catch (err: Throwable) {
                lastError = err
            }
        }
        throw lastError ?: IOException("Artwork unavailable")
    }

    private fun decodeSampled(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val outW = bounds.outWidth
        val outH = bounds.outHeight
        if (outW <= 0 || outH <= 0) return null
        var sample = 1
        while ((outW / sample) > maxSizePx * 2 || (outH / sample) > maxSizePx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val maxDim = maxOf(decoded.width, decoded.height)
        if (maxDim <= maxSizePx) return decoded
        val scale = maxSizePx.toFloat() / maxDim.toFloat()
        val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    fun release() {
        executor.shutdownNow()
        synchronized(cache) {
            cache.evictAll()
        }
    }
}
