package com.lastwave.app.ui.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lastwave.app.R
import com.lastwave.app.ui.common.adaptiveContentWidth
import com.lastwave.app.ui.theme.LocalIsDarkTheme
import com.lastwave.app.ui.theme.LocalLiquidGlassBackdrop
import com.lastwave.app.ui.theme.LiquidGlassContainer
import com.lastwave.app.ui.theme.rememberLayerBackdrop
import com.lastwave.app.ui.theme.drawInteractiveGlass
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.derivedStateOf

/**
 * Spitify Red & Liquid Glass Onboarding Screen.
 *
 * First launch shows a stunning welcome with:
 *  - Deep crimson/ruby gradient background (#0D0406 → #2B080E → #4A0D16) with animated radial glows
 *  - Official Spitify icon with soft red aura and spring physics entrance
 *  - Liquid Glass translucent buttons with thin red-white luminous borders
 *  - Material 3 Expressive typography and spacing
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoginScreen(
    onLoginWithYouTube: () -> Unit,
    onContinueAsGuest: () -> Unit,
    onRestoreBackupAndSignIn: ((String) -> Unit)? = null,
    onDismissError: (() -> Unit)? = null,
    errorMessage: String? = null,
    isBusy: Boolean = false,
    onOpenDownloads: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current

    // ── Red Liquid Glass backdrop source ──
    val redGlassBackdrop = rememberLayerBackdrop {
        // Deep crimson background with animated radial glows
        drawRedLiquidGlassBackground()
        drawContent()
    }

    // ── Entrance animations ──
    val logoScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 200f),
        label = "logoScale"
    )
    val logoGlowAlpha by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 150f),
        label = "logoGlowAlpha"
    )
    val contentFade by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(800, 300),
        label = "contentFade"
    )
    val contentSlide by animateFloatAsState(
        targetValue = 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f),
        label = "contentSlide"
    )
    // Staggered button animations using delayed spring
    val buttonStagger = (0..2).map { index ->
        animateFloatAsState(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.75f, stiffness = 250f),
            label = "buttonStagger$index"
        )
    }

    // ── Error handling ──
    var restoreReadError by remember {
        mutableStateOf(
            if (com.lastwave.app.di.DataStoreModule.consumePrefsReset()) context.getString(R.string.login_prefs_reset) else null,
        )
    }
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null && onRestoreBackupAndSignIn != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read this backup")
            }
            content.onSuccess {
                restoreReadError = null
                onRestoreBackupAndSignIn(it)
            }.onFailure {
                restoreReadError = it.message ?: "Could not read this backup"
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        content = { padding ->
            // Provide the red liquid glass backdrop for this screen
            androidx.compose.runtime.CompositionLocalProvider(
                LocalLiquidGlassBackdrop provides redGlassBackdrop,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .adaptiveContentWidth(maxWidth = 480.dp)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(padding)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        // ── Spitify Logo with Red Aura ──
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    scaleX = logoScale
                                    scaleY = logoScale
                                    alpha = contentFade
                                }
                                .padding(bottom = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            // Soft red radial glow behind logo
                            Box(
                                modifier = Modifier
                                    .size(120.dp)
                                    .graphicsLayer {
                                        alpha = logoGlowAlpha * 0.35f
                                    }
                                    .drawBehind {
                                        val radius = size.minDimension / 2f
                                        drawRect(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    Color.Red.copy(alpha = 0.25f),
                                                    Color(0xFF8B0000).copy(alpha = 0.12f),
                                                    Color.Transparent,
                                                ),
                                                center = Offset(size.width / 2f, size.height / 2f),
                                                radius = radius * 1.3f,
                                            ),
                                        )
                                    },
                            )

                            // Logo container with Liquid Glass effect
                            LiquidGlassContainer(
                                backdrop = redGlassBackdrop,
                                modifier = Modifier.size(88.dp),
                                shape = RoundedCornerShape(28.dp),
                                interactive = false,
                                highlight = Highlight(width = 1.dp),
                            ) {
                                androidx.compose.foundation.Image(
                                    painter = painterResource(R.drawable.ic_launcher_foreground),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        // ── App Title ──
                        androidx.compose.material3.Text(
                            text = stringResource(R.string.set_about_title),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = contentFade),
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationY = contentSlide * 20
                                    alpha = contentFade
                                }
                                .padding(bottom = 4.dp),
                        )

                        // ── Tagline ──
                        androidx.compose.material3.Text(
                            text = stringResource(R.string.login_tagline),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentFade * 0.85f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationY = contentSlide * 20
                                    alpha = contentFade
                                }
                                .padding(bottom = 32.dp),
                        )

                        // ── Primary Button: Login with YouTube Music ──
                        RedLiquidGlassButton(
                            onClick = onLoginWithYouTube,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .graphicsLayer {
                                    scaleX = buttonStagger[0].value
                                    scaleY = buttonStagger[0].value
                                    alpha = contentFade * buttonStagger[0].value
                                    translationY = (1f - buttonStagger[0].value) * 30
                                }
                                .padding(bottom = 12.dp),
                            icon = Icons.Rounded.PlayCircle,
                            text = stringResource(R.string.login_yt),
                            isPrimary = true,
                        )

                        // ── Secondary Button: Continue as Guest ──
                        RedLiquidGlassButton(
                            onClick = onContinueAsGuest,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .graphicsLayer {
                                    scaleX = buttonStagger[1].value
                                    scaleY = buttonStagger[1].value
                                    alpha = contentFade * buttonStagger[1].value
                                    translationY = (1f - buttonStagger[1].value) * 30
                                }
                                .padding(bottom = 12.dp),
                            icon = Icons.Rounded.PersonOutline,
                            text = stringResource(R.string.login_guest),
                            isPrimary = false,
                        )

                        // ── Guest description ──
                        androidx.compose.material3.Text(
                            text = stringResource(R.string.login_guest_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentFade * 0.7f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { alpha = contentFade }
                                .padding(bottom = 16.dp),
                        )

                        // ── Restore Backup Button ──
                        if (onRestoreBackupAndSignIn != null) {
                            RedLiquidGlassButton(
                                onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .graphicsLayer {
                                        scaleX = buttonStagger[2].value
                                        scaleY = buttonStagger[2].value
                                        alpha = contentFade * buttonStagger[2].value
                                        translationY = (1f - buttonStagger[2].value) * 30
                                    }
                                    .padding(bottom = 8.dp),
                                icon = Icons.Rounded.CloudDownload,
                                text = stringResource(R.string.login_restore),
                                isPrimary = false,
                                isTonal = true,
                            )
                        }

                        // ── Downloads link ──
                        if (onOpenDownloads != null) {
                            androidx.compose.material3.TextButton(
                                onClick = onOpenDownloads,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { alpha = contentFade }
                                    .padding(top = 8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                                Text(stringResource(R.string.login_downloads))
                            }
                        }

                        // ── Error display ──
                        val visibleError = errorMessage ?: restoreReadError
                        if (visibleError != null) {
                            androidx.compose.material3.Text(
                                text = visibleError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error.copy(alpha = contentFade),
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 16.dp, bottom = 4.dp)
                                    .graphicsLayer { alpha = contentFade },
                            )
                            if (onDismissError != null) {
                                androidx.compose.material3.TextButton(
                                    onClick = {
                                        restoreReadError = null
                                        onDismissError()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer { alpha = contentFade },
                                ) { Text(stringResource(R.string.gen_dismiss)) }
                            }
                        }
                    }
                }
            }
        },
    )
}

/**
 * Custom button with Red Liquid Glass aesthetic.
 * - Primary: Filled crimson with luminous red-white border
 * - Secondary: Outlined with red-white border and frosted glass fill
 * - Tonal: Subtle filled variant for tertiary actions
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RedLiquidGlassButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector,
    text: String,
    isPrimary: Boolean = true,
    isTonal: Boolean = false,
) {
    val isDark = LocalIsDarkTheme.current
    val backdrop = LocalLiquidGlassBackdrop.current

    // Glass surface for the button
    val glassSurface = if (backdrop != null && com.lastwave.app.ui.theme.isLiquidGlassBackdropSupported()) {
        Modifier
            .drawInteractiveGlass(
                isDark = isDark,
                backdrop = backdrop,
                luminanceAnimation = if (isPrimary) 0.8f else 0.4f,
                shape = RoundedCornerShape(16.dp),
                interaction = null, // Simplified - no press animation for now
                highlight = Highlight(width = 1.5.dp),
                blurScale = if (isPrimary) 0.85f else 1.1f,
                minScrim = if (isPrimary) 0.25f else 0.15f,
                maxScrim = if (isPrimary) 0.55f else 0.35f,
            )
    } else {
        Modifier
    }

    val buttonColors = if (isPrimary) {
        ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.45f),
            contentColor = MaterialTheme.colorScheme.onPrimary,
        )
    } else if (isTonal) {
        ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (enabled) 0.9f else 0.3f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    } else {
        ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (enabled) 0.1f else 0.05f),
            contentColor = MaterialTheme.colorScheme.primary,
        )
    }

    // Custom border for outlined variant
    val border = if (!isPrimary && !isTonal) {
        androidx.compose.foundation.BorderStroke(
            width = 1.5.dp,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    Color.White.copy(alpha = 0.4f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                ),
            ),
        )
    } else null

    Button(
        onClick = onClick,
        enabled = enabled,
        colors = buttonColors,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.then(glassSurface),
        border = border,
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(24.dp)
                    .padding(end = 10.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            )
        }
    }
}

/**
 * Draws the deep crimson background with animated radial red glows.
 */
