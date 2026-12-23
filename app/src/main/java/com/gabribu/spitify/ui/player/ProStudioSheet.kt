@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.gabribu.spitify.ui.player

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.widget.Toast
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.spitify.data.local.MiscSettings
import com.gabribu.spitify.playback.NativeAudioEngine
import com.gabribu.spitify.playback.AbLoopState
import com.gabribu.spitify.playback.BackingExportResult
import com.gabribu.spitify.playback.BackingTrackExporter
import com.gabribu.spitify.playback.ChromaticTunerEngine
import com.gabribu.spitify.playback.MusicPlayer
import com.gabribu.spitify.playback.MusicPlayerState
import com.gabribu.spitify.playback.PlaybackProgressState
import com.gabribu.spitify.playback.ProStudioSessionAnalyzer
import com.gabribu.spitify.playback.StemExportSettings
import com.gabribu.spitify.ui.settings.SettingsViewModel
import com.gabribu.spitify.ui.settings.EqualizerDialog
import com.gabribu.spitify.ui.settings.autoeq.AutoEqDialog
import com.gabribu.spitify.ui.player.BeatMode
import com.gabribu.spitify.ui.player.ClickSound
import com.gabribu.spitify.ui.player.Media3PositionClock
import com.gabribu.spitify.ui.player.PrecisionMetronomeEngine
import com.gabribu.spitify.ui.player.PrecisionTempoAnalyzer
import com.gabribu.spitify.ui.player.Subdivision
import com.gabribu.spitify.ui.player.TempoResult
import com.gabribu.spitify.ui.player.InstrumentMixerPanel
import com.gabribu.spitify.ui.common.ProStudioIcons
import com.gabribu.spitify.ui.theme.LocalIsDarkTheme
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.LocalLiquidGlassBackdrop
import com.gabribu.spitify.ui.theme.LocalLiquidGlassOverlayBackdrop
import com.gabribu.spitify.ui.theme.liquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassContainerColor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

internal enum class ProStudioTab(val label: String) {
    SMART_SYNC("Smart Sync"),
    LOOP_PITCH("Loop & Pitch"),
    EQUALIZER("Equalizzatore"),
    MIXER("Mixer Stem"),
    CHORDS_TUNER("Accordi & Tuner"),
    RTA_LUFS("RTA & LUFS"),
    STAGE_EXPORT("Palco & Export"),
}

private enum class ExportMixPreset(val title: String) {
    CURRENT("Mix Corrente"),
    KARAOKE("Karaoke (No Voce)"),
    DRUMLESS("Senza Batteria"),
    RHYTHM_SECTION("Solo Basso & Batteria"),
}

