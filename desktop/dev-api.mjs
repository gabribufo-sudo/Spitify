import crypto from "node:crypto";
import dgram from "node:dgram";
import fs from "node:fs";
import net from "node:net";
import os from "node:os";
import path from "node:path";

const MUSIC_API = "https://music.youtube.com/youtubei/v1";
const YT_WWW_API = "https://www.youtube.com/youtubei/v1";
const API_KEY = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30";
const VR_API_KEY = "AIzaSyD-p045F_WzU-vA_YgX20SCx4KAo";
const VISIONOS_API_KEY = "AIzaSyB-63vPrdThhKuerbB2N_l7Kwwcxj6yUAc";
const WEB_REMIX_VER = "1.20260707.12.00";
const WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0";
const VR_VER = "1.60.19";
const VR_UA = `com.google.android.apps.youtube.vr.oculus/${VR_VER} (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1) gzip`;
const VISIONOS_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15";
const DESKTOP_WS_PORT = 8767;
const DESKTOP_DISCOVERY_PORT = 8768;
const WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";

let cachedVisitorData = "";
let cachedVisitorAt = 0;

async function getVisitorData() {
  if (cachedVisitorData && Date.now() - cachedVisitorAt < 30 * 60_000) return cachedVisitorData;
  try {
    const r = await fetch("https://music.youtube.com/sw.js_data", {
      headers: { "User-Agent": WEB_UA, Accept: "*/*" },
      signal: AbortSignal.timeout(5000),
    });
    if (r.ok) {
      const txt = await r.text();
      const m = txt.match(/"(Cg[a-zA-Z0-9_%-]{10,})"/);
      if (m?.[1]) {
        cachedVisitorData = m[1];
        cachedVisitorAt = Date.now();
        return cachedVisitorData;
      }
    }
  } catch {}
  try {
    const r = await fetch("https://music.youtube.com/", {
      headers: { "User-Agent": WEB_UA },
      signal: AbortSignal.timeout(5000),
    });
    if (r.ok) {
      const html = await r.text();
      const m = html.match(/"VISITOR_DATA"\s*:\s*"([^"]+)"/);
      if (m?.[1]) {
        cachedVisitorData = m[1];
        cachedVisitorAt = Date.now();
        return cachedVisitorData;
      }
    }
  } catch {}
  return cachedVisitorData;
}

function upscaleArtwork(url) {
  if (!url) return null;
  return url
    .replace(/=w\d+-h\d+[^&]*/i, "=w544-h544-l90-rj")
    .replace(/=s\d+[^&]*/i, "=s544-c-k-c0x00ffffff-no-rj");
}

function textInColumn(col) {
  const flex = col?.musicResponsiveListItemFlexColumnRenderer?.text;
  if (!flex) return "";
  if (Array.isArray(flex.runs)) return flex.runs.map((r) => r.text || "").join("");
  return flex.simpleText || "";
}

function findWatchId(obj) {
  if (!obj || typeof obj !== "object") return null;
  if (obj.watchEndpoint?.videoId) return obj.watchEndpoint.videoId;
  if (Array.isArray(obj)) {
    for (const item of obj) {
      const id = findWatchId(item);
      if (id) return id;
    }
    return null;
  }
  for (const val of Object.values(obj)) {
    const id = findWatchId(val);
    if (id) return id;
  }
  return null;
}

function findThumbnail(obj) {
  if (!obj || typeof obj !== "object") return null;
  if (Array.isArray(obj.thumbnails)) {
    for (let i = obj.thumbnails.length - 1; i >= 0; i--) {
      const u = obj.thumbnails[i]?.url;
      if (u) return upscaleArtwork(u);
    }
  }
  if (Array.isArray(obj)) {
    for (const item of obj) {
      const u = findThumbnail(item);
      if (u) return u;
    }
    return null;
  }
  for (const val of Object.values(obj)) {
    const u = findThumbnail(val);
    if (u) return u;
  }
  return null;
}

function parseTrack(renderer) {
  const videoId = renderer?.playlistItemData?.videoId || findWatchId(renderer);
  if (!videoId) return null;
  const cols = renderer?.flexColumns;
  if (!Array.isArray(cols) || cols.length === 0) return null;
  const title = textInColumn(cols[0]).trim();
  if (!title) return null;
  const rawMeta = textInColumn(cols[1]).trim();
  const parts = rawMeta.split(" • ").map((s) => s.trim()).filter(Boolean);
  const filteredParts = parts.filter(
    (p) => !/^(brano|song|video|episodio|episode|podcast|\d+:\d+|\d+[.,]?\d*\s*(mln|k|m)?\s*(riproduzioni|views|ascolti))/i.test(p),
  );
  const artist = filteredParts[0] || parts[0] || "Artista";
  const album = textInColumn(cols[2]).trim() || filteredParts[1] || "";
  const artworkUrl = findThumbnail(renderer);
  return { videoId, title, artist, album, artworkUrl };
}

