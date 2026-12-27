package com.gabribu.spitify.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabribu.spitify.ui.theme.LocalIsDarkTheme
import io.github.fletchmckee.liquid.LiquidState
import io.github.fletchmckee.liquid.liquefiable
import io.github.fletchmckee.liquid.liquid
import io.github.fletchmckee.liquid.rememberLiquidState
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal data class LiquidNavigationItem(val label: String, val icon: ImageVector)
internal enum class LiquidNavigationStyle { Tabs, Material3 }
private val LensShape = CircleShape

@Composable
internal fun LiquidNavigationBar(
    liquidState: LiquidState,
    items: List<LiquidNavigationItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onScrubSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    style: LiquidNavigationStyle = LiquidNavigationStyle.Tabs,
) {
    key(style) {
        LiquidNavigationBarContent(liquidState, items, selectedIndex, onSelect, onScrubSelect, modifier, style)
    }
}

@Composable
private fun LiquidNavigationBarContent(
    pageState: LiquidState,
    items: List<LiquidNavigationItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onScrubSelect: (Int) -> Unit,
    modifier: Modifier,
    style: LiquidNavigationStyle,
) {
    if (items.isEmpty()) return
    val compact = style == LiquidNavigationStyle.Material3
    val isDark = LocalIsDarkTheme.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val count = items.size
    val safeSelected = selectedIndex.coerceIn(0, count - 1)
    val selected by rememberUpdatedState(safeSelected)
    val select by rememberUpdatedState(onSelect)
    val scrub by rememberUpdatedState(onScrubSelect)
    val start = liquidNavigationVisualIndex(safeSelected, count, isRtl)
    val settledPosition = remember(count, isRtl) { Animatable(start) }
    val trailingPosition = remember(count, isRtl) { Animatable(start) }
    var pressed by remember { mutableStateOf(false) }
    var touchPosition by remember { mutableFloatStateOf(Float.NaN) }
    var touchY by remember { mutableFloatStateOf(0f) }
    var captionAtPress by remember { mutableIntStateOf(safeSelected) }
    var releaseGeneration by remember { mutableIntStateOf(0) }
    val lift by animateFloatAsState(
        if (pressed) 1f else 0f,
        spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "liquidDropLift",
    )
    val currentPosition = {
        if (touchPosition.isFinite()) touchPosition else settledPosition.value
    }
    LaunchedEffect(safeSelected, pressed, releaseGeneration) {
        if (!pressed) {
            if (touchPosition.isFinite()) {
                settledPosition.snapTo(touchPosition)
                touchPosition = Float.NaN
            }
            settledPosition.animateTo(
                liquidNavigationVisualIndex(safeSelected, count, isRtl),
                spring(dampingRatio = 0.82f, stiffness = 420f),
            )
        }
    }
    // Only the shape trails the finger. Position has no tab springs during touch.
    LaunchedEffect(count, isRtl) {
        snapshotFlow { currentPosition() }.collectLatest {
            trailingPosition.animateTo(it, spring(dampingRatio = 0.82f, stiffness = 420f))
        }
    }

    val ink = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface
    val neutralInk = ink.copy(alpha = 0.92f)
    val pageColor = MaterialTheme.colorScheme.background
    val surfaceColor = MaterialTheme.colorScheme.surface
    val railTint = railTint(isDark)
    val railState = rememberLiquidState()
    val railHeight = if (compact) 58.dp else 62.dp
    val pressedScale = railHeight.value / (railHeight.value - 8f)
    val captionIndex = if (pressed) captionAtPress else safeSelected

    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
    )
    val labelWidthsPx = remember(items, labelStyle, textMeasurer) {
        items.map { item ->
            textMeasurer.measure(
                text = item.label,
                style = labelStyle,
                softWrap = false,
                maxLines = 1,
            ).size.width.toFloat()
        }
    }
    val maxCaptionPx = remember(labelWidthsPx) { labelWidthsPx.maxOrNull() ?: 0f }
    val railMaxWidth = with(density) {
        // Reserve room for one full expanded active tab + (count - 1) compact icon slots.
        val minExpanded = maxCaptionPx + (24 + 6 + 20).dp.toPx()
        val inactiveAllowance = (count - 1) * 48.dp.toPx()
        maxOf(460.dp, (minExpanded + inactiveAllowance + 8.dp.toPx()).toDp()).coerceAtMost(520.dp)
    }

    Box(
        modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(horizontal = 10.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier.widthIn(max = railMaxWidth)
                .fillMaxWidth().height(railHeight)
                .testTag("liquid_navigation_bar")
                .railShadow(),
        ) {
            val innerWidthPx = with(density) { (maxWidth - 8.dp).toPx() }.coerceAtLeast(1f)
            val slotExtraPx = with(density) { (24 + 8 + 20).dp.toPx() }
            val minInactivePx = with(density) { 44.dp.toPx() }
            val showCaptionText = labelWidthsPx.getOrElse(captionIndex) { 0f } +
                slotExtraPx + (count - 1) * minInactivePx <= innerWidthPx
            val activeWeights = List(count) { i ->
                if (i == captionIndex && showCaptionText) {
                    val desiredActivePx = (labelWidthsPx[i] + slotExtraPx)
                        .coerceAtMost((innerWidthPx - (count - 1) * minInactivePx).coerceAtLeast(minInactivePx))
                    val remainingPx = (innerWidthPx - desiredActivePx).coerceAtLeast(1f)
                    ((count - 1) * desiredActivePx / remainingPx).coerceIn(1.3f, 2.8f)
                } else {
                    1f
                }
            }
            val animatedWeights = activeWeights.mapIndexed { i, target ->
                animateFloatAsState(
                    targetValue = target,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                    label = "tabWeight_$i",
                ).value
            }
            val visualOrder = if (isRtl) (count - 1 downTo 0).toList() else (0 until count).toList()
            val totalWeight = animatedWeights.sum().coerceAtLeast(1f)
            val slotBounds = ArrayList<Pair<Float, Float>>(count)
            var cursorPx = 0f
            for (logicalIdx in visualOrder) {
                val wPx = innerWidthPx * (animatedWeights[logicalIdx] / totalWeight)
                slotBounds += cursorPx to wPx
                cursorPx += wPx
            }

            val currentSlotBounds by rememberUpdatedState(slotBounds)
            val currentVisualOrder by rememberUpdatedState(visualOrder)

            fun slotForVisualPosition(pos: Float): Pair<Float, Float> {
                val bounds = currentSlotBounds
                val clamped = pos.coerceIn(0f, (count - 1).toFloat())
                val lo = floor(clamped).toInt().coerceIn(0, count - 1)
                val hi = ceil(clamped).toInt().coerceIn(0, count - 1)
                val t = clamped - lo
                val (leftLo, widthLo) = bounds[lo]
                val (leftHi, widthHi) = bounds[hi]
                val overscroll = pos - clamped
                val extraOffset = overscroll * with(density) { 28.dp.toPx() }
                val left = leftLo + (leftHi - leftLo) * t + extraOffset
                val w = widthLo + (widthHi - widthLo) * t
                return left to w
            }

            fun hitLogicalIndex(xPx: Float): Int {
                val bounds = currentSlotBounds
                val order = currentVisualOrder
                val visualIdx = bounds.indexOfFirst { (left, width) ->
                    xPx >= left && xPx <= left + width
                }.takeIf { it >= 0 } ?: if (xPx < 0f) 0 else count - 1
                return order[visualIdx]
            }

            fun visualPosFromX(xPx: Float): Float {
                val bounds = currentSlotBounds
                if (count <= 1) return 0f
                for (v in 0 until count) {
                    val (left, w) = bounds[v]
                    val center = left + w / 2f
                    if (v == 0 && xPx < center) {
                        return ((xPx - center) / w.coerceAtLeast(1f)).coerceAtLeast(-0.5f)
                    }
                    if (v < count - 1) {
                        val (nextLeft, nextW) = bounds[v + 1]
                        val nextCenter = nextLeft + nextW / 2f
                        if (xPx <= nextCenter) {
                            return v + ((xPx - center) / (nextCenter - center).coerceAtLeast(1f))
                        }
                    } else {
                        return (count - 1) + ((xPx - center) / w.coerceAtLeast(1f)).coerceAtMost(0.5f)
                    }
                }
                return 0f
            }

            val (lensLeftPx, lensWidthPx) = slotForVisualPosition(currentPosition())
            val lensWidthDp = with(density) { lensWidthPx.toDp() }

            // A -> B -> C is acyclic: page A, clear navigation plane B,
            // sibling lens C. The visible opaque rail covers B's original draw.
            Box(
                Modifier.matchParentSize().clearAndSetSemantics { }
                    .clip(CircleShape)
                    .captureHeadroom(20.dp)
                    .liquefiable(railState)
                    .background(pageColor)
                    .liquid(pageState) {
                        shape = RoundedCornerShape(0.dp)
                        frost = 0.dp
                        refraction = 0f
                        curve = 0f
                        edge = 0f
                    }
                    .padding(20.dp),
            ) {
                Box(Modifier.matchParentSize().background(surfaceColor, CircleShape)
                    .navigationRail(pageState, railTint, blurRadius = 1.5.dp))
                NavigationGlyphs(
                    items, safeSelected, captionIndex, compact, ink, ink,
                    captured = true, onSelect = {}, tabWeights = animatedWeights,
                    showCaptionText = showCaptionText,
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                )
            }
            Box(
                Modifier.matchParentSize()
                    .background(surfaceColor, CircleShape)
                    .border(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (isDark) 0.35f else 0.65f),
                                Color.White.copy(alpha = if (isDark) 0.12f else 0.28f),
                            ),
                        ),
                        CircleShape,
                    )
                    .navigationRail(pageState, railTint)
            )
            Box(
                Modifier.fillMaxSize().padding(4.dp).selectableGroup()
                    .pointerInput(count, isRtl, innerWidthPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                            val width = size.width
                            val height = size.height
                            val downLogical = hitLogicalIndex(down.position.x)
                            val fingerStart = visualPosFromX(down.position.x)
                            val visualStart = currentPosition()
                            val downVisual = liquidNavigationVisualIndex(downLogical, count, isRtl)
                            val onExistingLens = abs(downVisual - visualStart) < 0.5f
                            val grabOffset = if (onExistingLens) visualStart - fingerStart else 0f
                            captionAtPress = downLogical
                            touchPosition = liquidNavigationRubberBand(fingerStart + grabOffset, count)
                            touchY = 0f
                            pressed = true
                            var dragged = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    if (event.changes.count { it.pressed } > 1 ||
                                        size.width != width || size.height != height || change.isConsumed ||
                                        change.position.y < -24.dp.toPx() || change.position.y > height + 24.dp.toPx()
                                    ) {
                                        event.changes.forEach { it.consume() }
                                        break
                                    }
                                    if (!dragged && abs(dy) > viewConfiguration.touchSlop && abs(dy) >= abs(dx)) {
                                        change.consume()
                                        break
                                    }
                                    val rawPos = visualPosFromX(change.position.x) + grabOffset
                                    touchPosition = liquidNavigationRubberBand(rawPos, count)
                                    touchY = (dy / height.coerceAtLeast(1)).coerceIn(-0.2f, 0.2f)
                                    if (dragged) {
                                        captionAtPress = liquidNavigationIndex(touchPosition, count, isRtl)
                                    }
                                    if (!change.pressed) {
                                        change.consume()
                                        if (dragged) {
                                            val destination = liquidNavigationIndex(touchPosition, count, isRtl)
                                            if (destination != selected) scrub(destination)
                                        } else {
                                            select(downLogical)
                                        }
                                        break
                                    }
                                    if (abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy)) {
                                        dragged = true
                                        captionAtPress = liquidNavigationIndex(touchPosition, count, isRtl)
                                    }
                                    if (dragged) change.consume()
                                }
                            } finally {
                                pressed = false
                                touchY = 0f
                                releaseGeneration++
                            }
                        }
                    },
            ) {
                NavigationGlyphs(
                    items, safeSelected, captionIndex, compact,
                    neutralInk, if (pressed) neutralInk else ink,
                    captured = false, onSelect = { select(it) },
                    tabWeights = animatedWeights,
                    showCaptionText = showCaptionText,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset {
                        IntOffset(lensLeftPx.roundToInt(), 0)
                    }.width(lensWidthDp).fillMaxHeight().graphicsLayer {
                        val amount = lift.coerceIn(0f, 1f)
                        val flow = ((currentPosition() - trailingPosition.value) * 2f).coerceIn(-1f, 1f)
                        scaleX = 1f + amount * (pressedScale - 1f + 0.012f * abs(flow))
                        scaleY = scaleX
                        translationY = (-1.dp.toPx() + touchY * 4.dp.toPx()) * amount
                        shape = LensShape
                        clip = false
                        shadowElevation = (1.5.dp.toPx() + 3.5.dp.toPx() * amount)
                        ambientShadowColor = Color.Black.copy(alpha = 0.08f)
                        spotShadowColor = Color.Black.copy(alpha = 0.16f)
                    }.testTag("liquid_navigation_lens")
                        .liquidBubbleHighlight(isDark) { 0.25f + 0.75f * lift.coerceIn(0f, 1f) }
                        .liquid(railState) {
                            val amount = lift.coerceIn(0f, 1f)
                            shape = LensShape
                            frost = 0.dp
                            refraction = 0.08f + 0.37f * amount
                            curve = 0.04f + 0.16f * amount
                            edge = 0.012f + 0.023f * amount
                            // Chromatic separation belongs to manipulation, not rest.
                            dispersion = 0.14f * amount
                            saturation = 1.10f
                            tint = Color.White.copy(alpha = if (isDark) 0.012f else 0.018f)
                        },
                )
            }
        }
    }
}

