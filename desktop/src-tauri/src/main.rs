use serde::Serialize;
use serde_json::{json, Value};
use std::collections::HashSet;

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
            open_external_url
        ])
        .run(tauri::generate_context!())
        .expect("error while running Spitify Desktop");
}
