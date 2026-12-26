package com.gabribu.spitify.ui.player

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.spitify.playback.DetectedInstrumentState
import com.gabribu.spitify.playback.InstrumentKind
import com.gabribu.spitify.playback.MusicPlayer
import com.gabribu.spitify.playback.MusicPlayerState
import com.gabribu.spitify.playback.NativeAudioEngine
import com.gabribu.spitify.playback.ProStudioSessionAnalyzer
import com.gabribu.spitify.playback.SpitifyMusicIntelligenceEngine
import com.gabribu.spitify.ui.common.ExpressiveMotion
import com.gabribu.spitify.ui.common.MetronomeIcons
import com.gabribu.spitify.ui.settings.InlineEqualizerCard
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.LiquidGlassSurface
import com.gabribu.spitify.ui.theme.LocalIsDarkTheme
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassChrome
import com.gabribu.spitify.ui.theme.liquidGlassContainerColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

private val LOCKED_CHECK_GREEN = Color(0xFF22C55E)

internal enum class SmartSyncButtonPhase {
    IDLE,
    ANALYZING,
    LOCKED_CHECK,
    ACTIVE,
}

@Composable
internal fun SmartSyncMetronomeButton(
    phase: SmartSyncButtonPhase,
    beatPulse: Boolean,
    bpm: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isThemeLight = !LocalIsDarkTheme.current
    val pulseScale by animateFloatAsState(
        targetValue = if (phase == SmartSyncButtonPhase.ACTIVE && beatPulse) 1.14f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 550f),
        label = "smartSyncPulse",
    )
    val containerColor = when (phase) {
        SmartSyncButtonPhase.IDLE -> liquidGlassContainerColor(
            if (isThemeLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.14f),
        )
        SmartSyncButtonPhase.ANALYZING -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        SmartSyncButtonPhase.LOCKED_CHECK -> LOCKED_CHECK_GREEN.copy(alpha = 0.28f)
        SmartSyncButtonPhase.ACTIVE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
    }
    val contentColor = when (phase) {
        SmartSyncButtonPhase.IDLE -> if (isThemeLight) Color(0xFF222226) else Color.White.copy(alpha = 0.94f)
        SmartSyncButtonPhase.ANALYZING -> Color.White
        SmartSyncButtonPhase.LOCKED_CHECK -> LOCKED_CHECK_GREEN
        SmartSyncButtonPhase.ACTIVE -> MaterialTheme.colorScheme.primary
    }

    LiquidGlassSurface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        glassModifier = Modifier.liquidGlassChrome(
            CircleShape,
            LocalLiquidGlass.current,
            LiquidGlassPreset.FloatingControls,
        ),
        modifier = modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (phase == SmartSyncButtonPhase.ANALYZING) {
                val infinite = rememberInfiniteTransition(label = "smartSyncScan")
                val sweepRotation by infinite.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "smartSyncRotation",
                )
                Canvas(modifier = Modifier.fillMaxSize().padding(5.dp)) {
                    drawArc(
                        color = contentColor.copy(alpha = 0.85f),
                        startAngle = sweepRotation,
                        sweepAngle = 210f,
                        useCenter = false,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.68f)) togetherWith
                        (fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.68f))
                },
                label = "smartSyncIconMorph",
            ) { state ->
                when (state) {
                    SmartSyncButtonPhase.IDLE -> Icon(
                        imageVector = MetronomeIcons.MetronomeOutlined,
                        contentDescription = "Metronomo Smart Sync",
                        modifier = Modifier.size(21.dp),
                    )
                    SmartSyncButtonPhase.ANALYZING -> Icon(
                        imageVector = MetronomeIcons.MetronomeCompact,
                        contentDescription = "Analisi BPM in corso",
                        modifier = Modifier.size(19.dp),
                    )
                    SmartSyncButtonPhase.LOCKED_CHECK -> Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Tempo sincronizzato ($bpm BPM)",
                        tint = LOCKED_CHECK_GREEN,
                        modifier = Modifier.size(23.dp),
                    )
                    SmartSyncButtonPhase.ACTIVE -> Icon(
                        imageVector = MetronomeIcons.MetronomeFilled,
                        contentDescription = "Metronomo Smart Sync attivo ($bpm BPM)",
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            if (phase == SmartSyncButtonPhase.ACTIVE) {
                Surface(
                    shape = CircleShape,
                    color = LOCKED_CHECK_GREEN,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp)
                        .size(4.5.dp),
                ) {}
            }
        }
    }
}

