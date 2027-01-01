package dev.amply.player

import androidx.compose.runtime.DisposableEffect


import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.amply.player.model.OverlayRoute
import dev.amply.player.player.AmplyTab
import dev.amply.player.player.AmplyViewModel
import dev.amply.player.ui.PlayerScreen
import dev.amply.player.ui.components.AmplyBottomDock
import dev.amply.player.ui.components.AmplyCreateCollectionSheet
import dev.amply.player.ui.components.AmplyPlaylistPickerSheet
import dev.amply.player.ui.components.AmplyCollectionActionsSheet
import dev.amply.player.ui.components.AmplyTopBar
import dev.amply.player.ui.components.AmplyTrackActionsSheet
import dev.amply.player.ui.components.LocalTrackActionHandler
import dev.amply.player.ui.components.TrackActionHandler
import dev.amply.player.ui.components.shareCollectionText
import dev.amply.player.ui.components.shareTrack
import dev.amply.player.ui.screens.AccountScreen
import dev.amply.player.ui.screens.AmplyArtistProfileScreen
import dev.amply.player.ui.screens.HomeScreen
import dev.amply.player.ui.screens.LibrarySection
import dev.amply.player.ui.screens.SearchScreen
import dev.amply.player.ui.screens.SettingsScreen
import dev.amply.player.ui.screens.StatsScreen
import dev.amply.player.ui.theme.amplyTypography