function collectTracks(node, out, seen) {
  if (!node || typeof node !== "object") return;
  if (Array.isArray(node)) {
    for (const item of node) collectTracks(item, out, seen);
    return;
  }
  if (node.musicResponsiveListItemRenderer) {
    const t = parseTrack(node.musicResponsiveListItemRenderer);
    if (t && !seen.has(t.videoId)) {
      seen.add(t.videoId);
      out.push(t);
    }
  }
  for (const val of Object.values(node)) collectTracks(val, out, seen);
}

async function searchMusic(query, kind = "songs") {
  const q = String(query || "").trim();
  if (!q) return [];
  const payload = {
    context: {
      client: { clientName: "WEB_REMIX", clientVersion: WEB_REMIX_VER, hl: "it", gl: "IT" },
    },
    query: q,
  };
  if (kind === "songs") {
    payload.params = "EgWKAQIIAWoKEAkQBRAKEAMQBA==";
  } else if (kind === "podcasts") {
    payload.params = "EgWKAQJIAWoSEBEQAxAQEAUQChAOEAkQBBAV";
  }
  const resp = await fetch(`${MUSIC_API}/search?key=${API_KEY}&prettyPrint=false`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Origin: "https://music.youtube.com",
      Referer: "https://music.youtube.com/",
      "User-Agent": WEB_UA,
    },
    body: JSON.stringify(payload),
    signal: AbortSignal.timeout(8000),
  });
  if (!resp.ok) throw new Error(`YouTube Music HTTP ${resp.status}`);
  const body = await resp.json();
  const out = [];
  const seen = new Set();
  collectTracks(body, out, seen);
  if (out.length === 0 && kind !== "all") {
    return searchMusic(q, "all");
  }
  return out.slice(0, 30);
}

async function resolveStreamRaw(videoId) {
  const id = String(videoId || "").trim();
  if (!id) throw new Error("Missing track id");

  const visitorData = await getVisitorData();
  const baseHeaders = visitorData ? { "X-Goog-Visitor-Id": visitorData } : {};

  const clients = [
    {
      url: `${YT_WWW_API}/player?key=${VISIONOS_API_KEY}&prettyPrint=false`,
      ua: VISIONOS_UA,
      headers: { ...baseHeaders, "X-YouTube-Client-Name": "101", "X-YouTube-Client-Version": "0.1" },
      body: {
        context: {
          client: {
            clientName: "VISIONOS",
            clientVersion: "0.1",
            deviceMake: "Apple",
            deviceModel: "RealityDevice14,1",
            osName: "visionOS",
            osVersion: "1.3.21O771",
            hl: "en",
            gl: "US",
            ...(visitorData ? { visitorData } : {}),
          },
        },
        videoId: id,
        contentCheckOk: true,
        racyCheckOk: true,
      },
    },
    {
      url: `${YT_WWW_API}/player?key=${VR_API_KEY}&prettyPrint=false`,
      ua: VR_UA,
      headers: { ...baseHeaders, "X-YouTube-Client-Name": "28", "X-YouTube-Client-Version": VR_VER },
      body: {
        context: {
          client: {
            clientName: "ANDROID_VR",
            clientVersion: VR_VER,
            deviceMake: "Oculus",
            deviceModel: "Quest 3",
            osName: "Android",
            osVersion: "12",
            androidSdkVersion: 32,
            hl: "en",
            gl: "US",
            ...(visitorData ? { visitorData } : {}),
          },
        },
        videoId: id,
        contentCheckOk: true,
        racyCheckOk: true,
      },
    },
  ];

  let lastReason = "Nessun flusso audio disponibile";
  for (const cfg of clients) {
    try {
      const resp = await fetch(cfg.url, {
        method: "POST",
        headers: { "Content-Type": "application/json", "User-Agent": cfg.ua, ...cfg.headers },
        body: JSON.stringify(cfg.body),
        signal: AbortSignal.timeout(8000),
      });
      if (!resp.ok) continue;
      const body = await resp.json();
      const formats = body?.streamingData?.adaptiveFormats;
      if (!Array.isArray(formats)) {
        lastReason = body?.playabilityStatus?.reason || lastReason;
        continue;
      }
      const audioCandidates = formats
        .filter((f) => typeof f?.mimeType === "string" && f.mimeType.startsWith("audio/") && typeof f.url === "string" && f.url.length > 0)
        .sort((a, b) => {
          const aMp4 = a.mimeType.includes("audio/mp4") ? 1 : 0;
          const bMp4 = b.mimeType.includes("audio/mp4") ? 1 : 0;
          if (aMp4 !== bMp4) return bMp4 - aMp4;
          return (b.bitrate || 0) - (a.bitrate || 0);
        });
      if (audioCandidates.length > 0) {
        return {
          rawUrl: audioCandidates[0].url,
          mimeType: audioCandidates[0].mimeType || "audio/mp4",
          ua: cfg.ua,
        };
      }
    } catch (err) {
      lastReason = String(err?.message || err);
    }
  }
  throw new Error(lastReason);
}

