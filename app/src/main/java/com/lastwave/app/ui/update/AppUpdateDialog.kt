package com.lastwave.app.ui.update

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastwave.app.data.update.AppUpdateManager
import com.lastwave.app.data.update.UpdateInfo
import com.lastwave.app.ui.theme.LocalIsDarkTheme
import com.lastwave.app.ui.theme.LocalLiquidGlassBackdrop
import com.lastwave.app.ui.theme.rememberLayerBackdrop
import com.lastwave.app.ui.theme.drawInteractiveGlass
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.highlight.Highlight
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import kotlin.math.max

@HiltViewModel
class AppUpdateDialogViewModel @Inject constructor(
    val manager: AppUpdateManager,
) : ViewModel() {
    val info = manager.updateInfo
}

/**
 * The in-app update dialog, as on desktop: opens by itself when a new release
 * is found on launch, and from Settings' "Update Ready". Update now downloads
 * and installs the APK inside the app, as in Metrolist. Hosted once at the app root.
 */
@Composable
fun AppUpdateDialogHost(viewModel: AppUpdateDialogViewModel = hiltViewModel()) {
    val info by viewModel.info.collectAsStateWithLifecycle()
    if (!info.showDialog || !info.isUpdateAvailable) return
    val context = LocalContext.current
    val manager = viewModel.manager
    AppUpdateDialog(
        info = info,
        onStartDownload = { manager.startUpdate(context) },
        onInstall = { manager.installApk(context) },
        onCancelDownload = manager::cancelDownload,
        onOpenGitHub = { manager.openReleasePage(context) },
        onClose = { skipThisVersion ->
            manager.cancelDownload()
            if (skipThisVersion) manager.dismissUpdate(info.latestVersion)
            manager.hideDialog()
        },
    )
}

/**
 * Play Protect warning dialog shown before installing APK from unknown source.
 * Displays in Crimson Liquid Glass style matching the app theme.
 */
