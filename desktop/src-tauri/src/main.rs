use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::collections::{HashMap, HashSet};
use std::io::{Read, Write};
use std::net::{IpAddr, Ipv4Addr, SocketAddr, TcpListener, TcpStream, UdpSocket};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};
use tauri::{AppHandle, Emitter, State};

const MUSIC_API: &str = "https://music.youtube.com/youtubei/v1";
const YT_WWW_API: &str = "https://www.youtube.com/youtubei/v1";
const API_KEY: &str = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30";
const VR_API_KEY: &str = "AIzaSyD-p045F_WzU-vA_YgX20SCx4KAo";
const VISIONOS_API_KEY: &str = "AIzaSyB-63vPrdThhKuerbB2N_l7Kwwcxj6yUAc";
const CLIENT_VERSION: &str = "1.20260707.12.00";
const USER_AGENT: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0";
const VR_VERSION: &str = "1.60.19";
const VR_USER_AGENT: &str = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1) gzip";
const VISIONOS_USER_AGENT: &str = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15";
const APP_VERSION: &str = env!("CARGO_PKG_VERSION");

const DESKTOP_WS_PORT: u16 = 8767;
const DESKTOP_DISCOVERY_PORT: u16 = 8768;
const DESKTOP_DISCOVERY_REQUEST: &str = "SPITIFY_DESKTOP_DISCOVER_V1";
const DESKTOP_DISCOVERY_SERVICE: &str = "spitify-desktop-remote";
const WS_GUID: &str = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct Track {
    video_id: String,
    title: String,
    artist: String,
    album: String,
    artwork_url: Option<String>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
struct Stream {
    url: String,
    mime_type: String,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
struct LyricsPayload {
    synced_lyrics: Option<String>,
    plain_lyrics: Option<String>,
}

#[derive(Debug, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
struct RemoteDevice {
    name: String,
    address: String,
}

#[derive(Debug, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
struct RemoteConnection {
    name: String,
    address: String,
    token: String,
}

#[derive(Debug, Deserialize, Serialize)]
struct RemoteStatus {
    playing: bool,
    title: String,
    artist: String,
    album: String,
    duration: u64,
    position: u64,
    volume: f32,
    shuffle: bool,
    repeat: i32,
}

#[derive(Debug, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
struct RemoteTrack {
    title: String,
    artist: String,
    album: Option<String>,
    video_id: Option<String>,
    artwork_url: Option<String>,
    duration_ms: Option<u64>,
}

#[derive(Debug, Deserialize, Serialize)]
struct RemoteQueue {
    queue: Vec<RemoteTrack>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct DesktopQueueEntry {
    title: String,
    artist: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct DesktopPlaybackSnapshot {
    playing: bool,
    title: String,
    artist: String,
    album: String,
    position_ms: u64,
    duration_ms: u64,
    volume: f32,
    queue: Vec<DesktopQueueEntry>,
}

impl Default for DesktopPlaybackSnapshot {
    fn default() -> Self {
        Self {
            playing: false,
            title: String::new(),
            artist: String::new(),
            album: String::new(),
            position_ms: 0,
            duration_ms: 0,
            volume: 0.8,
            queue: Vec::new(),
        }
    }
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct DesktopRemoteInfo {
    device_name: String,
    lan_ip: String,
    port: u16,
    discovery_port: u16,
    token: String,
    ws_url: String,
    connect_url: String,
    connected_clients: usize,
    server_ready: bool,
    server_error: Option<String>,
}

struct DesktopRemoteInner {
    device_name: String,
    lan_ip: String,
    last_ip_refresh: Instant,
    token: String,
    snapshot: DesktopPlaybackSnapshot,
    clients: Vec<Arc<Mutex<TcpStream>>>,
    server_ready: bool,
    server_error: Option<String>,
    proxy_port: u16,
    proxy_streams: HashMap<String, (String, String, String)>,
    ws_port: u16,
}

#[derive(Clone)]
struct DesktopRemoteHub {
    inner: Arc<Mutex<DesktopRemoteInner>>,
}

impl DesktopRemoteHub {
    fn new() -> Self {
        let device_name = std::env::var("COMPUTERNAME")
            .or_else(|_| std::env::var("HOSTNAME"))
            .ok()
            .filter(|s| !s.trim().is_empty())
            .unwrap_or_else(|| "Spitify Desktop".to_string());
        Self {
            inner: Arc::new(Mutex::new(DesktopRemoteInner {
                device_name,
                lan_ip: "127.0.0.1".to_string(),
                // Force background detection on first refresh without delaying startup UI.
                last_ip_refresh: Instant::now() - Duration::from_secs(60),
                token: generate_token(),
                snapshot: DesktopPlaybackSnapshot::default(),
                clients: Vec::new(),
                server_ready: false,
                server_error: None,
                proxy_port: 0,
                proxy_streams: HashMap::new(),
                ws_port: DESKTOP_WS_PORT,
            })),
        }
    }

    fn set_proxy_port(&self, port: u16) {
        self.inner.lock().unwrap().proxy_port = port;
    }

    fn register_proxy_stream(&self, url: String, mime_type: String, ua: String) -> Option<String> {
        let mut g = self.inner.lock().unwrap();
        if g.proxy_port == 0 {
            return None;
        }
        let id = format!("{}_{}", generate_token(), g.proxy_streams.len() + 1);
        if g.proxy_streams.len() > 64 {
            g.proxy_streams.clear();
        }
        g.proxy_streams.insert(id.clone(), (url, mime_type, ua));
        Some(format!("http://127.0.0.1:{}/stream/{id}", g.proxy_port))
    }

    fn resolve_proxy_stream(&self, id: &str) -> Option<(String, String, String)> {
        self.inner.lock().unwrap().proxy_streams.get(id).cloned()
    }

    fn info(&self, force_refresh: bool) -> DesktopRemoteInfo {
        let should_refresh = {
            let g = self.inner.lock().unwrap();
            force_refresh || g.last_ip_refresh.elapsed() > Duration::from_secs(15)
        };
        let refreshed_ip = if should_refresh {
            Some(detect_lan_ipv4())
        } else {
            None
        };
        let mut g = self.inner.lock().unwrap();
        if let Some(ip) = refreshed_ip {
            g.lan_ip = ip;
            g.last_ip_refresh = Instant::now();
        }
        let ip = g.lan_ip.clone();
        let port = g.ws_port;
        let ws_url = format!("ws://{ip}:{port}/?token={}", g.token);
        let connect_url = format!("spitify://connect?ip={ip}&port={port}&token={}", g.token);
        DesktopRemoteInfo {
            device_name: g.device_name.clone(),
            lan_ip: ip,
            port,
            discovery_port: DESKTOP_DISCOVERY_PORT,
            token: g.token.clone(),
            ws_url,
            connect_url,
            connected_clients: g.clients.len(),
            server_ready: g.server_ready,
            server_error: g.server_error.clone(),
        }
    }

    fn set_server_status(&self, ready: bool, bound_port: u16, error: Option<String>) {
        let mut g = self.inner.lock().unwrap();
        g.server_ready = ready;
        g.ws_port = bound_port;
        g.server_error = error;
    }

    fn regenerate_token(&self) -> DesktopRemoteInfo {
        let old_clients = {
            let mut g = self.inner.lock().unwrap();
            g.token = generate_token();
            std::mem::take(&mut g.clients)
        };
        for client in old_clients {
            if let Ok(stream) = client.lock() {
                let _ = stream.shutdown(std::net::Shutdown::Both);
            }
        }
        self.info(true)
    }

    fn state_json(inner: &DesktopRemoteInner) -> String {
        json!({
            "type": "state",
            "deviceName": inner.device_name,
            "playing": inner.snapshot.playing,
            "title": inner.snapshot.title,
            "artist": inner.snapshot.artist,
            "album": inner.snapshot.album,
            "positionMs": inner.snapshot.position_ms,
            "durationMs": inner.snapshot.duration_ms,
            "volume": inner.snapshot.volume,
            "queue": inner.snapshot.queue,
        })
        .to_string()
    }

    fn broadcast_snapshot(&self, snapshot: DesktopPlaybackSnapshot) {
        // Clone writers and release the hub mutex BEFORE writing so slow LAN sockets
        // can never stall the WebView2 UI thread or incoming RPCs.
        let (frame, targets) = {
            let mut g = self.inner.lock().unwrap();
            g.snapshot = snapshot;
            (encode_ws_text_frame(&Self::state_json(&g)), g.clients.clone())
        };
        let mut dead: Vec<Arc<Mutex<TcpStream>>> = Vec::new();
        for client in targets {
            let ok = client
                .lock()
                .map(|mut stream| stream.write_all(&frame).is_ok())
                .unwrap_or(false);
            if !ok {
                dead.push(client);
            }
        }
        if !dead.is_empty() {
            let mut g = self.inner.lock().unwrap();
            g.clients.retain(|c| !dead.iter().any(|d| Arc::ptr_eq(c, d)));
        }
    }
}

fn generate_token() -> String {
    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_nanos();
    let pid = std::process::id() as u128;
    let mixed = nanos.wrapping_mul(6364136223846793005) ^ pid.wrapping_mul(1442695040888963407);
    format!("{:08X}", (mixed & 0xFFFF_FFFF) as u32)
}

fn detect_lan_ipv4() -> String {
    // Probe private LAN gateways first so an active VPN tunnel (e.g. 100.x WinTun)
    // does not shadow the machine's reachable Wi-Fi/Ethernet RFC1918 IPv4 address.
    for probe in ["192.168.1.1:80", "192.168.0.1:80", "10.0.0.1:80", "172.16.0.1:80", "8.8.8.8:80"] {
        if let Ok(ip) = UdpSocket::bind("0.0.0.0:0").and_then(|s| {
            s.connect(probe)?;
            s.local_addr()
        }) {
            if let IpAddr::V4(v4) = ip.ip() {
                if v4.is_private() {
                    return v4.to_string();
                }
            }
        }
    }
    if let Ok(ip) = UdpSocket::bind("0.0.0.0:0").and_then(|s| {
        s.connect("8.8.8.8:80")?;
        s.local_addr()
    }) {
        let addr = ip.ip();
        if !addr.is_loopback() && !addr.is_unspecified() {
            return addr.to_string();
        }
    }
    "127.0.0.1".to_string()
}

// Minimal RFC 3174 SHA-1 + Base64 for RFC 6455 Sec-WebSocket-Accept without adding crates.
fn sha1(data: &[u8]) -> [u8; 20] {
    let mut h: [u32; 5] = [0x67452301, 0xEFCDAB89, 0x98BADCFE, 0x10325476, 0xC3D2E1F0];
    let mut msg = data.to_vec();
    let bit_len = (msg.len() as u64) * 8;
    msg.push(0x80);
    while (msg.len() % 64) != 56 {
        msg.push(0);
    }
    msg.extend_from_slice(&bit_len.to_be_bytes());
    for chunk in msg.chunks_exact(64) {
        let mut w = [0u32; 80];
        for i in 0..16 {
            w[i] = u32::from_be_bytes([
                chunk[i * 4],
                chunk[i * 4 + 1],
                chunk[i * 4 + 2],
                chunk[i * 4 + 3],
            ]);
        }
        for i in 16..80 {
            w[i] = (w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16]).rotate_left(1);
        }
        let (mut a, mut b, mut c, mut d, mut e) = (h[0], h[1], h[2], h[3], h[4]);
        for i in 0..80 {
            let (f, k) = match i {
                0..=19 => ((b & c) | ((!b) & d), 0x5A827999u32),
                20..=39 => (b ^ c ^ d, 0x6ED9EBA1u32),
                40..=59 => ((b & c) | (b & d) | (c & d), 0x8F1BBCDCu32),
                _ => (b ^ c ^ d, 0xCA62C1D6u32),
            };
            let temp = a
                .rotate_left(5)
                .wrapping_add(f)
                .wrapping_add(e)
                .wrapping_add(k)
                .wrapping_add(w[i]);
            e = d;
            d = c;
            c = b.rotate_left(30);
            b = a;
            a = temp;
        }
        h[0] = h[0].wrapping_add(a);
        h[1] = h[1].wrapping_add(b);
        h[2] = h[2].wrapping_add(c);
        h[3] = h[3].wrapping_add(d);
        h[4] = h[4].wrapping_add(e);
    }
    let mut out = [0u8; 20];
    for (i, word) in h.iter().enumerate() {
        out[i * 4..i * 4 + 4].copy_from_slice(&word.to_be_bytes());
    }
    out
}

fn base64_encode(input: &[u8]) -> String {
    const TABLE: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    let mut out = String::with_capacity((input.len() + 2) / 3 * 4);
    for chunk in input.chunks(3) {
        let b0 = chunk[0] as u32;
        let b1 = if chunk.len() > 1 { chunk[1] as u32 } else { 0 };
        let b2 = if chunk.len() > 2 { chunk[2] as u32 } else { 0 };
        let n = (b0 << 16) | (b1 << 8) | b2;
        out.push(TABLE[((n >> 18) & 63) as usize] as char);
        out.push(TABLE[((n >> 12) & 63) as usize] as char);
        out.push(if chunk.len() > 1 { TABLE[((n >> 6) & 63) as usize] as char } else { '=' });
        out.push(if chunk.len() > 2 { TABLE[(n & 63) as usize] as char } else { '=' });
    }
    out
}

fn ws_accept_key(client_key: &str) -> String {
    let combined = format!("{}{WS_GUID}", client_key.trim());
    base64_encode(&sha1(combined.as_bytes()))
}

fn encode_ws_text_frame(text: &str) -> Vec<u8> {
    let bytes = text.as_bytes();
    let len = bytes.len();
    let mut frame = Vec::with_capacity(len + 10);
    frame.push(0x81); // FIN + text frame
    if len <= 125 {
        frame.push(len as u8);
    } else if len <= 65535 {
        frame.push(126);
        frame.extend_from_slice(&(len as u16).to_be_bytes());
    } else {
        frame.push(127);
        frame.extend_from_slice(&(len as u64).to_be_bytes());
    }
    frame.extend_from_slice(bytes);
    frame
}

fn read_ws_frame(stream: &mut TcpStream) -> Option<(u8, Vec<u8>)> {
    let mut header = [0u8; 2];
    stream.read_exact(&mut header).ok()?;
    let opcode = header[0] & 0x0F;
    let masked = (header[1] & 0x80) != 0;
    let mut len = (header[1] & 0x7F) as usize;
    if len == 126 {
        let mut ext = [0u8; 2];
        stream.read_exact(&mut ext).ok()?;
        len = u16::from_be_bytes(ext) as usize;
    } else if len == 127 {
        let mut ext = [0u8; 8];
        stream.read_exact(&mut ext).ok()?;
        len = u64::from_be_bytes(ext) as usize;
    }
    if len > 1_048_576 {
        return None;
    }
    let mut mask = [0u8; 4];
    if masked {
        stream.read_exact(&mut mask).ok()?;
    }
    let mut payload = vec![0u8; len];
    stream.read_exact(&mut payload).ok()?;
    if masked {
        for (i, b) in payload.iter_mut().enumerate() {
            *b ^= mask[i % 4];
        }
    }
    Some((opcode, payload))
}

fn spawn_desktop_remote_servers(hub: DesktopRemoteHub, app: AppHandle) {
    let discovery_hub = hub.clone();
    std::thread::spawn(move || {
        let Ok(socket) = UdpSocket::bind(SocketAddr::from((Ipv4Addr::UNSPECIFIED, DESKTOP_DISCOVERY_PORT))) else {
            return;
        };
        let mut buf = [0u8; 256];
        while let Ok((len, sender)) = socket.recv_from(&mut buf) {
            if let Ok(req) = std::str::from_utf8(&buf[..len]) {
                if req.trim() == DESKTOP_DISCOVERY_REQUEST {
                    let info = discovery_hub.info(false);
                    let resp = json!({
                        "service": DESKTOP_DISCOVERY_SERVICE,
                        "version": 1,
                        "port": info.port,
                        "token": info.token,
                        "deviceName": info.device_name,
                        "wsUrl": info.ws_url,
                    })
                    .to_string();
                    let _ = socket.send_to(resp.as_bytes(), sender);
                }
            }
        }
    });

    let ws_hub = hub.clone();
    std::thread::spawn(move || {
        let mut bound_listener = None;
        let mut bound_port = DESKTOP_WS_PORT;
        let mut last_error = None;

        for port in 8767..=8799 {
            let addr = SocketAddr::from((Ipv4Addr::UNSPECIFIED, port));
            let socket_res = (|| -> Result<TcpListener, std::io::Error> {
                use socket2::{Domain, Protocol, Socket, Type};
                let socket = Socket::new(Domain::IPV4, Type::STREAM, Some(Protocol::TCP))?;
                let _ = socket.set_reuse_address(true);
                #[cfg(not(windows))]
                let _ = socket.set_reuse_port(true);
                socket.bind(&addr.into())?;
                socket.listen(128)?;
                Ok(socket.into())
            })();

            match socket_res {
                Ok(listener) => {
                    bound_listener = Some(listener);
                    bound_port = port;
                    break;
                }
                Err(err) => {
                    last_error = Some(err);
                }
            }
        }

        let listener = match bound_listener {
            Some(l) => {
                ws_hub.set_server_status(true, bound_port, None);
                l
            }
            Err(err) => {
                let msg = format!(
                    "Porta 8767-8799 non disponibile: {}",
                    last_error.map(|e| e.to_string()).unwrap_or_else(|| err.to_string())
                );
                ws_hub.set_server_status(false, DESKTOP_WS_PORT, Some(msg));
                return;
            }
        };
        for incoming in listener.incoming().flatten() {
            let client_hub = ws_hub.clone();
            let client_app = app.clone();
            std::thread::spawn(move || handle_ws_client(incoming, client_hub, client_app));
        }
    });

    // Warm LAN IP asynchronously so main thread startup stays < 1ms.
    let warm_hub = hub.clone();
    std::thread::spawn(move || {
        let _ = warm_hub.info(true);
    });

    // Same-origin local audio proxy with Access-Control-Allow-Origin: * and bounded ranges,
    // allowing Chromium WebView2 Web Audio API (15-band EQ + Stem Mixer + AnalyserNode) on streams.
    let proxy_hub = hub.clone();
    std::thread::spawn(move || {
        let Ok(listener) = TcpListener::bind(SocketAddr::from((Ipv4Addr::LOCALHOST, 0))) else {
            return;
        };
        if let Ok(addr) = listener.local_addr() {
            proxy_hub.set_proxy_port(addr.port());
        }
        for incoming in listener.incoming().flatten() {
            let p_hub = proxy_hub.clone();
            tauri::async_runtime::spawn(async move {
                handle_audio_proxy_connection(incoming, p_hub).await;
            });
        }
    });
}

async fn handle_audio_proxy_connection(mut stream: TcpStream, hub: DesktopRemoteHub) {
    let _ = stream.set_read_timeout(Some(Duration::from_secs(3)));
    let _ = stream.set_write_timeout(Some(Duration::from_secs(5)));
    let mut buf = [0u8; 4096];
    let n = match stream.read(&mut buf) {
        Ok(n) if n > 0 => n,
        _ => return,
    };
    let req = String::from_utf8_lossy(&buf[..n]);
    let mut lines = req.lines();
    let request_line = lines.next().unwrap_or_default();
    let mut parts = request_line.split_whitespace();
    let method = parts.next().unwrap_or_default();
    let path = parts.next().unwrap_or_default();

    if method == "OPTIONS" {
        let _ = stream.write_all(
            b"HTTP/1.1 204 No Content\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET, HEAD, OPTIONS\r\nAccess-Control-Allow-Headers: Range\r\n\r\n",
        );
        return;
    }

    let id = path.strip_prefix("/stream/").unwrap_or_default().split('?').next().unwrap_or_default();
    let Some((upstream_url, fallback_mime, upstream_ua)) = hub.resolve_proxy_stream(id) else {
        let _ = stream.write_all(b"HTTP/1.1 404 Not Found\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: 0\r\n\r\n");
        return;
    };

    // Parse optional Range header and clamp span to <= 512 KB per YouTube streaming requirements.
    let req_range = lines.find_map(|line| {
        let lower = line.to_ascii_lowercase();
        lower.strip_prefix("range:").map(|_| line.split_once(':').map(|(_, v)| v.trim().to_string())).flatten()
    });
    let clamped_range = match req_range {
        Some(r) if r.starts_with("bytes=") => {
            let spec = &r[6..];
            let mut split = spec.splitn(2, '-');
            let start: u64 = split.next().and_then(|s| s.parse().ok()).unwrap_or(0);
            let parsed_end: Option<u64> = split.next().filter(|s| !s.is_empty()).and_then(|s| s.parse().ok());
            let capped_end = match parsed_end {
                Some(e) => e.min(start.saturating_add(524_287)),
                None => start.saturating_add(524_287),
            };
            format!("bytes={start}-{capped_end}")
        }
        _ => "bytes=0-524287".to_string(),
    };

    let Ok(client) = reqwest::Client::builder()
        .user_agent(&upstream_ua)
        .connect_timeout(Duration::from_secs(5))
        .timeout(Duration::from_secs(15))
        .build()
    else {
        let _ = stream.write_all(b"HTTP/1.1 502 Bad Gateway\r\nAccess-Control-Allow-Origin: *\r\n\r\n");
        return;
    };

    let upstream = client
        .get(&upstream_url)
        .header("Range", &clamped_range)
        .send()
        .await;

    let Ok(resp) = upstream else {
        let _ = stream.write_all(b"HTTP/1.1 502 Bad Gateway\r\nAccess-Control-Allow-Origin: *\r\n\r\n");
        return;
    };

    let status = resp.status();
    let content_type = resp
        .headers()
        .get("content-type")
        .and_then(|v| v.to_str().ok())
        .unwrap_or(&fallback_mime)
        .to_string();
    let content_range = resp
        .headers()
        .get("content-range")
        .and_then(|v| v.to_str().ok())
        .map(str::to_string);
    let body = resp.bytes().await.unwrap_or_default();

    let status_line = if status.as_u16() == 206 { "206 Partial Content" } else { "200 OK" };
    let mut header = format!(
        "HTTP/1.1 {status_line}\r\nAccess-Control-Allow-Origin: *\r\nAccept-Ranges: bytes\r\nContent-Type: {content_type}\r\nContent-Length: {}\r\n",
        body.len()
    );
    if let Some(cr) = content_range {
        header.push_str(&format!("Content-Range: {cr}\r\n"));
    }
    header.push_str("Connection: close\r\n\r\n");
    let _ = stream.write_all(header.as_bytes());
    if method != "HEAD" {
        let _ = stream.write_all(&body);
    }
}

fn handle_ws_client(mut stream: TcpStream, hub: DesktopRemoteHub, app: AppHandle) {
    let _ = stream.set_write_timeout(Some(Duration::from_millis(600)));
    let _ = stream.set_read_timeout(Some(Duration::from_secs(10)));
    let _ = stream.set_write_timeout(Some(Duration::from_millis(500)));
    let mut buf = [0u8; 4096];
    let n = match stream.read(&mut buf) {
        Ok(n) if n > 0 => n,
        _ => return,
    };
    let req = String::from_utf8_lossy(&buf[..n]);
    let request_line = req.lines().next().unwrap_or_default();
    let path = request_line.split_whitespace().nth(1).unwrap_or_default();
    let query_token = path
        .split('?')
        .nth(1)
        .and_then(|q| {
            q.split('&')
                .find_map(|kv| kv.strip_prefix("token="))
        })
        .unwrap_or_default();

    let expected_token = hub.inner.lock().unwrap().token.clone();
    if query_token != expected_token {
        let _ = stream.write_all(b"HTTP/1.1 401 Unauthorized\r\nContent-Length: 0\r\n\r\n");
        return;
    }

    let ws_key = req.lines().find_map(|line| {
        let lower = line.to_ascii_lowercase();
        if lower.starts_with("sec-websocket-key:") {
            Some(line.split_once(':')?.1.trim().to_string())
        } else {
            None
        }
    });
    let Some(ws_key) = ws_key else {
        let _ = stream.write_all(b"HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\n\r\n");
        return;
    };

    let accept = ws_accept_key(&ws_key);
    let handshake = format!(
        "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: {accept}\r\n\r\n"
    );
    if stream.write_all(handshake.as_bytes()).is_err() {
        return;
    }
    let _ = stream.set_read_timeout(None);

    let (client_writer, initial_frame) = {
        let mut g = hub.inner.lock().unwrap();
        let frame = encode_ws_text_frame(&DesktopRemoteHub::state_json(&g));
        let writer = stream.try_clone().ok().map(|s| Arc::new(Mutex::new(s)));
        if let Some(ref w) = writer {
            g.clients.push(w.clone());
        }
        (writer, frame)
    };
    let write_frame = |bytes: &[u8]| {
        if let Some(ref w) = client_writer {
            if let Ok(mut guard) = w.lock() {
                let _ = guard.write_all(bytes);
            }
        }
    };
    write_frame(&initial_frame);

    while let Some((opcode, payload)) = read_ws_frame(&mut stream) {
        match opcode {
            0x8 => break, // close
            0x9 => {
                // ping -> pong
                let mut pong = Vec::with_capacity(payload.len() + 2);
                pong.push(0x8A);
                pong.push(payload.len().min(125) as u8);
                pong.extend_from_slice(&payload[..payload.len().min(125)]);
                write_frame(&pong);
            }
            0x1 => {
                if let Ok(val) = serde_json::from_slice::<Value>(&payload) {
                    if val.get("cmd").and_then(Value::as_str) == Some("getState") {
                        let frame = {
                            let g = hub.inner.lock().unwrap();
                            encode_ws_text_frame(&DesktopRemoteHub::state_json(&g))
                        };
                        write_frame(&frame);
                    } else {
                        if val.get("cmd").and_then(Value::as_str) == Some("sync_account_backup") {
                            if let Some(backup) = val.get("backup") {
                                let _ = save_unified_backup_disk(backup);
                            }
                        }
                        let _ = app.emit("desktop-remote-command", val);
                    }
                }
            }
            _ => {}
        }
    }
    if let Some(w) = client_writer {
        let mut g = hub.inner.lock().unwrap();
        g.clients.retain(|c| !Arc::ptr_eq(c, &w));
    }
}

#[tauri::command]
async fn get_desktop_remote_info(
    hub: State<'_, DesktopRemoteHub>,
    force_refresh: Option<bool>,
) -> Result<DesktopRemoteInfo, String> {
    let hub = hub.inner().clone();
    let force = force_refresh.unwrap_or(false);
    tauri::async_runtime::spawn_blocking(move || hub.info(force))
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn regenerate_desktop_remote_token(
    hub: State<'_, DesktopRemoteHub>,
) -> Result<DesktopRemoteInfo, String> {
    let hub = hub.inner().clone();
    tauri::async_runtime::spawn_blocking(move || hub.regenerate_token())
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn sync_desktop_playback_state(
    hub: State<'_, DesktopRemoteHub>,
    snapshot: DesktopPlaybackSnapshot,
) -> Result<(), String> {
    let hub = hub.inner().clone();
    tauri::async_runtime::spawn_blocking(move || hub.broadcast_snapshot(snapshot))
        .await
        .map_err(|e| e.to_string())
}

fn client_context() -> Value {
    json!({
        "client": {
            "clientName": "WEB_REMIX",
            "clientVersion": CLIENT_VERSION,
            "hl": "en",
            "gl": "US"
        }
    })
}

fn post_client() -> Result<reqwest::Client, String> {
    reqwest::Client::builder()
        .user_agent(USER_AGENT)
        .connect_timeout(Duration::from_secs(4))
        .timeout(Duration::from_secs(8))
        .build()
        .map_err(|error| error.to_string())
}

#[tauri::command]
async fn search_music(query: String) -> Result<Vec<Track>, String> {
    let query = query.trim();
    if query.is_empty() {
        return Ok(Vec::new());
    }

    let response = post_client()?
        .post(format!("{MUSIC_API}/search?key={API_KEY}&prettyPrint=false"))
        .header("Origin", "https://music.youtube.com")
        .header("Referer", "https://music.youtube.com/")
        .json(&json!({
            "context": client_context(),
            "query": query,
            "params": "EgWKAQIIAWoKEAkQBRAKEAMQBA=="
        }))
        .send()
        .await
        .map_err(|error| format!("Search request failed: {error}"))?;

    if !response.status().is_success() {
        return Err(format!("YouTube Music returned HTTP {}", response.status()));
    }

    let body: Value = response
        .json()
        .await
        .map_err(|error| format!("Invalid YouTube Music response: {error}"))?;

    let mut tracks = Vec::new();
    let mut seen = HashSet::new();
    collect_tracks(&body, &mut tracks, &mut seen);
    tracks.truncate(30);
    Ok(tracks)
}

async fn fetch_visitor_data() -> Option<String> {
    let client = reqwest::Client::builder()
        .user_agent(USER_AGENT)
        .connect_timeout(Duration::from_secs(4))
        .timeout(Duration::from_secs(6))
        .build()
        .ok()?;
    let txt = client
        .get("https://music.youtube.com/sw.js_data")
        .send()
        .await
        .ok()?
        .text()
        .await
        .ok()?;
    let idx = txt.find("\"Cg")?;
    let rest = &txt[idx + 1..];
    let end = rest.find('"')?;
    let token = &rest[..end];
    if token.len() >= 12 { Some(token.to_string()) } else { None }
}

#[tauri::command]
async fn resolve_stream(
    hub: State<'_, DesktopRemoteHub>,
    video_id: String,
) -> Result<Stream, String> {
    let video_id = video_id.trim();
    if video_id.is_empty() {
        return Err("Missing track id".to_string());
    }

    let visitor = fetch_visitor_data().await.unwrap_or_default();

    // Try VISIONOS first (returns direct un-ciphered audio/mp4 URLs), then ANDROID_VR (Quest 3).
    let attempts = [
        (
            format!("{YT_WWW_API}/player?key={VISIONOS_API_KEY}&prettyPrint=false"),
            VISIONOS_USER_AGENT,
            "101",
            "0.1",
            json!({
                "context": {
                    "client": {
                        "clientName": "VISIONOS",
                        "clientVersion": "0.1",
                        "deviceMake": "Apple",
                        "deviceModel": "RealityDevice14,1",
                        "osName": "visionOS",
                        "osVersion": "1.3.21O771",
                        "hl": "en",
                        "gl": "US",
                        "visitorData": visitor
                    }
                },
                "videoId": video_id,
                "contentCheckOk": true,
                "racyCheckOk": true
            }),
        ),
        (
            format!("{YT_WWW_API}/player?key={VR_API_KEY}&prettyPrint=false"),
            VR_USER_AGENT,
            "28",
            VR_VERSION,
            json!({
                "context": {
                    "client": {
                        "clientName": "ANDROID_VR",
                        "clientVersion": VR_VERSION,
                        "deviceMake": "Oculus",
                        "deviceModel": "Quest 3",
                        "osName": "Android",
                        "osVersion": "12",
                        "androidSdkVersion": 32,
                        "hl": "en",
                        "gl": "US",
                        "visitorData": visitor
                    }
                },
                "videoId": video_id,
                "contentCheckOk": true,
                "racyCheckOk": true
            }),
        ),
    ];

    let mut last_err = "No direct audio URL was returned for this track".to_string();
    for (url, ua, cid, cver, payload) in attempts {
        let Ok(client) = reqwest::Client::builder()
            .user_agent(ua)
            .connect_timeout(Duration::from_secs(5))
            .timeout(Duration::from_secs(9))
            .build()
        else {
            continue;
        };
        let mut req = client
            .post(&url)
            .header("X-YouTube-Client-Name", cid)
            .header("X-YouTube-Client-Version", cver)
            .json(&payload);
        if !visitor.is_empty() {
            req = req.header("X-Goog-Visitor-Id", &visitor);
        }
        let Ok(resp) = req.send().await else {
            continue;
        };
        if !resp.status().is_success() {
            last_err = format!("YouTube Music returned HTTP {}", resp.status());
            continue;
        }
        let Ok(body) = resp.json::<Value>().await else {
            continue;
        };
        let Some(formats) = body.pointer("/streamingData/adaptiveFormats").and_then(Value::as_array) else {
            if let Some(reason) = body.pointer("/playabilityStatus/reason").and_then(Value::as_str) {
                last_err = reason.to_string();
            }
            continue;
        };
        let mut candidates: Vec<&Value> = formats
            .iter()
            .filter(|f| {
                f.get("mimeType")
                    .and_then(Value::as_str)
                    .is_some_and(|m| m.starts_with("audio/"))
                    && f.get("url").and_then(Value::as_str).is_some()
            })
            .collect();
        candidates.sort_by_key(|f| {
            let mp4 = f
                .get("mimeType")
                .and_then(Value::as_str)
                .is_some_and(|m| m.contains("audio/mp4")) as u8;
            let br = f.get("bitrate").and_then(Value::as_u64).unwrap_or_default();
            std::cmp::Reverse((mp4, br))
        });
        if let Some(format) = candidates.first() {
            let raw_url = format["url"].as_str().unwrap_or_default().to_string();
            let mime_type = format["mimeType"]
                .as_str()
                .unwrap_or("audio/mp4")
                .to_string();
            let proxied = hub
                .inner()
                .register_proxy_stream(raw_url.clone(), mime_type.clone(), ua.to_string())
                .unwrap_or(raw_url);
            return Ok(Stream {
                url: proxied,
                mime_type,
            });
        }
    }
    Err(last_err)
}

#[tauri::command]
async fn fetch_lyrics(title: String, artist: String) -> Result<LyricsPayload, String> {
    let clean_title = title.trim();
    if clean_title.is_empty() {
        return Ok(LyricsPayload {
            synced_lyrics: None,
            plain_lyrics: None,
        });
    }
    let client = reqwest::Client::builder()
        .user_agent("SpitifyDesktop/5.9.6")
        .connect_timeout(Duration::from_secs(3))
        .timeout(Duration::from_secs(5))
        .build()
        .map_err(|e| e.to_string())?;

    let response = client
        .get("https://lrclib.net/api/get")
        .query(&[("track_name", clean_title), ("artist_name", artist.trim())])
        .send()
        .await
        .map_err(|e| format!("Testi non disponibili: {e}"))?;

    if !response.status().is_success() {
        return Ok(LyricsPayload {
            synced_lyrics: None,
            plain_lyrics: None,
        });
    }
    let body: Value = response.json().await.map_err(|e| e.to_string())?;
    Ok(LyricsPayload {
        synced_lyrics: body.get("syncedLyrics").and_then(Value::as_str).map(str::to_string),
        plain_lyrics: body.get("plainLyrics").and_then(Value::as_str).map(str::to_string),
    })
}

fn collect_tracks(value: &Value, out: &mut Vec<Track>, seen: &mut HashSet<String>) {
    match value {
        Value::Object(object) => {
            if let Some(renderer) = object.get("musicResponsiveListItemRenderer") {
                if let Some(track) = parse_track(renderer) {
                    if seen.insert(track.video_id.clone()) {
                        out.push(track);
                    }
                }
            }
            for child in object.values() {
                collect_tracks(child, out, seen);
            }
        }
        Value::Array(items) => {
            for child in items {
                collect_tracks(child, out, seen);
            }
        }
        _ => {}
    }
}

fn parse_track(renderer: &Value) -> Option<Track> {
    let video_id = renderer
        .pointer("/playlistItemData/videoId")
        .and_then(Value::as_str)
        .or_else(|| find_watch_id(renderer))?
        .to_string();

    let columns = renderer.get("flexColumns").and_then(Value::as_array)?;
    let title = columns
        .first()
        .map(text_in_column)
        .filter(|text| !text.is_empty())?;
    let artist = columns.get(1).map(text_in_column).unwrap_or_default();
    let album = columns.get(2).map(text_in_column).unwrap_or_default();
    let artwork_url = find_thumbnail(renderer);

    Some(Track {
        video_id,
        title,
        artist,
        album,
        artwork_url,
    })
}

fn text_in_column(column: &Value) -> String {
    column
        .pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs")
        .and_then(Value::as_array)
        .map(|runs| {
            runs.iter()
                .filter_map(|run| run.get("text").and_then(Value::as_str))
                .collect::<Vec<_>>()
                .join("")
        })
        .or_else(|| {
            column
                .pointer("/musicResponsiveListItemFlexColumnRenderer/text/simpleText")
                .and_then(Value::as_str)
                .map(str::to_string)
        })
        .unwrap_or_default()
}

fn find_watch_id(value: &Value) -> Option<&str> {
    match value {
        Value::Object(object) => {
            if let Some(id) = object
                .get("watchEndpoint")
                .and_then(|v| v.get("videoId"))
                .and_then(Value::as_str)
            {
                return Some(id);
            }
            object.values().find_map(find_watch_id)
        }
        Value::Array(items) => items.iter().find_map(find_watch_id),
        _ => None,
    }
}

fn find_thumbnail(value: &Value) -> Option<String> {
    match value {
        Value::Object(object) => {
            if let Some(thumbnails) = object.get("thumbnails").and_then(Value::as_array) {
                if let Some(url) = thumbnails
                    .iter()
                    .rev()
                    .filter_map(|item| item.get("url").and_then(Value::as_str))
                    .find(|url| !url.is_empty())
                {
                    return Some(url.to_string());
                }
            }
            object.values().find_map(find_thumbnail)
        }
        Value::Array(items) => items.iter().find_map(find_thumbnail),
        _ => None,
    }
}

fn validate_remote_address(address: &str) -> Result<String, String> {
    let address = address.trim();
    let address = if address.starts_with("http://") {
        address.to_string()
    } else {
        format!("http://{address}")
    };
    let mut url = reqwest::Url::parse(&address).map_err(|_| "Enter a valid Android LAN address".to_string())?;
    let only_token_query = url
        .query_pairs()
        .all(|(k, _)| k.eq_ignore_ascii_case("token"));
    if url.scheme() != "http"
        || !url.username().is_empty()
        || url.password().is_some()
        || url.path() != "/"
        || (url.query().is_some() && !only_token_query)
        || url.fragment().is_some()
    {
        return Err("Use the Android device's local IPv4 address".to_string());
    }

    let host = url
        .host_str()
        .ok_or_else(|| "Android LAN address is missing an IP address".to_string())?;
    let ip = host
        .parse::<IpAddr>()
        .map_err(|_| "Use the Android device's local IPv4 address".to_string())?;
    let is_local = match ip {
        IpAddr::V4(ip) => ip.is_private() || ip.is_loopback() || ip.is_link_local(),
        IpAddr::V6(ip) => {
            ip.is_loopback()
                || ip.is_unicast_link_local()
                || (ip.segments()[0] & 0xfe00) == 0xfc00
        }
    };
    if !is_local {
        return Err("The remote must be on a private local network".to_string());
    }
    match url.port() {
        Some(8765) => {}
        Some(_) => return Err("Spitify Remote uses port 8765".to_string()),
        None => url
            .set_port(Some(8765))
            .map_err(|_| "Could not set the Spitify Remote port".to_string())?,
    }
    Ok(url.as_str().trim_end_matches('/').to_string())
}

fn remote_client() -> Result<reqwest::Client, String> {
    reqwest::Client::builder()
        .user_agent(format!("Spitify-Desktop/{APP_VERSION}"))
        .timeout(Duration::from_secs(5))
        .build()
        .map_err(|error| error.to_string())
}

async fn remote_json<T: for<'de> Deserialize<'de>>(
    address: &str,
    token: &str,
    method: reqwest::Method,
    path: &str,
    body: Option<Value>,
) -> Result<T, String> {
    let address = validate_remote_address(address)?;
    let client = remote_client()?;
    let mut request = client
        .request(method, format!("{address}{path}"))
        .bearer_auth(token);
    if let Some(body) = body {
        request = request.json(&body);
    }
    let response = request
        .send()
        .await
        .map_err(|error| format!("Android disconnected or timed out: {error}"))?;
    if !response.status().is_success() {
        return Err(format!("Android Remote returned HTTP {}", response.status()));
    }
    response
        .json()
        .await
        .map_err(|error| format!("Invalid Android Remote response: {error}"))
}

#[tauri::command]
async fn discover_remote_devices() -> Result<Vec<RemoteDevice>, String> {
    tauri::async_runtime::spawn_blocking(|| {
        let socket = UdpSocket::bind(SocketAddr::from((Ipv4Addr::UNSPECIFIED, 0)))
            .map_err(|error| format!("Could not open LAN discovery socket: {error}"))?;
        socket
            .set_broadcast(true)
            .map_err(|error| format!("Could not enable LAN broadcast: {error}"))?;
        socket
            .set_read_timeout(Some(Duration::from_millis(250)))
            .map_err(|error| format!("Could not configure LAN discovery: {error}"))?;

        let destination = SocketAddr::from((Ipv4Addr::BROADCAST, 8766));
        let mut devices = Vec::new();
        let mut seen = HashSet::new();
        let mut buffer = [0u8; 1024];
        let discovery_started = Instant::now();
        while discovery_started.elapsed() < Duration::from_secs(2) {
            socket
                .send_to(b"SPITIFY_DISCOVER_V1", destination)
                .map_err(|error| format!("LAN discovery broadcast failed: {error}"))?;
            let response_deadline = Instant::now() + Duration::from_millis(500);
            while Instant::now() < response_deadline {
                match socket.recv_from(&mut buffer) {
                    Ok((length, sender)) => {
                        let Ok(payload) = serde_json::from_slice::<Value>(&buffer[..length]) else {
                            continue;
                        };
                        if payload.get("service").and_then(Value::as_str) != Some("spitify-remote")
                            || payload.get("version").and_then(Value::as_u64) != Some(1)
                            || payload.get("port").and_then(Value::as_u64) != Some(8765)
                        {
                            continue;
                        }
                        let address = format!("http://{}:8765", sender.ip());
                        if !seen.insert(address.clone()) {
                            continue;
                        }
                        let name = payload
                            .get("deviceName")
                            .and_then(Value::as_str)
                            .filter(|name| !name.trim().is_empty())
                            .unwrap_or("Android device")
                            .to_string();
                        devices.push(RemoteDevice { name, address });
                    }
                    Err(error)
                        if matches!(
                            error.kind(),
                            std::io::ErrorKind::WouldBlock | std::io::ErrorKind::TimedOut
                        ) =>
                    {
                        break;
                    }
                    Err(error) => return Err(format!("LAN discovery failed: {error}")),
                }
            }
        }
        Ok(devices)
    })
    .await
    .map_err(|error| format!("LAN discovery task failed: {error}"))?
}

#[tauri::command]
async fn pair_remote_device(address: String, device_name: String) -> Result<RemoteConnection, String> {
    let address = validate_remote_address(&address)?;
    let client = remote_client()?;
    let response = client
        .post(format!("{address}/api/pair"))
        .json(&json!({ "deviceName": device_name.trim() }))
        .send()
        .await
        .map_err(|error| format!("Could not connect to Android: {error}"))?;
    if !response.status().is_success() {
        return Err(format!("Android pairing returned HTTP {}", response.status()));
    }
    let payload: Value = response
        .json()
        .await
        .map_err(|error| format!("Invalid Android pairing response: {error}"))?;
    let token = payload
        .get("token")
        .and_then(Value::as_str)
        .filter(|token| !token.is_empty())
        .ok_or_else(|| "Android did not return a pairing token".to_string())?;
    let _status: RemoteStatus = remote_json(
        &address,
        token,
        reqwest::Method::GET,
        "/api/status",
        None,
    )
    .await?;
    Ok(RemoteConnection {
        name: "Spitify Android".to_string(),
        address,
        token: token.to_string(),
    })
}

#[tauri::command]
async fn get_remote_status(address: String, token: String) -> Result<RemoteStatus, String> {
    remote_json(&address, &token, reqwest::Method::GET, "/api/status", None).await
}

#[tauri::command]
async fn get_remote_queue(address: String, token: String) -> Result<RemoteQueue, String> {
    remote_json(&address, &token, reqwest::Method::GET, "/api/queue", None).await
}

#[tauri::command]
async fn control_remote(
    address: String,
    token: String,
    command: String,
    position_ms: Option<u64>,
    volume: Option<f32>,
) -> Result<(), String> {
    let path = match command.as_str() {
        "play" => "/api/play",
        "pause" => "/api/pause",
        "next" => "/api/next",
        "previous" => "/api/previous",
        "seek" => "/api/seek",
        "volume" => "/api/volume",
        _ => return Err("Unsupported remote command".to_string()),
    };
    let body = match command.as_str() {
        "seek" => Some(json!({
            "positionMs": position_ms.ok_or_else(|| "Missing seek position".to_string())?
        })),
        "volume" => {
            let volume = volume.ok_or_else(|| "Missing volume level".to_string())?;
            if !volume.is_finite() {
                return Err("Invalid volume level".to_string());
            }
            Some(json!({ "volume": volume.clamp(0.0, 1.0) }))
        }
        _ => None,
    };
    let address = validate_remote_address(&address)?;
    let client = remote_client()?;
    let response = client
        .post(format!("{address}{path}"))
        .bearer_auth(token)
        .json(&body.unwrap_or(Value::Null))
        .send()
        .await
        .map_err(|error| format!("Android disconnected or timed out: {error}"))?;
    if !response.status().is_success() {
        return Err(format!("Android Remote returned HTTP {}", response.status()));
    }
    Ok(())
}

#[tauri::command]
fn open_external_url(url: String) -> Result<(), String> {
    let allowed = url.starts_with("https://spitify-website.vercel.app")
        || url.starts_with("https://t.me/SpitifyMusic")
        || url.starts_with("https://discord.gg/zm5jhjxZqR");
    if !allowed {
        return Err("Unsupported external URL".to_string());
    }
    #[cfg(target_os = "windows")]
    {
        std::process::Command::new("cmd")
            .args(["/C", "start", "", &url])
            .spawn()
            .map_err(|error| error.to_string())?;
    }
    #[cfg(target_os = "macos")]
    {
        std::process::Command::new("open")
            .arg(&url)
            .spawn()
            .map_err(|error| error.to_string())?;
    }
    #[cfg(all(unix, not(target_os = "macos")))]
    {
        std::process::Command::new("xdg-open")
            .arg(&url)
            .spawn()
            .map_err(|error| error.to_string())?;
    }
    Ok(())
}

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct LocalDeviceAudioTrack {
    video_id: String,
    title: String,
    artist: String,
    album: String,
    format_badge: String,
    file_size_bytes: u64,
    local_url: String,
    modified_at_ms: u64,
    is_device_file: bool,
}

#[tauri::command]
fn scan_local_downloads(extra_folders: Option<Vec<String>>) -> Vec<LocalDeviceAudioTrack> {
    let mut dirs = Vec::new();
    if let Ok(home) = std::env::var("USERPROFILE").or_else(|_| std::env::var("HOME")) {
        let base = std::path::PathBuf::from(home);
        dirs.push(base.join("Music"));
        dirs.push(base.join("Downloads"));
        dirs.push(base.join("Music").join("Spitify"));
        dirs.push(base.join("Downloads").join("Spitify"));
    }
    if let Some(extras) = extra_folders {
        for raw in extras {
            let trimmed = raw.trim();
            if !trimmed.is_empty() {
                dirs.push(std::path::PathBuf::from(trimmed));
            }
        }
    }

    let mut seen = std::collections::HashSet::<String>::new();
    let mut out = Vec::<LocalDeviceAudioTrack>::new();

    fn walk_audio(
        dir: &std::path::Path,
        depth: usize,
        seen: &mut std::collections::HashSet<String>,
        out: &mut Vec<LocalDeviceAudioTrack>,
    ) {
        if depth > 3 || out.len() >= 250 {
            return;
        }
        let Ok(entries) = std::fs::read_dir(dir) else { return };
        for entry in entries.flatten() {
            if out.len() >= 250 {
                break;
            }
            let path = entry.path();
            if path.is_dir() {
                walk_audio(&path, depth + 1, seen, out);
                continue;
            }
            let ext = path
                .extension()
                .and_then(|s| s.to_str())
                .map(|s| s.to_ascii_lowercase())
                .unwrap_or_default();
            let badge = match ext.as_str() {
                "mp3" => "MP3",
                "flac" => "FLAC",
                "m4a" | "mp4" => "M4A",
                "opus" => "OPUS",
                "ogg" => "OGG",
                "wav" => "WAV",
                "aac" => "AAC",
                "alac" => "ALAC",
                "aiff" => "AIFF",
                "webm" => "WEBM",
                _ => continue,
            };
            let Ok(meta) = entry.metadata() else { continue };
            if !meta.is_file() || meta.len() < 16384 {
                continue;
            }
            let full_str = path.to_string_lossy().to_string();
            let norm = full_str.to_ascii_lowercase();
            if !seen.insert(norm) {
                continue;
            }
            let stem = path
                .file_stem()
                .and_then(|s| s.to_str())
                .unwrap_or("Brano locale")
                .to_string();
            let (artist, title) = if let Some((a, t)) = stem.split_once(" - ") {
                (
                    if a.trim().is_empty() { "Dispositivo".to_string() } else { a.trim().to_string() },
                    if t.trim().is_empty() { stem.clone() } else { t.trim().to_string() },
                )
            } else {
                ("Dispositivo".to_string(), stem)
            };
            let album = path
                .parent()
                .and_then(|p| p.file_name())
                .and_then(|s| s.to_str())
                .unwrap_or("Locale")
                .to_string();
            let modified_at_ms = meta
                .modified()
                .ok()
                .and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok())
                .map(|d| d.as_millis() as u64)
                .unwrap_or(0);
            let url_path = format!("file:///{}", full_str.replace('\\', "/"));
            out.push(LocalDeviceAudioTrack {
                video_id: format!("device-{}", out.len() + 1),
                title,
                artist,
                album,
                format_badge: badge.to_string(),
                file_size_bytes: meta.len(),
                local_url: url_path,
                modified_at_ms,
                is_device_file: true,
            });
        }
    }

    for d in dirs {
        walk_audio(&d, 0, &mut seen, &mut out);
    }
    out.sort_by(|a, b| b.modified_at_ms.cmp(&a.modified_at_ms));
    out
}

fn unified_backup_file_path() -> std::path::PathBuf {
    let home = std::env::var_os("USERPROFILE")
        .or_else(|| std::env::var_os("HOME"))
        .map(std::path::PathBuf::from)
        .unwrap_or_else(|| std::path::PathBuf::from("."));
    let dir = home.join(".spitify");
    let _ = std::fs::create_dir_all(&dir);
    dir.join("unified-account-backup.json")
}

fn read_unified_backup_disk() -> Option<Value> {
    let file = unified_backup_file_path();
    let raw = std::fs::read_to_string(file).ok()?;
    serde_json::from_str::<Value>(&raw).ok()
}

fn save_unified_backup_disk(backup: &Value) -> Result<(), String> {
    if !backup.is_object() {
        return Err("Invalid backup payload".to_string());
    }
    let file = unified_backup_file_path();
    let tmp = file.with_extension("json.tmp");
    let serialized = serde_json::to_string_pretty(backup).map_err(|e| e.to_string())?;
    std::fs::write(&tmp, serialized).map_err(|e| e.to_string())?;
    if std::fs::rename(&tmp, &file).is_err() {
        std::fs::copy(&tmp, &file).map_err(|e| e.to_string())?;
        let _ = std::fs::remove_file(&tmp);
    }
    Ok(())
}

#[tauri::command]
async fn get_unified_backup() -> Result<Value, String> {
    Ok(json!({ "backup": read_unified_backup_disk() }))
}

#[tauri::command]
async fn save_unified_backup(backup: Value) -> Result<Value, String> {
    save_unified_backup_disk(&backup)?;
    Ok(json!({ "ok": true }))
}

#[tauri::command]
async fn pull_remote_account_backup(address: String, token: String) -> Result<Value, String> {
    let address = validate_remote_address(&address)?;
    let backup: Value = remote_json(
        &address,
        &token,
        reqwest::Method::GET,
        "/api/account-backup",
        None,
    )
    .await?;
    let _ = save_unified_backup_disk(&backup);
    Ok(json!({ "backup": backup }))
}

#[tauri::command]
async fn resolve_yt_profile_handle(handle: String) -> Result<Value, String> {
    let trimmed = handle
        .trim()
        .trim_start_matches("https://www.youtube.com/")
        .trim_start_matches("https://music.youtube.com/")
        .trim_start_matches('@')
        .split(&['/', '?', '#'][..])
        .next()
        .unwrap_or("")
        .trim()
        .to_string();
    if trimmed.is_empty() {
        return Ok(json!({ "displayName": "", "handle": "", "avatarUrl": Value::Null }));
    }
    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(7))
        .build()
        .map_err(|e| e.to_string())?;
    let url = format!("https://www.youtube.com/@{trimmed}");
    let resp = client
        .get(&url)
        .header(
            reqwest::header::USER_AGENT,
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36",
        )
        .send()
        .await;
    if let Ok(r) = resp {
        if r.status().is_success() {
            if let Ok(html) = r.text().await {
                let extract_meta = |prop: &str| -> Option<String> {
                    let needle = format!("property=\"{prop}\" content=\"");
                    let idx = html.find(&needle)?;
                    let rest = &html[idx + needle.len()..];
                    let end = rest.find('"')?;
                    Some(rest[..end].replace("&amp;", "&"))
                };
                let avatar = extract_meta("og:image").filter(|u| u.starts_with("http"));
                let title = extract_meta("og:title")
                    .map(|s| s.trim_end_matches(" - YouTube").trim().to_string())
                    .filter(|s| !s.is_empty())
                    .unwrap_or_else(|| trimmed.clone());
                return Ok(json!({
                    "displayName": title,
                    "handle": format!("@{trimmed}"),
                    "avatarUrl": avatar,
                }));
            }
        }
    }
    Ok(json!({
        "displayName": trimmed,
        "handle": format!("@{trimmed}"),
        "avatarUrl": Value::Null,
    }))
}

fn main() {
    let hub = DesktopRemoteHub::new();
    let hub_for_setup = hub.clone();
    tauri::Builder::default()
        .manage(hub)
        .setup(move |app| {
            spawn_desktop_remote_servers(hub_for_setup.clone(), app.handle().clone());
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            search_music,
            resolve_stream,
            fetch_lyrics,
            get_desktop_remote_info,
            regenerate_desktop_remote_token,
            sync_desktop_playback_state,
            discover_remote_devices,
            pair_remote_device,
            get_remote_status,
            get_remote_queue,
            control_remote,
            open_external_url,
            scan_local_downloads,
            get_unified_backup,
            save_unified_backup,
            pull_remote_account_backup,
            resolve_yt_profile_handle
        ])
        .run(tauri::generate_context!())
        .expect("error while running Spitify Desktop");
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn websocket_accept_matches_rfc6455_vector() {
        assert_eq!(
            ws_accept_key("dGhlIHNhbXBsZSBub25jZQ=="),
            "s3pPLMBiTxaQ9kYGzzhZRbK+xOo="
        );
    }

    #[test]
    fn websocket_text_frame_encodes_short_and_extended_lengths() {
        let short = encode_ws_text_frame("hi");
        assert_eq!(&short[..2], &[0x81, 2]);
        assert_eq!(&short[2..], b"hi");

        let medium_payload = "a".repeat(300);
        let medium = encode_ws_text_frame(&medium_payload);
        assert_eq!(&medium[..4], &[0x81, 126, 0x01, 0x2C]);
        assert_eq!(medium.len(), 304);
    }
}