async function fetchLyrics(title, artist) {
  const t = String(title || "").trim();
  const a = String(artist || "").trim();
  if (!t) return { syncedLyrics: null, plainLyrics: null };
  try {
    const u = new URL("https://lrclib.net/api/get");
    u.searchParams.set("track_name", t);
    u.searchParams.set("artist_name", a);
    const resp = await fetch(u, {
      headers: { "User-Agent": "SpitifyDesktop/5.9.6" },
      signal: AbortSignal.timeout(5000),
    });
    if (resp.ok) {
      const body = await resp.json();
      if (body.syncedLyrics || body.plainLyrics) {
        return { syncedLyrics: body.syncedLyrics || null, plainLyrics: body.plainLyrics || null };
      }
    }
    const su = new URL("https://lrclib.net/api/search");
    su.searchParams.set("q", `${t} ${a}`.trim());
    const sresp = await fetch(su, {
      headers: { "User-Agent": "SpitifyDesktop/5.9.6" },
      signal: AbortSignal.timeout(5000),
    });
    if (sresp.ok) {
      const arr = await sresp.json();
      if (Array.isArray(arr) && arr.length > 0) {
        const best = arr.find((x) => x.syncedLyrics) || arr[0];
        return { syncedLyrics: best.syncedLyrics || null, plainLyrics: best.plainLyrics || null };
      }
    }
  } catch {}
  return { syncedLyrics: null, plainLyrics: null };
}

function detectLanIp() {
  const ifaces = os.networkInterfaces();
  const candidates = [];
  for (const [name, list] of Object.entries(ifaces)) {
    if (!list) continue;
    const low = name.toLowerCase();
    const isVirtual = /vethernet|wsl|docker|virtual|vmware|vbox|tailscale|wireguard|tun|tap|zerotier|hamachi/.test(low);
    for (const addr of list) {
      if (addr.family !== "IPv4" || addr.internal) continue;
      const ip = addr.address;
      const isRfc1918 =
        ip.startsWith("192.168.") ||
        ip.startsWith("10.") ||
        /^172\.(1[6-9]|2\d|3[01])\./.test(ip);
      if (isRfc1918) {
        candidates.push({ ip, score: (isVirtual ? 0 : 10) + (ip.startsWith("192.168.") ? 5 : 2) });
      }
    }
  }
  candidates.sort((a, b) => b.score - a.score);
  return candidates[0]?.ip || "127.0.0.1";
}

function encodeWsText(text) {
  const payload = Buffer.from(text, "utf8");
  const len = payload.length;
  let header;
  if (len < 126) {
    header = Buffer.from([0x81, len]);
  } else if (len < 65536) {
    header = Buffer.from([0x81, 126, (len >> 8) & 0xff, len & 0xff]);
  } else {
    header = Buffer.alloc(10);
    header[0] = 0x81;
    header[1] = 127;
    header.writeBigUInt64BE(BigInt(len), 2);
  }
  return Buffer.concat([header, payload]);
}

function decodeWsFrames(buffer) {
  const messages = [];
  let offset = 0;
  while (offset + 2 <= buffer.length) {
    const b0 = buffer[offset];
    const b1 = buffer[offset + 1];
    const opcode = b0 & 0x0f;
    const masked = (b1 & 0x80) !== 0;
    let len = b1 & 0x7f;
    let pos = offset + 2;
    if (len === 126) {
      if (pos + 2 > buffer.length) break;
      len = buffer.readUInt16BE(pos);
      pos += 2;
    } else if (len === 127) {
      if (pos + 8 > buffer.length) break;
      len = Number(buffer.readBigUInt64BE(pos));
      pos += 8;
    }
    const maskLen = masked ? 4 : 0;
    if (pos + maskLen + len > buffer.length) break;
    let payload = Buffer.from(buffer.subarray(pos + maskLen, pos + maskLen + len));
    if (masked) {
      const mask = buffer.subarray(pos, pos + 4);
      for (let i = 0; i < payload.length; i++) payload[i] ^= mask[i % 4];
    }
    messages.push({ opcode, payload });
    offset = pos + maskLen + len;
  }
  return { messages, rest: buffer.subarray(offset) };
}

