<script lang="ts">
  import { onDestroy, onMount } from "svelte";
  import { invoke } from "@tauri-apps/api/core";
  import { listen } from "@tauri-apps/api/event";
  import "./lib/styles.css";
  import { generateQrSvgPath } from "./qr";
  import {
    DesktopAudioEngine,
    DesktopMetronomeEngine,
    EQ_BAND_FREQS,
    EQ_PRESETS,
    type ClickKind,
  } from "./lib/audioEngine";
  import WrappedOverlay, {
    type WrappedAlbumStat,
    type WrappedArtistStat,
    type WrappedTrackStat,
  } from "./lib/WrappedOverlay.svelte";
  import WrappedPartyOverlay, { type PartyParticipant } from "./lib/WrappedPartyOverlay.svelte";
  import { t } from "./lib/i18n";

  type Track = {
    videoId: string;
    title: string;
    artist: string;
    album: string;
    artworkUrl?: string | null;
    localUrl?: string;
  };

  type DesktopRemoteInfo = {
    deviceName: string;
    lanIp: string;
    port: number;
    discoveryPort: number;
    token: string;
    wsUrl: string;
    connectedClients: number;
    serverReady?: boolean;
    serverError?: string | null;
  };

  type RemoteDevice = { name: string; address: string };
  type RemoteConnection = { name: string; address: string; token: string };
  type RemoteStatus = {
    playing: boolean;
    title: string;
    artist: string;
    album: string;
    duration: number;
    position: number;
    volume: number;
    shuffle: boolean;
    repeat: number;
  };

  type LyricLine = { timeSec: number; text: string };

  type MainTab = "Home" | "Statistiche" | "Libreria" | "Metronomo";
  type SettingsTab = "Audio" | "Aspetto" | "Controllo Remoto" | "Informazioni";

  const STATS_KEY = "spitify.desktop.stats.v1";

  let tab = $state<MainTab>("Home");
  let query = $state("");
  let searchResults = $state<Track[]>([]);
  let homePicks = $state<Track[]>([]);
  let library = $state<Track[]>([]);
  let queue = $state<Track[]>([]);
  let queueIndex = $state(-1);
  let current = $state<Track | null>(null);
  let playing = $state(false);
  let playhead = $state(0);
  let duration = $state(0);
  let volume = $state(0.85);
  let searching = $state(false);
  let statusBanner = $state("");

  let audio: HTMLAudioElement;
  const audioEngine = new DesktopAudioEngine();
  const metronomeEngine = new DesktopMetronomeEngine();

  // Overlays & Modals
  let playerOpen = $state(false);
  let showProfileSheet = $state(false);
  let showWrapped = $state(false);
  let showWrappedParty = $state(false);
  const currentYear = new Date().getFullYear();
  const isWrappedPartySeason = [12, 1, 2].includes(new Date().getMonth() + 1);
  let homeChip = $state<"tutti" | "musica" | "podcast" | "amici" | "wrapped">("tutti");

  type DesktopFriend = {
    id: string;
    username: string;
    displayName: string;
    email?: string;
    totalMinutes: number;
    topTracks: string[];
    topArtists: string[];
    avatarUrl?: string | null;
  };
  const FRIENDS_KEY = "spitify.desktop.friends.v1";
  function loadFriends(): DesktopFriend[] {
    try {
      const raw = localStorage.getItem(FRIENDS_KEY);
      return raw ? (JSON.parse(raw) as DesktopFriend[]) : [];
    } catch { return []; }
  }
  let friends = $state<DesktopFriend[]>(loadFriends());
  let friendsSelectMode = $state(false);
  let selectedFriendIds = $state<string[]>([]);
  let showAddFriendModal = $state(false);
  let friendQuery = $state("");
  let jamInviteQuery = $state("");

  function saveFriends(next: DesktopFriend[]) {
    friends = next;
    try { localStorage.setItem(FRIENDS_KEY, JSON.stringify(next)); } catch {}
  }
  function toggleSelectFriend(id: string) {
    selectedFriendIds = selectedFriendIds.includes(id)
      ? selectedFriendIds.filter((x) => x !== id)
      : [...selectedFriendIds, id];
  }
  function buildMyFriendLink(): string {
    const u = "desktop_user";
    const m = Math.round(totalMinutes);
    const ta = encodeURIComponent(topArtistsList.slice(0, 8).map((a) => a.name).join("||"));
    const tt = encodeURIComponent(topTracksList.slice(0, 8).map((tr) => `${tr.title} • ${tr.artist}`).join("||"));
    return `spitify://friend?u=${u}&n=Spitify&m=${m}&ta=${ta}&tt=${tt}`;
  }
  function addFriendFromInput() {
    const raw = friendQuery.trim();
    if (!raw) return;
    if (raw.includes("spitify://friend")) {
      try {
        const url = new URL(raw.match(/spitify:\/\/friend\S+/)?.[0] ?? raw);
        const u = url.searchParams.get("u") || "friend";
        const n = url.searchParams.get("n") || u;
        const m = Number(url.searchParams.get("m") || "0") || 0;
        const ta = (url.searchParams.get("ta") || "").split("||").filter(Boolean);
        const tt = (url.searchParams.get("tt") || "").split("||").filter(Boolean);
        const id = u.toLowerCase();
        saveFriends([{ id, username: u, displayName: n, totalMinutes: m, topArtists: ta, topTracks: tt }, ...friends.filter((f) => f.id !== id)]);
        friendQuery = "";
        statusBanner = `${n} aggiunto alle Amicizie`;
        return;
      } catch {}
    }
    const isEmail = raw.includes("@") && raw.includes(".") && !raw.startsWith("@");
    const clean = raw.replace(/^@/, "");
    const id = clean.toLowerCase();
    const displayName = isEmail ? clean.split("@")[0] : clean;
    saveFriends([{ id, username: displayName, displayName, email: isEmail ? clean : "", totalMinutes: 0, topArtists: [], topTracks: [] }, ...friends.filter((f) => f.id !== id)]);
    friendQuery = "";
    statusBanner = `${displayName} aggiunto alle Amicizie`;
  }
  async function copyMyFriendLink() {
    const link = buildMyFriendLink();
    try { await navigator.clipboard.writeText(link); statusBanner = t("friends_link_copied"); } catch { statusBanner = link; }
  }
  function partyParticipantsList(): PartyParticipant[] {
    const chosen = selectedFriendIds.length ? friends.filter((f) => selectedFriendIds.includes(f.id)) : friends;
    return [
      {
        id: "self",
        displayName: "Tu",
        username: "tu",
        totalMinutes: Math.round(totalMinutes),
        topArtists: topArtistsList.slice(0, 10).map((a) => a.name),
        topTracks: topTracksList.slice(0, 10).map((tr) => `${tr.title} • ${tr.artist}`),
        isSelf: true,
      },
      ...chosen.map((f) => ({
        id: f.id,
        displayName: f.displayName,
        username: f.username,
        avatarUrl: f.avatarUrl,
        totalMinutes: f.totalMinutes,
        topArtists: f.topArtists,
        topTracks: f.topTracks,
      })),
    ];
  }
  let scoreColorMode = $state<"white" | "black" | "adaptive">("adaptive");
  let scoreStavesMode = $state<"auto" | "single" | "double">("auto");
  let scoreScrollDirection = $state<"vertical" | "horizontal">("vertical");
  let syncOffsetSec = $state(0);
  let showSettings = $state(false);
  let settingsTab = $state<SettingsTab>("Audio");
  let lyricsOpen = $state(false);
  let lyricsLines = $state<LyricLine[]>([]);
  let lyricsLoading = $state(false);

  // 15-band Equalizer
  let eqEnabled = $state(true);
  let eqPreset = $state("Flat");
  let eqGains = $state<number[]>([...EQ_PRESETS.Flat]);

  // Metronome state (PC tab + Smart Sync button)
  let metroRunning = $state(false);
  let metroBpm = $state(120);
  let metroBeats = $state(4);
  let metroDiv = $state(1);
  let metroSound = $state<ClickKind>("wood");
  let metroLitBeat = $state(-1);
  let smartSyncActive = $state(false);
  let tapTimes: number[] = [];
  let pendulumDeg = $state(0);
  let pendulumRaf: number | null = null;
  let metroStartedMs = 0;

  // Appearance toggles
  let liquidGlassIntensity = $state(100);
  let ambientGlow = $state(true);

  // Remote state (stored inside Impostazioni -> Controllo Remoto)
  let desktopInfo = $state<DesktopRemoteInfo | null>(null);
  let qrSvg = $state<{ viewBox: string; path: string } | null>(null);
  let refreshing = $state(false);
  let remoteHint = $state("");
  let remoteAddress = $state("");
  let remoteDevices = $state<RemoteDevice[]>([]);
  let remoteConnection = $state<RemoteConnection | null>(null);
  let remoteStatus = $state<RemoteStatus | null>(null);
  let remoteBusy = $state(false);

  // Listening Stats (persisted in localStorage)
  let totalMinutes = $state(0);
  let trackStats = $state<Record<string, WrappedTrackStat>>({});
  let artistStats = $state<Record<string, WrappedArtistStat>>({});
  let albumStats = $state<Record<string, WrappedAlbumStat>>({});
  let firstTrackStat = $state<WrappedTrackStat | null>(null);
  let listeningHours = $state<number[]>([]);
  let wrappedOpensCount = $state(1);
  let wrappedMuted = $state(false);

  let analysisTimer: number | null = null;
  let pollTimer: number | null = null;
  let lastStatAccumMs = 0;
  let unlistenCmd: (() => void) | null = null;

  function loadPersistedStats() {
    try {
      const raw = localStorage.getItem(STATS_KEY);
      if (raw) {
        const parsed = JSON.parse(raw);
        if (typeof parsed.totalMinutes === "number") totalMinutes = parsed.totalMinutes;
        if (parsed.trackStats) trackStats = parsed.trackStats;
        if (parsed.artistStats) artistStats = parsed.artistStats;
        if (parsed.albumStats) albumStats = parsed.albumStats;
        if (parsed.firstTrackStat) firstTrackStat = parsed.firstTrackStat;
        if (Array.isArray(parsed.listeningHours)) listeningHours = parsed.listeningHours;
        if (typeof parsed.wrappedOpensCount === "number" && parsed.wrappedOpensCount >= 1) {
          wrappedOpensCount = parsed.wrappedOpensCount;
        }
      }
    } catch {
      // ignore corrupted stats
    }
  }

  function savePersistedStats() {
    try {
      localStorage.setItem(
        STATS_KEY,
        JSON.stringify({
          totalMinutes,
          trackStats,
          artistStats,
          albumStats,
          firstTrackStat,
          listeningHours: listeningHours.slice(-240),
          wrappedOpensCount,
        }),
      );
    } catch {
      // ignore quota errors
    }
  }

  function openWrappedOverlay() {
    const openedFlagKey = `spitify.desktop.wrappedOpened.${currentYear}`;
    if (!localStorage.getItem(openedFlagKey)) {
      localStorage.setItem(openedFlagKey, "1");
      wrappedOpensCount = Math.max(1, wrappedOpensCount + (wrappedOpensCount > 1 ? 1 : 0));
      savePersistedStats();
    }
    showWrapped = true;
  }

  function recordListeningSlice(track: Track, secondsDelta: number, isNewPlay: boolean) {
    const mins = secondsDelta / 60;
    const now = Date.now();
    const peakMonthLabel = new Date(now).toLocaleDateString("it-IT", { month: "long" });
    totalMinutes += mins;
    const key = track.videoId || `${track.artist}|${track.title}`;
    const curT: WrappedTrackStat = trackStats[key] ?? {
      videoId: key,
      title: track.title,
      artist: track.artist,
      album: track.album || "",
      artworkUrl: track.artworkUrl ?? null,
      plays: 0,
      minutes: 0,
      peakMonthLabel,
      firstPlayedMs: now,
    };
    curT.plays += isNewPlay ? 1 : 0;
    curT.minutes += mins;
    if (!curT.artworkUrl && track.artworkUrl) curT.artworkUrl = track.artworkUrl;
    if (!curT.album && track.album) curT.album = track.album;
    if (!curT.peakMonthLabel) curT.peakMonthLabel = peakMonthLabel;
    trackStats = { ...trackStats, [key]: curT };

    if (!firstTrackStat) {
      firstTrackStat = { ...curT, firstPlayedMs: curT.firstPlayedMs ?? now };
    }

    const artistName = track.artist.trim() || "Artista";
    const curA: WrappedArtistStat = artistStats[artistName] ?? {
      name: artistName,
      plays: 0,
      minutes: 0,
      artworkUrl: track.artworkUrl ?? null,
    };
    curA.plays += isNewPlay ? 1 : 0;
    curA.minutes += mins;
    if (!curA.artworkUrl && track.artworkUrl) curA.artworkUrl = track.artworkUrl;
    artistStats = { ...artistStats, [artistName]: curA };

    const albName = track.album?.trim();
    if (albName && albName !== "Libreria Desktop") {
      const aKey = `${artistName.toLowerCase()}|${albName.toLowerCase()}`;
      const curAlb: WrappedAlbumStat = albumStats[aKey] ?? {
        album: albName,
        artist: artistName,
        artworkUrl: track.artworkUrl ?? null,
        plays: 0,
        minutes: 0,
      };
      curAlb.plays += isNewPlay ? 1 : 0;
      curAlb.minutes += mins;
      if (!curAlb.artworkUrl && track.artworkUrl) curAlb.artworkUrl = track.artworkUrl;
      albumStats = { ...albumStats, [aKey]: curAlb };
    }

    if (isNewPlay) {
      listeningHours = [...listeningHours.slice(-239), new Date(now).getHours()];
    }
    savePersistedStats();
  }

  const topTracksList = $derived(
    Object.values(trackStats).sort((a, b) => b.minutes - a.minutes || b.plays - a.plays),
  );
  const topArtistsList = $derived(
    Object.values(artistStats).sort((a, b) => b.minutes - a.minutes || b.plays - a.plays),
  );
  const topAlbumsList = $derived(
    Object.values(albumStats).sort((a, b) => b.minutes - a.minutes || b.plays - a.plays),
  );

  function withTimeout<T>(promise: Promise<T>, ms: number, label: string): Promise<T> {
    return new Promise<T>((resolve, reject) => {
      const id = window.setTimeout(() => reject(new Error(`${label}: timeout`)), ms);
      promise.then(
        (v) => { window.clearTimeout(id); resolve(v); },
        (e) => { window.clearTimeout(id); reject(e); },
      );
    });
  }

  function updateQr(url?: string) {
    if (!url) { qrSvg = null; return; }
    try { qrSvg = generateQrSvgPath(url, 2); } catch { qrSvg = null; }
  }

  onMount(() => {
    loadPersistedStats();
    // Never block startup UI on network: load remote info & home picks asynchronously.
    void refreshDesktopInfo(false);
    void loadInitialHomePicks();

    pollTimer = window.setInterval(() => {
      void refreshDesktopInfo(false);
      void pushSnapshot();
      if (remoteConnection) void pollRemoteStatus();
    }, 2000);

    analysisTimer = window.setInterval(() => {
      if (playing && current) {
        const res = audioEngine.sampleAnalysis();
        if (smartSyncActive && res.estimatedBpm >= 60 && res.estimatedBpm <= 200) {
          const roundedBpm = Math.round(res.estimatedBpm);
          const nextMeter = res.estimatedMeter === 3 || res.estimatedMeter === 6 ? res.estimatedMeter : 4;
          if (roundedBpm !== metroBpm || nextMeter !== metroBeats) {
            metroBpm = roundedBpm;
            metroBeats = nextMeter;
            metronomeEngine.updateParams(metroBpm, metroBeats, metroDiv, metroSound);
          }
        }
        const now = performance.now();
        if (lastStatAccumMs > 0) {
          const dtSec = Math.min(2, (now - lastStatAccumMs) / 1000);
          if (dtSec > 0.2) recordListeningSlice(current, dtSec, false);
        }
        lastStatAccumMs = now;
      } else {
        lastStatAccumMs = 0;
      }
    }, 180);

    void listen<{ cmd?: string; positionMs?: number; volume?: number; index?: number }>(
      "desktop-remote-command",
      (ev) => {
        const p = ev.payload ?? {};
        switch (p.cmd) {
          case "play":
            if (current) {
              audioEngine.resume();
              void audio?.play().then(() => { playing = true; void pushSnapshot(); }).catch(() => {});
            } else if (queue.length) {
              void playFromQueue(queue, Math.max(0, queueIndex));
            } else if (homePicks.length) {
              void playFromQueue(homePicks, 0);
            }
            break;
          case "pause":
            audio?.pause();
            playing = false;
            void pushSnapshot();
            break;
          case "toggle":
            togglePlay();
            break;
          case "next":
            playNext();
            break;
          case "previous":
            playPrev();
            break;
          case "seek":
            if (typeof p.positionMs === "number" && audio) {
              const sec = Math.max(0, p.positionMs / 1000);
              audio.currentTime = sec;
              playhead = sec;
              void pushSnapshot();
            }
            break;
          case "volume":
            if (typeof p.volume === "number" && audio) {
              volume = Math.max(0, Math.min(1, p.volume));
              audio.volume = volume;
              void pushSnapshot();
            }
            break;
          case "playIndex":
            if (typeof p.index === "number" && p.index >= 0 && p.index < queue.length) {
              void playFromQueue(queue, p.index);
            }
            break;
        }
      },
    ).then((fn) => (unlistenCmd = fn));
  });

  onDestroy(() => {
    if (pollTimer !== null) window.clearInterval(pollTimer);
    if (analysisTimer !== null) window.clearInterval(analysisTimer);
    if (pendulumRaf !== null) cancelAnimationFrame(pendulumRaf);
    metronomeEngine.stop();
    unlistenCmd?.();
  });

  async function loadInitialHomePicks() {
    try {
      const picks = await withTimeout(
        invoke<Track[]>("search_music", { query: "Top Hits Italia" }),
        4500,
        "Catalogo Home",
      );
      if (picks.length > 0 && homePicks.length === 0) homePicks = picks.slice(0, 12);
    } catch {
      // Offline / firewall fallback stays immediate and quiet
    }
  }

  async function refreshDesktopInfo(force: boolean) {
    try {
      const info = await withTimeout(
        invoke<DesktopRemoteInfo>("get_desktop_remote_info", { forceRefresh: force }),
        2500,
        "Server LAN",
      );
      desktopInfo = info;
      updateQr(info?.wsUrl);
    } catch {
      // Safe local fallback if outside Tauri preview
    }
  }

  async function refreshAllNonBlocking() {
    if (refreshing) return;
    refreshing = true;
    try {
      await Promise.allSettled([
        refreshDesktopInfo(true),
        pushSnapshot(),
        loadInitialHomePicks(),
        remoteConnection ? pollRemoteStatus() : Promise.resolve(),
      ]);
      remoteHint = desktopInfo?.serverReady ? "Stato aggiornato" : "Modalità locale attiva";
      window.setTimeout(() => (remoteHint = ""), 2200);
    } finally {
      refreshing = false;
    }
  }

  async function runSearch(e?: Event) {
    e?.preventDefault();
    const q = query.trim();
    if (!q || searching) return;
    searching = true;
    statusBanner = "";
    try {
      searchResults = await withTimeout(invoke<Track[]>("search_music", { query: q }), 6000, "Ricerca");
      if (!searchResults.length) statusBanner = "Nessun brano trovato per questa ricerca.";
    } catch (err) {
      statusBanner = String(err);
    } finally {
      searching = false;
    }
  }

  async function playFromQueue(list: Track[], index: number) {
    const track = list[index];
    if (!track || !audio) return;
    queue = [...list];
    queueIndex = index;
    current = track;
    playhead = 0;
    duration = 0;
    audioEngine.resetDetection();
    recordListeningSlice(track, 1, true);
    void loadLyricsFor(track);

    try {
      let src = track.localUrl;
      if (!src) {
        const res = await withTimeout(
          invoke<{ url: string; mimeType: string }>("resolve_stream", { videoId: track.videoId }),
          7000,
          "Stream Audio",
        );
        src = res.url;
      }
      audio.crossOrigin = "anonymous";
      audio.src = src;
      audio.volume = volume;
      audioEngine.ensureConnected(audio);
      audioEngine.setEqualizer(eqEnabled, eqGains);
      audioEngine.resume();
      await audio.play();
      playing = true;
      void pushSnapshot();
    } catch (err) {
      statusBanner = `Riproduzione non avviata: ${err}`;
      playing = false;
    }
  }

  function togglePlay() {
    if (!audio) return;
    if (!current) {
      if (queue.length) void playFromQueue(queue, Math.max(0, queueIndex));
      else if (library.length) void playFromQueue(library, 0);
      else if (homePicks.length) void playFromQueue(homePicks, 0);
      return;
    }
    if (audio.paused) {
      audioEngine.ensureConnected(audio);
      audioEngine.resume();
      void audio.play().then(() => { playing = true; void pushSnapshot(); }).catch(() => {});
    } else {
      audio.pause();
      playing = false;
      void pushSnapshot();
    }
  }

  function playNext() {
    if (queueIndex + 1 < queue.length) void playFromQueue(queue, queueIndex + 1);
  }

  function playPrev() {
    if (playhead > 3 && audio) {
      audio.currentTime = 0;
      playhead = 0;
    } else if (queueIndex > 0) {
      void playFromQueue(queue, queueIndex - 1);
    }
  }

  function chooseLocalFiles(event: Event) {
    const input = event.currentTarget as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    if (!files.length) return;
    const added: Track[] = files.map((file, idx) => ({
      videoId: `local-${file.name}-${file.size}-${idx}`,
      title: file.name.replace(/\.[^.]+$/, ""),
      artist: "File Locale PC",
      album: "Libreria Desktop",
      localUrl: URL.createObjectURL(file),
    }));
    library = [...added, ...library];
    tab = "Libreria";
    if (!current) void playFromQueue(library, 0);
  }

  async function loadLyricsFor(track: Track) {
    lyricsLoading = true;
    lyricsLines = [];
    try {
      const res = await withTimeout(
        invoke<{ syncedLyrics?: string | null; plainLyrics?: string | null }>("fetch_lyrics", {
          title: track.title,
          artist: track.artist,
        }),
        4500,
        "Testi",
      );
      if (res.syncedLyrics) {
        lyricsLines = parseLrc(res.syncedLyrics);
      } else if (res.plainLyrics) {
        lyricsLines = res.plainLyrics
          .split(/\r?\n/)
          .filter((l) => l.trim().length > 0)
          .map((text, idx) => ({ timeSec: idx * 3, text }));
      }
    } catch {
      lyricsLines = [];
    } finally {
      lyricsLoading = false;
    }
  }

  function parseLrc(raw: string): LyricLine[] {
    const out: LyricLine[] = [];
    for (const line of raw.split(/\r?\n/)) {
      const m = line.match(/^\[(\d+):(\d+(?:\.\d+)?)\](.*)$/);
      if (m) {
        const sec = parseInt(m[1], 10) * 60 + parseFloat(m[2]);
        const text = m[3].trim();
        if (text) out.push({ timeSec: sec, text });
      }
    }
    return out;
  }

  const activeLyricIdx = $derived.by(() => {
    let idx = -1;
    for (let i = 0; i < lyricsLines.length; i++) {
      if (playhead + syncOffsetSec + 0.15 >= lyricsLines[i].timeSec) idx = i;
      else break;
    }
    return idx;
  });

  function applyEqPreset(name: string) {
    const arr = EQ_PRESETS[name];
    if (!arr) return;
    eqPreset = name;
    eqGains = [...arr];
    audioEngine.setEqualizer(eqEnabled, eqGains);
  }

  function setEqBand(idx: number, db: number) {
    const copy = [...eqGains];
    copy[idx] = db;
    eqPreset = "Custom";
    eqGains = copy;
    audioEngine.setEqualizer(eqEnabled, eqGains);
  }

  function toggleEqEnabled(next: boolean) {
    eqEnabled = next;
    audioEngine.setEqualizer(eqEnabled, eqGains);
  }

  function toggleMetronome(isSmart = false) {
    const nextState = isSmart ? !smartSyncActive : !metroRunning;
    if (isSmart) {
      smartSyncActive = nextState;
      metroRunning = false;
    } else {
      metroRunning = nextState;
      smartSyncActive = false;
    }
    if (nextState) {
      metroStartedMs = performance.now();
      metronomeEngine.start(metroBpm, metroBeats, metroDiv, metroSound, (beatIdx) => {
        metroLitBeat = beatIdx;
      });
      const stepPendulum = () => {
        if (!metroRunning && !smartSyncActive) {
          pendulumDeg = 0;
          return;
        }
        const elapsed = performance.now() - metroStartedMs;
        const beatMs = 60000 / metroBpm;
        const phase = (elapsed % (2 * beatMs)) / beatMs;
        pendulumDeg = Math.sin(phase * Math.PI) * 24;
        pendulumRaf = requestAnimationFrame(stepPendulum);
      };
      pendulumRaf = requestAnimationFrame(stepPendulum);
    } else {
      metronomeEngine.stop();
      metroLitBeat = -1;
      pendulumDeg = 0;
    }
  }

  function onBpmChange(nextBpm: number) {
    metroBpm = Math.max(30, Math.min(300, nextBpm));
    if (metroRunning || smartSyncActive) {
      metronomeEngine.updateParams(metroBpm, metroBeats, metroDiv, metroSound);
    }
  }

  function tapTempo() {
    const now = performance.now();
    tapTimes = [...tapTimes.filter((t) => now - t < 2500), now];
    if (tapTimes.length >= 2) {
      const spans = [];
      for (let i = 1; i < tapTimes.length; i++) spans.push(tapTimes[i] - tapTimes[i - 1]);
      const avg = spans.reduce((a, b) => a + b, 0) / spans.length;
      if (avg > 180) onBpmChange(Math.round(60000 / avg));
    }
  }

  async function pushSnapshot() {
    try {
      await invoke("sync_desktop_playback_state", {
        snapshot: {
          playing,
          title: current?.title ?? "",
          artist: current?.artist ?? "",
          album: current?.album ?? "",
          positionMs: Math.round((playhead || 0) * 1000),
          durationMs: Math.round((duration || 0) * 1000),
          volume,
          queue: queue.map((t) => ({ title: t.title, artist: t.artist })),
        },
      });
    } catch {
      // ignore
    }
  }

  async function regenerateToken() {
    try {
      desktopInfo = await withTimeout(invoke<DesktopRemoteInfo>("regenerate_desktop_remote_token"), 2500, "Token");
      updateQr(desktopInfo?.wsUrl);
      remoteHint = "Nuovo token generato";
    } catch (e) {
      remoteHint = String(e);
    }
  }

  async function copyWsUrl() {
    if (!desktopInfo?.wsUrl) return;
    try {
      await navigator.clipboard.writeText(desktopInfo.wsUrl);
      remoteHint = "URL WebSocket copiato";
    } catch {
      remoteHint = "Copia non riuscita";
    }
  }

  async function scanAndroidDevices() {
    remoteBusy = true;
    try {
      remoteDevices = await withTimeout(invoke<RemoteDevice[]>("discover_remote_devices"), 3500, "Ricerca LAN");
      remoteHint = remoteDevices.length ? `${remoteDevices.length} telefoni trovati` : "Nessun telefono trovato sulla LAN";
    } catch (e) {
      remoteHint = String(e);
    } finally {
      remoteBusy = false;
    }
  }

  async function pairAndroid(addr: string) {
    remoteBusy = true;
    try {
      remoteConnection = await withTimeout(
        invoke<RemoteConnection>("pair_remote_device", { address: addr, deviceName: desktopInfo?.deviceName ?? "Spitify PC" }),
        4500,
        "Abbinamento",
      );
      await pollRemoteStatus();
      remoteHint = `Abbinato a ${remoteConnection.name}`;
    } catch (e) {
      remoteHint = String(e);
    } finally {
      remoteBusy = false;
    }
  }

  async function pollRemoteStatus() {
    if (!remoteConnection) return;
    try {
      remoteStatus = await withTimeout(
        invoke<RemoteStatus>("get_remote_status", { address: remoteConnection.address, token: remoteConnection.token }),
        2500,
        "Stato telefono",
      );
    } catch {
      // keep stale state until reconnect
    }
  }

  async function sendToAndroid(command: string, extra: Record<string, unknown> = {}) {
    if (!remoteConnection) return;
    try {
      await invoke("control_remote", {
        address: remoteConnection.address,
        token: remoteConnection.token,
        command,
        ...extra,
      });
      await pollRemoteStatus();
    } catch (e) {
      remoteHint = String(e);
    }
  }

  async function openExternal(url: string) {
    try { await invoke("open_external_url", { url }); } catch { /* ignore */ }
  }

  function fmtTime(s: number) {
    if (!Number.isFinite(s) || s < 0) return "0:00";
    const m = Math.floor(s / 60);
    const sec = Math.floor(s % 60);
    return `${m}:${String(sec).padStart(2, "0")}`;
  }
