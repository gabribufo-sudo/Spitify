package com.gabribu.spitify.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.spitify.R
import com.gabribu.spitify.data.local.LyricsScoreColorMode
import com.gabribu.spitify.data.local.ScoreScrollDirection
import com.gabribu.spitify.data.local.ScoreStavesMode
import com.gabribu.spitify.playback.ChordMatcher
import com.gabribu.spitify.playback.DetectedChord
import com.gabribu.spitify.playback.InstrumentKind
import com.gabribu.spitify.playback.MetronomeEngine
import com.gabribu.spitify.playback.MusicPlayer
import com.gabribu.spitify.playback.MusicPlayerState
import com.gabribu.spitify.playback.PlaybackProgressState
import com.gabribu.spitify.playback.ProStudioAudioTelemetry
import com.gabribu.spitify.playback.ProStudioSessionAnalyzer
import com.gabribu.spitify.ui.common.MetronomeIcons
import com.gabribu.spitify.ui.theme.LocalIsDarkTheme
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.LiquidGlassSurface
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassChrome
import com.gabribu.spitify.ui.theme.liquidGlassContainerColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val ITALIAN_NOTES = arrayOf("Do", "Do#", "Re", "Mib", "Mi", "Fa", "Fa#", "Sol", "Lab", "La", "Sib", "Si")
private val ENGLISH_NOTES = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")

internal data class TimedChordSnapshot(
    val positionMs: Long,
    val chordName: String,
    val rootIndex: Int,
    val quality: String,
    val guitarFrets: IntArray,
)

/**
 * Full-screen synchronized musical notes, chord/fretboard/piano/drum notation viewer
 * floating directly over FullPlayer's live artwork backdrop with top mini transport controls.
 */
