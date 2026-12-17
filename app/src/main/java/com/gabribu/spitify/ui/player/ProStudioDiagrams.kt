package com.gabribu.spitify.ui.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabribu.spitify.playback.DetectedChord
import com.gabribu.spitify.playback.TunerReading
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Compact 6-string guitar chord diagram showing open (O), muted (X), and fretted positions.
 */
@Composable
internal fun GuitarChordDiagram(
    chord: DetectedChord?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val frets = chord?.guitarFrets ?: intArrayOf(-1, -1, -1, -1, -1, -1)
    val positiveFrets = frets.filter { it > 0 }
    val minFret = positiveFrets.minOrNull() ?: 1
    val baseFret = if ((positiveFrets.maxOrNull() ?: 0) <= 4) 1 else minFret

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.65f))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (baseFret > 1) "Chitarra (${baseFret}fr)" else "Chitarra",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Canvas(modifier = Modifier.size(width = 108.dp, height = 96.dp)) {
            val padX = 12f
            val topY = 18f
            val gridW = size.width - padX * 2
            val gridH = size.height - topY - 8f
            val stringDx = gridW / 5f
            val fretDy = gridH / 4f

            // Nut or top fret
            drawLine(
                color = scheme.onSurface.copy(alpha = if (baseFret == 1) 0.85f else 0.35f),
                start = Offset(padX, topY),
                end = Offset(padX + gridW, topY),
                strokeWidth = if (baseFret == 1) 5f else 2f,
            )

            // Horizontal frets
            for (f in 1..4) {
                val y = topY + f * fretDy
                drawLine(
                    color = scheme.outlineVariant.copy(alpha = 0.6f),
                    start = Offset(padX, y),
                    end = Offset(padX + gridW, y),
                    strokeWidth = 1.6f,
                )
            }

            // Vertical strings + open/muted/finger markers
            for (s in 0 until 6) {
                val x = padX + s * stringDx
                drawLine(
                    color = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                    start = Offset(x, topY),
                    end = Offset(x, topY + gridH),
                    strokeWidth = 1.8f,
                )

                val fret = frets[s]
                if (fret < 0) {
                    // X muted string
                    val r = 4f
                    val cy = topY - 9f
                    drawLine(scheme.error.copy(alpha = 0.85f), Offset(x - r, cy - r), Offset(x + r, cy + r), 2f)
                    drawLine(scheme.error.copy(alpha = 0.85f), Offset(x - r, cy + r), Offset(x + r, cy - r), 2f)
                } else if (fret == 0) {
                    // O open string
                    drawCircle(
                        color = scheme.primary,
                        radius = 4.5f,
                        center = Offset(x, topY - 9f),
                        style = Stroke(width = 2f),
                    )
                } else {
                    val relFret = (fret - baseFret + 1).coerceIn(1, 4)
                    val cy = topY + (relFret - 0.5f) * fretDy
                    drawCircle(
                        color = scheme.primary,
                        radius = min(stringDx, fretDy) * 0.34f,
                        center = Offset(x, cy),
                    )
                }
            }
        }
    }
}

/**
 * 1-octave keyboard mini-diagram highlighting active chord pitch classes.
 */
@Composable
internal fun KeyboardChordDiagram(
    chord: DetectedChord?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val active = chord?.pitchClasses ?: emptySet()
    val root = chord?.rootIndex ?: -1

    // White key pitch classes: C=0, D=2, E=4, F=5, G=7, A=9, B=11
    val whitePcs = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    // Black keys sit after white index 0(C#), 1(Eb), 3(F#), 4(Ab), 5(Bb)
    val blackSpecs = listOf(0 to 1, 1 to 3, 3 to 6, 4 to 8, 5 to 10)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.65f))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Tastiera",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Canvas(modifier = Modifier.size(width = 140.dp, height = 96.dp)) {
            val w = size.width
            val h = size.height
            val whiteW = w / 7f

            whitePcs.forEachIndexed { idx, pc ->
                val isRoot = pc == root
                val isActive = pc in active
                val fill = when {
                    isRoot -> scheme.primary
                    isActive -> scheme.primaryContainer
                    else -> Color.White.copy(alpha = 0.92f)
                }
                val left = idx * whiteW + 1f
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(left, 2f),
                    size = Size(whiteW - 2f, h - 4f),
                    cornerRadius = CornerRadius(6f, 6f),
                )
                drawRoundRect(
                    color = scheme.outlineVariant.copy(alpha = 0.55f),
                    topLeft = Offset(left, 2f),
                    size = Size(whiteW - 2f, h - 4f),
                    cornerRadius = CornerRadius(6f, 6f),
                    style = Stroke(1.2f),
                )
            }

            val blackW = whiteW * 0.62f
            val blackH = h * 0.60f
            for ((afterWhite, pc) in blackSpecs) {
                val isRoot = pc == root
                val isActive = pc in active
                val fill = when {
                    isRoot -> scheme.tertiary
                    isActive -> scheme.primary
                    else -> Color(0xFF1E1E24)
                }
                val cx = (afterWhite + 1) * whiteW
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(cx - blackW / 2f, 2f),
                    size = Size(blackW, blackH),
                    cornerRadius = CornerRadius(4f, 4f),
                )
            }
        }
    }
}

