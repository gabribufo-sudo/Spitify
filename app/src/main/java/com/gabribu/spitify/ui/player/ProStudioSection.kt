package com.gabribu.spitify.ui.player

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.spitify.data.local.EQ_BAND_FREQS_HZ
import com.gabribu.spitify.data.local.EQ_MAX_GAIN_DB
import com.gabribu.spitify.data.local.EqualizerPresets
import com.gabribu.spitify.data.local.EqualizerSettings
import com.gabribu.spitify.data.local.eqBandLabel
import com.gabribu.spitify.playback.MusicPlayer
import com.gabribu.spitify.playback.MusicPlayerState
import com.gabribu.spitify.playback.NativeAudioEngine
import com.gabribu.spitify.playback.ProStudioSessionAnalyzer
import com.gabribu.spitify.ui.common.ConnectedButtonGroup
import com.gabribu.spitify.ui.common.ConnectedButtonItem
import com.gabribu.spitify.ui.common.MetronomeIcons
import com.gabribu.spitify.ui.common.ProStudioIcons
import com.gabribu.spitify.ui.settings.EqualizerCurveGraph
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.LiquidGlassSurface
import com.gabribu.spitify.ui.theme.LocalIsDarkTheme
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassChrome
import com.gabribu.spitify.ui.theme.liquidGlassContainerColor
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private val LOCKED_CHECK_GREEN = Color(0xFF22C55E)

private val BEAT_DJ_KEYWORDS = listOf(
    "rap", "trap", "hip hop", "hip-hop", "drill", "edm", "electro", "house",
    "techno", "dj", "remix", "club", "dubstep", "dnb", "phonk", "beat", "808",
    "freestyle", "bass boost", "type beat",
)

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

private data class DetectedInstrument(
    val label: String,
    val icon: ImageVector,
    val level: Float,
)

internal data class ProStudioMixerState(
    val active: Boolean = false,
    val vocal: Float = 1.0f,
    val rhythm: Float = 1.0f,
    val harmony: Float = 1.0f,
)

/** Survives opening lyrics / minimizing player so Karaoke/Acapella/Beat mix is never wiped. */
internal object ProStudioMixerSession {
    val state = kotlinx.coroutines.flow.MutableStateFlow(ProStudioMixerState())

    fun apply(
        nativeEngine: NativeAudioEngine,
        enabled: Boolean,
        vocal: Float,
        rhythm: Float,
        harmony: Float,
    ) {
        val next = ProStudioMixerState(enabled, vocal.coerceIn(0f, 1f), rhythm.coerceIn(0f, 1f), harmony.coerceIn(0f, 1f))
        state.value = next
        if (!nativeEngine.isAvailable) return
        if (!next.active) {
            nativeEngine.resetAllStems()
            nativeEngine.setStemMixerEnabled(false)
            return
        }
        nativeEngine.setStemMixerEnabled(true)
        // Native stem indices: 0 = Drums, 1 = Vocals, 2 = Bass, 3 = Other/Harmony
        nativeEngine.setStemMute(1, next.vocal < 0.02f)
        nativeEngine.setStemLevel(1, next.vocal)
        nativeEngine.setStemMute(0, next.rhythm < 0.02f)
        nativeEngine.setStemMute(2, next.rhythm < 0.02f)
        nativeEngine.setStemLevel(0, next.rhythm)
        nativeEngine.setStemLevel(2, next.rhythm)
        nativeEngine.setStemMute(3, next.harmony < 0.02f)
        nativeEngine.setStemLevel(3, next.harmony)
    }
}

