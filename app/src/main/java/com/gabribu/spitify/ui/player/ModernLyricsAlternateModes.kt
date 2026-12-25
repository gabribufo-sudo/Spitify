package com.gabribu.spitify.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabribu.spitify.data.lyrics.LyricLine

/** Mode 2: Continuous vertical sheet — free scroll, no auto-scroll, active line highlighted. */
@Composable
internal fun ContinuousSheetLyricsView(
    lines: List<LyricLine>,
    currentPositionMs: () -> Long,
    normalStyle: TextStyle,
    onSeek: (Long) -> Unit,
    subLines: List<String?>? = null,
    subLineStyle: TextStyle? = null,
    modifier: Modifier = Modifier,
) {
    val foreground = LocalPlayerForeground.current
    val accent = MaterialTheme.colorScheme.primary
    val posState by rememberUpdatedState(currentPositionMs)
    val activeIdx by remember(lines) { derivedStateOf { activeLineIndex(lines, posState()) } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .lyricsFadingEdge(topFadeDp = 28.dp, bottomFadeDp = 96.dp),
        contentPadding = PaddingValues(top = 24.dp, bottom = 140.dp, start = 20.dp, end = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(lines, key = { i, line -> "$i:${line.timeMs}" }) { index, line ->
            val isActive = index == activeIdx
            val sub = subLines?.getOrNull(index)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isActive) foreground.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { onSeek(line.timeMs) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isActive) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(accent),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = line.text.ifBlank { "♪" },
                        style = normalStyle.copy(
                            fontSize = (if (isActive) 22f else 18f).sp,
                            lineHeight = (if (isActive) 28f else 24f).sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                        ),
                        color = foreground.copy(alpha = if (isActive) 1f else 0.56f),
                    )
                    if (!sub.isNullOrBlank() && subLineStyle != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = sub,
                            style = subLineStyle.copy(fontSize = 13.5.sp),
                            color = foreground.copy(alpha = if (isActive) 0.80f else 0.40f),
                        )
                    }
                }
            }
        }
    }
}

/** Mode 3: Horizontal Teleprompter — large single scrolling active line with prev/next hints. */
@Composable
internal fun TeleprompterHorizontalLyricsView(
    lines: List<LyricLine>,
    currentPositionMs: () -> Long,
    normalStyle: TextStyle,
    onSeek: (Long) -> Unit,
    subLines: List<String?>? = null,
    subLineStyle: TextStyle? = null,
    modifier: Modifier = Modifier,
) {
    val foreground = LocalPlayerForeground.current
    val posState by rememberUpdatedState(currentPositionMs)
    val activeIdx by remember(lines) { derivedStateOf { activeLineIndex(lines, posState()) } }
    val safeIdx = if (activeIdx in lines.indices) activeIdx else 0
    val prevLine = if (safeIdx - 1 in lines.indices) lines[safeIdx - 1] else null
    val currentLine = if (safeIdx in lines.indices) lines[safeIdx] else lines.firstOrNull()
    val nextLine = if (safeIdx + 1 in lines.indices) lines[safeIdx + 1] else null
    val currentSub = subLines?.getOrNull(safeIdx)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (prevLine != null) {
            Text(
                text = prevLine.text.ifBlank { "♪" },
                style = MaterialTheme.typography.titleMedium,
                color = foreground.copy(alpha = 0.36f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeek(prevLine.timeMs) }
                    .padding(vertical = 8.dp),
            )
            Spacer(Modifier.height(14.dp))
        }
        AnimatedContent(
            targetState = currentLine?.text.orEmpty().ifBlank { "♪" },
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "teleprompterLine",
        ) { text ->
            Text(
                text = text,
                style = normalStyle.copy(
                    fontSize = 36.sp,
                    lineHeight = 44.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = foreground,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        initialDelayMillis = 250,
                        velocity = 64.dp,
                    )
                    .padding(vertical = 10.dp),
            )
        }
        if (!currentSub.isNullOrBlank() && subLineStyle != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = currentSub,
                style = subLineStyle,
                color = foreground.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (nextLine != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = nextLine.text.ifBlank { "♪" },
                style = MaterialTheme.typography.titleMedium,
                color = foreground.copy(alpha = 0.48f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeek(nextLine.timeMs) }
                    .padding(vertical = 8.dp),
            )
        }
    }
}

/** Mode 4: Minimal two-line focus showing strictly current line + next line. */
@Composable
internal fun TwoLineFocusLyricsView(
    lines: List<LyricLine>,
    currentPositionMs: () -> Long,
    normalStyle: TextStyle,
    onSeek: (Long) -> Unit,
    subLines: List<String?>? = null,
    subLineStyle: TextStyle? = null,
    modifier: Modifier = Modifier,
) {
    val foreground = LocalPlayerForeground.current
    val posState by rememberUpdatedState(currentPositionMs)
    val activeIdx by remember(lines) { derivedStateOf { activeLineIndex(lines, posState()) } }
    val safeIdx = if (activeIdx in lines.indices) activeIdx else 0
    val currentLine = lines.getOrNull(safeIdx)
    val nextLine = lines.getOrNull(safeIdx + 1)
    val currentSub = subLines?.getOrNull(safeIdx)

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = safeIdx,
            transitionSpec = {
                (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 5 }) togetherWith
                    (fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 5 })
            },
            label = "twoLineFocus",
        ) { idx ->
            val cur = lines.getOrNull(idx) ?: currentLine
            val nxt = lines.getOrNull(idx + 1) ?: nextLine
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column {
                    Text(
                        text = cur?.text.orEmpty().ifBlank { "♪" },
                        style = normalStyle.copy(
                            fontSize = 30.sp,
                            lineHeight = 38.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = foreground,
                    )
                    if (!currentSub.isNullOrBlank() && subLineStyle != null && idx == safeIdx) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = currentSub,
                            style = subLineStyle,
                            color = foreground.copy(alpha = 0.78f),
                        )
                    }
                }
                if (nxt != null) {
                    Text(
                        text = nxt.text.ifBlank { "♪" },
                        style = normalStyle.copy(
                            fontSize = 24.sp,
                            lineHeight = 31.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = foreground.copy(alpha = 0.45f),
                        modifier = Modifier.clickable { onSeek(nxt.timeMs) },
                    )
                }
            }
        }
    }
}
