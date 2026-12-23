use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::collections::HashSet;
use std::net::{IpAddr, Ipv4Addr, SocketAddr, UdpSocket};
use std::time::{Duration, Instant};

const MUSIC_API: &str = "https://music.youtube.com/youtubei/v1";
const API_KEY: &str = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30";
const CLIENT_VERSION: &str = "1.20260707.12.00";
const USER_AGENT: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0";
const RELEASES_API_URL: &str = "https://api.github.com/repos/gabribufo-sudo/Spitify/releases/latest";
const RELEASES_PAGE_URL: &str = "https://github.com/gabribufo-sudo/Spitify/releases";
const APP_VERSION: &str = env!("CARGO_PKG_VERSION");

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
struct UpdateCheckResult {
    current_version: String,
    latest_version: String,
    update_available: bool,
    release_url: String,
    download_url: Option<String>,
    release_notes: String,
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

#[tauri::command]
async fn resolve_stream(video_id: String) -> Result<Stream, String> {
    let video_id = video_id.trim();
    if video_id.is_empty() {
        return Err("Missing track id".to_string());
    }

    let response = post_client()?
        .post(format!("{MUSIC_API}/player?key={API_KEY}&prettyPrint=false"))
        .header("Origin", "https://music.youtube.com")
        .header("Referer", "https://music.youtube.com/")
        .json(&json!({
            "context": client_context(),
            "videoId": video_id,
            "contentCheckOk": true,
            "racyCheckOk": true
        }))
        .send()
        .await
        .map_err(|error| format!("Stream request failed: {error}"))?;

    if !response.status().is_success() {
        return Err(format!("YouTube Music returned HTTP {}", response.status()));
    }

    let body: Value = response
        .json()
        .await
        .map_err(|error| format!("Invalid player response: {error}"))?;

    let formats = body
        .pointer("/streamingData/adaptiveFormats")
        .and_then(Value::as_array)
        .ok_or_else(|| {
            body.pointer("/playabilityStatus/reason")
                .and_then(Value::as_str)
                .unwrap_or("No playable audio format was returned")
                .to_string()
        })?;

    let mut candidates: Vec<&Value> = formats
        .iter()
        .filter(|format| {
            format
                .get("mimeType")
                .and_then(Value::as_str)
                .is_some_and(|mime| mime.starts_with("audio/"))
                && format.get("url").and_then(Value::as_str).is_some()
        })
        .collect();
    candidates.sort_by_key(|format| {
        std::cmp::Reverse(
            format
                .get("bitrate")
                .and_then(Value::as_u64)
                .unwrap_or_default(),
        )
    });

    let format = candidates
        .first()
        .ok_or_else(|| "No direct audio URL was returned for this track".to_string())?;
    Ok(Stream {
        url: format["url"].as_str().unwrap_or_default().to_string(),
        mime_type: format["mimeType"]
            .as_str()
            .unwrap_or("audio/mp4")
            .to_string(),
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

    let columns = renderer
        .get("flexColumns")
        .and_then(Value::as_array)?;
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

fn parse_version_parts(version: &str) -> Vec<u32> {
    version
        .trim()
        .trim_start_matches(['v', 'V'])
        .split('-')
        .next()
        .unwrap_or_default()
        .split('.')
        .filter_map(|part| part.parse::<u32>().ok())
        .collect()
}

fn is_newer_version(remote: &str, local: &str) -> bool {
    let r = parse_version_parts(remote);
    let l = parse_version_parts(local);
    if r.is_empty() || l.is_empty() {
        return false;
    }
    let len = r.len().max(l.len());
    for i in 0..len {
        let rv = r.get(i).copied().unwrap_or(0);
        let lv = l.get(i).copied().unwrap_or(0);
        if rv > lv {
            return true;
        }
        if rv < lv {
            return false;
        }
    }
    false
}

#[tauri::command]
async fn check_for_updates() -> Result<UpdateCheckResult, String> {
    let client = reqwest::Client::builder()
        .user_agent(format!("Spitify-Desktop/{APP_VERSION}"))
        .build()
        .map_err(|error| error.to_string())?;

    let response = client
        .get(RELEASES_API_URL)
        .header("Accept", "application/vnd.github+json")
        .send()
        .await
        .map_err(|error| format!("Update check failed: {error}"))?;

    if !response.status().is_success() {
        return Err(format!("GitHub returned HTTP {}", response.status()));
    }

    let body: Value = response
        .json()
        .await
        .map_err(|error| format!("Invalid GitHub release response: {error}"))?;

    let tag_name = body
        .get("tag_name")
        .and_then(Value::as_str)
        .unwrap_or_default();
    let clean_tag = tag_name.trim().trim_start_matches(['v', 'V']).to_string();
    let release_url = body
        .get("html_url")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .unwrap_or(RELEASES_PAGE_URL)
        .to_string();
    let release_notes = body
        .get("body")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_string();

    let assets = body
        .get("assets")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();

    let download_url = assets
        .iter()
        .filter_map(|asset| {
            let name = asset.get("name").and_then(Value::as_str)?.to_lowercase();
            let url = asset.get("browser_download_url").and_then(Value::as_str)?;
            let score = if name.ends_with(".zip") && name.contains("windows") {
                3
            } else if name.ends_with(".zip") && name.contains("spitify") {
                2
            } else if name.ends_with("-setup.exe") {
                1
            } else {
                0
            };
            (score > 0).then(|| (score, url.to_string()))
        })
        .max_by_key(|(score, _)| *score)
        .map(|(_, url)| url);

    let update_available = is_newer_version(&clean_tag, APP_VERSION);

    Ok(UpdateCheckResult {
        current_version: APP_VERSION.to_string(),
        latest_version: clean_tag,
        update_available,
        release_url,
        download_url,
        release_notes,
    })
}

fn validate_remote_address(address: &str) -> Result<String, String> {
    let address = address.trim();
    let address = if address.starts_with("http://") {
        address.to_string()
    } else {
        format!("http://{address}")
    };
    let mut url = reqwest::Url::parse(&address).map_err(|_| "Enter a valid Android LAN address".to_string())?;
    if url.scheme() != "http"
        || !url.username().is_empty()
        || url.password().is_some()
        || url.path() != "/"
        || url.query().is_some()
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
    let status: RemoteStatus = remote_json(
        &address,
        token,
        reqwest::Method::GET,
        "/api/status",
        None,
    )
    .await?;
    let _ = status;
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
    if !url.starts_with("https://github.com/") {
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

fn main() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![
            search_music,
            resolve_stream,
            check_for_updates,
            discover_remote_devices,
            pair_remote_device,
            get_remote_status,
            get_remote_queue,
            control_remote,
            open_external_url
        ])
        .run(tauri::generate_context!())
        .expect("error while running Spitify Desktop");
}
