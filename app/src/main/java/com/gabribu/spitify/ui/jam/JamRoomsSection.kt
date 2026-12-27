package com.gabribu.spitify.ui.jam

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabribu.spitify.R
import com.gabribu.spitify.data.jam.SavedJamRoom

/** Zero-allocation 3-bar animated live indicator for the currently active Jam room. */
@Composable
fun LiveJamAudioBars(
    color: Color,
    modifier: Modifier = Modifier.size(width = 14.dp, height = 12.dp),
) {
    val transition = rememberInfiniteTransition(label = "jamLiveBars")
    val bar1 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "jamBar1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "jamBar2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(tween(480, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "jamBar3",
    )
    Canvas(modifier = modifier) {
        val barWidth = size.width / 5f
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val h1 = (size.height * bar1).coerceAtLeast(barWidth)
        val h2 = (size.height * bar2).coerceAtLeast(barWidth)
        val h3 = (size.height * bar3).coerceAtLeast(barWidth)
        drawRoundRect(color, Offset(0f, size.height - h1), Size(barWidth, h1), radius)
        drawRoundRect(color, Offset(barWidth * 2f, size.height - h2), Size(barWidth, h2), radius)
        drawRoundRect(color, Offset(barWidth * 4f, size.height - h3), Size(barWidth, h3), radius)
    }
}

/**
 * Shared Multi-Jam rooms list shown in both Spitify Jam and Amici:
 * highlights the currently active room ("In corso" + animated bars) and lists every
 * paused/saved room ("Da riprendere" + quick "Riprendi" button), plus "+ Nuova Jam".
 */
@Composable
fun JamRoomsSection(
    rooms: List<SavedJamRoom>,
    activeRoomCode: String?,
    onResumeRoom: (SavedJamRoom) -> Unit,
    onOpenActiveRoom: (SavedJamRoom) -> Unit,
    onCreateNewJam: () -> Unit,
    onRemoveRoom: (String) -> Unit,
    modifier: Modifier = Modifier,
    showEmptyState: Boolean = false,
    selfAvatarUrl: String? = null,
    selfDisplayName: String? = null,
) {
    if (rooms.isEmpty() && !showEmptyState) return

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.jam_rooms_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (rooms.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(primary.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = rooms.size.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = primary,
                        )
                    }
                }
            }

            Surface(
                onClick = onCreateNewJam,
                shape = CircleShape,
                color = primary.copy(alpha = 0.16f),
                contentColor = primary,
                border = BorderStroke(1.dp, primary.copy(alpha = 0.34f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.jam_new_btn).removePrefix("+ "),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }

        if (rooms.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.jam_rooms_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        } else {
            val ordered = rooms.sortedWith(
                compareByDescending<SavedJamRoom> {
                    activeRoomCode != null && it.roomCode.equals(activeRoomCode, ignoreCase = true)
                }.thenByDescending { it.updatedAtMs },
            )
            ordered.forEach { room ->
                val isLive = activeRoomCode != null && room.roomCode.equals(activeRoomCode, ignoreCase = true)
                val titleText = room.roomName.ifBlank { "Jam ${room.roomCode}" }
                val listenersText = when {
                    room.participants.isNotEmpty() -> {
                        val preview = room.participants.take(3).joinToString(", ")
                        if (room.participants.size > 3) "$preview +${room.participants.size - 3}" else preview
                    }
                    else -> stringResource(R.string.jam_participants_count, 1)
                }
                val trackText = if (room.lastTrackTitle.isNotBlank()) {
                    if (room.lastTrackArtist.isNotBlank()) {
                        "${room.lastTrackTitle} — ${room.lastTrackArtist}"
                    } else {
                        room.lastTrackTitle
                    }
                } else {
                    stringResource(R.string.jam_no_track_yet)
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isLive) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            width = if (isLive) 1.5.dp else 1.dp,
                            color = if (isLive) primary.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(20.dp),
                        )
                        .clickable {
                            if (isLive) onOpenActiveRoom(room) else onResumeRoom(room)
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        com.gabribu.spitify.ui.friends.FriendAvatar(
                            displayName = selfDisplayName?.takeIf { it.isNotBlank() } ?: titleText,
                            avatarUrl = selfAvatarUrl,
                            size = 40.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                // Status pill: In corso (animated audio bars) vs Da riprendere
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (isLive) primary.copy(alpha = 0.20f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    if (isLive) {
                                        LiveJamAudioBars(color = primary)
                                    }
                                    Text(
                                        text = stringResource(
                                            if (isLive) R.string.jam_status_live else R.string.jam_status_resumable,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isLive) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Text(
                                    text = "#${room.roomCode}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Group,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = listenersText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = if (isLive) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = trackText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isLive) primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (isLive) {
                            Surface(
                                onClick = { onOpenActiveRoom(room) },
                                shape = CircleShape,
                                color = primary,
                                contentColor = onPrimary,
                            ) {
                                Text(
                                    text = stringResource(R.string.jam_open_btn),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Surface(
                                    onClick = { onResumeRoom(room) },
                                    shape = CircleShape,
                                    color = primary,
                                    contentColor = onPrimary,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Text(
                                            text = stringResource(R.string.jam_resume_btn),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveRoom(room.roomCode) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.common_delete),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp),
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
