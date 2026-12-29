package com.gabribu.spitify.playback.remote

import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

data class DiscoveredDesktop(
    val name: String,
    val wsUrl: String,
)

data class DesktopQueueItem(
    val title: String,
    val artist: String,
)

data class DesktopRemoteState(
    val connecting: Boolean = false,
    val connected: Boolean = false,
    val deviceName: String = "",
    val wsUrl: String = "",
    val playing: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.8f,
    val queue: List<DesktopQueueItem> = emptyList(),
    val discovered: List<DiscoveredDesktop> = emptyList(),
    val discovering: Boolean = false,
    val error: String? = null,
)

/** Returns true strictly for RFC1918 private, loopback, or link-local IPv4 LAN literals. */
internal fun isPrivateLanHost(host: String): Boolean {
    val clean = host.trim()
    if (clean.equals("localhost", ignoreCase = true)) return true
    val parts = clean.split('.')
    if (parts.size != 4) return false
    val octets = parts.map { it.toIntOrNull()?.takeIf { v -> v in 0..255 } ?: return false }
    val a = octets[0]
    val b = octets[1]
    return a == 127 ||
        a == 10 ||
        (a == 172 && b in 16..31) ||
        (a == 192 && b == 168) ||
        (a == 169 && b == 254)
}

/**
 * Normalizes a pasted QR code or LAN endpoint into a valid ws:// URL targeting the PC WebSocket server.
 */
internal fun normalizeDesktopWsUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("spitify://connect", ignoreCase = true)) {
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val ip = uri.getQueryParameter("ip") ?: uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = uri.getQueryParameter("port")?.toIntOrNull() ?: uri.port.takeIf { it > 0 } ?: DesktopRemoteClient.DEFAULT_WS_PORT
        val token = uri.getQueryParameter("token").orEmpty()
        val query = if (token.isNotBlank()) "?token=${Uri.encode(token)}" else ""
        return "ws://$ip:$port/$query"
    }
    val withScheme = when {
        trimmed.startsWith("ws://", ignoreCase = true) -> trimmed
        trimmed.startsWith("http://", ignoreCase = true) -> "ws://" + trimmed.substring(7)
        else -> "ws://$trimmed"
    }
    val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
    val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
    val port = if (uri.port > 0) uri.port else DesktopRemoteClient.DEFAULT_WS_PORT
    val token = uri.getQueryParameter("token").orEmpty()
    val query = if (token.isNotBlank()) "?token=${Uri.encode(token)}" else ""
    return "ws://$host:$port/$query"
}

/**
 * Android remote-control client connecting to Spitify Desktop (Windows/Linux) over LAN WebSocket
 * using a private-IP-restricted RFC 6455 raw Socket (so Android NetworkSecurityConfig stays strict
 * for the rest of the app) plus UDP broadcast and mDNS discovery.
 */
