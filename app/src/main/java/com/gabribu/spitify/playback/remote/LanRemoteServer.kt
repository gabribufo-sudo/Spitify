package com.gabribu.spitify.playback.remote

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import com.gabribu.spitify.playback.MusicPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LanRemoteServer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicPlayer: MusicPlayer,
    private val appScope: CoroutineScope,
) {
    companion object {
        private const val TAG = "LanRemoteServer"
        private const val DEFAULT_PORT = 8765
    }

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning

    private val _serverAddress = MutableStateFlow<String?>(null)
    val serverAddress: StateFlow<String?> = _serverAddress

    private var serverJob: Job? = null
    private var serverSocket: ServerSocket? = null

    fun start() {
        if (_isRunning.value) return
        serverJob = appScope.launch(Dispatchers.IO) {
            runServer()
        }
        _isRunning.value = true
        updateAddress()
        Log.i(TAG, "LAN Remote Server started on port $DEFAULT_PORT")
    }

    fun stop() {
        serverJob?.cancel()
        serverJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
        _isRunning.value = false
        _serverAddress.value = null
        Log.i(TAG, "LAN Remote Server stopped")
    }

    private fun runServer() {
        try {
            serverSocket = ServerSocket(DEFAULT_PORT)
            serverSocket?.setReuseAddress(true)
            val executor = Executors.newCachedThreadPool()

            while (!Thread.currentThread().isInterrupted) {
                val clientSocket = serverSocket?.accept() ?: break
                executor.execute { handleClient(clientSocket) }
            }
        } catch (e: Exception) {
            if (!Thread.currentThread().isInterrupted) {
                Log.e(TAG, "Server error", e)
            }
        } finally {
            try {
                serverSocket?.close()
            } catch (_: Exception) {}
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.setSoTimeout(5000)
            val input = s.getInputStream()
            val output = s.getOutputStream()

            val request = StringBuilder()
            val buffer = ByteArray(1024)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } > 0) {
                request.append(String(buffer, 0, bytesRead))
                if (request.toString().contains("\r\n\r\n")) break
            }

            val requestStr = request.toString()
            val response = handleRequest(requestStr)
            output.write(response.toByteArray())
            output.flush()
        }
    }

    private fun handleRequest(request: String): String {
        val lines = request.lines().toList()
        if (lines.isEmpty()) return httpResponse(400, "Bad Request")

        val firstLine = lines[0]
        val parts = firstLine.split(" ")
        if (parts.size < 3) return httpResponse(400, "Bad Request")

        val method = parts[0]
        val path = parts[1]

        return when {
            method == "GET" && path == "/api/status" -> getStatus()
            method == "POST" && path == "/api/play" -> playPause()
            method == "POST" && path == "/api/next" -> nextTrack()
            method == "POST" && path == "/api/previous" -> previousTrack()
            method == "POST" && path == "/api/volume" -> setVolume(request)
            method == "GET" && path == "/api/queue" -> getQueue()
            else -> httpResponse(404, "Not Found")
        }
    }

    private fun getStatus(): String {
        val state = musicPlayer.state.value
        val currentTrack = state.current
        val json = """
            {
                "playing": ${state.isPlaying},
                "title": "${currentTrack?.title?.replace("\"", "\\\"") ?: ""}",
                "artist": "${currentTrack?.artist?.replace("\"", "\\\"") ?: ""}",
                "album": "${currentTrack?.album?.replace("\"", "\\\"") ?: ""}",
                "duration": ${state.durationMs},
                "position": ${state.positionMs},
                "volume": ${state.appVolume},
                "shuffle": ${state.shuffleEnabled},
                "repeat": ${state.repeatMode}
            }
        """.trimIndent()
        return httpResponse(200, json, "application/json")
    }

    private fun playPause(): String {
        val state = musicPlayer.state.value
        if (state.isPlaying) musicPlayer.pause() else musicPlayer.resume()
        return httpResponse(200, "OK")
    }

    private fun nextTrack(): String {
        musicPlayer.next()
        return httpResponse(200, "OK")
    }

    private fun previousTrack(): String {
        musicPlayer.previous()
        return httpResponse(200, "OK")
    }

    private fun setVolume(request: String): String {
        val body = request.substringAfterLast("\r\n\r\n")
        val volumeStr = body.substringAfter("volume=").split("&")[0]
        val volume = volumeStr.toFloatOrNull() ?: return httpResponse(400, "Invalid volume")
        musicPlayer.setAppVolume(volume.coerceIn(0f, 1f))
        return httpResponse(200, "OK")
    }

    private fun getQueue(): String {
        val state = musicPlayer.state.value
        val queue = state.queue.map { track ->
            """{"title": "${track.title?.replace("\"", "\\\"") ?: ""}", "artist": "${track.artist?.replace("\"", "\\\"") ?: ""}"}"""
        }.joinToString(",")
        val json = """{"queue": [$queue]}"""
        return httpResponse(200, json, "application/json")
    }

    private fun httpResponse(code: Int, body: String, contentType: String = "text/plain"): String {
        val statusLine = "HTTP/1.1 $code ${when (code) { 200 -> "OK"; 400 -> "Bad Request"; 404 -> "Not Found"; else -> "Error" }}"
        return "$statusLine\r\nContent-Type: $contentType\r\nContent-Length: ${body.length}\r\n\r\n$body"
    }

    private fun updateAddress() {
        val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ipAddress = wifiManager.connectionInfo.ipAddress
        if (ipAddress != 0) {
            val ip = InetAddress.getByName(ipAddress.toString())
            _serverAddress.value = "http://${ip.hostAddress}:$DEFAULT_PORT"
        }
    }
}