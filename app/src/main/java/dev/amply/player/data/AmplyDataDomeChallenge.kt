package dev.amply.player.data

import android.os.SystemClock
import android.util.Log
import android.webkit.CookieManager
import androidx.core.net.toUri
import dev.amply.player.auth.AmplySessionStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

data class AmplyPendingChallenge(val url: String, val hardBlock: Boolean)

enum class AmplyReadOnlyReason { CHECK_LOOP, BLOCKED }

/**
 * Coordinates DataDome (`captcha-delivery.com`) state WITHOUT auto-opening modal captcha sheets
 * from background requests or likes:
 * - [autoSheetEnabled] defaults to `false` so background OkHttp/WebView calls never suspend or pop UI.
 * - [reportChallenge] immediately transitions writes into an explicit read-only state (`BLOCKED`
 *   for `t=bv`, `CHECK_LOOP` otherwise / after recovery), keeping operations safely queued locally.
 * - [onPassed] writes any manually obtained `datadome=` cookie across `.soundcloud.com`,
 *   `https://soundcloud.com`, and `https://api-v2.soundcloud.com`, and marks recovery attempted so
 *   a repeat `403` locks firmly into `CHECK_LOOP` without looping.
 */
class AmplyDataDomeChallenge(
    private val sessionStore: AmplySessionStore,
    @Volatile var autoSheetEnabled: Boolean = false
) {
    private val _pending = MutableStateFlow<AmplyPendingChallenge?>(null)
    val pending: StateFlow<AmplyPendingChallenge?> = _pending.asStateFlow()

    private val _readOnly = MutableStateFlow<AmplyReadOnlyReason?>(null)
    val readOnly: StateFlow<AmplyReadOnlyReason?> = _readOnly.asStateFlow()

    private val lock = Any()
    private var result: CompletableDeferred<Boolean>? = null
    private var dismissedAtElapsedMs: Long = 0L

    @Volatile
    private var lastChallengeUrl: String? = null

    @Volatile
    private var recoveryAttempted: Boolean = false

    fun peekLastChallengeUrl(): String? = lastChallengeUrl

    /**
     * Non-blocking transition into read-only mode when a write hits 403/captcha-delivery.
     * Never suspends and never opens a modal sheet automatically.
     */
    fun reportChallenge(url: String, afterRecovery: Boolean = false) {
        synchronized(lock) {
            lastChallengeUrl = url
            val hardBlock = isHardBlock(url)
            val nextReason = when {
                hardBlock -> AmplyReadOnlyReason.BLOCKED
                afterRecovery || recoveryAttempted -> AmplyReadOnlyReason.CHECK_LOOP
                else -> AmplyReadOnlyReason.CHECK_LOOP
            }
            _readOnly.value = nextReason
            Log.w(
                TAG,
                "DataDome challenge reported (hardBlock=$hardBlock, afterRecovery=$afterRecovery, reason=$nextReason): ${url.take(120)}"
            )
        }
    }

    /**
     * Only opens the interactive sheet when [autoSheetEnabled] is explicitly enabled by the user.
     * Otherwise immediately records read-only state and returns `false` with zero blocking.
     */
    suspend fun solve(url: String): Boolean {
        if (!autoSheetEnabled) {
            reportChallenge(url, afterRecovery = recoveryAttempted)
            return false
        }
        val deferred = synchronized(lock) {
            if (recoveryAttempted) {
                _readOnly.value = AmplyReadOnlyReason.CHECK_LOOP
                return false
            }
            if (SystemClock.elapsedRealtime() - dismissedAtElapsedMs < DISMISS_COOLDOWN_MS) {
                return false
            }
            result?.takeIf { it.isActive } ?: CompletableDeferred<Boolean>().also {
                result = it
                lastChallengeUrl = url
                val hardBlock = isHardBlock(url)
                if (hardBlock) {
                    _readOnly.value = AmplyReadOnlyReason.BLOCKED
                }
                _pending.value = AmplyPendingChallenge(url = url, hardBlock = hardBlock)
                Log.w(TAG, "Manual DataDome challenge shown (hardBlock=$hardBlock): ${url.take(120)}")
            }
        }
        val passed = withTimeoutOrNull(WAIT_TIMEOUT_MS) { deferred.await() } ?: false
        synchronized(lock) {
            if (result === deferred && deferred.isActive) {
                deferred.complete(false)
                _pending.value = null
            }
        }
        return passed
    }

    suspend fun onPassed(cookie: String) {
        val pair = cookie.substringBefore(";").trim()
        if (!pair.startsWith("datadome=")) return
        val domainCookie = if (cookie.contains("Domain=", ignoreCase = true)) {
            cookie
        } else {
            "$pair; Domain=.soundcloud.com; Path=/; Secure"
        }
        withContext(Dispatchers.Main) {
            runCatching {
                CookieManager.getInstance().apply {
                    setCookie("https://soundcloud.com", domainCookie)
                    setCookie("https://api-v2.soundcloud.com", domainCookie)
                    setCookie(".soundcloud.com", domainCookie)
                    flush()
                }
            }
        }
        sessionStore.replaceCookie(pair)
        synchronized(lock) {
            dismissedAtElapsedMs = 0L
            recoveryAttempted = true
        }
        _readOnly.value = null
        Log.i(TAG, "DataDome cookie stored across soundcloud.com / api-v2 / .soundcloud.com")
        finish(true)
    }

    fun recordWrite(code: Int, body: String?, afterSolve: Boolean) {
        when {
            code in 200..299 -> {
                synchronized(lock) { recoveryAttempted = false }
                _readOnly.value = null
            }
            challengeUrl(code, body) != null -> {
                val url = challengeUrl(code, body).orEmpty()
                reportChallenge(url, afterRecovery = afterSolve || recoveryAttempted)
            }
        }
    }

    fun resetReadOnly() {
        synchronized(lock) {
            dismissedAtElapsedMs = 0L
            recoveryAttempted = false
        }
        _readOnly.value = null
    }

    fun onDismissed() {
        synchronized(lock) {
            dismissedAtElapsedMs = SystemClock.elapsedRealtime()
        }
        Log.i(TAG, "DataDome challenge dismissed by user")
        finish(false)
    }

    private fun finish(passed: Boolean) {
        synchronized(lock) {
            result?.complete(passed)
            result = null
            _pending.value = null
        }
    }

    companion object {
        private const val TAG = "AmplyDataDome"
        private const val WAIT_TIMEOUT_MS = 3 * 60_000L
        private const val DISMISS_COOLDOWN_MS = 60_000L

        fun challengeUrl(code: Int, body: String?): String? {
            if (code != 403 || body == null || "captcha-delivery.com" !in body) return null
            return runCatching { JSONObject(body).optString("url") }.getOrNull()
                ?.takeIf { it.startsWith("https://") && "captcha-delivery.com" in it }
        }

        private fun isHardBlock(url: String): Boolean =
            runCatching { url.toUri().getQueryParameter("t") == "bv" }.getOrDefault(false)
    }
}
