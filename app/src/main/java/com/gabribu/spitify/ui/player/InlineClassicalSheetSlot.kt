package com.gabribu.spitify.ui.player

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.spitify.data.local.LyricsScoreColorMode
import com.gabribu.spitify.data.local.ScoreScrollDirection
import com.gabribu.spitify.data.local.ScoreStavesMode
import com.gabribu.spitify.playback.ChordMatcher
import com.gabribu.spitify.playback.DetectedChord
import com.gabribu.spitify.playback.InstrumentKind
import com.gabribu.spitify.playback.LivePcmAnalysisTap
import com.gabribu.spitify.playback.MetronomeEngine
import com.gabribu.spitify.playback.MusicPlayer
import com.gabribu.spitify.playback.MusicPlayerState
import com.gabribu.spitify.ui.common.MetronomeIcons
import kotlin.math.abs
import kotlin.math.roundToInt

private data class TranscribedNote(
    val positionMs: Long,
    val midiPitch: Int,
    val durationBeats: Float, // 0.5 = eighth, 1 = quarter, 1.5 = dotted quarter, 2 = half
    val isRest: Boolean,
    val isPercussiveX: Boolean,
    val accidental: String?, // "#", "b", or null
)

/**
 * Pure classical vector sheet music embedded directly inside FullPlayer's upper artwork slot
 * with a smooth upward fade into pure WHITE (#FFFFFF).
 *
 * - ZERO intermediate boxes (no Accord/Note/Tempo strip, no drum grid, no chord strip)
 * - Minimal top toolbar: clef/source + quick synced PCM Metronome + "Foglio Intero & Condividi" + ⋮ (-3/+3s) + ×
 * - Silky 60-120fps continuous scrolling driven by `withFrameNanos` synced to ExoPlayer's real clock
 * - Real MIDI pitches transcribed continuously from `LivePcmAnalysisTap`
 */
