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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.material.icons.rounded.Check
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
 * Spitify Login Screen � Original structure restored with Crimson/Ruby red palette.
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
    onSignInWithSpitify: (String) -> Unit = {},
    onContinueAsGuest: () -> Unit,
    onRestoreBackupAndSignIn: ((String) -> Unit)? = null,
    onCompleteOnboarding: () -> Unit = {},
    onDismissError: (() -> Unit)? = null,
    errorMessage: String? = null,
    isBusy: Boolean = false,
    onOpenDownloads: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current

    // -- Crimson Liquid Glass backdrop source --
    val redGlassBackdrop = rememberLayerBackdrop {
        drawCrimsonBackground()
        drawContent()
    }

    // -- Simple entrance animations --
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

    // -- Error handling --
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

    var showConnectDialog by remember { mutableStateOf(false) }
    var pendingLoginAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    if (showConnectDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showConnectDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Connetti altri account",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Sincronizza in modo sicuro metadati e token OAuth crittografati (nessuna password in chiaro) al profilo cloud Spitify per playlist e libreria.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    // 1. YouTube Music
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("YouTube Music", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Auto sync playlist & library to Spitify profile", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    // 2. Spotify
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Spotify", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Import playlists & canvas metadata", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    // 3. ListenBrainz
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("ListenBrainz", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Scrobble & listen stats sync", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConnectDialog = false
                        onCompleteOnboarding()
                        pendingLoginAction?.invoke()
                        pendingLoginAction = null
                    },
                    shape = CircleShape,
                ) {
                    Text("Continua", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showConnectDialog = false
                        onCompleteOnboarding()
                        pendingLoginAction?.invoke()
                        pendingLoginAction = null
                    },
                ) {
                    Text("Salta per ora")
                }
            },
        )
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
                        // -- Spitify Logo with Crimson Glow --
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

                        // -- App Title --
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

                        // -- Tagline --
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

                        // -- Primary Button: Accedi con Spitify --
                        LiquidGlassLoginButton(
                            onClick = {
                                onCompleteOnboarding()
                                onSignInWithSpitify("Spitify User")
                                pendingLoginAction = { /* Instant local login complete */ }
                                showConnectDialog = true
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(bottom = 12.dp),
                            icon = Icons.Rounded.PlayCircle,
                            text = "Accedi con Spitify",
                            isPrimary = true,
                        )

                        // -- Secondary Button: Crea account --
                        LiquidGlassLoginButton(
                            onClick = {
                                onCompleteOnboarding()
                                onSignInWithSpitify("Crea account")
                                pendingLoginAction = { /* Instant local login complete */ }
                                showConnectDialog = true
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(bottom = 12.dp),
                            icon = Icons.Rounded.PersonOutline,
                            text = "Crea account",
                            isPrimary = false,
                            isTonal = true,
                        )

                        // -- Secondary Button: Continue as Guest --
                        LiquidGlassLoginButton(
                            onClick = {
                                onCompleteOnboarding()
                                onContinueAsGuest()
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(bottom = 12.dp),
                            icon = Icons.Rounded.PersonOutline,
                            text = stringResource(R.string.login_guest),
                            isPrimary = false,
                        )

                        // -- Guest description --
                        androidx.compose.material3.Text(
                            text = stringResource(R.string.login_guest_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentFade * 0.7f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                        )

                        // -- Restore Backup Button --
                        if (onRestoreBackupAndSignIn != null) {
                            LiquidGlassLoginButton(
                                onClick = {
                                    onCompleteOnboarding()
                                    restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .padding(bottom = 8.dp),
                                icon = Icons.Rounded.CloudDownload,
                                text = stringResource(R.string.login_restore),
                                isPrimary = false,
                                isTonal = true,
                            )
                        }

                        // -- Downloads link --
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

                        // -- Error display --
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
 * Custom button with flat, rounded pill aesthetic.
 * - Primary: Solid filled crimson without white borders.
 * - Secondary/Tonal: Dark surface without shiny borders.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiquidGlassLoginButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector,
    text: String,
    isPrimary: Boolean = true,
    isTonal: Boolean = false,
) {
    val buttonColors = if (isPrimary) {
        ButtonDefaults.buttonColors(
            containerColor = androidx.compose.ui.graphics.Color(0xFFFA586A).copy(alpha = if (enabled) 1f else 0.45f),
            contentColor = androidx.compose.ui.graphics.Color.White,
        )
    } else if (isTonal) {
        ButtonDefaults.filledTonalButtonColors(
            containerColor = androidx.compose.ui.graphics.Color(0xFF2C2C2C).copy(alpha = if (enabled) 0.9f else 0.3f),
            contentColor = androidx.compose.ui.graphics.Color.White,
        )
    } else {
        ButtonDefaults.buttonColors(
            containerColor = androidx.compose.ui.graphics.Color(0xFF1E1E1E).copy(alpha = if (enabled) 0.6f else 0.3f),
            contentColor = androidx.compose.ui.graphics.Color.White,
        )
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        colors = buttonColors,
        shape = androidx.compose.foundation.shape.CircleShape,
        modifier = modifier,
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



