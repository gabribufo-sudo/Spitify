package com.gabribu.spitify.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared, stationary geometry for the visible rail and the lens's captured glyph plane. */
@Composable
internal fun NavigationGlyphs(
    items: List<LiquidNavigationItem>,
    selectedIndex: Int,
    captionIndex: Int,
    compact: Boolean,
    neutral: Color,
    active: Color,
    captured: Boolean,
    onSelect: (Int) -> Unit,
    tabWeights: List<Float> = List(items.size) { 1f },
    showCaptionText: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val labelSpring = spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 0.82f, stiffness = 420f)
    val fadeSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 420f)
    Row(modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { index, item ->
            val tint = if (selectedIndex == index) active else neutral
            val showCaption = showCaptionText && captionIndex == index
            val inputModifier = if (captured) {
                // The optical copy must neither receive touches nor duplicate tab semantics.
                Modifier.clearAndSetSemantics { }
            } else {
                Modifier
                    .testTag("liquid_navigation_tab_$index")
                    .semantics {
                        role = Role.Tab
                        selected = selectedIndex == index
                        if (compact || !showCaption) contentDescription = item.label
                        onClick {
                            onSelect(index)
                            true
                        }
                    }
            }
            val textSemantics = if (captured) Modifier.clearAndSetSemantics { } else Modifier
            val slotWeight = tabWeights.getOrElse(index) { 1f }.coerceAtLeast(0.5f)
            Box(
                modifier = Modifier
                    .weight(slotWeight)
                    .fillMaxHeight()
                    .then(inputModifier)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier.wrapContentWidth(unbounded = false).padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val iconSize = if (showCaption) 22.dp else 24.dp
                    Icon(
                        item.icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(iconSize),
                    )
                    AnimatedVisibility(
                        visible = showCaption,
                        enter = fadeIn(fadeSpring) + expandHorizontally(labelSpring, expandFrom = Alignment.Start, clip = false),
                        exit = fadeOut(fadeSpring) + shrinkHorizontally(labelSpring, shrinkTowards = Alignment.Start, clip = false),
                    ) {
                        Text(
                            text = item.label,
                            modifier = Modifier
                                .wrapContentWidth()
                                .padding(start = 8.dp)
                                .then(textSemantics),
                            color = tint,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible,
                        )
                    }
                }
            }
        }
    }
}
