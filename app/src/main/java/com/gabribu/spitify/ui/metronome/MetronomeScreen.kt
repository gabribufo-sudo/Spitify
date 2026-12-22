package com.gabribu.spitify.ui.metronome

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.core.analysis.DownloadedTrackProvider
import com.gabribu.core.analysis.TrackProvider
import com.gabribu.spitify.ui.common.MetronomeIcons
import com.gabribu.spitify.ui.common.adaptiveContentWidth
import com.gabribu.spitify.ui.player.InstrumentMixerPanel
import com.gabribu.spitify.ui.player.LocalPlayerLyricsState
import com.gabribu.spitify.ui.player.ProStudioSheet
import com.gabribu.spitify.ui.player.ProStudioTab
import com.gabribu.spitify.ui.player.BeatMode
import com.gabribu.spitify.ui.player.ClickSound
import com.gabribu.spitify.ui.player.InternalTrackAnalyzer
import com.gabribu.spitify.ui.player.LocalMusicPlayer
import com.gabribu.spitify.ui.player.Media3PositionClock
import com.gabribu.spitify.playback.NativeAudioEngine
import com.gabribu.spitify.ui.player.PrecisionMetronomeEngine
import com.gabribu.spitify.ui.player.Subdivision
import com.gabribu.spitify.ui.player.TapTempoDetector
import com.gabribu.spitify.ui.shell.FloatingNavDefaults
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassChrome
import com.gabribu.spitify.ui.theme.liquidGlassContainerColor
import com.gabribu.spitify.ui.settings.SettingsViewModel
import com.gabribu.spitify.ui.settings.EqualizerDialog
import com.gabribu.spitify.ui.settings.autoeq.AutoEqDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/**
 * Professional Studio Metronome Screen with Liquid Glass aesthetics.
 * Features sample-accurate audio clock, oscillating pendulum, beat LED indicators,
 * classical tempo markings, internal track analysis sync, tap tempo with stability analysis,
 * click timbres, vibration and screen flash.
 */