</script>

<div class="app-canvas">
  <!-- Hidden shared audio element wired to 15-band Web Audio EQ + Stem Crossover + Analyser -->
  <audio
    bind:this={audio}
    ontimeupdate={() => (playhead = audio?.currentTime || 0)}
    ondurationchange={() => (duration = audio?.duration || 0)}
    onended={() => { playing = false; playNext(); }}
    onplay={() => { playing = true; void pushSnapshot(); }}
    onpause={() => { playing = false; void pushSnapshot(); }}
  ></audio>

  <!-- TOP BAR -->
  <header class="topbar">
    <button type="button" class="brand-mark" style="background:transparent;border:0;padding:0;" onclick={() => (tab = "Home")}>
      <div class="brand-badge">S</div>
      <span>Spitify</span>
    </button>

    <form class="search-bar glass-pill" onsubmit={runSearch}>
      <span>⌕</span>
      <input bind:value={query} placeholder="Cerca brani, artisti o accordi su Spitify…" aria-label="Cerca musica" />
      <button type="submit" class="btn-primary" disabled={searching || !query.trim()}>
        {searching ? "Cerco…" : "Cerca"}
      </button>
    </form>

    <div style="display: flex; align-items: center; gap: 10px;">
      <button class="btn-glass" onclick={() => void refreshAllNonBlocking()} disabled={refreshing}>
        {refreshing ? "Aggiorno…" : "↻ Aggiorna"}
      </button>
      <button
        class="profile-btn"
        onclick={() => (showProfileSheet = true)}
        title="Profilo Spitify & Wrapped"
        aria-label="Apri menu profilo"
      >
        G
      </button>
    </div>
  </header>

  <!-- MAIN CONTENT -->
  <main class="main-scroll">
    {#if statusBanner}
      <div class="glass-panel row-between" style="padding: 10px 16px; margin-bottom: 14px; border-color: rgba(255,209,102,0.4);">
        <span style="font-size: 13px;">{statusBanner}</span>
        <button class="btn-glass" style="height: 30px;" onclick={() => (statusBanner = "")}>OK</button>
      </div>
    {/if}

    {#if tab === "Home"}
      <div class="glass-panel" style="display: flex; gap: 6px; padding: 6px; margin-bottom: 16px; border-radius: 22px; overflow-x: auto; max-width: 640px;">
        <button class="btn-glass" style="flex: 0 0 auto; padding: 0 16px; border-radius: 16px; font-weight: 800; background: {homeChip === 'tutti' ? 'rgba(224,109,122,0.34)' : 'transparent'};" onclick={() => (homeChip = "tutti")}>{t("chip_all")}</button>
        <button class="btn-glass" style="flex: 0 0 auto; padding: 0 16px; border-radius: 16px; font-weight: 800; background: {homeChip === 'musica' ? 'rgba(224,109,122,0.34)' : 'transparent'};" onclick={() => (homeChip = "musica")}>{t("chip_music")}</button>
        <button class="btn-glass" style="flex: 0 0 auto; padding: 0 16px; border-radius: 16px; font-weight: 800; background: {homeChip === 'podcast' ? 'rgba(224,109,122,0.34)' : 'transparent'};" onclick={() => (homeChip = "podcast")}>{t("chip_podcasts")}</button>
        <button class="btn-glass" style="flex: 0 0 auto; padding: 0 16px; border-radius: 16px; font-weight: 800; background: {homeChip === 'amici' ? 'rgba(224,109,122,0.34)' : 'transparent'};" onclick={() => (homeChip = "amici")}>{t("chip_friends")}</button>
        <button
          style="flex: 0 0 auto; height: 36px; padding: 0 18px; border-radius: 16px; font-weight: 900; color: #fff; cursor: pointer; border: {homeChip === 'wrapped' ? '0' : '1.5px solid transparent'}; background: {homeChip === 'wrapped' ? 'linear-gradient(110deg, #00E5FF, #7C3AED, #FF2E93, #FFD23F)' : 'linear-gradient(#0E1018, #0E1018) padding-box, linear-gradient(110deg, #00E5FF, #7C3AED, #FF2E93, #FFD23F) border-box'};"
          onclick={() => (homeChip = "wrapped")}
        >{t("chip_wrapped")}</button>
      </div>
      {#if homeChip === "amici"}
        <section style="display: flex; flex-direction: column; gap: 14px; margin-bottom: 24px;">
          <div class="row-between">
            <h1 style="margin: 0;">{t("friends_title")}</h1>
            <div style="display: flex; gap: 8px; align-items: center;">
              <button class="btn-primary" style="width: 38px; height: 38px; padding: 0; border-radius: 999px;" onclick={() => (showAddFriendModal = true)} title={t("friends_add")}>＋</button>
              {#if friends.length}
                <button class="btn-glass" onclick={() => { friendsSelectMode = !friendsSelectMode; if (!friendsSelectMode) selectedFriendIds = []; }}>
                  {friendsSelectMode ? t("friends_done") : t("friends_select")}
                </button>
              {/if}
            </div>
          </div>

          {#if !friends.length}
            <div class="glass-panel" style="padding: 28px; text-align: center;">
              <p style="color: var(--muted); margin: 0 0 14px;">{t("friends_empty")}</p>
              <button class="btn-primary" onclick={() => (showAddFriendModal = true)}>＋ {t("friends_add")}</button>
            </div>
          {:else}
            <div style="display: flex; flex-direction: column; gap: 10px;">
              {#each friends as fr (fr.id)}
                {@const isSel = selectedFriendIds.includes(fr.id)}
                <button
                  class="glass-panel row-between"
                  style="padding: 14px 16px; text-align: left; cursor: pointer; width: 100%; border-color: {isSel ? 'rgba(224,109,122,0.7)' : 'rgba(255,255,255,0.14)'};"
                  onclick={() => { if (friendsSelectMode) toggleSelectFriend(fr.id); }}
                >
                  <div>
                    <strong style="display: block;">{fr.displayName}</strong>
                    <span class="track-sub">@{fr.username}{fr.totalMinutes > 0 ? ` • ${Math.round(fr.totalMinutes).toLocaleString("it-IT")} min` : ""}</span>
                  </div>
                  {#if friendsSelectMode}
                    <span style="width: 24px; height: 24px; border-radius: 999px; border: 2px solid {isSel ? '#E06D7A' : 'rgba(255,255,255,0.4)'}; background: {isSel ? '#E06D7A' : 'transparent'}; display: inline-flex; align-items: center; justify-content: center; color: #fff; font-size: 13px;">{isSel ? "✓" : ""}</span>
                  {:else}
                    <span style="opacity: 0.6; font-size: 12px;" role="button" tabindex="0" onclick={(e) => { e.stopPropagation(); saveFriends(friends.filter((x) => x.id !== fr.id)); }} onkeydown={() => {}}>✕</span>
                  {/if}
                </button>
              {/each}
            </div>
          {/if}

          <div style="display: flex; gap: 10px; margin-top: 8px;">
            <button class="btn-glass" style="flex: 1; height: 46px; font-weight: 800;" onclick={() => { showSettings = true; settingsTab = "Controllo Remoto"; }}>{t("friends_start_jam")}</button>
            {#if isWrappedPartySeason}
              <button
                style="flex: 1; height: 46px; border: 1px solid rgba(255,255,255,0.28); border-radius: 999px; background: linear-gradient(120deg, #3B1D8E, #7C3AED, #FF2E93); color: #fff; font-weight: 900; cursor: pointer;"
                onclick={() => (showWrappedParty = true)}
              >{t("friends_start_party")}</button>
            {/if}
          </div>
        </section>
      {:else if homeChip === "wrapped"}
        <section style="display: flex; flex-direction: column; gap: 16px; margin-bottom: 24px;">
          <div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px;">
            <button class="glass-panel" style="padding: 18px; text-align: left; cursor: pointer; border-color: rgba(0,229,255,0.4);" onclick={openWrappedOverlay}>
              <strong>{t("wrapped_your_wrapped", { year: currentYear })}</strong>
            </button>
            <button class="glass-panel" style="padding: 18px; text-align: left; cursor: pointer; border-color: rgba(124,58,237,0.4);" onclick={() => (showWrappedParty = true)}>
              <strong>Wrapped Party</strong>
            </button>
            <button class="glass-panel" style="padding: 18px; text-align: left; cursor: pointer; border-color: rgba(255,46,147,0.4);" onclick={() => { if (homePicks.length) void playFromQueue(homePicks, 0); else openWrappedOverlay(); }}>
              <strong>{t("wrapped_top_songs", { year: currentYear })}</strong>
            </button>
            <button class="glass-panel" style="padding: 18px; text-align: left; cursor: pointer; border-color: rgba(255,210,63,0.4);" onclick={openWrappedOverlay}>
              <strong>{t("wrapped_in_music", { year: currentYear })}</strong>
            </button>
          </div>

          <div
            class="glass-panel"
            style="padding: 28px; border-radius: 28px; background: linear-gradient(130deg, rgba(20,24,38,0.9), rgba(124,58,237,0.72), rgba(255,46,147,0.68), rgba(255,77,45,0.62)); border-color: rgba(255,255,255,0.38);"
          >
            <p class="eyebrow" style="color: rgba(255,255,255,0.9);">SPITIFY WRAPPED {currentYear}</p>
            <h1 style="margin: 6px 0 8px;">Il tuo Wrapped {currentYear}</h1>
            <p style="margin: 0 0 18px; color: rgba(255,255,255,0.88);">Rivivi il tuo anno su Spitify.</p>
            <button
              style="height: 40px; padding: 0 24px; border: 0; border-radius: 999px; background: #fff; color: #000; font-weight: 900; cursor: pointer;"
              onclick={openWrappedOverlay}
            >{t("wrapped_cta")}</button>
          </div>

          {#if homePicks.length}
            <h2 style="margin: 6px 0 0;">{t("wrapped_for_you")}</h2>
            <div class="cards-grid">
              {#each homePicks.slice(0, 8) as track, i}
                <button class="track-card glass-panel" onclick={() => void playFromQueue(homePicks, i)}>
                  <div class="art-box">
                    {#if track.artworkUrl}<img src={track.artworkUrl} alt="" />{:else}♪{/if}
                  </div>
                  <div class="track-title">{track.title}</div>
                  <div class="track-sub">{track.artist}</div>
                </button>
              {/each}
            </div>
          {/if}
        </section>
      {:else}
      <section class="hero-glass glass-panel">
        <div>
          <p class="eyebrow">SPITIFY DESKTOP • LIQUID GLASS</p>
          <h1>Musica pura, strumenti<br />e sincronia al millesimo.</h1>
          <p>
            Ascolta i tuoi brani con equalizzatore a 15 bande, isola Voce, Batteria o Chitarra con partitura Live e controlla tutto anche dal tuo telefono in Impostazioni.
          </p>
          <div style="display: flex; gap: 10px; margin-top: 16px; flex-wrap: wrap;">
            <label class="btn-primary" style="display: inline-flex; align-items: center;">
              ＋ Aggiungi Audio Locale
              <input type="file" accept="audio/*" multiple hidden onchange={chooseLocalFiles} />
            </label>
            <button class="btn-glass" onclick={() => (tab = "Metronomo")}>Apri Metronomo</button>
            <button class="btn-glass" onclick={() => { showSettings = true; settingsTab = "Controllo Remoto"; }}>
              Collega Telefono
            </button>
          </div>
        </div>
        <div class="art-box" style="width: 150px; border-radius: 28px; flex-shrink: 0;">♪</div>
      </section>

      {#if searchResults.length}
        <div class="row-between" style="margin: 18px 0 10px;">
          <div><p class="eyebrow">RISULTATI RICERCA</p><h2 style="margin:0;">{query}</h2></div>
          <button class="btn-glass" onclick={() => (searchResults = [])}>Pulisci</button>
        </div>
        <div class="cards-grid">
          {#each searchResults as track, i}
            <button class="track-card glass-panel" onclick={() => void playFromQueue(searchResults, i)}>
              <div class="art-box">
                {#if track.artworkUrl}<img src={track.artworkUrl} alt="" />{:else}♫{/if}
              </div>
              <div class="track-title">{track.title}</div>
              <div class="track-sub">{track.artist}</div>
            </button>
          {/each}
        </div>
      {/if}

      {#if homePicks.length}
        <div class="row-between" style="margin: 22px 0 10px;">
          <div><p class="eyebrow">CONSIGLIATI OGGI</p><h2 style="margin:0;">Selezioni Popolari</h2></div>
        </div>
        <div class="cards-grid">
          {#each homePicks as track, i}
            <button class="track-card glass-panel" onclick={() => void playFromQueue(homePicks, i)}>
              <div class="art-box">
                {#if track.artworkUrl}<img src={track.artworkUrl} alt="" />{:else}♪{/if}
              </div>
              <div class="track-title">{track.title}</div>
              <div class="track-sub">{track.artist}</div>
            </button>
          {/each}
        </div>
      {:else if !searchResults.length && !library.length}
        <div class="glass-panel" style="padding: 26px; text-align: center;">
          <p class="eyebrow">PRONTO ALL'ASCOLTO</p>
          <h3 style="margin: 4px 0;">Cerca un brano in alto oppure carica file audio dal PC</h3>
          <p style="color: var(--muted); margin: 0;">Avvio istantaneo anche offline grazie alla libreria locale e al motore Web Audio.</p>
        </div>
      {/if}

      {/if}
    {:else if tab === "Statistiche"}
      <div class="row-between" style="margin-bottom: 16px;">
        <div><p class="eyebrow">ANALISI ASCOLTI PC</p><h1 style="margin:0;">Le tue Statistiche</h1></div>
        <button class="btn-primary" onclick={openWrappedOverlay}>Apri Spitify Wrapped {currentYear}</button>
      </div>
      <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 14px; margin-bottom: 18px;">
        <div class="glass-panel" style="padding: 20px;">
          <p class="eyebrow">MINUTI ASCOLTATI</p>
          <strong style="font-size: 32px; color: var(--accent);">{Math.round(totalMinutes)} min</strong>
        </div>
        <div class="glass-panel" style="padding: 20px;">
          <p class="eyebrow">BRANI TRACCIATI</p>
          <strong style="font-size: 32px;">{topTracksList.length}</strong>
        </div>
        <div class="glass-panel" style="padding: 20px;">
          <p class="eyebrow">ARTISTA #1</p>
          <strong style="font-size: 22px;">{topArtistsList[0]?.name ?? "Nessuno ancora"}</strong>
        </div>
      </div>

      <div class="glass-panel" style="padding: 20px;">
        <p class="eyebrow">TOP BRANI</p>
        {#if topTracksList.length}
          <div style="display: flex; flex-direction: column; gap: 10px; margin-top: 10px;">
            {#each topTracksList.slice(0, 10) as t, idx}
              <div class="row-between" style="padding: 8px 12px; border-radius: 12px; background: rgba(255,255,255,0.05);">
                <span><strong style="color: var(--accent);">#{idx + 1}</strong> {t.title} — <span style="color: var(--muted);">{t.artist}</span></span>
                <span style="color: var(--muted); font-size: 13px;">{t.plays} play • {t.minutes.toFixed(1)} min</span>
              </div>
            {/each}
          </div>
        {:else}
          <p style="color: var(--muted);">Ascolta qualsiasi traccia per vedere le statistiche qui in tempo reale.</p>
        {/if}
      </div>

    {:else if tab === "Libreria"}
      <div class="row-between" style="margin-bottom: 16px;">
        <div><p class="eyebrow">RACCOLTA LOCALE & CODA</p><h1 style="margin:0;">La tua Libreria</h1></div>
        <label class="btn-primary" style="display: inline-flex; align-items: center;">
          ＋ Carica File Audio
          <input type="file" accept="audio/*" multiple hidden onchange={chooseLocalFiles} />
        </label>
      </div>
      {#if library.length}
        <div class="cards-grid">
          {#each library as track, i}
            <button class="track-card glass-panel" onclick={() => void playFromQueue(library, i)}>
              <div class="art-box">♫</div>
              <div class="track-title">{track.title}</div>
              <div class="track-sub">{track.artist}</div>
            </button>
          {/each}
        </div>
      {:else}
        <div class="glass-panel" style="padding: 36px; text-align: center;">
          <h3>Nessun file locale caricato</h3>
          <p style="color: var(--muted);">Seleziona MP3, FLAC o WAV dal tuo computer: suoneranno istantaneamente attraverso il mixer strumenti & EQ.</p>
        </div>
      {/if}

    {:else if tab === "Metronomo"}
      <div class="glass-panel" style="padding: 28px; max-width: 760px; margin: 0 auto;">
        <div class="row-between" style="margin-bottom: 18px;">
          <div>
            <p class="eyebrow">CLOCK HARDWARE WEB AUDIO (PRECISIONE ASSOLUTA)</p>
            <h1 style="margin:0;">{metroBpm} BPM</h1>
          </div>
          <div style="display: flex; gap: 10px;">
            <button class="btn-glass" onclick={tapTempo}>Tap Tempo</button>
            {#if metroRunning}
              <button class="btn-glass" onclick={() => metronomeEngine.alignNow()}>Allinea ora</button>
            {/if}
            <button class="btn-primary" onclick={() => toggleMetronome(false)}>
              {metroRunning ? "■ Ferma" : "▶ Avvia Metronomo"}
            </button>
          </div>
        </div>

        <!-- Visual Pendulum & LEDs -->
        <div style="display: flex; flex-direction: column; align-items: center; gap: 16px; padding: 12px 0 20px;">
          <div style="height: 110px; display: flex; align-items: flex-end; justify-content: center;">
            <div style="width: 6px; height: 96px; border-radius: 99px; background: linear-gradient(180deg, var(--accent), #fff); transform-origin: bottom center; transform: rotate({pendulumDeg}deg);"></div>
          </div>
          <div class="led-row">
            {#each Array(metroBeats) as _, idx}
              <div class="led-dot" class:accent={idx === 0} class:lit={metroLitBeat === idx && metroRunning}></div>
            {/each}
          </div>
        </div>

        <input
          class="slider-clean"
          type="range"
          min="30"
          max="300"
          value={metroBpm}
          oninput={(e) => onBpmChange(Number((e.currentTarget as HTMLInputElement).value))}
        />

        <div style="display: flex; gap: 14px; flex-wrap: wrap; margin-top: 18px;">
          <div>
            <span class="eyebrow">Metro</span>
            <div style="display: flex; gap: 6px;">
              {#each [2, 3, 4, 5, 6] as b}
                <button class="btn-glass" style="height: 32px; background: {metroBeats === b ? 'rgba(224,109,122,0.28)' : ''};" onclick={() => { metroBeats = b; onBpmChange(metroBpm); }}>
                  {b}/4
                </button>
              {/each}
            </div>
          </div>
          <div>
            <span class="eyebrow">Suddivisioni</span>
            <div style="display: flex; gap: 6px;">
              {#each [[1, "¼"], [2, "⅛"], [3, "⅜"], [4, "⅟₁₆"]] as [d, lbl]}
                <button class="btn-glass" style="height: 32px; background: {metroDiv === d ? 'rgba(224,109,122,0.28)' : ''};" onclick={() => { metroDiv = Number(d); onBpmChange(metroBpm); }}>
                  {lbl}
                </button>
              {/each}
            </div>
          </div>
          <div>
            <span class="eyebrow">Suono</span>
            <div style="display: flex; gap: 6px;">
              {#each [["wood", "Legno"], ["beep", "Beep"], ["rimshot", "Rimshot"], ["cowbell", "Cowbell"]] as [id, label]}
                <button class="btn-glass" style="height: 32px; background: {metroSound === id ? 'rgba(224,109,122,0.28)' : ''};" onclick={() => { metroSound = id as ClickKind; onBpmChange(metroBpm); }}>
                  {label}
                </button>
              {/each}
            </div>
          </div>
        </div>
      </div>
    {/if}
  </main>

  <!-- FLOATING LIQUID GLASS MINI PLAYER & NAVIGATION PILL -->
  <div class="floating-dock">
    {#if current}
      <div
        class="mini-player glass-panel"
        onclick={() => (playerOpen = true)}
        onkeydown={(e) => { if (e.key === "Enter" || e.key === " ") playerOpen = true; }}
        role="button"
        tabindex="0"
      >
        <div class="mini-art">
          {#if current.artworkUrl}<img src={current.artworkUrl} alt="" />{:else}♫{/if}
        </div>
        <div style="min-width: 0; flex: 1;">
          <div class="track-title">{current.title}</div>
          <div class="track-sub">{current.artist} • {fmtTime(playhead)} / {fmtTime(duration)}</div>
        </div>
        <div style="display: flex; gap: 8px; align-items: center;" onclick={(e) => e.stopPropagation()} role="none">
          <button class="btn-glass-circle" style="width: 36px; height: 36px;" onclick={playPrev} aria-label="Precedente">⏮</button>
          <button class="btn-primary" onclick={togglePlay}>{playing ? "❚❚" : "▶"}</button>
          <button class="btn-glass-circle" style="width: 36px; height: 36px;" onclick={playNext} aria-label="Successivo">⏭</button>
        </div>
      </div>
    {/if}

    <nav class="bottom-nav glass-pill" aria-label="Navigazione principale">
      {#each [["Home", "⌂"], ["Statistiche", "◔"], ["Libreria", "▤"], ["Metronomo", "◷"]] as [name, icon]}
        <button class="nav-pill-btn" class:active={tab === name} onclick={() => (tab = name as MainTab)}>
          <span>{icon}</span>
          <span>{name}</span>
        </button>
      {/each}
    </nav>
  </div>

  <!-- FULL SCREEN PLAYER OVERLAY WITH LYRICS, STRUMENTI & VOCE (♪), EQUALIZZATORE -->
  {#if playerOpen && current}
    <div class="overlay-full" style="padding: 22px 28px;" role="dialog" aria-label="Lettore Spitify">
      {#if ambientGlow && current.artworkUrl}
        <div
          style="
            position: fixed;
            inset: -40px;
            background-image: url('{current.artworkUrl}');
            background-size: cover;
            background-position: center;
            filter: blur(60px) brightness(0.38) saturate(1.4);
            z-index: -1;
          "
        ></div>
      {/if}

      <div style="width: min(980px, 100%); margin: 0 auto; display: flex; flex-direction: column; gap: 18px; padding-bottom: 40px;">
        <div class="row-between">
          <button class="btn-glass" onclick={() => (playerOpen = false)}>⌄ Riduci</button>
          <div style="display: flex; gap: 8px;">
            <button
              class="btn-glass"
              style="border-color: {smartSyncActive ? 'var(--accent)' : ''}; color: {smartSyncActive ? 'var(--accent)' : ''};"
              onclick={() => toggleMetronome(true)}
            >
              {smartSyncActive ? `✓ Smart Sync (${metroBpm} BPM)` : "◷ Smart Sync"}
            </button>
            <button
              class="btn-glass-circle"
              style="width: 40px; height: 40px; font-weight: 800;"
              onclick={() => (lyricsOpen = !lyricsOpen)}
              title="Testi Vocali"
            >
              ”
            </button>
          </div>
        </div>

        <!-- Upper Player Card (Cover + Synced Lyrics + Transport) -->
        <div class="glass-panel" style="padding: 24px; display: grid; grid-template-columns: minmax(220px, 320px) 1fr; gap: 22px; align-items: center;">
          <div class="art-box" style="border-radius: 24px;">
            {#if current.artworkUrl}<img src={current.artworkUrl} alt="" />{:else}♪{/if}
          </div>

          <div style="display: flex; flex-direction: column; gap: 14px; min-width: 0;">
            {#if lyricsOpen}
              <div style="max-height: 220px; overflow-y: auto; display: flex; flex-direction: column; gap: 8px; padding-right: 6px;">
                {#if lyricsLoading}
                  <p style="color: var(--muted);">Caricamento testi vocali…</p>
                {:else if lyricsLines.length}
                  {#each lyricsLines as line, i}
                    <button
                      style="text-align: left; border: 0; background: transparent; cursor: pointer; font-size: {i === activeLyricIdx ? '19px' : '15px'}; font-weight: {i === activeLyricIdx ? 800 : 500}; color: {i === activeLyricIdx ? '#fff' : 'rgba(255,255,255,0.45)'}; transition: all 0.16s ease;"
                      onclick={() => { if (audio) audio.currentTime = line.timeSec; }}
                    >
                      {line.text}
                    </button>
                  {/each}
                {:else}
                  <p style="color: var(--muted);">Testo non trovato per questo brano.</p>
                {/if}
              </div>
            {:else}
              <div>
                <p class="eyebrow">IN RIPRODUZIONE</p>
                <h1 style="margin: 4px 0 6px; font-size: 28px;">{current.title}</h1>
                <p style="color: var(--muted); margin: 0; font-size: 16px;">{current.artist}</p>
              </div>
            {/if}

            <div>
              <input
                class="slider-clean"
                type="range"
                min="0"
                max={duration || 1}
                step="0.25"
                value={playhead}
                oninput={(e) => { if (audio) audio.currentTime = Number((e.currentTarget as HTMLInputElement).value); }}
              />
              <div class="row-between" style="font-size: 12px; color: var(--muted);">
                <span>{fmtTime(playhead)}</span>
                <span>{fmtTime(duration)}</span>
              </div>
            </div>

            <div class="row-between">
              <div style="display: flex; gap: 10px; align-items: center;">
                <button class="btn-glass-circle" onclick={playPrev}>⏮</button>
                <button class="btn-primary" style="height: 46px; padding: 0 26px; font-size: 16px;" onclick={togglePlay}>
                  {playing ? "❚❚ Pausa" : "▶ Riproduci"}
                </button>
                <button class="btn-glass-circle" onclick={playNext}>⏭</button>
              </div>
              <div style="display: flex; align-items: center; gap: 8px; width: 150px;">
                <span style="font-size: 12px; color: var(--muted);">Vol</span>
                <input
                  class="slider-clean"
                  type="range"
                  min="0"
                  max="1"
                  step="0.02"
                  value={volume}
                  oninput={(e) => {
                    volume = Number((e.currentTarget as HTMLInputElement).value);
                    if (audio) audio.volume = volume;
                  }}
                />
              </div>
            </div>
          </div>
        </div>

        <!-- CLEAN LIQUID GLASS EQUALIZER CARD BELOW PLAYER -->
        <section class="glass-panel" style="padding: 22px;">
          <div class="row-between" style="margin-bottom: 12px;">
            <div>
              <p class="eyebrow">AUDIO ENGINE • 15 BANDE</p>
              <h2 style="margin: 0;">Equalizzatore</h2>
            </div>
            <label style="display: flex; align-items: center; gap: 8px; cursor: pointer;">
              <input type="checkbox" checked={eqEnabled} onchange={(e) => toggleEqEnabled((e.currentTarget as HTMLInputElement).checked)} />
              <strong>{eqEnabled ? "Attivo" : "Disattivato"}</strong>
            </label>
          </div>
          <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 10px;">
            {#each Object.keys(EQ_PRESETS) as pName}
              <button
                class="btn-glass"
                style="height: 32px; background: {eqPreset === pName ? 'rgba(224,109,122,0.26)' : ''}; border-color: {eqPreset === pName ? 'var(--accent)' : ''};"
                onclick={() => applyEqPreset(pName)}
              >
                {pName}
              </button>
            {/each}
          </div>
          <div class="eq-grid" style="opacity: {eqEnabled ? 1 : 0.45};">
            {#each EQ_BAND_FREQS as hz, idx}
              <div class="eq-col">
                <span>{eqGains[idx] > 0 ? `+${eqGains[idx]}` : eqGains[idx]}</span>
                <input
                  type="range"
                  min="-12"
                  max="12"
                  step="0.5"
                  value={eqGains[idx]}
                  disabled={!eqEnabled}
                  oninput={(e) => setEqBand(idx, Number((e.currentTarget as HTMLInputElement).value))}
                />
                <span>{hz >= 1000 ? `${hz / 1000}k` : hz}</span>
              </div>
            {/each}
          </div>
        </section>
      </div>
    </div>
  {/if}

  <!-- LIQUID GLASS PROFILE SHEET (Squared Bottom + Rounded Top Corners, Wrapped ABOVE Impostazioni) -->
  {#if showProfileSheet}
    <div class="sheet-backdrop" onclick={() => (showProfileSheet = false)} role="none">
      <div
        class="glass-panel profile-bottom-sheet"
        onclick={(e) => e.stopPropagation()}
        onkeydown={(e) => { if (e.key === "Escape") showProfileSheet = false; }}
        role="dialog"
        tabindex="-1"
        aria-label="Menu Profilo"
      >
        <div class="row-between" style="margin-bottom: 16px;">
          <div style="display: flex; align-items: center; gap: 12px;">
            <div class="profile-btn" style="width: 48px; height: 48px; font-size: 18px;">G</div>
            <div>
              <strong>Profilo Spitify</strong>
              <div class="track-sub">Sviluppato da Gabribu</div>
            </div>
          </div>
          <button class="btn-glass-circle" style="width: 36px; height: 36px;" onclick={() => (showProfileSheet = false)}>✕</button>
        </div>

        <!-- Il tuo Spitify Wrapped RIGHT ABOVE Impostazioni -->
        <button
          class="wrapped-card-gradient"
          style="margin-bottom: 10px;"
          onclick={() => { showProfileSheet = false; openWrappedOverlay(); }}
        >
          <div>
            <strong style="font-size: 16px; display: block;">Il tuo Spitify Wrapped</strong>
            <span style="font-size: 12px; opacity: 0.9;">Rivivi il tuo 2026 in musica</span>
          </div>
          <span class="glass-pill" style="padding: 4px 12px; font-weight: 800; background: rgba(0,0,0,0.28);">2026</span>
        </button>

        <button
          class="btn-glass"
          style="width: 100%; height: 48px; border-radius: 16px; justify-content: space-between; margin-bottom: 8px;"
          onclick={() => { showProfileSheet = false; showSettings = true; }}
        >
          <span>⚙ Impostazioni</span>
          <span style="color: var(--muted);">Audio • Controllo Remoto • Info</span>
        </button>

        <button
          class="btn-glass"
          style="width: 100%; height: 46px; border-radius: 16px; justify-content: space-between;"
          onclick={() => { showProfileSheet = false; tab = "Statistiche"; }}
        >
          <span>◔ Statistiche d'ascolto</span>
          <span style="color: var(--muted);">{Math.round(totalMinutes)} min</span>
        </button>
      </div>
    </div>
  {/if}

  <!-- SPITIFY WRAPPED MODAL -->
  {#if showWrapped}
    <WrappedOverlay
      {totalMinutes}
      topTracks={topTracksList}
      topArtists={topArtistsList}
      topAlbums={topAlbumsList}
      firstTrack={firstTrackStat}
      {listeningHours}
      {wrappedOpensCount}
      currentTrack={current ? { title: current.title, artist: current.artist } : null}
      isPlaying={playing}
      isMuted={wrappedMuted}
      onClose={() => {
        if (wrappedMuted && audio) {
          wrappedMuted = false;
          audio.muted = false;
        }
        if (audio && !audio.paused) {
          audio.pause();
          playing = false;
        }
        showWrapped = false;
      }}
      onCreateParty={() => { showWrapped = false; showWrappedParty = true; }}
      onToggleMute={() => {
        wrappedMuted = !wrappedMuted;
        if (audio) audio.muted = wrappedMuted;
      }}
      onTogglePlayPause={togglePlay}
      onPlayTrack={(stat) => {
        const match = [...homePicks, ...library, ...searchResults].find((t) => t.videoId === stat.videoId);
        if (match) {
          void playFromQueue([match], 0);
        } else if (stat.videoId && !stat.videoId.startsWith("local-")) {
          void playFromQueue(
            [{
              videoId: stat.videoId,
              title: stat.title,
              artist: stat.artist,
              album: stat.album ?? "",
              artworkUrl: stat.artworkUrl ?? null,
            }],
            0,
          );
        }
      }}
      onPlayTopPlaylist={(stats) => {
        const tracks = stats
          .map((st) =>
            [...homePicks, ...library, ...searchResults].find((t) => t.videoId === st.videoId) ??
            (st.videoId && !st.videoId.startsWith("local-")
              ? {
                  videoId: st.videoId,
                  title: st.title,
                  artist: st.artist,
                  album: st.album ?? "",
                  artworkUrl: st.artworkUrl ?? null,
                }
              : null),
          )
          .filter((t): t is Track => Boolean(t));
        if (tracks.length > 0) void playFromQueue(tracks, 0);
      }}
    />
  {/if}

  <!-- IMPOSTAZIONI (Audio, Aspetto, Controllo Remoto inside Settings, Informazioni) -->
  {#if showSettings}
    <div class="overlay-full" style="padding: 26px;" role="dialog" aria-label="Impostazioni Spitify">
      <div style="width: min(880px, 100%); margin: 0 auto; display: flex; flex-direction: column; gap: 18px;">
        <div class="row-between">
          <div><p class="eyebrow">PREFERENZE & SISTEMA</p><h1 style="margin:0;">Impostazioni</h1></div>
          <button class="btn-glass-circle" onclick={() => (showSettings = false)} aria-label="Chiudi Impostazioni">✕</button>
        </div>

        <div style="display: flex; gap: 8px; flex-wrap: wrap;">
          {#each ["Audio", "Aspetto", "Controllo Remoto", "Informazioni"] as tName}
            <button
              class="btn-glass"
              style="background: {settingsTab === tName ? 'rgba(110,247,178,0.22)' : ''}; border-color: {settingsTab === tName ? 'var(--accent)' : ''};"
              onclick={() => (settingsTab = tName as SettingsTab)}
            >
              {tName}
            </button>
          {/each}
        </div>

        {#if settingsTab === "Audio"}
          <div class="glass-panel" style="padding: 24px;">
            <div class="row-between" style="margin-bottom: 14px;">
              <div>
                <h2 style="margin:0;">Equalizzatore Grafico 15 Bande</h2>
                <p class="track-sub">Attivo su file locali e stream attraverso la pipeline Web Audio</p>
              </div>
              <button class="btn-primary" onclick={() => toggleEqEnabled(!eqEnabled)}>
                {eqEnabled ? "Disattiva EQ" : "Attiva EQ"}
              </button>
            </div>
            <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 12px;">
              {#each Object.keys(EQ_PRESETS) as pName}
                <button class="btn-glass" onclick={() => applyEqPreset(pName)}>{pName}</button>
              {/each}
            </div>
            <div class="eq-grid">
              {#each EQ_BAND_FREQS as hz, idx}
                <div class="eq-col">
                  <span>{eqGains[idx]}</span>
                  <input type="range" min="-12" max="12" step="0.5" value={eqGains[idx]} oninput={(e) => setEqBand(idx, Number((e.currentTarget as HTMLInputElement).value))} />
                  <span>{hz >= 1000 ? `${hz / 1000}k` : hz}</span>
                </div>
              {/each}
            </div>
          </div>

        {:else if settingsTab === "Aspetto"}
          <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 16px;">
            <h2 style="margin:0;">Stile Liquid Glass</h2>
            <label class="row-between">
              <span>Bagliore copertina nel lettore</span>
              <input type="checkbox" bind:checked={ambientGlow} />
            </label>
            <div>
              <div class="row-between"><span>Intensità vetro traslucido</span><span>{liquidGlassIntensity}%</span></div>
              <input class="slider-clean" type="range" min="40" max="100" bind:value={liquidGlassIntensity} />
            </div>
          </div>

        {:else if settingsTab === "Controllo Remoto"}
          <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 16px;">
            <!-- Telefono -> PC (QR Code & LAN WebSocket) -->
            <div class="glass-panel" style="padding: 22px;">
              <p class="eyebrow">CONTROLLA IL PC DAL TELEFONO</p>
              <h2 style="margin: 2px 0 12px;">QR Code & Indirizzo LAN</h2>
              {#if qrSvg}
                <div style="background: #fff; padding: 14px; border-radius: 18px; width: 200px; margin: 0 auto 14px;">
                  <svg viewBox={qrSvg.viewBox} style="width: 100%; display: block;">
                    <path d={qrSvg.path} fill="#0b0d12" />
                  </svg>
                </div>
              {/if}
              <div style="font-size: 13px; color: var(--muted); display: flex; flex-direction: column; gap: 6px;">
                <div>IP LAN: <strong style="color: #fff;">{desktopInfo?.lanIp ?? "127.0.0.1"}:{desktopInfo?.port ?? 8767}</strong></div>
                <div>Token: <strong style="color: var(--accent);">{desktopInfo?.token ?? "---"}</strong></div>
                <div>Telefoni connessi: <strong>{desktopInfo?.connectedClients ?? 0}</strong></div>
                <div style="word-break: break-all;">{desktopInfo?.wsUrl ?? "Avvio server WebSocket…"}</div>
              </div>
              <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-top: 14px;">
                <button class="btn-primary" onclick={() => void copyWsUrl()}>Copia URL</button>
                <button class="btn-glass" onclick={() => void regenerateToken()}>Rigenera Token</button>
                <button class="btn-glass" onclick={() => void refreshAllNonBlocking()}>Aggiorna</button>
              </div>
              <div style="margin-top: 16px; padding-top: 14px; border-top: 1px solid rgba(255,255,255,0.12);">
                <p class="eyebrow" style="margin-bottom: 8px;">{t("jam_invite_friends")}</p>
                {#if friends.length}
                  <div style="display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 8px;">
                    {#each friends as fr (fr.id)}
                      <button class="btn-glass" style="height: 30px; font-size: 12px;" onclick={() => { statusBanner = `Invito Jam inviato a ${fr.displayName}`; }}>
                        {fr.displayName}
                      </button>
                    {/each}
                  </div>
                {/if}
                <div style="display: flex; gap: 8px;">
                  <input class="glass-pill" style="flex: 1; padding: 6px 12px; border-radius: 12px; background: rgba(255,255,255,0.06);" bind:value={jamInviteQuery} placeholder={t("friends_search_hint")} />
                  <button class="btn-primary" onclick={() => { if (jamInviteQuery.trim()) { statusBanner = `Invito Jam pronto per ${jamInviteQuery.trim()}`; jamInviteQuery = ""; } }}>{t("jam_invite")}</button>
                </div>
              </div>
              {#if remoteHint}<p style="color: var(--accent); font-size: 13px; margin: 10px 0 0;">{remoteHint}</p>{/if}
            </div>

            <!-- PC -> Telefono (Scoperta & Controlli) -->
            <div class="glass-panel" style="padding: 22px;">
              <p class="eyebrow">CONTROLLA IL TELEFONO DAL PC</p>
              <h2 style="margin: 2px 0 12px;">Dispositivi Android su Rete Locale</h2>
              <div style="display: flex; gap: 8px; margin-bottom: 10px;">
                <input
                  class="glass-pill"
                  style="flex: 1; padding: 8px 14px; border-radius: 12px; background: rgba(255,255,255,0.06);"
                  bind:value={remoteAddress}
                  placeholder="http://192.168.1.x:8765"
                />
                <button class="btn-primary" disabled={remoteBusy || !remoteAddress.trim()} onclick={() => void pairAndroid(remoteAddress)}>
                  Collega
                </button>
              </div>
              <button class="btn-glass" style="margin-bottom: 12px;" disabled={remoteBusy} onclick={() => void scanAndroidDevices()}>
                {remoteBusy ? "Ricerca…" : "Scansiona Rete Wi-Fi / LAN"}
              </button>

              {#each remoteDevices as dev}
                <div class="row-between" style="padding: 8px 12px; border-radius: 12px; background: rgba(255,255,255,0.05); margin-bottom: 8px;">
                  <span>{dev.name} ({dev.address})</span>
                  <button class="btn-glass" style="height: 30px;" onclick={() => void pairAndroid(dev.address)}>Abbina</button>
                </div>
              {/each}

              {#if remoteConnection && remoteStatus}
                <div style="padding: 14px; border-radius: 16px; background: rgba(110,247,178,0.09); border: 1px solid rgba(110,247,178,0.3); margin-top: 8px;">
                  <strong>{remoteStatus.title || "In pausa"}</strong>
                  <div class="track-sub" style="margin-bottom: 10px;">{remoteStatus.artist}</div>
                  <div style="display: flex; gap: 8px;">
                    <button class="btn-glass" onclick={() => void sendToAndroid("previous")}>⏮</button>
                    <button class="btn-primary" onclick={() => void sendToAndroid(remoteStatus?.playing ? "pause" : "play")}>
                      {remoteStatus.playing ? "Pausa" : "Play"}
                    </button>
                    <button class="btn-glass" onclick={() => void sendToAndroid("next")}>⏭</button>
                  </div>
                </div>
              {/if}
            </div>
          </div>

        {:else}
          <div class="glass-panel" style="padding: 26px;">
            <p class="eyebrow">SPITIFY DESKTOP v5.9.4</p>
            <h2 style="margin: 4px 0 6px;">Sviluppato da Gabribu</h2>
            <p style="color: var(--muted); margin: 0 0 18px;">
              App desktop multipiattaforma in stile Liquid Glass con audio Web Audio a 15 bande, analisi strumenti e sincronia LAN bidirezionale.
            </p>
            <div style="display: flex; gap: 10px; flex-wrap: wrap;">
              <button class="btn-primary" onclick={() => void openExternal("https://spitify-website.vercel.app/")}>Sito Web</button>
            </div>
          </div>
        {/if}
      </div>
    </div>
  {/if}

  {#if showAddFriendModal}
    <div style="position: fixed; inset: 0; z-index: 110; background: rgba(0,0,0,0.62); display: flex; align-items: center; justify-content: center; padding: 20px;">
      <div class="glass-panel" style="width: min(460px, 100%); padding: 22px; display: flex; flex-direction: column; gap: 12px;">
        <div class="row-between">
          <h2 style="margin: 0;">{t("friends_add")}</h2>
          <button class="btn-glass" onclick={() => (showAddFriendModal = false)}>✕</button>
        </div>
        <p class="track-sub" style="margin: 0;">{t("friends_nearby")}</p>
        <input class="glass-pill" style="padding: 10px 14px; border-radius: 14px; background: rgba(255,255,255,0.06);" bind:value={friendQuery} placeholder={t("friends_search_hint")} />
        <button class="btn-primary" onclick={addFriendFromInput}>{t("friends_add")}</button>
        <button style="height: 44px; border: 0; border-radius: 999px; background: #fff; color: #000; font-weight: 900; cursor: pointer;" onclick={() => void copyMyFriendLink()}>
          {t("friends_share_link")}
        </button>
      </div>
    </div>
  {/if}

  {#if showWrappedParty}
    <WrappedPartyOverlay
      year={currentYear}
      participants={partyParticipantsList()}
      onClose={() => (showWrappedParty = false)}
    />
  {/if}
</div>
