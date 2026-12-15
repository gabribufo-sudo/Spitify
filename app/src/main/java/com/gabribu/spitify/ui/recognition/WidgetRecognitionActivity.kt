package com.gabribu.spitify.ui.recognition

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModelProvider
import com.gabribu.spitify.ui.theme.SpitifyTheme
import com.gabribu.spitify.ui.theme.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class WidgetRecognitionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Check if launched from widget play button with auto-play intent
        val autoPlayShazamUrl = intent.getStringExtra("auto_play_shazam_url")
        val autoPlayTitle = intent.getStringExtra("auto_play_title")
        val autoPlayArtist = intent.getStringExtra("auto_play_artist")
        
        setContent {
            val themeViewModel: ThemeViewModel = hiltViewModel()
            val theme by themeViewModel.uiState.collectAsStateWithLifecycle()
            SpitifyTheme(theme) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        IconButton(
                            onClick = { finish() },
                            modifier = Modifier.align(Alignment.Start),
                        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Indietro") }
                        Text("Riconosci musica", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Ascolta e identifica il brano", style = MaterialTheme.typography.bodyMedium)
                        MusicRecognitionButton(
                            key = "widget_recognition", 
                            autoStart = autoPlayShazamUrl == null, // Only auto-start if not auto-playing
                        )
                    }
                }
            }
        }
        
        // Handle auto-play from widget
        if (autoPlayShazamUrl != null) {
            // Get the view model via Hilt's ViewModelProvider (default instance)
            val viewModel: MusicRecognitionViewModel = ViewModelProvider(this).get(MusicRecognitionViewModel::class.java)
            viewModel.playRecognizedSongFromUrl(autoPlayShazamUrl, autoPlayTitle ?: "", autoPlayArtist ?: "")
        }
    }
}

