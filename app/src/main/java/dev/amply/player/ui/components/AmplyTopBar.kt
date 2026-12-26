package dev.amply.player.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.amply.player.i18n.LocalAmplyStrings
import dev.amply.player.model.AccountState
import dev.amply.player.ui.haptics.AmplyHaptics

@Composable
fun AmplyTopBar(
    account: AccountState,
    onAccountClick: () -> Unit,
    onStatsClick: () -> Unit,
    onTransferClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAmplyStrings.current
    val view = LocalView.current
    val initial = account.effectiveLetter.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"

    val statsInteraction = remember { MutableInteractionSource() }
    val settingsInteraction = remember { MutableInteractionSource() }
    val statsPressed by statsInteraction.collectIsPressedAsState()
    val settingsPressed by settingsInteraction.collectIsPressedAsState()
    val pressSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )
    val statsScale by animateFloatAsState(if (statsPressed) 0.90f else 1f, pressSpring, label = "topbar_stats_scale")
    val settingsScale by animateFloatAsState(if (settingsPressed) 0.90f else 1f, pressSpring, label = "topbar_settings_scale")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .clickable {
                    AmplyHaptics.lightTap(view)
                    onAccountClick()
                }
                .padding(vertical = 3.dp, horizontal = 4.dp)
        ) {
            val primaryAvatarUrl = if (account.isLoggedIn) {
                account.effectiveAvatarUrl.takeIf { it.isNotBlank() } ?: account.avatarUrl.takeIf { it.isNotBlank() }
            } else {
                null
            }
            val fallbackAvatarUrl = if (account.isLoggedIn) {
                account.avatarUrl.takeIf { it.isNotBlank() && it != primaryAvatarUrl }
            } else {
                null
            }
            val guestDesc = strings.guestSignInDesc
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (!account.isLoggedIn) {
                    Icon(
                        imageVector = Icons.Rounded.PersonOutline,
                        contentDescription = guestDesc,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    AmplyArtwork(
                        primaryUrl = primaryAvatarUrl,
                        fallbackUrl = fallbackAvatarUrl,
                        contentDescription = account.effectiveDisplayName,
                        preferLarge = true,
                        placeholderBackground = MaterialTheme.colorScheme.surfaceContainerHigh,
                        placeholderTint = MaterialTheme.colorScheme.primary,
                        placeholderContent = {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier.size(36.dp).clip(CircleShape)
                    )
                }
            }
            Text(
                text = "Amply",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = {
                    AmplyHaptics.lightTap(view)
                    onStatsClick()
                },
                interactionSource = statsInteraction,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .size(40.dp)
                    .graphicsLayer { scaleX = statsScale; scaleY = statsScale }
            ) {
                Icon(
                    imageVector = Icons.Rounded.BarChart,
                    contentDescription = strings.stats,
                    modifier = Modifier.size(20.dp)
                )
            }
            FilledTonalIconButton(
                onClick = {
                    AmplyHaptics.lightTap(view)
                    onSettingsClick()
                },
                interactionSource = settingsInteraction,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .size(40.dp)
                    .graphicsLayer { scaleX = settingsScale; scaleY = settingsScale }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = strings.settings,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