@Composable
fun ProStudioScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = LocalMusicPlayer.current
    val playerState by player.state.collectAsState()
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    val settings by settingsViewModel.misc.collectAsStateWithLifecycle()
    val equalizer by settingsViewModel.equalizer.collectAsStateWithLifecycle()
    val lyricsState = LocalPlayerLyricsState.current
    val isPlaying = playerState.isPlaying
    val currentTrack = playerState.current

    val engine = remember { PrecisionMetronomeEngine() }
    val playheadClock = remember { Media3PositionClock() }
    val tapDetector = remember { TapTempoDetector() }

    // State variables
    var bpm by remember { mutableIntStateOf(120) }
    var beatsPerBar by remember { mutableIntStateOf(4) }
    var subdivision by remember { mutableStateOf(Subdivision.QUARTER) }
    var clickSound by remember { mutableStateOf(ClickSound.WOOD) }
    var beatModes by remember(beatsPerBar) {
        mutableStateOf(List(beatsPerBar) { index -> if (index == 0) BeatMode.ACCENT else BeatMode.NORMAL })
    }

    var metronomeRunning by remember { mutableStateOf(false) }
    var litBeat by remember { mutableIntStateOf(-1) }
    var pendulumAngle by remember { mutableFloatStateOf(0f) }
    var beatPulseId by remember { mutableIntStateOf(0) }
    var beatGlow by remember { mutableFloatStateOf(0.04f) }
    val animatedBeatGlow by animateFloatAsState(beatGlow, tween(120), label = "beatGlassGlow")
    var showEqualizer by remember { mutableStateOf(false) }
    var showAutoEq by remember { mutableStateOf(false) }
    var showMixer by remember { mutableStateOf(false) }
    var mixerEngine by remember { mutableStateOf<NativeAudioEngine?>(null) }
    var showProTools by remember { mutableStateOf(false) }
    var proToolsTab by remember { mutableStateOf(ProStudioTab.LOOP_PITCH) }

    // Toggles
    var vibrationEnabled by remember { mutableStateOf(true) }
    var flashEnabled by remember { mutableStateOf(false) }
    var flashAlpha by remember { mutableFloatStateOf(0f) }

    // Song Sync State
    var isSyncedWithTrack by remember { mutableStateOf(false) }
    var internalAnalyzing by remember { mutableStateOf(false) }
    var internalResult by remember { mutableStateOf<InternalTrackAnalyzer.TrackAnalysisResult?>(null) }
    var firstBeatOffsetMs by remember { mutableLongStateOf(0L) }

    // Tap metrics
    var tapMetrics by remember { mutableStateOf(tapDetector.getPrecisionMetrics()) }

    // Track Analyzer
    val downloadedTrackDao = remember { player.downloadedTrackDao.get() }
    val internalAnalyzer = remember { InternalTrackAnalyzer(context, player, downloadedTrackDao) }

    // Vibrator helper
    val vibrator = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    // Update playhead position when playing
    LaunchedEffect(player, isPlaying) {
        while (isPlaying) {
            playheadClock.update(player.currentPositionMs())
            delay(8L)
        }
    }

    // Background track analysis when track changes
    LaunchedEffect(currentTrack?.videoId ?: currentTrack?.title) {
        if (currentTrack != null) {
            internalAnalyzing = true
            withContext(Dispatchers.IO) {
                val result = internalAnalyzer.analyzeCurrentTrack()
                if (result != null) {
                    internalResult = result
                }
            }
            internalAnalyzing = false
        } else {
            internalResult = null
            isSyncedWithTrack = false
        }
    }

    // Engine Lifecycle & Beat Callback
    DisposableEffect(Unit) { onDispose { engine.stop() } }

    LaunchedEffect(metronomeRunning, bpm, beatsPerBar, subdivision, clickSound, beatModes, isSyncedWithTrack, isPlaying) {
        if (metronomeRunning) {
            engine.start(
                bpm = bpm,
                beatsPerBar = beatsPerBar,
                subdivision = subdivision,
                clickSound = clickSound,
                beatModes = beatModes,
                firstBeatOffsetMs = if (isSyncedWithTrack) firstBeatOffsetMs else 0L,
                playing = { if (isSyncedWithTrack) isPlaying else true },
                positionMs = { if (isSyncedWithTrack) playheadClock.positionMs() else SystemClock.elapsedRealtime() },
                onBeatCallback = { beatIdx, isAccent ->
                    litBeat = beatIdx
                    beatPulseId++

                    // Trigger vibration
                    if (vibrationEnabled && vibrator?.hasVibrator() == true) {
                        runCatching {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                val effect = VibrationEffect.createOneShot(
                                    if (isAccent) 35L else 18L,
                                    if (isAccent) 255 else 120
                                )
                                vibrator.vibrate(effect)
                            } else {
                                @Suppress("DEPRECATION")
                                vibrator.vibrate(if (isAccent) 35L else 18L)
                            }
                        }
                    }

                    // Trigger flash glow
                    if (flashEnabled) {
                        scope.launch {
                            flashAlpha = 0.8f
                            delay(40L)
                            flashAlpha = 0f
                        }
                    }
                }
            )

            // Oscillating pendulum animation loop
            val startTimeNs = SystemClock.elapsedRealtimeNanos()
            while (metronomeRunning) {
                val elapsedNs = SystemClock.elapsedRealtimeNanos() - startTimeNs
                val beatPeriodNs = (60_000_000_000.0 / bpm.coerceIn(20, 300)).toDouble()
                val phase = (elapsedNs % (2.0 * beatPeriodNs)) / beatPeriodNs
                pendulumAngle = (sin(phase * PI) * 25.0).toFloat()
                delay(12L)
            }
        } else {
            engine.stop()
            litBeat = -1
            pendulumAngle = 0f
        }
    }

    val liquidGlass = LocalLiquidGlass.current
    val scrollState = rememberScrollState()

    LaunchedEffect(beatPulseId, metronomeRunning) {
        if (metronomeRunning && beatPulseId > 0) {
            beatGlow = 0.28f
            delay(120L)
        }
        beatGlow = 0.04f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Flash Screen Overlay
        if (flashEnabled && flashAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = flashAlpha * 0.25f))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = FloatingNavDefaults.contentBottomPadding() + 24.dp)
                .adaptiveContentWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = MetronomeIcons.MetronomeFilled,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Pro Studio",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Strumenti audio avanzati",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // 1. Sezione Superiore — Pendolo Oscillante & Indicatori LED Battito
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .metronomeGlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        enabled = liquidGlass,
                        glow = animatedBeatGlow,
                        base = MaterialTheme.colorScheme.surfaceContainerHigh,
                        accent = MaterialTheme.colorScheme.primary,
                    ),
                shape = RoundedCornerShape(28.dp),
                color = Color.Transparent,
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Metronomo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    // Canvas Pendolo Oscillante
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val primaryColor = MaterialTheme.colorScheme.primary
                        val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
                        val surfaceContainer = MaterialTheme.colorScheme.surfaceContainerHighest

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val centerX = size.width / 2f
                            val topY = 24.dp.toPx()
                            val bottomY = size.height - 24.dp.toPx()
                            val pyramidWidthBottom = 120.dp.toPx()
                            val pyramidWidthTop = 40.dp.toPx()

                            // Disegna la piramide del metronomo
                            val pyramidPath = Path().apply {
                                moveTo(centerX - pyramidWidthBottom / 2f, bottomY)
                                lineTo(centerX + pyramidWidthBottom / 2f, bottomY)
                                lineTo(centerX + pyramidWidthTop / 2f, topY)
                                lineTo(centerX - pyramidWidthTop / 2f, topY)
                                close()
                            }
                            drawPath(
                                path = pyramidPath,
                                color = surfaceContainer.copy(alpha = 0.5f),
                            )
                            drawPath(
                                path = pyramidPath,
                                color = primaryColor.copy(alpha = 0.3f),
                                style = Stroke(width = 2.dp.toPx())
                            )

                            // Scala graduata tempo interna
                            val scaleSteps = 6
                            for (i in 0..scaleSteps) {
                                val sy = topY + (bottomY - topY) * (0.25f + 0.5f * (i / scaleSteps.toFloat()))
                                val sw = 16.dp.toPx()
                                drawLine(
                                    color = onSurfaceVariant.copy(alpha = 0.3f),
                                    start = Offset(centerX - sw, sy),
                                    end = Offset(centerX + sw, sy),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            // Pendolo rotabile
                            val rad = pendulumAngle * (PI / 180.0).toFloat()
                            val rodLength = (bottomY - topY) * 0.85f
                            val bobX = centerX + sin(rad) * rodLength
                            val bobY = topY + kotlin.math.cos(rad) * rodLength

                            // Asta del pendolo
                            drawLine(
                                color = primaryColor,
                                start = Offset(centerX, topY),
                                end = Offset(bobX, bobY),
                                strokeWidth = 3.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )

                            // Peso (bob) con bagliore
                            drawCircle(
                                color = primaryColor.copy(alpha = 0.3f),
                                radius = 16.dp.toPx(),
                                center = Offset(bobX, bobY)
                            )
                            drawCircle(
                                color = primaryColor,
                                radius = 10.dp.toPx(),
                                center = Offset(bobX, bobY)
                            )
                        }
                    }

                    // Indicatori LED dei Battiti della Misura Corrente
                    Text(
                        text = "Battiti della misura (tocca per modificare l'accento)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(beatsPerBar) { index ->
                            val mode = beatModes.getOrElse(index) { BeatMode.NORMAL }
                            val isLit = (litBeat == index)

                            val ledColor by animateColorAsState(
                                targetValue = when {
                                    isLit && mode == BeatMode.ACCENT -> MaterialTheme.colorScheme.primary
                                    isLit && mode == BeatMode.NORMAL -> MaterialTheme.colorScheme.secondary
                                    isLit && mode == BeatMode.MUTE -> MaterialTheme.colorScheme.outline
                                    mode == BeatMode.ACCENT -> MaterialTheme.colorScheme.primaryContainer
                                    mode == BeatMode.NORMAL -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    else -> MaterialTheme.colorScheme.surfaceContainer
                                },
                                label = "ledColor_$index"
                            )

                            val scale by animateFloatAsState(
                                targetValue = if (isLit) 1.25f else 1.0f,
                                animationSpec = tween(80),
                                label = "ledScale_$index"
                            )

                            Surface(
                                onClick = {
                                    val nextMode = when (mode) {
                                        BeatMode.ACCENT -> BeatMode.NORMAL
                                        BeatMode.NORMAL -> BeatMode.MUTE
                                        BeatMode.MUTE -> BeatMode.ACCENT
                                    }
                                    val updated = beatModes.toMutableList()
                                    if (index < updated.size) {
                                        updated[index] = nextMode
                                        beatModes = updated
                                    }
                                },
                                shape = CircleShape,
                                color = ledColor,
                                modifier = Modifier
                                    .size((if (index == 0) 44.dp else 38.dp) * scale)
                                    .shadow(
                                        elevation = if (isLit && mode == BeatMode.ACCENT) 12.dp else 2.dp,
                                        shape = CircleShape,
                                        spotColor = if (mode == BeatMode.ACCENT) MaterialTheme.colorScheme.primary else Color.Transparent
                                    ),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                isLit -> MaterialTheme.colorScheme.onPrimary
                                                mode == BeatMode.ACCENT -> MaterialTheme.colorScheme.onPrimaryContainer
                                                mode == BeatMode.MUTE -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        Text(
                                            text = when (mode) {
                                                BeatMode.ACCENT -> "⚡"
                                                BeatMode.NORMAL -> "•"
                                                BeatMode.MUTE -> "✕"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            color = when {
                                                isLit -> MaterialTheme.colorScheme.onPrimary
                                                mode == BeatMode.ACCENT -> MaterialTheme.colorScheme.primary
                                                mode == BeatMode.MUTE -> MaterialTheme.colorScheme.outline
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Sezione Centrale — Display BPM, Tempo Classico & Controlli Fini
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .metronomeGlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        enabled = liquidGlass,
                        glow = animatedBeatGlow,
                        base = MaterialTheme.colorScheme.surfaceContainerHigh,
                        accent = MaterialTheme.colorScheme.primary,
                    ),
                shape = RoundedCornerShape(28.dp),
                color = Color.Transparent,
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // BPM Display e Tempo Italiano
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "$bpm",
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 58.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "BPM",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                        }

                        // Etichetta Automatica Tempo Classico
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text(
                                text = getTempoMarking(bpm),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Pulsanti Fini -5, -1, +1, +5
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(-5, -1, 1, 5).forEach { step ->
                            Surface(
                                onClick = { bpm = (bpm + step).coerceIn(20, 300) },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (step > 0) "+$step" else "$step",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }

                    // Slider Regolazione Continua
                    Slider(
                        value = bpm.toFloat(),
                        onValueChange = { bpm = it.toInt().coerceIn(20, 300) },
                        valueRange = 20f..300f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    )

                    // Card "Analisi Interna Brano"
                    if (currentTrack != null) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentTrack.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (internalAnalyzing) "Analisi BPM in corso..."
                                        else internalResult?.let { "${it.bpm} BPM · ${it.key ?: "N/D"} · Stabilità ${(it.rhythmStability * 100).toInt()}%" }
                                            ?: "BPM brano non ancora analizzato",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }

                                Surface(
                                    onClick = {
                                        if (isSyncedWithTrack) {
                                            isSyncedWithTrack = false
                                        } else {
                                            internalResult?.let { res ->
                                                bpm = res.bpm
                                                firstBeatOffsetMs = res.firstBeatOffsetMs
                                                beatsPerBar = res.beatsPerBar
                                                isSyncedWithTrack = true
                                            } ?: run {
                                                isSyncedWithTrack = true
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSyncedWithTrack) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSyncedWithTrack) Icons.Rounded.Link else Icons.Rounded.LinkOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = if (isSyncedWithTrack) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = if (isSyncedWithTrack) "Sincronizzato" else "Sincronizza",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSyncedWithTrack) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Sezione Ritmica — Misura (Time Signature) & Suddivisioni
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassChrome(
                        RoundedCornerShape(28.dp),
                        enabled = liquidGlass,
                        preset = LiquidGlassPreset.Card
                    ),
                shape = RoundedCornerShape(28.dp),
                color = liquidGlassContainerColor(
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    enabled = liquidGlass
                ),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Time Signature Picker (Misura)
                    Text(
                        text = "Misura (Time Signature)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("2/4", "3/4", "4/4", "5/4", "6/8", "7/8").forEach { ts ->
                            val b = ts.substringBefore("/").toInt()
                            val selected = beatsPerBar == b

                            Surface(
                                onClick = {
                                    beatsPerBar = b
                                    beatModes = List(b) { i -> if (i == 0) BeatMode.ACCENT else BeatMode.NORMAL }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = ts,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Suddivisioni
                    Text(
                        text = "Suddivisioni Ritmiche",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Subdivision.QUARTER to "Quarti (¼)",
                            Subdivision.EIGHTH to "Ottavi (⅛)",
                            Subdivision.TRIPLET to "Terzine (⅜)",
                            Subdivision.SIXTEENTH to "16mi (⅟₁₆)"
                        ).forEach { (sub, label) ->
                            val selected = subdivision == sub

                            Surface(
                                onClick = { subdivision = sub },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Sezione Allenamento & Suono — Tap Tempo, Timbro Click & Vibrazione
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassChrome(
                        RoundedCornerShape(28.dp),
                        enabled = liquidGlass,
                        preset = LiquidGlassPreset.Card
                    ),
                shape = RoundedCornerShape(28.dp),
                color = liquidGlassContainerColor(
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    enabled = liquidGlass
                ),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Allenamento & Timbro",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    // TAP TEMPO Button
                    Surface(
                        onClick = {
                            val detected = tapDetector.tap()
                            bpm = detected
                            tapMetrics = tapDetector.getPrecisionMetrics()
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "TAP TEMPO",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }

                            if (tapMetrics.tapCount >= 2) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Deviazione: ±${tapMetrics.averageDeviationMs.toInt()} ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Stabilità: ${(tapMetrics.stability * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else {
                                Text(
                                    text = "Tocca ripetutamente a tempo per rilevare la velocità",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }

                    // Timbro Click
                    Text(
                        text = "Suono Click",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ClickSound.entries.forEach { sound ->
                            val selected = clickSound == sound
                            Surface(
                                onClick = { clickSound = sound },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = sound.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Toggle Vibrazione e Flash Schermo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Vibration,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Vibrazione tattile",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Switch(
                            checked = vibrationEnabled,
                            onCheckedChange = { vibrationEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FlashOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Flash schermo sul battito",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Switch(
                            checked = flashEnabled,
                            onCheckedChange = { flashEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }

            // 5. Pulsante Principale AVVIA / FERMA
            Surface(
                onClick = { metronomeRunning = !metronomeRunning },
                shape = RoundedCornerShape(24.dp),
                color = if (metronomeRunning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .liquidGlassChrome(
                        RoundedCornerShape(24.dp),
                        enabled = liquidGlass,
                        preset = LiquidGlassPreset.FloatingControls
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (metronomeRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = if (metronomeRunning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = if (metronomeRunning) "FERMA METRONOMO" else "AVVIA METRONOMO",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (metronomeRunning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            StudioSectionCard(
                title = "Equalizzatore",
                description = "Preset rapidi e controlli Pro a 15 bande",
                liquidGlass = liquidGlass,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (equalizer.enabled) "Attivo" else "Disattivato",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Switch(
                        checked = equalizer.enabled,
                        onCheckedChange = settingsViewModel::setEqualizerEnabled,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("Default", "Studio Master", "Rock", "Pop", "Jazz", "Classical").forEach { preset ->
                        FilterChip(
                            selected = equalizer.presetName == preset,
                            onClick = { settingsViewModel.applyEqPreset(preset) },
                            label = { Text(preset, maxLines = 1) },
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showEqualizer = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Equalizzatore Pro")
                }
            }

            StudioSectionCard(
                title = "Mixer Strumenti",
                description = "Voce, batteria, basso e altri restano al livello originale e non silenziati finché non li modifichi.",
                liquidGlass = liquidGlass,
            ) {
                OutlinedButton(
                    onClick = {
                        val nativeEngine = player.nativeAudioEngine.get()
                        if (nativeEngine.isAvailable) {
                            mixerEngine = nativeEngine
                            showMixer = true
                        } else {
                            Toast.makeText(context, "Mixer Stem non disponibile per questo output audio", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Apri Mixer Stem")
                }
            }

            StudioSectionCard(
                title = "Pitch, Velocità e Accordatore",
                description = "Controlli di riproduzione, accordatura e strumenti di analisi.",
                liquidGlass = liquidGlass,
            ) {
                OutlinedButton(
                    onClick = {
                        proToolsTab = ProStudioTab.LOOP_PITCH
                        showProTools = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Pitch e velocità")
                }
                OutlinedButton(
                    onClick = {
                        proToolsTab = ProStudioTab.CHORDS_TUNER
                        showProTools = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Accordi e accordatore")
                }
                OutlinedButton(
                    onClick = {
                        proToolsTab = ProStudioTab.RTA_LUFS
                        showProTools = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Analisi audio e strumenti avanzati")
                }
            }
        }
    }

    if (showEqualizer) {
        EqualizerDialog(
            onDismiss = { showEqualizer = false },
            onOpenAutoEq = { showEqualizer = false; showAutoEq = true },
        )
    }
    if (showAutoEq) {
        AutoEqDialog(
            onDismiss = { showAutoEq = false },
            onOpenGraphicEq = { showAutoEq = false; showEqualizer = true },
        )
    }
    if (showMixer && mixerEngine != null) {
        InstrumentMixerPanel(
            nativeEngine = checkNotNull(mixerEngine),
            onDismiss = { showMixer = false; mixerEngine = null },
            isVisible = true,
            includeQuickEq = false,
        )
    }
    if (showProTools) {
        ProStudioSheet(
            onDismiss = { showProTools = false },
            player = player,
            state = playerState,
            progressState = player.progressState,
            lyricsState = lyricsState,
            settings = settings,
            onUpdateTunerRefHz = settingsViewModel::setProStudioTunerRefHz,
            initialTab = proToolsTab,
        )
    }
}

@Composable
private fun StudioSectionCard(
    title: String,
    description: String,
    liquidGlass: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassChrome(shape, enabled = liquidGlass, preset = LiquidGlassPreset.Card),
        shape = shape,
        color = liquidGlassContainerColor(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            enabled = liquidGlass,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                content()
            },
        )
    }
}

private fun Modifier.metronomeGlassSurface(
    shape: RoundedCornerShape,
    enabled: Boolean,
    glow: Float,
    base: Color,
    accent: Color,
): Modifier {
    val glassBrush = if (enabled) {
        Brush.verticalGradient(
            listOf(
                base.copy(alpha = 0.82f),
                accent.copy(alpha = 0.18f),
                base.copy(alpha = 0.72f),
            ),
        )
    } else {
        Brush.verticalGradient(listOf(base, base))
    }
    val rimBrush = if (enabled) {
        Brush.horizontalGradient(
            listOf(
                Color.White.copy(alpha = 0.34f),
                accent.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.16f),
            ),
        )
    } else {
        Brush.horizontalGradient(
            listOf(
                accent.copy(alpha = 0.14f),
                accent.copy(alpha = 0.14f),
            ),
        )
    }
    return clip(shape)
        .background(glassBrush)
        .drawBehind {
            if (enabled) {
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = glow), Color.Transparent),
                        center = Offset(size.width / 2f, 0f),
                        radius = size.maxDimension * 0.9f,
                    ),
                    cornerRadius = CornerRadius(28.dp.toPx()),
                )
                drawLine(
                    brush = rimBrush,
                    start = Offset(24.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 24.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        .border(width = 1.dp, brush = rimBrush, shape = shape)
}

/**
 * Ritorna il nome classico italiano del tempo musicale in base al valore BPM.
 */
private fun getTempoMarking(bpm: Int): String = when {
    bpm < 60 -> "Largo"
    bpm in 60..65 -> "Larghetto"
    bpm in 66..75 -> "Adagio"
    bpm in 76..107 -> "Andante"
    bpm in 108..119 -> "Moderato"
    bpm in 120..139 -> "Allegro"
    bpm in 140..167 -> "Vivace"
    bpm in 168..200 -> "Presto"
    else -> "Prestissimo"
}