@Composable
fun PlayProtectWarningDialog(
    onContinue: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current

    // Crimson Liquid Glass backdrop
    val warningBackdrop = rememberLayerBackdrop {
        drawCrimsonWarningBackground()
        drawContent()
    }

    // Entrance animations
    val contentFade by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(400, 100),
        label = "warningFade"
    )
    val contentSlide by animateFloatAsState(
        targetValue = 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f),
        label = "warningSlide"
    )

    androidx.compose.runtime.CompositionLocalProvider(
        LocalLiquidGlassBackdrop provides warningBackdrop,
    ) {
        Dialog(
            onDismissRequest = onCancel,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .widthIn(max = 560.dp)
                        .graphicsLayer {
                            alpha = contentFade
                            translationY = contentSlide * 30
                        },
                ) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        // Icon and title
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .graphicsLayer { alpha = 0.3f }
                                    .drawBehind {
                                        val radius = size.minDimension / 2f
                                        drawRect(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    Color(0xFFFF3B5C).copy(alpha = 0.3f),
                                                    Color(0xFF8B0000).copy(alpha = 0.1f),
                                                    Color.Transparent,
                                                ),
                                                center = Offset(size.width / 2f, size.height / 2f),
                                                radius = radius * 1.2f,
                                            ),
                                        )
                                    },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .align(Alignment.Center),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Installazione da fonte sconosciuta",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    "L'APK non proviene dal Play Store",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        // Warning message
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        buildString {
                                            append("Se Google Play Protect mostra ")
                                            append("'App bloccata' ")
                                            append("o ")
                                            append("'Sviluppatore non riconosciuto'")
                                            append(", tocca ")
                                            append("'Ulteriori dettagli' → 'Installa comunque'")
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }

                        // Additional info
                        Text(
                            "Questo è normale per le app installate fuori dal Play Store. " +
                            "L'APK è firmata con la stessa chiave delle versioni precedenti, " +
                            "quindi l'aggiornamento si installerà sopra l'app esistente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        // Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = onCancel) {
                                Text("Annulla")
                            }
                            Button(
                                onClick = {
                                    // Verify canRequestPackageInstalls before proceeding
                                    val canInstall = context.packageManager.canRequestPackageInstalls()
                                    if (canInstall) {
                                        onContinue()
                                    } else {
                                        // Open settings to allow unknown sources
                                        val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                                            .setData(android.net.Uri.parse("package:${context.packageName}"))
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        try {
                                            context.startActivity(intent)
                                        } catch (_: Exception) { }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text("Continua installazione")
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Draws the deep crimson background for the warning dialog.
 */
fun ContentDrawScope.drawCrimsonWarningBackground() {
    val width = size.width
    val height = size.height

    drawRect(
        brush = Brush.verticalGradient(
            0f to Color(0xFF1A0306),
            0.5f to Color(0xFF2D0408),
            1f to Color(0xFF1A0306),
        ),
    )

    // Subtle vignette
    drawRect(
        brush = Brush.radialGradient(
            center = Offset(width / 2f, height / 2f),
            radius = max(width, height) * 0.8f,
            colors = listOf(
                Color.Transparent,
                Color.Black.copy(alpha = 0.3f),
                Color.Black.copy(alpha = 0.5f),
            ),
        ),
    )
}

@Composable
private fun AppUpdateDialog(
    info: UpdateInfo,
    onStartDownload: () -> Unit,
    onInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenGitHub: () -> Unit,
    onClose: (skipThisVersion: Boolean) -> Unit,
) {
    var skipThisVersion by rememberSaveable { mutableStateOf(false) }
    var showPlayProtectWarning by remember { mutableStateOf(false) }

    // Handle the update action - show Play Protect warning first
    val handleUpdate = {
        if (info.readyToInstall) {
            showPlayProtectWarning = true
        } else {
            onStartDownload()
        }
    }

    Dialog(
        onDismissRequest = { onClose(skipThisVersion) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                // Phone width, or a comfortable dialog width on tablets.
                .widthIn(max = 560.dp),
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Update arrived", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            buildString {
                                append("v${info.latestVersion}")
                                if (info.currentVersion.isNotBlank()) append("  •  you have v${info.currentVersion}")
                                formatReleaseDate(info.publishedAt)?.let { append("  •  $it") }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (info.releaseTitle.isNotBlank() && !info.releaseTitle.contains(info.latestVersion)) {
                    Text(info.releaseTitle, style = MaterialTheme.typography.titleSmall)
                }

                val linkColor = MaterialTheme.colorScheme.primary
                val notes = remember(info.releaseNotes, linkColor) {
                    releaseNotesText(info.releaseNotes.ifBlank { "No release notes were published for this version." }, linkColor)
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        notes,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .heightIn(max = 340.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    )
                }

                info.downloadFileName?.let { name ->
                    Text(
                        if (info.downloadSizeBytes > 0) "$name  •  ${formatBytes(info.downloadSizeBytes)}" else name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                info.downloadProgress?.let { progress ->
                    LinearWavyProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                }
                info.installError?.let { error ->
                    Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = skipThisVersion, onCheckedChange = { skipThisVersion = it })
                    Text("Don't show again for this version", style = MaterialTheme.typography.bodyMedium)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onOpenGitHub) { Text("GitHub") }
                    TextButton(onClick = { onClose(skipThisVersion) }) { Text("Remind me later") }
                    val downloading = info.downloadProgress != null
                    Button(
                        onClick = if (downloading) onCancelDownload else handleUpdate,
                        enabled = !info.isInstalling,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(
                            when {
                                downloading -> "Cancel ${info.downloadProgress}%"
                                info.isInstalling -> "Installing…"
                                info.readyToInstall -> "Install"
                                else -> "Update now"
                            },
                        )
                    }
                }
            }
        }
    }

    // Show Play Protect warning dialog on top
    if (showPlayProtectWarning) {
        PlayProtectWarningDialog(
            onContinue = {
                showPlayProtectWarning = false
                onInstall()
            },
            onCancel = { showPlayProtectWarning = false },
        )
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

private fun formatReleaseDate(isoInstant: String): String? = runCatching {
    Instant.parse(isoInstant)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}.getOrNull()
