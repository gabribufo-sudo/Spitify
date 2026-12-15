package com.gabribu.spitify.ui.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.spitify.data.generate.GenresRepository
import com.gabribu.spitify.data.repository.LocalStatsRepository
import com.gabribu.spitify.util.FileExportHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class WrappedState(
    val loading: Boolean = true,
    val minutes: Long = 0L,
    val artists: List<Pair<String, Long>> = emptyList(),
    val tracks: List<Pair<String, String>> = emptyList(),
    val topGenre: String = "Non disponibile nei dati salvati",
)

@HiltViewModel
class SpitifyWrappedViewModel @Inject constructor(
    private val localStats: LocalStatsRepository,
    private val genres: GenresRepository,
    private val fileExport: FileExportHelper,
) : ViewModel() {
    private val _state = MutableStateFlow(WrappedState())
    internal val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val local = withContext(Dispatchers.IO) { localStats.load() }
            val genre = runCatching {
                withContext(Dispatchers.IO) { genres.fetchGenreStats("overall").firstOrNull()?.name }
            }.getOrNull()
            _state.value = WrappedState(
                loading = false,
                minutes = local.knownListeningMs / 60_000L,
                artists = local.topArtists.take(5).map { it.name to it.playCount },
                tracks = local.topTracks.take(5).map { it.name to it.artist },
                topGenre = genre ?: "Non disponibile nei dati salvati",
            )
        }
    }

    fun share(context: Context) {
        val snapshot = _state.value
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.Default) {
                val image = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(image)
                canvas.drawColor(android.graphics.Color.rgb(18, 19, 28))
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.color = android.graphics.Color.rgb(158, 132, 255)
                paint.textSize = 58f
                paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                canvas.drawText("SPITIFY WRAPPED", 72f, 130f, paint)
                paint.color = android.graphics.Color.WHITE
                paint.textSize = 90f
                canvas.drawText("${snapshot.minutes}", 72f, 285f, paint)
                paint.textSize = 30f
                paint.color = android.graphics.Color.LTGRAY
                canvas.drawText("MINUTI ASCOLTATI", 76f, 335f, paint)
                paint.color = android.graphics.Color.WHITE
                paint.textSize = 38f
                var y = 445f
                canvas.drawText("TOP ARTISTI", 72f, y, paint)
                y += 58f
                snapshot.artists.forEachIndexed { i, item ->
                    paint.textSize = 30f
                    canvas.drawText("${i + 1}. ${item.first}", 84f, y, paint)
                    y += 48f
                }
                y += 24f
                paint.textSize = 38f
                canvas.drawText("TOP BRANI", 72f, y, paint)
                y += 58f
                snapshot.tracks.forEachIndexed { i, item ->
                    paint.textSize = 28f
                    canvas.drawText("${i + 1}. ${item.first}", 84f, y, paint)
                    paint.textSize = 22f
                    paint.color = android.graphics.Color.LTGRAY
                    canvas.drawText(item.second, 108f, y + 28f, paint)
                    paint.color = android.graphics.Color.WHITE
                    y += 68f
                }
                paint.textSize = 30f
                canvas.drawText("GENERE TOP  Â·  ${snapshot.topGenre}", 72f, 1250f, paint)
                image
            }
            fileExport.shareImage(context, bitmap, "Spitify_Wrapped")
        }
    }
}

@Composable
fun SpitifyWrappedScreen(
    onBack: () -> Unit,
    viewModel: SpitifyWrappedViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.statusBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Indietro") }
                    Text("Spitify Wrapped", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { viewModel.share(context) }, enabled = !state.loading) {
                        Icon(Icons.Rounded.Share, "Condividi Card")
                    }
                }
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Calcolo dei tuoi ascolti localiâ€¦")
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Surface(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("IL TUO ANNO IN MUSICA", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(state.minutes.toString(), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
                            Text("minuti ascoltati", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text("Genere top Â· ${state.topGenre}", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                item { RankBlock("Top 5 artisti", state.artists.map { "${it.first} Â· ${it.second} ascolti" }) }
                item { RankBlock("Top 5 brani", state.tracks.map { "${it.first} â€” ${it.second}" }) }
                item {
                    Button(onClick = { viewModel.share(context) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Share, null)
                        Text("  Condividi Card")
                    }
                }
            }
        }
    }
}

@Composable
private fun RankBlock(title: String, rows: List<String>) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (rows.isEmpty()) Text("Nessun ascolto registrato localmente", color = MaterialTheme.colorScheme.onSurfaceVariant)
            rows.forEachIndexed { index, row -> Text("${index + 1}.  $row", style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

