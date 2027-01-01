package dev.amply.player.ui.screens

import dev.amply.player.ui.components.amplyIconImpulse

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import dev.amply.player.ui.components.AmplyFloatingSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.amply.player.BuildConfig
import dev.amply.player.R
import dev.amply.player.i18n.AmplyLanguageMode
import dev.amply.player.i18n.LocalAmplyStrings
import dev.amply.player.player.AmplyThemeMode
import dev.amply.player.player.AmplyUiState

private data class AccentPresetOption(
    val index: Int,
    val label: String,
    val color: Color
)

private val FixedAccentPresets = listOf(
    AccentPresetOption(0, "SoundCloud", Color(0xFFFF5500)),
    AccentPresetOption(1, "Ultraviolet", Color(0xFF9C27B0)),
    AccentPresetOption(2, "Mint", Color(0xFF00BFA5)),
    AccentPresetOption(3, "Ocean", Color(0xFF2979FF))
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: AmplyUiState,
    onBack: () -> Unit,
    onSelectThemeMode: (AmplyThemeMode) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectAccentPreset: (Int) -> Unit,
    onToggleHighQuality: (Boolean) -> Unit,
    onToggleGapless: (Boolean) -> Unit,
    onToggleCrossfade: (Boolean) -> Unit = {},
    onCrossfadeChange: (Float) -> Unit,
    onDelayBetweenTracksChange: (Int) -> Unit = {},
    onToggleHapticScrub: (Boolean) -> Unit = {},
    onSelectLanguageMode: (AmplyLanguageMode) -> Unit = {}
) {
    val strings = LocalAmplyStrings.current
    val haptics = LocalHapticFeedback.current
    val isOled = state.themeMode == AmplyThemeMode.OLED
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow
    val cardBorder = if (isOled) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f))
    } else {
        null
    }
    val inactiveTileBorder = if (isOled) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f))
    } else {
        null
    }
    val selectedTileBorder = BorderStroke(
        width = 1.25.dp,
        color = MaterialTheme.colorScheme.primary.copy(alpha = if (isOled) 0.65f else 0.45f)
    )
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isOled) 0.25f else 0.35f)
    val sectionShape = RoundedCornerShape(28.dp)
    val tileShape = RoundedCornerShape(18.dp)

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = remember(strings) { listOf(strings.tabCustomization, strings.tabAudio, strings.tabOther) }

    var showCrossfadeSheet by remember { mutableStateOf(false) }
    var showDelaySheet by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Text(
                        text = strings.settingsTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    val hapticsView = androidx.compose.ui.platform.LocalView.current
                    val (backPulse, bumpBack) = dev.amply.player.ui.components.rememberIconImpulseTrigger()
                    IconButton(
                        onClick = {
                            dev.amply.player.ui.haptics.AmplyHaptics.lightTap(hapticsView)
                            bumpBack()
                            onBack()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.back,
                            modifier = Modifier.amplyIconImpulse(backPulse, popScale = 1.06f, nudgeXDp = -2.5f)
                        )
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
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                divider = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                tabs.forEachIndexed { idx, title ->
                    val isSelected = selectedTab == idx
                    Tab(
                        selected = isSelected,
                        onClick = { selectedTab = idx },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    letterSpacing = (-0.1).sp
                                ),
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                            slideInVertically(
                                initialOffsetY = { it / 28 },
                                animationSpec = tween(200, easing = FastOutSlowInEasing)
                            )).togetherWith(fadeOut(tween(130, easing = FastOutLinearInEasing)))
                    },
                    label = "settings_tab_content"
                ) { tab ->
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (tab) {
                    0 -> {
                        val isSystemSelected = state.dynamicColorEnabled

                        // Language block placed at the very top of Customization tab.
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.languageSection,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "${strings.languageActiveLabel}: ${strings.resolvedLanguageName()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = sectionShape,
                                color = cardColor,
                                border = cardBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        AmplyLanguageMode.SYSTEM to strings.languageSystem,
                                        AmplyLanguageMode.RU to strings.languageRu,
                                        AmplyLanguageMode.EN to strings.languageEn
                                    ).forEach { (langMode, label) ->
                                        val selected = state.languageMode == langMode
                                        val langBg by animateColorAsState(
                                            targetValue = if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            label = "lang_bg_${langMode.name}"
                                        )
                                        val langFg by animateColorAsState(
                                            targetValue = if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            label = "lang_fg_${langMode.name}"
                                        )
                                        Surface(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectLanguageMode(langMode)
                                            },
                                            shape = tileShape,
                                            color = langBg,
                                            border = if (selected) selectedTileBorder else inactiveTileBorder,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 14.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = langFg
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingsSectionTitle(strings.colorTheme)
                            Surface(
                                shape = sectionShape,
                                color = cardColor,
                                border = cardBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val systemTileBg by animateColorAsState(
                                        targetValue = if (isSystemSelected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "system_tile_bg"
                                    )
                                    val systemTitleFg by animateColorAsState(
                                        targetValue = if (isSystemSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "system_title_fg"
                                    )
                                    Surface(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleDynamicColor(true)
                                        },
                                        shape = tileShape,
                                        color = systemTileBg,
                                        border = if (isSystemSelected) selectedTileBorder else inactiveTileBorder,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = strings.systemColorsTitle,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = systemTitleFg
                                                )
                                                Text(
                                                    text = strings.systemColorsSub,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (isSystemSelected) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.84f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.primary)
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.secondary)
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.tertiary)
                                                    )
                                                }
                                                if (isSystemSelected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.primary),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onPrimary,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val isMonochromeSelected = !isSystemSelected && state.accentPresetIndex == 4
                                    val monoTileBg by animateColorAsState(
                                        targetValue = if (isMonochromeSelected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "mono_tile_bg"
                                    )
                                    val monoTitleFg by animateColorAsState(
                                        targetValue = if (isMonochromeSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "mono_tile_fg"
                                    )
                                    Surface(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectAccentPreset(4)
                                        },
                                        shape = tileShape,
                                        color = monoTileBg,
                                        border = if (isMonochromeSelected) selectedTileBorder else inactiveTileBorder,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = strings.monochromeOledTitle,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = monoTitleFg
                                                )
                                                Text(
                                                    text = strings.monochromeOledSub,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (isMonochromeSelected) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.84f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f))
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
                                                    )
                                                }
                                                if (isMonochromeSelected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.primary),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onPrimary,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    FixedAccentPresets.chunked(2).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            rowItems.forEach { preset ->
                                                val selected = !isSystemSelected && state.accentPresetIndex == preset.index
                                                val tileBg by animateColorAsState(
                                                    targetValue = if (selected) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                                    },
                                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                                    label = "preset_bg_${preset.index}"
                                                )
                                                val tileFg by animateColorAsState(
                                                    targetValue = if (selected) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                                    label = "preset_fg_${preset.index}"
                                                )
                                                Surface(
                                                    onClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSelectAccentPreset(preset.index)
                                                    },
                                                    shape = tileShape,
                                                    color = tileBg,
                                                    border = if (selected) selectedTileBorder else inactiveTileBorder,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(18.dp)
                                                                .clip(CircleShape)
                                                                .background(preset.color)
                                                        )
                                                        Text(
                                                            text = preset.label,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            color = tileFg,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        if (selected) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Check,
                                                                contentDescription = null,
                                                                tint = tileFg,
                                                                modifier = Modifier.size(16.dp)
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

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingsSectionTitle(strings.darkThemeSection)
                            Surface(
                                shape = sectionShape,
                                color = cardColor,
                                border = cardBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        AmplyThemeMode.SYSTEM to strings.themeSystem,
                                        AmplyThemeMode.LIGHT to strings.themeLight,
                                        AmplyThemeMode.DARK to strings.themeDark
                                    ).forEach { (mode, label) ->
                                        val selected = state.themeMode == mode
                                        val modeBg by animateColorAsState(
                                            targetValue = if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            label = "mode_bg_${mode.name}"
                                        )
                                        val modeFg by animateColorAsState(
                                            targetValue = if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            label = "mode_fg_${mode.name}"
                                        )
                                        Surface(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectThemeMode(mode)
                                            },
                                            shape = tileShape,
                                            color = modeBg,
                                            border = if (selected) selectedTileBorder else inactiveTileBorder,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 14.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = modeFg
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingsSectionTitle(strings.audioQualitySection)
                            Surface(
                                shape = sectionShape,
                                color = cardColor,
                                border = cardBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    SettingsSwitchRow(
                                        title = strings.highQualityTitle,
                                        subtitle = strings.highQualitySub,
                                        checked = state.highQualityAudio,
                                        onCheckedChange = onToggleHighQuality
                                    )
                                    HorizontalDivider(color = dividerColor)
                                    SettingsSwitchRow(
                                        title = strings.gaplessTitle,
                                        subtitle = strings.gaplessSub,
                                        checked = state.gaplessPlayback,
                                        onCheckedChange = onToggleGapless
                                    )
                                    HorizontalDivider(color = dividerColor)
                                    SettingsTransitionRow(
                                        title = strings.crossfadeTitle,
                                        subtitle = strings.crossfadeSub,
                                        badgeText = if (state.crossfadeEnabled) {
                                            "${state.crossfadeSeconds.toInt()} ${strings.secondsShort}"
                                        } else {
                                            null
                                        },
                                        checked = state.crossfadeEnabled,
                                        onClick = { showCrossfadeSheet = true },
                                        onCheckedChange = { enabled ->
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleCrossfade(enabled)
                                            if (enabled) {
                                                showCrossfadeSheet = true
                                            }
                                        }
                                    )
                                    HorizontalDivider(color = dividerColor)
                                    SettingsTransitionRow(
                                        title = strings.trackDelayTitle,
                                        subtitle = strings.trackDelaySub,
                                        badgeText = if (state.delayBetweenTracksSec > 0) {
                                            "${state.delayBetweenTracksSec} ${strings.secondsShort}"
                                        } else {
                                            null
                                        },
                                        checked = state.delayBetweenTracksSec > 0,
                                        onClick = { showDelaySheet = true },
                                        onCheckedChange = { enabled ->
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (enabled) {
                                                val target = if (state.delayBetweenTracksSec > 0) state.delayBetweenTracksSec else 2
                                                onDelayBetweenTracksChange(target)
                                                showDelaySheet = true
                                            } else {
                                                onDelayBetweenTracksChange(0)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingsSectionTitle(strings.feedbackSection)
                            Surface(
                                shape = sectionShape,
                                color = cardColor,
                                border = cardBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(modifier = Modifier.padding(16.dp)) {
                                    SettingsSwitchRow(
                                        title = strings.hapticScrubTitle,
                                        subtitle = strings.hapticScrubSub,
                                        checked = state.hapticScrubEnabled,
                                        onCheckedChange = onToggleHapticScrub
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        val uriHandler = LocalUriHandler.current
                        val openLink: (String) -> Unit = remember(uriHandler) {
                            { url -> runCatching { uriHandler.openUri(url) } }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SettingsSectionTitle(strings.aboutSection)
                                Surface(
                                    shape = sectionShape,
                                    color = cardColor,
                                    border = cardBorder,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Amply",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "v${BuildConfig.VERSION_NAME}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Experimental SoundCloud client for Android with clean Material Design · GPL-3.0",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SettingsSectionTitle(strings.officialSourcesSection)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    OfficialSourceTile(
                                        iconResId = R.drawable.ic_brand_github,
                                        title = "GitHub",
                                        subtitle = strings.sourceGithubSub,
                                        shape = sectionShape,
                                        color = cardColor,
                                        border = cardBorder,
                                        onClick = { openLink("https://github.com/amphibiousx/amply-player") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OfficialSourceTile(
                                        iconResId = R.drawable.ic_brand_telegram,
                                        title = "Telegram",
                                        subtitle = strings.sourceTelegramSub,
                                        shape = sectionShape,
                                        color = cardColor,
                                        border = cardBorder,
                                        onClick = { openLink("https://t.me/amplydev") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
                }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    val currentDurationSec = state.crossfadeSeconds.toInt().coerceIn(1, 12)
    AudioTransitionSheet(
        visible = showCrossfadeSheet,
        title = strings.crossfadeTitle,
        subtitle = strings.crossfadeSheetSub,
        valueSec = currentDurationSec,
        isEnabled = state.crossfadeEnabled,
        valueRange = 1..12,
        presets = listOf(1, 2, 3, 5, 8, 12),
        secondsShort = strings.secondsShort,
        offLabel = strings.transitionOffLabel,
        turnOffLabel = strings.transitionTurnOff,
        doneLabel = strings.doneLabel,
        onValueChange = { sec -> onCrossfadeChange(sec.toFloat()) },
        onTurnOff = {
            onToggleCrossfade(false)
            showCrossfadeSheet = false
        },
        onDone = {
            if (!state.crossfadeEnabled) {
                onToggleCrossfade(true)
            }
            showCrossfadeSheet = false
        },
        onDismiss = { showCrossfadeSheet = false }
    )

    val delayEnabled = state.delayBetweenTracksSec > 0
    val previewDelaySec = if (delayEnabled) state.delayBetweenTracksSec.coerceIn(1, 5) else 2
    AudioTransitionSheet(
        visible = showDelaySheet,
        title = strings.trackDelayTitle,
        subtitle = strings.trackDelaySheetSub,
        valueSec = previewDelaySec,
        isEnabled = delayEnabled,
        valueRange = 1..5,
        presets = listOf(1, 2, 3, 4, 5),
        secondsShort = strings.secondsShort,
        offLabel = strings.transitionOffLabel,
        turnOffLabel = strings.transitionTurnOff,
        doneLabel = strings.doneLabel,
        onValueChange = { sec -> onDelayBetweenTracksChange(sec.coerceIn(1, 5)) },
        onTurnOff = {
            onDelayBetweenTracksChange(0)
            showDelaySheet = false
        },
        onDone = {
            if (!delayEnabled) {
                onDelayBetweenTracksChange(previewDelaySec)
            }
            showDelaySheet = false
        },
        onDismiss = { showDelaySheet = false }
    )
    }
}

@Composable
private fun AudioTransitionSheet(
    visible: Boolean,
    title: String,
    subtitle: String,
    valueSec: Int,
    isEnabled: Boolean,
    valueRange: IntRange,
    presets: List<Int>,
    secondsShort: String,
    offLabel: String,
    turnOffLabel: String,
    doneLabel: String,
    onValueChange: (Int) -> Unit,
    onTurnOff: () -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    AmplyFloatingSheet(
        visible = visible,
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (isEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = if (isEnabled) "$valueSec $secondsShort" else offLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { sec ->
                    val selected = isEnabled && valueSec == sec
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onValueChange(sec)
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$sec $secondsShort",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Slider(
                value = valueSec.toFloat(),
                onValueChange = { raw ->
                    val next = kotlin.math.round(raw).toInt().coerceIn(valueRange)
                    if (next != valueSec || !isEnabled) {
                        if (next != valueSec) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onValueChange(next)
                    }
                },
                valueRange = valueRange.first.toFloat()..valueRange.last.toFloat(),
                steps = (valueRange.last - valueRange.first - 1).coerceAtLeast(0)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onTurnOff) {
                    Text(
                        text = turnOffLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Button(
                    onClick = onDone,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = doneLabel,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsTransitionRow(
    title: String,
    subtitle: String,
    badgeText: String?,
    checked: Boolean,
    onClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badgeText != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
        val hapticsView = androidx.compose.ui.platform.LocalView.current
        Switch(
            checked = checked,
            onCheckedChange = {
                dev.amply.player.ui.haptics.AmplyHaptics.lightTap(hapticsView)
                onCheckedChange(it)
            }
        )
    }
}

@Composable
private fun OfficialSourceTile(
    iconResId: Int,
    title: String,
    subtitle: String,
    shape: RoundedCornerShape,
    color: Color,
    border: BorderStroke?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = color,
        border = border,
        modifier = modifier.height(108.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(id = iconResId),
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        val hapticsView = androidx.compose.ui.platform.LocalView.current
        Switch(
            checked = checked,
            onCheckedChange = {
                dev.amply.player.ui.haptics.AmplyHaptics.lightTap(hapticsView)
                onCheckedChange(it)
            }
        )
    }
}
