package dev.amply.player.auth

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Manages SoundCloud public API client_id independently from any user OAuth session.
 *
 * - Persists the last working client_id in SharedPreferences across restarts.
 * - Uses __sc_hydration apiClient extraction first, then JS asset bundle scanning as fallback.
 * - Applies separate cooldown intervals for successful vs failed refreshes to prevent request storms.
 */
class AmplyClientIdProvider(
    private val userAgent: String = DEFAULT_UA
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val mutex = Mutex()

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var cachedClientId: String? = null

    @Volatile
    private var lastRefreshAttemptMs: Long = 0L

    @Volatile
    private var lastRefreshSucceeded: Boolean = false

    fun attachPrefs(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        if (cachedClientId.isNullOrBlank()) {
            sp.getString(KEY_CLIENT_ID, null)?.takeIf { it.matches(VALID_ID_REGEX) }?.let {
                cachedClientId = it
            }
        }
    }

    fun peek(): String? = cachedClientId
        ?: prefs?.getString(KEY_CLIENT_ID, null)?.takeIf { it.matches(VALID_ID_REGEX) }

    fun invalidate() {
        cachedClientId = null
        lastRefreshAttemptMs = 0L
        lastRefreshSucceeded = false
        prefs?.edit()?.remove(KEY_CLIENT_ID)?.apply()
    }

    suspend fun get(forceRefresh: Boolean = false): String = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            peek()?.let { return@withContext it }
        }
        mutex.withLock {
            val now = System.currentTimeMillis()
            val interval = if (lastRefreshSucceeded) SUCCESS_COOLDOWN_MS else FAILURE_COOLDOWN_MS
            if (!forceRefresh && peek() != null) {
                return@withLock peek()!!
            }
            if (forceRefresh && lastRefreshAttemptMs != 0L && now - lastRefreshAttemptMs < interval) {
                peek()?.let { return@withLock it }
            }
            lastRefreshAttemptMs = now
            lastRefreshSucceeded = false
            val resolved = fetchFreshClientId()
            store(resolved)
            lastRefreshSucceeded = true
            resolved
        }
    }

    /**
     * Blocking variant for OkHttp Interceptor / synchronous IO paths.
     */
    fun getBlocking(forceRefresh: Boolean = false): String {
        if (!forceRefresh) {
            peek()?.let { return it }
        }
        synchronized(this) {
            val now = System.currentTimeMillis()
            val interval = if (lastRefreshSucceeded) SUCCESS_COOLDOWN_MS else FAILURE_COOLDOWN_MS
            if (!forceRefresh && peek() != null) {
                return peek()!!
            }
            if (forceRefresh && lastRefreshAttemptMs != 0L && now - lastRefreshAttemptMs < interval) {
                peek()?.let { return it }
            }
            lastRefreshAttemptMs = now
            lastRefreshSucceeded = false
            val resolved = fetchFreshClientId()
            store(resolved)
            lastRefreshSucceeded = true
            return resolved
        }
    }

    private fun store(id: String) {
        cachedClientId = id
        prefs?.edit()?.putString(KEY_CLIENT_ID, id)?.apply()
    }

    private fun fetchString(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/javascript,*/*;q=0.8")
            .header("Cache-Control", "no-cache")
            .header("Origin", "https://soundcloud.com")
            .header("Referer", "https://soundcloud.com/")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} for $url")
            }
            return response.body?.string().orEmpty()
        }
    }

    private fun fetchFreshClientId(): String {
        val homeHtml = fetchString("https://soundcloud.com")

        // 1. Fast path: __sc_hydration apiClient object.
        HYDRATION_CLIENT_ID_REGEX.find(homeHtml)?.groupValues?.getOrNull(1)?.let { found ->
            Log.i(TAG, "Resolved client_id from __sc_hydration")
            return found
        }

        // 2. Fallback: scan latest SoundCloud JS asset bundles.
        val scriptUrls = SCRIPT_URL_REGEX.findAll(homeHtml).map { it.value }.toList().distinct().reversed()
        for (jsUrl in scriptUrls.take(10)) {
            val found = runCatching {
                val js = fetchString(jsUrl)
                CLIENT_ID_REGEX.find(js)?.groupValues?.getOrNull(1)
            }.getOrNull()
            if (!found.isNullOrBlank()) {
                Log.i(TAG, "Resolved client_id from JS bundle")
                return found
            }
        }
        throw IllegalStateException("Не удалось автоматически получить client_id от SoundCloud")
    }

    companion object {
        private const val TAG = "AmplyClientId"
        private const val PREFS_NAME = "amply_sc_client_id"
        private const val KEY_CLIENT_ID = "sc_client_id"
        private const val SUCCESS_COOLDOWN_MS = 5 * 60_000L
        private const val FAILURE_COOLDOWN_MS = 30_000L

        const val DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val VALID_ID_REGEX = Regex("""^[a-zA-Z0-9]{32}$""")
        private val HYDRATION_CLIENT_ID_REGEX =
            Regex(""""hydratable"\s*:\s*"apiClient"[^}]{0,200}"id"\s*:\s*"([a-zA-Z0-9]{32})"""")
        private val SCRIPT_URL_REGEX =
            Regex("""https://a-v2\.sndcdn\.com/assets/[a-zA-Z0-9\-_]+\.js""")
        private val CLIENT_ID_REGEX =
            Regex("""["']?client_id["']?\s*[=:]\s*["']([a-zA-Z0-9]{32})["']""")
    }
}
