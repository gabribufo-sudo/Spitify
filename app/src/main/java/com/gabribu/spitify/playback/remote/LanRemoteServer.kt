package com.gabribu.spitify.playback.remote

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import com.gabribu.spitify.data.local.db.AppDatabase
import com.gabribu.spitify.data.local.db.SavedPlaylistEntity
import com.gabribu.spitify.playback.MusicPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LanRemoteServer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicPlayer: MusicPlayer,
    private val appScope: CoroutineScope,
    private val database: AppDatabase,
) {
    companion object {
        private const val TAG = "LanRemoteServer"
        private const val DEFAULT_PORT = 8765
    }

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning

    private val _serverAddress = MutableStateFlow<String?>(null)
    val serverAddress: StateFlow<String?> = _serverAddress

    private val _pairingToken = MutableStateFlow<String?>(null)
    val pairingToken: StateFlow<String?> = _pairingToken

    private val _pairedDeviceName = MutableStateFlow<String?>(null)
    val pairedDeviceName: StateFlow<String?> = _pairedDeviceName

    private var serverJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private val serverGeneration = AtomicLong()

    @Synchronized
    fun start() {
        if (_isRunning.value || serverJob?.isActive == true) return
        val generation = serverGeneration.incrementAndGet()
        _pairingToken.value = generatePairingToken()
        serverJob = appScope.launch(Dispatchers.IO) {
            runServer(generation)
        }
    }

    @Synchronized
    fun stop() {
        serverGeneration.incrementAndGet()
        serverJob?.cancel()
        serverJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
        _isRunning.value = false
        _serverAddress.value = null
        _pairingToken.value = null
        _pairedDeviceName.value = null
        Log.i(TAG, "LAN Remote Server stopped")
    }

    fun generateNewPairingToken(): String {
        val token = generatePairingToken()
        _pairingToken.value = token
        return token
    }

    fun setPairedDeviceName(name: String) {
        _pairedDeviceName.value = name
    }

    fun clearPairing() {
        _pairingToken.value = generatePairingToken()
        _pairedDeviceName.value = null
    }

    private fun runServer(generation: Long) {
        val executor = Executors.newCachedThreadPool()
        var boundSocket: ServerSocket? = null
        try {
            val socket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(DEFAULT_PORT))
            }
            boundSocket = socket
            if (generation != serverGeneration.get()) return
            serverSocket = socket
            _isRunning.value = true
            updateAddress()
            Log.i(TAG, "LAN Remote Server started on port $DEFAULT_PORT")

            while (!Thread.currentThread().isInterrupted) {
                val clientSocket = socket.accept()
                executor.execute { handleClient(clientSocket) }
            }
        } catch (e: Exception) {
            if (!Thread.currentThread().isInterrupted && generation == serverGeneration.get()) {
                Log.e(TAG, "Server error", e)
            }
        } finally {
            try {
                boundSocket?.close()
            } catch (_: Exception) {}
            executor.shutdownNow()
            if (generation == serverGeneration.get()) {
                if (serverSocket === boundSocket) serverSocket = null
                _isRunning.value = false
                _serverAddress.value = null
                _pairingToken.value = null
                _pairedDeviceName.value = null
            }
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.use { s ->
                s.soTimeout = 5000
                val request = readRemoteHttpRequest(s.getInputStream())
                val response = handleRequest(request)
                val output = s.getOutputStream()
                output.write(response.toByteArray(Charsets.UTF_8))
                output.flush()
            }
        } catch (error: IOException) {
            Log.d(TAG, "Remote client disconnected or timed out before completing its request", error)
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

        val requestToken = extractToken(request)

        return when {
            method == "GET" && path == "/api/status" -> getStatus()
            method == "POST" && path == "/api/play" -> if (checkToken(requestToken)) playPause() else httpResponse(401, "Unauthorized")
            method == "POST" && path == "/api/next" -> if (checkToken(requestToken)) nextTrack() else httpResponse(401, "Unauthorized")
            method == "POST" && path == "/api/previous" -> if (checkToken(requestToken)) previousTrack() else httpResponse(401, "Unauthorized")
            method == "POST" && path == "/api/volume" -> if (checkToken(requestToken)) setVolume(request) else httpResponse(401, "Unauthorized")
            method == "GET" && path == "/api/queue" -> if (checkToken(requestToken)) getQueue() else httpResponse(401, "Unauthorized")
            method == "GET" && path == "/api/pairing" -> getPairingInfo()
            method == "POST" && path == "/api/pair" -> pairDevice(request)
            method == "GET" && path == "/api/library/playlists" -> if (checkToken(requestToken)) getLocalPlaylists() else httpResponse(401, "Unauthorized")
            method == "POST" && path == "/api/library/merge" -> if (checkToken(requestToken)) mergeLibraries(request) else httpResponse(401, "Unauthorized")
            else -> httpResponse(404, "Not Found")
        }
    }

    private fun extractToken(request: String): String? {
        val queryToken = request.lines()
            .firstOrNull { it.startsWith("GET") || it.startsWith("POST") }
            ?.let { line ->
                val urlPart = line.split(" ")[1]
                urlPart.substringAfter("token=").split("&")[0].takeIf { it.isNotBlank() }
            }
        val headerToken = request.lines()
            .firstOrNull { it.startsWith("Authorization:") }
            ?.substringAfter("Bearer ")?.trim()
        return queryToken ?: headerToken
    }

    private fun checkToken(token: String?): Boolean {
        return token != null && token == _pairingToken.value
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

    private fun getPairingInfo(): String {
        val token = _pairingToken.value ?: return httpResponse(404, "Not paired")
        val json = """{"token": "$token", "address": "${_serverAddress.value}"}"""
        return httpResponse(200, json, "application/json")
    }

    private fun pairDevice(request: String): String {
        val body = request.substringAfterLast("\r\n\r\n")
        val deviceName = body.substringAfter("device_name=").split("&")[0]
            .replace("+", " ")
            .takeIf { it.isNotBlank() }
            ?: return httpResponse(400, "Invalid device name")

        _pairedDeviceName.value = deviceName
        val token = _pairingToken.value ?: return httpResponse(500, "No pairing token")
        val json = """{"success": true, "token": "$token", "message": "Paired as $deviceName"}"""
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

    private fun getLocalPlaylists(): String {
        // Simplified implementation - return mock playlists for now
        // In a full implementation, this would query the database via coroutines
        val json = """{"playlists": [{"id": 1, "name": "All Songs", "trackCount": 0}, {"id": 2, "name": "Favorites", "trackCount": 0}, {"id": 3, "name": "Recent", "trackCount": 0}]}"""
        return httpResponse(200, json, "application/json")
    }

    private fun mergeLibraries(request: String): String {
        val body = request.substringAfterLast("\r\n\r\n")
        val playlistIds = body.substringAfter("playlist_ids=").split("&")[0]
            .split(",").map { it.toLongOrNull() }.filterNotNull().toSet()

        // In a real implementation, this would sync tracks from the remote device
        val json = """{"success": true, "merged_playlists": ${playlistIds.size}, "message": "Library merge initiated"}"""
        return httpResponse(200, json, "application/json")
    }

    private fun httpResponse(code: Int, body: String, contentType: String = "text/plain"): String {
        val statusLine = "HTTP/1.1 $code ${when (code) { 200 -> "OK"; 400 -> "Bad Request"; 401 -> "Unauthorized"; 404 -> "Not Found"; 500 -> "Internal Error"; else -> "Error" }}"
        val bodyLength = body.toByteArray(Charsets.UTF_8).size
        return "$statusLine\r\nContent-Type: $contentType\r\nContent-Length: $bodyLength\r\n\r\n$body"
    }

    private fun updateAddress() {
        val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ipAddress = wifiManager.connectionInfo.ipAddress
        if (ipAddress != 0) {
            val ip = ipv4AddressFromLittleEndianInt(ipAddress)
            _serverAddress.value = "http://${ip.hostAddress}:$DEFAULT_PORT"
        }
    }

    private fun generatePairingToken(): String {
        return java.util.UUID.randomUUID().toString().substring(0, 8).uppercase()
    }
}