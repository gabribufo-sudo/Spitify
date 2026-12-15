package com.gabribu.spitify.ui.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.gabribu.spitify.R
import com.gabribu.spitify.ui.common.adaptiveContentWidth
import com.gabribu.spitify.ui.theme.LocalIsDarkTheme
import com.gabribu.spitify.ui.theme.LocalLiquidGlassBackdrop
import com.gabribu.spitify.ui.theme.LiquidGlassContainer
import com.gabribu.spitify.ui.theme.rememberLayerBackdrop
import com.gabribu.spitify.ui.theme.drawInteractiveGlass
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.derivedStateOf
import kotlin.math.abs

/**
 * Spitify Login Screen â€” Original structure restored with Crimson/Ruby red palette.
 *
 * Classic login layout:
 *  - Deep crimson gradient background
 *  - App logo with subtle red glow
 *  - App title and tagline
 *  - Primary: Login with YouTube Music
 *  - Secondary: Continue as Guest
 *  - Tertiary: Restore backup (optional)
 *  - Link: Open Offline Downloads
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

    // â”€â”€ Crimson Liquid Glass backdrop source â”€â”€
    val redGlassBackdrop = rememberLayerBackdrop {
        drawCrimsonBackground()
        drawContent()
    }

    // â”€â”€ Simple entrance animations â”€â”€
    val logoScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 200f),
        label = "logoScale"
    )
    val contentFade by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(600, 200),
        label = "contentFade"
    )
    val contentSlide by animateFloatAsState(
        targetValue = 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f),
        label = "contentSlide"
    )
    val buttonStagger = (0..2).map { index ->
        remember { Animatable(0f) }
    }
    // Apply staggered delays via LaunchedEffect
    LaunchedEffect(Unit) {
        buttonStagger.forEachIndexed { idx, anim ->
            delay(idx * 100L)
            anim.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 250f))
        }
    }

    // â”€â”€ Error handling â”€â”€
    var restoreReadError by remember {
        mutableStateOf(
            if (com.gabribu.spitify.di.DataStoreModule.consumePrefsReset()) context.getString(R.string.login_prefs_reset) else null,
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
                        // â”€â”€ Spitify Logo with Crimson Glow â”€â”€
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
                            // Soft crimson radial glow behind logo
                            Box(
                                modifier = Modifier
                                    .size(120.dp)
                                    .graphicsLayer { alpha = 0.3f }
                                    .drawBehind {
                                        val radius = size.minDimension / 2f
                                        drawRect(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    Color(0xFFFF3B5C).copy(alpha = 0.25f),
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

                        // â”€â”€ App Title â”€â”€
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

                        // â”€â”€ Tagline â”€â”€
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

                        // â”€â”€ Primary Button: Login with YouTube Music â”€â”€
                        CrimsonLiquidGlassButton(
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

                        // â”€â”€ Secondary Button: Continue as Guest â”€â”€
                        CrimsonLiquidGlassButton(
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

                        // â”€â”€ Guest description â”€â”€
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

                        // â”€â”€ Restore Backup Button â”€â”€
                        if (onRestoreBackupAndSignIn != null) {
                            CrimsonLiquidGlassButton(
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

                        // â”€â”€ Downloads link â”€â”€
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

                        // â”€â”€ Error display â”€â”€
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
 * Custom button with Crimson Liquid Glass aesthetic.
 * - Primary: Filled crimson with luminous red-white border
 * - Secondary: Outlined with red-white border and frosted glass fill
 * - Tonal: Subtle filled variant for tertiary actions
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CrimsonLiquidGlassButton(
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
    val glassSurface = if (backdrop != null && com.gabribu.spitify.ui.theme.isLiquidGlassBackdropSupported()) {
        Modifier
            .drawInteractiveGlass(
                isDark = isDark,
                backdrop = backdrop,
                luminanceAnimation = if (isPrimary) 0.8f else 0.4f,
                shape = RoundedCornerShape(16.dp),
                interaction = null,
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
 * Draws the deep crimson background with subtle radial red glows.
 */
fun ContentDrawScope.drawCrimsonBackground() {
    val width = size.width
    val height = size.height

    // Base deep dark crimson gradient
    drawRect(
        brush = Brush.verticalGradient(
            0f to Color(0xFF1A0306),      // Deepest crimson black
            0.35f to Color(0xFF2D0408),   // Dark ruby
            0.7f to Color(0xFF3D060C),    // Deep crimson
            1f to Color(0xFF2D0408),      // Back to dark ruby
        ),
    )

    // Subtle radial glow 1 - top left
    val time1 = (android.os.SystemClock.elapsedRealtime() % 10000) / 10000f
    val glow1Radius = width * 0.4f + abs(width * 0.15f * kotlin.math.cos(time1 * 6.28f))
    drawRect(
        brush = Brush.radialGradient(
            center = Offset(width * 0.15f, height * 0.2f),
            radius = glow1Radius,
            colors = listOf(
                Color(0xFF8B0000).copy(alpha = 0.12f),
                Color(0xFFB22222).copy(alpha = 0.05f),
                Color.Transparent,
            ),
        ),
        blendMode = androidx.compose.ui.graphics.BlendMode.Plus,
    )

    // Subtle radial glow 2 - center right
    val time2 = ((android.os.SystemClock.elapsedRealtime() + 4000) % 12000) / 12000f
    val glow2Radius = width * 0.35f + abs(width * 0.12f * kotlin.math.sin(time2 * 6.28f))
    drawRect(
        brush = Brush.radialGradient(
            center = Offset(width * 0.85f, height * 0.55f),
            radius = glow2Radius,
            colors = listOf(
                Color(0xFFDC143C).copy(alpha = 0.1f),
                Color(0xFF8B0000).copy(alpha = 0.04f),
                Color.Transparent,
            ),
        ),
        blendMode = androidx.compose.ui.graphics.BlendMode.Plus,
    )

    // Subtle radial glow 3 - bottom center
    val time3 = ((android.os.SystemClock.elapsedRealtime() + 6000) % 14000) / 14000f
    val glow3Radius = width * 0.4f + abs(width * 0.15f * kotlin.math.cos(time3 * 6.28f * 0.7f))
    drawRect(
        brush = Brush.radialGradient(
            center = Offset(width * 0.5f, height * 0.9f),
            radius = glow3Radius,
            colors = listOf(
                Color(0xFFFF2400).copy(alpha = 0.08f),
                Color(0xFF8B0000).copy(alpha = 0.03f),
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
                Color.Black.copy(alpha = 0.2f),
                Color.Black.copy(alpha = 0.4f),
            ),
        ),
    )
}