/**
 * Holds independent per-instrument gain levels across lyrics/player overlays so
 * musicians can solo/mute instruments cleanly without losing their mix.
 */
internal object InstrumentMixerSession {
    val state = MutableStateFlow<Map<InstrumentKind, Float>>(emptyMap())

    fun apply(
        nativeEngine: NativeAudioEngine,
        levels: Map<InstrumentKind, Float>,
    ) {
        val normalized = levels.mapValues { (_, v) -> v.coerceIn(0f, 1f) }
        state.value = normalized
        if (!nativeEngine.isAvailable) return
        val anyAttenuated = normalized.values.any { it < 0.99f }
        if (!anyAttenuated) {
            nativeEngine.resetAllStems()
            nativeEngine.setStemMixerEnabled(false)
            return
        }
        val stems = SpitifyMusicIntelligenceEngine().routeStemLevels(normalized)
        nativeEngine.setStemMixerEnabled(true)
        for (idx in 0 until 4) {
            nativeEngine.setStemMute(idx, stems[idx] < 0.02f)
            nativeEngine.setStemLevel(idx, stems[idx])
        }
    }

    fun reset(nativeEngine: NativeAudioEngine) {
        state.value = emptyMap()
        if (!nativeEngine.isAvailable) return
        nativeEngine.resetAllStems()
        nativeEngine.setStemMixerEnabled(false)
    }
}

/**
 * Essential Musician Stack placed directly beneath PlayerScreen:
 * 1. "Strumenti & Voce" — detects active instruments via the offline hybrid engine,
 *    provides smooth per-instrument volume sliders and a Liquid Glass ♪ notes button.
 * 2. "Equalizzatore" — inline 15-band graphic EQ + presets & AutoEQ shortcut.
 */