@Composable
internal fun ProStudioInlineSection(
    player: MusicPlayer,
    state: MusicPlayerState,
    onOpenFullEqualizer: () -> Unit,
    onOpenAutoEq: () -> Unit,
    onOpenJam: () -> Unit = {},
    sharedAnalyzer: ProStudioSessionAnalyzer? = null,
    modifier: Modifier = Modifier,
) {
    val eqSettings by player.equalizerPreferences.settings.collectAsStateWithLifecycle(
        initialValue = EqualizerSettings(),
    )
    val mixState by ProStudioMixerSession.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val nativeEngine = remember(player) { player.nativeAudioEngine.get() }
    val foreground = LocalPlayerForeground.current

    val mixerActive = mixState.active
    val vocalLevel = mixState.vocal
    val rhythmLevel = mixState.rhythm
    val harmonyLevel = mixState.harmony

    fun applyMixer(enabled: Boolean, vocal: Float, rhythm: Float, harmony: Float) {
        ProStudioMixerSession.apply(nativeEngine, enabled, vocal, rhythm, harmony)
        if (!enabled && !state.isCasting) {
            player.setAppVolume(1.0f)
        }
    }

    val currentScheme = MaterialTheme.colorScheme
    val proStudioScheme = remember(currentScheme) {
        // Pro Studio always sits over FullPlayer's dark artwork backdrop, even in Light Mode.
        androidx.compose.material3.darkColorScheme(
            primary = currentScheme.primary,
            onPrimary = currentScheme.onPrimary,
            primaryContainer = currentScheme.primaryContainer,
            onPrimaryContainer = currentScheme.onPrimaryContainer,
            secondary = currentScheme.secondary,
            onSecondary = currentScheme.onSecondary,
            secondaryContainer = currentScheme.secondaryContainer,
            onSecondaryContainer = currentScheme.onSecondaryContainer,
            tertiary = currentScheme.tertiary,
            onTertiary = currentScheme.onTertiary,
            tertiaryContainer = currentScheme.tertiaryContainer,
            onTertiaryContainer = currentScheme.onTertiaryContainer,
            surface = Color(0xFF14171E),
            surfaceContainerLowest = Color(0xFF0E1117),
            surfaceContainerLow = Color(0xFF161A22),
            surfaceContainer = Color(0xFF1A1E28),
            surfaceContainerHigh = Color(0xFF222734),
            surfaceContainerHighest = Color(0xFF2B3140),
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFFD0D5DD),
            outline = Color(0xFF475467),
            outlineVariant = Color(0xFF344054),
        )
    }

    MaterialTheme(colorScheme = proStudioScheme) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Section header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = ProStudioIcons.TuningForkWave,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Pro Studio",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = foreground,
                )
                Text(
                    text = "Quattro moduli audio intelligenti in tempo reale",
                    style = MaterialTheme.typography.bodySmall,
                    color = foreground.copy(alpha = 0.72f),
                )
            }
        }

        // Card 1: Analisi & Strumenti Rilevati (o Modalità Beat / DJ & Vocal Studio)
        ProStudioAnalysisCard(
            player = player,
            state = state,
            nativeAvailable = nativeEngine.isAvailable,
            sharedAnalyzer = sharedAnalyzer,
            mixerActive = mixerActive,
            vocalLevel = vocalLevel,
            rhythmLevel = rhythmLevel,
            harmonyLevel = harmonyLevel,
            onActivateAcapella = { applyMixer(true, 1f, 0f, 0f) },
            onActivateBeat808 = { applyMixer(true, 0f, 1f, 0f) },
            onResetOriginal = { applyMixer(false, 1f, 1f, 1f) },
        )

        // Card 2: Equalizzatore Studio
        ProStudioEqualizerCard(
            eq = eqSettings,
            onSetEnabled = { enabled -> scope.launch { player.equalizerPreferences.setEnabled(enabled) } },
            onApplyPreset = { presetName ->
                EqualizerPresets.byName(presetName)?.let { preset ->
                    scope.launch { player.equalizerPreferences.applyPreset(preset) }
                }
            },
            onSetBandGain = { index, gain ->
                scope.launch { player.equalizerPreferences.setBandGain(index, gain) }
            },
            onOpenFullEqualizer = onOpenFullEqualizer,
            onOpenAutoEq = onOpenAutoEq,
        )

        // Card 3: Bilanciamento & Mixer Tracce
        ProStudioBalanceMixerCard(
            nativeAvailable = nativeEngine.isAvailable,
            mixerActive = mixerActive,
            vocalLevel = vocalLevel,
            rhythmLevel = rhythmLevel,
            harmonyLevel = harmonyLevel,
            onToggleActive = { enabled ->
                if (enabled) applyMixer(true, vocalLevel, rhythmLevel, harmonyLevel)
                else applyMixer(false, 1f, 1f, 1f)
            },
            onApplyPreset = { vocal, rhythm, harmony -> applyMixer(true, vocal, rhythm, harmony) },
            onSetVocal = { applyMixer(true, it, rhythmLevel, harmonyLevel) },
            onSetRhythm = { applyMixer(true, vocalLevel, it, harmonyLevel) },
            onSetHarmony = { applyMixer(true, vocalLevel, rhythmLevel, it) },
        )

        // Card 4: Tempo & Tonalità
        ProStudioSpeedPitchCard(
            player = player,
            state = state,
        )

        // Party d'Ascolto shortcut
        Button(
            onClick = onOpenJam,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Crea Party d'Ascolto", fontWeight = FontWeight.Bold)
        }
    }
    }
}

