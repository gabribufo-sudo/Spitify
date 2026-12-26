package com.gabribu.spitify.ui.feed

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabribu.spitify.R
import com.gabribu.spitify.data.music.YouTubeMusicTrack
import com.gabribu.spitify.ui.common.ArtworkImage
import com.gabribu.spitify.ui.common.adaptiveContentWidth
import com.gabribu.spitify.ui.common.safeHorizontalContentPadding
import com.gabribu.spitify.ui.shell.FloatingNavDefaults
import com.gabribu.spitify.ui.stats.SpitifyEmblem
import com.gabribu.spitify.ui.stats.WrappedCyan
import com.gabribu.spitify.ui.stats.WrappedOrange
import com.gabribu.spitify.ui.stats.WrappedPink
import com.gabribu.spitify.ui.stats.WrappedViolet
import com.gabribu.spitify.ui.stats.WrappedYellow
import com.gabribu.spitify.ui.stats.currentWrappedYear
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassChrome
import com.gabribu.spitify.ui.theme.liquidGlassContainerColor

/**
 * Dedicated Home "Wrapped" tab view (music-only: zero podcasts or audiobooks).
 */
@Composable
internal fun HomeWrappedHub(
    topBarHeightDp: Dp,
    musicTracks: List<YouTubeMusicTrack>,
    onOpenWrapped: () -> Unit,
    onOpenJam: () -> Unit,
    onPlayTrack: (YouTubeMusicTrack, List<YouTubeMusicTrack>) -> Unit,
    onPlayTopList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val year = remember { currentWrappedYear() }
    val glassEnabled = LocalLiquidGlass.current
    val onlyMusic = remember(musicTracks) {
        musicTracks.filter {
            !it.artist.equals("Podcast", ignoreCase = true) &&
                !it.album.orEmpty().contains("audiobook", ignoreCase = true)
        }.take(12)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topBarHeightDp + 12.dp,
            bottom = FloatingNavDefaults.contentBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 2-column feature grid
        item(key = "wrapped_hub_grid") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .adaptiveContentWidth(maxWidth = 840.dp)
                    .safeHorizontalContentPadding()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WrappedHubTile(
                        title = stringResource(R.string.wrapped_hub_card_year, year),
                        icon = Icons.Rounded.GraphicEq,
                        accent = WrappedCyan,
                        glassEnabled = glassEnabled,
                        onClick = onOpenWrapped,
                        modifier = Modifier.weight(1f),
                    )
                    WrappedHubTile(
                        title = stringResource(R.string.wrapped_hub_party),
                        icon = Icons.Rounded.Group,
                        accent = WrappedViolet,
                        glassEnabled = glassEnabled,
                        onClick = onOpenJam,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WrappedHubTile(
                        title = stringResource(R.string.wrapped_hub_top_songs, year),
                        icon = Icons.Rounded.PlayArrow,
                        accent = WrappedPink,
                        glassEnabled = glassEnabled,
                        onClick = onPlayTopList,
                        modifier = Modifier.weight(1f),
                    )
                    WrappedHubTile(
                        title = stringResource(R.string.wrapped_hub_in_music, year),
                        icon = Icons.Rounded.AutoGraph,
                        accent = WrappedYellow,
                        glassEnabled = glassEnabled,
                        onClick = onOpenWrapped,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Thermal hero banner card
        item(key = "wrapped_hub_hero") {
            val shape = RoundedCornerShape(28.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .adaptiveContentWidth(maxWidth = 840.dp)
                    .safeHorizontalContentPadding()
                    .padding(horizontal = 14.dp)
                    .clip(shape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF141826),
                                WrappedViolet.copy(alpha = 0.72f),
                                WrappedPink.copy(alpha = 0.68f),
                                WrappedOrange.copy(alpha = 0.62f),
                            ),
                        ),
                    )
                    .border(
                        BorderStroke(
                            1.2.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.45f),
                                    WrappedCyan.copy(alpha = 0.60f),
                                    WrappedYellow.copy(alpha = 0.55f),
                                ),
                            ),
                        ),
                        shape,
                    )
                    .clickable(onClick = onOpenWrapped)
                    .padding(22.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SpitifyEmblem(size = 26.dp, thermalGradient = true)
                        Text(
                            text = "SPITIFY WRAPPED $year",
                            color = Color.White.copy(alpha = 0.90f),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                        )
                    }
                    Text(
                        text = stringResource(R.string.wrapped_hub_card_year, year),
                        color = Color.White,
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        text = stringResource(R.string.wrapped_hub_subtitle),
                        color = Color.White.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = onOpenWrapped,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.wrapped_hub_cta),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
            }
        }

        // "Solo per te" section (music only)
        if (onlyMusic.isNotEmpty()) {
            item(key = "wrapped_hub_solo_per_te_header") {
                Text(
                    text = stringResource(R.string.wrapped_hub_solo_per_te),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .adaptiveContentWidth(maxWidth = 840.dp)
                        .safeHorizontalContentPadding()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                )
            }
            items(onlyMusic, key = { "wrapped_pick_${it.videoId}_${it.title}" }) { track ->
                Surface(
                    onClick = { onPlayTrack(track, onlyMusic) },
                    shape = RoundedCornerShape(18.dp),
                    color = liquidGlassContainerColor(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        enabled = glassEnabled,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .adaptiveContentWidth(maxWidth = 840.dp)
                        .safeHorizontalContentPadding()
                        .padding(horizontal = 14.dp)
                        .liquidGlassChrome(RoundedCornerShape(18.dp), glassEnabled, LiquidGlassPreset.Card),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ArtworkImage(
                            name = track.title,
                            artist = track.artist,
                            embeddedUrl = track.artworkUrl,
                            fallbackIcon = Icons.Rounded.MusicNote,
                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Riproduci ${track.title}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedHubTile(
    title: String,
    icon: ImageVector,
    accent: Color,
    glassEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = liquidGlassContainerColor(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            enabled = glassEnabled,
        ),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.36f)),
        modifier = modifier
            .height(68.dp)
            .liquidGlassChrome(shape, glassEnabled, LiquidGlassPreset.Card),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                lineHeight = 16.sp,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
