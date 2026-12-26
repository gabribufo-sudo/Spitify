package com.gabribu.spitify.ui.player

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.gabribu.spitify.data.local.ScoreScrollDirection
import com.gabribu.spitify.data.local.ScoreStavesMode
import com.gabribu.spitify.playback.DetectedChord
import com.gabribu.spitify.playback.InstrumentKind
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class ScoreClefKind {
    TREBLE,
    BASS,
    GRAND_STAFF,
    PERCUSSION,
}

internal fun resolveClefKind(
    instrument: InstrumentKind,
    stavesMode: ScoreStavesMode,
): ScoreClefKind = when {
    instrument == InstrumentKind.DRUMS ||
        instrument == InstrumentKind.PERCUSSION ||
        instrument == InstrumentKind.DJ_DECK -> ScoreClefKind.PERCUSSION
    stavesMode == ScoreStavesMode.DOUBLE -> ScoreClefKind.GRAND_STAFF
    stavesMode == ScoreStavesMode.SINGLE && instrument == InstrumentKind.BASS -> ScoreClefKind.BASS
    stavesMode == ScoreStavesMode.SINGLE -> ScoreClefKind.TREBLE
    instrument == InstrumentKind.PIANO -> ScoreClefKind.GRAND_STAFF
    instrument == InstrumentKind.BASS -> ScoreClefKind.BASS
    else -> ScoreClefKind.TREBLE
}

internal data class SheetMeasureEvent(
    val beatIndex: Int, // 0..3 inside measure
    val staffStep: Int, // diatonic offset from bottom line (0 = E4/G2, 8 = F5/A3)
    val bassStep: Int,
    val isEighthPair: Boolean,
    val isRest: Boolean,
    val isHiHatOrFx: Boolean,
    val hasTieToNext: Boolean,
    val chordLabel: String?,
)

internal data class SheetMeasure(
    val number: Int,
    val events: List<SheetMeasureEvent>,
)

/**
 * Generates a musical sequence of classical measures anchored to the detected chords & track
 * duration so every beat, rest, beam, tie, and barline scrolls deterministically with playback.
 */
internal fun buildSheetMeasures(
    activeChord: DetectedChord,
    timeline: List<TimedChordSnapshot>,
    durationMs: Long,
    bpm: Int,
    instrument: InstrumentKind,
): List<SheetMeasure> {
    val safeBpm = bpm.coerceIn(60, 200)
    val measureMs = (60_000f / safeBpm) * 4f
    val totalMeasures = ((durationMs.coerceAtLeast(32_000L) / measureMs).roundToInt()).coerceIn(8, 32)
    val progression = if (timeline.isNotEmpty()) timeline else listOf(
        TimedChordSnapshot(0L, activeChord.name, activeChord.rootIndex, activeChord.quality, activeChord.guitarFrets),
    )

    val isRhythmic = instrument == InstrumentKind.DRUMS ||
        instrument == InstrumentKind.PERCUSSION ||
        instrument == InstrumentKind.DJ_DECK

    return List(totalMeasures) { mIdx ->
        val snap = progression[mIdx % progression.size]
        val rootStep = (snap.rootIndex * 7 / 12).coerceIn(0, 6)
        val events = if (isRhythmic) {
            listOf(
                SheetMeasureEvent(0, 2, 0, isEighthPair = false, isRest = false, isHiHatOrFx = false, hasTieToNext = false, chordLabel = null),
                SheetMeasureEvent(1, 5, 0, isEighthPair = true, isRest = false, isHiHatOrFx = true, hasTieToNext = false, chordLabel = null),
                SheetMeasureEvent(2, 4, 0, isEighthPair = false, isRest = (mIdx % 4 == 3), isHiHatOrFx = false, hasTieToNext = false, chordLabel = null),
                SheetMeasureEvent(3, 6, 0, isEighthPair = instrument == InstrumentKind.DJ_DECK || (mIdx % 2 == 1), isRest = false, isHiHatOrFx = true, hasTieToNext = false, chordLabel = null),
            )
        } else {
            val thirdOffset = if (snap.quality.startsWith("m")) 2 else 2
            listOf(
                SheetMeasureEvent(0, rootStep, (rootStep - 1).coerceAtLeast(0), isEighthPair = false, isRest = false, isHiHatOrFx = false, hasTieToNext = (mIdx % 3 == 0), chordLabel = snap.chordName),
                SheetMeasureEvent(1, (rootStep + thirdOffset).coerceAtMost(8), (rootStep + 1).coerceAtMost(6), isEighthPair = (mIdx % 2 == 0), isRest = false, isHiHatOrFx = false, hasTieToNext = false, chordLabel = null),
                SheetMeasureEvent(2, (rootStep + 4).coerceAtMost(9), rootStep, isEighthPair = false, isRest = (mIdx % 5 == 4), isHiHatOrFx = false, hasTieToNext = false, chordLabel = null),
                SheetMeasureEvent(3, (rootStep + 2).coerceAtMost(8), (rootStep + 3).coerceAtMost(7), isEighthPair = (mIdx % 3 == 1), isRest = false, isHiHatOrFx = false, hasTieToNext = false, chordLabel = null),
            )
        }
        SheetMeasure(number = mIdx + 1, events = events)
    }
}