@Composable
private fun ProStudioGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val glassEnabled = LocalLiquidGlass.current
    val shape = RoundedCornerShape(24.dp)
    val baseColor = Color(0xFF14171E).copy(alpha = if (glassEnabled) 0.68f else 0.86f)
    Surface(
        shape = shape,
        color = baseColor,
        contentColor = Color.White,
        border = BorderStroke(
            0.8.dp,
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.06f),
                ),
            ),
        ),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassChrome(shape, glassEnabled, LiquidGlassPreset.Card),
    ) {
        Box(Modifier.padding(18.dp)) {
            content()
        }
    }
}

@Composable
private fun ProStudioSectionTitle(
    number: Int,
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Surface(
                shape = CircleShape,
                color = tint.copy(alpha = 0.20f),
                modifier = Modifier.size(32.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = number.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = tint,
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                )
            }
        }
        trailing?.invoke()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProStudioAnalysisCard(
    player: MusicPlayer,
    state: MusicPlayerState,
    nativeAvailable: Boolean,
    sharedAnalyzer: ProStudioSessionAnalyzer?,
    mixerActive: Boolean,
    vocalLevel: Float,
    rhythmLevel: Float,
    harmonyLevel: Float,
    onActivateAcapella: () -> Unit,
    onActivateBeat808: () -> Unit,
    onResetOriginal: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val track = state.current
    val audioSessionId = player.currentAudioSessionId()
    var hasRecordAudio by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasRecordAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasRecordAudio = granted
    }
    val ownedAnalyzer = remember(sharedAnalyzer) { if (sharedAnalyzer == null) ProStudioSessionAnalyzer() else null }
    val analyzer = sharedAnalyzer ?: ownedAnalyzer!!
    val telemetry by analyzer.telemetry.collectAsStateWithLifecycle()

    DisposableEffect(ownedAnalyzer, audioSessionId, state.isPlaying, hasRecordAudio) {
        if (ownedAnalyzer != null && hasRecordAudio && state.isPlaying && audioSessionId > 0) {
            ownedAnalyzer.start(audioSessionId)
        }
        onDispose { ownedAnalyzer?.stop() }
    }

    val metadataHaystack = remember(track?.title, track?.artist, track?.album, state.sourceLabel) {
        listOfNotNull(track?.title, track?.artist, track?.album, state.sourceLabel)
            .joinToString(" ")
            .lowercase()
    }
    val bands = telemetry.rtaBands
    val subBass = remember(bands) { if (bands.size >= 8) bands.sliceArray(0..6).average().toFloat() else 0f }
    val midBand = remember(bands) { if (bands.size >= 22) bands.sliceArray(10..21).average().toFloat() else 0f }
    val vocalBand = remember(bands) { if (bands.size >= 24) bands.sliceArray(14..23).average().toFloat() else 0f }
    val highBand = remember(bands) { if (bands.size >= 31) bands.sliceArray(24..30).average().toFloat() else 0f }
    val harmonyBand = remember(bands) { if (bands.size >= 18) bands.sliceArray(9..17).average().toFloat() else 0f }

    val keywordBeatDj = remember(metadataHaystack) { BEAT_DJ_KEYWORDS.any { metadataHaystack.contains(it) } }
    val spectralBeatDj = telemetry.visualizerActive && subBass > 0.36f && subBass > midBand * 1.25f
    val isBeatDjMode = keywordBeatDj || spectralBeatDj

    val detectedInstruments = remember(telemetry.visualizerActive, subBass, midBand, vocalBand, highBand, harmonyBand) {
        if (!telemetry.visualizerActive) {
            emptyList()
        } else {
            buildList {
                if (vocalBand >= 0.16f) add(DetectedInstrument("Voce", Icons.Rounded.Mic, vocalBand))
                if (subBass >= 0.18f || highBand >= 0.20f) add(DetectedInstrument("Batteria & Percussioni", Icons.Rounded.MusicNote, maxOf(subBass, highBand)))
                if (subBass >= 0.15f) add(DetectedInstrument("Basso", Icons.Rounded.GraphicEq, subBass))
                if (harmonyBand >= 0.16f) add(DetectedInstrument("Chitarra / Armonia", Icons.Rounded.MusicNote, harmonyBand))
                if (highBand >= 0.18f && harmonyBand >= 0.14f) add(DetectedInstrument("Synth / Tastiere", Icons.Rounded.Piano, (highBand + harmonyBand) / 2f))
            }
        }
    }

    val isAcapella = mixerActive && vocalLevel > 0.8f && rhythmLevel < 0.05f && harmonyLevel < 0.05f
    val isBeat808 = mixerActive && vocalLevel < 0.05f && rhythmLevel > 0.8f && harmonyLevel < 0.05f
    val scheme = MaterialTheme.colorScheme

    ProStudioGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProStudioSectionTitle(
                number = 1,
                icon = Icons.Rounded.AutoAwesome,
                tint = if (isBeatDjMode) scheme.tertiary else scheme.primary,
                title = if (isBeatDjMode) "Modalità Beat / DJ & Vocal Studio" else "Analisi & Strumenti Rilevati",
                subtitle = if (isBeatDjMode) {
                    "Profilo Rap, Trap, Elettronico o DJ attivo con controlli rapidi"
                } else {
                    "Mostra automaticamente solo gli strumenti presenti nel brano"
                },
            )

            if (isBeatDjMode) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = isAcapella,
                        onClick = { if (isAcapella) onResetOriginal() else onActivateAcapella() },
                        label = { Text("Isolamento Voce / Acapella", maxLines = 1) },
                        enabled = nativeAvailable,
                    )
                    FilterChip(
                        selected = isBeat808,
                        onClick = { if (isBeat808) onResetOriginal() else onActivateBeat808() },
                        label = { Text("Beat & 808", maxLines = 1) },
                        enabled = nativeAvailable,
                    )
                    if (mixerActive) {
                        FilterChip(
                            selected = false,
                            onClick = onResetOriginal,
                            label = { Text("Originale 100%", maxLines = 1) },
                        )
                    }
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.25f))
                Text(
                    text = "BPM & Pitch DJ rapido",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(0.96f to "-4%", 1.00f to "0%", 1.04f to "+4%").forEach { (spd, label) ->
                        FilterChip(
                            selected = abs(state.speed - spd) < 0.01f,
                            onClick = { player.setSpeed(spd) },
                            label = { Text("BPM $label", maxLines = 1) },
                        )
                    }
                    listOf(-2 to "-2 st", 0 to "0 st", 2 to "+2 st").forEach { (st, label) ->
                        val targetPitch = 2.0.pow(st / 12.0).toFloat()
                        FilterChip(
                            selected = abs(state.pitch - targetPitch) < 0.02f,
                            onClick = { player.setPitch(targetPitch) },
                            label = { Text("Pitch $label", maxLines = 1) },
                        )
                    }
                }
            } else if (detectedInstruments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    detectedInstruments.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(item.icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(156.dp),
                            )
                            LinearProgressIndicator(
                                progress = { item.level.coerceIn(0f, 1f) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (!hasRecordAudio) {
                            "Concedi il permesso audio per rilevare in diretta gli strumenti presenti nel brano."
                        } else if (!state.isPlaying) {
                            "Avvia la riproduzione per analizzare gli strumenti del brano."
                        } else {
                            "Analisi spettrale attiva: nessun elemento dominante rilevato al momento."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (!hasRecordAudio) {
                        OutlinedButton(onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Attiva rilevamento audio")
                        }
                    }
                }
            }

            telemetry.detectedChord?.let { chord ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = scheme.primary.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "Accordo rilevato: ${chord.name}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProStudioEqualizerCard(
    eq: EqualizerSettings,
    onSetEnabled: (Boolean) -> Unit,
    onApplyPreset: (String) -> Unit,
    onSetBandGain: (Int, Float) -> Unit,
    onOpenFullEqualizer: () -> Unit,
    onOpenAutoEq: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    var bandGroup by rememberSaveable { mutableIntStateOf(0) }
    var localGains by remember(eq.gainsDb) {
        mutableStateOf(
            FloatArray(EQ_BAND_FREQS_HZ.size) { idx ->
                eq.gainsDb.getOrNull(idx)?.takeIf { it.isFinite() }?.coerceIn(-EQ_MAX_GAIN_DB, EQ_MAX_GAIN_DB) ?: 0f
            },
        )
    }

    val quickPresets = listOf(
        "Studio Flat" to EqualizerPresets.FLAT.name,
        "Rock" to "Rock",
        "Pop" to "Pop",
        "Jazz" to "Jazz",
        "Classica" to "Classical",
        "Bass Boost" to EqualizerPresets.BASS_HEAVY.name,
    )

    ProStudioGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProStudioSectionTitle(
                number = 2,
                icon = Icons.Rounded.GraphicEq,
                tint = scheme.primary,
                title = "Equalizzatore Studio",
                subtitle = "Preset rapidi in alto e 15 bande ordinate di precisione",
                trailing = {
                    Switch(
                        checked = eq.enabled,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSetEnabled(it)
                        },
                    )
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickPresets.forEach { (label, presetKey) ->
                    val selected = eq.enabled && eq.presetName.equals(presetKey, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onApplyPreset(presetKey)
                        },
                        label = { Text(label, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = scheme.primary.copy(alpha = 0.25f),
                            selectedLabelColor = scheme.primary,
                        ),
                    )
                }
            }

            EqualizerCurveGraph(gains = localGains, enabled = eq.enabled)

            ConnectedButtonGroup(
                items = listOf("Bassi", "Medi", "Alti").map { ConnectedButtonItem(it) },
                selectedIndex = bandGroup,
                onSelect = { bandGroup = it },
            )

            val startBand = bandGroup * 5
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (index in startBand until startBand + 5) {
                    val gain = localGains[index]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${eqBandLabel(EQ_BAND_FREQS_HZ[index])} Hz",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(56.dp),
                            maxLines = 1,
                        )
                        Slider(
                            value = gain,
                            onValueChange = { value ->
                                val clamped = value.coerceIn(-EQ_MAX_GAIN_DB, EQ_MAX_GAIN_DB)
                                localGains = localGains.copyOf().also { it[index] = clamped }
                            },
                            onValueChangeFinished = {
                                if (!eq.enabled) onSetEnabled(true)
                                onSetBandGain(index, localGains[index])
                            },
                            valueRange = -EQ_MAX_GAIN_DB..EQ_MAX_GAIN_DB,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = String.format(java.util.Locale.ROOT, "%+.1f dB", gain),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (abs(gain) > 0.2f && eq.enabled) scheme.primary else Color.Unspecified,
                            modifier = Modifier.width(54.dp),
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { onApplyPreset(EqualizerPresets.FLAT.name) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Studio Flat", maxLines = 1, softWrap = false)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onOpenAutoEq,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text("AutoEQ", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onOpenFullEqualizer,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text("Avanzato", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProStudioBalanceMixerCard(
    nativeAvailable: Boolean,
    mixerActive: Boolean,
    vocalLevel: Float,
    rhythmLevel: Float,
    harmonyLevel: Float,
    onToggleActive: (Boolean) -> Unit,
    onApplyPreset: (Float, Float, Float) -> Unit,
    onSetVocal: (Float) -> Unit,
    onSetRhythm: (Float) -> Unit,
    onSetHarmony: (Float) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    ProStudioGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProStudioSectionTitle(
                number = 3,
                icon = Icons.Rounded.Tune,
                tint = scheme.secondary,
                title = "Bilanciamento & Mixer Tracce",
                subtitle = "Regola Voce, Ritmo/808 e Armonia/Strumenti (default 100%)",
                trailing = {
                    Switch(
                        checked = mixerActive,
                        onCheckedChange = { enabled ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleActive(enabled)
                        },
                    )
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = abs(vocalLevel - 1f) < 0.02f && abs(rhythmLevel - 1f) < 0.02f && abs(harmonyLevel - 1f) < 0.02f,
                    onClick = { onApplyPreset(1f, 1f, 1f) },
                    label = { Text("Originale 100%", maxLines = 1) },
                )
                FilterChip(
                    selected = vocalLevel < 0.05f && rhythmLevel > 0.8f && harmonyLevel > 0.8f,
                    onClick = { onApplyPreset(0f, 1f, 1f) },
                    label = { Text("Karaoke", maxLines = 1) },
                )
                FilterChip(
                    selected = vocalLevel > 0.8f && rhythmLevel < 0.05f && harmonyLevel < 0.05f,
                    onClick = { onApplyPreset(1f, 0f, 0f) },
                    label = { Text("Solo Voce", maxLines = 1) },
                )
            }

            MixerChannelSlider("Voce", vocalLevel, Icons.Rounded.Mic, scheme.primary, onSetVocal)
            MixerChannelSlider("Ritmo / 808", rhythmLevel, Icons.Rounded.GraphicEq, scheme.secondary, onSetRhythm)
            MixerChannelSlider("Armonia / Strumenti", harmonyLevel, Icons.Rounded.MusicNote, scheme.tertiary, onSetHarmony)

            if (!nativeAvailable) {
                Text(
                    text = "I livelli sono pronti; la separazione attiva richiede il motore DSP nativo.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.78f),
                )
            }
        }
    }
}

@Composable
private fun MixerChannelSlider(
    label: String,
    level: Float,
    icon: ImageVector,
    accent: Color,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = if (level < 0.02f) "Muto" else "${(level * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (level < 0.02f) MaterialTheme.colorScheme.error else accent,
            )
        }
        Slider(
            value = level.coerceIn(0f, 1f),
            onValueChange = { onValueChange(it.coerceIn(0f, 1f)) },
            valueRange = 0f..1f,
        )
    }
}