@Composable
internal fun InstrumentScoreOverlay(
    instrument: InstrumentKind,
    player: MusicPlayer,
    state: MusicPlayerState,
    analyzer: ProStudioSessionAnalyzer,
    detectedBpm: Int,
    onClose: () -> Unit,
    colorMode: LyricsScoreColorMode = LyricsScoreColorMode.ADAPTIVE,
    stavesMode: ScoreStavesMode = ScoreStavesMode.AUTO,
    scrollDirection: ScoreScrollDirection = ScoreScrollDirection.VERTICAL,
    offsetMs: Long = 0L,
    onSetOffsetMs: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val track = state.current ?: return
    val telemetry by analyzer.telemetry.collectAsStateWithLifecycle()
    val progress by player.progressState.collectAsStateWithLifecycle()
    val playerForeground = LocalPlayerForeground.current
    val isDark = LocalIsDarkTheme.current
    val haptics = LocalHapticFeedback.current
    val glassEnabled = LocalLiquidGlass.current

    val metronomeEngine = remember { MetronomeEngine() }
    var metronomeOn by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val safeBpm = detectedBpm.coerceIn(60, 200)

    LaunchedEffect(metronomeOn, safeBpm, state.isPlaying, track.videoId) {
        if (metronomeOn && state.isPlaying) {
            metronomeEngine.startSynced(player = player, bpm = safeBpm.toDouble())
        } else {
            metronomeEngine.stop()
        }
    }
    DisposableEffect(Unit) {
        onDispose { metronomeEngine.stop() }
    }

    val effectiveInk = when (colorMode) {
        LyricsScoreColorMode.WHITE -> Color.White
        LyricsScoreColorMode.BLACK -> Color(0xFF121216)
        LyricsScoreColorMode.ADAPTIVE -> if (isDark) Color.White else playerForeground
    }
    val surfaceTint = when (colorMode) {
        LyricsScoreColorMode.BLACK -> Color.White.copy(alpha = if (glassEnabled) 0.56f else 0.72f)
        LyricsScoreColorMode.WHITE -> Color.White.copy(alpha = if (glassEnabled) 0.14f else 0.22f)
        LyricsScoreColorMode.ADAPTIVE -> if (isDark) {
            Color.White.copy(alpha = if (glassEnabled) 0.14f else 0.20f)
        } else {
            Color.White.copy(alpha = if (glassEnabled) 0.44f else 0.62f)
        }
    }

    val showDoubleStaff = when (stavesMode) {
        ScoreStavesMode.DOUBLE -> true
        ScoreStavesMode.SINGLE -> false
        ScoreStavesMode.AUTO -> instrument == InstrumentKind.PIANO
    }

    val timeline = remember(track.videoId, track.title, track.artist) {
        mutableStateListOf<TimedChordSnapshot>()
    }

    val activeChord: DetectedChord = telemetry.detectedChord ?: remember(track.title) {
        ChordMatcher.match(floatArrayOf(1f, 0f, 0f, 0f, 0.8f, 0f, 0f, 0.9f, 0f, 0f, 0f, 0f))
            ?: DetectedChord("C", 0, "", 0.5f, setOf(0, 4, 7), ChordMatcher.guitarVoicingFor("C", 0, ""))
    }

    val syncedPositionMs = (progress.positionMs + offsetMs).coerceAtLeast(0L)

    LaunchedEffect(activeChord.name, syncedPositionMs / 1200L) {
        val last = timeline.lastOrNull()
        if (last == null || last.chordName != activeChord.name) {
            timeline.add(
                TimedChordSnapshot(
                    positionMs = syncedPositionMs,
                    chordName = activeChord.name,
                    rootIndex = activeChord.rootIndex,
                    quality = activeChord.quality,
                    guitarFrets = activeChord.guitarFrets,
                ),
            )
            if (timeline.size > 16) timeline.removeAt(0)
        }
    }

    val beatPeriodMs = 60_000f / safeBpm
    val beatFloat = (syncedPositionMs / beatPeriodMs)
    val beatIndex = beatFloat.toInt() % 4
    val beatPhase = beatFloat - beatFloat.toInt()

    // Opaque blurred artwork backdrop prevents FullPlayer controls bleeding through the score
    // while keeping the cover artwork bright and clearly visible behind Liquid Glass.
    val backdropScrim = when (colorMode) {
        LyricsScoreColorMode.BLACK -> Color.White.copy(alpha = 0.28f)
        LyricsScoreColorMode.WHITE -> Color(0xFF0A0A12).copy(alpha = 0.34f)
        LyricsScoreColorMode.ADAPTIVE -> if (isDark) {
            Color(0xFF0A0A12).copy(alpha = 0.32f)
        } else {
            Color.White.copy(alpha = 0.22f)
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        if (!track.artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = track.artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropScrim),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        // Top mini bar matching Vocal Lyrics position + compact Liquid Glass Metronome + ⋮ offset menu
        InstrumentScoreTopBar(
            instrument = instrument,
            trackTitle = track.title,
            trackArtist = track.artist,
            track = track,
            isPlaying = state.isPlaying,
            playerForeground = effectiveInk,
            metronomeOn = metronomeOn,
            bpm = safeBpm,
            onToggleMetronome = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                metronomeOn = !metronomeOn
            },
            offsetMs = offsetMs,
            showOverflowMenu = showOverflowMenu,
            onShowOverflowChange = { showOverflowMenu = it },
            onAdjustOffsetMs = { delta ->
                val clamped = (offsetMs + delta).coerceIn(-3_000L, 3_000L)
                onSetOffsetMs?.invoke(clamped)
            },
            onResetOffset = { onSetOffsetMs?.invoke(0L) },
            onPrev = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                player.previous()
            },
            onTogglePlay = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                player.togglePlayPause()
            },
            onNext = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                player.next()
            },
            onClose = onClose,
        )

        // Status chips: Active Chord, Notes, Tempo & Beat pulse
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScoreGlassChip(
                label = "Accordo",
                value = activeChord.name,
                highlighted = true,
                modifier = Modifier.weight(1f),
            )
            ScoreGlassChip(
                label = "Note",
                value = chordNotesString(activeChord.rootIndex, activeChord.quality),
                highlighted = false,
                modifier = Modifier.weight(1.4f),
            )
            ScoreGlassChip(
                label = if (offsetMs != 0L) "Sync (${if (offsetMs > 0) "+" else ""}${offsetMs / 1000f}s)" else "Tempo",
                value = "$safeBpm BPM • ${beatIndex + 1}/4",
                highlighted = beatPhase < 0.25f && state.isPlaying,
                modifier = Modifier.weight(1.1f),
            )
        }

        // Translucent Liquid Glass musical notation canvas over bright artwork backdrop
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = surfaceTint,
            contentColor = effectiveInk,
            border = BorderStroke(
                1.dp,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.14f)),
                ),
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .liquidGlassChrome(RoundedCornerShape(28.dp), glassEnabled, LiquidGlassPreset.Card),
        ) {
            val contentModifier = if (scrollDirection == ScoreScrollDirection.HORIZONTAL) {
                Modifier
                    .fillMaxSize()
                    .horizontalScroll(rememberScrollState())
                    .padding(18.dp)
            } else {
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            }
            Column(
                modifier = contentModifier,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Live musical staff (grand staff / doppio pentagramma for Piano or DOUBLE mode)
                MusicalStaffCanvas(
                    chord = activeChord,
                    timeline = timeline,
                    beatFloat = beatFloat,
                    doubleStaff = showDoubleStaff,
                    ink = effectiveInk,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .let { m -> if (scrollDirection == ScoreScrollDirection.HORIZONTAL) m.width(680.dp) else m.fillMaxWidth() }
                        .height(if (showDoubleStaff) 196.dp else 112.dp),
                )

                when (instrument) {
                    InstrumentKind.VOCALS -> VocalsScoreView(activeChord, telemetry, beatIndex, state.isPlaying)
                    InstrumentKind.GUITAR -> GuitarTabScoreView(activeChord, telemetry, timeline, beatIndex, beatPhase)
                    InstrumentKind.PIANO -> PianoKeysScoreView(activeChord, timeline, beatIndex)
                    InstrumentKind.BASS -> BassTabScoreView(activeChord, timeline, beatIndex, beatPhase)
                    InstrumentKind.DRUMS -> DrumsPatternScoreView(telemetry, beatIndex, beatPhase, state.isPlaying)
                    InstrumentKind.STRINGS_SYNTH -> StringsStaffScoreView(activeChord, timeline, beatIndex)
                }

                // Synchronized chord & measure progression strip
                ChordTimelineStrip(timeline = timeline, currentPositionMs = syncedPositionMs, beatIndex = beatIndex)
            }
        }

        // Bottom synchronized scrub bar
        ScoreBottomProgressBar(
            progress = progress,
            onSeek = player::seekTo,
        )
        }
    }
}