@Composable
internal fun ProStudioSheet(
    onDismiss: () -> Unit,
    player: MusicPlayer,
    state: MusicPlayerState,
    progressState: StateFlow<PlaybackProgressState>,
    lyricsState: LyricsUiState,
    settings: MiscSettings,
    onUpdateTunerRefHz: (Float) -> Unit,
    initialTab: ProStudioTab = ProStudioTab.SMART_SYNC,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val glassEnabled = LocalLiquidGlass.current
    val isDark = LocalIsDarkTheme.current
    val backdrop = LocalLiquidGlassOverlayBackdrop.current ?: LocalLiquidGlassBackdrop.current

    val progress by progressState.collectAsStateWithLifecycle()
    val abLoop by player.abLoopState.collectAsStateWithLifecycle()
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    val equalizer by settingsViewModel.equalizer.collectAsStateWithLifecycle()
    val audioSessionId = remember(state.current?.videoId, state.isPlaying) {
        player.currentAudioSessionId()
    }
    val trackKey = state.current?.videoId ?: state.current?.playbackUrl ?: state.current?.title
    val tempoAnalyzer = remember(trackKey) { PrecisionTempoAnalyzer(samplePeriodMs = 40L) }
    val syncPositionClock = remember { Media3PositionClock() }
    val syncMetronome = remember { PrecisionMetronomeEngine() }
    val captureAnchorPositionMs = remember(trackKey) { AtomicLong(-1L) }

    var selectedTab by remember { mutableStateOf(initialTab) }
    var showStageMode by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showAutoEq by remember { mutableStateOf(false) }
    var showInstrumentMixer by remember { mutableStateOf(false) }
    var smartTempoResult by remember(trackKey) { mutableStateOf<TempoResult?>(null) }
    var smartSyncAnalyzing by remember(trackKey) { mutableStateOf(false) }
    var smartSyncError by remember(trackKey) { mutableStateOf<String?>(null) }
    var smartMetronomeRunning by remember(trackKey) { mutableStateOf(false) }
    var smartBpm by remember(trackKey) { mutableIntStateOf(120) }
    var smartMeter by remember(trackKey) { mutableIntStateOf(4) }
    var smartOffsetMs by remember(trackKey) { mutableIntStateOf(0) }
    var mixerEngine by remember { mutableStateOf<NativeAudioEngine?>(null) }

    // Live audio-session analyzer for Chords, 31-band RTA, Oscilloscope, Goniometer & LUFS
    val sessionAnalyzer = remember { ProStudioSessionAnalyzer() }
    val telemetry by sessionAnalyzer.telemetry.collectAsStateWithLifecycle()

    LaunchedEffect(settings.proStudioRtaSensitivity, settings.proStudioRtaPeakHold, settings.proStudioTunerRefHz) {
        sessionAnalyzer.sensitivity = settings.proStudioRtaSensitivity
        sessionAnalyzer.peakHoldEnabled = settings.proStudioRtaPeakHold
        sessionAnalyzer.tunerRefHz = settings.proStudioTunerRefHz
    }

    val hasRecordAudioPermission = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val micTuner = remember { ChromaticTunerEngine() }
    var tunerListening by remember { mutableStateOf(false) }
    val tunerReading by micTuner.reading.collectAsStateWithLifecycle()

    LaunchedEffect(settings.proStudioTunerRefHz) {
        micTuner.referenceHz = settings.proStudioTunerRefHz
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasRecordAudioPermission.value = granted
        if (granted && audioSessionId > 0) {
            sessionAnalyzer.start(audioSessionId)
        }
        if (granted && selectedTab == ProStudioTab.SMART_SYNC) {
            tempoAnalyzer.clear()
            captureAnchorPositionMs.set(-1L)
            smartTempoResult = null
            smartSyncError = null
            smartSyncAnalyzing = true
        }
        if (granted && selectedTab == ProStudioTab.CHORDS_TUNER && !tunerListening) {
            tunerListening = micTuner.start()
        }
    }

    // Attach Visualizer when permission is available and player is playing
    LaunchedEffect(hasRecordAudioPermission.value, audioSessionId, state.isPlaying) {
        if (hasRecordAudioPermission.value && audioSessionId > 0 && state.isPlaying) {
            sessionAnalyzer.start(audioSessionId)
        } else if (!state.isPlaying) {
            sessionAnalyzer.stop()
        }
    }

    LaunchedEffect(selectedTab, hasRecordAudioPermission.value, state.isPlaying, trackKey) {
        if (selectedTab == ProStudioTab.SMART_SYNC && hasRecordAudioPermission.value &&
            state.isPlaying && smartTempoResult == null && !smartSyncAnalyzing
        ) {
            tempoAnalyzer.clear()
            captureAnchorPositionMs.set(-1L)
            smartSyncError = null
            smartSyncAnalyzing = true
        }
    }

    DisposableEffect(sessionAnalyzer, selectedTab, smartSyncAnalyzing, tempoAnalyzer, captureAnchorPositionMs) {
        sessionAnalyzer.onFftFrame =
            if (selectedTab == ProStudioTab.SMART_SYNC && smartSyncAnalyzing) {
                { fft ->
                    captureAnchorPositionMs.compareAndSet(-1L, syncPositionClock.positionMs())
                    tempoAnalyzer.addSpectrum(fft)
                }
            } else {
                null
            }
        onDispose { sessionAnalyzer.onFftFrame = null }
    }

    LaunchedEffect(selectedTab, smartSyncAnalyzing, hasRecordAudioPermission.value, state.isPlaying) {
        if (selectedTab == ProStudioTab.SMART_SYNC && smartSyncAnalyzing &&
            hasRecordAudioPermission.value && state.isPlaying
        ) {
            var seconds = 0
            while (seconds < 15 && smartTempoResult == null) {
                val result = tempoAnalyzer.analyze()
                val anchor = captureAnchorPositionMs.get()
                if (result != null && anchor >= 0L) {
                    val alignedResult = result.copy(firstBeatOffsetMs = anchor + result.firstBeatOffsetMs)
                    smartTempoResult = alignedResult
                    smartBpm = alignedResult.bpm
                    smartMeter = alignedResult.beatsPerBar
                    smartSyncAnalyzing = false
                    break
                }
                delay(1_000L)
                seconds++
            }
            if (smartTempoResult == null) {
                smartSyncError = "Analisi non riuscita. Verifica che il brano stia riproducendo audio."
                smartSyncAnalyzing = false
            }
        }
    }

    LaunchedEffect(player, state.isPlaying) {
        while (state.isPlaying) {
            syncPositionClock.update(player.currentPositionMs())
            delay(8L)
        }
    }

    DisposableEffect(syncMetronome) {
        onDispose { syncMetronome.stop() }
    }

    LaunchedEffect(smartMetronomeRunning, smartBpm, smartMeter, smartOffsetMs, state.isPlaying, smartTempoResult) {
        if (smartMetronomeRunning && state.isPlaying && smartTempoResult != null) {
            syncMetronome.start(
                bpm = smartBpm,
                beatsPerBar = smartMeter,
                subdivision = Subdivision.QUARTER,
                clickSound = ClickSound.WOOD,
                beatModes = List(smartMeter) { index ->
                    if (index == 0) BeatMode.ACCENT else BeatMode.NORMAL
                },
                firstBeatOffsetMs = smartTempoResult!!.firstBeatOffsetMs + smartOffsetMs,
                playing = { state.isPlaying },
                positionMs = syncPositionClock::positionMs,
                onError = { error ->
                    scope.launch {
                        smartMetronomeRunning = false
                        Toast.makeText(
                            context,
                            "Metronomo audio non disponibile: ${error.message}",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                },
            )
        } else {
            syncMetronome.stop()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            sessionAnalyzer.onFftFrame = null
            sessionAnalyzer.stop()
            micTuner.stop()
        }
    }

    val sheetShape = RoundedCornerShape(28.dp)
    val surfaceBg = if (glassEnabled) {
        liquidGlassContainerColor(
            color = if (isDark) scheme.surfaceContainerHigh.copy(alpha = 0.72f) else scheme.surfaceContainerHigh.copy(alpha = 0.82f),
            enabled = true,
            backdrop = backdrop,
        )
    } else {
        scheme.surfaceContainerHigh
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (glassEnabled) 0.35f else 0.50f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                shape = sheetShape,
                color = surfaceBg,
                contentColor = scheme.onSurface,
                tonalElevation = if (glassEnabled) 0.dp else 10.dp,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp)
                    .heightIn(max = 700.dp)
                    .clickable(enabled = false, onClick = {})
                    .then(
                        if (glassEnabled && backdrop != null) {
                            Modifier.liquidGlass(
                                backdrop = backdrop,
                                shape = sheetShape,
                                interactive = false,
                                forceDark = isDark,
                            )
                        } else {
                            Modifier.border(
                                width = 1.dp,
                                color = scheme.outlineVariant.copy(alpha = 0.35f),
                                shape = sheetShape,
                            )
                        }
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    scheme.primary.copy(alpha = if (isDark) 0.10f else 0.06f),
                                    Color.Transparent,
                                )
                            )
                        )
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(scheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = ProStudioIcons.TuningForkWave,
                                    contentDescription = null,
                                    tint = scheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Pro Studio",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    text = state.current?.let { "${it.title} • ${it.artist}" } ?: "Strumenti Esperti",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onDismiss()
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Chiudi Pro Studio")
                        }
                    }

                    // 4-Tab Selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProStudioTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    selectedTab = tab
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = scheme.primaryContainer,
                                    selectedLabelColor = scheme.onPrimaryContainer,
                                ),
                            )
                        }
                    }

                    // Tab Body
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(140)) },
                            label = "proStudioTabBody",
                        ) { tab ->
                            when (tab) {
                                ProStudioTab.SMART_SYNC -> SmartSyncTab(
                                    trackTitle = state.current?.title,
                                    trackArtist = state.current?.artist,
                                    tempoResult = smartTempoResult,
                                    bpm = smartBpm,
                                    meter = smartMeter,
                                    offsetMs = smartOffsetMs,
                                    isPlaying = state.isPlaying,
                                    isAnalyzing = smartSyncAnalyzing,
                                    error = smartSyncError,
                                    hasPermission = hasRecordAudioPermission.value,
                                    metronomeRunning = smartMetronomeRunning,
                                    onAnalyze = {
                                        if (!hasRecordAudioPermission.value) {
                                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        } else {
                                            tempoAnalyzer.clear()
                                            captureAnchorPositionMs.set(-1L)
                                            smartTempoResult = null
                                            smartSyncError = null
                                            smartMetronomeRunning = false
                                            smartSyncAnalyzing = true
                                        }
                                    },
                                    onBpmChange = { smartBpm = it.coerceIn(30, 300) },
                                    onMeterChange = { smartMeter = it },
                                    onOffsetChange = { smartOffsetMs = it },
                                    onToggleMetronome = { smartMetronomeRunning = !smartMetronomeRunning },
                                )
                                ProStudioTab.LOOP_PITCH -> LoopAndPitchTab(
                                    player = player,
                                    state = state,
                                    progress = progress,
                                    abLoop = abLoop,
                                    settings = settings,
                                )
                                ProStudioTab.EQUALIZER -> EqualizerTab(
                                    enabled = equalizer.enabled,
                                    presetName = equalizer.presetName,
                                    onEnabledChange = settingsViewModel::setEqualizerEnabled,
                                    onApplyPreset = settingsViewModel::applyEqPreset,
                                    onOpenEqualizer = { showEqualizer = true },
                                )
                                ProStudioTab.MIXER -> MixerTab(
                                    onOpenMixer = {
                                        val nativeEngine = player.nativeAudioEngine.get()
                                        if (nativeEngine.isAvailable) {
                                            mixerEngine = nativeEngine
                                            showInstrumentMixer = true
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Mixer Stem non disponibile per questo output audio",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                )
                                ProStudioTab.CHORDS_TUNER -> ChordsAndTunerTab(
                                    detectedChord = telemetry.detectedChord,
                                    visualizerActive = telemetry.visualizerActive,
                                    hasPermission = hasRecordAudioPermission.value,
                                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    tunerReading = tunerReading,
                                    tunerListening = tunerListening,
                                    onToggleTuner = {
                                        if (!hasRecordAudioPermission.value) {
                                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        } else if (tunerListening) {
                                            micTuner.stop()
                                            tunerListening = false
                                        } else {
                                            tunerListening = micTuner.start()
                                        }
                                    },
                                    referenceHz = settings.proStudioTunerRefHz,
                                    onSelectReferenceHz = onUpdateTunerRefHz,
                                )
                                ProStudioTab.RTA_LUFS -> RtaAndLufsTab(
                                    telemetry = telemetry,
                                    peakHoldEnabled = settings.proStudioRtaPeakHold,
                                    hasPermission = hasRecordAudioPermission.value,
                                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    onResetMeters = sessionAnalyzer::resetMeters,
                                )
                                ProStudioTab.STAGE_EXPORT -> StageAndExportTab(
                                    player = player,
                                    state = state,
                                    settings = settings,
                                    onOpenStageMode = { showStageMode = true },
                                )
                            }
                        }
                    }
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
    if (showInstrumentMixer && mixerEngine != null) {
        InstrumentMixerPanel(
            nativeEngine = checkNotNull(mixerEngine),
            onDismiss = { showInstrumentMixer = false; mixerEngine = null },
            isVisible = true,
            includeQuickEq = false,
        )
    }

    if (showStageMode) {
        ProStudioStageModeDialog(
            onDismiss = { showStageMode = false },
            player = player,
            state = state,
            progressState = progressState,
            lyricsState = lyricsState,
            detectedChord = telemetry.detectedChord?.name,
            keepScreenOn = settings.proStudioStageKeepScreenOn,
            fontScale = settings.proStudioStageFontScale,
        )
    }
}

@Composable
private fun SmartSyncTab(
    trackTitle: String?,
    trackArtist: String?,
    tempoResult: TempoResult?,
    bpm: Int,
    meter: Int,
    offsetMs: Int,
    isPlaying: Boolean,
    isAnalyzing: Boolean,
    error: String?,
    hasPermission: Boolean,
    metronomeRunning: Boolean,
    onAnalyze: () -> Unit,
    onBpmChange: (Int) -> Unit,
    onMeterChange: (Int) -> Unit,
    onOffsetChange: (Int) -> Unit,
    onToggleMetronome: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val meterChoices = listOf("2/4" to 2, "3/4" to 3, "4/4" to 4, "5/4" to 5, "6/8" to 6, "7/8" to 7, "12/8" to 12)

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerHigh.copy(alpha = 0.74f),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Metronomo Automatico Sincronizzato", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = listOfNotNull(trackTitle, trackArtist?.takeIf(String::isNotBlank)).joinToString(" · ")
                        .ifBlank { "Riproduci un brano per avviare Smart Sync." },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                )
                Text(
                    text = when {
                        isAnalyzing -> "Analisi dello spettro audio in corso…"
                        error != null -> error
                        tempoResult != null -> "Stima audio: ${tempoResult.bpm} BPM · ${tempoResult.beatsPerBar} battiti · confidenza ${(tempoResult.confidence * 100).toInt()}%"
                        !hasPermission -> "Consenti l'accesso audio per analizzare il ritmo reale del brano."
                        !isPlaying -> "Avvia la riproduzione per rilevare BPM e battito."
                        else -> "Il ritmo verrà rilevato dall'audio in riproduzione."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (error != null) scheme.error else scheme.onSurfaceVariant,
                )
                if (isAnalyzing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Button(
                    onClick = onAnalyze,
                    enabled = trackTitle != null && isPlaying && !isAnalyzing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (hasPermission) "Analizza BPM e misura" else "Consenti e analizza")
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerHigh.copy(alpha = 0.74f),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Tempo e allineamento", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = { onBpmChange(bpm - 1) }) { Text("−") }
                    Text("$bpm BPM", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { onBpmChange(bpm + 1) }) { Text("+") }
                }
                Slider(
                    value = bpm.toFloat(),
                    onValueChange = { onBpmChange(it.toInt()) },
                    valueRange = 30f..300f,
                )
                Text("Battiti per misura", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    meterChoices.forEach { (label, beats) ->
                        FilterChip(
                            selected = meter == beats,
                            onClick = { onMeterChange(beats) },
                            label = { Text(label, maxLines = 1) },
                        )
                    }
                }
                Text("Micro-offset: ${if (offsetMs >= 0) "+" else ""}${offsetMs} ms", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = offsetMs.toFloat(),
                    onValueChange = { onOffsetChange(it.toInt()) },
                    valueRange = -500f..500f,
                )
                Button(
                    onClick = onToggleMetronome,
                    enabled = tempoResult != null && isPlaying,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (metronomeRunning) "Ferma Smart Sync" else "Avvia metronomo sincronizzato")
                }
            }
        }
    }
}