@Singleton
class DesktopRemoteClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appScope: CoroutineScope,
    private val musicPlayer: dagger.Lazy<com.gabribu.spitify.playback.MusicPlayer>,
) {
    companion object {
        const val DEFAULT_WS_PORT = 8767
        const val DISCOVERY_PORT = 8768
        private const val DISCOVERY_REQUEST = "SPITIFY_DESKTOP_DISCOVER_V1"
        private const val DISCOVERY_SERVICE = "spitify-desktop-remote"
        private const val MDNS_SERVICE_TYPE = "_spitify-remote._tcp."
        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
    }

    private val _state = MutableStateFlow(DesktopRemoteState())
    val state: StateFlow<DesktopRemoteState> = _state.asStateFlow()

    private val writeLock = Any()
    private val random = SecureRandom()

    @Volatile private var activeSocket: Socket? = null
    @Volatile private var activeOut: OutputStream? = null
    @Volatile private var readerJob: Job? = null

    fun discoverDesktops() {
        if (_state.value.discovering) return
        _state.update { it.copy(discovering = true, error = null) }
        appScope.launch(Dispatchers.IO) {
            val found = linkedMapOf<String, DiscoveredDesktop>()
            val wifiManager = runCatching {
                context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            }.getOrNull()
            val multicastLock = runCatching {
                wifiManager?.createMulticastLock("spitify_desktop_discovery")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()
            val nsdManager = runCatching {
                context.getSystemService(Context.NSD_SERVICE) as? NsdManager
            }.getOrNull()
            val nsdListener = nsdManager?.let { manager ->
                object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String?) = Unit
                    override fun onServiceFound(service: NsdServiceInfo?) {
                        service ?: return
                        runCatching {
                            manager.resolveService(
                                service,
                                object : NsdManager.ResolveListener {
                                    override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) = Unit
                                    override fun onServiceResolved(info: NsdServiceInfo?) {
                                        val host = info?.host?.hostAddress ?: return
                                        if (!isPrivateLanHost(host)) return
                                        val port = if (info.port > 0) info.port else DEFAULT_WS_PORT
                                        val wsUrl = "ws://$host:$port/"
                                        val name = info.serviceName?.takeIf { it.isNotBlank() } ?: "Spitify Desktop ($host)"
                                        synchronized(found) {
                                            if (wsUrl !in found) {
                                                found[wsUrl] = DiscoveredDesktop(name = name, wsUrl = wsUrl)
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }

                    override fun onServiceLost(service: NsdServiceInfo?) = Unit
                    override fun onDiscoveryStopped(serviceType: String?) = Unit
                    override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
                    override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
                }
            }
            if (nsdManager != null && nsdListener != null) {
                runCatching { nsdManager.discoverServices(MDNS_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, nsdListener) }
            }
            try {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = 350
                    val payload = DISCOVERY_REQUEST.toByteArray(Charsets.UTF_8)
                    val broadcast = InetAddress.getByName("255.255.255.255")
                    val deadline = System.currentTimeMillis() + 2_000L
                    val buf = ByteArray(1024)
                    while (System.currentTimeMillis() < deadline) {
                        socket.send(DatagramPacket(payload, payload.size, broadcast, DISCOVERY_PORT))
                        val receiveUntil = System.currentTimeMillis() + 450L
                        while (System.currentTimeMillis() < receiveUntil) {
                            try {
                                val packet = DatagramPacket(buf, buf.size)
                                socket.receive(packet)
                                val json = JSONObject(String(packet.data, packet.offset, packet.length, Charsets.UTF_8))
                                if (json.optString("service") != DISCOVERY_SERVICE) continue
                                val port = json.optInt("port", DEFAULT_WS_PORT)
                                val token = json.optString("token")
                                val host = packet.address.hostAddress ?: continue
                                if (!isPrivateLanHost(host)) continue
                                val wsUrl = json.optString("wsUrl").takeIf { it.startsWith("ws://") }
                                    ?: "ws://$host:$port/${if (token.isNotBlank()) "?token=$token" else ""}"
                                val name = json.optString("deviceName").ifBlank { "Spitify Desktop ($host)" }
                                synchronized(found) {
                                    found[wsUrl] = DiscoveredDesktop(name = name, wsUrl = wsUrl)
                                }
                            } catch (_: SocketTimeoutException) {
                                break
                            }
                        }
                    }
                }
            } catch (err: Exception) {
                _state.update { it.copy(error = "Scoperta LAN fallita: ${err.localizedMessage ?: "errore di rete"}") }
            } finally {
                if (nsdManager != null && nsdListener != null) {
                    runCatching { nsdManager.stopServiceDiscovery(nsdListener) }
                }
                runCatching { if (multicastLock?.isHeld == true) multicastLock.release() }
            }
            val results = synchronized(found) { found.values.toList() }
            _state.update { it.copy(discovering = false, discovered = results) }
        }
    }

    fun connect(rawUrl: String) {
        val normalized = normalizeDesktopWsUrl(rawUrl)
        if (normalized == null) {
            _state.update { it.copy(error = "Inserisci un link ws:// valido dal QR del PC") }
            return
        }
        val uri = runCatching { Uri.parse(normalized) }.getOrNull()
        val host = uri?.host.orEmpty()
        val port = uri?.port?.takeIf { it > 0 } ?: DEFAULT_WS_PORT
        if (!isPrivateLanHost(host)) {
            _state.update { it.copy(error = "Indirizzo consentito solo su rete Wi-Fi / LAN locale") }
            return
        }
        val token = uri?.getQueryParameter("token").orEmpty()
        val pathWithQuery = if (token.isNotBlank()) "/?token=${Uri.encode(token)}" else "/"

        disconnect()
        _state.update { it.copy(connecting = true, connected = false, wsUrl = normalized, error = null) }

        readerJob = appScope.launch(Dispatchers.IO) {
            var socket: Socket? = null
            try {
                val targetAddr = InetAddress.getByName(host)
                if (targetAddr !is Inet4Address && !targetAddr.isLoopbackAddress) {
                    throw IllegalArgumentException("Indirizzo IP locale non supportato")
                }
                val s = Socket()
                socket = s
                s.soTimeout = 6_000
                s.connect(InetSocketAddress(targetAddr, port), 5_000)
                val out = s.getOutputStream()
                val input = BufferedInputStream(s.getInputStream())

                val keyBytes = ByteArray(16).also(random::nextBytes)
                val wsKey = Base64.getEncoder().encodeToString(keyBytes)
                val expectedAccept = computeAcceptKey(wsKey)
                val request = buildString {
                    append("GET ").append(pathWithQuery).append(" HTTP/1.1\r\n")
                    append("Host: ").append(host).append(':').append(port).append("\r\n")
                    append("Upgrade: websocket\r\n")
                    append("Connection: Upgrade\r\n")
                    append("Sec-WebSocket-Key: ").append(wsKey).append("\r\n")
                    append("Sec-WebSocket-Version: 13\r\n\r\n")
                }
                out.write(request.toByteArray(Charsets.US_ASCII))
                out.flush()

                val headerBlock = readHttpHeaders(input)
                val statusLine = headerBlock.lineSequence().firstOrNull().orEmpty()
                if (statusLine.contains(" 401")) {
                    throw IllegalStateException("Token non valido: rigenera il QR sul PC")
                }
                if (!statusLine.contains(" 101")) {
                    throw IllegalStateException("Handshake WebSocket rifiutato ($statusLine)")
                }
                val acceptHeader = headerBlock.lineSequence()
                    .firstOrNull { it.startsWith("sec-websocket-accept:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.trim()
                    .orEmpty()
                if (acceptHeader != expectedAccept) {
                    throw IllegalStateException("Risposta WebSocket non valida dal PC")
                }

                s.soTimeout = 0
                activeSocket = s
                activeOut = out
                _state.update {
                    it.copy(
                        connecting = false,
                        connected = true,
                        deviceName = it.deviceName.ifBlank { "Spitify Desktop" },
                        error = null,
                    )
                }
                sendCommand("getState")

                while (activeSocket === s && !s.isClosed) {
                    val frame = readWsFrame(input) ?: break
                    when (frame.first) {
                        0x8 -> break // Close
                        0x9 -> sendFrame(0xA, frame.second) // Ping -> Pong
                        0x1 -> parseStateUpdate(String(frame.second, Charsets.UTF_8))
                    }
                }
            } catch (err: Exception) {
                if (activeSocket === socket || _state.value.connecting) {
                    _state.update {
                        it.copy(
                            connecting = false,
                            connected = false,
                            error = err.localizedMessage ?: "Connessione persa",
                        )
                    }
                }
            } finally {
                if (activeSocket === socket) {
                    activeSocket = null
                    activeOut = null
                }
                runCatching { socket?.close() }
                _state.update { it.copy(connecting = false, connected = false) }
            }
        }
    }

    fun disconnect() {
        val existingSocket = activeSocket
        val existingJob = readerJob
        activeSocket = null
        activeOut = null
        readerJob = null
        existingJob?.cancel()
        runCatching { existingSocket?.close() }
        _state.update {
            it.copy(
                connecting = false,
                connected = false,
                playing = false,
                queue = emptyList(),
            )
        }
    }

    fun play() = sendCommand("play")
    fun pause() = sendCommand("pause")
    fun toggle() = sendCommand("toggle")
    fun next() = sendCommand("next")
    fun previous() = sendCommand("previous")
    fun seek(positionMs: Long) = sendCommand("seek", JSONObject().put("positionMs", positionMs.coerceAtLeast(0L)))
    fun setVolume(volume: Float) = sendCommand("volume", JSONObject().put("volume", volume.coerceIn(0f, 1f)))
    fun playQueueIndex(index: Int) = sendCommand("playIndex", JSONObject().put("index", index.coerceAtLeast(0)))
    fun playTrackOnPc(title: String, artist: String, videoId: String = "", album: String = "", artworkUrl: String = "") {
        val extra = JSONObject().apply {
            put("title", title)
            put("artist", artist)
            put("videoId", videoId)
            put("album", album)
            put("artworkUrl", artworkUrl)
        }
        sendCommand("play_track", extra)
    }

    fun addToPcQueue(title: String, artist: String, videoId: String = "", album: String = "", artworkUrl: String = "") {
        val extra = JSONObject().apply {
            put("title", title)
            put("artist", artist)
            put("videoId", videoId)
            put("album", album)
            put("artworkUrl", artworkUrl)
        }
        sendCommand("add_queue", extra)
    }

    fun sendAccountBackup(backup: JSONObject) = sendCommand("sync_account_backup", JSONObject().put("backup", backup))

    private fun sendCommand(cmd: String, extra: JSONObject = JSONObject()) {
        extra.put("cmd", cmd)
        val payload = extra.toString().toByteArray(Charsets.UTF_8)
        appScope.launch(Dispatchers.IO) {
            sendFrame(0x1, payload)
        }
    }

    private fun sendFrame(opcode: Int, payload: ByteArray) {
        val out = activeOut ?: return
        val mask = ByteArray(4).also(random::nextBytes)
        val len = payload.size
        synchronized(writeLock) {
            runCatching {
                out.write(0x80 or (opcode and 0x0F))
                when {
                    len <= 125 -> out.write(0x80 or len)
                    len <= 65_535 -> {
                        out.write(0x80 or 126)
                        out.write((len ushr 8) and 0xFF)
                        out.write(len and 0xFF)
                    }
                    else -> {
                        out.write(0x80 or 127)
                        val l = len.toLong()
                        for (shift in 56 downTo 0 step 8) {
                            out.write(((l ushr shift) and 0xFFL).toInt())
                        }
                    }
                }
                out.write(mask)
                val masked = ByteArray(len) { i -> (payload[i].toInt() xor mask[i and 3].toInt()).toByte() }
                out.write(masked)
                out.flush()
            }.onFailure {
                disconnect()
            }
        }
    }

    private fun readHttpHeaders(input: InputStream): String {
        val sb = StringBuilder()
        var matched = 0
        while (sb.length < 8192) {
            val b = input.read()
            if (b == -1) throw EOFException("Connessione chiusa durante l'handshake")
            sb.append(b.toChar())
            matched = when {
                b == '\r'.code && (matched == 0 || matched == 2) -> matched + 1
                b == '\n'.code && (matched == 1 || matched == 3) -> matched + 1
                else -> 0
            }
            if (matched == 4) break
        }
        return sb.toString()
    }

    private fun readWsFrame(input: InputStream): Pair<Int, ByteArray>? {
        val b0 = input.read()
        val b1 = input.read()
        if (b0 == -1 || b1 == -1) return null
        val opcode = b0 and 0x0F
        val isMasked = (b1 and 0x80) != 0
        var len = (b1 and 0x7F).toLong()
        when (len) {
            126L -> {
                val hi = input.read()
                val lo = input.read()
                if (hi == -1 || lo == -1) return null
                len = ((hi shl 8) or lo).toLong()
            }
            127L -> {
                len = 0L
                repeat(8) {
                    val v = input.read()
                    if (v == -1) return null
                    len = (len shl 8) or v.toLong()
                }
            }
        }
        if (len < 0L || len > 2L * 1024L * 1024L) return null
        val mask = if (isMasked) readFully(input, 4) else null
        val payload = readFully(input, len.toInt())
        if (mask != null) {
            for (i in payload.indices) {
                payload[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
            }
        }
        return opcode to payload
    }

    private fun readFully(input: InputStream, size: Int): ByteArray {
        val out = ByteArray(size)
        var off = 0
        while (off < size) {
            val n = input.read(out, off, size - off)
            if (n <= 0) throw EOFException("Frame WebSocket incompleto")
            off += n
        }
        return out
    }

    private fun computeAcceptKey(wsKey: String): String {
        val digest = MessageDigest.getInstance("SHA-1")
            .digest((wsKey + WS_GUID).toByteArray(Charsets.US_ASCII))
        return Base64.getEncoder().encodeToString(digest)
    }

    private fun parseStateUpdate(text: String) {
        runCatching {
            val json = JSONObject(text)
            if (json.optString("type") != "state" && !json.has("playing")) return
            val queueArr = json.optJSONArray("queue")
            val parsedQueue = buildList {
                if (queueArr != null) {
                    for (i in 0 until queueArr.length()) {
                        val row = queueArr.optJSONObject(i) ?: continue
                        add(DesktopQueueItem(row.optString("title"), row.optString("artist")))
                    }
                }
            }
            _state.update {
                it.copy(
                    connected = true,
                    connecting = false,
                    deviceName = json.optString("deviceName").ifBlank { it.deviceName.ifBlank { "Spitify Desktop" } },
                    playing = json.optBoolean("playing", it.playing),
                    title = json.optString("title", it.title),
                    artist = json.optString("artist", it.artist),
                    album = json.optString("album", it.album),
                    positionMs = json.optLong("positionMs", it.positionMs),
                    durationMs = json.optLong("durationMs", it.durationMs),
                    volume = json.optDouble("volume", it.volume.toDouble()).toFloat().coerceIn(0f, 1f),
                    queue = if (queueArr != null) parsedQueue else it.queue,
                )
            }
        }
    }
}
