package dev.amply.player.ui.screens

import android.annotation.SuppressLint
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.amply.player.auth.AmplyAuthHelper

private const val TAG = "AmplyEmbeddedAuth"
private const val SOUNDCLOUD_SIGN_IN_URL = "https://m.soundcloud.com/signin"

/**
 * Restored embedded SoundCloud login flow combining:
 * - v221-beta's embedded WebView (no forced Custom Tabs / external browser, no about:blank redirects,
 *   unblocked https navigation, popup window support, clean UA without "; wv" and "Version/X.Y")
 * - resona-2.1's 3-way token capture (Authorization header, __sc_hydration JS, CookieManager)
 * - Overlay progress bar so WebView height never shifts or drops focus during password input
 * - Explicit visible error card with failing URL/code instead of hiding failures behind a blank screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SoundCloudAuthWebViewScreen(
    onBack: () -> Unit,
    onSessionDetected: (String) -> Unit,
    clearSessionOnStart: Boolean = false,
    previousToken: String? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var attempt by remember { mutableIntStateOf(0) }
    var isPreparingSession by remember { mutableStateOf(clearSessionOnStart) }
    var isLoading by remember { mutableStateOf(true) }
    var currentUrl by remember { mutableStateOf(SOUNDCLOUD_SIGN_IN_URL) }
    var errorDetail by remember { mutableStateOf<String?>(null) }
    var hasTriggered by remember { mutableStateOf(false) }
    var returnedFromSignIn by remember { mutableStateOf(false) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var mobilePageUrl by remember { mutableStateOf<String?>(null) }

    fun finishOnce(cookies: String) {
        if (hasTriggered || isPreparingSession) return
        val token = AmplyAuthHelper.extractTokenFromCookies(cookies)
        if (token.isNullOrBlank()) return
        if (!previousToken.isNullOrBlank() && token == previousToken) return
        hasTriggered = true
        popupWebView = null
        mainHandler.post { onSessionDetected(cookies) }
    }

    fun readCombinedCookies(explicitToken: String? = null): String {
        val base = AmplyAuthHelper.readSoundCloudCookies()
        val mobileCookieToken = mobilePageUrl?.let { url ->
            AmplyAuthHelper.extractTokenFromCookies(
                runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
            )
        }
        val token = explicitToken
            ?.takeIf { it.length > 20 && it != previousToken }
            ?: mobileCookieToken?.takeIf { it.length > 20 && it != previousToken }
            ?: AmplyAuthHelper.extractTokenFromCookies(base)?.takeIf { it.length > 20 && it != previousToken }
        if (token.isNullOrBlank()) return base
        return if (AmplyAuthHelper.extractTokenFromCookies(base) == token) {
            base
        } else {
            AmplyAuthHelper.mergeCookieStrings(base, "oauth_token=$token")
        }
    }

    fun configureWebView(wv: WebView) {
        wv.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        wv.settings.javaScriptCanOpenWindowsAutomatically = true
        wv.settings.setSupportMultipleWindows(true)
        // Restored from v221-beta so embedded sign-in does not advertise raw "; wv" marker.
        val defaultUa = wv.settings.userAgentString.orEmpty()
        wv.settings.userAgentString = defaultUa
            .replace("; wv", "")
            .replace(Regex("""Version/\d+\.\d+\s+"""), "")
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(wv, true)
    }

    fun buildClient(): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val reqUri = request?.url ?: return false
            if (AmplyAuthHelper.isAuthCallback(reqUri)) {
                val cbToken = AmplyAuthHelper.extractTokenFromCallback(reqUri)
                if (!cbToken.isNullOrBlank()) {
                    AmplyAuthHelper.persistTokenToCookieManager(cbToken)
                }
                finishOnce(AmplyAuthHelper.combineSessionCookies(reqUri))
                return true
            }
            val scheme = reqUri.scheme.orEmpty().lowercase()
            if (scheme == "http" || scheme == "https") {
                runCatching { CookieManager.getInstance().flush() }
                // Return false (matching v221-beta): never block OAuth redirects or redirect to about:blank.
                return false
            }
            // Non-http schemes inside embedded WebView are ignored safely without leaving the app.
            return true
        }

        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?,
        ): WebResourceResponse? {
            if (!hasTriggered && request?.url?.scheme == "https" && request.url?.host == "api-v2.soundcloud.com") {
                val auth = request.requestHeaders.entries
                    .firstOrNull { it.key.equals("Authorization", ignoreCase = true) }?.value
                val token = auth?.takeIf { it.startsWith("OAuth ") }?.removePrefix("OAuth ")?.trim()
                if (!token.isNullOrBlank() && token.length > 20 && token != previousToken) {
                    mainHandler.post {
                        finishOnce(readCombinedCookies(token))
                    }
                }
            }
            return super.shouldInterceptRequest(view, request)
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
            isLoading = true
            runCatching { CookieManager.getInstance().flush() }
            if (!url.isNullOrBlank() && url != "about:blank") {
                currentUrl = url
            }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            isLoading = false
            runCatching { CookieManager.getInstance().flush() }
            if (hasTriggered || url.isNullOrBlank() || url == "about:blank") return
            currentUrl = url
            val uri = runCatching { url.toUri() }.getOrNull()
            val isSoundCloud = uri?.host?.let { it == "soundcloud.com" || it.endsWith(".soundcloud.com") } == true
            if (!isSoundCloud) return
            if (uri.host == "m.soundcloud.com") {
                mobilePageUrl = uri.buildUpon().clearQuery().fragment(null).build().toString()
            }
            if (uri.path == "/signin/post-signin-redirect" || uri.path == "/signin/callback") {
                returnedFromSignIn = true
            }
            val combined = readCombinedCookies()
            if (AmplyAuthHelper.hasValidOAuthCookie(combined) && returnedFromSignIn) {
                finishOnce(combined)
                return
            }
            view?.let { wv ->
                extractHydrationToken(wv) { token ->
                    if (!hasTriggered && !token.isNullOrBlank() && token.length > 20 && token != previousToken) {
                        finishOnce(readCombinedCookies(token))
                    }
                }
            }
        }

        override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
            val failingUrl = error?.url.orEmpty()
            Log.w(TAG, "SSL error on $failingUrl: ${error?.primaryError}")
            errorDetail = if (strings.languageCode == "ru") {
                "SSL-ошибка (${error?.primaryError ?: "?"}) на $failingUrl"
            } else {
                "SSL error (${error?.primaryError ?: "?"}) at $failingUrl"
            }
            isLoading = false
            handler?.cancel()
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?,
        ) {
            if (hasTriggered || request?.isForMainFrame != true) return
            val failedUrl = request.url?.toString().orEmpty()
            val desc = error?.description?.toString().orEmpty()
            val code = error?.errorCode ?: 0
            if (
                failedUrl == "about:blank" ||
                desc.contains("ERR_ABORTED", ignoreCase = true) ||
                desc.contains("ERR_CACHE_MISS", ignoreCase = true)
            ) {
                return
            }
            Log.w(TAG, "Main frame error $code ($desc) on $failedUrl")
            isLoading = false
            errorDetail = strings.authErrorDetail(code, desc, failedUrl)
        }

        override fun onReceivedHttpError(
            view: WebView?,
            request: WebResourceRequest?,
            errorResponse: WebResourceResponse?,
        ) {
            if (request?.isForMainFrame != true) return
            val status = errorResponse?.statusCode ?: return
            val failedUrl = request.url?.toString().orEmpty()
            Log.w(TAG, "HTTP $status on $failedUrl")
            if (status >= 400) {
                errorDetail = strings.authHttpError(status, failedUrl)
            }
        }
    }

    LaunchedEffect(Unit) {
        if (clearSessionOnStart) {
            isPreparingSession = true
            AmplyAuthHelper.clearSoundCloudWebSession(context) {
                isPreparingSession = false
            }
        }
    }

    fun closePopup() {
        popupWebView = null
    }

    fun retry() {
        popupWebView = null
        errorDetail = null
        hasTriggered = false
        returnedFromSignIn = false
        isLoading = true
        currentUrl = SOUNDCLOUD_SIGN_IN_URL
        attempt++
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !isPreparingSession && !hasTriggered && returnedFromSignIn) {
                runCatching { CookieManager.getInstance().flush() }
                val combined = readCombinedCookies()
                if (AmplyAuthHelper.hasValidOAuthCookie(combined)) {
                    finishOnce(combined)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        if (popupWebView != null) closePopup() else onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.signInTitle) },
                navigationIcon = {
                    IconButton(onClick = { if (popupWebView != null) closePopup() else onBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.close)
                    }
                },
                actions = {
                    IconButton(onClick = { retry() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = strings.refresh)
                    }
                },
            )
        },
        floatingActionButton = {
            if (!isPreparingSession && !hasTriggered) {
                ExtendedFloatingActionButton(
                    onClick = {
                        runCatching { CookieManager.getInstance().flush() }
                        val combined = readCombinedCookies()
                        if (AmplyAuthHelper.hasValidOAuthCookie(combined)) {
                            finishOnce(combined)
                        } else {
                            popupWebView = null
                            onBack()
                        }
                    },
                    icon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                    text = { Text(strings.doneLabel) },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (isPreparingSession) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = strings.authClearingSession,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                key(attempt) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                configureWebView(this)
                                webViewClient = buildClient()
                                webChromeClient = object : WebChromeClient() {
                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: android.os.Message?,
                                    ): Boolean {
                                        if (popupWebView != null || view == null) return false
                                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                        val child = WebView(view.context).apply {
                                            configureWebView(this)
                                            webViewClient = buildClient()
                                            webChromeClient = object : WebChromeClient() {
                                                override fun onCloseWindow(window: WebView?) {
                                                    popupWebView = null
                                                    runCatching { CookieManager.getInstance().flush() }
                                                    if (returnedFromSignIn) {
                                                        val combined = readCombinedCookies()
                                                        if (AmplyAuthHelper.hasValidOAuthCookie(combined)) {
                                                            finishOnce(combined)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        popupWebView = child
                                        transport.webView = child
                                        resultMsg.sendToTarget()
                                        return true
                                    }
                                }
                                loadUrl(SOUNDCLOUD_SIGN_IN_URL)
                            }
                        },
                        onRelease = { it.destroy() },
                    )
                }

                popupWebView?.let { popup ->
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { popup },
                                onRelease = { it.destroy() },
                            )
                            IconButton(
                                onClick = { closePopup() },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.close)
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                ) {
                    if (isLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                errorDetail?.let { detail ->
                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = strings.authPageError,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "URL: $currentUrl",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            RowActions(
                                onDismiss = { errorDetail = null },
                                onRetry = { retry() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowActions(
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    val strings = dev.amply.player.i18n.LocalAmplyStrings.current
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onDismiss) { Text(strings.hide) }
        TextButton(onClick = onRetry) { Text(strings.retry) }
    }
}

private fun extractHydrationToken(view: WebView, onResult: (String?) -> Unit) {
    val js = """
        (function() {
            try {
                var scripts = document.querySelectorAll('script');
                for (var i = 0; i < scripts.length; i++) {
                    var t = scripts[i].textContent || '';
                    if (t.indexOf('__sc_hydration') === -1) continue;
                    var re = /window\.__sc_hydration\s*=\s*(\[[\s\S]*?\])\s*;?\s*$/m;
                    var m = re.exec(t);
                    if (!m) continue;
                    var d = JSON.parse(m[1]);
                    for (var j = 0; j < d.length; j++) {
                        var s = d[j].data && d[j].data.session;
                        if (s && s.oauth_token) return 'token:' + s.oauth_token;
                        if (s && s.access_token) return 'token:' + s.access_token;
                    }
                }
            } catch(e) {}
            return 'none';
        })()
    """.trimIndent()
    view.evaluateJavascript(js) { result ->
        val raw = result?.removeSurrounding("\"")?.replace("\\\"", "\"")
        if (raw?.startsWith("token:") == true) {
            onResult(raw.removePrefix("token:"))
        } else {
            onResult(null)
        }
    }
}