@Composable
private fun EqualizerTab(
    enabled: Boolean,
    presetName: String,
    onEnabledChange: (Boolean) -> Unit,
    onApplyPreset: (String) -> Unit,
    onOpenEqualizer: () -> Unit,
) {
    val presets = listOf(
        "Studio Flat" to "Default",
        "Rock" to "Rock",
        "Pop" to "Pop",
        "Jazz" to "Jazz",
        "Classica" to "Classical",
        "Bass Boost" to "Bass Heavy",
    )
    Column(
        modifier = Modifier.fillMaxWidth().padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.74f),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Equalizzatore", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Preset rapidi e controllo Pro a 15 bande", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = enabled, onCheckedChange = onEnabledChange)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { (label, preset) ->
                        FilterChip(
                            selected = presetName == preset,
                            onClick = { onApplyPreset(preset) },
                            label = { Text(label, maxLines = 1) },
                        )
                    }
                }
                OutlinedButton(onClick = onOpenEqualizer, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Apri equalizzatore Pro")
                }
            }
        }
    }
}

@Composable
private fun MixerTab(onOpenMixer: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.74f),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Mixer Strumenti (Stem)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Voce, batteria, basso e accompagnamento partono ai livelli originali. Il mixer si attiva solo quando lo apri.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onOpenMixer, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Apri Mixer Stem")
            }
        }
    }
}