function createRemoteHub() {
  const state = {
    deviceName: os.hostname() || "Spitify Desktop",
    lanIp: detectLanIp(),
    token: crypto.randomBytes(4).toString("hex").toUpperCase(),
    serverReady: false,
    serverError: null,
    clients: new Set(),
    sseClients: new Set(),
    snapshot: {
      playing: false,
      title: "",
      artist: "",
      album: "",
      positionMs: 0,
      durationMs: 0,
      volume: 0.85,
      queue: [],
      queueIndex: -1,
    },
  };

  function broadcastState() {
    const frame = encodeWsText(JSON.stringify({ type: "state", deviceName: state.deviceName, ...state.snapshot }));
    for (const sock of state.clients) {
      try { sock.write(frame); } catch { state.clients.delete(sock); }
    }
  }

  function emitCommand(cmdObj) {
    const data = `data: ${JSON.stringify(cmdObj)}\n\n`;
    for (const res of state.sseClients) {
      try { res.write(data); } catch { state.sseClients.delete(res); }
    }
  }

  // RFC6455 WebSocket server on port 8767 for Phone -> PC control
  const wsServer = net.createServer((socket) => {
    let upgraded = false;
    let pending = Buffer.alloc(0);
    socket.on("data", (chunk) => {
      if (!upgraded) {
        const req = chunk.toString("utf8");
        const firstLine = req.split("\r\n")[0] || "";
        const pathPart = firstLine.split(" ")[1] || "";
        const qs = new URLSearchParams(pathPart.split("?")[1] || "");
        if (qs.get("token") !== state.token) {
          socket.end("HTTP/1.1 401 Unauthorized\r\nContent-Length: 0\r\n\r\n");
          return;
        }
        const keyMatch = req.match(/Sec-WebSocket-Key:\s*([^\r\n]+)/i);
        if (!keyMatch) {
          socket.end("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\n\r\n");
          return;
        }
        const accept = crypto.createHash("sha1").update(keyMatch[1].trim() + WS_GUID).digest("base64");
        socket.write(
          `HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ${accept}\r\n\r\n`,
        );
        upgraded = true;
        state.clients.add(socket);
        socket.write(encodeWsText(JSON.stringify({ type: "state", ...state.snapshot })));
        return;
      }
      pending = Buffer.concat([pending, chunk]);
      const { messages, rest } = decodeWsFrames(pending);
      pending = Buffer.from(rest);
      for (const m of messages) {
        if (m.opcode === 0x8) {
          socket.end();
          state.clients.delete(socket);
        } else if (m.opcode === 0x9) {
          socket.write(Buffer.concat([Buffer.from([0x8a, m.payload.length]), m.payload]));
        } else if (m.opcode === 0x1) {
          try {
            const val = JSON.parse(m.payload.toString("utf8"));
            if (val.cmd === "getState") {
              socket.write(encodeWsText(JSON.stringify({ type: "state", ...state.snapshot })));
            } else if (val.cmd === "sync_account_backup" && val.backup && typeof val.backup === "object") {
              saveUnifiedBackupToDisk(val.backup);
              emitCommand(val);
            } else {
              emitCommand(val);
            }
          } catch {}
        }
      }
    });
    socket.on("close", () => state.clients.delete(socket));
    socket.on("error", () => state.clients.delete(socket));
  });

  let boundWsPort = DESKTOP_WS_PORT;
  const tryListenWs = (port) => {
    if (port > 8799) {
      state.serverReady = false;
      state.serverError = "Porta 8767-8799 non disponibile";
      return;
    }
    const onError = (err) => {
      wsServer.removeListener("listening", onListening);
      if (err.code === "EADDRINUSE") {
        tryListenWs(port + 1);
      } else {
        state.serverReady = false;
        state.serverError = err.message;
      }
    };
    const onListening = () => {
      wsServer.removeListener("error", onError);
      boundWsPort = port;
      state.wsPort = port;
      state.serverReady = true;
      state.serverError = null;
    };
    wsServer.once("error", onError);
    wsServer.once("listening", onListening);
    wsServer.listen({ port, host: "0.0.0.0", reuseAddress: true });
  };
  tryListenWs(DESKTOP_WS_PORT);

  // UDP LAN Discovery responder on port 8768
  const udp = dgram.createSocket({ type: "udp4", reuseAddr: true });
  udp.on("error", () => {});
  udp.on("message", (msg, rinfo) => {
    if (msg.toString("utf8").trim() === "SPITIFY_DESKTOP_DISCOVER_V1") {
      const reply = Buffer.from(
        JSON.stringify({
          service: "spitify-desktop-remote",
          name: state.deviceName,
          port: state.wsPort || DESKTOP_WS_PORT,
          token: state.token,
        }),
      );
      udp.send(reply, rinfo.port, rinfo.address, () => {});
    }
  });
  try { udp.bind(DESKTOP_DISCOVERY_PORT); } catch {}

  return {
    info(force = false) {
      if (force) state.lanIp = detectLanIp();
      return {
        deviceName: state.deviceName,
        lanIp: state.lanIp,
        port: DESKTOP_WS_PORT,
        discoveryPort: DESKTOP_DISCOVERY_PORT,
        token: state.token,
        wsUrl: `ws://${state.lanIp}:${DESKTOP_WS_PORT}/?token=${state.token}`,
        connectedClients: state.clients.size,
        serverReady: state.serverReady,
        serverError: state.serverError,
      };
    },
    regenerateToken() {
      state.token = crypto.randomBytes(4).toString("hex").toUpperCase();
      for (const s of state.clients) {
        try { s.end(); } catch {}
      }
      state.clients.clear();
      return this.info(true);
    },
    updateSnapshot(snap) {
      state.snapshot = { ...state.snapshot, ...snap };
      broadcastState();
    },
    addSse(res) {
      state.sseClients.add(res);
      res.on("close", () => state.sseClients.delete(res));
    },
    close() {
      try { wsServer.close(); } catch {}
      try { udp.close(); } catch {}
    },
  };
}

