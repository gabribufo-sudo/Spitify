package com.gabribu.spitify.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.gabribu.spitify.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.spitify.ui.common.ExpressiveInlineLoadingIndicator
import com.gabribu.spitify.ui.common.ExpressiveLoadingIndicator
import com.gabribu.spitify.ui.common.adaptiveContentWidth
import com.gabribu.spitify.ui.home.HomeStatsOption
import com.gabribu.spitify.ui.home.HomeStatsSource
import com.gabribu.spitify.ui.shell.FloatingNavDefaults

@Composable
fun ListeningStatsScreen(
    onBack: () -> Unit,
    onOpenWrapped: () -> Unit = {},
    viewModel: ListeningStatsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().adaptiveContentWidth(maxWidth = 860.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.stats_title)) }
                    Text(stringResource(R.string.stats_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = onOpenWrapped) { Text(stringResource(R.string.stats_wrapped)) }
                    ListeningSourceMenu(state.sources, state.selectedSource, viewModel::selectSource)
                    IconButton(onClick = viewModel::refresh, enabled = !state.isRefreshing) {
                        if (state.isRefreshing) ExpressiveInlineLoadingIndicator(size = 24.dp)
                        else Icon(Icons.Rounded.Refresh, "Refresh statistics")
                    }
                }
            }
        },
    ) { insets ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.Center) {
                ExpressiveLoadingIndicator(message = "Reading your listening history")
            }
            return@Scaffold
        }
        val error = state.error
        if (error != null) {
            Column(Modifier.fillMaxSize().padding(insets).padding(24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                Button(onClick = viewModel::refresh) { Text("Try again") }
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).adaptiveContentWidth(maxWidth = 860.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp,
                top = 8.dp, bottom = FloatingNavDefaults.contentBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your listening, in focus", style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold)
                    Text(state.selectedSource.label, style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(StatsTimeRange.entries) { range ->
                        val labelRes = when (range) {
                            StatsTimeRange.TODAY -> R.string.stats_time_range_today
                            StatsTimeRange.WEEK -> R.string.stats_time_range_week
                            StatsTimeRange.MONTH_TO_DATE -> R.string.stats_time_range_month_to_date
                            StatsTimeRange.YEAR_TO_DATE -> R.string.stats_time_range_year_to_date
                            StatsTimeRange.ALL_TIME -> R.string.stats_time_range_all_time
                        }
                        StatsFilterChip(stringResource(labelRes), state.selectedRange == range, { viewModel.setTimeRange(range) })
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryStatCard(stringResource(R.string.stats_plays), (if (state.totalsAreLowerBounds) "≥" else "") + state.totalPlays, Modifier.weight(1f),
                        MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    SummaryStatCard(stringResource(R.string.stats_recorded_time), state.totalListeningLabel, Modifier.weight(1f),
                        MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InsightMetric(stringResource(R.string.stats_tracks), state.uniqueTracks.toString(), Modifier.weight(1f))
                    InsightMetric(stringResource(R.string.stats_artists), state.uniqueArtists.toString(), Modifier.weight(1f))
                    InsightMetric(stringResource(R.string.stats_active_days), state.activeDays.toString(), Modifier.weight(1f))
                }
            }
            item {
                Text(state.scopeLabel, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.canSyncListenBrainz && (state.selectedSource == HomeStatsSource.LOCAL || state.isSyncingListenBrainz || !state.syncStatus.isNullOrBlank())) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.Sync, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = if (state.isSyncingListenBrainz) stringResource(R.string.stats_syncing_listenbrainz) else stringResource(R.string.stats_sync_listenbrainz),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = state.syncStatus ?: stringResource(R.string.stats_sync_listenbrainz_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                )
                            }
                            if (state.isSyncingListenBrainz) {
                                ExpressiveInlineLoadingIndicator(size = 20.dp)
                            } else {
                                Button(onClick = viewModel::syncListenBrainzToLocal) {
                                    Text(stringResource(R.string.stats_sync_listenbrainz))
                                }
                            }
                        }
                    }
                }
            }
            if (state.totalPlays == 0) {
                item {
                    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.BarChart, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                            Text(stringResource(R.string.stats_your_next_listen), style = MaterialTheme.typography.titleLarge)
                            Text(if (state.selectedSource == HomeStatsSource.LOCAL)
                                stringResource(R.string.stats_play_local_or_sync)
                                else stringResource(R.string.stats_no_dated_listens),
                                style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (state.timelineBars.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.stats_listening_timeline), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(TimelineMetric.PLAY_COUNT, TimelineMetric.LISTENING_TIME)) { metric ->
                                val labelRes = when (metric) {
                                    TimelineMetric.PLAY_COUNT -> R.string.stats_play_count
                                    TimelineMetric.LISTENING_TIME -> R.string.stats_listening_time
                                    TimelineMetric.AVG_SESSION -> R.string.stats_avg_session
                                }
                                StatsFilterChip(stringResource(labelRes), state.selectedTimelineMetric == metric,
                                    { viewModel.setTimelineMetric(metric) })
                            }
                        }
                        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                            Column(Modifier.padding(20.dp)) {
                                val rangeLabelRes = when (state.selectedRange) {
                                    StatsTimeRange.TODAY -> R.string.stats_time_range_today
                                    StatsTimeRange.WEEK -> R.string.stats_time_range_week
                                    StatsTimeRange.MONTH_TO_DATE -> R.string.stats_time_range_month_to_date
                                    StatsTimeRange.YEAR_TO_DATE -> R.string.stats_time_range_year_to_date
                                    StatsTimeRange.ALL_TIME -> R.string.stats_time_range_all_time
                                }
                                Text(stringResource(rangeLabelRes), style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(12.dp))
                                ListeningStatsBarChart(state.timelineBars)
                                Text("Tap a bar to see its value", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            if (state.activityHeatmap.isNotEmpty()) {
                item { ActivityHeatmapGrid(state.activityHeatmap) }
                item {
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.stats_longest_streak), style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.stats_consecutive_days), style = MaterialTheme.typography.bodySmall)
                            }
                            Text("${state.longestStreak}d", style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.stats_on_repeat), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(CategoryFilter.SONG, CategoryFilter.ARTIST, CategoryFilter.ALBUM)) { category ->
                            val labelRes = when (category) {
                                CategoryFilter.SONG -> R.string.stats_song
                                CategoryFilter.ARTIST -> R.string.stats_artist
                                CategoryFilter.ALBUM -> R.string.stats_album
                                CategoryFilter.GENRE -> R.string.stats_genre
                            }
                            StatsFilterChip(stringResource(labelRes), state.selectedCategory == category,
                                { viewModel.setCategory(category) })
                        }
                    }
                }
            }
            if (state.categoryItems.isEmpty()) {
                item { Text(stringResource(when (state.selectedCategory) {
                    CategoryFilter.SONG -> R.string.stats_no_song_rankings
                    CategoryFilter.ARTIST -> R.string.stats_no_artist_rankings
                    CategoryFilter.ALBUM -> R.string.stats_no_album_rankings
                    CategoryFilter.GENRE -> R.string.stats_no_genre_rankings
                }), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(state.categoryItems) { item -> RankedCategoryRow(item) }
            }
        }
    }
}

@Composable
private fun InsightMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ListeningSourceMenu(options: List<HomeStatsOption>, selected: HomeStatsSource, onSelect: (HomeStatsSource) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(onClick = { expanded = true }, shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.secondaryContainer) {
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(selected.label.substringBefore(" ("), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.ExpandMore, "Choose statistics provider", modifier = Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = {
                    Column {
                        Text(option.source.label)
                        if (option.username.isNotBlank()) Text(option.username, style = MaterialTheme.typography.bodySmall)
                    }
                }, trailingIcon = {
                    if (option.source == selected) Icon(Icons.Rounded.Check, null)
                }, onClick = { expanded = false; onSelect(option.source) })
            }
        }
    }
}

