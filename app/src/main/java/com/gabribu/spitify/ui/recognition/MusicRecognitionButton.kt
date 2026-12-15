package com.gabribu.spitify.ui.recognition

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.gabribu.spitify.R
import com.gabribu.spitify.data.recognition.RecognizedSong
import com.gabribu.spitify.ui.theme.LocalIsDarkTheme
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.isLiquidGlassBackdropSupported

/**
 * Top-bar Shazam recognition button styled identically to the soft translucent
 * Liquid Glass top-bar controls (no hard border) with an intertwined two-rings glyph.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MusicRecognitionButton(
    key: String,
    onSearchQuery: ((String) -> Unit)? = null,
    autoStart: Boolean = false,
) {
    val viewModel: MusicRecognitionViewModel = hiltViewModel(key = key)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val amplitude by viewModel.amplitude.collectAsStateWithLifecycle()
    val isResolvingPlay by viewModel.isResolvingPlay.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.start(context) else viewModel.onPermissionDenied()
    }

    val begin: () -> Unit = {
        val granted = runCatching {
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (granted) {
            viewModel.start(context)
        } else {
            runCatching { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                .onFailure { viewModel.onPermissionDenied() }
        }
    }

    LaunchedEffect(autoStart) { if (autoStart) begin() }

    val isGlass = LocalLiquidGlass.current && isLiquidGlassBackdropSupported()
    val isDark = LocalIsDarkTheme.current
    val containerColor = if (isGlass) {
        Color.White.copy(alpha = if (isDark) 0.12f else 0.20f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val contentColor = if (isGlass) {
        if (isDark) Color.White else Color.Black
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    FilledTonalIconButton(
        onClick = begin,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        modifier = Modifier.size(48.dp),
    ) {
        IntertwinedRingsIcon(
            color = contentColor,
            modifier = Modifier.size(22.dp),
        )
    }

    if (state != RecognitionState.Idle) {
        RecognitionSheet(
            state = state,
            amplitude = amplitude,
            isResolvingPlay = isResolvingPlay,
            onRetry = begin,
            onDismiss = viewModel::dismiss,
            onOpenSettings = {
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                viewModel.dismiss()
            },
            onPlay = viewModel::playSong,
            onSearch = { song -> viewModel.searchFor(song, onSearchQuery) },
        )
    }
}

/** Stylized intertwined two-rings recognition glyph. */
@Composable
private fun IntertwinedRingsIcon(
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 2.2.dp,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        val arcSize = Size(w * 0.56f, h * 0.56f)

        // Upper-left open ring interlocking toward center
        drawArc(
            color = color,
            startAngle = 135f,
            sweepAngle = 225f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, h * 0.14f),
            size = arcSize,
            style = stroke,
        )
        // Lower-right open ring interlocking with the upper ring
        drawArc(
            color = color,
            startAngle = -45f,
            sweepAngle = 225f,
            useCenter = false,
            topLeft = Offset(w * 0.30f, h * 0.30f),
            size = arcSize,
            style = stroke,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecognitionSheet(
    state: RecognitionState,
    amplitude: Float,
    isResolvingPlay: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlay: (RecognizedSong) -> Unit,
    onSearch: (RecognizedSong) -> Unit,
) {
    val sheetBackground = Color(0xFF14161A).copy(alpha = 0.96f)
    val accentColor = Color(0xFF1ED760)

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
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (state) {
                RecognitionState.Listening -> {
                    AudioReactiveRings(amplitude = amplitude, accentColor = accentColor)
                    Text(
                        stringResource(R.string.recognize_listening),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Text(
                        stringResource(R.string.recognize_listening_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = onDismiss) {
                        Text(
                            stringResource(R.string.recognize_cancel),
                            color = Color.White.copy(alpha = 0.75f),
                        )
                    }
                }

                RecognitionState.Identifying -> {
                    AudioReactiveRings(amplitude = 0.35f, accentColor = accentColor)
                    Text(
                        stringResource(R.string.recognize_identifying),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    TextButton(onClick = onDismiss) {
                        Text(
                            stringResource(R.string.recognize_cancel),
                            color = Color.White.copy(alpha = 0.75f),
                        )
                    }
                }

                is RecognitionState.Found -> {
                    val song = state.song
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!song.coverUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = song.coverUrl,
                                contentDescription = song.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(168.dp)
                                    .clip(RoundedCornerShape(16.dp)),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(48.dp),
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                song.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (song.artist.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    song.artist,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White.copy(alpha = 0.80f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (!song.album.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    song.album,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.60f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = { onPlay(song) },
                            enabled = !isResolvingPlay,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color(0xFF0A0C0E),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            if (isResolvingPlay) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF0A0C0E),
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    stringResource(R.string.recognize_play),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = { onSearch(song) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color.White.copy(alpha = 0.14f),
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.recognize_search),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    TextButton(onClick = onDismiss) {
                        Text(
                            stringResource(R.string.recognize_close),
                            color = Color.White.copy(alpha = 0.75f),
                        )
                    }
                }

                is RecognitionState.Failed -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(state.error.messageRes()),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (state.error == RecognitionError.PERMISSION) {
                        Button(
                            onClick = onOpenSettings,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color(0xFF0A0C0E),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text(
                                stringResource(R.string.recognize_open_settings),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        TextButton(onClick = onRetry) {
                            Text(
                                stringResource(R.string.recognize_retry),
                                color = Color.White,
                            )
                        }
                    } else {
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color(0xFF0A0C0E),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text(
                                stringResource(R.string.recognize_retry),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text(
                            stringResource(R.string.recognize_cancel),
                            color = Color.White.copy(alpha = 0.75f),
                        )
                    }
                }

                RecognitionState.Idle -> Unit
            }
        }
    }
}

/** Concentric rings animated in real time by live microphone sound amplitude. */
@Composable
private fun AudioReactiveRings(
    amplitude: Float,
    accentColor: Color,
) {
    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioNoBouncy,
        ),
        label = "micAmplitude",
    )
    val idlePulse = rememberInfiniteTransition(label = "listenPulse")
    val breath by idlePulse.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300), RepeatMode.Reverse),
        label = "breath",
    )
    val ripple by idlePulse.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Restart),
        label = "scanRipple",
    )

    val outerScale = 1.0f + (smoothAmp * 0.72f) + (breath * 0.14f)
    val midScale = 1.0f + (smoothAmp * 0.42f) + (breath * 0.08f)
    val outerAlpha = (0.12f + smoothAmp * 0.22f).coerceIn(0f, 0.40f)
    val midAlpha = (0.20f + smoothAmp * 0.25f).coerceIn(0f, 0.50f)

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(160.dp)) {
        Box(
            Modifier
                .size(84.dp)
                .scale(outerScale)
                .graphicsLayer { alpha = outerAlpha }
                .background(accentColor, CircleShape),
        )
        Box(
            Modifier
                .size(84.dp)
                .scale(midScale)
                .graphicsLayer { alpha = midAlpha }
                .background(accentColor, CircleShape),
        )
        Canvas(Modifier.size(160.dp)) {
            val radius = size.minDimension * (0.27f + 0.23f * ripple)
            val alpha = ((1f - ripple) * (0.28f + smoothAmp * 0.20f)).coerceIn(0f, 0.5f)
            drawCircle(
                color = accentColor.copy(alpha = alpha),
                radius = radius,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
        Box(
            Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            IntertwinedRingsIcon(
                color = accentColor,
                strokeWidth = 3.dp,
                modifier = Modifier.size(38.dp),
            )
        }
    }
}

private fun RecognitionError.messageRes() = when (this) {
    RecognitionError.PERMISSION -> R.string.recognize_error_permission
    RecognitionError.MICROPHONE -> R.string.recognize_error_mic
    RecognitionError.SILENCE -> R.string.recognize_error_silence
    RecognitionError.NO_MATCH -> R.string.recognize_error_no_match
    RecognitionError.RATE_LIMITED -> R.string.recognize_error_rate_limited
    RecognitionError.NETWORK -> R.string.recognize_error_network
}

