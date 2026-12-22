/*
 * Copyright (C) 2026 Spitify Authors (https://github.com/Gabribu/Spitify)
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of Spitify.
 *
 * Spitify is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * Spitify is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Spitify. If not, see <https://www.gnu.org/licenses/>.
 */

package com.gabribu.spitify.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gabribu.spitify.playback.NativeAudioEngine
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.LocalLiquidGlassBackdrop
import com.gabribu.spitify.ui.theme.LocalLiquidGlassOverlayBackdrop
import com.gabribu.spitify.ui.theme.liquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassContainerColor

/**
 * Liquid Glass Instrument Mixer Panel with 4 vertical faders for Drums, Vocals, Bass, Other
 * plus Quick EQ section with preset selector and AutoEQ integration.
 * Connected to NativeAudioEngine for real-time DSP control.
 */
@Composable
fun InstrumentMixerPanel(
    nativeEngine: NativeAudioEngine,
    onDismiss: () -> Unit,
    isVisible: Boolean,
    modifier: Modifier = Modifier,
    includeQuickEq: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val liquidGlassEnabled = LocalLiquidGlass.current
    val scheme = MaterialTheme.colorScheme

    // Stem state - initialized from native engine
    val stemNames = arrayOf("Batteria", "Voce", "Basso", "Altri")
    val stemIcons = arrayOf(
        Icons.Rounded.MusicNote, // Drums
        Icons.Rounded.Mic,        // Vocals
        Icons.Rounded.MusicNote,  // Bass
        Icons.Rounded.MusicNote,  // Other
    )
    val stemColors = arrayOf(
        scheme.primary,
        scheme.secondary,
        scheme.tertiary,
        scheme.outline.copy(alpha = 0.8f)
    )

    var stemLevels by remember { mutableStateOf(FloatArray(4) { 1.0f }) }
    var stemMutes by remember { mutableStateOf(BooleanArray(4) { false }) }
    var stemSolos by remember { mutableStateOf(BooleanArray(4) { false }) }
    var soloMode by remember { mutableStateOf(false) }
    // EQ state
    val eqPresets = arrayOf("Piatto", "Rock", "Pop", "Jazz", "Classica", "Bass Boost", "Vocal Boost", "AutoEQ Cuffie")
    var selectedEqPreset by remember { mutableStateOf(0) }
    var eqEnabled by remember { mutableStateOf(true) }
    var eqGains by remember { mutableStateOf(FloatArray(15) { 0f }) }

    // Load current stem levels from native engine
    LaunchedEffect(nativeEngine.isAvailable) {
        if (nativeEngine.isAvailable) {
            for (i in 0..3) {
                stemLevels[i] = nativeEngine.getStemLevel(i)
                stemMutes[i] = nativeEngine.isStemMuted(i)
                stemSolos[i] = nativeEngine.isStemSoloed(i)
            }
            soloMode = nativeEngine.isStemSoloModeActive()
        }
    }

    // Enable stem mixer only when panel is visible
    LaunchedEffect(isVisible, nativeEngine.isAvailable) {
        if (nativeEngine.isAvailable) {
            nativeEngine.setStemMixerEnabled(isVisible)
            if (isVisible) {
                // Reset to defaults when opening
                nativeEngine.resetAllStems()
                stemLevels = FloatArray(4) { 1.0f }
                stemMutes = BooleanArray(4) { false }
                stemSolos = BooleanArray(4) { false }
                soloMode = false
            }
        }
    }
    DisposableEffect(nativeEngine) {
        onDispose {
            if (nativeEngine.isAvailable) {
                nativeEngine.setStemMixerEnabled(false)
            }
        }
    }

    // Animation states
    val panelHeight by animateFloatAsState(
        targetValue = if (isVisible) 680f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 400f),
        label = "mixerPanelHeight"
    )
    val panelAlpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(250),
        label = "mixerPanelAlpha"
    )
    val panelOffset by animateFloatAsState(
        targetValue = if (isVisible) 0f else 100f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 400f),
        label = "mixerPanelOffset"
    )

    // Drag to dismiss
    val dragOffset = remember { mutableFloatStateOf(0f) }
    val dragActive = remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = panelOffset + dragOffset.value
                alpha = panelAlpha * (1f - (dragOffset.value / 800f).coerceIn(0f, 1f))
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragActive.value = true },
                    onDragEnd = {
                        dragActive.value = false
                        if (dragOffset.value > 200f) {
                            onDismiss()
                        } else {
                            dragOffset.value = 0f
                        }
                    },
                    onDrag = { change, _ ->
                        if (change.positionChange().y > 0) {
                            dragOffset.value += change.positionChange().y
                            change.consume()
                        }
                    },
                )
            },
    ) {
        // Liquid Glass background
        if (liquidGlassEnabled) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .height(panelHeight.dp)
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .graphicsLayer { alpha = panelAlpha },
                color = liquidGlassContainerColor(scheme),
                tonalElevation = 20.dp,
                shadowElevation = 20.dp,
            ) {
                val backdrop = LocalLiquidGlassOverlayBackdrop.current ?: LocalLiquidGlassBackdrop.current
                val shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
                if (backdrop != null) {
                    Box(Modifier.fillMaxSize().liquidGlass(backdrop = backdrop, shape = shape))
                } else {
                    Box(Modifier.fillMaxSize().background(scheme.surfaceContainerHigh.copy(alpha = 0.95f)))
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .height(panelHeight.dp)
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .graphicsLayer { alpha = panelAlpha },
                color = scheme.surfaceContainerHigh.copy(alpha = 0.95f),
                tonalElevation = 12.dp,
                shadowElevation = 12.dp,
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to scheme.primaryContainer.copy(alpha = 0.15f),
                                1f to scheme.surfaceContainerHigh,
                            )
                        )
                )
            }
        }

        // Panel content
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(panelHeight.dp)
                .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 32.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Drag handle + title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Studio Mixer",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        if (includeQuickEq) "4-Stem Instrument Separation + Quick EQ" else "4-Stem Instrument Separation",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onDismiss() },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(Icons.Rounded.Close, "Chiudi", tint = scheme.onSurface, modifier = Modifier.size(24.dp))
                }
            }

            // === STEM MIXER SECTION ===
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    stemNames.withIndex().forEach { (index, name) ->
                        StemFader(
                            stemIndex = index,
                            name = name,
                            icon = stemIcons[index],
                            color = stemColors[index],
                            level = stemLevels[index],
                            isMuted = stemMutes[index],
                            isSoloed = stemSolos[index],
                            soloMode = soloMode,
                            onLevelChange = { newLevel ->
                                stemLevels[index] = newLevel
                                nativeEngine.setStemLevel(index, newLevel)
                            },
                            onMuteToggle = { muted ->
                                stemMutes[index] = muted
                                nativeEngine.setStemMute(index, muted)
                            },
                            onSoloToggle = { soloed ->
                                stemSolos[index] = soloed
                                nativeEngine.setStemSolo(index, soloed)
                                soloMode = nativeEngine.isStemSoloModeActive()
                            },
                            onReset = {
                                stemLevels[index] = 1.0f
                                stemMutes[index] = false
                                stemSolos[index] = false
                                nativeEngine.setStemLevel(index, 1.0f)
                                nativeEngine.setStemMute(index, false)
                                nativeEngine.setStemSolo(index, false)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Master controls row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            stemLevels = FloatArray(4) { 1.0f }
                            stemMutes = BooleanArray(4) { false }
                            stemSolos = BooleanArray(4) { false }
                            soloMode = false
                            nativeEngine.resetAllStems()
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                        Text("Reset Tutto", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            // Karaoke mode: mute vocals
                            stemLevels[1] = 0.0f
                            stemMutes[1] = true
                            nativeEngine.setStemLevel(1, 0.0f)
                            nativeEngine.setStemMute(1, true)
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                        Text("Karaoke", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            // Instrumental mode: mute vocals, boost others
                            stemLevels[1] = 0.0f
                            stemMutes[1] = true
                            nativeEngine.setStemLevel(1, 0.0f)
                            nativeEngine.setStemMute(1, true)
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                        Text("Strumentale", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (includeQuickEq) {
                androidx.compose.material3.HorizontalDivider(
                    modifier = Modifier.fillMaxWidth(),
                    color = scheme.outlineVariant.copy(alpha = 0.3f),
                    thickness = 1.dp,
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Equalizzatore Rapido",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    androidx.compose.material3.Switch(
                        checked = eqEnabled,
                        onCheckedChange = { eqEnabled = it },
                        modifier = Modifier.padding(start = 8.dp),
                    )
                    }
                }

                // Preset selector
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 4,
                ) {
                    eqPresets.forEachIndexed { index, preset ->
                        val isSelected = selectedEqPreset == index
                        androidx.compose.material3.FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                selectedEqPreset = index
                                val newGains = applyEqPreset(index)
                                eqGains = newGains.copyOf()
                            },
                            label = {
                                Text(preset, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            },
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Rounded.CheckCircle, "", tint = scheme.onPrimaryContainer) }
                            } else null,
                            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                containerColor = if (isSelected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                                selectedContainerColor = scheme.primaryContainer,
                            ),
                            modifier = Modifier.height(36.dp),
                        )
                    }
                }

                // 15-band EQ sliders (compact)
                if (eqEnabled) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Show 5 bands at a time with horizontal scroll
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val eqBandFreqs = intArrayOf(32, 64, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
                            eqBandFreqs.forEachIndexed { bandIndex, freq ->
                                EqBandSlider(
                                    bandIndex = bandIndex,
                                    frequency = freq,
                                    gain = eqGains[bandIndex],
                                    onGainChange = { newGain ->
                                        eqGains[bandIndex] = newGain
                                    },
                                    color = scheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Vertical fader for a single stem (Drums, Vocals, Bass, Other)
 */
@Composable
private fun StemFader(
    stemIndex: Int,
    name: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    level: Float,
    isMuted: Boolean,
    isSoloed: Boolean,
    soloMode: Boolean,
    onLevelChange: (Float) -> Unit,
    onMuteToggle: (Boolean) -> Unit,
    onSoloToggle: (Boolean) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    var currentLevel by remember { mutableStateOf(level) }
    var dragStartLevel by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Mute/Solo/Reset buttons
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    val newMute = !isMuted
                    onMuteToggle(newMute)
                    if (newMute) currentLevel = 0f
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    if (isMuted) "Mute" else "Unmute",
                    tint = if (isMuted) scheme.error else scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    val newSolo = !isSoloed
                    onSoloToggle(newSolo)
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    if (isSoloed) "Solo Active" else "Solo",
                    tint = if (isSoloed) color else scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onReset()
                    currentLevel = 1.0f
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(Icons.Rounded.Close, "Reset", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }

        // Vertical fader
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(200.dp)
                .background(
                    if (isMuted || (soloMode && !isSoloed)) {
                        scheme.surfaceContainerHighest.copy(alpha = 0.3f)
                    } else {
                        color.copy(alpha = 0.15f)
                    },
                    RoundedCornerShape(28.dp),
                )
                .clip(RoundedCornerShape(28.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { dragStartLevel = currentLevel; isDragging = true },
                        onDragEnd = { isDragging = false },
                        onDrag = { change, _ ->
                            val delta = -change.positionChange().y / 200f // Invert: drag up = increase
                            val newLevel = (dragStartLevel + delta).coerceIn(0f, 1f)
                            currentLevel = newLevel
                            onLevelChange(newLevel)
                            change.consume()
                        },
                    )
                },
        ) {
            // Fader track
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .width(32.dp)
                        .height((currentLevel * 180f).dp)
                        .background(
                            if (isMuted || (soloMode && !isSoloed)) {
                                scheme.onSurfaceVariant.copy(alpha = 0.3f)
                            } else {
                                color
                            },
                            RoundedCornerShape(16.dp),
                        )
                        .graphicsLayer {
                            // Pulsing animation when soloed
                            if (isSoloed) {
                                val pulse = (System.currentTimeMillis() % 2000) / 2000f
                                alpha = (0.7f + 0.3f * kotlin.math.sin(2.0 * kotlin.math.PI * pulse)).toFloat()
                            }
                        },
                )
                Spacer(Modifier.height(10.dp))
            }
        }

        // Level value + name
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${(currentLevel * 100).toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (isMuted || (soloMode && !isSoloed)) scheme.onSurfaceVariant.copy(alpha = 0.5f) else scheme.onSurface,
            )
            Text(
                name,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (soloMode && !isSoloed) {
                Text(
                    "MUTO (Solo)",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.error,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Compact horizontal EQ band slider
 */
@Composable
private fun EqBandSlider(
    bandIndex: Int,
    frequency: Int,
    gain: Float,
    onGainChange: (Float) -> Unit,
    color: Color,
) {
    val scheme = MaterialTheme.colorScheme
    var currentGain by remember { mutableStateOf(gain) }

    Column(
        modifier = Modifier.width(56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            if (frequency >= 1000) "${frequency / 1000}k" else "$frequency",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(120.dp)
                .background(scheme.surfaceContainerHighest, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDrag = { change, _ ->
                            val delta = -change.positionChange().y / 120f * 24f // -12dB to +12dB
                            val newGain = (currentGain + delta).coerceIn(-12f, 12f)
                            currentGain = newGain
                            onGainChange(newGain)
                            change.consume()
                        },
                    )
                },
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Gain indicator
                val gainHeight = ((currentGain + 12f) / 24f * 100f).coerceIn(0f, 100f)
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height((gainHeight / 100f * 110f).dp)
                        .background(
                            if (currentGain > 0) color else scheme.primaryContainer,
                            RoundedCornerShape(12.dp),
                        ),
                )
                Spacer(Modifier.height(10.dp))
            }
        }
        Text(
            String.format("%.1f", currentGain),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (currentGain != 0f) FontWeight.Bold else FontWeight.Normal,
            color = if (currentGain != 0f) color else scheme.onSurfaceVariant,
        )
    }
}

/**
 * Applies an EQ preset to the 15-band gains array
 */
private fun applyEqPreset(presetIndex: Int): FloatArray {
    // This is a placeholder - in real implementation, would load from AutoEQ catalog
    val presets = arrayOf(
        FloatArray(15) { 0f }, // Flat
        floatArrayOf(2f, 1f, 0f, -1f, -2f, 0f, 1f, 2f, 1f, 0f, -1f, -2f, -1f, 0f, 1f), // Rock
        floatArrayOf(1f, 2f, 1f, 0f, -1f, -1f, 0f, 1f, 2f, 1f, 0f, -1f, -1f, 0f, 1f), // Pop
        floatArrayOf(0f, 0f, 1f, 1f, 0f, -1f, -1f, 0f, 1f, 1f, 0f, 0f, -1f, -1f, 0f), // Jazz
        floatArrayOf(-2f, -1f, 0f, 1f, 1f, 1f, 0f, -1f, -1f, 0f, 1f, 1f, 1f, 0f, -1f), // Classical
        floatArrayOf(4f, 3f, 2f, 1f, 0f, -1f, -2f, -2f, -1f, 0f, 0f, 0f, 0f, 0f, 0f), // Bass Boost
        floatArrayOf(-2f, -1f, 0f, 1f, 2f, 3f, 2f, 1f, 0f, -1f, -1f, -1f, 0f, 0f, 0f), // Vocal Boost
        FloatArray(15) { 0f }, // AutoEQ Headphones - would load from catalog
    )
    return if (presetIndex < presets.size) presets[presetIndex].copyOf() else FloatArray(15) { 0f }
}