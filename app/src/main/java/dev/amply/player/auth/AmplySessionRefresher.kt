package dev.amply.player.auth

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Two-stage single-flight SoundCloud session refresher:
 * 1) `refresh_token` exchange (if stored or present in cookies)
 * 2) live WebView CookieManager / soundcloud.com hydration recovery
 * 3) verification against `GET /me`
 *
 * Protected by Mutex + per-token 30s cooldown after failure so parallel 401s never storm the API.
 * Calls [AmplySessionStore.expireIfCurrent] ONLY on confirmed account rejection (HTTP 401/403 from `/me`).
 */
class AmplySessionRefresher(
    private val sessionStore: AmplySessionStore,
    private val clientIdProvider: AmplyClientIdProvider,
    private val verifyMe: suspend (token: String, cookies: String?) -> Result<Long>
) {
    sealed class RefreshResult {
        data class Refreshed(
            val oauthToken: String,
            val refreshToken: String,
            val rawCookies: String,
            val userId: Long
        ) : RefreshResult()

        data class NetworkError(val message: String) : RefreshResult()
        data class Expired(val message: String) : RefreshResult()
        data object Cooldown : RefreshResult()
    }

    private val mutex = Mutex()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var lastFailedToken: String? = null

    @Volatile
    private var lastFailedAtMs: Long = 0L

    suspend fun refresh(
        force: Boolean = false,
        rejectedToken: String? = null,
        accountRejected: Boolean = false
    ): RefreshResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val stored = sessionStore.load()
            val currentToken = stored?.oauthToken
            if (currentToken != null && !rejectedToken.isNullOrBlank() && currentToken != rejectedToken) {
                // Another request already refreshed the token concurrently.
                return@withLock RefreshResult.Refreshed(
                    oauthToken = currentToken,
                    refreshToken = stored.refreshToken,
                    rawCookies = stored.rawCookies,
                    userId = stored.userId
                )
            }

            val now = System.currentTimeMillis()
            val targetToken = rejectedToken?.takeIf { it.isNotBlank() } ?: currentToken.orEmpty()
            if (!force && targetToken.isNotBlank() && lastFailedToken == targetToken && now - lastFailedAtMs < COOLDOWN_MS) {
                return@withLock RefreshResult.Cooldown
            }

            var lastNetworkError: String? = null
            var oauthStageSucceeded = false

            // Stage 1: refresh_token exchange when present.
            val refreshToken = stored?.refreshToken?.takeIf { it.isNotBlank() }
            if (refreshToken != null) {
                val clientId = runCatching { clientIdProvider.get() }.getOrDefault("")
                if (clientId.isNotBlank()) {
                    val tokenRes = runCatchingCancellable { exchangeRefreshToken(refreshToken, clientId) }
                    val exchanged = tokenRes.getOrNull()
                    if (exchanged != null) {
                        val (newAccess, newRefresh, setCookies) = exchanged
                        val verify = verifyMe(newAccess, stored.rawCookies)
                        verify.onSuccess { uid ->
                            val finalUid = uid.takeIf { it > 0L } ?: stored.userId
                            val savedAccess = sessionStore.saveRefreshedSession(
                                rejectedToken = targetToken,
                                newAccessToken = newAccess,
                                newRefreshToken = newRefresh,
                                userId = finalUid,
                                setCookies = setCookies,
                                fallbackCookies = stored.rawCookies
                            ) ?: newAccess
                            lastFailedToken = null
                            Log.i(TAG, "Stage 1 refresh_token succeeded (uid=$finalUid)")
                            return@withLock RefreshResult.Refreshed(
                                oauthToken = savedAccess,
                                refreshToken = newRefresh,
                                rawCookies = sessionStore.webCookies.orEmpty(),
                                userId = finalUid
                            )
                        }.onFailure { err ->
                            if (isAuthCode(err.message)) {
                                oauthStageSucceeded = true
                            } else {
                                lastNetworkError = err.message
                            }
                        }
                    } else {
                        val err = tokenRes.exceptionOrNull()
                        Log.w(TAG, "Stage 1 refresh_token failed: ${err?.message}")
                        if (err is InvalidGrantException) {
                            oauthStageSucceeded = true
                        } else if (err != null) {
                            lastNetworkError = err.message
                        }
                    }
                }
            } else {
                // No refresh_token configured; proceed directly to Stage 2 web-session check.
                oauthStageSucceeded = true
            }

            // Stage 2: live WebView cookies recovery.
            val liveCookies = runCatching { AmplyAuthHelper.readSoundCloudCookies() }.getOrDefault("")
            val liveToken = AmplyAuthHelper.extractTokenFromCookies(liveCookies)
            val candidateToken = liveToken?.takeIf { it.isNotBlank() } ?: stored?.oauthToken
            val candidateCookies = liveCookies.ifBlank { stored?.rawCookies.orEmpty() }

            if (!candidateToken.isNullOrBlank()) {
                val verify = verifyMe(candidateToken, candidateCookies)
                verify.onSuccess { uid ->
                    val finalUid = uid.takeIf { it > 0L } ?: (stored?.userId ?: 0L)
                    val refreshTok = stored?.refreshToken.orEmpty()
                    val savedAccess = sessionStore.saveRefreshedSession(
                        rejectedToken = targetToken,
                        newAccessToken = candidateToken,
                        newRefreshToken = refreshTok,
                        userId = finalUid,
                        fallbackCookies = candidateCookies
                    ) ?: candidateToken
                    lastFailedToken = null
                    Log.i(TAG, "Stage 2 web-session/cookie verification succeeded (uid=$finalUid)")
                    return@withLock RefreshResult.Refreshed(
                        oauthToken = savedAccess,
                        refreshToken = refreshTok,
                        rawCookies = sessionStore.webCookies.orEmpty(),
                        userId = finalUid
                    )
                }.onFailure { err ->
                    if (!isAuthCode(err.message)) {
                        lastFailedToken = targetToken
                        lastFailedAtMs = System.currentTimeMillis()
                        return@withLock RefreshResult.NetworkError(
                            err.message ?: lastNetworkError ?: "Нет связи с SoundCloud"
                        )
                    }
                    // Verified HTTP 401/403 from /me -> confirmed account rejection.
                    if (oauthStageSucceeded || accountRejected) {
                        sessionStore.expireIfCurrent(targetToken)
                        lastFailedToken = targetToken
                        lastFailedAtMs = System.currentTimeMillis()
                        return@withLock RefreshResult.Expired(
                            "Сессия SoundCloud истекла — перезайдите в браузере"
                        )
                    }
                }
            }

            lastFailedToken = targetToken
            lastFailedAtMs = System.currentTimeMillis()

            val networkErr = lastNetworkError
            if (networkErr != null) {
                RefreshResult.NetworkError(networkErr)
            } else {
                if (accountRejected && targetToken.isNotBlank()) {
                    sessionStore.expireIfCurrent(targetToken)
                }
                RefreshResult.Expired("Сессия SoundCloud истекла — перезайдите в браузере")
            }
        }
    }

    private class InvalidGrantException(message: String) : IllegalStateException(message)

    private data class ExchangeResult(
        val accessToken: String,
        val refreshToken: String,
        val setCookies: List<String>
    )

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (c: CancellationException) {
        throw c
    } catch (t: Throwable) {
        Result.failure(t)
    }

    private fun exchangeRefreshToken(refreshToken: String, clientId: String): ExchangeResult {
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("client_id", clientId)
            .add("refresh_token", refreshToken)
            .build()
        val endpoints = listOf(
            "https://secure.soundcloud.com/oauth/token",
            "https://api.soundcloud.com/oauth2/token"
        )
        var lastMsg = "HTTP error"
        var sawInvalidGrant = false
        for (url in endpoints) {
            val req = Request.Builder()
                .url(url)
                .post(form)
                .header("User-Agent", AmplyClientIdProvider.DEFAULT_UA)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful && body.isNotBlank()) {
                    val json = JSONObject(body)
                    val access = json.optString("access_token", "").trim()
                    val nextRefresh = json.optString("refresh_token", refreshToken).trim().ifBlank { refreshToken }
                    if (access.isNotEmpty() && access != "null") {
                        return ExchangeResult(
                            accessToken = access,
                            refreshToken = nextRefresh,
                            setCookies = response.headers("Set-Cookie")
                        )
                    }
                }
                if (response.code == 400 && body.contains("invalid_grant")) {
                    sawInvalidGrant = true
                }
                lastMsg = "HTTP ${response.code}"
            }
        }
        if (sawInvalidGrant) {
            throw InvalidGrantException("invalid_grant")
        }
        throw IllegalStateException("Refresh token rejected ($lastMsg)")
    }

    private fun isAuthCode(msg: String?): Boolean {
        val s = msg.orEmpty()
        return s.contains("401") || s.contains("403") || s.contains("недействительна")
    }

    companion object {
        private const val TAG = "AmplySessionRefresher"
        private const val COOLDOWN_MS = 30_000L
    }
}