/**
 * Chromatic tuner arc needle gauge (±50 cents, ±0.1 cent precision).
 */
@Composable
internal fun ChromaticTunerGauge(
    reading: TunerReading,
    referenceHz: Float,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val animatedCents by animateFloatAsState(
        targetValue = if (reading.signalPresent) reading.cents.coerceIn(-50f, 50f) else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "tunerNeedleCents",
    )
    val inTune = reading.signalPresent && abs(reading.cents) <= 2.0f
    val accentColor = when {
        !reading.signalPresent -> scheme.onSurfaceVariant.copy(alpha = 0.45f)
        inTune -> Color(0xFF22C55E)
        abs(reading.cents) <= 10f -> scheme.primary
        else -> scheme.error
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
        ) {
            val center = Offset(size.width / 2f, size.height - 16f)
            val radius = min(size.width * 0.42f, size.height - 28f)

            // Background arc (-60 deg to +60 deg from top)
            drawArc(
                color = scheme.surfaceContainerHighest,
                startAngle = 210f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = 14f, cap = StrokeCap.Round),
            )

            // Center in-tune green target zone (±2 cents ~ ±2.4 deg)
            drawArc(
                color = Color(0xFF22C55E).copy(alpha = 0.45f),
                startAngle = 266f,
                sweepAngle = 8f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = 14f, cap = StrokeCap.Round),
            )

            // Scale ticks (-50 to +50 cents)
            for (c in -50..50 step 10) {
                val deg = -90.0 + (c / 50.0) * 60.0
                val rad = deg * PI / 180.0
                val inner = radius - if (c == 0) 24f else if (c % 50 == 0) 18f else 13f
                val outer = radius - 6f
                drawLine(
                    color = if (c == 0) Color(0xFF22C55E) else scheme.onSurfaceVariant.copy(alpha = 0.55f),
                    start = Offset(center.x + (inner * cos(rad)).toFloat(), center.y + (inner * sin(rad)).toFloat()),
                    end = Offset(center.x + (outer * cos(rad)).toFloat(), center.y + (outer * sin(rad)).toFloat()),
                    strokeWidth = if (c == 0) 3.5f else 2f,
                    cap = StrokeCap.Round,
                )
            }

            // Needle
            val needleDeg = -90.0 + (animatedCents / 50.0) * 60.0
            val needleRad = needleDeg * PI / 180.0
            val tipR = radius - 14f
            drawLine(
                color = accentColor,
                start = center,
                end = Offset(center.x + (tipR * cos(needleRad)).toFloat(), center.y + (tipR * sin(needleRad)).toFloat()),
                strokeWidth = 5f,
                cap = StrokeCap.Round,
            )
            drawCircle(color = accentColor, radius = 9f, center = center)
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (reading.signalPresent) "${reading.noteName}${reading.octave}" else "—",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
            )
            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                Text(
                    text = if (reading.signalPresent) {
                        val sign = if (reading.cents >= 0f) "+" else ""
                        "$sign${String.format(java.util.Locale.US, "%.1f", reading.cents)} ct"
                    } else {
                        "In attesa segnale"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                )
                Text(
                    text = if (reading.signalPresent) {
                        "${String.format(java.util.Locale.US, "%.2f", reading.frequencyHz)} Hz (A4=${referenceHz.toInt()})"
                    } else {
                        "Calibrazione A4 = ${String.format(java.util.Locale.US, "%.1f", referenceHz)} Hz"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * 31-Band 1/3-Octave RTA Spectrum Analyzer with Peak Hold caps.
 */
@Composable
internal fun Rta31BandVisualizer(
    bands: FloatArray,
    peaks: FloatArray,
    peakHoldEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceContainerLowest.copy(alpha = 0.65f))
                .padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
            val count = 31
            val slotW = size.width / count
            val barW = (slotW * 0.68f).coerceAtLeast(3f)
            val h = size.height

            // Subtle dB reference grid
            for (g in 1..3) {
                val y = h * (g / 4f)
                drawLine(
                    color = scheme.outlineVariant.copy(alpha = 0.25f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f,
                )
            }

            val grad = Brush.verticalGradient(
                0f to scheme.error,
                0.28f to scheme.tertiary,
                1f to scheme.primary,
            )

            for (i in 0 until count) {
                val level = bands.getOrElse(i) { 0f }.coerceIn(0.02f, 1f)
                val barH = level * h
                val x = i * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    brush = grad,
                    topLeft = Offset(x, h - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(3f, 3f),
                )
                if (peakHoldEnabled) {
                    val p = peaks.getOrElse(i) { 0f }.coerceIn(0f, 1f)
                    if (p > 0.03f) {
                        val py = (h - p * h).coerceIn(1f, h - 2f)
                        drawRect(
                            color = scheme.onSurface.copy(alpha = 0.85f),
                            topLeft = Offset(x, py),
                            size = Size(barW, 2.5f),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("20Hz", "100Hz", "1kHz", "6.3k", "20kHz").forEach { label ->
                Text(label, fontSize = 10.sp, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Time-domain Waveform Oscilloscope + Stereo XY Phase Goniometer.
 */
@Composable
internal fun OscilloscopeAndGoniometer(
    waveform: FloatArray,
    goniometerPoints: FloatArray,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Oscilloscope
        Column(
            modifier = Modifier
                .weight(1.4f)
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceContainerLowest.copy(alpha = 0.65f))
                .padding(8.dp),
        ) {
            Text(
                "Oscilloscopio",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                val midY = size.height / 2f
                drawLine(
                    color = scheme.outlineVariant.copy(alpha = 0.3f),
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1f,
                )
                if (waveform.size > 1) {
                    val path = Path()
                    val stepX = size.width / (waveform.size - 1)
                    waveform.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val y = midY - v.coerceIn(-1f, 1f) * (size.height * 0.44f)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = scheme.primary,
                        style = Stroke(width = 2.6f, cap = StrokeCap.Round),
                    )
                }
            }
        }

        // Stereo Goniometer
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceContainerLowest.copy(alpha = 0.65f))
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Goniometro",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Canvas(modifier = Modifier.size(92.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = min(cx, cy) - 4f
                drawCircle(
                    color = scheme.outlineVariant.copy(alpha = 0.28f),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(1.2f),
                )
                drawLine(scheme.outlineVariant.copy(alpha = 0.25f), Offset(cx - r, cy), Offset(cx + r, cy), 1f)
                drawLine(scheme.outlineVariant.copy(alpha = 0.25f), Offset(cx, cy - r), Offset(cx, cy + r), 1f)

                val pairs = goniometerPoints.size / 2
                for (i in 0 until pairs) {
                    val x = cx + goniometerPoints[i * 2] * r * 0.9f
                    val y = cy - goniometerPoints[i * 2 + 1] * r * 0.9f
                    drawCircle(
                        color = scheme.tertiary.copy(alpha = 0.65f),
                        radius = 2.2f,
                        center = Offset(x, y),
                    )
                }
            }
        }
    }
}

/**
 * LUFS (Momentary, Short-Term, Integrated) & True Peak (dBTP) meter readout.
 */
@Composable
internal fun LufsTruePeakMeter(
    momentaryLufs: Float,
    shortTermLufs: Float,
    integratedLufs: Float,
    truePeakDb: Float,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val normInt = ((integratedLufs + 60f) / 60f).coerceIn(0f, 1f)
    val normPeak = ((truePeakDb + 60f) / 60f).coerceIn(0f, 1f)
    val peakClip = truePeakDb >= -1.0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceContainerLowest.copy(alpha = 0.65f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MetricPill("Momentary", "${String.format(java.util.Locale.US, "%.1f", momentaryLufs)} LUFS", scheme.primary)
            MetricPill("Short-Term", "${String.format(java.util.Locale.US, "%.1f", shortTermLufs)} LUFS", scheme.secondary)
            MetricPill("Integrati", "${String.format(java.util.Locale.US, "%.1f", integratedLufs)} LUFS", scheme.tertiary)
            MetricPill(
                "True Peak",
                "${String.format(java.util.Locale.US, "%.1f", truePeakDb)} dBTP",
                if (peakClip) scheme.error else scheme.onSurface,
            )
        }

        // Dual bar: Integrated LUFS + True Peak
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(scheme.surfaceContainerHighest),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(normInt)
                        .height(8.dp)
                        .background(
                            Brush.horizontalGradient(listOf(scheme.primary, scheme.tertiary)),
                        ),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(scheme.surfaceContainerHighest),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(normPeak)
                        .height(6.dp)
                        .background(if (peakClip) scheme.error else scheme.secondary),
                )
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = valueColor)
    }
}
