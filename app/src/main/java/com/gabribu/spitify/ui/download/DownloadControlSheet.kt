package com.gabribu.spitify.ui.download

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.spitify.R
import com.gabribu.spitify.data.download.DownloadProgress
import com.gabribu.spitify.data.local.db.DownloadedTrackEntity
import com.gabribu.spitify.ui.common.ArtworkImage
import com.gabribu.spitify.ui.player.LocalMusicPlayer
import com.gabribu.spitify.ui.settings.DownloadsViewModel
import com.gabribu.spitify.ui.settings.formatBytes

/**
 * Dark Liquid Glass "Controllo Download" modal with two tabs ("In corso / Coda" and "Scaricati"),
 * supporting Pause/Resume, Cancel, Delete, and instant offline Play.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadControlSheet(
    onDismiss: () -> Unit,
    viewModel: DownloadsViewModel = hiltViewModel(),
) {
    val activeMap by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.allDownloadedTracks.collectAsStateWithLifecycle()
    val totalBytes by viewModel.allTotalBytes.collectAsStateWithLifecycle()
    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val musicPlayer = LocalMusicPlayer.current
    val playbackState by musicPlayer.chromeState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshDeviceDownloads()
    }

    LaunchedEffect(Unit) {
        viewModel.refreshDeviceDownloads()
    }

    val queueItems = remember(activeMap) {
        activeMap.values
            .filter { !it.isFinished }
            .sortedWith(
                compareBy<DownloadProgress> { it.isPaused }
                    .thenBy { it.error != null }
                    .thenBy { it.title.lowercase() },
            )
    }

    var selectedTab by remember {
        mutableIntStateOf(if (queueItems.isNotEmpty()) 0 else 1)
    }

    var trackAwaitingConsent by remember { mutableStateOf<DownloadedTrackEntity?>(null) }
    val deleteConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        trackAwaitingConsent?.let { track ->
            viewModel.onDeleteConsentResult(track, result.resultCode == Activity.RESULT_OK)
        }
        trackAwaitingConsent = null
    }
    val deleteFailedMsg = stringResource(R.string.dl_delete_failed)
    LaunchedEffect(viewModel) {
        viewModel.deleteEvents.collect { event ->
            when (event) {
                is DownloadsViewModel.DeleteEvent.NeedsConsent -> {
                    trackAwaitingConsent = event.track
                    runCatching {
                        deleteConsentLauncher.launch(
                            IntentSenderRequest.Builder(event.request).build(),
                        )
                    }.onFailure {
                        trackAwaitingConsent = null
                        Toast.makeText(context, deleteFailedMsg, Toast.LENGTH_SHORT).show()
                    }
                }
                DownloadsViewModel.DeleteEvent.Failed ->
                    Toast.makeText(context, deleteFailedMsg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val sheetBackground = Color(0xFF14161A).copy(alpha = 0.96f)
    val accentColor = MaterialTheme.colorScheme.primary
    val cardColor = Color.White.copy(alpha = 0.08f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = sheetBackground,
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 6.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dl_control_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = stringResource(
                            R.string.dl_control_summary_count,
                            downloadedTracks.size,
                            formatBytes(totalBytes),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.recognize_close),
                        tint = Color.White.copy(alpha = 0.78f),
                    )
                }
            }

            // Two-tab glass pill switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ControlTabPill(
                    label = stringResource(R.string.dl_tab_queue),
                    badgeCount = queueItems.size,
                    selected = selectedTab == 0,
                    accentColor = accentColor,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f),
                )
                ControlTabPill(
                    label = stringResource(R.string.dl_tab_downloaded),
                    badgeCount = downloadedTracks.size,
                    selected = selectedTab == 1,
                    accentColor = accentColor,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 460.dp),
            ) {
                if (selectedTab == 0) {
                    if (queueItems.isEmpty()) {
                        EmptyControlTab(
                            title = stringResource(R.string.dl_queue_empty),
                            subtitle = stringResource(R.string.dl_queue_empty_sub),
                            accentColor = accentColor,
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(queueItems, key = { it.key }) { item ->
                                QueueItemCard(
                                    item = item,
                                    cardColor = cardColor,
                                    accentColor = accentColor,
                                    onPause = { viewModel.pauseDownload(item.key) },
                                    onResume = { viewModel.resumeDownload(item.key) },
                                    onCancel = { viewModel.cancelDownload(item.key) },
                                )
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!hasAudioPermission) {
                            Surface(
                                onClick = { audioPermissionLauncher.launch(viewModel.requiredAudioPermission()) },
                                shape = RoundedCornerShape(16.dp),
                                color = accentColor.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.dl_device_permission_cta),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                        Text(
                                            text = stringResource(R.string.dl_device_permission_sub),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.72f),
                                        )
                                    }
                                }
                            }
                        }

                        if (downloadedTracks.isEmpty()) {
                            EmptyControlTab(
                                title = stringResource(R.string.dl_empty_title),
                                subtitle = stringResource(R.string.dl_empty_hint),
                                accentColor = accentColor,
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(downloadedTracks, key = { it.id }) { track ->
                                    val isPlayingThis = playbackState.isPlaying &&
                                        playbackState.current?.title.equals(track.title, ignoreCase = true) &&
                                        playbackState.current?.artist.equals(track.artist, ignoreCase = true)

                                    DownloadedControlCard(
                                        track = track,
                                        isPlaying = isPlayingThis,
                                        cardColor = cardColor,
                                        accentColor = accentColor,
                                        onPlay = { viewModel.playTrack(track, downloadedTracks) },
                                        onDelete = { viewModel.deleteTrack(track) },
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

@Composable
private fun ControlTabPill(
    label: String,
    badgeCount: Int,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent
    val fg = if (selected) Color.White else Color.White.copy(alpha = 0.65f)
    Row(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (badgeCount > 0) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) accentColor else Color.White.copy(alpha = 0.18f))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) Color(0xFF0A0C0E) else Color.White,
                )
            }
        }
    }
}

@Composable
private fun QueueItemCard(
    item: DownloadProgress,
    cardColor: Color,
    accentColor: Color,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
) {
    val progressFloat by animateFloatAsState(
        targetValue = (item.progressPercent / 100f).coerceIn(0f, 1f),
        label = "dlControlProgress",
    )
    val pausedLabel = stringResource(R.string.dl_paused_status)
    val queuedLabel = stringResource(R.string.dl_queued_status)
    val statusText = when {
        item.error != null -> "${item.artist} \u2022 ${item.error}"
        item.isPaused -> "${item.artist} \u2022 $pausedLabel (${item.progressPercent}%)"
        item.isWaitingForConnection -> "${item.artist} \u2022 Waiting for connection \u2022 ${item.progressPercent}%"
        item.progressPercent == 0 && item.bytesDownloaded == 0L -> "${item.artist} \u2022 $queuedLabel"
        else -> "${item.artist} \u2022 ${item.formatBadge} \u2022 ${item.progressPercent}%"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardColor)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Download,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.error != null) MaterialTheme.colorScheme.error else Color.White.copy(alpha = 0.68f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (item.isPaused || item.error != null) {
                IconButton(
                    onClick = onResume,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.dl_resume),
                        tint = accentColor,
                    )
                }
            } else {
                IconButton(
                    onClick = onPause,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Rounded.Pause,
                        contentDescription = stringResource(R.string.dl_pause),
                        tint = Color.White,
                    )
                }
            }

            IconButton(
                onClick = onCancel,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.dl_cancel),
                    tint = Color.White.copy(alpha = 0.72f),
                )
            }
        }

        LinearProgressIndicator(
            progress = { progressFloat },
            color = if (item.isPaused) Color.White.copy(alpha = 0.45f) else accentColor,
            trackColor = Color.White.copy(alpha = 0.14f),
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape),
        )
    }
}

@Composable
private fun DownloadedControlCard(
    track: DownloadedTrackEntity,
    isPlaying: Boolean,
    cardColor: Color,
    accentColor: Color,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardColor)
            .clickable(onClick = onPlay)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(
            name = track.title,
            artist = track.artist,
            embeddedUrl = track.artworkUrl,
            fallbackIcon = Icons.Rounded.MusicNote,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isPlaying) accentColor else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${track.artist} \u2022 ${track.formatBadge} \u2022 ${formatBytes(track.fileSizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            onClick = onPlay,
            shape = CircleShape,
            color = accentColor.copy(alpha = 0.18f),
            contentColor = accentColor,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.dl_play_offline_cd),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.common_delete),
                tint = Color.White.copy(alpha = 0.70f),
            )
        }
    }
}

@Composable
private fun EmptyControlTab(
    title: String,
    subtitle: String,
    accentColor: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Download,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.65f),
            textAlign = TextAlign.Center,
        )
    }
}