async function discoverAndroidDevices() {
  return new Promise((resolve) => {
    const found = new Map();
    const sock = dgram.createSocket("udp4");
    const done = () => {
      try { sock.close(); } catch {}
      resolve(Array.from(found.values()));
    };
    const timer = setTimeout(done, 1600);
    sock.on("error", () => { clearTimeout(timer); done(); });
    sock.on("message", (msg, rinfo) => {
      try {
        const data = JSON.parse(msg.toString("utf8"));
        if (data.service === "spitify-remote") {
          const port = data.port || 8765;
          const address = `http://${rinfo.address}:${port}`;
          found.set(address, { name: data.name || "Spitify Android", address });
        }
      } catch {}
    });
    sock.bind(0, () => {
      try {
        sock.setBroadcast(true);
        const probe = Buffer.from("SPITIFY_DISCOVER_V1");
        sock.send(probe, 8765, "255.255.255.255", () => {});
      } catch {}
    });
  });
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    req.on("data", (c) => chunks.push(c));
    req.on("end", () => {
      try {
        const raw = Buffer.concat(chunks).toString("utf8");
        resolve(raw ? JSON.parse(raw) : {});
      } catch (e) {
        reject(e);
      }
    });
    req.on("error", reject);
  });
}

const LOCAL_AUDIO_EXTS = new Map([
  [".mp3", { badge: "MP3", mime: "audio/mpeg" }],
  [".flac", { badge: "FLAC", mime: "audio/flac" }],
  [".m4a", { badge: "M4A", mime: "audio/mp4" }],
  [".mp4", { badge: "M4A", mime: "audio/mp4" }],
  [".opus", { badge: "OPUS", mime: "audio/ogg" }],
  [".ogg", { badge: "OGG", mime: "audio/ogg" }],
  [".wav", { badge: "WAV", mime: "audio/wav" }],
  [".aac", { badge: "AAC", mime: "audio/aac" }],
  [".alac", { badge: "ALAC", mime: "audio/mp4" }],
  [".aiff", { badge: "AIFF", mime: "audio/aiff" }],
  [".webm", { badge: "WEBM", mime: "audio/webm" }],
]);

function unifiedBackupFilePath() {
  const dir = path.join(os.homedir(), ".spitify");
  try { fs.mkdirSync(dir, { recursive: true }); } catch {}
  return path.join(dir, "unified-account-backup.json");
}