@Composable
private fun LoopAndPitchTab(
    player: MusicPlayer,
    state: MusicPlayerState,
    progress: PlaybackProgressState,
    abLoop: AbLoopState,
    settings: MiscSettings,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val durationMs = progress.durationMs.coerceAtLeast(1L)
    val posMs = progress.positionMs.coerceIn(0L, durationMs)
    val pointA = abLoop.pointAMs
    val pointB = abLoop.pointBMs

    // Convert PlaybackParameters.pitch <-> semitones (-12..+12)
    val currentSemitones = remember(state.pitch) {
        ((12.0 * (ln(state.pitch.toDouble().coerceIn(0.45, 2.2)) / ln(2.0))).roundToInt()).coerceIn(-12, 12)
    }
    var sliderSpeed by remember(state.speed) { mutableFloatStateOf(state.speed.coerceIn(0.50f, 1.50f)) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Section 1: A-B Practice Looper
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer.copy(alpha = 0.72f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AllInclusive, null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                        Text("Loop A–B di Precisione", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (abLoop.enabled && abLoop.loopCount > 0) {
                        Text(
                            "${abLoop.loopCount} cicli",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary,
                        )
                    }
                }

                // Visual A-B Loop timeline bar
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(scheme.surfaceContainerHighest),
                    ) {
                        if (pointA != null && pointB != null && pointB > pointA) {
                            val startFrac = (pointA.toFloat() / durationMs).coerceIn(0f, 1f)
                            val endFrac = (pointB.toFloat() / durationMs).coerceIn(startFrac, 1f)
                            Row(Modifier.fillMaxSize()) {
                                if (startFrac > 0f) Spacer(Modifier.weight(startFrac))
                                val loopWeight = (endFrac - startFrac).coerceAtLeast(0.01f)
                                Box(
                                    modifier = Modifier
                                        .weight(loopWeight)
                                        .fillMaxHeight()
                                        .background(if (abLoop.enabled) scheme.primary.copy(alpha = 0.55f) else scheme.outline.copy(alpha = 0.4f)),
                                )
                                val tailWeight = (1f - endFrac).coerceAtLeast(0f)
                                if (tailWeight > 0f) Spacer(Modifier.weight(tailWeight))
                            }
                        }
                        val posFrac = (posMs.toFloat() / durationMs).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(posFrac.coerceAtLeast(0.01f))
                                .height(14.dp),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Box(Modifier.width(3.dp).height(14.dp).background(scheme.onSurface))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("A: ${pointA?.let(::formatProStudioTime) ?: "--:--"}", style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                        Text("Attuale: ${formatProStudioTime(posMs)}", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        Text("B: ${pointB?.let(::formatProStudioTime) ?: "--:--"}", style = MaterialTheme.typography.labelSmall, color = scheme.tertiary)
                    }
                }

                // A / B / Loop / Reset buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            player.setAbLoopPointA(posMs)
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) { Text("Punto A", maxLines = 1) }

                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            player.setAbLoopPointB(posMs)
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) { Text("Punto B", maxLines = 1) }

                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            player.setAbLoopEnabled(!abLoop.enabled)
                        },
                        enabled = pointA != null && pointB != null && pointB > pointA,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) { Text(if (abLoop.enabled) "Loop ON" else "Loop OFF", maxLines = 1) }

                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            player.resetAbLoop()
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset loop A-B")
                    }
                }

                // Fine Nudge A / B controls (±500 ms)
                if (pointA != null || pointB != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = false,
                                onClick = { pointA?.let { player.setAbLoopPointA((it - 500L).coerceAtLeast(0L)) } },
                                label = { Text("A -0.5s", fontSize = 11.sp) },
                            )
                            FilterChip(
                                selected = false,
                                onClick = { pointA?.let { player.setAbLoopPointA((it + 500L).coerceAtMost(durationMs)) } },
                                label = { Text("A +0.5s", fontSize = 11.sp) },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = false,
                                onClick = { pointB?.let { player.setAbLoopPointB((it - 500L).coerceAtLeast(250L)) } },
                                label = { Text("B -0.5s", fontSize = 11.sp) },
                            )
                            FilterChip(
                                selected = false,
                                onClick = { pointB?.let { player.setAbLoopPointB((it + 500L).coerceAtMost(durationMs)) } },
                                label = { Text("B +0.5s", fontSize = 11.sp) },
                            )
                        }
                    }
                }

                if (settings.proStudioLoopPreRollPauseMs > 0 || settings.proStudioLoopAutoStepPercent > 0) {
                    Text(
                        text = buildString {
                            append("Impostazioni attive: ")
                            if (settings.proStudioLoopPreRollPauseMs > 0) {
                                append("Pausa pre-loop ${settings.proStudioLoopPreRollPauseMs} ms")
                            }
                            if (settings.proStudioLoopPreRollPauseMs > 0 && settings.proStudioLoopAutoStepPercent > 0) {
                                append(" • ")
                            }
                            if (settings.proStudioLoopAutoStepPercent > 0) {
                                append("+${settings.proStudioLoopAutoStepPercent}% velocità per ciclo")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Section 2: Independent Speed (0.50x - 1.50x) & Pitch (-12..+12 semitones)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer.copy(alpha = 0.72f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Speed, null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                        Text("Tempo & Pitch Indipendenti", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            sliderSpeed = 1.0f
                            player.resetPlaybackParameters()
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Ripristina velocità e intonazione")
                    }
                }

                // Speed without pitch shift
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Velocità (senza cambiare pitch)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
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
                        colors = SliderDefaults.colors(thumbColor = scheme.primary, activeTrackColor = scheme.primary),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(0.50f, 0.75f, 1.00f, 1.25f, 1.50f).forEach { preset ->
                            FilterChip(
                                selected = kotlin.math.abs(sliderSpeed - preset) < 0.015f,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    sliderSpeed = preset
                                    player.setSpeed(preset)
                                },
                                label = { Text("${String.format(java.util.Locale.US, "%.2f", preset)}x", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.3f))

                // Pitch (-12..+12 semitones) without speed shift
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Intonazione / Pitch (semitoni)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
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
                            val st = raw.roundToInt().coerceIn(-12, 12)
                            val pitchFactor = 2.0.pow(st / 12.0).toFloat()
                            player.setPitch(pitchFactor)
                        },
                        valueRange = -12f..12f,
                        steps = 23,
                        colors = SliderDefaults.colors(thumbColor = scheme.tertiary, activeTrackColor = scheme.tertiary),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val next = (currentSemitones - 1).coerceIn(-12, 12)
                                player.setPitch(2.0.pow(next / 12.0).toFloat())
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("-1 st") }
                        OutlinedButton(
                            onClick = { player.setPitch(1.0f) },
                            modifier = Modifier.weight(1f),
                        ) { Text("0 st") }
                        OutlinedButton(
                            onClick = {
                                val next = (currentSemitones + 1).coerceIn(-12, 12)
                                player.setPitch(2.0.pow(next / 12.0).toFloat())
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("+1 st") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChordsAndTunerTab(
    detectedChord: com.gabribu.spitify.playback.DetectedChord?,
    visualizerActive: Boolean,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    tunerReading: com.gabribu.spitify.playback.TunerReading,
    tunerListening: Boolean,
    onToggleTuner: () -> Unit,
    referenceHz: Float,
    onSelectReferenceHz: (Float) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Live Chord Detection + Guitar & Keyboard Diagrams
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer.copy(alpha = 0.72f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.MusicNote, null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                        Text("Rilevamento Accordi Live", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (!hasPermission) {
                        OutlinedButton(onClick = onRequestPermission) {
                            Text("Abilita Audio")
                        }
                    } else if (detectedChord != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = scheme.primaryContainer,
                        ) {
                            Text(
                                text = "${detectedChord.name} (${(detectedChord.confidence * 100).roundToInt()}%)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = scheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                    } else {
                        Text(
                            text = if (visualizerActive) "In ascolto..." else "Avvia il brano",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GuitarChordDiagram(chord = detectedChord, modifier = Modifier.weight(1f))
                    KeyboardChordDiagram(chord = detectedChord, modifier = Modifier.weight(1.25f))
                }
            }
        }

        // High-precision Chromatic Tuner
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer.copy(alpha = 0.72f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Accordatore Cromatico (±0.1 ct)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Rilevamento YIN sub-campione via microfono", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onToggleTuner()
                        },
                    ) {
                        Icon(
                            imageVector = if (tunerListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = if (tunerListening) "Ferma accordatore" else "Avvia accordatore",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (tunerListening) "Stop" else "Avvia")
                    }
                }

                ChromaticTunerGauge(reading = tunerReading, referenceHz = referenceHz)

                // Calibration quick switch (432 / 440 / 442 Hz)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("A4:", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    listOf(432f, 440f, 442f).forEach { hz ->
                        FilterChip(
                            selected = kotlin.math.abs(referenceHz - hz) < 0.2f,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onSelectReferenceHz(hz)
                            },
                            label = { Text("${hz.toInt()} Hz") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RtaAndLufsTab(
    telemetry: com.gabribu.spitify.playback.ProStudioAudioTelemetry,
    peakHoldEnabled: Boolean,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onResetMeters: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!hasPermission) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = scheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Serve l'autorizzazione audio per catturare lo spettro live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onRequestPermission) { Text("Consenti") }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer.copy(alpha = 0.72f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.GraphicEq, null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                        Text("Analizzatore Spettrale RTA (31 Bande)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onResetMeters, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Azzera picchi e LUFS")
                    }
                }

                Rta31BandVisualizer(
                    bands = telemetry.rtaBands,
                    peaks = telemetry.rtaPeaks,
                    peakHoldEnabled = peakHoldEnabled,
                )
            }
        }

        OscilloscopeAndGoniometer(
            waveform = telemetry.waveform,
            goniometerPoints = telemetry.goniometerPoints,
        )

        LufsTruePeakMeter(
            momentaryLufs = telemetry.momentaryLufs,
            shortTermLufs = telemetry.shortTermLufs,
            integratedLufs = telemetry.integratedLufs,
            truePeakDb = telemetry.truePeakDb,
        )
    }
}

@Composable
private fun StageAndExportTab(
    player: MusicPlayer,
    state: MusicPlayerState,
    settings: MiscSettings,
    onOpenStageMode: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val nativeEngine = remember(player) { player.nativeAudioEngine.get() }
    val downloadedTrackDao = remember(player) { player.downloadedTrackDao.get() }

    var selectedPreset by remember { mutableStateOf(ExportMixPreset.KARAOKE) }
    var exporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportMessage by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Stage Mode Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer.copy(alpha = 0.72f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Modalità Palco / Setlist", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Vista live ad alto contrasto con schermo sempre attivo, accordi e testi giganti e cambio scaletta rapido.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onOpenStageMode()
                        },
                    ) {
                        Icon(Icons.Rounded.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Apri Palco")
                    }
                }
            }
        }

        // Export Backing Track (.wav) Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer.copy(alpha = 0.72f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Esporta Base Audio (.wav)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Genera un file WAV (${settings.proStudioExportBitDepth}-bit) in Music/${settings.proStudioExportSubfolder} applicando il Mixer Strumenti a 4 bande.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ExportMixPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = { selectedPreset = preset },
                            label = { Text(preset.title) },
                            leadingIcon = if (selectedPreset == preset) {
                                { Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp)) }
                            } else null,
                        )
                    }
                }

                if (exporting) {
                    LinearProgressIndicator(
                        progress = { exportProgress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    )
                    Text(
                        "Esportazione WAV in corso: ${(exportProgress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.primary,
                    )
                }

                exportMessage?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }

                Button(
                    onClick = {
                        val currentTrack = state.current ?: return@Button
                        if (exporting) return@Button
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        exporting = true
                        exportProgress = 0f
                        exportMessage = null

                        val exportSettings = when (selectedPreset) {
                            ExportMixPreset.CURRENT -> {
                                val soloActive = nativeEngine.isAvailable && nativeEngine.isStemSoloModeActive()
                                fun gainFor(stem: Int): Float {
                                    if (!nativeEngine.isAvailable) return 1f
                                    if (soloActive) {
                                        return if (nativeEngine.isStemSoloed(stem)) nativeEngine.getStemLevel(stem) else 0f
                                    }
                                    return if (nativeEngine.isStemMuted(stem)) 0f else nativeEngine.getStemLevel(stem)
                                }
                                StemExportSettings(
                                    drumsGain = gainFor(0),
                                    vocalsGain = gainFor(1),
                                    bassGain = gainFor(2),
                                    otherGain = gainFor(3),
                                    bitDepth = settings.proStudioExportBitDepth,
                                    subfolder = settings.proStudioExportSubfolder,
                                    suffix = "CustomMix",
                                )
                            }
                            ExportMixPreset.KARAOKE -> StemExportSettings(
                                drumsGain = 1f,
                                vocalsGain = 0f,
                                bassGain = 1f,
                                otherGain = 1f,
                                bitDepth = settings.proStudioExportBitDepth,
                                subfolder = settings.proStudioExportSubfolder,
                                suffix = "Karaoke_NoVocals",
                            )
                            ExportMixPreset.DRUMLESS -> StemExportSettings(
                                drumsGain = 0f,
                                vocalsGain = 1f,
                                bassGain = 1f,
                                otherGain = 1f,
                                bitDepth = settings.proStudioExportBitDepth,
                                subfolder = settings.proStudioExportSubfolder,
                                suffix = "Drumless",
                            )
                            ExportMixPreset.RHYTHM_SECTION -> StemExportSettings(
                                drumsGain = 1.1f,
                                vocalsGain = 0f,
                                bassGain = 1.1f,
                                otherGain = 0.25f,
                                bitDepth = settings.proStudioExportBitDepth,
                                subfolder = settings.proStudioExportSubfolder,
                                suffix = "BassAndDrums",
                            )
                        }

                        scope.launch {
                            val result = BackingTrackExporter.exportTrack(
                                context = context,
                                track = currentTrack,
                                downloadedTrackDao = downloadedTrackDao,
                                settings = exportSettings,
                                onProgress = { exportProgress = it },
                            )
                            exporting = false
                            exportMessage = when (result) {
                                is BackingExportResult.Success -> "Base WAV salvata in: ${result.displayPath}"
                                is BackingExportResult.Error -> result.message
                            }
                        }
                    },
                    enabled = !exporting && state.current != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (exporting) "Esportazione in corso..." else "Esporta Base .WAV")
                }
            }
        }
    }
}

