package com.gabribu.spitify.ui.metronome

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabribu.spitify.R
import com.gabribu.spitify.playback.MetronomeEngine
import com.gabribu.spitify.ui.common.MetronomeIcons
import com.gabribu.spitify.ui.common.adaptiveContentWidth
import com.gabribu.spitify.ui.player.BeatMode
import com.gabribu.spitify.ui.player.ClickSound
import com.gabribu.spitify.ui.player.Subdivision
import com.gabribu.spitify.ui.player.TapTempoDetector
import com.gabribu.spitify.ui.shell.FloatingNavDefaults
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassChrome
import com.gabribu.spitify.ui.theme.liquidGlassContainerColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val SLIDER_MIN_BPM = 20
private const val SLIDER_MAX_BPM = 800
private const val MIN_CUSTOM_BPM = 10

/**
 * Independent manual metronome with a sample-accurate PCM clock (up to 800+ BPM) and Liquid Glass controls.
 */
@Composable
fun MetronomeScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val engine = remember { MetronomeEngine() }
    val tapDetector = remember { TapTempoDetector() }

    var bpm by remember { mutableIntStateOf(120) }
    var beatsPerBar by remember { mutableIntStateOf(4) }
    var subdivision by remember { mutableStateOf(Subdivision.QUARTER) }
    var clickSound by remember { mutableStateOf(ClickSound.WOOD) }
    var beatModes by remember(beatsPerBar) {
        mutableStateOf(List(beatsPerBar) { index -> if (index == 0) BeatMode.ACCENT else BeatMode.NORMAL })
    }

    var metronomeRunning by remember { mutableStateOf(false) }
    var litBeat by remember { mutableIntStateOf(-1) }
    val pendulumAngleState = remember { mutableFloatStateOf(0f) }
    var beatPulseId by remember { mutableIntStateOf(0) }
    val beatGlowAnim = remember { Animatable(0.04f) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var vibrationEnabled by remember { mutableStateOf(true) }
    var flashEnabled by remember { mutableStateOf(false) }
    val flashAnim = remember { Animatable(0f) }

    var showBpmDialog by remember { mutableStateOf(false) }
    var bpmInputText by remember { mutableStateOf("120") }
    var bpmInputError by remember { mutableStateOf(false) }

    var tapMetrics by remember { mutableStateOf(tapDetector.getPrecisionMetrics()) }

    val vibrator = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            engine.stop()
            mainHandler.removeCallbacksAndMessages(null)
        }
    }

    LaunchedEffect(metronomeRunning, bpm, beatsPerBar, subdivision, clickSound, beatModes) {
        if (metronomeRunning) {
            engine.startLoop(
                bpm = bpm.toDouble(),
                beatsPerBar = beatsPerBar,
                subdivision = subdivision,
                clickSound = clickSound,
                beatModes = beatModes,
                onBeat = { beatIdx, isAccent ->
                    mainHandler.post {
                        litBeat = beatIdx
                        beatPulseId++

                        if (vibrationEnabled && vibrator?.hasVibrator() == true) {
                            runCatching {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    val effect = VibrationEffect.createOneShot(
                                        if (isAccent) 35L else 18L,
                                        if (isAccent) 255 else 120,
                                    )
                                    vibrator.vibrate(effect)
                                } else {
                                    @Suppress("DEPRECATION")
                                    vibrator.vibrate(if (isAccent) 35L else 18L)
                                }
                            }
                        }
                    }
                },
                onError = { error ->
                    mainHandler.post {
                        metronomeRunning = false
                        Toast.makeText(
                            context,
                            "Metronomo audio non disponibile: ${error.message}",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                },
            )

            // Frame-synced pendulum update read only in Canvas draw phase (zero recompositions).
            val startTimeNs = SystemClock.elapsedRealtimeNanos()
            val beatPeriodNs = 60_000_000_000.0 / bpm.coerceAtLeast(MIN_CUSTOM_BPM)
            while (metronomeRunning) {
                withFrameNanos { frameNs ->
                    val elapsedNs = frameNs - startTimeNs
                    val phase = (elapsedNs % (2.0 * beatPeriodNs)) / beatPeriodNs
                    pendulumAngleState.floatValue = (sin(phase * PI) * 25.0).toFloat()
                }
            }
        } else {
            engine.stop()
            litBeat = -1
            pendulumAngleState.floatValue = 0f
        }
    }

    val liquidGlass = LocalLiquidGlass.current
    val scrollState = rememberScrollState()

    LaunchedEffect(beatPulseId, metronomeRunning) {
        if (metronomeRunning && beatPulseId > 0) {
            beatGlowAnim.snapTo(0.30f)
            beatGlowAnim.animateTo(0.04f, animationSpec = tween(140))
        } else {
            beatGlowAnim.snapTo(0.04f)
        }
    }

    LaunchedEffect(beatPulseId, flashEnabled, metronomeRunning) {
        if (flashEnabled && metronomeRunning && beatPulseId > 0) {
            flashAnim.snapTo(0.85f)
            flashAnim.animateTo(0f, animationSpec = tween(180))
        }
    }

    // Explicit white thumb over primary theme track so the moving knob stays unmistakably visible.
    val themedSwitchColors = SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        uncheckedThumbColor = Color.White,
        checkedTrackColor = MaterialTheme.colorScheme.primary,
        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        checkedBorderColor = Color.Transparent,
        uncheckedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
    )

    val openBpmInput = {
        bpmInputText = bpm.toString()
        bpmInputError = false
        showBpmDialog = true
    }

    val onStepBpm: (Int) -> Unit = { delta ->
        bpm = applyStepBpm(bpm, delta)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isTwoColumn = maxWidth >= 640.dp

        if (flashEnabled && flashAnim.value > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = flashAnim.value * 0.25f)),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = maxOf(160.dp, FloatingNavDefaults.contentBottomPadding() + 24.dp))
                .adaptiveContentWidth(maxWidth = if (isTwoColumn) 1160.dp else 840.dp),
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = MetronomeIcons.MetronomeFilled,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Metronomo Manuale",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Studio indipendente • fino a 800+ BPM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (isTwoColumn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(0.92f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        PendulumBeatsCard(
                            liquidGlass = liquidGlass,
                            beatGlow = { beatGlowAnim.value },
                            pendulumAngle = { pendulumAngleState.floatValue },
                            pendulumHeight = 230.dp,
                            beatsPerBar = beatsPerBar,
                            beatModes = beatModes,
                            litBeat = litBeat,
                            onBeatModeCycle = { index, nextMode ->
                                val updated = beatModes.toMutableList()
                                if (index < updated.size) {
                                    updated[index] = nextMode
                                    beatModes = updated
                                }
                            },
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1.08f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        BpmControlsCard(
                            bpm = bpm,
                            liquidGlass = liquidGlass,
                            beatGlow = { beatGlowAnim.value },
                            onOpenCustomInput = openBpmInput,
                            onStepBpm = onStepBpm,
                            onSliderChange = { bpm = it },
                        )
                        MeasuresCard(
                            beatsPerBar = beatsPerBar,
                            liquidGlass = liquidGlass,
                            onSelectBeats = { b ->
                                beatsPerBar = b
                                beatModes = List(b) { i -> if (i == 0) BeatMode.ACCENT else BeatMode.NORMAL }
                            },
                        )
                        SubdivisionsCard(
                            subdivision = subdivision,
                            liquidGlass = liquidGlass,
                            onSelectSubdivision = { subdivision = it },
                        )
                        TrainingSoundCard(
                            tapMetrics = tapMetrics,
                            clickSound = clickSound,
                            vibrationEnabled = vibrationEnabled,
                            flashEnabled = flashEnabled,
                            liquidGlass = liquidGlass,
                            switchColors = themedSwitchColors,
                            onTapTempo = {
                                val detected = tapDetector.tap()
                                bpm = detected.coerceIn(SLIDER_MIN_BPM, SLIDER_MAX_BPM)
                                tapMetrics = tapDetector.getPrecisionMetrics()
                            },
                            onSelectSound = { clickSound = it },
                            onVibrationChange = { vibrationEnabled = it },
                            onFlashChange = { flashEnabled = it },
                        )
                        StartStopMetronomeButton(
                            running = metronomeRunning,
                            liquidGlass = liquidGlass,
                            onToggle = { metronomeRunning = !metronomeRunning },
                        )
                    }
                }
            } else {
                PendulumBeatsCard(
                    liquidGlass = liquidGlass,
                    beatGlow = { beatGlowAnim.value },
                    pendulumAngle = { pendulumAngleState.floatValue },
                    pendulumHeight = 180.dp,
                    beatsPerBar = beatsPerBar,
                    beatModes = beatModes,
                    litBeat = litBeat,
                    onBeatModeCycle = { index, nextMode ->
                        val updated = beatModes.toMutableList()
                        if (index < updated.size) {
                            updated[index] = nextMode
                            beatModes = updated
                        }
                    },
                )
                BpmControlsCard(
                    bpm = bpm,
                    liquidGlass = liquidGlass,
                    beatGlow = { beatGlowAnim.value },
                    onOpenCustomInput = openBpmInput,
                    onStepBpm = onStepBpm,
                    onSliderChange = { bpm = it },
                )
                MeasuresCard(
                    beatsPerBar = beatsPerBar,
                    liquidGlass = liquidGlass,
                    onSelectBeats = { b ->
                        beatsPerBar = b
                        beatModes = List(b) { i -> if (i == 0) BeatMode.ACCENT else BeatMode.NORMAL }
                    },
                )
                SubdivisionsCard(
                    subdivision = subdivision,
                    liquidGlass = liquidGlass,
                    onSelectSubdivision = { subdivision = it },
                )
                TrainingSoundCard(
                    tapMetrics = tapMetrics,
                    clickSound = clickSound,
                    vibrationEnabled = vibrationEnabled,
                    flashEnabled = flashEnabled,
                    liquidGlass = liquidGlass,
                    switchColors = themedSwitchColors,
                    onTapTempo = {
                        val detected = tapDetector.tap()
                        bpm = detected.coerceIn(SLIDER_MIN_BPM, SLIDER_MAX_BPM)
                        tapMetrics = tapDetector.getPrecisionMetrics()
                    },
                    onSelectSound = { clickSound = it },
                    onVibrationChange = { vibrationEnabled = it },
                    onFlashChange = { flashEnabled = it },
                )
                StartStopMetronomeButton(
                    running = metronomeRunning,
                    liquidGlass = liquidGlass,
                    onToggle = { metronomeRunning = !metronomeRunning },
                )
            }
        }
    }

    if (showBpmDialog) {
        val applyCustomBpm = {
            val parsed = bpmInputText.trim().toIntOrNull()
            if (parsed != null && parsed >= MIN_CUSTOM_BPM) {
                bpm = parsed
                showBpmDialog = false
            } else {
                bpmInputError = true
            }
        }
        AlertDialog(
            onDismissRequest = { showBpmDialog = false },
            title = { Text("Imposta BPM", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Inserisci qualsiasi velocità desiderata (min. $MIN_CUSTOM_BPM BPM, senza limite massimo).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = bpmInputText,
                        onValueChange = { raw ->
                            bpmInputText = raw.filter { it.isDigit() }.take(5)
                            bpmInputError = false
                        },
                        label = { Text("BPM") },
                        singleLine = true,
                        isError = bpmInputError,
                        supportingText = if (bpmInputError) {
                            { Text("Inserisci un numero intero ≥ $MIN_CUSTOM_BPM") }
                        } else null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { applyCustomBpm() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = applyCustomBpm) {
                    Text("Applica", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBpmDialog = false }) {
                    Text("Annulla")
                }
            },
        )
    }
}