function readUnifiedBackupFromDisk() {
  try {
    const file = unifiedBackupFilePath();
    if (!fs.existsSync(file)) return null;
    const raw = fs.readFileSync(file, "utf8");
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

function saveUnifiedBackupToDisk(backupObj) {
  try {
    if (!backupObj || typeof backupObj !== "object") return false;
    const file = unifiedBackupFilePath();
    const tmp = `${file}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(backupObj, null, 2), "utf8");
    fs.renameSync(tmp, file);
    return true;
  } catch {
    return false;
  }
}

async function resolveYouTubeProfileByHandle(rawHandle) {
  const clean = String(rawHandle || "").trim().replace(/^https?:\/\/(www\.|music\.)?youtube\.com\//i, "").replace(/^@/, "").split(/[/?#]/)[0].trim();
  if (!clean) return { displayName: "", handle: "", avatarUrl: null };
  try {
    const resp = await fetch(`https://www.youtube.com/@${encodeURIComponent(clean)}`, {
      headers: {
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36",
        "Accept-Language": "it-IT,it;q=0.9,en;q=0.8",
      },
      signal: AbortSignal.timeout(7000),
    });
    if (!resp.ok) return { displayName: clean, handle: `@${clean}`, avatarUrl: null };
    const html = await resp.text();
    const imgMatch = html.match(/<meta\s+property="og:image"\s+content="([^"]+)"/i)
      || html.match(/<link\s+rel="image_src"\s+href="([^"]+)"/i);
    const titleMatch = html.match(/<meta\s+property="og:title"\s+content="([^"]+)"/i);
    const avatarUrl = imgMatch ? imgMatch[1].replace(/&amp;/g, "&") : null;
    const displayName = titleMatch ? titleMatch[1].replace(/&amp;/g, "&").replace(/ - YouTube$/i, "").trim() : clean;
    return {
      displayName: displayName || clean,
      handle: `@${clean}`,
      avatarUrl: avatarUrl && avatarUrl.startsWith("http") ? avatarUrl : null,
    };
  } catch {
    return { displayName: clean, handle: `@${clean}`, avatarUrl: null };
  }
}

function scanLocalDeviceDownloads(localFileRegistry, extraFolders = []) {
  const home = os.homedir();
  const dirs = [
    path.join(home, "Music"),
    path.join(home, "Downloads"),
    path.join(home, "Music", "Spitify"),
    path.join(home, "Downloads", "Spitify"),
    ...(Array.isArray(extraFolders) ? extraFolders.map((p) => String(p || "").trim()).filter(Boolean) : []),
  ];
  const seen = new Set();
  const found = [];

  function walk(dir, depth) {
    if (depth > 3 || found.length >= 250) return;
    let entries;
    try {
      entries = fs.readdirSync(dir, { withFileTypes: true });
    } catch {
      return;
    }
    for (const ent of entries) {
      if (found.length >= 250) break;
      const full = path.join(dir, ent.name);
      if (ent.isDirectory()) {
        if (!ent.name.startsWith(".")) walk(full, depth + 1);
        continue;
      }
      if (!ent.isFile()) continue;
      const ext = path.extname(ent.name).toLowerCase();
      const meta = LOCAL_AUDIO_EXTS.get(ext);
      if (!meta) continue;
      const key = full.toLowerCase();
      if (seen.has(key)) continue;
      let stat;
      try {
        stat = fs.statSync(full);
      } catch {
        continue;
      }
      if (!stat.isFile() || stat.size < 16384) continue;
      seen.add(key);

      const base = path.basename(ent.name, ext);
      let artist = "Dispositivo";
      let title = base;
      if (base.includes(" - ")) {
        const idx = base.indexOf(" - ");
        artist = base.slice(0, idx).trim() || "Dispositivo";
        title = base.slice(idx + 3).trim() || base;
      }
      const token = crypto.createHash("sha1").update(key).digest("hex").slice(0, 16);
      localFileRegistry.set(token, { fullPath: full, mime: meta.mime, size: stat.size });
      found.push({
        videoId: `device-${token}`,
        title,
        artist,
        album: path.basename(path.dirname(full)),
        formatBadge: meta.badge,
        fileSizeBytes: stat.size,
        localUrl: `/__spitify_api/local_audio/${token}`,
        modifiedAtMs: Math.round(stat.mtimeMs || Date.now()),
        isDeviceFile: true,
      });
    }
  }

  for (const d of dirs) walk(d, 0);
  found.sort((a, b) => (b.modifiedAtMs || 0) - (a.modifiedAtMs || 0));
  return found;
}