@Composable
internal fun ProStudioInlineSection(
    player: MusicPlayer,
    state: MusicPlayerState,
    @Suppress("UNUSED_PARAMETER") onOpenJam: () -> Unit = {},
    sharedAnalyzer: ProStudioSessionAnalyzer? = null,
    onOpenFullEqualizer: () -> Unit = {},
    onOpenAutoEq: () -> Unit = {},
    onOpenInstrumentScore: (InstrumentKind) -> Unit = {},
    onAudioPermissionGranted: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentScheme = MaterialTheme.colorScheme
    val nativeEngine = remember(player) { player.nativeAudioEngine.get() }
    val mixLevels by InstrumentMixerSession.state.collectAsStateWithLifecycle()

    val ownAnalyzer = remember(sharedAnalyzer == null) {
        if (sharedAnalyzer == null) ProStudioSessionAnalyzer() else null
    }
    val activeAnalyzer = sharedAnalyzer ?: ownAnalyzer!!
    val telemetry by activeAnalyzer.telemetry.collectAsStateWithLifecycle()

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasAudioPermission = granted
        if (granted) onAudioPermissionGranted()
    }

    if (ownAnalyzer != null) {
        val sessionId = player.currentAudioSessionId()
        LaunchedEffect(state.isPlaying, sessionId, hasAudioPermission) {
            if (state.isPlaying && hasAudioPermission) {
                ownAnalyzer.start(sessionId.coerceAtLeast(0))
            } else {
                ownAnalyzer.stop()
            }
        }
        DisposableEffect(Unit) {
            onDispose { ownAnalyzer.stop() }
        }
    }

    val trackKey = remember(state.current?.videoId, state.current?.title, state.current?.artist) {
        state.current?.videoId ?: "${state.current?.artist}|${state.current?.title}"
    }
    val engine = remember(trackKey) { SpitifyMusicIntelligenceEngine(context) }
    val latchedInstruments = remember(trackKey) { mutableStateMapOf<InstrumentKind, Float>() }
    var previousBands by remember(trackKey) { mutableStateOf<FloatArray?>(null) }

    val pcmSnap by com.gabribu.spitify.playback.LivePcmAnalysisTap.snapshot.collectAsStateWithLifecycle()

    LaunchedEffect(trackKey, state.current?.title, state.current?.artist, state.current?.durationMs) {
        val cur = state.current ?: return@LaunchedEffect
        engine.warmTrackMetadata(cur.title, cur.artist, cur.durationMs ?: 0L)
    }

    // Prefer real decoded ExoPlayer PCM spectrum (works even without RECORD_AUDIO or on Oboe/USB);
    // fall back to Visualizer telemetry if PCM tap is idle.
    val liveBands = if (pcmSnap.active && pcmSnap.rms > 0.01f) pcmSnap.rtaBands else telemetry.rtaBands
    val liveWave = if (pcmSnap.active && pcmSnap.rms > 0.01f) pcmSnap.waveform else telemetry.waveform
    val canAnalyze = pcmSnap.active || hasAudioPermission

    LaunchedEffect(trackKey, liveBands, liveWave, state.isPlaying, pcmSnap.timestampMs) {
        if (!canAnalyze || liveBands.size < 31) return@LaunchedEffect
        val detected = engine.detectActiveInstruments(
            rtaBands = liveBands,
            waveform = liveWave,
            previousBands = previousBands,
        )
        previousBands = liveBands.copyOf()
        if (detected.isNotEmpty()) {
            detected.forEach { item ->
                val prev = latchedInstruments[item.kind] ?: 0f
                latchedInstruments[item.kind] = maxOf(prev * 0.6f + item.confidence * 0.4f, item.confidence)
            }
        }
    }

    // Strictly show ONLY sound sources actually detected in the current track (Voce first IF present),
    // ordered by stable InstrumentKind.ordinal so cards never swap positions under the user's finger.
    val visibleInstruments: List<DetectedInstrumentState> = remember(latchedInstruments.toMap()) {
        latchedInstruments.entries
            .map { (kind, conf) -> DetectedInstrumentState(kind, conf) }
            .sortedWith(
                compareByDescending<DetectedInstrumentState> { it.kind == InstrumentKind.VOCALS }
                    .thenBy { it.kind.ordinal },
            )
    }

    val sectionScheme = remember(currentScheme) {
        androidx.compose.material3.darkColorScheme(
            primary = currentScheme.primary,
            onPrimary = currentScheme.onPrimary,
            primaryContainer = currentScheme.primaryContainer,
            onPrimaryContainer = currentScheme.onPrimaryContainer,
            secondary = currentScheme.secondary,
            tertiary = currentScheme.tertiary,
            surface = Color(0xFF14171E),
            surfaceContainerHigh = Color(0xFF1C2029),
            onSurface = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = 0.72f),
            outline = Color.White.copy(alpha = 0.24f),
        )
    }

    val glassEnabled = LocalLiquidGlass.current

    MaterialTheme(colorScheme = sectionScheme) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ── Riquadro 1 Liquid Glass: Regolatore Volume (0 - 100) ──────────
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = liquidGlassContainerColor(Color(0xFF14171E).copy(alpha = 0.62f), enabled = glassEnabled),
                contentColor = Color.White,
                border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassChrome(RoundedCornerShape(24.dp), glassEnabled, LiquidGlassPreset.Card)
                    .animateContentSize(ExpressiveMotion.spatialDefault()),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = androidx.compose.ui.res.stringResource(com.gabribu.spitify.R.string.player_volume_regulator),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    !canAnalyze -> "Consenti l'analisi audio per isolare ogni strumento"
                                    visibleInstruments.size == 1 -> "1 sorgente rilevata nel brano"
                                    visibleInstruments.isNotEmpty() -> "${visibleInstruments.size} sorgenti rilevate nel brano"
                                    state.isPlaying -> "Analisi tracce sonore in tempo reale..."
                                    else -> "Avvia il brano per rilevare le tracce presenti"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.70f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (mixLevels.values.any { it < 0.99f }) {
                            TextButton(
                                onClick = hapticClick { InstrumentMixerSession.reset(nativeEngine) },
                            ) {
                                Icon(
                                    Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Ripristina")
                            }
                        }
                    }

                    if (!canAnalyze) {
                        Surface(
                            onClick = hapticClick { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Attiva rilevamento strumenti",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                            }
                        }
                    } else if (visibleInstruments.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (state.isPlaying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                text = if (state.isPlaying) {
                                    "Ascolto frequenze e transienti del brano..."
                                } else {
                                    "Premi Play per rilevare gli strumenti presenti"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }
                    } else {
                        if (nativeEngine.systemFlattened) {
                            Text(
                                text = "Mixer DSP in pausa in modalità USB Bit-Perfect",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                        // Ordered 3-column grid per row: name on top, VERTICAL fader (0-100), quotes-only ” button below
                        visibleInstruments.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                rowItems.forEach { item ->
                                    val currentLevel = (mixLevels[item.kind] ?: 1.0f).coerceIn(0f, 1f)
                                    val pct = (currentLevel * 100f).roundToInt()
                                    VerticalInstrumentColumn(
                                        instrument = item,
                                        level = currentLevel,
                                        percentage = pct,
                                        mixEnabled = !nativeEngine.systemFlattened,
                                        glassEnabled = glassEnabled,
                                        onLevelChange = { nextGain ->
                                            val updated = mixLevels.toMutableMap().apply {
                                                put(item.kind, nextGain)
                                            }
                                            InstrumentMixerSession.apply(nativeEngine, updated)
                                        },
                                        onOpenScore = { onOpenInstrumentScore(item.kind) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // ── Riquadro 2 Liquid Glass: Equalizzatore ────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassChrome(RoundedCornerShape(24.dp), glassEnabled, LiquidGlassPreset.Card),
            ) {
                InlineEqualizerCard(
                    onOpenFullEqualizer = onOpenFullEqualizer,
                    onOpenAutoEq = onOpenAutoEq,
                )
            }
        }
    }
}

@Composable
private fun VerticalInstrumentColumn(
    instrument: DetectedInstrumentState,
    level: Float,
    percentage: Int,
    mixEnabled: Boolean,
    glassEnabled: Boolean,
    onLevelChange: (Float) -> Unit,
    onOpenScore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isVocals = instrument.kind == InstrumentKind.VOCALS
    val haptics = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.error

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.White.copy(alpha = 0.06f),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 1. Source name at top
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.height(42.dp),
            ) {
                Icon(
                    imageVector = instrument.kind.icon,
                    contentDescription = null,
                    tint = if (percentage == 0) Color.White.copy(alpha = 0.36f) else accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = instrument.kind.shortName,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                    fontWeight = FontWeight.Bold,
                    color = if (percentage == 0) Color.White.copy(alpha = 0.50f) else Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 2. Vertical volume slider (0 - 100) in the center
            Text(
                text = "$percentage",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = if (percentage == 0) mutedColor else Color.White.copy(alpha = 0.88f),
            )
            VerticalLiquidFader(
                value = level,
                enabled = mixEnabled,
                accentColor = accent,
                onValueChange = onLevelChange,
                contentDesc = "${instrument.kind.displayName} $percentage",
                modifier = Modifier.height(148.dp).width(44.dp),
            )

            // 3. Liquid Glass quotes-only ” button (NO text, NO button under Voce)
            if (!isVocals) {
                LiquidGlassSurface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenScore()
                    },
                    shape = CircleShape,
                    color = liquidGlassContainerColor(Color.White.copy(alpha = 0.14f)),
                    contentColor = Color.White,
                    glassModifier = Modifier.liquidGlassChrome(
                        CircleShape,
                        glassEnabled,
                        LiquidGlassPreset.FloatingControls,
                    ),
                    modifier = Modifier
                        .size(40.dp)
                        .semantics {
                            contentDescription = "Spartito ${instrument.kind.displayName}"
                        },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = "”",
                            color = Color.White,
                            fontSize = 24.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Black,
                            style = androidx.compose.ui.text.TextStyle(
                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            ),
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(40.dp))
            }
        }
    }
}

@Composable
private fun VerticalLiquidFader(
    value: Float,
    enabled: Boolean,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    contentDesc: String,
    modifier: Modifier = Modifier,
) {
    val clamped = value.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .semantics { contentDescription = contentDesc }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val ratio = (1f - offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onValueChange(ratio)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    val ratio = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onValueChange(ratio)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackW = 10.dp.toPx()
            val thumbH = 14.dp.toPx()
            val thumbW = 28.dp.toPx()
            val padY = thumbH / 2f + 4.dp.toPx()
            val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
            val cx = size.width / 2f

            // Background translucent track
            drawRoundRect(
                color = Color.White.copy(alpha = if (enabled) 0.18f else 0.08f),
                topLeft = Offset(cx - trackW / 2f, padY),
                size = Size(trackW, usableH),
                cornerRadius = CornerRadius(trackW / 2f, trackW / 2f),
            )
            // Filled active level (bottom -> top)
            val activeH = usableH * clamped
            val thumbCenterY = padY + usableH - activeH
            if (activeH > 1f) {
                drawRoundRect(
                    color = accentColor.copy(alpha = if (enabled) 0.92f else 0.35f),
                    topLeft = Offset(cx - trackW / 2f, thumbCenterY),
                    size = Size(trackW, activeH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f),
                )
            }
            // Crisp specular thumb pill
            drawRoundRect(
                color = Color.White.copy(alpha = if (enabled) 0.96f else 0.45f),
                topLeft = Offset(cx - thumbW / 2f, thumbCenterY - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH / 2f, thumbH / 2f),
            )
        }
    }
}