/**
 * Full-screen high-contrast Stage Mode with FLAG_KEEP_SCREEN_ON, giant chords & synced lyrics,
 * and quick setlist track switching.
 */
@Composable
private fun ProStudioStageModeDialog(
    onDismiss: () -> Unit,
    player: MusicPlayer,
    state: MusicPlayerState,
    progressState: StateFlow<PlaybackProgressState>,
    lyricsState: LyricsUiState,
    detectedChord: String?,
    keepScreenOn: Boolean,
    fontScale: Float,
) {
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val progress by progressState.collectAsStateWithLifecycle()
    val lyricsListState = rememberLazyListState()

    // Keep screen on while Stage Mode is open
    DisposableEffect(view, keepScreenOn) {
        val activity = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        if (keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (keepScreenOn) {
                activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    val lines = remember(lyricsState) {
        when (lyricsState) {
            is LyricsUiState.Success -> lyricsState.lines
            else -> emptyList()
        }
    }
    val activeLineIndex = remember(lines, progress.positionMs) {
        if (lines.isEmpty()) -1
        else lines.indexOfLast { it.timeMs <= progress.positionMs }.coerceAtLeast(0)
    }

    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0) {
            lyricsListState.animateScrollToItem((activeLineIndex - 1).coerceAtLeast(0))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // High-contrast stage surface (pure black background + crisp light typography)
        Surface(
            color = Color(0xFF07080B),
            contentColor = Color.White,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Top Bar: Track + Giant Chord Badge + Exit
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.current?.title ?: "Modalità Palco",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${state.current?.artist.orEmpty()} • ${formatProStudioTime(progress.positionMs)} / ${formatProStudioTime(progress.durationMs)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!detectedChord.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Text(
                                text = detectedChord,
                                fontSize = (26f * fontScale).sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Esci da Modalità Palco", tint = Color.White)
                    }
                }

                // Giant Lyrics Area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF101319))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    if (lines.isNotEmpty()) {
                        LazyColumn(
                            state = lyricsListState,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(lines) { index, line ->
                                val isCurrent = index == activeLineIndex
                                Text(
                                    text = line.text,
                                    fontSize = ((if (isCurrent) 28f else 21f) * fontScale).sp,
                                    lineHeight = ((if (isCurrent) 34f else 26f) * fontScale).sp,
                                    fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.42f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { player.seekTo(line.timeMs) },
                                )
                            }
                        }
                    } else if (lyricsState is LyricsUiState.Success && !lyricsState.plainLyrics.isNullOrBlank()) {
                        Text(
                            text = lyricsState.plainLyrics,
                            fontSize = (22f * fontScale).sp,
                            lineHeight = (30f * fontScale).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Nessun testo disponibile per questo brano.\nUsa la scaletta qui sotto per cambiare brano.",
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White.copy(alpha = 0.55f),
                            )
                        }
                    }
                }

                // Quick Setlist Switcher
                if (state.queue.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("Scaletta (${state.currentIndex + 1}/${state.queue.size})", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(state.queue) { idx, qTrack ->
                                val isActive = idx == state.currentIndex
                                Surface(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        player.seekToQueueItem(idx)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isActive) MaterialTheme.colorScheme.primary else Color(0xFF1A1E28),
                                    contentColor = if (isActive) MaterialTheme.colorScheme.onPrimary else Color.White,
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${qTrack.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Big Stage Transport Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { player.previous() },
                        modifier = Modifier.size(64.dp).clip(CircleShape).background(Color(0xFF1C202A)),
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Brano precedente", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    IconButton(
                        onClick = { player.togglePlayPause() },
                        modifier = Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pausa" else "Riproduci",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    IconButton(
                        onClick = { player.next() },
                        modifier = Modifier.size(64.dp).clip(CircleShape).background(Color(0xFF1C202A)),
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Brano successivo", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }
            }
        }
    }
}

private fun formatProStudioTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(java.util.Locale.US, "%d:%02d", min, sec)
}
