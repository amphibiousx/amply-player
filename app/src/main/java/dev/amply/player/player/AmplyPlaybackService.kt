package dev.amply.player.player

import android.app.PendingIntent
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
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
    @Volatile var isCurrentTrackLiked: Boolean = false
    @Volatile var likeActionLabel: String = "Like"
    @Volatile var removeLikeActionLabel: String = "Remove from likes"
    @Volatile var onLikeStateChanged: ((Boolean) -> Unit)? = null

    @Volatile var crossfadeDurationMs: Long = 3_000L
    @Volatile var gaplessEnabled: Boolean = true
    @Volatile var delayBetweenTracksMs: Long = 0L

    @Volatile var onPrepareNext: ((MediaItem) -> Unit)? = null
    @Volatile var onCrossfadeTo: ((MediaItem, Long) -> Boolean)? = null
    @Volatile var onPlayPreloadedIfReady: ((MediaItem) -> Boolean)? = null
    @Volatile var onCancelCrossfade: (() -> Unit)? = null
    @Volatile var onPendingTrackDelayChanged: ((Boolean) -> Unit)? = null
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

    fun updateTransitionSettings(crossfadeMs: Long, gapless: Boolean, delayMs: Long = 0L) {
        crossfadeDurationMs = crossfadeMs.coerceIn(0L, 12_000L)
        gaplessEnabled = gapless
        delayBetweenTracksMs = delayMs.coerceIn(0L, 12_000L)
    }

    fun updatePendingTrackDelay(pending: Boolean) {
        isPendingTrackDelay = pending
        onPendingTrackDelayChanged?.invoke(pending)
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
    private var activePlayer: ExoPlayer? = null
    private var outgoingPlayer: ExoPlayer? = null
    private var standbyPlayer: ExoPlayer? = null
    private var preloadedPlayer: ExoPlayer? = null
    private var preloadedMediaId: String? = null

    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var crossfadeJob: Job? = null
    private var volumeWatchdogJob: Job? = null

    private val toggleLikeCommand = SessionCommand(AmplyPlaybackBridge.ACTION_TOGGLE_LIKE, Bundle.EMPTY)

    private val musicAudioAttributes = AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    private fun shouldHoldLocks(): Boolean {
        val player = activePlayer
        val activePlayback = (
            player != null &&
                player.playWhenReady &&
                player.playbackState != Player.STATE_IDLE &&
                player.playbackState != Player.STATE_ENDED &&
                player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
            )
        return activePlayback || AmplyPlaybackBridge.isCrossfadeActive || AmplyPlaybackBridge.isPendingTrackDelay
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
                wm.createWifiLock(mode, "$packageName:playback_wifi").apply {
                    setReferenceCounted(false)
                }.also { wifiLock = it }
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
                    cancelCrossfadeInternal(restoreVolume = true)
                    break
                }
                if (player.isPlaying && !AmplyPlaybackBridge.isCrossfadeActive && player.volume <= 0.05f) {
                    Log.w(TAG, "Watchdog restored muted active player volume (${player.volume}) -> 1.0")
                    runCatching { player.volume = 1f }
                }
            }
        }
    }

    private fun stopVolumeWatchdog() {
        volumeWatchdogJob?.cancel()
        volumeWatchdogJob = null
    }

    private val activePlayerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                ensureFullVolumeIfNotCrossfading("onIsPlayingChanged")
            }
            updatePowerLocks()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) {
                ensureFullVolumeIfNotCrossfading("onPlayWhenReadyChanged")
            } else {
                cancelCrossfadeInternal(restoreVolume = true)
            }
            updatePowerLocks()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                cancelCrossfadeInternal(restoreVolume = true)
            } else if (playbackState == Player.STATE_READY) {
                ensureFullVolumeIfNotCrossfading("onPlaybackStateChanged(READY)")
            }
            updatePowerLocks()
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
            if (!handledByRecovery) {
                activePlayer?.playWhenReady = false
            }
            updatePowerLocks()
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
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun createExoPlayer(handleAudioFocus: Boolean): ExoPlayer {
        return ExoPlayer.Builder(this)
            .setMediaSourceFactory(createMediaSourceFactory())
            .setAudioAttributes(musicAudioAttributes, handleAudioFocus)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setHandleAudioBecomingNoisy(handleAudioFocus)
            .build()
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
        releaseAuxiliaryPlayer(preloadedPlayer)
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

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun prepareNextInternal(item: MediaItem) {
        if (item.mediaId.isBlank()) return
        if (preloadedMediaId == item.mediaId && preloadedPlayer != null) return
        if (AmplyPlaybackBridge.isCrossfadeActive) return
        clearPreloadedPlayer()
        val preload = createExoPlayer(handleAudioFocus = false)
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

        preloadedPlayer = null
        preloadedMediaId = null
        cancelCrossfadeInternal(restoreVolume = false)

        activePlayer = candidate
        candidate.addListener(activePlayerListener)
        candidate.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ true)
        candidate.setHandleAudioBecomingNoisy(true)
        candidate.volume = 1f
        candidate.play()

        session.player = wrapSessionPlayer(candidate)
        releaseAuxiliaryPlayer(old)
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
            standbyPlayer = next
            var swapped = false
            try {
                val ready = awaitPlayerReady(next, timeoutMs = 6_500L)
                val currentStillAudible = current.playWhenReady &&
                    current.isPlaying &&
                    current.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
                if (!currentStillAudible) {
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
                    updatePowerLocks()
                    return@launch
                }

                // Clamp overlap to remaining time AFTER buffering finishes so old track never ends mid-ramp.
                val liveDur = current.duration.takeIf { it > 0L } ?: 0L
                val liveRemaining = if (liveDur > 0L) (liveDur - current.currentPosition.coerceAtLeast(0L)).coerceAtLeast(0L) else 0L
                val finalFadeMs = if (liveRemaining in 300L until effectiveDurationMs) {
                    liveRemaining
                } else {
                    effectiveDurationMs
                }

                // Promote next BEFORE demoting old so Android never sees an AudioFocus abandonment gap.
                standbyPlayer = null
                outgoingPlayer = current
                activePlayer = next
                swapped = true

                next.addListener(activePlayerListener)
                next.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ true)
                next.setHandleAudioBecomingNoisy(true)
                next.volume = 0f
                next.play()

                current.removeListener(activePlayerListener)
                current.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ false)
                current.setHandleAudioBecomingNoisy(false)

                session.player = wrapSessionPlayer(next)

                val fadeStartMs = SystemClock.elapsedRealtime()
                while (true) {
                    val suppressed = next.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
                    if (suppressed || !next.playWhenReady) {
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

        mediaSession = MediaSession.Builder(this, wrapSessionPlayer(exoPlayer))
            .setSessionActivity(sessionActivityIntent)
            .setCallback(callback)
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
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching {
            val player = activePlayer
            if (
                !AmplyPlaybackBridge.isPendingTrackDelay && (
                    player == null ||
                        !player.playWhenReady ||
                        player.mediaItemCount == 0 ||
                        player.playbackState == Player.STATE_ENDED
                    )
            ) {
                cancelCrossfadeInternal(restoreVolume = false)
                clearPreloadedPlayer()
                stopVolumeWatchdog()
                releaseLocks()
                player?.playWhenReady = false
                stopSelf()
            }
        }.onFailure { err ->
            Log.e(TAG, "Error in onTaskRemoved", err)
            cancelCrossfadeInternal(restoreVolume = false)
            clearPreloadedPlayer()
            stopVolumeWatchdog()
            releaseLocks()
            stopSelf()
        }
    }

    override fun onDestroy() {
        AmplyPlaybackBridge.onLikeStateChanged = null
        AmplyPlaybackBridge.onPrepareNext = null
        AmplyPlaybackBridge.onCrossfadeTo = null
        AmplyPlaybackBridge.onPlayPreloadedIfReady = null
        AmplyPlaybackBridge.onCancelCrossfade = null
        AmplyPlaybackBridge.onPendingTrackDelayChanged = null
        AmplyPlaybackBridge.isPendingTrackDelay = false
        cancelCrossfadeInternal(restoreVolume = false)
        clearPreloadedPlayer()
        stopVolumeWatchdog()
        releaseLocks()
        serviceScope.cancel()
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
    }
}