@Composable
private fun MusicalStaffCanvas(
    chord: DetectedChord,
    timeline: List<TimedChordSnapshot>,
    beatFloat: Float,
    doubleStaff: Boolean,
    ink: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val notes = remember(timeline.toList(), chord.name) {
        if (timeline.isNotEmpty()) timeline.takeLast(8).map { it.rootIndex } else listOf(chord.rootIndex)
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val lineColor = ink.copy(alpha = 0.45f)
        val staffGap = 10.dp.toPx()

        fun drawFiveLines(topY: Float) {
            for (i in 0 until 5) {
                val y = topY + i * staffGap
                drawLine(
                    color = lineColor,
                    start = Offset(12.dp.toPx(), y),
                    end = Offset(w - 12.dp.toPx(), y),
                    strokeWidth = 1.2.dp.toPx(),
                )
            }
        }

        val trebleTop = if (doubleStaff) h * 0.12f else h * 0.24f
        drawFiveLines(trebleTop)
        if (doubleStaff) {
            val bassTop = h * 0.56f
            drawFiveLines(bassTop)
            // Grand staff brace vertical bar
            drawLine(
                color = ink.copy(alpha = 0.72f),
                start = Offset(12.dp.toPx(), trebleTop),
                end = Offset(12.dp.toPx(), bassTop + 4 * staffGap),
                strokeWidth = 2.6.dp.toPx(),
            )
        }

        val playheadX = w * 0.30f + ((beatFloat % 4f) / 4f) * (w * 0.55f)
        drawLine(
            color = accent.copy(alpha = 0.85f),
            start = Offset(playheadX, 6.dp.toPx()),
            end = Offset(playheadX, h - 6.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
        )

        val count = notes.size.coerceAtLeast(1)
        notes.forEachIndexed { idx, root ->
            val x = 36.dp.toPx() + (idx.toFloat() / count.coerceAtLeast(1)) * (w - 64.dp.toPx())
            val degree = root % 7
            val yTreble = trebleTop + (4 - (degree % 5)) * staffGap * 0.65f + staffGap * 0.4f
            val isActive = idx == notes.lastIndex
            drawCircle(
                color = if (isActive) accent else ink,
                radius = if (isActive) 6.5.dp.toPx() else 5.2.dp.toPx(),
                center = Offset(x, yTreble),
            )
            // Stem
            drawLine(
                color = if (isActive) accent else ink,
                start = Offset(x + 5.dp.toPx(), yTreble),
                end = Offset(x + 5.dp.toPx(), yTreble - 22.dp.toPx()),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
            )
            if (doubleStaff) {
                val bassTop = h * 0.56f
                val yBass = bassTop + (4 - ((degree + 2) % 5)) * staffGap * 0.65f + staffGap * 0.4f
                drawCircle(
                    color = if (isActive) accent else ink.copy(alpha = 0.86f),
                    radius = if (isActive) 6.2.dp.toPx() else 5.dp.toPx(),
                    center = Offset(x, yBass),
                )
            }
        }
    }
}

@Composable
private fun InstrumentScoreTopBar(
    instrument: InstrumentKind,
    trackTitle: String,
    trackArtist: String,
    track: com.gabribu.spitify.playback.PlayableTrack,
    isPlaying: Boolean,
    playerForeground: Color,
    metronomeOn: Boolean,
    bpm: Int,
    onToggleMetronome: () -> Unit,
    offsetMs: Long,
    showOverflowMenu: Boolean,
    onShowOverflowChange: (Boolean) -> Unit,
    onAdjustOffsetMs: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onPrev: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val glassEnabled = LocalLiquidGlass.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = liquidGlassContainerColor(Color(0xFF10131C).copy(alpha = 0.36f)),
        contentColor = Color.White,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassChrome(RoundedCornerShape(22.dp), glassEnabled, LiquidGlassPreset.FloatingControls),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlayerArtwork(
                track = track,
                modifier = Modifier.size(38.dp),
                corner = 10.dp,
                decodeSizePx = 128,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = "${instrument.displayName} • ${instrument.scoreSubtitle}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$trackTitle — $trackArtist",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Compact Liquid Glass PCM Metronome toggle
            LiquidGlassSurface(
                onClick = onToggleMetronome,
                shape = CircleShape,
                color = liquidGlassContainerColor(
                    if (metronomeOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.14f),
                ),
                contentColor = Color.White,
                glassModifier = Modifier.liquidGlassChrome(CircleShape, glassEnabled, LiquidGlassPreset.FloatingControls),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = MetronomeIcons.Metronome,
                        contentDescription = "Metronomo $bpm BPM",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            IconButton(onClick = onPrev, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.desc_previous), tint = playerForeground)
            }
            IconButton(onClick = onTogglePlay, modifier = Modifier.size(34.dp)) {
                Icon(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pausa" else "Riproduci",
                    tint = playerForeground,
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.desc_next), tint = playerForeground)
            }
            Box {
                IconButton(onClick = { onShowOverflowChange(true) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Anticipa o Ritarda", tint = Color.White)
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { onShowOverflowChange(false) },
                ) {
                    DropdownMenuItem(
                        text = { Text("Anticipa (-0.5s)  •  att. ${offsetMs / 1000f}s") },
                        onClick = { onAdjustOffsetMs(-500L) },
                    )
                    DropdownMenuItem(
                        text = { Text("Ritarda (+0.5s)") },
                        onClick = { onAdjustOffsetMs(500L) },
                    )
                    DropdownMenuItem(
                        text = { Text("Anticipa max (-3.0s)") },
                        onClick = { onAdjustOffsetMs(-3_000L) },
                    )
                    DropdownMenuItem(
                        text = { Text("Ritarda max (+3.0s)") },
                        onClick = { onAdjustOffsetMs(3_000L) },
                    )
                    DropdownMenuItem(
                        text = { Text("Azzera offset (0.0s)") },
                        onClick = {
                            onResetOffset()
                            onShowOverflowChange(false)
                        },
                    )
                }
            }
            LiquidGlassSurface(
                onClick = onClose,
                shape = CircleShape,
                color = liquidGlassContainerColor(Color.White.copy(alpha = 0.16f)),
                contentColor = Color.White,
                glassModifier = Modifier.liquidGlassChrome(CircleShape, glassEnabled, LiquidGlassPreset.FloatingControls),
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, contentDescription = "Chiudi partitura", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ScoreGlassChip(
    label: String,
    value: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color(0xFF10131C).copy(alpha = 0.56f),
        animationSpec = tween(160),
        label = "scoreChipBg",
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(0.8.dp, if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.16f)),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label.uppercase(), fontSize = 9.5.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.65f))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun GuitarTabScoreView(
    chord: DetectedChord,
    telemetry: ProStudioAudioTelemetry,
    timeline: List<TimedChordSnapshot>,
    beatIndex: Int,
    beatPhase: Float,
) {
    val stringNames = arrayOf("e", "B", "G", "D", "A", "E")
    val frets = chord.guitarFrets
    val accent = MaterialTheme.colorScheme.primary

    Text("Diteggiatura & Tablatura Chitarra (${chord.name})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(175.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .padding(14.dp),
    ) {
        val leftPad = 36f
        val topPad = 24f
        val w = size.width - leftPad - 12f
        val h = size.height - topPad * 2f
        val rowStep = h / 5f
        val cols = 4
        val colStep = w / cols

        // Playhead vertical line synced to 4/4 measure
        val playX = leftPad + ((beatIndex + beatPhase) / 4f) * w
        drawLine(
            color = accent.copy(alpha = 0.55f),
            start = Offset(playX, 6f),
            end = Offset(playX, size.height - 6f),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )

        for (s in 0..5) {
            val y = topPad + s * rowStep
            drawLine(
                color = Color.White.copy(alpha = 0.28f),
                start = Offset(leftPad, y),
                end = Offset(leftPad + w, y),
                strokeWidth = (1f + s * 0.25f).dp.toPx(),
            )
            // frets are ordered E2..E4 -> reverse to top string e4..E2
            val fret = frets[5 - s]
            for (c in 0 until cols) {
                val cx = leftPad + (c + 0.5f) * colStep
                if (fret >= 0) {
                    val isCurrentBeat = c == beatIndex
                    drawCircle(
                        color = if (isCurrentBeat) accent else Color(0xFF283244),
                        radius = 11.dp.toPx(),
                        center = Offset(cx, y),
                    )
                }
            }
        }
    }

    // Crisp textual monospace EADGBE tab bar
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.38f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (s in 0..5) {
                val fret = frets[5 - s]
                val cell = if (fret < 0) "x" else fret.toString()
                val marker = if (beatIndex == 0) "[$cell]" else "-$cell-"
                Text(
                    text = "${stringNames[s]} |--$cell------$marker------$cell------$cell--|",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    color = if (fret >= 0) Color.White else Color.White.copy(alpha = 0.48f),
                )
            }
        }
    }
}