@Composable
private fun PendulumBeatsCard(
    liquidGlass: Boolean,
    beatGlow: () -> Float,
    pendulumAngle: () -> Float,
    pendulumHeight: Dp,
    beatsPerBar: Int,
    beatModes: List<BeatMode>,
    litBeat: Int,
    onBeatModeCycle: (index: Int, nextMode: BeatMode) -> Unit,
) {
    val pyramidPath = remember { Path() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .metronomeGlassSurface(
                shape = RoundedCornerShape(28.dp),
                enabled = liquidGlass,
                glow = beatGlow,
                base = MaterialTheme.colorScheme.surfaceContainerHigh,
                accent = MaterialTheme.colorScheme.primary,
            ),
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Metronomo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pendulumHeight),
                contentAlignment = Alignment.Center,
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

                    pyramidPath.rewind()
                    pyramidPath.moveTo(centerX - pyramidWidthBottom / 2f, bottomY)
                    pyramidPath.lineTo(centerX + pyramidWidthBottom / 2f, bottomY)
                    pyramidPath.lineTo(centerX + pyramidWidthTop / 2f, topY)
                    pyramidPath.lineTo(centerX - pyramidWidthTop / 2f, topY)
                    pyramidPath.close()

                    drawPath(path = pyramidPath, color = surfaceContainer.copy(alpha = 0.5f))
                    drawPath(
                        path = pyramidPath,
                        color = primaryColor.copy(alpha = 0.3f),
                        style = Stroke(width = 2.dp.toPx()),
                    )

                    val scaleSteps = 6
                    for (i in 0..scaleSteps) {
                        val sy = topY + (bottomY - topY) * (0.25f + 0.5f * (i / scaleSteps.toFloat()))
                        val sw = 16.dp.toPx()
                        drawLine(
                            color = onSurfaceVariant.copy(alpha = 0.3f),
                            start = Offset(centerX - sw, sy),
                            end = Offset(centerX + sw, sy),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    val rad = pendulumAngle() * (PI / 180.0).toFloat()
                    val rodLength = (bottomY - topY) * 0.85f
                    val bobX = centerX + sin(rad) * rodLength
                    val bobY = topY + cos(rad) * rodLength

                    drawLine(
                        color = primaryColor,
                        start = Offset(centerX, topY),
                        end = Offset(bobX, bobY),
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.3f),
                        radius = 16.dp.toPx(),
                        center = Offset(bobX, bobY),
                    )
                    drawCircle(
                        color = primaryColor,
                        radius = 10.dp.toPx(),
                        center = Offset(bobX, bobY),
                    )
                }
            }

            Text(
                text = "Battiti della misura (tocca per modificare l'accento)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(beatsPerBar) { index ->
                    val mode = beatModes.getOrElse(index) { BeatMode.NORMAL }
                    val isLit = litBeat == index

                    val ledColor by animateColorAsState(
                        targetValue = when {
                            isLit && mode == BeatMode.ACCENT -> MaterialTheme.colorScheme.primary
                            isLit && mode == BeatMode.NORMAL -> MaterialTheme.colorScheme.secondary
                            isLit && mode == BeatMode.MUTE -> MaterialTheme.colorScheme.outline
                            mode == BeatMode.ACCENT -> MaterialTheme.colorScheme.primaryContainer
                            mode == BeatMode.NORMAL -> MaterialTheme.colorScheme.surfaceContainerHighest
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        },
                        label = "ledColor_$index",
                    )

                    val scale by animateFloatAsState(
                        targetValue = if (isLit) 1.25f else 1.0f,
                        animationSpec = tween(80),
                        label = "ledScale_$index",
                    )

                    Surface(
                        onClick = {
                            val nextMode = when (mode) {
                                BeatMode.ACCENT -> BeatMode.NORMAL
                                BeatMode.NORMAL -> BeatMode.MUTE
                                BeatMode.MUTE -> BeatMode.ACCENT
                            }
                            onBeatModeCycle(index, nextMode)
                        },
                        shape = CircleShape,
                        color = ledColor,
                        modifier = Modifier
                            .size(if (index == 0) 44.dp else 38.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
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
                                    },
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
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BpmControlsCard(
    bpm: Int,
    liquidGlass: Boolean,
    beatGlow: () -> Float,
    onOpenCustomInput: () -> Unit,
    onStepBpm: (Int) -> Unit,
    onSliderChange: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .metronomeGlassSurface(
                shape = RoundedCornerShape(28.dp),
                enabled = liquidGlass,
                glow = beatGlow,
                base = MaterialTheme.colorScheme.surfaceContainerHigh,
                accent = MaterialTheme.colorScheme.primary,
            ),
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Clickable BPM display for unlimited manual numeric entry
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onOpenCustomInput)
                    .semantics {
                        role = Role.Button
                        contentDescription = "BPM attuale $bpm, tocca per inserire una velocità manuale"
                    }
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "$bpm",
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 58.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "BPM",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Modifica BPM",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                        modifier = Modifier
                            .padding(bottom = 14.dp)
                            .size(18.dp),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Text(
                        text = getTempoMarking(bpm),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                }

                Text(
                    text = "Tocca il numero per digitare qualsiasi BPM",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            // -5, -1, +1, +5 with progressive acceleration while held
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(-5, -1, 1, 5).forEach { step ->
                    BpmStepButton(step = step, onStep = onStepBpm)
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = bpm.toFloat().coerceIn(SLIDER_MIN_BPM.toFloat(), SLIDER_MAX_BPM.toFloat()),
                    onValueChange = { onSliderChange(it.roundToInt().coerceIn(SLIDER_MIN_BPM, SLIDER_MAX_BPM)) },
                    valueRange = SLIDER_MIN_BPM.toFloat()..SLIDER_MAX_BPM.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "$SLIDER_MIN_BPM BPM",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "$SLIDER_MAX_BPM BPM",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun BpmStepButton(
    step: Int,
    onStep: (Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val latestOnStep by rememberUpdatedState(onStep)
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = tween(70),
        label = "bpmStepScale_$step",
    )
    val label = if (step > 0) "+$step" else "$step"

    Surface(
        shape = CircleShape,
        color = if (pressed) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
        },
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics {
                role = Role.Button
                contentDescription = "Cambia velocità di $label BPM"
                onClick {
                    latestOnStep(step)
                    true
                }
            }
            .pointerInput(step) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    latestOnStep(step)
                    val repeatJob = scope.launch {
                        delay(360L)
                        var ticks = 0
                        while (true) {
                            val mult = when {
                                abs(step) >= 5 && ticks >= 14 -> 4
                                abs(step) >= 5 && ticks >= 6 -> 2
                                ticks >= 14 -> 2
                                else -> 1
                            }
                            latestOnStep(step * mult)
                            ticks++
                            val waitMs = when {
                                ticks >= 14 -> 35L
                                ticks >= 6 -> 65L
                                else -> 115L
                            }
                            delay(waitMs)
                        }
                    }
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        repeatJob.cancel()
                        pressed = false
                    }
                }
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (pressed) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
            )
        }
    }
}