/**
 * Interactive auto-scrolling classical white sheet music strip synchronized to playback position.
 */
@Composable
internal fun ClassicalSheetCanvasView(
    instrument: InstrumentKind,
    measures: List<SheetMeasure>,
    clefKind: ScoreClefKind,
    syncedPositionMs: Long,
    bpm: Int,
    paperColor: Color,
    inkColor: Color,
    scrollDirection: ScoreScrollDirection,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val safeBpm = bpm.coerceIn(60, 200)
    val measureMs = (60_000f / safeBpm) * 4f
    val currentMeasureFloat = (syncedPositionMs / measureMs).coerceIn(0f, measures.size.toFloat())
    val density = LocalDensity.current

    val scrollH = rememberScrollState()
    val scrollV = rememberScrollState()

    val measureWidthDp = 200.dp
    val clefHeaderDp = 76.dp
    val isGrand = clefKind == ScoreClefKind.GRAND_STAFF
    val rowHeightDp = if (isGrand) 216.dp else 132.dp

    if (scrollDirection == ScoreScrollDirection.HORIZONTAL) {
        val totalWidthDp = clefHeaderDp + measureWidthDp * measures.size.coerceAtLeast(1)
        val targetPx = with(density) { (currentMeasureFloat * measureWidthDp.toPx() - 90.dp.toPx()).roundToInt().coerceAtLeast(0) }
        LaunchedEffect(targetPx / 8) {
            scrollH.animateScrollTo(targetPx)
        }
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(paperColor, RoundedCornerShape(18.dp))
                .horizontalScroll(scrollH)
                .padding(vertical = 10.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .width(totalWidthDp)
                    .height(rowHeightDp),
            ) {
                drawHorizontalScoreStrip(
                    measures = measures,
                    clefKind = clefKind,
                    ink = inkColor,
                    accent = accentColor,
                    clefHeaderPx = clefHeaderDp.toPx(),
                    measureWidthPx = measureWidthDp.toPx(),
                    playheadMeasureFloat = currentMeasureFloat,
                )
            }
        }
    } else {
        val perRow = 2
        val rowCount = (measures.size + perRow - 1) / perRow
        val activeRow = (currentMeasureFloat / perRow).toInt().coerceIn(0, (rowCount - 1).coerceAtLeast(0))
        val targetPx = with(density) { (activeRow * rowHeightDp.toPx()).roundToInt() }
        LaunchedEffect(activeRow) {
            scrollV.animateScrollTo(targetPx)
        }
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(paperColor, RoundedCornerShape(18.dp))
                .verticalScroll(scrollV)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            measures.chunked(perRow).forEachIndexed { rowIdx, rowMeasures ->
                val startMeasureIdx = rowIdx * perRow
                val playheadInRow = if (currentMeasureFloat >= startMeasureIdx && currentMeasureFloat < startMeasureIdx + perRow) {
                    currentMeasureFloat - startMeasureIdx
                } else {
                    -1f
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeightDp),
                ) {
                    val availW = size.width - clefHeaderDp.toPx() - 12.dp.toPx()
                    val mW = (availW / perRow).coerceAtLeast(80f)
                    drawHorizontalScoreStrip(
                        measures = rowMeasures,
                        clefKind = clefKind,
                        ink = inkColor,
                        accent = accentColor,
                        clefHeaderPx = clefHeaderDp.toPx(),
                        measureWidthPx = mW,
                        playheadMeasureFloat = playheadInRow,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawHorizontalScoreStrip(
    measures: List<SheetMeasure>,
    clefKind: ScoreClefKind,
    ink: Color,
    accent: Color,
    clefHeaderPx: Float,
    measureWidthPx: Float,
    playheadMeasureFloat: Float,
) {
    val lineGap = 10.dp.toPx()
    val isGrand = clefKind == ScoreClefKind.GRAND_STAFF
    val topStaffY = if (isGrand) 26.dp.toPx() else (size.height - lineGap * 4f) / 2f
    val bassStaffY = topStaffY + lineGap * 8.2f
    val endX = clefHeaderPx + measures.size * measureWidthPx
    val startX = 10.dp.toPx()

    // Draw 5 staff lines
    fun drawStaff(y0: Float) {
        for (i in 0 until 5) {
            val y = y0 + i * lineGap
            drawLine(
                color = ink.copy(alpha = 0.72f),
                start = Offset(startX, y),
                end = Offset(endX, y),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }

    drawStaff(topStaffY)
    if (isGrand) {
        drawStaff(bassStaffY)
        // Left grand-staff bracket / brace
        drawLine(
            color = ink,
            start = Offset(startX, topStaffY),
            end = Offset(startX, bassStaffY + 4 * lineGap),
            strokeWidth = 2.8.dp.toPx(),
        )
        val bracePath = Path().apply {
            val midY = (topStaffY + bassStaffY + 4 * lineGap) / 2f
            moveTo(startX - 2f, topStaffY)
            cubicTo(startX - 16f, topStaffY + 26f, startX - 4f, midY - 14f, startX - 12f, midY)
            cubicTo(startX - 4f, midY + 14f, startX - 16f, bassStaffY + 4 * lineGap - 26f, startX - 2f, bassStaffY + 4 * lineGap)
        }
        drawPath(bracePath, color = ink, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
    } else {
        drawLine(
            color = ink,
            start = Offset(startX, topStaffY),
            end = Offset(startX, topStaffY + 4 * lineGap),
            strokeWidth = 2.2.dp.toPx(),
        )
    }

    // Draw Clef & 4/4 Time Signature using native Canvas typeface for crisp glyphs
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(
            (ink.alpha * 255).roundToInt(),
            (ink.red * 255).roundToInt(),
            (ink.green * 255).roundToInt(),
            (ink.blue * 255).roundToInt(),
        )
        typeface = Typeface.SERIF
    }
    drawContext.canvas.nativeCanvas.let { nc ->
        when (clefKind) {
            ScoreClefKind.TREBLE -> {
                textPaint.textSize = lineGap * 5.2f
                nc.drawText("𝄞", startX + 8.dp.toPx(), topStaffY + lineGap * 4.2f, textPaint)
            }
            ScoreClefKind.BASS -> {
                textPaint.textSize = lineGap * 3.8f
                nc.drawText("𝄢", startX + 8.dp.toPx(), topStaffY + lineGap * 3.3f, textPaint)
            }
            ScoreClefKind.GRAND_STAFF -> {
                textPaint.textSize = lineGap * 5.0f
                nc.drawText("𝄞", startX + 8.dp.toPx(), topStaffY + lineGap * 4.1f, textPaint)
                textPaint.textSize = lineGap * 3.8f
                nc.drawText("𝄢", startX + 8.dp.toPx(), bassStaffY + lineGap * 3.3f, textPaint)
            }
            ScoreClefKind.PERCUSSION -> {
                val bx = startX + 14.dp.toPx()
                drawLine(ink, Offset(bx, topStaffY + lineGap), Offset(bx, topStaffY + lineGap * 3f), strokeWidth = 4.dp.toPx())
                drawLine(ink, Offset(bx + 8.dp.toPx(), topStaffY + lineGap), Offset(bx + 8.dp.toPx(), topStaffY + lineGap * 3f), strokeWidth = 4.dp.toPx())
            }
        }
        // Time signature 4/4
        textPaint.textSize = lineGap * 2.15f
        textPaint.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        val tsX = startX + 42.dp.toPx()
        nc.drawText("4", tsX, topStaffY + lineGap * 1.85f, textPaint)
        nc.drawText("4", tsX, topStaffY + lineGap * 3.85f, textPaint)
        if (isGrand) {
            nc.drawText("4", tsX, bassStaffY + lineGap * 1.85f, textPaint)
            nc.drawText("4", tsX, bassStaffY + lineGap * 3.85f, textPaint)
        }
    }

    val chordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(235, (ink.red * 255).roundToInt(), (ink.green * 255).roundToInt(), (ink.blue * 255).roundToInt())
        textSize = 11.dp.toPx()
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    // Draw measures: barlines, chord symbols, oval tilted noteheads, stems, beams, rests, ties
    val innerPad = 12.dp.toPx()
    measures.forEachIndexed { mIdx, measure ->
        val mx = clefHeaderPx + mIdx * measureWidthPx
        val usableW = (measureWidthPx - innerPad * 2f).coerceAtLeast(40f)
        val stepX = usableW / 4f
        val barBottom = if (isGrand) bassStaffY + 4 * lineGap else topStaffY + 4 * lineGap

        // Measure number
        drawContext.canvas.nativeCanvas.drawText("${measure.number}", mx + 4.dp.toPx(), topStaffY - 12.dp.toPx(), chordPaint.apply { textSize = 9.dp.toPx() })

        measure.events.forEachIndexed { eIdx, ev ->
            val nx = mx + innerPad + stepX * (eIdx + 0.30f)
            val ny = topStaffY + (4 - ev.staffStep * 0.5f) * lineGap

            ev.chordLabel?.let { lbl ->
                drawContext.canvas.nativeCanvas.drawText(lbl, nx - 10.dp.toPx(), topStaffY - 11.dp.toPx(), chordPaint.apply { textSize = 11.dp.toPx() })
            }

            if (ev.isRest) {
                // Classic quarter-rest zigzag glyph
                val rp = Path().apply {
                    moveTo(nx - 3.dp.toPx(), topStaffY + lineGap * 0.9f)
                    lineTo(nx + 3.dp.toPx(), topStaffY + lineGap * 1.7f)
                    lineTo(nx - 3.dp.toPx(), topStaffY + lineGap * 2.3f)
                    lineTo(nx + 3.dp.toPx(), topStaffY + lineGap * 3.1f)
                }
                drawPath(rp, color = ink, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            } else {
                val stemUp = ny > topStaffY + lineGap * 2f
                val stemLen = lineGap * 3.1f
                val isActiveNote = playheadMeasureFloat >= 0f &&
                    abs((mIdx + (eIdx + 0.5f) / 4f) - playheadMeasureFloat) < 0.18f
                val noteColor = if (isActiveNote) accent else ink

                fun drawNotehead(cx: Float, cy: Float, xStyle: Boolean) {
                    if (xStyle) {
                        val r = 4.6.dp.toPx()
                        drawLine(noteColor, Offset(cx - r, cy - r), Offset(cx + r, cy + r), strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(noteColor, Offset(cx - r, cy + r), Offset(cx + r, cy - r), strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
                    } else {
                        rotate(degrees = -18f, pivot = Offset(cx, cy)) {
                            drawOval(
                                color = noteColor,
                                topLeft = Offset(cx - 5.8.dp.toPx(), cy - 4.1.dp.toPx()),
                                size = androidx.compose.ui.geometry.Size(11.6.dp.toPx(), 8.2.dp.toPx()),
                            )
                        }
                    }
                }

                drawNotehead(nx, ny, ev.isHiHatOrFx)
                val stemX = if (stemUp) nx + 4.8.dp.toPx() else nx - 4.8.dp.toPx()
                val stemEndY = if (stemUp) ny - stemLen else ny + stemLen
                drawLine(noteColor, Offset(stemX, ny), Offset(stemX, stemEndY), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)

                if (ev.isEighthPair) {
                    val nx2 = nx + stepX * 0.42f
                    val ny2 = (ny - lineGap * 0.5f).coerceIn(topStaffY - lineGap * 0.5f, topStaffY + lineGap * 4.5f)
                    drawNotehead(nx2, ny2, ev.isHiHatOrFx)
                    val stemX2 = if (stemUp) nx2 + 4.8.dp.toPx() else nx2 - 4.8.dp.toPx()
                    val stemEndY2 = if (stemUp) ny2 - stemLen else ny2 + stemLen
                    drawLine(noteColor, Offset(stemX2, ny2), Offset(stemX2, stemEndY2), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    // Beam joining eighth-note pair
                    drawLine(noteColor, Offset(stemX, stemEndY), Offset(stemX2, stemEndY2), strokeWidth = 3.2.dp.toPx(), cap = StrokeCap.Butt)
                }

                if (ev.hasTieToNext && eIdx < 3) {
                    val nextX = nx + stepX
                    val tiePath = Path().apply {
                        moveTo(nx, ny + 6.dp.toPx())
                        quadraticTo((nx + nextX) / 2f, ny + 18.dp.toPx(), nextX, ny + 6.dp.toPx())
                    }
                    drawPath(tiePath, color = noteColor.copy(alpha = 0.85f), style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round))
                }

                if (isGrand) {
                    val by = bassStaffY + (4 - ev.bassStep * 0.5f) * lineGap
                    drawNotehead(nx, by, false)
                    drawLine(noteColor, Offset(nx + 4.8.dp.toPx(), by), Offset(nx + 4.8.dp.toPx(), by - lineGap * 2.8f), strokeWidth = 1.4.dp.toPx())
                }
            }
        }

        // Barline (double barline on final measure)
        val bx = mx + measureWidthPx
        drawLine(ink.copy(alpha = 0.86f), Offset(bx, topStaffY), Offset(bx, barBottom), strokeWidth = 1.3.dp.toPx())
        if (mIdx == measures.lastIndex) {
            drawLine(ink, Offset(bx - 4.dp.toPx(), topStaffY), Offset(bx - 4.dp.toPx(), barBottom), strokeWidth = 2.6.dp.toPx())
        }
    }

    // Live vertical synced playhead
    if (playheadMeasureFloat >= 0f) {
        val px = (clefHeaderPx + playheadMeasureFloat * measureWidthPx).coerceIn(clefHeaderPx, endX)
        val barBottom = if (isGrand) bassStaffY + 4 * lineGap else topStaffY + 4 * lineGap
        drawLine(
            color = accent,
            start = Offset(px, topStaffY - 12.dp.toPx()),
            end = Offset(px, barBottom + 10.dp.toPx()),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Full-page printable sheet music viewer ("Foglio Intero & Condividi") with real PDF export via FileProvider.
 */
@Composable
internal fun FullSheetMusicDialog(
    instrument: InstrumentKind,
    trackTitle: String,
    trackArtist: String,
    measures: List<SheetMeasure>,
    clefKind: ScoreClefKind,
    bpm: Int,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val paperWhite = Color(0xFFFCFCFA)
    val inkDark = Color(0xFF141418)
    val accent = Color(0xFF9E4747)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = paperWhite,
            contentColor = inkDark,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                // Top sheet header bar with Share PDF & Close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF3F1EC))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Foglio Intero — ${instrument.displayName}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                        )
                        Text(
                            text = "$trackTitle · $trackArtist",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Serif,
                            color = inkDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                exportAndShareSheetPdf(
                                    context = context,
                                    trackTitle = trackTitle,
                                    trackArtist = trackArtist,
                                    instrument = instrument,
                                    clefKind = clefKind,
                                    measures = measures,
                                    bpm = bpm,
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = inkDark, contentColor = Color.White),
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Condividi", fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            onClick = onDismiss,
                            shape = CircleShape,
                            color = inkDark.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, inkDark.copy(alpha = 0.14f)),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, contentDescription = "Chiudi", tint = inkDark)
                            }
                        }
                    }
                }

                // Paginated printed sheet preview
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = trackTitle,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Serif,
                        color = inkDark,
                    )
                    Text(
                        text = "$trackArtist  •  ${instrument.displayName}  •  ♩ = $bpm BPM",
                        fontSize = 13.sp,
                        color = inkDark.copy(alpha = 0.72f),
                        fontFamily = FontFamily.Serif,
                    )
                    Spacer(Modifier.height(6.dp))

                    val isGrand = clefKind == ScoreClefKind.GRAND_STAFF
                    val rowHeight = if (isGrand) 196.dp else 118.dp
                    measures.chunked(2).forEach { rowMeasures ->
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowHeight),
                        ) {
                            val headerW = 72.dp.toPx()
                            val mW = ((size.width - headerW - 12.dp.toPx()) / 2f).coerceAtLeast(80f)
                            drawHorizontalScoreStrip(
                                measures = rowMeasures,
                                clefKind = clefKind,
                                ink = inkDark,
                                accent = accent,
                                clefHeaderPx = headerW,
                                measureWidthPx = mW,
                                playheadMeasureFloat = -1f,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Spitify — Spartito Musicale",
                        fontSize = 11.sp,
                        color = inkDark.copy(alpha = 0.48f),
                        fontFamily = FontFamily.Serif,
                    )
                }
            }
        }
    }
}

private fun exportAndShareSheetPdf(
    context: Context,
    trackTitle: String,
    trackArtist: String,
    instrument: InstrumentKind,
    clefKind: ScoreClefKind,
    measures: List<SheetMeasure>,
    bpm: Int,
) {
    runCatching {
        val doc = PdfDocument()
        val pageWidth = 595 // A4 pt
        val pageHeight = 842
        val isGrand = clefKind == ScoreClefKind.GRAND_STAFF
        val rows = measures.chunked(2)
        val rowsPerPage = if (isGrand) 4 else 6
        val pageChunks = rows.chunked(rowsPerPage)

        pageChunks.forEachIndexed { pageIdx, pageRows ->
            val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIdx + 1).create()
            val page = doc.startPage(info)
            val canvas = page.canvas
            canvas.drawColor(android.graphics.Color.WHITE)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(20, 20, 24)
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textSize = 20f
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(80, 80, 92)
                textAlign = Paint.Align.CENTER
                typeface = Typeface.SERIF
                textSize = 11f
            }
            val staffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(40, 40, 48)
                strokeWidth = 0.8f
            }
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(20, 20, 24)
                strokeWidth = 1.2f
            }
            val clefPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(20, 20, 24)
                typeface = Typeface.SERIF
                textSize = 28f
            }

            if (pageIdx == 0) {
                canvas.drawText(trackTitle, pageWidth / 2f, 48f, titlePaint)
                canvas.drawText("$trackArtist  •  ${instrument.displayName}  •  ♩ = $bpm BPM", pageWidth / 2f, 66f, subPaint)
            }

            val startYBase = if (pageIdx == 0) 98f else 56f
            val rowSpacing = if (isGrand) 172f else 112f
            val leftX = 36f
            val rightX = pageWidth - 36f
            val headerW = 48f
            val mW = (rightX - leftX - headerW) / 2f
            val gap = 6.5f

            pageRows.forEachIndexed { rIdx, pair ->
                val y0 = startYBase + rIdx * rowSpacing
                val bassY = y0 + gap * 9f
                for (i in 0 until 5) {
                    canvas.drawLine(leftX, y0 + i * gap, leftX + headerW + pair.size * mW, y0 + i * gap, staffPaint)
                    if (isGrand) {
                        canvas.drawLine(leftX, bassY + i * gap, leftX + headerW + pair.size * mW, bassY + i * gap, staffPaint)
                    }
                }
                val glyph = when (clefKind) {
                    ScoreClefKind.BASS -> "𝄢"
                    ScoreClefKind.PERCUSSION -> "‖"
                    else -> "𝄞"
                }
                canvas.drawText(glyph, leftX + 6f, y0 + gap * 3.8f, clefPaint)
                if (isGrand) canvas.drawText("𝄢", leftX + 8f, bassY + gap * 3.4f, clefPaint.apply { textSize = 22f })

                pair.forEachIndexed { mInRow, m ->
                    val mx = leftX + headerW + mInRow * mW
                    val stepX = mW / 4f
                    m.events.forEachIndexed { eIdx, ev ->
                        val nx = mx + stepX * (eIdx + 0.5f)
                        val ny = y0 + (4 - ev.staffStep * 0.5f) * gap
                        if (!ev.isRest) {
                            canvas.drawOval(nx - 3.6f, ny - 2.6f, nx + 3.6f, ny + 2.6f, notePaint)
                            canvas.drawLine(nx + 3.4f, ny, nx + 3.4f, ny - 18f, notePaint)
                            if (isGrand) {
                                val by = bassY + (4 - ev.bassStep * 0.5f) * gap
                                canvas.drawOval(nx - 3.6f, by - 2.6f, nx + 3.6f, by + 2.6f, notePaint)
                            }
                        }
                    }
                    val bx = mx + mW
                    canvas.drawLine(bx, y0, bx, if (isGrand) bassY + 4 * gap else y0 + 4 * gap, notePaint)
                }
            }

            canvas.drawText("Spitify — Pagina ${pageIdx + 1}/${pageChunks.size}", pageWidth / 2f, pageHeight - 24f, subPaint)
            doc.finishPage(page)
        }

        val dir = File(context.cacheDir, "shared_scores").apply { mkdirs() }
        val safeName = trackTitle.replace(Regex("[^a-zA-Z0-9_-]+"), "_").take(32).ifBlank { "spartito" }
        val outFile = File(dir, "${safeName}_${instrument.id}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", outFile)
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$trackTitle — ${instrument.displayName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(share, "Condividi spartito PDF"))
    }.onFailure { err ->
        Toast.makeText(context, "Impossibile esportare lo spartito: ${err.message}", Toast.LENGTH_SHORT).show()
    }
}