class MainActivity : ComponentActivity() {
    private val incomingLink = mutableStateOf<String?>(null)
    private val pendingAuthCallbackUri = mutableStateOf<android.net.Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val dataUri = intent.data
        if (dev.amply.player.auth.AmplyAuthHelper.isAuthCallback(dataUri)) {
            pendingAuthCallbackUri.value = dataUri
        }
        dev.amply.player.navigation.SoundCloudLinks.extractUrlFromIntent(intent)?.let { incomingLink.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            val vm: AmplyViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            val onboardingStorage = remember { dev.amply.player.data.AmplyStorage(applicationContext) }
            var onboardingCompleted by remember { mutableStateOf(onboardingStorage.isOnboardingCompleted()) }
            var onboardingAuthInProgress by remember { mutableStateOf(false) }
            var onboardingPage by remember { mutableIntStateOf(0) }
            var onboardingAccepted by remember { mutableStateOf(false) }
            var onboardingReachedStepTwo by remember { mutableStateOf(false) }
            var showEmbeddedAuth by remember { mutableStateOf(false) }
            var authClearOnOpen by remember { mutableStateOf(false) }
            var reloginPreviousToken by remember { mutableStateOf<String?>(null) }
            val context = LocalContext.current
            LaunchedEffect(intent?.data) {
                val dataUri = intent?.data
                if (dev.amply.player.auth.AmplyAuthHelper.isAuthCallback(dataUri)) {
                    pendingAuthCallbackUri.value = dataUri
                    intent?.data = null
                }
            }
            LaunchedEffect(pendingAuthCallbackUri.value) {
                val callbackUri = pendingAuthCallbackUri.value ?: return@LaunchedEffect
                pendingAuthCallbackUri.value = null
                val hasError = !callbackUri.getQueryParameter("error").isNullOrBlank()
                if (hasError) {
                    showEmbeddedAuth = false
                    authClearOnOpen = false
                    reloginPreviousToken = null
                    vm.onBrowserAuthCancelled()
                    return@LaunchedEffect
                }
                val callbackToken = dev.amply.player.auth.AmplyAuthHelper.extractTokenFromCallback(callbackUri)
                val callbackCode = dev.amply.player.auth.AmplyAuthHelper.extractAuthCodeFromCallback(callbackUri)
                when {
                    !callbackToken.isNullOrBlank() -> {
                        dev.amply.player.auth.AmplyAuthHelper.persistTokenToCookieManager(callbackToken)
                        val cookies = dev.amply.player.auth.AmplyAuthHelper.combineSessionCookies(callbackUri)
                        showEmbeddedAuth = false
                        authClearOnOpen = false
                        reloginPreviousToken = null
                        vm.verifyAndBindSoundCloudSession(cookies)
                        if (onboardingAuthInProgress || !onboardingCompleted) {
                            onboardingStorage.setOnboardingCompleted(true)
                            onboardingCompleted = true
                            onboardingAuthInProgress = false
                            vm.closeOverlay()
                            vm.setPlayerExpanded(false)
                            vm.selectTab(AmplyTab.HOME)
                        }
                    }
                    !callbackCode.isNullOrBlank() -> {
                        val redirectUsed = if (callbackUri.host.equals(dev.amply.player.auth.AmplyAuthHelper.CALLBACK_OAUTH_HOST, ignoreCase = true)) {
                            dev.amply.player.auth.AmplyAuthHelper.REDIRECT_URI
                        } else {
                            "${dev.amply.player.auth.AmplyAuthHelper.CALLBACK_SCHEME}://${dev.amply.player.auth.AmplyAuthHelper.CALLBACK_HOST}"
                        }
                        showEmbeddedAuth = false
                        authClearOnOpen = false
                        reloginPreviousToken = null
                        vm.exchangeAuthCodeAndBindSession(callbackCode, redirectUsed)
                        if (onboardingAuthInProgress || !onboardingCompleted) {
                            onboardingStorage.setOnboardingCompleted(true)
                            onboardingCompleted = true
                            onboardingAuthInProgress = false
                            vm.closeOverlay()
                            vm.setPlayerExpanded(false)
                            vm.selectTab(AmplyTab.HOME)
                        }
                    }
                    else -> {
                        val cookies = dev.amply.player.auth.AmplyAuthHelper.combineSessionCookies(callbackUri)
                        showEmbeddedAuth = false
                        authClearOnOpen = false
                        reloginPreviousToken = null
                        if (dev.amply.player.auth.AmplyAuthHelper.hasValidOAuthCookie(cookies)) {
                            vm.verifyAndBindSoundCloudSession(cookies)
                        } else {
                            vm.onBrowserAuthCancelled()
                        }
                    }
                }
            }
            var showLinkPromptDialog by remember { mutableStateOf(false) }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { _ -> }
            LaunchedEffect(onboardingCompleted) {
                if (onboardingCompleted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        android.Manifest.permission.POST_NOTIFICATIONS
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            LaunchedEffect(Unit) {
                dev.amply.player.navigation.SoundCloudLinks.extractUrlFromIntent(intent)?.let { incomingLink.value = it }
// Link handling settings are opened on demand from Settings
            }

            val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    when (event) {
                        androidx.lifecycle.Lifecycle.Event.ON_RESUME -> vm.onAppResumed()
                        androidx.lifecycle.Lifecycle.Event.ON_STOP -> vm.onAppBackgrounded()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Background DataDome captcha sheet auto-popup is removed in beta 1;
            // recovery uses "Перезайти в браузере" / "Открыть в браузере".

            LaunchedEffect(incomingLink.value) {
                val raw = incomingLink.value ?: return@LaunchedEffect
                val normalized = dev.amply.player.navigation.SoundCloudLinks.normalizeTrackOrPlaylistUrl(raw)
                if (normalized != null) {
                    vm.importFromUrl(normalized)
                    vm.openOverlay(OverlayRoute.TRANSFER)
                    incomingLink.value = null
                }
            }

            LaunchedEffect(state.currentTrack?.id, state.recentlyPlayed.size, state.searchResults.size) {
                val candidates = buildList {
                    state.currentTrack?.let(::add)
                    addAll(state.recentlyPlayed)
                    addAll(state.searchResults)
                }
                vm.refreshMissingArtworks(candidates)
            }

            val systemDark = isSystemInDarkTheme()
            val isDark = when (state.themeMode) {
                dev.amply.player.player.AmplyThemeMode.SYSTEM -> systemDark
                dev.amply.player.player.AmplyThemeMode.LIGHT -> false
                dev.amply.player.player.AmplyThemeMode.DARK,
                dev.amply.player.player.AmplyThemeMode.OLED -> true
            }
            val isMonochromeSelected = !state.dynamicColorEnabled && state.accentPresetIndex == 4
            val isOled = isDark && isMonochromeSelected
            val selectedTheme = if (state.dynamicColorEnabled) {
                dev.amply.player.ui.theme.AppColorTheme.DYNAMIC
            } else {
                dev.amply.player.ui.theme.AppColorTheme.entries
                    .getOrElse(state.accentPresetIndex) { dev.amply.player.ui.theme.AppColorTheme.MONOCHROME }
            }
            val colorScheme = dev.amply.player.ui.theme.rememberResonaColorScheme(
                theme = selectedTheme,
                darkTheme = isDark,
                oledBlack = isOled,
                dynamicColorEnabled = state.dynamicColorEnabled,
            )
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                onDispose {}
            }
            val config = androidx.compose.ui.platform.LocalConfiguration.current
            val systemLocale = config.locales.get(0) ?: java.util.Locale.getDefault()
            val amplyStrings = remember(state.languageMode, systemLocale) {
                dev.amply.player.i18n.resolveAmplyStrings(state.languageMode, systemLocale)
            }
            val isArtistProfileOpen by vm.isArtistProfileOpen.collectAsState()
            val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
            val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            LaunchedEffect(state.isPlayerExpanded, state.selectedTab, state.activeOverlay, isArtistProfileOpen) {
                // Always clear focus & hide keyboard when navigating or expanding player/overlays so
                // Android's text cursor / selection teardrop handle can never float over artwork.
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
            }
            var openLibrarySection by remember { mutableStateOf<LibrarySection?>(null) }
            var openAlbumId by remember { mutableStateOf<String?>(null) }
            var searchFilterIndex by remember { mutableIntStateOf(0) }
            var lastBackPressedMs by remember { mutableLongStateOf(0L) }
            BackHandler(enabled = state.isPlayerExpanded) {
                vm.setPlayerExpanded(false)
            }
            BackHandler(enabled = !state.isPlayerExpanded && isArtistProfileOpen) {
                vm.closeArtistProfile()
            }
            BackHandler(enabled = !isArtistProfileOpen && !state.isPlayerExpanded && state.activeOverlay == OverlayRoute.ACCOUNT && showEmbeddedAuth) {
                showEmbeddedAuth = false
                authClearOnOpen = false
                reloginPreviousToken = null
                vm.onBrowserAuthCancelled()
            }
            BackHandler(enabled = !isArtistProfileOpen && !state.isPlayerExpanded && state.activeOverlay != OverlayRoute.NONE && !(state.activeOverlay == OverlayRoute.ACCOUNT && showEmbeddedAuth)) {
                vm.closeOverlay()
            }
            BackHandler(enabled = !isArtistProfileOpen && !state.isPlayerExpanded && state.activeOverlay == OverlayRoute.NONE && state.selectedTab == AmplyTab.SEARCH) {
                vm.selectTab(AmplyTab.HOME)
            }
            BackHandler(enabled = !isArtistProfileOpen && !state.isPlayerExpanded && state.activeOverlay == OverlayRoute.NONE && state.selectedTab == AmplyTab.HOME && openAlbumId != null) {
                openAlbumId = null
            }
            BackHandler(enabled = !isArtistProfileOpen && !state.isPlayerExpanded && state.activeOverlay == OverlayRoute.NONE && state.selectedTab == AmplyTab.HOME && openAlbumId == null && openLibrarySection != null) {
                openLibrarySection = null
            }
            BackHandler(enabled = !isArtistProfileOpen && !state.isPlayerExpanded && state.activeOverlay == OverlayRoute.NONE && state.selectedTab == AmplyTab.HOME && openAlbumId == null && openLibrarySection == null) {
                val now = System.currentTimeMillis()
                if (now - lastBackPressedMs < 2000L) {
                    finish()
                } else {
                    lastBackPressedMs = now
                    Toast.makeText(context, amplyStrings.exitBackToast, Toast.LENGTH_SHORT).show()
                }
            }
            MaterialTheme(colorScheme = colorScheme, typography = amplyTypography()) {
                val unifiedOnBack: () -> Unit = {
                    if (onboardingAuthInProgress) {
                        onboardingAuthInProgress = false
                        vm.onBrowserAuthCancelled()
                    } else {
                        val wasAccountAuth = showEmbeddedAuth && state.activeOverlay == OverlayRoute.ACCOUNT
                        showEmbeddedAuth = false
                        authClearOnOpen = false
                        reloginPreviousToken = null
                        if (wasAccountAuth) {
                            vm.onBrowserAuthCancelled()
                        }
                    }
                }
                val unifiedOnSessionDetected: (String) -> Unit = { rawCookies ->
                    authClearOnOpen = false
                    reloginPreviousToken = null
                    vm.verifyAndBindSoundCloudSession(rawCookies)
                    if (onboardingAuthInProgress || !onboardingCompleted) {
                        onboardingStorage.setOnboardingCompleted(true)
                        onboardingCompleted = true
                        onboardingAuthInProgress = false
                        showEmbeddedAuth = false
                        vm.closeOverlay()
                        vm.setPlayerExpanded(false)
                        vm.selectTab(AmplyTab.HOME)
                    } else {
                        showEmbeddedAuth = false
                    }
                }

                if (!onboardingCompleted && onboardingAuthInProgress) {
                    BackHandler(enabled = true) {
                        unifiedOnBack()
                    }
                    dev.amply.player.ui.screens.SoundCloudAuthWebViewScreen(
                        onBack = unifiedOnBack,
                        onSessionDetected = unifiedOnSessionDetected
                    )
                } else if (!onboardingCompleted) {
                    dev.amply.player.ui.screens.OnboardingScreen(
                        initialPage = onboardingPage,
                        initialAccepted = onboardingAccepted,
                        initialReachedStepTwo = onboardingReachedStepTwo,
                        onStateChanged = { page, accepted, reached ->
                            onboardingPage = page
                            onboardingAccepted = accepted
                            onboardingReachedStepTwo = reached
                        },
                        onSignInClick = {
                            onboardingPage = 1
                            onboardingAccepted = true
                            onboardingReachedStepTwo = true
                            onboardingAuthInProgress = true
                        },
                        onContinueAsGuest = {
                            onboardingStorage.setOnboardingCompleted(true)
                            onboardingCompleted = true
                            onboardingAuthInProgress = false
                            vm.closeOverlay()
                            vm.setPlayerExpanded(false)
                            vm.selectTab(AmplyTab.HOME)
                        }
                    )
                } else {
                var menuTrack by remember { mutableStateOf<dev.amply.player.model.Track?>(null) }
                var displayedMenuTrack by remember { mutableStateOf<dev.amply.player.model.Track?>(null) }
                var menuTrackContext by remember { mutableStateOf<dev.amply.player.ui.components.TrackCollectionContext?>(null) }
                LaunchedEffect(menuTrack) {
                    if (menuTrack != null) displayedMenuTrack = menuTrack
                }
                var playlistPickerTrack by remember { mutableStateOf<dev.amply.player.model.Track?>(null) }
                var displayedPlaylistTrack by remember { mutableStateOf<dev.amply.player.model.Track?>(null) }
                var playlistPickerIsAlbum by remember { mutableStateOf(false) }
                LaunchedEffect(playlistPickerTrack) {
                    if (playlistPickerTrack != null) displayedPlaylistTrack = playlistPickerTrack
                }
                var showCreateCollectionSheet by remember { mutableStateOf(false) }
                var createCollectionIsAlbum by remember { mutableStateOf(false) }
                var menuAlbum by remember { mutableStateOf<dev.amply.player.model.UserAlbum?>(null) }
                var displayedMenuAlbum by remember { mutableStateOf<dev.amply.player.model.UserAlbum?>(null) }
                LaunchedEffect(menuAlbum) {
                    if (menuAlbum != null) displayedMenuAlbum = menuAlbum
                }
                val playerDragProgress = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                val trackActionHandler = remember(vm, context, amplyStrings.share) {
                    TrackActionHandler(
                        onOpenTrackMenu = { t ->
                            menuTrackContext = null
                            menuTrack = t
                        },
                        onAddToPlaylist = { t ->
                            playlistPickerIsAlbum = false
                            playlistPickerTrack = t
                        },
                        onAddToAlbum = { t ->
                            playlistPickerIsAlbum = true
                            playlistPickerTrack = t
                        },
                        onDownload = vm::downloadTrack,
                        onShare = { t -> shareTrack(context, t, amplyStrings.share) },
                        onOpenTrackMenuInCollection = { t, ctx ->
                            menuTrackContext = ctx
                            menuTrack = t
                        }
                    )
                }
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalTrackActionHandler provides trackActionHandler,
                    dev.amply.player.i18n.LocalAmplyStrings provides amplyStrings
                ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Window-attached hidden WebView for DataDome-safe SoundCloud write requests.
                    // Keeping it attached inside the Activity hierarchy prevents Android from
                    // throttling JS timers (unlike an unattached WebView).
                    AndroidView(
                        modifier = Modifier
                            .size(1.dp)
                            .alpha(0f),
                        factory = { ctx ->
                            android.webkit.WebView(ctx).also { vm.writeBridge.setWebView(it) }
                        },
                        onRelease = { wv ->
                            vm.writeBridge.clearWebView(wv)
                            wv.destroy()
                        }
                    )
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        topBar = {
                            AmplyTopBar(
                                account = state.account,
                                onAccountClick = { vm.openOverlay(OverlayRoute.ACCOUNT) },
                                onStatsClick = { vm.openOverlay(OverlayRoute.STATS) },
                                onTransferClick = { vm.openOverlay(OverlayRoute.TRANSFER) },
                                onSettingsClick = { vm.openOverlay(OverlayRoute.SETTINGS) }
                            )
                        },
                        bottomBar = {
                            val livePosMsState = vm.positionMs.collectAsState()
                            val safeDurationMs = state.durationMs
                            AmplyBottomDock(
                                currentTrack = state.currentTrack,
                                isPlaying = state.isPlaying,
                                isLiked = state.currentTrack?.let { it.id in state.favoriteTrackIds } ?: false,
                                progressProvider = {
                                    if (safeDurationMs > 0L) {
                                        (livePosMsState.value.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                },
                                activeTab = state.selectedTab,
                                isDark = isDark,
                                onExpandPlayer = { vm.setPlayerExpanded(true) },
                                onTogglePlayPause = vm::togglePlayPause,
                                onToggleLike = { state.currentTrack?.let(vm::toggleFavorite) },
                                onNext = vm::playNext,
                                onPrevious = vm::playPrevious,
                                onSelectTab = vm::selectTab
                            )
                        }
                    ) { innerPadding ->
                        AnimatedContent(
                            targetState = state.selectedTab,
                            transitionSpec = {
                                val forward = targetState.ordinal >= initialState.ordinal
                                dev.amply.player.ui.components.amplySharedAxisTabTransform(forward)
                            },
                            modifier = Modifier.fillMaxSize().padding(innerPadding),
                            label = "tab_transition"
                        ) { tab ->
                            when (tab) {
                                AmplyTab.HOME -> {
                                    val onOpenArtistFromHome = remember(vm) {
                                        { name: String, permalink: String, tracks: List<dev.amply.player.model.Track> ->
                                            vm.openArtistProfile(name, permalink, tracks)
                                        }
                                    }
                                    HomeScreen(
                                        state = state,
                                        onPlayTrack = vm::onTrackItemClicked,
                                        onToggleLike = vm::toggleFavorite,
                                        onCreateAlbum = vm::createAlbum,
                                        onRequestCreate = { isAlbum ->
                                            createCollectionIsAlbum = isAlbum
                                            showCreateCollectionSheet = true
                                        },
                                        onOpenStats = { vm.openOverlay(OverlayRoute.STATS) },
                                        onGoToSearch = { vm.selectTab(AmplyTab.SEARCH) },
                                        onGoToSearchWithFilter = { idx ->
                                            searchFilterIndex = idx
                                            vm.selectTab(AmplyTab.SEARCH)
                                        },
                                        onOpenArtistProfile = onOpenArtistFromHome,
                                        onRefreshArtistAvatars = vm::refreshMissingArtistAvatars,
                                        openSection = openLibrarySection,
                                        onOpenSectionChange = { openLibrarySection = it },
                                        openAlbumId = openAlbumId,
                                        onOpenAlbumChange = { openAlbumId = it },
                                        onRemoveTrackFromAlbum = vm::removeTrackFromAlbum,
                                        onOpenAlbumMenu = { album -> menuAlbum = album },
                                        onToggleCollectionPlayback = vm::toggleCollectionPlayback,
                                        onPlayTrackInCollection = vm::onTrackItemClickedInCollection,
                                        onHydrateAlbum = vm::hydrateAlbumTracksIfMissing,
                                        onToggleFollowArtist = vm::toggleFollowArtist,
                                        onClearHistory = vm::clearListeningHistory,
                                        onUpdateSortConfig = vm::updateSortConfig,
                                        onShuffleCollection = vm::toggleCollectionShuffle,
                                        onDownloadAll = vm::downloadAllTracks,
                                        onCancelBatchDownload = vm::cancelBatchDownload,
                                        onDismissBatchDownloadStatus = vm::dismissBatchDownloadStatus,
                                        onOpenAccount = { vm.openOverlay(OverlayRoute.ACCOUNT) }
                                    )
                                }
                                AmplyTab.SEARCH -> SearchScreen(
                                    state = state,
                                    onQueryChange = vm::onSearchQueryChange,
                                    onSubmitSearch = vm::submitSearch,
                                    onPlayTrack = vm::onTrackItemClicked,
                                    onToggleLike = vm::toggleFavorite,
                                    selectedFilterIndex = searchFilterIndex,
                                    onFilterIndexChange = { searchFilterIndex = it },
                                    onRemoveRecentQuery = vm::removeRecentSearchQuery,
                                    onClearRecentQueries = vm::clearRecentSearchQueries,
                                    onOpenArtistProfile = { name, permalink, tracks ->
                                        vm.openArtistProfile(name, permalink, tracks)
                                    },
                                    onOpenAlbum = { albumId ->
                                        vm.selectTab(AmplyTab.HOME)
                                        openAlbumId = albumId
                                    },
                                    onLoadMoreSearch = vm::loadMoreSearch,
                                    onOpenSearchCollection = { item ->
                                        vm.openArtistPlaylist(item.id)
                                    }
                                )
                            }
                        }
                    }

                    var displayedOverlay by remember { mutableStateOf(state.activeOverlay) }
                    LaunchedEffect(state.activeOverlay) {
                        if (state.activeOverlay != OverlayRoute.NONE) {
                            displayedOverlay = state.activeOverlay
                        }
                    }
                    AnimatedVisibility(
                        visible = state.activeOverlay != OverlayRoute.NONE,
                        enter = dev.amply.player.ui.components.amplyOverlayEnter(fullSlide = false),
                        exit = dev.amply.player.ui.components.amplyOverlayExit(fullSlide = false)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                        when (displayedOverlay) {
                            OverlayRoute.ACCOUNT -> {
                                if (showEmbeddedAuth) {
                                    dev.amply.player.ui.screens.SoundCloudAuthWebViewScreen(
                                        onBack = unifiedOnBack,
                                        onSessionDetected = unifiedOnSessionDetected,
                                        clearSessionOnStart = authClearOnOpen,
                                        previousToken = reloginPreviousToken
                                    )
                                } else {
                                    AccountScreen(
                                        state = state,
                                        onBack = vm::closeOverlay,
                                        onSignIn = { name, pass -> vm.signInAccount(name, pass) },
                                        onOpenEmbeddedAuth = {
                                            reloginPreviousToken = vm.beginBrowserRelogin()
                                            authClearOnOpen = true
                                            showEmbeddedAuth = true
                                        },
                                        onOpenSoundCloudGoogleAuth = {
                                            reloginPreviousToken = vm.beginBrowserRelogin()
                                            authClearOnOpen = true
                                            showEmbeddedAuth = true
                                        },
                                        onConfirmBrowserSession = {
                                            val cookies = runCatching {
                                                dev.amply.player.auth.AmplyAuthHelper.readSoundCloudCookies()
                                            }.getOrNull()
                                            vm.verifyAndBindSoundCloudSession(cookies)
                                        },
                                        onSyncLibrary = vm::syncSoundCloudLibrary,
                                        onToggleOnlineLikesSync = vm::setOnlineLikesSyncEnabled,
                                        onRetryOutbox = vm::retryOutboxNow,
                                        onClearOutbox = vm::clearStuckOutbox,
                                        onRetryReadOnly = vm::retryAfterReadOnly,
                                        onOpenInBrowser = { dev.amply.player.auth.AmplyAuthHelper.openSoundCloudInBrowser(context) },
                                        onSignOut = {
                                            showEmbeddedAuth = false
                                            authClearOnOpen = false
                                            reloginPreviousToken = null
                                            onboardingAuthInProgress = false
                                            vm.signOutAccount()
                                        }
                                    )
                                }
                            }
                            OverlayRoute.STATS -> StatsScreen(
                                state = state,
                                onBack = { vm.closeOverlay() },
                                onNavigateToSearch = {
                                    vm.closeOverlay()
                                    vm.selectTab(AmplyTab.SEARCH)
                                }
                            )
                OverlayRoute.TRANSFER -> {
                    Surface(modifier = Modifier.fillMaxSize().padding(top = 28.dp)) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                        ) {
                            Text(amplyStrings.transferTitle, style = MaterialTheme.typography.headlineSmall)
                            Text(state.transferStatus ?: amplyStrings.transferDefaultBody, style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { vm.closeOverlay() }) { Text(amplyStrings.back) }
                        }
                    }
                }
                            OverlayRoute.SETTINGS -> SettingsScreen(
                                state = state,
                                onBack = vm::closeOverlay,
                                onSelectThemeMode = vm::setThemeMode,
                                onToggleDynamicColor = vm::toggleDynamicColor,
                                onSelectAccentPreset = vm::setAccentPreset,
                                onToggleHighQuality = vm::toggleHighQuality,
                                onToggleGapless = vm::toggleGapless,
                                onToggleCrossfade = vm::toggleCrossfadeEnabled,
                                onCrossfadeChange = vm::setCrossfadeSeconds,
                                onDelayBetweenTracksChange = vm::setDelayBetweenTracksSec,
                                onToggleHapticScrub = vm::toggleHapticScrub,
                                onSelectLanguageMode = vm::setLanguageMode,
                            )
                            OverlayRoute.NONE -> Unit
                        }
                        }
                    }

                    AnimatedVisibility(
                        visible = isArtistProfileOpen,
                        enter = dev.amply.player.ui.components.amplyOverlayEnter(fullSlide = true),
                        exit = dev.amply.player.ui.components.amplyOverlayExit(fullSlide = true)
                    ) {
                        val artistProfile by vm.activeArtistProfile.collectAsState()
                        val isLoadingArtistProfile by vm.isLoadingArtistProfile.collectAsState()
                        val artistProfileError by vm.artistProfileError.collectAsState()
                        val loadingMoreArtistTabs by vm.loadingMoreArtistTabs.collectAsState()
                        val onRetryArtistProfile = remember(vm) { { vm.retryArtistProfile() } }
                        val onPlayArtistTrack = remember(vm) {
                            { t: dev.amply.player.model.Track ->
                                vm.onTrackItemClickedKeepingQueue(t)
                            }
                        }
                        val onOpenArtistPl = remember(vm) {
                            { pl: dev.amply.player.model.AmplyArtistPlaylist ->
                                vm.openArtistPlaylist(pl.id) { vm.closeArtistProfile() }
                            }
                        }
                        val onToggleArtistFollow = remember(vm) {
                            { p: dev.amply.player.model.AmplyArtistProfile ->
                                vm.toggleFollowArtist(p.name, p.id)
                            }
                        }
                        AmplyArtistProfileScreen(
                            profile = artistProfile,
                            isLoading = isLoadingArtistProfile,
                            errorMessage = artistProfileError,
                            loadingMoreTabs = loadingMoreArtistTabs,
                            isOled = isOled,
                            onBack = vm::closeArtistProfile,
                            onRetryProfile = onRetryArtistProfile,
                            onLoadMore = vm::loadMoreArtistTab,
                            onRetryTab = vm::retryArtistTab,
                            onLoadLikesIfNeeded = vm::ensureArtistLikesLoaded,
                            onRefreshArtworks = vm::refreshMissingArtworks,
                            onPlayTrack = onPlayArtistTrack,
                            onOpenPlaylist = onOpenArtistPl,
                            onToggleFollow = onToggleArtistFollow,
                            currentTrackId = state.currentTrack?.id,
                            isPlaying = state.isPlaying,
                            onTogglePlayPause = vm::togglePlayPause
                        )
                    }

                    // Stationary scrim fades cleanly behind the player sheet and tracks swipe-down progress.
                    AnimatedVisibility(
                        visible = state.isPlayerExpanded,
                        enter = fadeIn(tween(280, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(210, easing = androidx.compose.animation.core.FastOutLinearInEasing))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = (1f - playerDragProgress.floatValue).coerceIn(0f, 1f)
                                }
                                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.46f))
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                    onClick = { vm.setPlayerExpanded(false) }
                                )
                        )
                    }

                    AnimatedVisibility(
                        visible = state.isPlayerExpanded,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = dev.amply.player.ui.components.AmplySheetEnterSpec
                        ),
                        exit = slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = dev.amply.player.ui.components.AmplySheetExitSpec
                        )
                    ) {
                        val onCollapsePlayer = remember(vm) { { vm.setPlayerExpanded(false) } }
                        val currentTrackForLike = state.currentTrack
                        val onToggleLikePlayer: () -> Unit = remember(vm, currentTrackForLike) {
                            { currentTrackForLike?.let(vm::toggleFavorite) }
                        }
                        val onOpenSettingsPlayer = remember(vm) { { vm.openOverlay(OverlayRoute.SETTINGS) } }
                        val onOpenArtist = remember(vm) {
                            { name: String, permalink: String, tracks: List<dev.amply.player.model.Track> ->
                                vm.openArtistProfile(name, permalink, tracks)
                            }
                        }
                        val livePlayerPosMs by vm.positionMs.collectAsState()
                        PlayerScreen(
                            state = state,
                            onCollapse = onCollapsePlayer,
                            onTogglePlay = vm::togglePlayPause,
                            onNext = vm::playNext,
                            onPrevious = vm::playPrevious,
                            onSeek = vm::seekTo,
                            onToggleLike = onToggleLikePlayer,
                            onCycleRepeat = vm::cycleRepeatMode,
                            onOpenSettings = onOpenSettingsPlayer,
                            onOpenArtistProfile = onOpenArtist,
                            onToggleShuffle = vm::toggleShuffle,
                            positionMs = livePlayerPosMs,
                            onDragProgressChanged = { playerDragProgress.floatValue = it }
                        )
                    }

                    displayedMenuTrack?.let { activeMenuTrack ->
                        val activeCtx = menuTrackContext
                        val removeLabel = activeCtx?.let {
                            if (it.isAlbum) amplyStrings.removeFromThisAlbum else amplyStrings.removeFromThisPlaylist
                        }
                        AmplyTrackActionsSheet(
                            track = activeMenuTrack,
                            isDownloading = state.isDownloadingTrack,
                            isThisTrackDownloading = state.downloadingTrackId == activeMenuTrack.id,
                            downloadError = if (state.downloadErrorTrackId == activeMenuTrack.id) state.downloadErrorMessage else null,
                            visible = menuTrack != null,
                            isLiked = activeMenuTrack.id in state.favoriteTrackIds,
                            isDownloaded = activeMenuTrack.id in state.downloadedTrackIds,
                            onToggleLike = { vm.toggleFavoriteLocalOnly(activeMenuTrack) },
                            onAddToPlaylist = {
                                playlistPickerIsAlbum = false
                                playlistPickerTrack = activeMenuTrack
                            },
                            onAddToAlbum = {
                                playlistPickerIsAlbum = true
                                playlistPickerTrack = activeMenuTrack
                            },
                            isInAlbumContext = activeCtx?.isAlbum,
                            removeFromCollectionLabel = removeLabel,
                            onRemoveFromCollection = activeCtx?.let { ctx ->
                                { vm.removeTrackFromAlbum(ctx.collectionId, activeMenuTrack) }
                            },
                            onDownload = { vm.downloadTrack(activeMenuTrack) },
                            onShare = { shareTrack(context, activeMenuTrack, amplyStrings.share) },
                            onDismiss = { menuTrack = null }
                        )
                    }

                    displayedPlaylistTrack?.let { targetTrack ->
                        val pickerAlbums = remember(
                            state.albums,
                            state.deletedAlbumIds,
                            state.deletedSoundCloudPlaylistIds,
                            playlistPickerIsAlbum
                        ) {
                            state.albums
                                .filter {
                                    it.id.isNotBlank() &&
                                        it.isAlbum == playlistPickerIsAlbum &&
                                        it.id !in state.deletedAlbumIds
                                }
                                .filterNot { alb ->
                                    alb.soundCloudPlaylistId?.let { it in state.deletedSoundCloudPlaylistIds } == true
                                }
                                .distinctBy { it.id }
                        }
                        AmplyPlaylistPickerSheet(
                            track = targetTrack,
                            albums = pickerAlbums,
                            visible = playlistPickerTrack != null,
                            isAlbumMode = playlistPickerIsAlbum,
                            onSelectAlbum = { album -> vm.addTrackToAlbum(album.id, targetTrack) },
                            onCreateAlbumWithTrack = { title, desc ->
                                vm.createAlbumAndAddTrack(title, desc, targetTrack, isAlbum = playlistPickerIsAlbum)
                            },
                            onDismiss = { playlistPickerTrack = null }
                        )
                    }

                    AmplyCreateCollectionSheet(
                        visible = showCreateCollectionSheet,
                        isAlbum = createCollectionIsAlbum,
                        onCreate = vm::createAlbum,
                        onDismiss = { showCreateCollectionSheet = false }
                    )

                    displayedMenuAlbum?.let { fallbackAlbum ->
                        val activeMenuAlbum = state.albums.firstOrNull { it.id == fallbackAlbum.id } ?: fallbackAlbum
                        AmplyCollectionActionsSheet(
                            visible = menuAlbum != null,
                            album = activeMenuAlbum,
                            allKnownTracks = state.allKnownTracks,
                            onRename = { newTitle ->
                                vm.renameAlbum(activeMenuAlbum.id, newTitle)
                            },
                            onShare = { text, subject ->
                                shareCollectionText(
                                    context = context,
                                    text = text,
                                    subject = subject,
                                    chooserTitle = amplyStrings.share
                                )
                            },
                            onDelete = {
                                if (openAlbumId == activeMenuAlbum.id) {
                                    openAlbumId = null
                                }
                                vm.deleteAlbum(activeMenuAlbum.id)
                            },
                            onDismiss = { menuAlbum = null }
                        )
                    }

                    if (showLinkPromptDialog) {
                        AlertDialog(
                            onDismissRequest = {
                                showLinkPromptDialog = false
                                vm.dismissLinkPrompt()
                            },
                            title = { Text(amplyStrings.linkPromptTitle) },
                            text = {
                                Text(amplyStrings.linkPromptBody)
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        showLinkPromptDialog = false
                                        vm.dismissLinkPrompt()
                                        openDefaultLinksSettings(context)
                                    }
                                ) { Text(amplyStrings.openSettingsBtn) }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = {
                                        showLinkPromptDialog = false
                                        vm.dismissLinkPrompt()
                                    }
                                ) { Text(amplyStrings.laterBtn) }
                            }
                        )
                    }
                }
                }
                }
            
                }
            }
        }
    }
}

fun openDefaultLinksSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Intent(
            Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
            "package:${context.packageName}".toUri()
        )
    } else {
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:${context.packageName}".toUri()
        )
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