@Composable
private fun MeasuresCard(
    beatsPerBar: Int,
    liquidGlass: Boolean,
    onSelectBeats: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassChrome(
                RoundedCornerShape(28.dp),
                enabled = liquidGlass,
                preset = LiquidGlassPreset.Card,
            ),
        shape = RoundedCornerShape(28.dp),
        color = liquidGlassContainerColor(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            enabled = liquidGlass,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.metro_measures),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "TEMPO IN BATTUTA",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("2/4", "3/4", "4/4", "5/4", "6/8", "7/8", "12/8").forEach { ts ->
                    val b = ts.substringBefore("/").toInt()
                    val selected = beatsPerBar == b

                    Surface(
                        onClick = { onSelectBeats(b) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
                        },
                        modifier = Modifier.widthIn(min = 52.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = ts,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubdivisionsCard(
    subdivision: Subdivision,
    liquidGlass: Boolean,
    onSelectSubdivision: (Subdivision) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassChrome(
                RoundedCornerShape(28.dp),
                enabled = liquidGlass,
                preset = LiquidGlassPreset.Card,
            ),
        shape = RoundedCornerShape(28.dp),
        color = liquidGlassContainerColor(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            enabled = liquidGlass,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Suddivisioni",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "RITMO BATTITO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    Subdivision.QUARTER to ("1/4" to "1 colpo"),
                    Subdivision.EIGHTH to ("1/8" to "2 ottavi"),
                    Subdivision.TRIPLET to ("3/8" to "3 terzetti"),
                    Subdivision.SIXTEENTH to ("1/16" to "4 sedicesimi"),
                ).forEach { (sub, labels) ->
                    val (code, desc) = labels
                    val selected = subdivision == sub

                    Surface(
                        onClick = { onSelectSubdivision(sub) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = code,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrainingSoundCard(
    tapMetrics: TapTempoDetector.PrecisionMetrics,
    clickSound: ClickSound,
    vibrationEnabled: Boolean,
    flashEnabled: Boolean,
    liquidGlass: Boolean,
    switchColors: androidx.compose.material3.SwitchColors,
    onTapTempo: () -> Unit,
    onSelectSound: (ClickSound) -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onFlashChange: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassChrome(
                RoundedCornerShape(28.dp),
                enabled = liquidGlass,
                preset = LiquidGlassPreset.Card,
            ),
        shape = RoundedCornerShape(28.dp),
        color = liquidGlassContainerColor(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            enabled = liquidGlass,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.metro_training_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Surface(
                onClick = onTapTempo,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "TAP TEMPO",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }

                    if (tapMetrics.tapCount >= 2) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Deviazione: ±${tapMetrics.averageDeviationMs.toInt()} ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Stabilità: ${(tapMetrics.stability * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    } else {
                        Text(
                            text = "Tocca ripetutamente a tempo (fino a 800 BPM)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f),
                        )
                    }
                }
            }

            Text(
                text = "Suono Click",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ClickSound.entries.forEach { sound ->
                    val selected = clickSound == sound
                    Surface(
                        onClick = { onSelectSound(sound) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (sound == ClickSound.WOOD) "Legno" else sound.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Vibration,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Vibrazione tattile",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Switch(
                    checked = vibrationEnabled,
                    onCheckedChange = onVibrationChange,
                    colors = switchColors,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FlashOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Flash schermo sul battito",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Switch(
                    checked = flashEnabled,
                    onCheckedChange = onFlashChange,
                    colors = switchColors,
                )
            }
        }
    }
}

@Composable
private fun StartStopMetronomeButton(
    running: Boolean,
    liquidGlass: Boolean,
    onToggle: () -> Unit,
) {
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(24.dp),
        color = if (running) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        border = if (liquidGlass) {
            BorderStroke(
                0.8.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.34f),
                        Color.White.copy(alpha = 0.08f),
                    ),
                ),
            )
        } else null,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (running) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(if (running) R.string.metro_stop else R.string.metro_start),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (running) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

private fun applyStepBpm(current: Int, delta: Int): Int {
    val next = current + delta
    return if (delta > 0 && current <= SLIDER_MAX_BPM) {
        next.coerceAtMost(SLIDER_MAX_BPM)
    } else {
        next.coerceAtLeast(MIN_CUSTOM_BPM)
    }
}

private fun Modifier.metronomeGlassSurface(
    shape: RoundedCornerShape,
    enabled: Boolean,
    glow: () -> Float,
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
                        colors = listOf(accent.copy(alpha = glow()), Color.Transparent),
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

private fun getTempoMarking(bpm: Int): String = when {
    bpm < 60 -> "Largo"
    bpm in 60..65 -> "Larghetto"
    bpm in 66..75 -> "Adagio"
    bpm in 76..107 -> "Andante"
    bpm in 108..119 -> "Moderato"
    bpm in 120..139 -> "Allegro"
    bpm in 140..167 -> "Vivace"
    bpm in 168..200 -> "Presto"
    bpm in 201..399 -> "Prestissimo"
    else -> "Ultra"
}
