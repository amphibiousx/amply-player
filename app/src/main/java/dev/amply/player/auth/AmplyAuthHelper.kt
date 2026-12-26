package dev.amply.player.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebViewDatabase
import androidx.browser.customtabs.CustomTabsIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object AmplyAuthHelper {
    const val WEB_AUTH_URL = "https://secure.soundcloud.com/web-auth"
    const val TOKEN_URL = "https://secure.soundcloud.com/oauth/token"
    const val CALLBACK_SCHEME = "amply"
    const val CALLBACK_HOST = "auth"
    const val CALLBACK_OAUTH_HOST = "oauth"
    const val CALLBACK_OAUTH_PATH = "/callback"
    const val REDIRECT_URI = "$CALLBACK_SCHEME://$CALLBACK_OAUTH_HOST$CALLBACK_OAUTH_PATH"

    data class OAuthTokenResult(
        val accessToken: String,
        val refreshToken: String? = null
    )

    private val oauthHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    val SOUNDCLOUD_COOKIE_ORIGINS = listOf(
        "https://soundcloud.com",
        "https://m.soundcloud.com",
        "https://www.soundcloud.com",
        "https://secure.soundcloud.com",
        "https://api-v2.soundcloud.com",
        "https://auth.soundcloud.com"
    )

    /**
     * Launches an external OAuth flow in Chrome Custom Tabs with a standard browser User-Agent, falling back to ACTION_VIEW if Custom Tabs is unavailable.
     * Returns true if an external browser activity was started.
     */
    fun openExternalAuth(context: Context, url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        try {
            val customTabs = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabs.launchUrl(context, uri)
            return true
        } catch (_: Exception) {
            // Fall through to ACTION_VIEW
        }
        return runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Mirrors a callback oauth_token into Android WebView CookieManager so SoundCloud pages and
     * the hidden write bridge share the session acquired in Custom Tabs / external browser.
     */
    fun persistTokenToCookieManager(token: String?) {
        val clean = token?.trim()?.trim('"').orEmpty()
        if (clean.isEmpty() || clean.equals("deleted", ignoreCase = true)) return
        runCatching {
            val cm = CookieManager.getInstance()
            val scoped = "oauth_token=$clean; Domain=.soundcloud.com; Path=/; Secure"
            SOUNDCLOUD_COOKIE_ORIGINS.forEach { origin ->
                cm.setCookie(origin, scoped)
            }
            cm.setCookie(".soundcloud.com", scoped)
            cm.flush()
        }
    }

    fun openSoundCloudInBrowser(context: Context, url: String = "https://soundcloud.com/discover") {
        openExternalAuth(context, url)
    }

    fun isAuthCallback(uri: Uri?): Boolean {
        if (uri == null) return false
        if (!uri.scheme.equals(CALLBACK_SCHEME, ignoreCase = true)) return false
        val host = uri.host.orEmpty()
        if (host.equals(CALLBACK_HOST, ignoreCase = true)) return true
        return host.equals(CALLBACK_OAUTH_HOST, ignoreCase = true) &&
            uri.path.orEmpty().startsWith(CALLBACK_OAUTH_PATH)
    }

    fun extractAuthCodeFromCallback(uri: Uri?): String? {
        if (uri == null) return null
        val queryCode = uri.getQueryParameter("code")?.trim()
        if (!queryCode.isNullOrBlank()) return queryCode
        val fragment = uri.fragment.orEmpty()
        if (fragment.isBlank()) return null
        return fragment.split("&")
            .map { it.trim() }
            .firstOrNull { it.startsWith("code=") }
            ?.substringAfter("=")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    /**
     * Exchanges an authorization_code from the `amply://oauth/callback?code=...` deep link
     * using SoundCloud's OAuth token endpoint (mirroring Resona's AuthRepository).
     */
    suspend fun exchangeCodeForToken(
        code: String,
        clientId: String,
        redirectUri: String = REDIRECT_URI
    ): Result<OAuthTokenResult> = withContext(Dispatchers.IO) {
        runCatching {
            val body = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("client_id", clientId)
                .add("redirect_uri", redirectUri)
                .add("code", code)
                .build()
            val request = Request.Builder()
                .url(TOKEN_URL)
                .post(body)
                .build()
            val raw = oauthHttpClient.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Ошибка обмена кода SoundCloud (${resp.code})")
                }
                text
            }
            val json = JSONObject(raw)
            val accessToken = json.optString("access_token")
                .ifBlank { json.optString("oauth_token") }
                .trim()
            if (accessToken.isBlank()) {
                error("Ответ SoundCloud не содержит access_token")
            }
            val refreshToken = json.optString("refresh_token").trim().takeIf { it.isNotBlank() }
            OAuthTokenResult(accessToken = accessToken, refreshToken = refreshToken)
        }
    }

    fun readSoundCloudCookies(): String {
        val cm = CookieManager.getInstance()
        runCatching { cm.flush() }
        val merged = linkedMapOf<String, String>()
        listOf(
            "https://api-v2.soundcloud.com",
            "https://auth.soundcloud.com",
            "https://secure.soundcloud.com",
            "https://m.soundcloud.com",
            "https://www.soundcloud.com",
            "https://soundcloud.com"
        ).forEach { domain ->
            val raw = runCatching { cm.getCookie(domain) }.getOrNull().orEmpty()
            raw.split(";").forEach { part ->
                val trimmed = part.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    val key = trimmed.substring(0, eq).trim()
                    val value = trimmed.substring(eq + 1).trim()
                    val isDeleted = value.isEmpty() || value.equals("deleted", ignoreCase = true) || value == "\"\""
                    if (!isDeleted || key !in merged) {
                        merged[key] = value
                    }
                }
            }
        }
        return merged.entries
            .filter { (_, v) -> v.isNotEmpty() && !v.equals("deleted", ignoreCase = true) && v != "\"\"" }
            .joinToString("; ") { (k, v) -> "$k=$v" }
    }

    fun extractTokenFromCookies(rawCookies: String?): String? {
        if (rawCookies.isNullOrBlank()) return null
        return rawCookies.split(";")
            .map { it.trim() }
            .filter { it.startsWith("oauth_token=") }
            .map { it.substringAfter("oauth_token=").trim().trim('"') }
            .lastOrNull { it.isNotEmpty() && !it.equals("deleted", ignoreCase = true) }
    }

    fun hasValidOAuthCookie(rawCookies: String?): Boolean =
        !extractTokenFromCookies(rawCookies).isNullOrBlank()

    fun extractTokenFromCallback(uri: Uri?): String? {
        if (uri == null) return null
        val queryToken = uri.getQueryParameter("oauth_token")
            ?: uri.getQueryParameter("access_token")
            ?: uri.getQueryParameter("token")
        if (!queryToken.isNullOrBlank() && !queryToken.equals("deleted", ignoreCase = true)) {
            return queryToken.trim()
        }
        val fragment = uri.fragment.orEmpty()
        if (fragment.isBlank()) return null
        return fragment.split("&")
            .map { it.trim() }
            .firstOrNull {
                it.startsWith("oauth_token=") ||
                    it.startsWith("access_token=") ||
                    it.startsWith("token=")
            }
            ?.substringAfter("=")
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("deleted", ignoreCase = true) }
    }

    fun combineSessionCookies(callbackUri: Uri?): String {
        val base = readSoundCloudCookies()
        val token = extractTokenFromCallback(callbackUri)
        if (token.isNullOrBlank()) return base
        if (hasValidOAuthCookie(base)) return base
        return if (base.isBlank()) "oauth_token=$token" else "$base; oauth_token=$token"
    }

    fun mergeCookieStrings(baseCookies: String, extraCookies: String): String {
        val merged = linkedMapOf<String, String>()
        listOf(baseCookies, extraCookies).forEach { raw ->
            raw.split(";").forEach { part ->
                val trimmed = part.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    val key = trimmed.substring(0, eq).trim()
                    val value = trimmed.substring(eq + 1).trim()
                    val isDeleted = value.isEmpty() || value.equals("deleted", ignoreCase = true) || value == "\"\""
                    if (!isDeleted || key !in merged) {
                        merged[key] = value
                    }
                }
            }
        }
        return merged.entries
            .filter { (_, v) -> v.isNotEmpty() && !v.equals("deleted", ignoreCase = true) && v != "\"\"" }
            .joinToString("; ") { (k, v) -> "$k=$v" }
    }

    fun isSoundCloudCallbackUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        if (lower.startsWith("$CALLBACK_SCHEME://$CALLBACK_HOST")) return true
        // Match only genuine SoundCloud OAuth callback paths so intermediate
        // secure.soundcloud.com/web-auth pages never trigger premature polling or reloads.
        return lower.contains("soundcloud.com") && (
            lower.contains("/signin/callback") ||
                lower.contains("/oauth/callback") ||
                lower.contains("/auth/callback")
            )
    }

    /**
     * Fully clears SoundCloud and WebView session state (cookies across all SoundCloud origins,
     * session cookies, WebStorage, and WebView form/HTTP auth data) before invoking [onCleared]
     * on the main thread.
     */
    fun clearSoundCloudWebSession(context: Context, onCleared: () -> Unit) {
        val mainHandler = Handler(Looper.getMainLooper())
        val runClear: () -> Unit = {
            val done = AtomicBoolean(false)
            val finishOnce = {
                if (done.compareAndSet(false, true)) {
                    runCatching { CookieManager.getInstance().flush() }
                    mainHandler.post { onCleared() }
                }
            }

            runCatching {
                WebStorage.getInstance().deleteAllData()
            }
            runCatching {
                val db = WebViewDatabase.getInstance(context)
                @Suppress("DEPRECATION")
                db.clearFormData()
                @Suppress("DEPRECATION")
                db.clearHttpAuthUsernamePassword()
            }

            val cm = runCatching { CookieManager.getInstance() }.getOrNull()
            if (cm == null) {
                finishOnce()
            } else {
                // Single clean Chromium wipe without competing Max-Age=0 tombstones that could
                // race with fresh _soundcloud_session / OAuth state cookies on the next login.
                mainHandler.postDelayed({ finishOnce() }, 2_000L)
                runCatching {
                    cm.removeAllCookies { _ -> finishOnce() }
                }.onFailure {
                    finishOnce()
                }
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            runClear()
        } else {
            mainHandler.post(runClear)
        }
    }
}