/** The collapsed bar: the same glass rail as a circle holding only the active tab's icon. */
@Composable
internal fun LiquidNavigationPill(
    liquidState: LiquidState,
    item: LiquidNavigationItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    Box(
        modifier.railShadow()
            .background(MaterialTheme.colorScheme.surface, CircleShape)
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (isDark) 0.35f else 0.65f),
                        Color.White.copy(alpha = if (isDark) 0.12f else 0.28f),
                    ),
                ),
                CircleShape,
            )
            .navigationRail(liquidState, railTint(isDark))
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            item.icon,
            contentDescription = item.label,
            tint = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
    }
}

private fun railTint(isDark: Boolean): Color =
    if (isDark) Color(0xFF111319).copy(alpha = 0.32f) else Color.White.copy(alpha = 0.30f)

private fun Modifier.railShadow(): Modifier = shadow(
    8.dp, CircleShape, clip = false,
    ambientColor = Color.Black.copy(alpha = 0.10f),
    spotColor = Color.Black.copy(alpha = 0.14f),
)

/** Sample headroom without changing hit areas or painting over adjacent overlays. */
private fun Modifier.captureHeadroom(padding: Dp): Modifier = layout { measurable, constraints ->
    val inset = padding.roundToPx()
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val placeable = measurable.measure(Constraints.fixed(width + inset * 2, height + inset * 2))
    layout(width, height) { placeable.place(-inset, -inset) }
}

// 12dp matches the mini player's base glass blur so the docked row reads as one frost.
private fun Modifier.navigationRail(state: LiquidState, color: Color, blurRadius: Dp = 12.dp): Modifier = liquid(state) {
    shape = CircleShape
    frost = blurRadius
    refraction = 0.07f
    curve = 0.12f
    edge = 0.012f
    saturation = 1.1f
    dispersion = 0.01f
    tint = color
}