fun ContentDrawScope.drawRedLiquidGlassBackground() {
    val width = size.width
    val height = size.height

    // Base deep dark crimson gradient (#0D0406 → #2B080E → #4A0D16)
    drawRect(
        brush = Brush.verticalGradient(
            0f to Color(0xFF0D0406),      // Deepest crimson black
            0.35f to Color(0xFF2B080E),   // Dark ruby
            0.7f to Color(0xFF4A0D16),    // Deep crimson
            1f to Color(0xFF2B080E),      // Back to dark ruby
        ),
    )

    // Animated radial glow 1 - top left
    val time1 = (android.os.SystemClock.elapsedRealtime() % 8000) / 8000f
    val glow1Radius = lerp(width * 0.35f, width * 0.55f, (1f + kotlin.math.cos(time1 * 6.28f)) / 2f)
    drawRect(
        brush = Brush.radialGradient(
            center = Offset(width * 0.15f, height * 0.2f),
            radius = glow1Radius,
            colors = listOf(
                Color(0xFF8B0000).copy(alpha = 0.18f),
                Color(0xFFB22222).copy(alpha = 0.08f),
                Color.Transparent,
            ),
        ),
        blendMode = androidx.compose.ui.graphics.BlendMode.Plus,
    )

    // Animated radial glow 2 - center right
    val time2 = ((android.os.SystemClock.elapsedRealtime() + 3000) % 10000) / 10000f
    val glow2Radius = lerp(width * 0.3f, width * 0.5f, (1f + kotlin.math.sin(time2 * 6.28f)) / 2f)
    drawRect(
        brush = Brush.radialGradient(
            center = Offset(width * 0.85f, height * 0.55f),
            radius = glow2Radius,
            colors = listOf(
                Color(0xFFDC143C).copy(alpha = 0.15f),
                Color(0xFF8B0000).copy(alpha = 0.06f),
                Color.Transparent,
            ),
        ),
        blendMode = androidx.compose.ui.graphics.BlendMode.Plus,
    )

    // Animated radial glow 3 - bottom center
    val time3 = ((android.os.SystemClock.elapsedRealtime() + 5000) % 12000) / 12000f
    val glow3Radius = lerp(width * 0.4f, width * 0.6f, (1f + kotlin.math.cos(time3 * 6.28f * 0.7f)) / 2f)
    drawRect(
        brush = Brush.radialGradient(
            center = Offset(width * 0.5f, height * 0.9f),
            radius = glow3Radius,
            colors = listOf(
                Color(0xFFFF2400).copy(alpha = 0.1f),
                Color(0xFF8B0000).copy(alpha = 0.04f),
                Color.Transparent,
            ),
        ),
        blendMode = androidx.compose.ui.graphics.BlendMode.Plus,
    )

    // Subtle vignette
    drawRect(
        brush = Brush.radialGradient(
            center = Offset(width / 2f, height / 2f),
            radius = kotlin.math.max(width, height) * 0.75f,
            colors = listOf(
                Color.Transparent,
                Color.Black.copy(alpha = 0.25f),
                Color.Black.copy(alpha = 0.45f),
            ),
        ),
    )
}

private fun lerp(start: Float, end: Float, fraction: Float): Float = start + (end - start) * fraction