export function spitifyDevApiPlugin() {
  const streamCache = new Map();
  const localFileRegistry = new Map();
  let hub = null;

  return {
    name: "spitify-dev-api",
    configureServer(server) {
      hub = createRemoteHub();
      server.httpServer?.on("close", () => hub?.close());

      server.middlewares.use(async (req, res, next) => {
        const urlStr = req.url || "";
        if (!urlStr.startsWith("/__spitify_api/")) return next();

        const parsed = new URL(urlStr, "http://127.0.0.1");
        const subPath = parsed.pathname.slice("/__spitify_api/".length);

        res.setHeader("Access-Control-Allow-Origin", "*");
        if (req.method === "OPTIONS") {
          res.statusCode = 204;
          res.end();
          return;
        }

        // SSE channel for live Phone -> PC remote commands
        if (subPath === "events") {
          res.writeHead(200, {
            "Content-Type": "text/event-stream",
            "Cache-Control": "no-cache",
            Connection: "keep-alive",
          });
          res.write(": connected\n\n");
          hub.addSse(res);
          return;
        }

        // Local PC audio file streaming (only allowlisted files from Music/Downloads/Spitify)
        if (subPath.startsWith("local_audio/")) {
          const token = subPath.slice("local_audio/".length);
          const item = localFileRegistry.get(token);
          if (!item || !fs.existsSync(item.fullPath)) {
            res.statusCode = 404;
            res.end("Not found");
            return;
          }
          try {
            const stat = fs.statSync(item.fullPath);
            const total = stat.size;
            const range = req.headers.range;
            if (typeof range === "string" && range.startsWith("bytes=")) {
              const [sStr, eStr] = range.slice(6).split("-");
              const start = Math.max(0, parseInt(sStr, 10) || 0);
              const end = eStr ? Math.min(total - 1, parseInt(eStr, 10)) : total - 1;
              if (start >= total || start > end) {
                res.statusCode = 416;
                res.end();
                return;
              }
              res.writeHead(206, {
                "Content-Type": item.mime,
                "Content-Length": end - start + 1,
                "Content-Range": `bytes ${start}-${end}/${total}`,
                "Accept-Ranges": "bytes",
                "Access-Control-Allow-Origin": "*",
              });
              fs.createReadStream(item.fullPath, { start, end }).pipe(res);
            } else {
              res.writeHead(200, {
                "Content-Type": item.mime,
                "Content-Length": total,
                "Accept-Ranges": "bytes",
                "Access-Control-Allow-Origin": "*",
              });
              fs.createReadStream(item.fullPath).pipe(res);
            }
          } catch (err) {
            res.statusCode = 500;
            res.end(String(err?.message || err));
          }
          return;
        }

        // Bounded-range audio proxy (<= 512 KB per request, matching YouTube stream rules)
        if (subPath.startsWith("stream/")) {
          const token = subPath.slice("stream/".length);
          const entry = streamCache.get(token);
          if (!entry) {
            res.statusCode = 404;
            res.end("Not found");
            return;
          }
          const isDownload = parsed.searchParams.get("download") === "1";
          const reqRange = req.headers.range;
          let rangeHeader = "bytes=0-524287";
          if (typeof reqRange === "string" && reqRange.startsWith("bytes=")) {
            const [sStr, eStr] = reqRange.slice(6).split("-");
            const start = Math.max(0, parseInt(sStr, 10) || 0);
            const maxEnd = start + 524287;
            const parsedEnd = eStr ? parseInt(eStr, 10) : NaN;
            const end = Number.isFinite(parsedEnd) ? Math.min(parsedEnd, maxEnd) : maxEnd;
            rangeHeader = `bytes=${start}-${end}`;
          }
          try {
            if (isDownload) {
              // Chunked full download (<= 512 KB per YouTube request)
              const chunks = [];
              let start = 0;
              let total = Infinity;
              let mime = entry.mimeType;
              while (start < total && chunks.length < 40) {
                const end = Math.min(start + 524287, total - 1);
                const r = await fetch(entry.rawUrl, {
                  headers: { "User-Agent": entry.ua, Range: `bytes=${start}-${end}` },
                  signal: AbortSignal.timeout(15000),
                });
                if (!r.ok && r.status !== 206) break;
                mime = r.headers.get("content-type") || mime;
                const cr = r.headers.get("content-range");
                if (cr) {
                  const m = cr.match(/\/(\d+)$/);
                  if (m) total = parseInt(m[1], 10);
                }
                const buf = Buffer.from(await r.arrayBuffer());
                if (buf.length === 0) break;
                chunks.push(buf);
                start += buf.length;
                if (buf.length < 524288) break;
              }
              const full = Buffer.concat(chunks);
              res.writeHead(200, {
                "Content-Type": mime,
                "Content-Length": full.length,
                "Access-Control-Allow-Origin": "*",
              });
              res.end(full);
              return;
            }

            const upstream = await fetch(entry.rawUrl, {
              headers: { "User-Agent": entry.ua, Range: rangeHeader },
              signal: AbortSignal.timeout(15000),
            });
            const ct = upstream.headers.get("content-type") || entry.mimeType;
            const cr = upstream.headers.get("content-range");
            const buf = Buffer.from(await upstream.arrayBuffer());
            const headers = {
              "Content-Type": ct,
              "Content-Length": buf.length,
              "Accept-Ranges": "bytes",
              "Access-Control-Allow-Origin": "*",
            };
            if (cr) headers["Content-Range"] = cr;
            res.writeHead(upstream.status === 206 ? 206 : 200, headers);
            res.end(req.method === "HEAD" ? undefined : buf);
          } catch (err) {
            res.statusCode = 502;
            res.end(String(err?.message || err));
          }
          return;
        }

        // JSON RPC endpoint matching Tauri invoke commands
        const sendJson = (code, payload) => {
          res.writeHead(code, { "Content-Type": "application/json" });
          res.end(JSON.stringify(payload));
        };

        try {
          const body = req.method === "POST" ? await readJsonBody(req) : {};
          switch (subPath) {
            case "get_unified_backup": {
              return sendJson(200, { backup: readUnifiedBackupFromDisk() });
            }
            case "save_unified_backup": {
              const ok = saveUnifiedBackupToDisk(body.backup);
              return sendJson(200, { ok });
            }
            case "resolve_yt_profile_handle": {
              const profile = await resolveYouTubeProfileByHandle(body.handle);
              return sendJson(200, profile);
            }
            case "pull_remote_account_backup": {
              const addr = String(body.address || "").trim().replace(/\/+$/, "");
              const base = addr.startsWith("http://") ? addr : `http://${addr}`;
              const r = await fetch(`${base}/api/account-backup`, {
                headers: { Authorization: `Bearer ${body.token}` },
                signal: AbortSignal.timeout(6000),
              });
              if (!r.ok) return sendJson(502, { error: `Android HTTP ${r.status}` });
              const backup = await r.json();
              saveUnifiedBackupToDisk(backup);
              return sendJson(200, { backup });
            }
            case "scan_local_downloads": {
              const items = scanLocalDeviceDownloads(localFileRegistry, body.extraFolders || []);
              return sendJson(200, items);
            }
            case "search_music": {
              const tracks = await searchMusic(body.query, body.kind || "songs");
              return sendJson(200, tracks);
            }
            case "resolve_stream": {
              const info = await resolveStreamRaw(body.videoId);
              const token = crypto.randomBytes(8).toString("hex");
              streamCache.set(token, info);
              if (streamCache.size > 48) {
                const firstKey = streamCache.keys().next().value;
                streamCache.delete(firstKey);
              }
              return sendJson(200, {
                url: `/__spitify_api/stream/${token}`,
                mimeType: info.mimeType,
              });
            }
            case "fetch_lyrics": {
              const lyrics = await fetchLyrics(body.title, body.artist);
              return sendJson(200, lyrics);
            }
            case "get_desktop_remote_info":
              return sendJson(200, hub.info(Boolean(body.forceRefresh)));
            case "regenerate_desktop_remote_token":
              return sendJson(200, hub.regenerateToken());
            case "sync_desktop_playback_state":
              hub.updateSnapshot(body.snapshot || {});
              return sendJson(200, { ok: true });
            case "discover_remote_devices": {
              const devices = await discoverAndroidDevices();
              return sendJson(200, devices);
            }
            case "pair_remote_device": {
              const addr = String(body.address || "").trim().replace(/\/+$/, "");
              const base = addr.startsWith("http://") ? addr : `http://${addr}`;
              const r = await fetch(`${base}/api/pair`, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ deviceName: body.deviceName || "Spitify Desktop" }),
                signal: AbortSignal.timeout(5000),
              });
              if (!r.ok) return sendJson(502, { error: `Android HTTP ${r.status}` });
              const data = await r.json();
              let backup = null;
              try {
                const br = await fetch(`${base}/api/account-backup`, {
                  headers: { Authorization: `Bearer ${data.token}` },
                  signal: AbortSignal.timeout(5000),
                });
                if (br.ok) {
                  backup = await br.json();
                  saveUnifiedBackupToDisk(backup);
                }
              } catch {}
              return sendJson(200, { name: "Spitify Android", address: base, token: data.token, backup });
            }
            case "get_remote_status": {
              const r = await fetch(`${body.address}/api/status`, {
                headers: { Authorization: `Bearer ${body.token}` },
                signal: AbortSignal.timeout(4000),
              });
              if (!r.ok) return sendJson(502, { error: `Android HTTP ${r.status}` });
              return sendJson(200, await r.json());
            }
            case "control_remote": {
              const map = { play: "/api/play", pause: "/api/pause", next: "/api/next", previous: "/api/previous", seek: "/api/seek", volume: "/api/volume" };
              const p = map[body.command];
              if (!p) return sendJson(400, { error: "Unsupported command" });
              const payload = body.command === "seek" ? { positionMs: body.positionMs } : body.command === "volume" ? { volume: body.volume } : null;
              const r = await fetch(`${body.address}${p}`, {
                method: "POST",
                headers: { Authorization: `Bearer ${body.token}`, "Content-Type": "application/json" },
                body: JSON.stringify(payload),
                signal: AbortSignal.timeout(4000),
              });
              if (!r.ok) return sendJson(502, { error: `Android HTTP ${r.status}` });
              return sendJson(200, { ok: true });
            }
            default:
              return sendJson(404, { error: `Unknown command: ${subPath}` });
          }
        } catch (err) {
          return sendJson(500, { error: String(err?.message || err) });
        }
      });
    },
  };
}