@Composable
private fun PianoKeysScoreView(
    chord: DetectedChord,
    timeline: List<TimedChordSnapshot>,
    beatIndex: Int,
) {
    val activeClasses = chord.pitchClasses
    val root = chord.rootIndex
    val accent = MaterialTheme.colorScheme.primary

    Text("Voicing Pianoforte / Tastiere (${chord.name})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .padding(10.dp),
    ) {
        // Draw 2 octaves (14 white keys)
        val whitePc = intArrayOf(0, 2, 4, 5, 7, 9, 11, 0, 2, 4, 5, 7, 9, 11)
        val whiteCount = whitePc.size
        val keyW = size.width / whiteCount
        val keyH = size.height

        for (i in 0 until whiteCount) {
            val pc = whitePc[i]
            val isRoot = pc == root
            val isActive = pc in activeClasses
            val fill = when {
                isRoot -> accent
                isActive -> Color(0xFF4ADE80)
                else -> Color(0xFFF3F4F6)
            }
            drawRoundRect(
                color = fill,
                topLeft = Offset(i * keyW + 2f, 0f),
                size = Size(keyW - 4f, keyH),
                cornerRadius = CornerRadius(8f, 8f),
            )
        }

        // Black keys
        val blackSlots = listOf(0 to 1, 1 to 3, 3 to 6, 4 to 8, 5 to 10, 7 to 1, 8 to 3, 10 to 6, 11 to 8, 12 to 10)
        val bW = keyW * 0.62f
        val bH = keyH * 0.60f
        for ((whiteIdx, pc) in blackSlots) {
            val isRoot = pc == root
            val isActive = pc in activeClasses
            val fill = when {
                isRoot -> accent
                isActive -> Color(0xFF38BDF8)
                else -> Color(0xFF141820)
            }
            val x = (whiteIdx + 1) * keyW - bW / 2f
            drawRoundRect(
                color = fill,
                topLeft = Offset(x, 0f),
                size = Size(bW, bH),
                cornerRadius = CornerRadius(6f, 6f),
            )
        }
    }

    Text(
        text = "Tasti evidenziati: ${chordNotesString(chord.rootIndex, chord.quality)}  •  Accordo battuta ${beatIndex + 1}/4",
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.85f),
    )
}