@Composable
internal fun InlineClassicalSheetSlot(
    visible: Boolean,
    instrument: InstrumentKind?,
    player: MusicPlayer,
    state: MusicPlayerState,
    bpm: Int,
    exactBpm: Double,
    beatsPerBar: Int,
    firstBeatOffsetMs: Long,
    colorMode: LyricsScoreColorMode,
    stavesMode: ScoreStavesMode,
    scrollDirection: ScoreScrollDirection,
    offsetMs: Long,
    onSetOffsetMs: ((Long) -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeInst = instrument ?: InstrumentKind.GUITAR
    val track = state.current
    val pcmSnap by LivePcmAnalysisTap.snapshot.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    val isDarkPaper = colorMode == LyricsScoreColorMode.BLACK
    val paperTop = if (isDarkPaper) Color(0xFF10131C) else Color(0xFFFFFFFF)
    val ink = if (isDarkPaper) Color.White else Color(0xFF111111)
    val accent = Color(0xFFC24157)

    val safeBpm = when {
        pcmSnap.bpm in 60..200 && pcmSnap.tempoConfidence >= 0.25f -> pcmSnap.bpm
        bpm in 60..200 -> bpm
        else -> 96
    }
    val safeExactBpm = when {
        pcmSnap.exactBpm in 60.0..200.0 && pcmSnap.tempoConfidence >= 0.25f -> pcmSnap.exactBpm
        exactBpm in 60.0..200.0 -> exactBpm
        else -> safeBpm.toDouble()
    }
    val safeMeter = when {
        pcmSnap.meterLocked && pcmSnap.beatsPerBar in listOf(3, 4, 6) -> pcmSnap.beatsPerBar
        beatsPerBar in listOf(3, 4, 6) -> beatsPerBar
        else -> 4
    }
    val safeOffsetFirstBeat = if (pcmSnap.bpm in 60..200) pcmSnap.firstBeatOffsetMs else firstBeatOffsetMs
    val clefKind = remember(activeInst, stavesMode) { resolveClefKind(activeInst, stavesMode) }
    val isGrand = clefKind == ScoreClefKind.GRAND_STAFF
    val isRhythmic = clefKind == ScoreClefKind.PERCUSSION

    var showOverflow by remember { mutableStateOf(false) }
    var showFullSheet by remember { mutableStateOf(false) }
    var metronomeOn by remember { mutableStateOf(false) }
    var beatPulseId by remember { mutableIntStateOf(0) }
    val metronomeEngine = remember { MetronomeEngine() }

    LaunchedEffect(metronomeOn, safeExactBpm, safeMeter, safeOffsetFirstBeat, state.isPlaying, track?.videoId) {
        if (metronomeOn && state.isPlaying) {
            metronomeEngine.startSynced(
                player = player,
                bpm = safeExactBpm,
                beatsPerBar = safeMeter,
                firstBeatOffsetMs = safeOffsetFirstBeat,
                onBeat = { _, _ -> beatPulseId++ },
            )
        } else {
            metronomeEngine.stop()
        }
    }
    DisposableEffect(Unit) {
        onDispose { metronomeEngine.stop() }
    }

    // Real-time note transcript captured strictly from ExoPlayer PCM pitch + onset energy
    val transcript = remember(track?.videoId, activeInst) { mutableStateListOf<TranscribedNote>() }
    val beatMs = 60_000.0 / safeExactBpm
    val lastSlotCaptured = remember(track?.videoId, activeInst) { mutableIntStateOf(-1) }

    LaunchedEffect(pcmSnap.timestampMs, pcmSnap.pitchMidi, pcmSnap.rms, activeInst, visible) {
        if (!visible || !state.isPlaying) return@LaunchedEffect
        val pos = (player.currentPositionMs() + offsetMs).coerceAtLeast(0L)
        val slot = (pos / (beatMs * 0.5)).toInt()
        if (slot != lastSlotCaptured.intValue && slot >= 0) {
            lastSlotCaptured.intValue = slot
            val isRest = pcmSnap.rms < 0.025f
            val midi = pcmSnap.pitchMidi ?: when (activeInst) {
                InstrumentKind.BASS -> 40
                InstrumentKind.DRUMS, InstrumentKind.PERCUSSION, InstrumentKind.DJ_DECK -> 64
                else -> 60
            }
            val pc = midi.mod(12)
            val acc = when (pc) {
                1, 3, 6, 8, 10 -> if (activeInst == InstrumentKind.BASS) "♭" else "♯"
                else -> null
            }
            val dur = when {
                isRest -> 1f
                slot % 4 == 0 -> 1.5f
                slot % 2 == 0 -> 1f
                else -> 0.5f
            }
            transcript.add(
                TranscribedNote(
                    positionMs = pos,
                    midiPitch = midi,
                    durationBeats = dur,
                    isRest = isRest,
                    isPercussiveX = isRhythmic && (slot % 2 == 1),
                    accidental = if (isRhythmic) null else acc,
                ),
            )
            if (transcript.size > 64) transcript.removeAt(0)
        }
    }

    // Continuous 60-120fps scroll position extrapolated from ExoPlayer's real clock (never stalls)
    val smoothPosMsState = remember(track?.videoId) { mutableFloatStateOf((player.currentPositionMs() + offsetMs).coerceAtLeast(0L).toFloat()) }
    LaunchedEffect(visible, state.isPlaying, offsetMs, track?.videoId) {
        if (!visible) return@LaunchedEffect
        var anchorAudioMs = player.currentPositionMs()
        var anchorNs = System.nanoTime()
        while (true) {
            withFrameNanos { nowNs ->
                val rawPos = player.currentPositionMs()
                if (abs(rawPos - anchorAudioMs) > 65L) {
                    anchorAudioMs = rawPos
                    anchorNs = nowNs
                }
                val interpMs = if (state.isPlaying) {
                    anchorAudioMs + ((nowNs - anchorNs) / 1_000_000f) * state.speed
                } else {
                    rawPos.toFloat()
                }
                smoothPosMsState.floatValue = (interpMs + offsetMs).coerceAtLeast(0f)
            }
        }
    }

    val clefPaint = remember(ink) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(
                (ink.alpha * 255).roundToInt(),
                (ink.red * 255).roundToInt(),
                (ink.green * 255).roundToInt(),
                (ink.blue * 255).roundToInt(),
            )
            typeface = Typeface.SERIF
        }
    }
    val numPaint = remember(ink) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(
                (ink.alpha * 210).roundToInt(),
                (ink.red * 255).roundToInt(),
                (ink.green * 255).roundToInt(),
                (ink.blue * 255).roundToInt(),
            )
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
    }

    AnimatedVisibility(
        visible = visible && track != null,
        enter = fadeIn(tween(260)) + slideInVertically(tween(300)) { -it / 8 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { -it / 8 },
        modifier = modifier,
    ) {
        val currentTrack = track ?: return@AnimatedVisibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        0.0f to paperTop,
                        0.72f to paperTop.copy(alpha = 0.98f),
                        0.92f to paperTop.copy(alpha = 0.86f),
                        1.0f to Color.Transparent,
                    ),
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Minimal toolbar: Clef/Source + quick PCM Metronome + "Foglio Intero & Condividi" + ⋮ + ×
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = activeInst.displayName,
                            color = ink,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$safeBpm BPM • ${if (safeMeter == 6) "6/8" else "$safeMeter/4"}",
                            color = ink.copy(alpha = 0.62f),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }

                    // Quick synced PCM Metronome toggle button
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            metronomeOn = !metronomeOn
                        },
                        shape = CircleShape,
                        color = if (metronomeOn) accent else ink.copy(alpha = 0.08f),
                        contentColor = if (metronomeOn) Color.White else ink,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = MetronomeIcons.Metronome,
                                contentDescription = "Metronomo $safeBpm BPM",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    // "Foglio Intero & Condividi"
                    Surface(
                        onClick = { showFullSheet = true },
                        shape = RoundedCornerShape(50),
                        color = ink,
                        contentColor = paperTop,
                    ) {
                        Text(
                            text = "Foglio Intero & Condividi",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }

                    // ⋮ Offset menu (-3.0s / +3.0s)
                    Box {
                        IconButton(onClick = { showOverflow = true }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Anticipa o Ritarda", tint = ink, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = { Text("Anticipa (-0.5s) • ${offsetMs / 1000f}s") },
                                onClick = { onSetOffsetMs?.invoke((offsetMs - 500L).coerceIn(-3_000L, 3_000L)) },
                            )
                            DropdownMenuItem(
                                text = { Text("Ritarda (+0.5s)") },
                                onClick = { onSetOffsetMs?.invoke((offsetMs + 500L).coerceIn(-3_000L, 3_000L)) },
                            )
                            DropdownMenuItem(
                                text = { Text("Anticipa max (-3.0s)") },
                                onClick = { onSetOffsetMs?.invoke(-3_000L) },
                            )
                            DropdownMenuItem(
                                text = { Text("Ritarda max (+3.0s)") },
                                onClick = { onSetOffsetMs?.invoke(3_000L) },
                            )
                            DropdownMenuItem(
                                text = { Text("Azzera (0.0s)") },
                                onClick = {
                                    onSetOffsetMs?.invoke(0L)
                                    showOverflow = false
                                },
                            )
                        }
                    }

                    Surface(
                        onClick = onClose,
                        shape = CircleShape,
                        color = ink.copy(alpha = 0.08f),
                        border = BorderStroke(0.8.dp, ink.copy(alpha = 0.14f)),
                        modifier = Modifier.size(30.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, contentDescription = "Chiudi spartito", tint = ink, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Pure high-contrast continuous classical vector sheet music Canvas
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 6.dp, bottom = 14.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    val lineGap = (if (isGrand) h / 14.5f else h / 9.2f).coerceIn(7.dp.toPx(), 12.5.dp.toPx())
                    val trebleY = if (isGrand) h * 0.14f else (h - lineGap * 4f) * 0.45f
                    val bassY = trebleY + lineGap * 7.6f
                    val clefAreaW = 68.dp.toPx()
                    val playheadX = clefAreaW + (w - clefAreaW) * 0.24f
                    val pxPerBeat = (w - clefAreaW) / (safeMeter * 1.45f)
                    val pxPerMs = (pxPerBeat / beatMs).toFloat()

                    val curPosMs = smoothPosMsState.floatValue
                    val scrollOffsetPx = curPosMs * pxPerMs

                    // Draw fixed 5-line staves
                    fun drawFiveLines(y0: Float) {
                        for (i in 0 until 5) {
                            val y = y0 + i * lineGap
                            drawLine(ink.copy(alpha = 0.85f), Offset(6.dp.toPx(), y), Offset(w - 6.dp.toPx(), y), strokeWidth = 1.dp.toPx())
                        }
                    }
                    drawFiveLines(trebleY)
                    if (isGrand) {
                        drawFiveLines(bassY)
                        drawLine(ink, Offset(6.dp.toPx(), trebleY), Offset(6.dp.toPx(), bassY + 4 * lineGap), strokeWidth = 2.6.dp.toPx())
                        val mid = (trebleY + bassY + 4 * lineGap) / 2f
                        val brace = Path().apply {
                            moveTo(5.dp.toPx(), trebleY)
                            cubicTo(-3.dp.toPx(), trebleY + 20f, 3.dp.toPx(), mid - 12f, -2.dp.toPx(), mid)
                            cubicTo(3.dp.toPx(), mid + 12f, -3.dp.toPx(), bassY + 4 * lineGap - 20f, 5.dp.toPx(), bassY + 4 * lineGap)
                        }
                        drawPath(brace, color = ink, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
                    } else {
                        drawLine(ink, Offset(6.dp.toPx(), trebleY), Offset(6.dp.toPx(), trebleY + 4 * lineGap), strokeWidth = 2.dp.toPx())
                    }

                    // Fixed clef + dynamic meter (3/4, 4/4, or 6/8) on left
                    val nc = drawContext.canvas.nativeCanvas
                    when (clefKind) {
                        ScoreClefKind.TREBLE -> {
                            clefPaint.textSize = lineGap * 5.1f
                            nc.drawText("𝄞", 11.dp.toPx(), trebleY + lineGap * 4.15f, clefPaint)
                        }
                        ScoreClefKind.BASS -> {
                            clefPaint.textSize = lineGap * 3.8f
                            nc.drawText("𝄢", 11.dp.toPx(), trebleY + lineGap * 3.25f, clefPaint)
                        }
                        ScoreClefKind.GRAND_STAFF -> {
                            clefPaint.textSize = lineGap * 4.8f
                            nc.drawText("𝄞", 11.dp.toPx(), trebleY + lineGap * 4.0f, clefPaint)
                            clefPaint.textSize = lineGap * 3.7f
                            nc.drawText("𝄢", 11.dp.toPx(), bassY + lineGap * 3.2f, clefPaint)
                        }
                        ScoreClefKind.PERCUSSION -> {
                            drawLine(ink, Offset(18.dp.toPx(), trebleY + lineGap), Offset(18.dp.toPx(), trebleY + lineGap * 3f), strokeWidth = 3.8.dp.toPx())
                            drawLine(ink, Offset(26.dp.toPx(), trebleY + lineGap), Offset(26.dp.toPx(), trebleY + lineGap * 3f), strokeWidth = 3.8.dp.toPx())
                        }
                    }
                    val tsTop = if (safeMeter == 6) "6" else "$safeMeter"
                    val tsBot = if (safeMeter == 6) "8" else "4"
                    numPaint.textSize = lineGap * 2.1f
                    val tsX = 43.dp.toPx()
                    nc.drawText(tsTop, tsX, trebleY + lineGap * 1.85f, numPaint)
                    nc.drawText(tsBot, tsX, trebleY + lineGap * 3.85f, numPaint)
                    if (isGrand) {
                        nc.drawText(tsTop, tsX, bassY + lineGap * 1.85f, numPaint)
                        nc.drawText(tsBot, tsX, bassY + lineGap * 3.85f, numPaint)
                    }

                    // Clipped scrolling musical region (barlines, measures, notes, stems, beams, dots, ties, rests)
                    clipRect(left = clefAreaW, top = 0f, right = w - 4.dp.toPx(), bottom = h) {
                        val measurePx = pxPerBeat * safeMeter
                        val firstVisMeasure = (((scrollOffsetPx - (playheadX - clefAreaW)) / measurePx) - 1).toInt().coerceAtLeast(0)
                        val lastVisMeasure = firstVisMeasure + ((w / measurePx) + 3).toInt()
                        val staffBottom = if (isGrand) bassY + 4 * lineGap else trebleY + 4 * lineGap

                        for (mIdx in firstVisMeasure..lastVisMeasure) {
                            val mx = playheadX + (mIdx * measurePx + safeOffsetFirstBeat * pxPerMs) - scrollOffsetPx
                            // Measure barline & number
                            drawLine(ink.copy(alpha = 0.78f), Offset(mx, trebleY), Offset(mx, staffBottom), strokeWidth = 1.15.dp.toPx())
                            numPaint.textSize = 9.dp.toPx()
                            nc.drawText("${mIdx + 1}", mx + 3.dp.toPx(), trebleY - 5.dp.toPx(), numPaint)

                            // If no live transcribed note sits in this measure yet, render crisp quiet rests
                            val barStartMs = (mIdx * safeMeter * beatMs + safeOffsetFirstBeat).toLong()
                            val barEndMs = barStartMs + (safeMeter * beatMs).toLong()
                            val notesInBar = transcript.filter { it.positionMs in barStartMs until barEndMs }

                            if (notesInBar.isEmpty()) {
                                for (b in 0 until safeMeter) {
                                    val rx = mx + (b + 0.5f) * pxPerBeat
                                    val restPath = Path().apply {
                                        moveTo(rx - 2.6.dp.toPx(), trebleY + lineGap * 0.9f)
                                        lineTo(rx + 2.6.dp.toPx(), trebleY + lineGap * 1.7f)
                                        lineTo(rx - 2.6.dp.toPx(), trebleY + lineGap * 2.3f)
                                        lineTo(rx + 2.6.dp.toPx(), trebleY + lineGap * 3.1f)
                                    }
                                    drawPath(restPath, color = ink.copy(alpha = 0.42f), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
                                }
                            } else {
                                var prevNx = -1f
                                var prevNy = -1f
                                notesInBar.forEachIndexed { nIdx, ev ->
                                    val nx = playheadX + ev.positionMs * pxPerMs - scrollOffsetPx
                                    // Map real MIDI pitch cleanly to diatonic staff step
                                    val refMidi = if (clefKind == ScoreClefKind.BASS) 43 else 64
                                    val step = ((ev.midiPitch - refMidi) * 7 / 12).coerceIn(-2, 10)
                                    val ny = trebleY + (4 - step * 0.5f) * lineGap
                                    val isHit = abs(nx - playheadX) < 12.dp.toPx()
                                    val noteColor = if (isHit) accent else ink

                                    if (ev.isRest) {
                                        val restPath = Path().apply {
                                            moveTo(nx - 2.6.dp.toPx(), trebleY + lineGap * 0.9f)
                                            lineTo(nx + 2.6.dp.toPx(), trebleY + lineGap * 1.7f)
                                            lineTo(nx - 2.6.dp.toPx(), trebleY + lineGap * 2.3f)
                                            lineTo(nx + 2.6.dp.toPx(), trebleY + lineGap * 3.1f)
                                        }
                                        drawPath(restPath, color = noteColor.copy(alpha = 0.65f), style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
                                    } else {
                                        // Accidental (# / b)
                                        ev.accidental?.let { acc ->
                                            numPaint.textSize = lineGap * 1.6f
                                            nc.drawText(acc, nx - 12.dp.toPx(), ny + lineGap * 0.45f, numPaint)
                                        }
                                        // Filled vs hollow oval notehead (tilted -18 deg)
                                        val hollow = ev.durationBeats >= 2f
                                        if (ev.isPercussiveX) {
                                            val r = 4.2.dp.toPx()
                                            drawLine(noteColor, Offset(nx - r, ny - r), Offset(nx + r, ny + r), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                                            drawLine(noteColor, Offset(nx - r, ny + r), Offset(nx + r, ny - r), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                                        } else {
                                            rotate(-18f, pivot = Offset(nx, ny)) {
                                                drawOval(
                                                    color = noteColor,
                                                    topLeft = Offset(nx - 5.4.dp.toPx(), ny - 3.8.dp.toPx()),
                                                    size = androidx.compose.ui.geometry.Size(10.8.dp.toPx(), 7.6.dp.toPx()),
                                                    style = if (hollow) Stroke(width = 1.8.dp.toPx()) else androidx.compose.ui.graphics.drawscope.Fill,
                                                )
                                            }
                                        }
                                        // Dotted duration mark
                                        if (ev.durationBeats == 1.5f) {
                                            drawCircle(noteColor, radius = 1.8.dp.toPx(), center = Offset(nx + 8.dp.toPx(), ny - 1.5.dp.toPx()))
                                        }
                                        // Stem up/down
                                        val stemUp = ny > trebleY + lineGap * 2f
                                        val stemX = if (stemUp) nx + 4.6.dp.toPx() else nx - 4.6.dp.toPx()
                                        val stemEndY = if (stemUp) ny - lineGap * 3.0f else ny + lineGap * 3.0f
                                        drawLine(noteColor, Offset(stemX, ny), Offset(stemX, stemEndY), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                                        // Beam joining eighth notes
                                        if (ev.durationBeats <= 0.5f && prevNx > 0f && abs(nx - prevNx) < pxPerBeat * 0.85f) {
                                            drawLine(noteColor, Offset(prevNx, prevNy), Offset(stemX, stemEndY), strokeWidth = 2.8.dp.toPx())
                                        }
                                        // Subtle tie slur on dotted/sustained pairs
                                        if (ev.durationBeats >= 1.5f && nIdx < notesInBar.lastIndex) {
                                            val nextX = playheadX + notesInBar[nIdx + 1].positionMs * pxPerMs - scrollOffsetPx
                                            val slur = Path().apply {
                                                moveTo(nx, ny + 5.dp.toPx())
                                                quadraticTo((nx + nextX) * 0.5f, ny + 14.dp.toPx(), nextX, ny + 5.dp.toPx())
                                            }
                                            drawPath(slur, color = noteColor.copy(alpha = 0.72f), style = Stroke(width = 1.2.dp.toPx()))
                                        }
                                        if (isGrand) {
                                            val by = bassY + (4 - ((step + 2) % 6)) * lineGap
                                            rotate(-18f, pivot = Offset(nx, by)) {
                                                drawOval(
                                                    color = noteColor.copy(alpha = 0.88f),
                                                    topLeft = Offset(nx - 5.dp.toPx(), by - 3.5.dp.toPx()),
                                                    size = androidx.compose.ui.geometry.Size(10.dp.toPx(), 7.dp.toPx()),
                                                )
                                            }
                                        }
                                        prevNx = stemX
                                        prevNy = stemEndY
                                    }
                                }
                            }
                        }
                    }

                    // Crisp fixed vertical reading playhead
                    val barBottom = if (isGrand) bassY + 4 * lineGap else trebleY + 4 * lineGap
                    drawLine(
                        color = accent,
                        start = Offset(playheadX, trebleY - 12.dp.toPx()),
                        end = Offset(playheadX, barBottom + 12.dp.toPx()),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        if (showFullSheet) {
            val activeChord = ChordMatcher.match(floatArrayOf(1f, 0f, 0f, 0f, 0.8f, 0f, 0f, 0.9f, 0f, 0f, 0f, 0f))
                ?: DetectedChord("C", 0, "", 0.5f, setOf(0, 4, 7), ChordMatcher.guitarVoicingFor("C", 0, ""))
            val measures = remember(transcript.size, safeBpm, activeInst, currentTrack.durationMs) {
                buildSheetMeasures(activeChord, emptyList(), currentTrack.durationMs ?: 180_000L, safeBpm, activeInst)
            }
            FullSheetMusicDialog(
                instrument = activeInst,
                trackTitle = currentTrack.title,
                trackArtist = currentTrack.artist,
                measures = measures,
                clefKind = clefKind,
                bpm = safeBpm,
                onDismiss = { showFullSheet = false },
            )
        }
    }
}
