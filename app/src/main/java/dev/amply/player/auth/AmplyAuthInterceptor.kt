package dev.amply.player.auth

import android.util.Log
import dev.amply.player.data.AmplyDataDomeChallenge
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.util.UUID

/**
 * Separates public client_id requests from authenticated user-session requests:
 * - On 403 DataDome challenge-delivery response, notifies [onDataDomeDetected] non-blockingly
 *   and returns the 403 immediately — NEVER suspends requests waiting for a captcha sheet and
 *   NEVER runs parallel retries against the WebView write bridge.
 * - On 401/403, refreshes client_id first and retries once if a newer id was obtained.
 * - On 401 for an authenticated request, runs single-flight session refresh via [onRefreshSessionBlocking].
 * - On 401 for a public GET sent with token/cookies, retries anonymously (stripping Authorization & Cookie).
 */
class AmplyAuthInterceptor(
    private val clientIdProvider: AmplyClientIdProvider,
    private val onRefreshSessionBlocking: ((rejectedToken: String, clientId: String, accountRejected: Boolean) -> String?)? = null,
    private val onDataDomeDetected: ((challengeUrl: String, isWrite: Boolean) -> Unit)? = null,
    private val onWriteOutcome: ((code: Int, body: String?, afterSolve: Boolean) -> Unit)? = null
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val host = original.url.host.lowercase()
        if (!isSoundCloudHost(host)) {
            return chain.proceed(original)
        }

        val isWrite = !original.method.equals("GET", ignoreCase = true)
        val initialClientId = original.url.queryParameter("client_id")
            ?.takeIf { it.isNotBlank() }
            ?: runCatching { clientIdProvider.getBlocking(forceRefresh = false) }.getOrDefault("")
        val initialToken = original.header("Authorization")
            ?.removePrefix("OAuth ")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val hadCookies = !original.header("Cookie").isNullOrBlank()

        var response = chain.proceed(
            original.newBuilder()
                .apply {
                    if (initialClientId.isNotBlank()) {
                        url(replaceClientId(original.url, initialClientId))
                        header("X-SoundCloud-Client", initialClientId)
                    }
                    if (original.header("X-Client-UUID").isNullOrBlank()) {
                        header("X-Client-UUID", UUID.randomUUID().toString())
                    }
                }
                .build()
        )

        if (isWrite && response.isSuccessful) {
            onWriteOutcome?.invoke(response.code, null, false)
        }

        // 1. Non-blocking DataDome detection on 403: never hang or trigger parallel retries.
        if (response.code == 403) {
            val peekBody = runCatching { response.peekBody(64 * 1024L).string() }.getOrNull()
            val challengeUrl = AmplyDataDomeChallenge.challengeUrl(response.code, peekBody)
            if (challengeUrl != null) {
                Log.w(TAG, "DataDome 403 detected on ${original.url.encodedPath} (isWrite=$isWrite); returning without modal wait")
                val notifyFn = onDataDomeDetected
                if (notifyFn != null) {
                    runCatching { notifyFn(challengeUrl, isWrite) }
                }
                if (isWrite) {
                    onWriteOutcome?.invoke(response.code, peekBody, false)
                }
                return response
            }
        }

        var activeClientId = initialClientId
        var activeToken = initialToken

        // 2. On 401/403, refresh client_id first and retry if it actually changed.
        if (response.code == 401 || response.code == 403) {
            val freshClientId = runCatching { clientIdProvider.getBlocking(forceRefresh = true) }.getOrNull()
            if (!freshClientId.isNullOrBlank() && freshClientId != activeClientId) {
                response.close()
                activeClientId = freshClientId
                val retried = original.newBuilder()
                    .url(replaceClientId(original.url, activeClientId))
                    .header("X-SoundCloud-Client", activeClientId)
                    .build()
                response = chain.proceed(retried)
            }
        }

        // 3. On 401 with an authenticated token, try single-flight session refresh once.
        val isAccountCheck = host == "api-v2.soundcloud.com" &&
            original.method.equals("GET", ignoreCase = true) &&
            original.url.encodedPath == "/me"
        val alreadyRetried = original.header(HEADER_RETRIED) == "1"
        val refreshFn = onRefreshSessionBlocking
        if (response.code == 401 && activeToken != null && !alreadyRetried && refreshFn != null) {
            val freshToken = runCatching {
                refreshFn(activeToken, activeClientId, isAccountCheck)
            }.getOrNull()
            if (!freshToken.isNullOrBlank() && freshToken != activeToken) {
                response.close()
                activeToken = freshToken
                val retried = original.newBuilder()
                    .apply {
                        if (activeClientId.isNotBlank()) {
                            url(replaceClientId(original.url, activeClientId))
                            header("X-SoundCloud-Client", activeClientId)
                        }
                    }
                    .header("Authorization", "OAuth $freshToken")
                    .header(HEADER_RETRIED, "1")
                    .build()
                response = chain.proceed(retried)
            }
        }

        // 4. Public GET sent with user token/cookies that still returned 401 -> retry anonymously.
        if (response.code == 401 &&
            original.method.equals("GET", ignoreCase = true) &&
            isPublicRead(original.url) &&
            (activeToken != null || hadCookies)
        ) {
            response.close()
            val anonReq = original.newBuilder()
                .apply {
                    if (activeClientId.isNotBlank()) {
                        url(replaceClientId(original.url, activeClientId))
                        header("X-SoundCloud-Client", activeClientId)
                    }
                }
                .removeHeader("Authorization")
                .removeHeader("Cookie")
                .build()
            response = chain.proceed(anonReq)
            Log.i(TAG, "Public GET ${original.url.encodedPath}: anonymous retry returned ${response.code}")
        }

        return response
    }

    private fun isSoundCloudHost(host: String): Boolean =
        host == "soundcloud.com" || host.endsWith(".soundcloud.com")

    private fun isPublicRead(url: HttpUrl): Boolean {
        val path = url.encodedPath
        return path.startsWith("/search/") ||
            path.startsWith("/tracks/") ||
            path.startsWith("/media/") ||
            path == "/resolve" ||
            path == "/charts" ||
            PUBLIC_PROFILE_PATH.matches(path)
    }

    private fun replaceClientId(url: HttpUrl, clientId: String): HttpUrl =
        url.newBuilder()
            .removeAllQueryParameters("client_id")
            .addQueryParameter("client_id", clientId)
            .build()

    companion object {
        private const val TAG = "AmplyAuthInterceptor"
        private const val HEADER_RETRIED = "X-Amply-Auth-Retried"
        private val PUBLIC_PROFILE_PATH = Regex(
            "/(?:users/(?:soundcloud:users:)?[0-9]+(?:/(?:tracks|toptracks|albums|playlists_without_albums|relatedartists|followers|followings|likes|track_likes))?" +
                "|playlists/(?:soundcloud:playlists:)?[0-9]+(?:/tracks)?|stream/users/[0-9]+/reposts)/?"
        )
    }
}