@Composable
private fun BassTabScoreView(
    chord: DetectedChord,
    timeline: List<TimedChordSnapshot>,
    beatIndex: Int,
    beatPhase: Float,
) {
    val root = chord.rootIndex
    val fifth = (root + 7) % 12
    val eRootFret = (root - 4 + 12) % 12
    val aFifthFret = (fifth - 9 + 12) % 12
    val accent = MaterialTheme.colorScheme.secondary

    Text("Linea Basso & Tablatura 4 Corde (${ENGLISH_NOTES[root]})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(145.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .padding(14.dp),
    ) {
        val w = size.width
        val h = size.height
        val step = h / 3f
        val playX = ((beatIndex + beatPhase) / 4f) * w
        drawLine(accent.copy(alpha = 0.6f), Offset(playX, 0f), Offset(playX, h), strokeWidth = 3.dp.toPx())
        for (s in 0..3) {
            val y = s * step
            drawLine(Color.White.copy(alpha = 0.30f), Offset(0f, y), Offset(w, y), strokeWidth = (1.5f + s * 0.4f).dp.toPx())
        }
        // Highlight beat 1 & 3 root, beat 2 & 4 fifth
        for (b in 0..3) {
            val cx = (b + 0.5f) * (w / 4f)
            val strY = if (b % 2 == 0) 3 * step else 2 * step
            drawCircle(
                color = if (b == beatIndex) accent else Color.White.copy(alpha = 0.35f),
                radius = if (b == beatIndex) 12.dp.toPx() else 8.dp.toPx(),
                center = Offset(cx, strY),
            )
        }
    }

    Surface(shape = RoundedCornerShape(14.dp), color = Color.Black.copy(alpha = 0.38f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("G |--------------------------|", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
            Text("D |--------$eRootFret----------------|", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Color.White)
            Text("A |----$aFifthFret--------$aFifthFret--------|", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Color.White)
            Text("E |--$eRootFret--------$eRootFret----------|", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DrumsPatternScoreView(
    telemetry: ProStudioAudioTelemetry,
    beatIndex: Int,
    beatPhase: Float,
    isPlaying: Boolean,
) {
    val accent = MaterialTheme.colorScheme.primary
    val lanes = listOf("Cassa", "Rullante", "Charleston", "Crash / Ride")
    val rta = telemetry.rtaBands
    val subLevel = if (rta.size >= 5) rta.sliceArray(0..4).average().toFloat() else 0f
    val midLevel = if (rta.size >= 22) rta.sliceArray(14..21).average().toFloat() else 0f
    val highLevel = if (rta.size >= 31) rta.sliceArray(24..30).average().toFloat() else 0f

    Text("Griglia Ritmica Batteria (16esimi)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    val stepIndex = if (isPlaying) ((beatIndex * 4 + (beatPhase * 4).toInt()) % 16) else -1
    val patterns = listOf(
        booleanArrayOf(true, false, false, false, false, false, true, false, true, false, false, false, false, false, false, false),
        booleanArrayOf(false, false, false, false, true, false, false, false, false, false, false, false, true, false, false, false),
        booleanArrayOf(true, false, true, false, true, false, true, false, true, false, true, false, true, false, true, false),
        booleanArrayOf(true, false, false, false, false, false, false, false, highLevel > 0.35f, false, false, false, false, false, false, false),
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lanes.forEachIndexed { laneIdx, label ->
            val laneEnergy = when (laneIdx) {
                0 -> subLevel
                1 -> midLevel
                else -> highLevel
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, modifier = Modifier.width(88.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (step in 0 until 16) {
                        val hit = patterns[laneIdx][step]
                        val activeNow = step == stepIndex && hit
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    when {
                                        activeNow -> accent
                                        hit -> accent.copy(alpha = 0.42f + laneEnergy * 0.4f)
                                        step % 4 == 0 -> Color.White.copy(alpha = 0.14f)
                                        else -> Color.White.copy(alpha = 0.06f)
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StringsStaffScoreView(
    chord: DetectedChord,
    timeline: List<TimedChordSnapshot>,
    beatIndex: Int,
) {
    val accent = MaterialTheme.colorScheme.tertiary
    val activeClasses = chord.pitchClasses.sorted()
    Text("Pentagramma & Armonie (${chord.name})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(165.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .padding(16.dp),
    ) {
        val w = size.width
        val h = size.height
        val staffTop = h * 0.22f
        val lineGap = (h * 0.56f) / 4f
        for (line in 0..4) {
            val y = staffTop + line * lineGap
            drawLine(Color.White.copy(alpha = 0.34f), Offset(0f, y), Offset(w, y), strokeWidth = 1.5.dp.toPx())
        }
        val slots = activeClasses.ifEmpty { listOf(chord.rootIndex) }
        slots.forEachIndexed { idx, pc ->
            val x = w * (0.20f + idx * 0.18f)
            val normPos = (11 - pc) / 11f
            val y = staffTop + normPos * (4f * lineGap)
            drawCircle(
                color = if (pc == chord.rootIndex) accent else Color.White,
                radius = 9.dp.toPx(),
                center = Offset(x, y),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.7f),
                start = Offset(x + 8.dp.toPx(), y),
                end = Offset(x + 8.dp.toPx(), y - 36.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
            )
        }
    }
    Text(
        text = "Armonizzazione attiva (${ENGLISH_NOTES[chord.rootIndex]}${chord.quality}) • misura ${beatIndex + 1}/4",
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.84f),
    )
}

@Composable
private fun VocalsScoreView(
    chord: DetectedChord,
    telemetry: ProStudioAudioTelemetry,
    beatIndex: Int,
    isPlaying: Boolean,
) {
    val accent = MaterialTheme.colorScheme.primary
    val wave = telemetry.waveform
    Text("Linea Melodica & Estensione Vocale", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(165.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .padding(16.dp),
    ) {
        val w = size.width
        val h = size.height
        val path = Path()
        val points = 48
        for (i in 0..points) {
            val x = w * (i / points.toFloat())
            val sample = if (wave.isNotEmpty()) wave[(i * wave.size / (points + 1)).coerceIn(0, wave.lastIndex)] else 0f
            val melodicOffset = sin((i * 0.35 + beatIndex * 0.9) * PI * 0.4).toFloat() * (if (isPlaying) 14f else 0f)
            val y = h * 0.5f + sample * (h * 0.32f) + melodicOffset
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = accent, style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Surface(shape = RoundedCornerShape(12.dp), color = Color.White.copy(alpha = 0.12f), modifier = Modifier.weight(1f)) {
            Column(Modifier.padding(10.dp)) {
                Text("TONALITÀ BRANO", fontSize = 10.sp, color = Color.White.copy(alpha = 0.65f), fontWeight = FontWeight.Bold)
                Text("${ENGLISH_NOTES[chord.rootIndex]} (${ITALIAN_NOTES[chord.rootIndex]})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
        Surface(shape = RoundedCornerShape(12.dp), color = Color.White.copy(alpha = 0.12f), modifier = Modifier.weight(1f)) {
            Column(Modifier.padding(10.dp)) {
                Text("SCALA CONSIGLIATA", fontSize = 10.sp, color = Color.White.copy(alpha = 0.65f), fontWeight = FontWeight.Bold)
                Text(chordNotesString(chord.rootIndex, chord.quality), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ChordTimelineStrip(
    timeline: List<TimedChordSnapshot>,
    currentPositionMs: Long,
    beatIndex: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Progressione Accordi Rilevata",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.84f),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            timeline.takeLast(5).forEachIndexed { idx, snap ->
                val isLast = idx == timeline.takeLast(5).lastIndex
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isLast) MaterialTheme.colorScheme.primary.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.10f),
                    border = if (isLast) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(snap.chordName, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1)
                        Text(formatMmSs(snap.positionMs), fontSize = 10.sp, color = Color.White.copy(alpha = 0.65f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreBottomProgressBar(
    progress: PlaybackProgressState,
    onSeek: (Long) -> Unit,
) {
    val dur = progress.durationMs.coerceAtLeast(1L).toFloat()
    val pos = progress.positionMs.coerceIn(0L, progress.durationMs.coerceAtLeast(0L)).toFloat()
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF10131C).copy(alpha = 0.54f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.15f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(formatMmSs(progress.positionMs), fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
            Slider(
                value = pos,
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..dur,
                modifier = Modifier.weight(1f),
            )
            Text(formatMmSs(progress.durationMs), fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

private fun chordNotesString(rootIndex: Int, quality: String): String {
    val third = if (quality.startsWith("m") && !quality.startsWith("maj")) 3 else 4
    val fifth = if (quality == "dim") 6 else 7
    val intervals = if (quality.contains("maj7")) intArrayOf(0, third, fifth, 11)
    else if (quality.contains("7")) intArrayOf(0, third, fifth, 10)
    else intArrayOf(0, third, fifth)
    return intervals.joinToString(" - ") { ENGLISH_NOTES[(rootIndex + it) % 12] }
}

private fun formatMmSs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}
