package dev.amply.player.ui.screens
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import dev.amply.player.ui.haptics.AmplyHaptics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.amply.player.ui.components.AmplyArtwork
import dev.amply.player.ui.components.amplyPressScale
import dev.amply.player.model.Track
import kotlin.math.roundToInt

private data class StatsHistoryEntry(
 val track: Track,
 val positionMs: Long,
 val lastPlayedEpochMs: Long
)
enum class AmplyStatsPeriod(val days: Int?) {
 WEEK(7),
 MONTH(30),
 YEAR(365),
 ALL(null)
}
private fun AmplyStatsPeriod.localizedLabel(s: dev.amply.player.i18n.AmplyStrings): String = when (this) {
 AmplyStatsPeriod.WEEK -> s.periodWeek
 AmplyStatsPeriod.MONTH -> s.periodMonth
 AmplyStatsPeriod.YEAR -> s.periodYear
 AmplyStatsPeriod.ALL -> s.periodAll
}
data class AmplyArtistStatItem(
 val name: String,
 val plays: Int,
 val artworkUrl: String? = null
)
data class AmplyGenreStatItem(
 val genre: String,
 val count: Int,
 val share: Float
)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmplyStatsScreen(
 history: List<StatsHistoryEntry>,
 favoriteIds: Set<String>,
 allTracks: List<Track>,
 accentColor: Color = MaterialTheme.colorScheme.primary,
 isLoading: Boolean = false,
 bottomInsetDp: Int = 124,
 onBack: () -> Unit,
 onShareSummary: (String) -> Unit = {}
,
    onNavigateToSearch: (() -> Unit)? = null
) {
 val strings = dev.amply.player.i18n.LocalAmplyStrings.current
 var selectedPeriod by remember { mutableStateOf(AmplyStatsPeriod.ALL) }
 var showCalcInfoDialog by remember { mutableStateOf(false) }
 var expandArtists by remember { mutableStateOf(false) }
 val hapticsView = LocalView.current
 val cutoffMs = remember(selectedPeriod, history) {
 val nowMs = System.currentTimeMillis()
 selectedPeriod.days?.let { nowMs - it * 86_400_000L }
 }
 val hasAnyHistory = remember(history) { history.isNotEmpty() }
    val filteredEntries = remember(history, cutoffMs) {
 if (cutoffMs == null) history else history.filter { it.lastPlayedEpochMs >= cutoffMs }
 }
 val totalMs = remember(filteredEntries) { filteredEntries.sumOf { it.positionMs.coerceAtLeast(0L) } }
 val uniqueTrackIds = remember(filteredEntries) { filteredEntries.map { it.track.id }.toSet() }
 val listenedTracksCount = uniqueTrackIds.size
 val trackById = remember(allTracks) { allTracks.associateBy { it.id } }
 val genreStats = remember(filteredEntries, trackById) {
 val counts = mutableMapOf<String, Int>()
 filteredEntries.forEach { entry ->
 val candidateGenre = trackById[entry.track.id]?.genre?.trim().orEmpty()
 val rawGenre = candidateGenre
 .takeIf { it.isNotBlank() && !it.equals("soundcloud", ignoreCase = true) }
 ?: inferGenreFromTitle(entry.track.title, entry.track.artist)
 counts[rawGenre] = (counts[rawGenre] ?: 0) + 1
 }
 val sorted = counts.entries.sortedByDescending { it.value }
 val total = sorted.sumOf { it.value }.coerceAtLeast(1)
 val top = sorted.take(4).map {
 AmplyGenreStatItem(it.key, it.value, it.value.toFloat() / total.toFloat())
 }
 val restCount = sorted.drop(4).sumOf { it.value }
 if (restCount > 0) {
 top + AmplyGenreStatItem(strings.statsOtherGenre, restCount, restCount.toFloat() / total.toFloat())
 } else {
 top
 }
 }
 val artistStats = remember(filteredEntries, trackById) {
 val map = mutableMapOf<String, Pair<Int, String?>>()
 filteredEntries.forEach { entry ->
 val name = entry.track.artist.ifBlank { strings.statsUnknownArtist }
 val art = entry.track.artworkUrl
 .ifBlank { trackById[entry.track.id]?.artworkUrl.orEmpty() }
 .takeIf { it.isNotBlank() }
 val prev = map[name]
 map[name] = ((prev?.first ?: 0) + 1) to (prev?.second ?: art)
 }
 map.entries
 .sortedByDescending { it.value.first }
 .map { AmplyArtistStatItem(it.key, it.value.first, it.value.second) }
 }
 val baseContainer = MaterialTheme.colorScheme.surfaceContainerLow
 val tileContainer = if (baseContainer == MaterialTheme.colorScheme.background) {
 MaterialTheme.colorScheme.surfaceContainer
 } else {
 baseContainer
 }
 val border = null
 val timeMetric = remember(totalMs, strings.languageCode) { formatTimeMetric(totalMs, strings) }
 val activeChipBg = MaterialTheme.colorScheme.primaryContainer
 val activeChipFg = MaterialTheme.colorScheme.onPrimaryContainer
 val inactiveChipBg = MaterialTheme.colorScheme.surfaceContainerHigh
 val inactiveChipFg = MaterialTheme.colorScheme.onSurfaceVariant
 Scaffold(
 containerColor = MaterialTheme.colorScheme.background,
 topBar = {
 TopAppBar(
 modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
 colors = TopAppBarDefaults.topAppBarColors(
 containerColor = MaterialTheme.colorScheme.background,
 titleContentColor = MaterialTheme.colorScheme.onSurface
 ),
 title = {
 Text(
 text = strings.stats,
 style = MaterialTheme.typography.headlineSmall,
 fontWeight = FontWeight.Bold
 )
 },
 navigationIcon = {
 IconButton(onClick = onBack) {
 Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
 }
 },
 )
 }
 ) { innerPadding ->
val safeBottomPadding = (bottomInsetDp.coerceAtLeast(112) + 20).dp
        when {
            isLoading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = tileContainer,
                            modifier = Modifier.weight(1f).height(96.dp)
                        ) {}
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = tileContainer,
                            modifier = Modifier.weight(1f).height(96.dp)
                        ) {}
                    }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = tileContainer,
                        modifier = Modifier.fillMaxWidth().height(120.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(0.6f).clip(CircleShape),
                                color = accentColor
                            )
                        }
                    }
                }
            }
            !hasAnyHistory -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = safeBottomPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Text(
                            text = strings.statsEmptyTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = strings.statsEmptySub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                val nav = onNavigateToSearch
                                if (nav != null) {
                                    nav()
                                } else {
                                    onBack()
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = strings.goToSearch,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            filteredEntries.isEmpty() -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .consumeWindowInsets(innerPadding),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = safeBottomPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Period Chips (custom pills with horizontal scroll fallback so RU labels never clip)
 item {
 StatsPeriodChipRow(
 selectedPeriod = selectedPeriod,
 strings = strings,
 activeChipBg = activeChipBg,
 activeChipFg = activeChipFg,
 inactiveChipBg = inactiveChipBg,
 inactiveChipFg = inactiveChipFg,
 onSelectPeriod = { period ->
 AmplyHaptics.lightTap(hapticsView)
 selectedPeriod = period
 }
 )
 }
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = tileContainer,
                            border = border,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = strings.statsPeriodEmpty,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .consumeWindowInsets(innerPadding),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = safeBottomPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Period Chips (custom pills with horizontal scroll fallback so RU labels never clip)
 item {
 StatsPeriodChipRow(
 selectedPeriod = selectedPeriod,
 strings = strings,
 activeChipBg = activeChipBg,
 activeChipFg = activeChipFg,
 inactiveChipBg = inactiveChipBg,
 inactiveChipFg = inactiveChipFg,
 onSelectPeriod = { period ->
 AmplyHaptics.lightTap(hapticsView)
 selectedPeriod = period
 }
 )
 }
                    // 2. Top Two Expressive Metric Tiles (strictly equal width & height)
 item {
 Row(
 modifier = Modifier
 .fillMaxWidth()
 .height(IntrinsicSize.Min),
 horizontalArrangement = Arrangement.spacedBy(12.dp)
 ) {
 Surface(
 shape = RoundedCornerShape(24.dp),
 color = tileContainer,
 border = border,
 modifier = Modifier
 .weight(1f)
 .fillMaxHeight()
 ) {
 Box(
 modifier = Modifier
 .fillMaxSize()
 .background(tileContainer)
 .padding(horizontal = 16.dp, vertical = 14.dp)
 ) {
 Column(
 verticalArrangement = Arrangement.spacedBy(6.dp),
 modifier = Modifier.fillMaxSize()
 ) {
 Text(
 text = timeMetric.value,
 style = MaterialTheme.typography.headlineLarge,
 fontWeight = FontWeight.Bold,
 color = MaterialTheme.colorScheme.onSurface,
 maxLines = 1,
 overflow = TextOverflow.Ellipsis
 )
 Text(
 text = timeMetric.label,
 style = MaterialTheme.typography.bodyMedium,
 color = MaterialTheme.colorScheme.onSurfaceVariant,
 maxLines = 2,
 overflow = TextOverflow.Ellipsis
 )
 }
 }
 }
 Surface(
 shape = RoundedCornerShape(24.dp),
 color = tileContainer,
 border = border,
 modifier = Modifier
 .weight(1f)
 .fillMaxHeight()
 ) {
 Column(
 modifier = Modifier
 .fillMaxSize()
 .padding(horizontal = 16.dp, vertical = 14.dp),
 verticalArrangement = Arrangement.spacedBy(6.dp)
 ) {
 Text(
 text = if (listenedTracksCount == 0) "—" else listenedTracksCount.toString(),
 style = MaterialTheme.typography.headlineLarge,
 fontWeight = FontWeight.Bold,
 color = MaterialTheme.colorScheme.onSurface
 )
 Text(
 text = pluralTracks(listenedTracksCount, strings),
 style = MaterialTheme.typography.bodyMedium,
 color = MaterialTheme.colorScheme.onSurfaceVariant,
 maxLines = 2,
 overflow = TextOverflow.Ellipsis
 )
 }
 }
 }
 }
 // 3. Genre Block (section header outside card)
 item {
 Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
 Row(
 modifier = Modifier
 .fillMaxWidth()
 .padding(horizontal = 4.dp),
 horizontalArrangement = Arrangement.SpaceBetween,
 verticalAlignment = Alignment.CenterVertically
 ) {
 Text(
 text = strings.statsGenreHeader,
 style = MaterialTheme.typography.titleLarge,
 fontWeight = FontWeight.SemiBold
 )
 Text(
 text = strings.statsPlaysCount(filteredEntries.size),
 style = MaterialTheme.typography.labelLarge,
 color = MaterialTheme.colorScheme.onSurfaceVariant
 )
 }
 Surface(
 shape = RoundedCornerShape(24.dp),
 color = tileContainer,
 border = border,
 modifier = Modifier.fillMaxWidth()
 ) {
 Column(
 modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
 verticalArrangement = Arrangement.spacedBy(10.dp)
 ) {
 when {
 isLoading -> {
 LinearProgressIndicator(
 modifier = Modifier.fillMaxWidth().clip(CircleShape),
 color = accentColor
 )
 }
 genreStats.isEmpty() -> {
 Text(
 text = strings.statsPeriodEmptyDot,
 style = MaterialTheme.typography.bodyMedium,
 color = MaterialTheme.colorScheme.onSurfaceVariant
 )
 }
 else -> {
 genreStats.forEachIndexed { idx, item ->
 val animatedShare by animateFloatAsState(
 targetValue = item.share.coerceIn(0.04f, 1f),
 animationSpec = tween(520),
 label = "genreBar"
 )
 Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
 Row(
 modifier = Modifier.fillMaxWidth(),
 horizontalArrangement = Arrangement.SpaceBetween
 ) {
 Text(
 text = item.genre,
 style = MaterialTheme.typography.bodyLarge,
 fontWeight = FontWeight.Medium,
 maxLines = 1,
 overflow = TextOverflow.Ellipsis,
 modifier = Modifier.weight(1f)
 )
 Spacer(modifier = Modifier.width(8.dp))
 Text(
 text = "${item.count} · ${(item.share * 100).roundToInt()}%",
 maxLines = 1,
 softWrap = false,
 style = MaterialTheme.typography.labelLarge,
 color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
 )
 }
 Box(
 modifier = Modifier
 .fillMaxWidth()
 .height(6.dp)
 .clip(CircleShape)
 .background(MaterialTheme.colorScheme.surfaceContainerHighest)
 ) {
 Box(
 modifier = Modifier
 .fillMaxWidth(animatedShare)
 .fillMaxHeight()
 .clip(CircleShape)
 .background(
 Brush.horizontalGradient(
 listOf(
 MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = (0.68f - idx * 0.1f).coerceAtLeast(0.32f)),
 MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = (0.50f - idx * 0.08f).coerceAtLeast(0.24f))
 )
 )
 )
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
 // 4. Most Listened Artists Block (no outer wrapper card; individual artist cards directly on screen)
 item {
 val visibleArtists = if (expandArtists) artistStats else artistStats.take(5)
 val leaderPlays = artistStats.firstOrNull()?.plays?.coerceAtLeast(1) ?: 1
 Column(
 modifier = Modifier.fillMaxWidth(),
 verticalArrangement = Arrangement.spacedBy(10.dp)
 ) {
 Row(
 modifier = Modifier
 .fillMaxWidth()
 .padding(horizontal = 4.dp),
 horizontalArrangement = Arrangement.SpaceBetween,
 verticalAlignment = Alignment.CenterVertically
 ) {
 Row(
 verticalAlignment = Alignment.CenterVertically,
 horizontalArrangement = Arrangement.spacedBy(6.dp),
 modifier = Modifier.weight(1f)
 ) {
 Text(
 text = strings.statsTopArtists,
 style = MaterialTheme.typography.titleMedium,
 fontWeight = FontWeight.SemiBold,
 maxLines = 2,
 overflow = TextOverflow.Ellipsis,
 modifier = Modifier.weight(1f, fill = false)
 )
 IconButton(
 onClick = { showCalcInfoDialog = true },
 modifier = Modifier.size(26.dp)
 ) {
 Icon(
 imageVector = Icons.Rounded.Info,
 contentDescription = strings.statsCalcInfoTitle,
 tint = MaterialTheme.colorScheme.onSurfaceVariant,
 modifier = Modifier.size(18.dp)
 )
 }
 }
 if (artistStats.size > 5) {
 TextButton(onClick = { expandArtists = !expandArtists }) {
 Text(if (expandArtists) strings.statsCollapse else strings.statsAllArtists(artistStats.size))
 Icon(
 imageVector = if (expandArtists) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
 contentDescription = null
 )
 }
 }
 }
 if (artistStats.isEmpty()) {
 Text(
 text = strings.statsPeriodEmptyDot,
 style = MaterialTheme.typography.bodyMedium,
 color = MaterialTheme.colorScheme.onSurfaceVariant,
 modifier = Modifier.padding(horizontal = 4.dp)
 )
 } else {
 Column(
 modifier = Modifier
 .fillMaxWidth()
 .animateContentSize(),
 verticalArrangement = Arrangement.spacedBy(8.dp)
 ) {
 visibleArtists.forEachIndexed { idx, artist ->
 val ratio by animateFloatAsState(
 targetValue = (artist.plays.toFloat() / leaderPlays.toFloat()).coerceIn(0.08f, 1f),
 animationSpec = tween(500),
 label = "artistRatio"
 )
 Surface(
 shape = RoundedCornerShape(18.dp),
 color = tileContainer,
 border = border,
 modifier = Modifier.fillMaxWidth()
 ) {
 Row(
 modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
 verticalAlignment = Alignment.CenterVertically,
 horizontalArrangement = Arrangement.spacedBy(10.dp)
 ) {
 Text(
 text = "${idx + 1}",
 style = MaterialTheme.typography.bodyMedium,
 fontWeight = FontWeight.Bold,
 textAlign = androidx.compose.ui.text.style.TextAlign.Center,
 color = if (idx == 0) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
 modifier = Modifier.width(24.dp)
 )
 Box(
 modifier = Modifier
 .size(38.dp)
 .clip(CircleShape)
 .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
 .border(1.dp, accentColor.copy(alpha = 0.10f), CircleShape),
 contentAlignment = Alignment.Center
 ) {
 if (!artist.artworkUrl.isNullOrBlank() && !artist.artworkUrl.equals("null", ignoreCase = true)) {
 AmplyArtwork(
 primaryUrl = artist.artworkUrl,
 contentDescription = artist.name,
 preferLarge = false,
 placeholderBackground = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
 placeholderTint = accentColor,
 modifier = Modifier.fillMaxSize()
 )
 } else {
 Text(
 text = artist.name.take(1).uppercase(),
 style = MaterialTheme.typography.titleMedium,
 fontWeight = FontWeight.Bold,
 color = accentColor
 )
 }
 }
 Column(
 modifier = Modifier.weight(1f),
 verticalArrangement = Arrangement.spacedBy(4.dp)
 ) {
 Text(
 text = artist.name,
 style = MaterialTheme.typography.bodyMedium,
 fontWeight = FontWeight.SemiBold,
 maxLines = 1,
 overflow = TextOverflow.Ellipsis
 )
 Text(
 text = strings.statsArtistPlays(artist.plays),
 style = MaterialTheme.typography.labelSmall,
 color = MaterialTheme.colorScheme.onSurfaceVariant
 )
 Box(
 modifier = Modifier
 .fillMaxWidth()
 .height(3.dp)
 .clip(CircleShape)
 .background(MaterialTheme.colorScheme.surfaceContainerHighest)
 ) {
 Box(
 modifier = Modifier
 .fillMaxWidth(ratio)
 .fillMaxHeight()
 .clip(CircleShape)
 .background(accentColor)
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
                }
            }
        }
 }
 if (showCalcInfoDialog) {
  val dialogBg = if (MaterialTheme.colorScheme.background == Color.Black) {
   Color(0xFF141414)
  } else {
   MaterialTheme.colorScheme.surfaceContainerLow
  }
  Dialog(onDismissRequest = { showCalcInfoDialog = false }) {
   Surface(
    shape = RoundedCornerShape(28.dp),
    color = dialogBg,
    tonalElevation = 0.dp,
    modifier = Modifier.fillMaxWidth()
   ) {
    Column(modifier = Modifier.fillMaxWidth()) {
     Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
       .fillMaxWidth()
       .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 14.dp)
     ) {
      Text(
       text = strings.statsCalcInfoTitle,
       style = MaterialTheme.typography.titleLarge,
       fontWeight = FontWeight.SemiBold,
       color = MaterialTheme.colorScheme.onSurface,
       textAlign = TextAlign.Center,
       maxLines = 2,
       overflow = TextOverflow.Ellipsis,
       modifier = Modifier.fillMaxWidth()
      )
     }
     Column(
      modifier = Modifier
       .fillMaxWidth()
       .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
     ) {
      CalcRuleRow(
       icon = Icons.Rounded.CheckCircleOutline,
       text = strings.statsCalcRuleVerified
      )
      CalcRuleRow(
       icon = Icons.Rounded.Schedule,
       text = strings.statsCalcRuleThreshold
      )
      CalcRuleRow(
       icon = Icons.Rounded.PauseCircleOutline,
       text = strings.statsCalcRuleExcluded
      )
     }
     Button(
      onClick = { showCalcInfoDialog = false },
      shape = RoundedCornerShape(50),
      colors = ButtonDefaults.buttonColors(
       containerColor = MaterialTheme.colorScheme.secondaryContainer,
       contentColor = MaterialTheme.colorScheme.onSecondaryContainer
      ),
      elevation = ButtonDefaults.buttonElevation(
       defaultElevation = 0.dp,
       pressedElevation = 0.dp,
       focusedElevation = 0.dp,
       hoveredElevation = 0.dp,
       disabledElevation = 0.dp
      ),
      modifier = Modifier
       .fillMaxWidth()
       .padding(start = 24.dp, end = 24.dp, bottom = 20.dp)
       .height(46.dp)
     ) {
      Text(
       text = strings.understood,
       style = MaterialTheme.typography.labelLarge,
       fontWeight = FontWeight.SemiBold,
       maxLines = 1,
       overflow = TextOverflow.Ellipsis
      )
     }
    }
   }
  }
 }
}

@Composable
private fun CalcRuleRow(
 icon: ImageVector,
 text: String
) {
 Row(
  modifier = Modifier.fillMaxWidth(),
  horizontalArrangement = Arrangement.spacedBy(12.dp),
  verticalAlignment = Alignment.Top
 ) {
  Icon(
   imageVector = icon,
   contentDescription = null,
   tint = MaterialTheme.colorScheme.primary,
   modifier = Modifier
    .padding(top = 1.dp)
    .size(20.dp)
  )
  Text(
   text = text,
   style = MaterialTheme.typography.bodyMedium,
   color = MaterialTheme.colorScheme.onSurfaceVariant,
   modifier = Modifier.weight(1f)
  )
 }
}
@Composable
fun AmplyStatsScreen(
 state: dev.amply.player.player.AmplyUiState,
 accentColor: Color = MaterialTheme.colorScheme.primary,
 bottomInsetDp: Int = 124,
 onBack: () -> Unit,
 onShareSummary: (String) -> Unit = {}
,
    onNavigateToSearch: (() -> Unit)? = null
) {
 val strings = dev.amply.player.i18n.LocalAmplyStrings.current
 val history = remember(state.playHistory, state.allKnownTracks, state.queue, strings.statsTrackFallback) {
  val known = buildMap<String, Track> {
   state.queue.forEach { put(it.id, it) }
   state.allKnownTracks.forEach { (k, v) -> put(k, v) }
  }
  state.playHistory.map { ev ->
   val track = known[ev.trackId] ?: Track(
    id = ev.trackId,
    title = strings.statsTrackFallback,
    artist = ev.artist,
    durationMs = ev.playedMs,
    genre = ev.genre,
    artworkUrl = ""
   )
   StatsHistoryEntry(
    track = track,
    positionMs = ev.playedMs.coerceAtLeast(0L),
    lastPlayedEpochMs = ev.timestampMs
   )
  }
 }
 val allTracks = remember(state.allKnownTracks, state.queue) {
 (state.allKnownTracks.values + state.queue).distinctBy { it.id }
 }
 AmplyStatsScreen(
        history = history,
        favoriteIds = state.favoriteTrackIds,
        allTracks = allTracks,
        accentColor = accentColor,
        isLoading = state.isSearching,
        bottomInsetDp = bottomInsetDp,
        onBack = onBack,
        onShareSummary = onShareSummary,
        onNavigateToSearch = onNavigateToSearch
    )
}
private data class TimeMetricDisplay(val value: String, val label: String)

@Composable
private fun StatsPeriodChipRow(
    selectedPeriod: AmplyStatsPeriod,
    strings: dev.amply.player.i18n.AmplyStrings,
    activeChipBg: Color,
    activeChipFg: Color,
    inactiveChipBg: Color,
    inactiveChipFg: Color,
    onSelectPeriod: (AmplyStatsPeriod) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AmplyStatsPeriod.entries.forEach { period ->
            val active = period == selectedPeriod
            val chipWeight = when (period) {
                AmplyStatsPeriod.WEEK -> 0.95f
                AmplyStatsPeriod.MONTH -> 0.90f
                AmplyStatsPeriod.YEAR -> 0.65f
                AmplyStatsPeriod.ALL -> 1.50f
            }
            val cornerDp by animateDpAsState(
                targetValue = if (active) 24.dp else 14.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "chipCorner_${period.name}"
            )
            val bgColor by animateColorAsState(
                targetValue = if (active) activeChipBg else inactiveChipBg,
                animationSpec = tween(220),
                label = "chipBg_${period.name}"
            )
            val fgColor by animateColorAsState(
                targetValue = if (active) activeChipFg else inactiveChipFg,
                animationSpec = tween(220),
                label = "chipFg_${period.name}"
            )
            val chipInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Surface(
                onClick = { onSelectPeriod(period) },
                interactionSource = chipInteraction,
                shape = RoundedCornerShape(cornerDp),
                color = bgColor,
                modifier = Modifier
                    .weight(chipWeight)
                    .heightIn(min = 36.dp)
                    .amplyPressScale(chipInteraction, 0.95f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = period.localizedLabel(strings),
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        color = fgColor,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = androidx.compose.ui.unit.TextUnit(12.5f, androidx.compose.ui.unit.TextUnitType.Sp),
                            letterSpacing = androidx.compose.ui.unit.TextUnit(-0.1f, androidx.compose.ui.unit.TextUnitType.Sp)
                        ),
                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
private fun formatTimeMetric(ms: Long, strings: dev.amply.player.i18n.AmplyStrings): TimeMetricDisplay {
 if (ms <= 0L) return TimeMetricDisplay("—", strings.statsListenedLabel)
 val totalMinutes = (ms / 60_000L).coerceAtLeast(1L)
 return if (totalMinutes < 60L) {
 TimeMetricDisplay(strings.statsDurationShort(0L, totalMinutes), strings.statsMinutesLabel(totalMinutes.toInt()))
 } else {
 val hours = totalMinutes / 60L
 val remMin = totalMinutes % 60L
 TimeMetricDisplay(strings.statsDurationShort(hours, remMin), strings.statsHoursLabel())
 }
}
private fun pluralTracks(n: Int, strings: dev.amply.player.i18n.AmplyStrings): String =
 strings.statsTracksLabel(n)
private fun inferGenreFromTitle(title: String, artist: String): String {
 val hay = "$title $artist".lowercase()
 return when {
 "phonk" in hay || "drift" in hay -> "Phonk"
 "rap" in hay || "hip" in hay || "drill" in hay || "trap" in hay -> "Hip-hop & Rap"
 "remix" in hay || "house" in hay || "techno" in hay || "edm" in hay -> "Electronic"
 "rock" in hay || "metal" in hay || "punk" in hay -> "Rock"
 else -> "Pop"
 }
}
