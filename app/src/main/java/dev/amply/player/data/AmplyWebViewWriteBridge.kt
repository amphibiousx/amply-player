package dev.amply.player.data

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.net.toUri
import dev.amply.player.auth.AmplyClientIdProvider
import dev.amply.player.auth.AmplySessionStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Runs SoundCloud write operations (likes, unlikes, follows, playlists, spam_warning ack)
 * through a real window-attached hidden WebView's `XMLHttpRequest` (`withCredentials = true`).
 *
 * Fixes applied:
 * - Does NOT wipe CookieManager inside [setWebView] before `restoreSessionAndSync()` runs;
 *   guest cleanup happens explicitly via [clearStaleWebSessionIfGuest].
 * - Writes session cookies (including `oauth_token`) with `Domain=.soundcloud.com; Path=/`
 *   to both `https://soundcloud.com` and `https://api-v2.soundcloud.com` so XHR sends them
 *   cross-subdomain reliably.
 * - Observes [AmplySessionStore.sessionVersion] (not just `isLoggedIn` false->true) so re-login
 *   or account switch always reloads the bridge with fresh cookies.
 * - Never masks DataDome/auth/rate-limit codes and exposes explicit reset of both read-only and
 *   spam cooldown flags for manual retry.
 */
class AmplyWebViewWriteBridge(
    private val sessionStore: AmplySessionStore? = null,
    private val dataDomeChallenge: AmplyDataDomeChallenge? = null
) {
    sealed class WriteResult {
        data class Success(val code: Int, val body: String) : WriteResult()
        data class DataDomeBlocked(val message: String) : WriteResult()
        data class RateLimited(
            val retryAfterMs: Long,
            val spamWarning: Boolean,
            val message: String,
            val spamWarningUrn: String? = null
        ) : WriteResult()
        data class AuthError(val code: Int, val message: String) : WriteResult()
        data class Failure(val code: Int, val message: String) : WriteResult()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val callMutex = Mutex()
    private var webView: WebView? = null
    private var pageGeneration = 0
    private var nextCallId = 0
    private var sessionObserver: Job? = null
    private var cachedAppVersion: String? = null

    private val _isReadOnlyBlocked = MutableStateFlow(false)
    val isReadOnlyBlocked: StateFlow<Boolean> = _isReadOnlyBlocked.asStateFlow()

    private val _readOnlyReason = MutableStateFlow<String?>(null)
    val readOnlyReason: StateFlow<String?> = _readOnlyReason.asStateFlow()

    @Volatile
    private var spamWarningCooldownUntilMs: Long = 0L

    init {
        dataDomeChallenge?.readOnly
            ?.onEach { reason ->
                _isReadOnlyBlocked.value = reason != null
                _readOnlyReason.value = when (reason) {
                    AmplyReadOnlyReason.BLOCKED ->
                        "DataDome временно заблокировал запись — включён режим только чтения."
                    AmplyReadOnlyReason.CHECK_LOOP ->
                        "Защита SoundCloud повторяет проверку после прохождения капчи — включён режим только чтения."
                    null -> null
                }
            }
            ?.launchIn(scope)
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun setWebView(wv: WebView) {
        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        wv.settings.cacheMode = WebSettings.LOAD_DEFAULT
        wv.settings.javaScriptCanOpenWindowsAutomatically = false
        wv.settings.setSupportMultipleWindows(false)
        wv.settings.userAgentString = AmplyClientIdProvider.DEFAULT_UA
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(wv, true)
        }

        webView = wv
        pageGeneration++
        cachedAppVersion = null
        sessionObserver?.cancel()

        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (view !== webView) return
                pageGeneration++
                cachedAppVersion = null
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (view === webView) {
                    runCatching { CookieManager.getInstance().flush() }
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (view === webView && request.isForMainFrame) {
                    Log.w(TAG, "Bridge page error: ${request.url.host}, WebView ${error.errorCode}")
                }
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse
            ) {
                if (view === webView && request.isForMainFrame) {
                    Log.w(TAG, "Bridge page HTTP ${errorResponse.statusCode}: ${request.url.host}")
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val host = request.url.host.orEmpty()
                val allowed = host == "soundcloud.com" ||
                    host.endsWith(".soundcloud.com") ||
                    host.endsWith(".captcha-delivery.com")
                if (!allowed) Log.w(TAG, "Blocked navigation in bridge WebView to $host")
                return !allowed
            }
        }

        syncCookiesToWebView(sessionStore?.webCookies, sessionStore?.accessToken)
        wv.loadUrl(ORIGIN_URL)

        // Reload whenever sessionVersion changes (handles first login, re-login, and account switch).
        if (sessionStore != null) {
            var seenVersion = sessionStore.sessionVersion.value
            sessionObserver = sessionStore.sessionVersion
                .onEach { version ->
                    if (version != seenVersion) {
                        seenVersion = version
                        if (sessionStore.isLoggedIn.value) {
                            callMutex.withLock {
                                if (webView !== wv) return@withLock
                                pageGeneration++
                                cachedAppVersion = null
                                resetReadOnlyState(clearSpamCooldown = false)
                                syncCookiesToWebView(sessionStore.webCookies, sessionStore.accessToken)
                                wv.loadUrl(ORIGIN_URL)
                            }
                        }
                    }
                }
                .launchIn(scope)
        }
    }

    fun clearWebView(view: WebView) {
        if (webView !== view) return
        webView = null
        pageGeneration++
        sessionObserver?.cancel()
        sessionObserver = null
        cachedAppVersion = null
    }

    /**
     * Explicit cleanup called by ViewModel ONLY after confirming there is neither a stored
     * session nor a recoverable cloud account in persistent storage.
     */
    fun clearStaleWebSessionIfGuest() {
        if (sessionStore?.isLoggedIn?.value == true) return
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
        Log.i(TAG, "Confirmed guest mode: cleared leftover web session cookies")
    }

    fun reloadForLoginChange(rawCookies: String? = null, oauthToken: String? = null) {
        val wv = webView ?: return
        scope.launch {
            callMutex.withLock {
                if (webView !== wv) return@withLock
                pageGeneration++
                cachedAppVersion = null
                resetReadOnlyState(clearSpamCooldown = false)
                syncCookiesToWebView(
                    rawCookies = rawCookies ?: sessionStore?.webCookies,
                    oauthToken = oauthToken ?: sessionStore?.accessToken
                )
                wv.loadUrl(ORIGIN_URL)
            }
        }
    }

    private fun syncCookiesToWebView(rawCookies: String?, oauthToken: String?) {
        val cm = CookieManager.getInstance()
        val existingOnSc = runCatching { cm.getCookie("https://soundcloud.com").orEmpty() }.getOrDefault("")
        val hasLiveDatadome = existingOnSc.contains("datadome=")
        var hadOAuthCookie = false

        rawCookies?.split(";")?.forEach { rawPair ->
            val trimmed = rawPair.trim()
            if (trimmed.isEmpty() || !trimmed.contains("=")) return@forEach
            val name = trimmed.substringBefore("=").trim()
            // Preserve a fresher live datadome= cookie already issued by WebView / challenge sheet.
            if (name == "datadome" && hasLiveDatadome) return@forEach
            if (name == "oauth_token") hadOAuthCookie = true
            val scoped = "$trimmed; Domain=.soundcloud.com; Path=/; Secure"
            cm.setCookie("https://soundcloud.com", scoped)
            cm.setCookie("https://api-v2.soundcloud.com", scoped)
            cm.setCookie(".soundcloud.com", scoped)
        }
        // Ensure oauth_token is explicitly present for api-v2 XHR even if rawCookies omitted it.
        if (!hadOAuthCookie && !oauthToken.isNullOrBlank() && !existingOnSc.contains("oauth_token=")) {
            val scopedToken = "oauth_token=${oauthToken.trim()}; Domain=.soundcloud.com; Path=/; Secure"
            cm.setCookie("https://soundcloud.com", scopedToken)
            cm.setCookie("https://api-v2.soundcloud.com", scopedToken)
            cm.setCookie(".soundcloud.com", scopedToken)
        }
        cm.flush()
    }

    fun resetReadOnlyState(clearSpamCooldown: Boolean = false) {
        dataDomeChallenge?.resetReadOnly()
        _isReadOnlyBlocked.value = false
        _readOnlyReason.value = null
        if (clearSpamCooldown) {
            spamWarningCooldownUntilMs = 0L
        }
    }

    fun isAttached(): Boolean = webView != null

    fun isInSpamCooldown(): Boolean = System.currentTimeMillis() < spamWarningCooldownUntilMs

    suspend fun ackSpamWarning(urn: String, oauthToken: String): WriteResult {
        val encoded = Uri.encode(urn)
        return executeWrite(
            method = "POST",
            url = "https://api-v2.soundcloud.com/me/spam_warnings/$encoded/ack",
            oauthToken = oauthToken,
            solveChallenge = true
        )
    }

    suspend fun executeWrite(
        method: String,
        url: String,
        oauthToken: String,
        jsonBody: String? = null,
        rawCookies: String? = null,
        timeoutMs: Long = 12_000L,
        solveChallenge: Boolean = true
    ): WriteResult {
        if (_isReadOnlyBlocked.value) {
            val msg = _readOnlyReason.value
                ?: "Режим только чтения: защита SoundCloud временно заблокировала запись"
            Log.w(TAG, "Blocked $method ${url.substringAfter("soundcloud.com")}: read-only active ($msg)")
            return WriteResult.DataDomeBlocked(msg)
        }
        if (isInSpamCooldown()) {
            val wait = (spamWarningCooldownUntilMs - System.currentTimeMillis()).coerceAtLeast(1_000L)
            Log.w(TAG, "Blocked $method ${url.substringAfter("soundcloud.com")}: spam_warning cooldown ${wait}ms")
            return WriteResult.RateLimited(
                retryAfterMs = wait,
                spamWarning = true,
                message = "Пауза после предупреждения SoundCloud (spam_warning)"
            )
        }

        val first = executeOnce(method, url, oauthToken, jsonBody, rawCookies, timeoutMs)
        val firstRawBody = when (first) {
            is WriteResult.Success -> first.body
            is WriteResult.DataDomeBlocked -> first.message
            is WriteResult.Failure -> first.message
            else -> null
        }
        val firstCode = when (first) {
            is WriteResult.Success -> first.code
            is WriteResult.AuthError -> first.code
            is WriteResult.Failure -> first.code
            is WriteResult.DataDomeBlocked -> 403
            is WriteResult.RateLimited -> 429
        }
        Log.i(TAG, "Bridge write $method ${url.substringAfter("soundcloud.com")} -> code=$firstCode")
        if (first is WriteResult.DataDomeBlocked) {
            val challengeUrl = AmplyDataDomeChallenge.challengeUrl(403, firstRawBody).orEmpty()
            dataDomeChallenge?.reportChallenge(challengeUrl, afterRecovery = true)
            if (dataDomeChallenge == null) {
                _isReadOnlyBlocked.value = true
                _readOnlyReason.value =
                    "Защита SoundCloud (403/captcha-delivery) временно ограничила запись — операции оставлены в локальной очереди."
            }
            return first
        }
        dataDomeChallenge?.recordWrite(firstCode, firstRawBody, afterSolve = false)
        return first
    }

    private suspend fun executeOnce(
        method: String,
        url: String,
        oauthToken: String,
        jsonBody: String?,
        rawCookies: String?,
        timeoutMs: Long
    ): WriteResult = withContext(Dispatchers.Main) {
        callMutex.withLock {
            // Re-check read-only under mutex so parallel queued writes stop immediately
            // the moment an earlier call hits 403/captcha-delivery.
            if (_isReadOnlyBlocked.value) {
                val msg = _readOnlyReason.value
                    ?: "Режим только чтения: защита SoundCloud временно ограничила запись"
                return@withLock WriteResult.DataDomeBlocked(msg)
            }
            val wv = webView ?: return@withLock WriteResult.Failure(0, "WebView write bridge не прикреплён")
            // Ensure current cookies (and oauth_token) are synced into CookieManager for api-v2 before XHR.
            syncCookiesToWebView(rawCookies ?: sessionStore?.webCookies, oauthToken)

            val generation = withTimeoutOrNull(8_000L) { awaitPage(wv) }
            if (generation == null) {
                val host = wv.url?.let { runCatching { it.toUri().host }.getOrNull() }
                Log.w(TAG, "$method ${url.substringAfter("soundcloud.com")}: bridge page unavailable, host=$host")
                return@withLock WriteResult.Failure(0, "Origin WebView не успел загрузиться (host=$host)")
            }

            val appVersion = readAppVersion(wv, generation)
            if (webView !== wv || pageGeneration != generation) {
                return@withLock WriteResult.Failure(0, "Страница моста перезагрузилась")
            }

            val fullUrl = buildString {
                append(url)
                if (appVersion != null && !url.contains("app_version=")) {
                    append(if (url.contains("?")) "&" else "?")
                    append("app_version=").append(appVersion)
                }
            }
            val slot = "__amplyBridgeCall${nextCallId++}"
            val quotedHeaders = if (jsonBody == null) {
                "{ 'Authorization': ${JSONObject.quote("OAuth $oauthToken")}, 'Accept': 'application/json, text/javascript, */*; q=0.01' }"
            } else {
                "{ 'Authorization': ${JSONObject.quote("OAuth $oauthToken")}, 'Accept': 'application/json, text/javascript, */*; q=0.01', 'Content-Type': 'application/json; charset=utf-8' }"
            }
            val jsBody = if (jsonBody != null) JSONObject.quote(jsonBody) else "null"

            val js = """
                (function() {
                    window.$slot = { done: false, result: null };
                    if (!($PAGE_READY_JS)) {
                        window.$slot.result = JSON.stringify({ code: 0, body: 'page_unavailable', retryAfter: '' });
                        window.$slot.done = true;
                        return;
                    }
                    try {
                        var xhr = new XMLHttpRequest();
                        xhr.open(${JSONObject.quote(method.uppercase())}, ${JSONObject.quote(fullUrl)}, true);
                        xhr.withCredentials = true;
                        xhr.timeout = $timeoutMs;
                        var headers = $quotedHeaders;
                        Object.keys(headers).forEach(function(k) { xhr.setRequestHeader(k, headers[k]); });
                        function finish(code, body, retryAfter) {
                            if (!window.$slot) return;
                            window.$slot.result = JSON.stringify({
                                code: code,
                                body: (body || '').slice(0, 8192),
                                retryAfter: retryAfter || ''
                            });
                            window.$slot.done = true;
                        }
                        xhr.onload = function() {
                            finish(xhr.status, xhr.responseText, xhr.getResponseHeader('Retry-After'));
                        };
                        xhr.onerror = function() { finish(0, 'xhr_network_error', ''); };
                        xhr.ontimeout = function() { finish(0, 'xhr_timeout', ''); };
                        xhr.send($jsBody);
                    } catch (e) {
                        window.$slot.result = JSON.stringify({ code: 0, body: String(e), retryAfter: '' });
                        window.$slot.done = true;
                    }
                })();
            """.trimIndent()

            evalOnMain(wv, js)

            val rawJson = withTimeoutOrNull(timeoutMs + 2_500L) {
                while (webView === wv && pageGeneration == generation) {
                    val state = evalOnMain(wv, "window.$slot ? (window.$slot.done ? window.$slot.result : '') : null")
                    if (!state.isNullOrEmpty() && state != "\"\"") {
                        return@withTimeoutOrNull runCatching {
                            org.json.JSONTokener(state).nextValue() as? String
                        }.getOrNull() ?: state.removeSurrounding("\"")
                    }
                    delay(120L)
                }
                null
            }
            evalOnMain(wv, "try { delete window.$slot; } catch (_) {}")

            val payload = rawJson?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: return@withLock WriteResult.Failure(0, "Таймаут записи через WebView-мост")
            val code = payload.optInt("code", 0)
            val body = payload.optString("body", "")
            val retryAfterRaw = payload.optString("retryAfter", "")
            val lowerBody = body.lowercase()

            when {
                code in 200..299 -> WriteResult.Success(code, body)
                code == 429 || lowerBody.contains("spam_warning") -> {
                    val retrySec = retryAfterRaw.toLongOrNull() ?: 30L
                    val cooldownMs = retrySec.coerceIn(10L, 300L) * 1_000L
                    val isSpam = lowerBody.contains("spam_warning")
                    if (isSpam) {
                        spamWarningCooldownUntilMs = System.currentTimeMillis() + cooldownMs
                    }
                    val urn = Regex(""""urn"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.getOrNull(1)
                    WriteResult.RateLimited(
                        retryAfterMs = cooldownMs,
                        spamWarning = isSpam,
                        message = if (isSpam) {
                            "SoundCloud прислал spam_warning — синхронизация приостановлена на ${retrySec}с"
                        } else {
                            "Лимит запросов SoundCloud (HTTP 429) — повтор через ${retrySec}с"
                        },
                        spamWarningUrn = urn
                    )
                }
                code == 403 && (lowerBody.contains("captcha-delivery") || lowerBody.contains("datadome")) -> {
                    WriteResult.DataDomeBlocked(body)
                }
                code == 401 || code == 403 -> {
                    WriteResult.AuthError(code, "Сессия недействительна (HTTP $code): ${body.take(120)}")
                }
                else -> {
                    WriteResult.Failure(
                        code,
                        if (code == 0) body.ifBlank { "Ошибка моста (code=0)" } else "HTTP $code: ${body.take(160)}"
                    )
                }
            }
        }
    }

    private suspend fun awaitPage(wv: WebView): Int? {
        while (webView === wv) {
            val gen = pageGeneration
            if (evalOnMain(wv, PAGE_READY_JS) == "true" && webView === wv && pageGeneration == gen) {
                return gen
            }
            delay(250L)
        }
        return null
    }

    private suspend fun readAppVersion(wv: WebView, generation: Int): String? {
        cachedAppVersion?.let { return it }
        val raw = evalOnMain(wv, "(function(){ return window.__sc_version || null; })()")
        val value = raw?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "null" }
        if (webView === wv && pageGeneration == generation) cachedAppVersion = value
        return value
    }

    private suspend fun evalOnMain(wv: WebView, js: String): String? = withContext(Dispatchers.Main) {
        val deferred = CompletableDeferred<String?>()
        runCatching {
            wv.evaluateJavascript(js) { res -> deferred.complete(res?.takeIf { it != "null" }) }
        }.onFailure {
            deferred.complete(null)
        }
        withTimeoutOrNull(3_000L) { deferred.await() }
    }

    companion object {
        private const val TAG = "AmplyWriteBridge"
        private const val ORIGIN_URL = "https://soundcloud.com/discover"
        private const val PAGE_READY_JS =
            "(location.origin === 'https://soundcloud.com' || location.origin === 'https://m.soundcloud.com') " +
                "&& (document.readyState === 'interactive' || document.readyState === 'complete')"
    }
}
