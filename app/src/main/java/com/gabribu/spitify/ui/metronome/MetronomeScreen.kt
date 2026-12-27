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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlin.math.PI
import kotlin.math.sin

/**
 * Independent manual metronome with a sample-accurate PCM clock and Liquid Glass controls.
 */
@Composable
fun MetronomeScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val engine = remember { com.gabribu.spitify.playback.MetronomeEngine() }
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
    val pendulumAngleState = remember { mutableFloatStateOf(0f) }
    var beatPulseId by remember { mutableIntStateOf(0) }
    val beatGlowAnim = remember { Animatable(0.04f) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    // Toggles
    var vibrationEnabled by remember { mutableStateOf(true) }
    var flashEnabled by remember { mutableStateOf(false) }
    val flashAnim = remember { Animatable(0f) }

    // Tap metrics
    var tapMetrics by remember { mutableStateOf(tapDetector.getPrecisionMetrics()) }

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

    // Engine Lifecycle & Beat Callback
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
            val beatPeriodNs = (60_000_000_000.0 / bpm.coerceIn(40, 240)).toDouble()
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
            flashAnim.snapTo(0.8f)
            flashAnim.animateTo(0f, animationSpec = tween(90))
        } else {
            flashAnim.snapTo(0f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Flash Screen Overlay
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
                            text = "Metronomo Manuale",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Studio indipendente dalla riproduzione",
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
                        glow = { beatGlowAnim.value },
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

                            // Pendolo rotabile (letto solo in draw phase)
                            val rad = pendulumAngleState.floatValue * (PI / 180.0).toFloat()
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
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                        glow = { beatGlowAnim.value },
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
                                onClick = { bpm = (bpm + step).coerceIn(40, 240) },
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
                        onValueChange = { bpm = it.toInt().coerceIn(40, 240) },
                        valueRange = 40f..240f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    )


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
                    // Unified Misure header (Time Signature + Suddivisioni on two rows)
                    Text(
                        text = androidx.compose.ui.res.stringResource(com.gabribu.spitify.R.string.metro_measures),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("2/4", "3/4", "4/4", "5/4", "6/8", "7/8", "12/8").forEach { ts ->
                            val b = ts.substringBefore("/").toInt()
                            val selected = beatsPerBar == b

                            Surface(
                                onClick = {
                                    beatsPerBar = b
                                    beatModes = List(b) { i -> if (i == 0) BeatMode.ACCENT else BeatMode.NORMAL }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                                modifier = Modifier.widthIn(min = 48.dp)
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Subdivision.QUARTER to "¼",
                            Subdivision.EIGHTH to "⅛",
                            Subdivision.TRIPLET to "⅜",
                            Subdivision.SIXTEENTH to "⅟₁₆"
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
                        text = androidx.compose.ui.res.stringResource(com.gabribu.spitify.R.string.metro_training_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    // TAP TEMPO Button
                    Surface(
                        onClick = {
                            val detected = tapDetector.tap()
                            bpm = detected.coerceIn(40, 240)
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
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (sound == ClickSound.WOOD) "Legno" else sound.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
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

            // 5. Pulsante Principale AVVIA / FERMA + Allinea ora (riallinea campione 0 / battito 1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = { metronomeRunning = !metronomeRunning },
                    shape = RoundedCornerShape(24.dp),
                    color = if (metronomeRunning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    border = if (liquidGlass) {
                        androidx.compose.foundation.BorderStroke(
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
                        .weight(1f)
                        .height(64.dp),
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
                            text = androidx.compose.ui.res.stringResource(
                                if (metronomeRunning) com.gabribu.spitify.R.string.metro_stop else com.gabribu.spitify.R.string.metro_start,
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (metronomeRunning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                if (metronomeRunning) {
                    Surface(
                        onClick = { engine.alignNow() },
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = if (liquidGlass) {
                            androidx.compose.foundation.BorderStroke(
                                0.8.dp,
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.34f),
                                        Color.White.copy(alpha = 0.08f),
                                    ),
                                ),
                            )
                        } else null,
                        modifier = Modifier.height(64.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Allinea ora",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }


        }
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
