package dev.amply.player.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.amply.player.i18n.LocalAmplyStrings
import dev.amply.player.model.SessionStatus
import dev.amply.player.player.AmplyThemeMode
import dev.amply.player.player.AmplyUiState
import dev.amply.player.ui.components.AmplyArtwork
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    state: AmplyUiState,
    onBack: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onSignIn: (String, String) -> Unit,
    onOpenSoundCloudGoogleAuth: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onOpenEmbeddedAuth: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER")
    onConfirmBrowserSession: () -> Unit = {},
    onSyncLibrary: () -> Unit = {},
    onToggleOnlineLikesSync: (Boolean) -> Unit = {},
    onRetryOutbox: () -> Unit = {},
    onClearOutbox: () -> Unit = {},
    onRetryReadOnly: () -> Unit = {},
    onOpenInBrowser: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val strings = LocalAmplyStrings.current
    val context = LocalContext.current
    val isOled = state.themeMode == AmplyThemeMode.OLED
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow
    val cardBorder: BorderStroke? = if (isOled) {
        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f))
    } else {
        null
    }
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.14f else 0.22f)
    val sectionShape = RoundedCornerShape(24.dp)
    val displayName = state.account.effectiveDisplayName
    val effectiveBio = state.account.effectiveBio
    val effectiveAvatarUrl = state.account.effectiveAvatarUrl
    val serverAvatarFallback = state.account.avatarUrl.takeIf { it.isNotBlank() && it != effectiveAvatarUrl }
    val displayLetter = state.account.effectiveLetter
    val localCity = state.account.localCity.trim()

    val cleanHandle = state.account.handle.trimStart('@')
    val profileShareUrl = state.account.permalinkUrl.takeIf { it.isNotBlank() }
        ?: cleanHandle.takeIf { it.isNotBlank() }?.let { "https://soundcloud.com/$it" }
        ?: ""

    var idCopied by remember { mutableStateOf(false) }
    LaunchedEffect(idCopied) {
        if (idCopied) {
            delay(1.8.seconds)
            idCopied = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Text(
                        text = strings.accountTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .consumeWindowInsets(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 20.dp
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (state.account.isLoggedIn && state.sessionStatus == SessionStatus.EXPIRED) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = if (isOled) 0.34f else 0.78f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.48f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = strings.sessionExpiredTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = state.sessionMessage ?: strings.sessionExpiredDefault,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.88f)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenSoundCloudGoogleAuth,
                                enabled = !state.isSigningIn,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInBrowser,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.relogin,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                enabled = !state.isSigningIn,
                                shape = CircleShape,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                modifier = Modifier.height(40.dp)
                            ) {
                                Text(
                                    text = strings.guest,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (state.account.isLoggedIn && state.isReadOnlyBlocked) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = if (isOled) 0.30f else 0.72f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.readOnlyBannerTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = state.readOnlyReason ?: strings.sessionExpiredDefault,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.88f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRetryReadOnly,
                                shape = CircleShape,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.42f)),
                                modifier = Modifier.weight(1f).height(38.dp)
                            ) {
                                Text(
                                    strings.readOnlyRetry,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = onOpenInBrowser,
                                shape = CircleShape,
                                modifier = Modifier.weight(1f).height(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInBrowser,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    strings.openInBrowser,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (state.account.isLoggedIn && state.isSigningIn) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardColor,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = strings.checkingSession,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.account.isLoggedIn && state.pendingLikeOps.isNotEmpty()) {
                val breakdown = "${strings.outboxLikes}: ${state.pendingLikeOps.size}"
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (isOled) 0.40f else 0.85f),
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${strings.outboxWaitingTitle}: ${state.pendingLikeOps.size}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = breakdown,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f)
                        )
                        if (!state.outboxStatus.isNullOrBlank()) {
                            Text(
                                text = state.outboxStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onRetryOutbox,
                                enabled = !state.isSyncingLibrary,
                                shape = CircleShape,
                                modifier = Modifier.weight(1f).height(38.dp)
                            ) {
                                Text(strings.retryNow, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onClearOutbox,
                                enabled = !state.isSyncingLibrary,
                                shape = CircleShape,
                                modifier = Modifier.height(38.dp)
                            ) {
                                Text(strings.clear)
                            }
                        }
                    }
                }
            }

            if (state.account.isLoggedIn && state.isLoadingSession) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardColor,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = strings.checkingSessionShort,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Compact OLED profile card
            Surface(
                shape = sectionShape,
                color = cardColor,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.account.isLoggedIn) {
                    val missingToken = state.sessionStatus == SessionStatus.EXPIRED
                    val inlineStats = formatInlineAccountStats(
                        followersCount = state.account.followersCount,
                        trackCount = state.account.trackCount,
                        missingToken = missingToken,
                        strings = strings
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(modifier = Modifier.size(64.dp)) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    border = BorderStroke(
                                        width = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.24f else 0.16f)
                                    ),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    AmplyArtwork(
                                        primaryUrl = effectiveAvatarUrl,
                                        fallbackUrl = serverAvatarFallback,
                                        contentDescription = displayName,
                                        preferLarge = true,
                                        placeholderBackground = MaterialTheme.colorScheme.primaryContainer,
                                        placeholderTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        placeholderContent = {
                                            if (displayLetter.isNotBlank()) {
                                                Text(
                                                    text = displayLetter.uppercase(),
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.Person,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(28.dp),
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                val isExpired = state.sessionStatus == SessionStatus.EXPIRED
                                Surface(
                                    shape = CircleShape,
                                    color = if (isExpired) {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    border = BorderStroke(2.dp, cardColor),
                                    modifier = Modifier
                                        .size(20.dp)
                                        .align(Alignment.BottomEnd)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isExpired) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                                            contentDescription = if (isExpired) strings.cloudNotSynced else "SoundCloud",
                                            tint = if (isExpired) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onPrimary
                                            },
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (cleanHandle.isNotBlank()) {
                                    Text(
                                        text = "@$cleanHandle",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = inlineStats,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (localCity.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = localCity,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (effectiveBio.isNotBlank()) {
                            Text(
                                text = effectiveBio,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val textToShare = profileShareUrl.ifBlank { displayName }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, textToShare)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(intent, strings.shareProfile))
                                }
                            },
                            shape = CircleShape,
                            border = BorderStroke(
                                width = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.34f else 0.45f)
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.shareProfile,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    modifier = Modifier.size(30.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Text(
                            text = if (state.isLoadingSession) strings.loadingProfile else strings.signInTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = strings.signInPromo,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (!state.isLoadingSession) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Button(
                                onClick = onOpenSoundCloudGoogleAuth,
                                enabled = !state.isSigningIn,
                                shape = CircleShape,
                                modifier = Modifier.height(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInBrowser,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (state.isSigningIn) strings.checkingSessionBtn else strings.signInBrowser,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Unified OLED settings/actions group
            if (state.account.isLoggedIn) {
                Surface(
                    shape = sectionShape,
                    color = cardColor,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleOnlineLikesSync(!state.onlineLikesSyncEnabled) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = strings.onlineLikesTitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (state.onlineLikesSyncEnabled) {
                                        strings.onlineLikesOnSub
                                    } else {
                                        strings.onlineLikesOffSub
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = state.onlineLikesSyncEnabled,
                                onCheckedChange = onToggleOnlineLikesSync
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 50.dp, end = 16.dp),
                            color = dividerColor
                        )
                        AccountActionRow(
                            icon = Icons.Rounded.Refresh,
                            title = if (state.isSyncingLibrary) strings.syncingLabel else strings.refreshFromSc,
                            subtitle = state.syncStatus ?: strings.refreshFromScSub,
                            enabled = !state.isSyncingLibrary,
                            showSpinner = state.isSyncingLibrary,
                            onClick = onSyncLibrary
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 50.dp, end = 16.dp),
                            color = dividerColor
                        )
                        AccountActionRow(
                            icon = Icons.Rounded.OpenInBrowser,
                            title = strings.reloginBrowser,
                            subtitle = strings.reloginRowSub,
                            enabled = !state.isSigningIn,
                            showSpinner = state.isSigningIn,
                            onClick = onOpenSoundCloudGoogleAuth
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 50.dp, end = 16.dp),
                            color = dividerColor
                        )
                        AccountActionRow(
                            icon = Icons.AutoMirrored.Rounded.Logout,
                            title = strings.signOut,
                            subtitle = null,
                            enabled = true,
                            showSpinner = false,
                            destructive = true,
                            showChevron = false,
                            onClick = onSignOut
                        )
                    }
                }

                // Quiet muted beta note + tappable ID copy line (no card / no border)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (strings.languageCode == "en") {
                            "Beta: playlists and follows stay local; only profile and likes sync with SoundCloud."
                        } else {
                            "Бета-режим: плейлисты и подписки хранятся локально; с SoundCloud синхронизируются профиль и лайки."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
                    )
                    if (state.account.userId.isNotBlank()) {
                        Text(
                            text = when {
                                idCopied && strings.languageCode == "en" -> "ID copied"
                                idCopied -> "ID скопирован"
                                else -> "ID: ${state.account.userId}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = if (idCopied) 0.85f else 0.44f
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(
                                        ClipData.newPlainText("SoundCloud ID", state.account.userId)
                                    )
                                    idCopied = true
                                }
                                .padding(vertical = 2.dp)
                        )
                    }
                }
            }

            if (state.authError != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = if (isOled) 0.36f else 0.85f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.40f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.authError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            if (!state.account.isLoggedIn && state.syncStatus != null) {
                Text(
                    text = state.syncStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AccountActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    enabled: Boolean,
    showSpinner: Boolean,
    destructive: Boolean = false,
    showChevron: Boolean = true,
    onClick: () -> Unit
) {
    val tint = if (destructive) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    }
    val titleColor = if (destructive) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.92f)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier.size(20.dp),
            contentAlignment = Alignment.Center
        ) {
            if (showSpinner) {
                CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun formatInlineAccountStats(
    followersCount: Int,
    trackCount: Int,
    missingToken: Boolean,
    strings: dev.amply.player.i18n.AmplyStrings
): String {
    val followersValue = formatAccountMetric(followersCount, missingToken, strings)
    val tracksValue = formatAccountMetric(trackCount, missingToken, strings)
    val followersWord = if (strings.languageCode == "ru") {
        ruPluralWord(followersCount, "подписчик", "подписчика", "подписчиков")
    } else {
        if (followersCount == 1) "follower" else "followers"
    }
    val tracksWord = if (strings.languageCode == "ru") {
        ruPluralWord(trackCount, "трек", "трека", "треков")
    } else {
        if (trackCount == 1) "track" else "tracks"
    }
    val followersPart = if (followersCount < 0) "${strings.followersLabel}: $followersValue" else "$followersValue $followersWord"
    val tracksPart = if (trackCount < 0) "${strings.tracksLabel}: $tracksValue" else "$tracksValue $tracksWord"
    return "$followersPart · $tracksPart"
}

private fun ruPluralWord(count: Int, one: String, few: String, many: String): String {
    val abs = if (count < 0) -count else count
    val mod100 = abs % 100
    val mod10 = abs % 10
    return when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
}

private fun formatAccountMetric(
    count: Int,
    missingToken: Boolean = false,
    strings: dev.amply.player.i18n.AmplyStrings
): String = if (count < 0) {
    if (missingToken) strings.noToken else "—"
} else {
    strings.formatFollowersCompact(count)
}

@Composable
fun StatsScreen(
    state: AmplyUiState,
    onBack: () -> Unit,
    onNavigateToSearch: (() -> Unit)? = null
) {
    AmplyStatsScreen(
        state = state,
        onBack = onBack,
        onNavigateToSearch = onNavigateToSearch
    )
}