@Composable
private fun ProStudioSpeedPitchCard(
    player: MusicPlayer,
    state: MusicPlayerState,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    var sliderSpeed by remember(state.speed) { mutableFloatStateOf(state.speed.coerceIn(0.50f, 1.50f)) }
    val currentSemitones = remember(state.pitch) {
        ((12.0 * (ln(state.pitch.toDouble().coerceIn(0.5, 2.0)) / ln(2.0))).roundToInt()).coerceIn(-6, 6)
    }

    ProStudioGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProStudioSectionTitle(
                number = 4,
                icon = Icons.Rounded.Speed,
                tint = scheme.tertiary,
                title = "Tempo & Tonalità",
                subtitle = "Regola Velocità (0.5x–1.5x) e Tonalità (-6/+6 semitoni)",
                trailing = {
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            sliderSpeed = 1.0f
                            player.setPlaybackParameters(1.0f, 1.0f)
                            if (!state.isCasting) player.setAppVolume(1.0f)
                        },
                    ) {
                        Text("Ripristina", maxLines = 1)
                    }
                },
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Velocità", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        "${String.format(java.util.Locale.US, "%.2f", sliderSpeed)}x",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                    )
                }
                Slider(
                    value = sliderSpeed,
                    onValueChange = { raw ->
                        val rounded = ((raw * 100f).roundToInt() / 100f).coerceIn(0.50f, 1.50f)
                        sliderSpeed = rounded
                        player.setSpeed(rounded)
                    },
                    valueRange = 0.50f..1.50f,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(0.50f, 0.75f, 1.00f, 1.25f, 1.50f).forEach { preset ->
                        FilterChip(
                            selected = abs(sliderSpeed - preset) < 0.015f,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                sliderSpeed = preset
                                player.setSpeed(preset)
                            },
                            label = { Text("${String.format(java.util.Locale.US, "%.2f", preset)}x", maxLines = 1) },
                        )
                    }
                }
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.25f))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tonalità (Semitoni)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        text = if (currentSemitones > 0) "+$currentSemitones st" else "$currentSemitones st",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.tertiary,
                    )
                }
                Slider(
                    value = currentSemitones.toFloat(),
                    onValueChange = { raw ->
                        val st = raw.roundToInt().coerceIn(-6, 6)
                        player.setPitch(2.0.pow(st / 12.0).toFloat())
                    },
                    valueRange = -6f..6f,
                    steps = 11,
                )
            }
        }
    }
}
