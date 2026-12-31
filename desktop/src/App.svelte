<script lang="ts">
  import { onDestroy, onMount } from "svelte";
  import "./lib/styles.css";
  import { generateQrSvgPath } from "./qr";
  import {
    callBackend,
    openExternalUrl,
    subscribeRemoteCommands,
  } from "./lib/backend";
  import {
    DesktopAudioEngine,
    DesktopMetronomeEngine,
    EQ_BAND_FREQS,
    EQ_PRESETS,
    type BeatMode,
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
    isOffline?: boolean;
    fileSizeBytes?: number;
    formatBadge?: string;
    isDeviceFile?: boolean;
  };

  type SavedJamRoom = {
    id: string;
    code: string;
    title: string;
    mode: "collaborative" | "host_only";
    participants: string[];
    lastTrackTitle: string;
    lastTrackArtist: string;
    updatedAtMs: number;
  };

  type DesktopRemoteInfo = {
    deviceName: string;
    lanIp: string;
    port: number;
    discoveryPort: number;
    token: string;
    wsUrl: string;
    connectUrl?: string;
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
  type SettingsTab =
    | "Root"
    | "Account Vivify"
    | "Vivify Jam"
    | "Connectors"
    | "Collegamento Dispositivi"
    | "Aspetto"
    | "Audio"
    | "Libreria"
    | "Dati e Privacy"
    | "Informazioni";
  type HomeChip = "tutti" | "musica" | "podcast" | "amici" | "wrapped";
  type AudioQualityTier = "Automatica" | "Bassa" | "Normale" | "Alta" | "Lossless";

  type DesktopFriend = {
    id: string;
    username: string;
    displayName: string;
    totalMinutes: number;
    topTracks: string[];
    topArtists: string[];
    avatarUrl?: string | null;
  };

  const STATS_KEY = "vivify.desktop.stats.v1";
  const FRIENDS_KEY = "vivify.desktop.friends.v1";
  const LIKED_KEY = "vivify.desktop.liked.v1";
  const OFFLINE_META_KEY = "vivify.desktop.offline.meta.v1";
  const PREFS_KEY = "vivify.desktop.prefs.v1";
  const JAM_ROOMS_KEY = "vivify.desktop.jam.rooms.v1";
  const OFFLINE_DB_NAME = "vivify_desktop_offline_v1";

  // Navigation & Home Feed State
  let tab = $state<MainTab>("Home");
  let homeChip = $state<HomeChip>("tutti");
  let homePicks = $state<Track[]>([]);
  let discoverPicks = $state<Track[]>([]);
  let musicGenre = $state("Top Hits Italia");
  let musicTracks = $state<Track[]>([]);
  let podcastTracks = $state<Track[]>([]);
  let loadingHome = $state(false);
  let loadingMusic = $state(false);
  let loadingPodcasts = $state(false);

  // Search Modal State
  let showSearchModal = $state(false);
  let searchKind = $state<"songs" | "podcasts">("songs");
  let query = $state("");
  let searchResults = $state<Track[]>([]);
  let searching = $state(false);
  let searchInputEl = $state<HTMLInputElement | null>(null);

  // Downloads & Library State
  let showDownloadsModal = $state(false);
  let downloadsReturnToSettings = $state(false);
  let downloadsTab = $state<"queue" | "downloaded">("downloaded");
  let libraryFilter = $state<"tutti" | "preferiti" | "offline" | "locali">("tutti");
  let likedTracks = $state<Track[]>(loadJson(LIKED_KEY, []));
  let offlineTracks = $state<Track[]>(loadJson(OFFLINE_META_KEY, []));
  let deviceDownloads = $state<Track[]>([]);
  let scanningDeviceDownloads = $state(false);
  let localTracks = $state<Track[]>([]);
  let downloadingIds = $state<Record<string, boolean>>({});
  let offlineBlobUrls = new Map<string, string>();

  const allDownloadTracks = $derived.by(() => {
    const seen = new Set<string>();
    const merged: Track[] = [];
    for (const tr of offlineTracks) {
      const k = `${tr.title.trim().toLowerCase()}|${tr.artist.trim().toLowerCase()}`;
      seen.add(k);
      merged.push(tr);
    }
    for (const tr of [...deviceDownloads, ...localTracks]) {
      const k = `${tr.title.trim().toLowerCase()}|${tr.artist.trim().toLowerCase()}`;
      if (seen.has(k)) continue;
      seen.add(k);
      merged.push(tr);
    }
    return merged;
  });

  const allDownloadBytes = $derived(
    allDownloadTracks.reduce((acc, tr) => acc + (tr.fileSizeBytes ?? 0), 0),
  );

  function formatBytesDesktop(bytes: number): string {
    if (!bytes || bytes <= 0) return "0 MB";
    if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
    if (bytes < 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(bytes >= 10 * 1024 * 1024 ? 0 : 1)} MB`;
    return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`;
  }

  async function refreshDeviceDownloads() {
    if (scanningDeviceDownloads) return;
    scanningDeviceDownloads = true;
    try {
      const scanned = await callBackend<Track[]>("scan_local_downloads", { extraFolders: customMusicFolders });
      if (Array.isArray(scanned)) {
        deviceDownloads = scanned;
      }
    } catch {
      // ignore if backend unavailable
    } finally {
      scanningDeviceDownloads = false;
    }
  }

  function openDownloadsModal(fromSettings = false) {
    downloadsReturnToSettings = fromSettings;
    if (fromSettings) showSettings = false;
    showDownloadsModal = true;
    downloadsTab = Object.keys(downloadingIds).length > 0 ? "queue" : "downloaded";
    void refreshDeviceDownloads();
  }

  function closeDownloadsModal() {
    showDownloadsModal = false;
    if (downloadsReturnToSettings) {
      downloadsReturnToSettings = false;
      showSettings = true;
    }
  }

  // Playback State
  let queue = $state<Track[]>([]);
  let queueIndex = $state(-1);
  let current = $state<Track | null>(null);
  let playing = $state(false);
  let resolvingStream = $state(false);
  let playhead = $state(0);
  let duration = $state(0);
  let volume = $state(0.85);
  let statusBanner = $state("");
  let statusTimer: number | null = null;

  let audio: HTMLAudioElement;
  const audioEngine = new DesktopAudioEngine();
  const metronomeEngine = new DesktopMetronomeEngine();

  // Overlays & Modals
  let playerOpen = $state(false);
  let playerRightTab = $state<"lyrics" | "eq">("lyrics");
  let showAudioDevicesSheet = $state(false);
  let showProfileSheet = $state(false);
  let showWrapped = $state(false);
  let showWrappedParty = $state(false);
  let showSettings = $state(false);
  let settingsTab = $state<SettingsTab>("Root");
  let settingsOrigin = $state<"none" | "profile">("none");
  let jamOrigin = $state<"settings" | "profile" | "amici" | "home">("settings");
  let jamInRoomView = $state(false);
  let confirmClearAll = $state(false);
  let statsPeriod = $state<"all" | "30d" | "7d">("all");
  const currentYear = new Date().getFullYear();
  const currentMonth = new Date().getMonth() + 1;
  const isWrappedPartySeason = currentMonth === 12 || currentMonth === 1 || currentMonth === 2;

  // Friends & Multi-Jam (supports multiple active & resumable rooms simultaneously)
  let friends = $state<DesktopFriend[]>(loadJson(FRIENDS_KEY, []));
  let friendsSelectMode = $state(false);
  let selectedFriendIds = $state<string[]>([]);
  let showAddFriendModal = $state(false);
  let friendQuery = $state("");
  let jamInviteQuery = $state("");
  let jamNewRoomName = $state("");
  let jamJoinCode = $state("");
  let jamCreateMode = $state<"collaborative" | "host_only">("collaborative");
  let jamRooms = $state<SavedJamRoom[]>(
    loadJson<SavedJamRoom[]>(JAM_ROOMS_KEY, []).map((r) => ({
      ...r,
      mode: r.mode === "host_only" ? "host_only" : "collaborative",
    })),
  );
  let activeJamId = $state<string | null>(null);
  const activeJamRoom = $derived(jamRooms.find((r) => r.id === activeJamId) ?? null);
  const activeJamQr = $derived.by(() => {
    if (!activeJamRoom) return null;
    try {
      return generateQrSvgPath(`spitify://jam?code=${activeJamRoom.code}`, 2);
    } catch {
      return null;
    }
  });
  const orderedJamRooms = $derived(
    [...jamRooms].sort((a, b) => {
      if (a.id === activeJamId) return -1;
      if (b.id === activeJamId) return 1;
      return b.updatedAtMs - a.updatedAtMs;
    }),
  );

  function persistJamRooms(next: SavedJamRoom[]) {
    jamRooms = next.slice(0, 16);
    try { localStorage.setItem(JAM_ROOMS_KEY, JSON.stringify(jamRooms)); } catch {}
  }

  function openJamView(origin: "settings" | "profile" | "amici" | "home", enterActiveRoom = false) {
    showProfileSheet = false;
    showAudioDevicesSheet = false;
    playerOpen = false;
    jamOrigin = origin;
    jamInRoomView = enterActiveRoom && activeJamRoom !== null;
    settingsTab = "Spitify Jam";
    showSettings = true;
  }

  function createNewJamRoom(
    customTitle?: string,
    invitedList?: string[],
    origin: "settings" | "profile" | "amici" | "home" = showSettings ? jamOrigin : "amici",
  ) {
    const pickedFriends = invitedList && invitedList.length > 0
      ? invitedList
      : friends.filter((f) => selectedFriendIds.includes(f.id)).map((f) => f.displayName);
    const code = "SPIT-" + Math.random().toString(36).slice(2, 6).toUpperCase();
    const cleanTitle = (customTitle ?? jamNewRoomName).trim() ||
      (pickedFriends.length > 0 ? `Jam con ${pickedFriends.slice(0, 2).join(", ")}` : `Stanza ${code}`);
    const participants = Array.from(new Set(["Tu (Host)", ...pickedFriends]));
    const room: SavedJamRoom = {
      id: `jam-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
      code,
      title: cleanTitle,
      mode: jamCreateMode,
      participants,
      lastTrackTitle: current?.title ?? "",
      lastTrackArtist: current?.artist ?? "",
      updatedAtMs: Date.now(),
    };
    // Previous active Jam stays saved automatically as "Da riprendere"
    persistJamRooms([room, ...jamRooms]);
    activeJamId = room.id;
    jamNewRoomName = "";
    jamOrigin = origin;
    settingsTab = "Spitify Jam";
    jamInRoomView = true;
    showSettings = true;
    showToast(`Nuova Jam "${room.title}" avviata (${room.code})`);
  }

  function joinJamByCodeOrLink() {
    const raw = jamJoinCode.trim();
    if (!raw) return;
    const match = raw.match(/code=([A-Za-z0-9-]+)/i);
    const code = (match ? match[1] : raw).trim().toUpperCase().slice(0, 16);
    if (!code) return;
    const existing = jamRooms.find((r) => r.code.toUpperCase() === code);
    if (existing) {
      resumeJamRoom(existing.id, showSettings ? jamOrigin : "home");
    } else {
      const room: SavedJamRoom = {
        id: `jam-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
        code,
        title: `Jam ${code}`,
        mode: "collaborative",
        participants: ["Tu", "Host Stanza"],
        lastTrackTitle: current?.title ?? "",
        lastTrackArtist: current?.artist ?? "",
        updatedAtMs: Date.now(),
      };
      persistJamRooms([room, ...jamRooms]);
      activeJamId = room.id;
      jamInRoomView = true;
      showToast(`Connesso alla Jam ${code}`);
    }
    jamJoinCode = "";
  }

  function resumeJamRoom(roomId: string, origin?: "settings" | "profile" | "amici" | "home") {
    const target = jamRooms.find((r) => r.id === roomId);
    if (!target) return;
    activeJamId = target.id;
    const updated = jamRooms.map((r) =>
      r.id === roomId ? { ...r, updatedAtMs: Date.now() } : r,
    );
    persistJamRooms(updated);
    if (origin) jamOrigin = origin;
    settingsTab = "Spitify Jam";
    jamInRoomView = true;
    showSettings = true;
    showToast(`Jam "${target.title}" ripresa`);
  }

  function setActiveJamMode(mode: "collaborative" | "host_only") {
    if (!activeJamRoom) return;
    persistJamRooms(
      jamRooms.map((r) => (r.id === activeJamRoom.id ? { ...r, mode, updatedAtMs: Date.now() } : r)),
    );
    showToast(mode === "collaborative" ? "Modalità stanza: Collaborativa" : "Modalità stanza: Solo Host");
  }

  function removeParticipantFromActiveJam(participantName: string) {
    if (!activeJamRoom || participantName.startsWith("Tu")) return;
    persistJamRooms(
      jamRooms.map((r) =>
        r.id === activeJamRoom.id
          ? { ...r, participants: r.participants.filter((p) => p !== participantName), updatedAtMs: Date.now() }
          : r,
      ),
    );
  }

  function pauseActiveJam() {
    if (!activeJamId) return;
    activeJamId = null;
    jamInRoomView = false;
    showToast("Jam messa in pausa (Da riprendere)");
  }

  function removeJamRoom(roomId: string) {
    if (activeJamId === roomId) {
      activeJamId = null;
      jamInRoomView = false;
    }
    persistJamRooms(jamRooms.filter((r) => r.id !== roomId));
  }

  function inviteToActiveJam(name: string) {
    const clean = name.trim();
    if (!clean) return;
    if (clean.includes("@") && clean.includes(".") && !clean.startsWith("@")) {
      showToast("Privacy GDPR: usa solo @username o link invito (zero email private)");
      return;
    }
    if (!activeJamRoom) {
      createNewJamRoom(`Jam con ${clean}`, [clean]);
      return;
    }
    const updated = jamRooms.map((r) =>
      r.id === activeJamRoom.id
        ? { ...r, participants: Array.from(new Set([...r.participants, clean])), updatedAtMs: Date.now() }
        : r,
    );
    persistJamRooms(updated);
    showToast(`Invito Jam ${activeJamRoom.code} inviato a ${clean}`);
  }

  // Lyrics State
  let lyricsLines = $state<LyricLine[]>([]);
  let lyricsLoading = $state(false);
  let syncOffsetSec = $state(0);
  let lyricsContainerEl = $state<HTMLElement | null>(null);
  let userScrolledLyrics = $state(false);
  let lyricsScrollTimeout: any = null;

  function handleLyricsScroll(e: Event) {
    userScrolledLyrics = true;
    if (lyricsScrollTimeout) clearTimeout(lyricsScrollTimeout);
    lyricsScrollTimeout = setTimeout(() => {
      userScrolledLyrics = false;
      scrollToActiveLyric();
    }, 3000);
  }

  function scrollToActiveLyric() {
    if (!lyricsContainerEl || userScrolledLyrics) return;
    const activeEl = lyricsContainerEl.querySelector('.lyric-active') as HTMLElement;
    if (activeEl) {
      const containerH = lyricsContainerEl.clientHeight;
      const targetTop = activeEl.offsetTop - (containerH / 3);
      lyricsContainerEl.scrollTo({ top: targetTop, behavior: 'smooth' });
    }
  }

  // 15-band Equalizer
  let eqEnabled = $state(true);
  let eqPreset = $state("Flat");
  let eqGains = $state<number[]>([...EQ_PRESETS.Flat]);

  // Autonomous Manual Metronome (20-800 BPM + unlimited custom numeric input, zero song sync)
  let metroRunning = $state(false);
  let metroBpm = $state(120);
  let metroBeats = $state(4);
  let metroDiv = $state(1);
  let metroSound = $state<ClickKind>("wood");
  let metroBeatModes = $state<BeatMode[]>(["accent", "normal", "normal", "normal"]);
  let metroLitBeat = $state(-1);
  let metroFlashEnabled = $state(false);
  let metroFlashOpacity = $state(0);
  let showBpmModal = $state(false);
  let bpmInputText = $state("120");
  let bpmInputError = $state(false);
  let bpmInputEl = $state<HTMLInputElement | null>(null);
  let tapTimes: number[] = [];
  let tapInfo = $state("");
  let pendulumDeg = $state(0);
  let pendulumRaf: number | null = null;
  let metroStartedMs = 0;
  let stepHoldTimer: number | null = null;
  let flashTimer: number | null = null;

  // Appearance & Audio/Connectors/Library Preferences (persisted in localStorage, 1:1 Android Settings)
  const savedPrefs = loadJson<Record<string, unknown>>(PREFS_KEY, {});
  let themeMode = $state<"system" | "dark" | "light" | "amoled">(
    (["system", "dark", "light", "amoled"].includes(String(savedPrefs.themeMode))
      ? String(savedPrefs.themeMode)
      : "dark") as "system" | "dark" | "light" | "amoled",
  );
  let accentPreset = $state(String(savedPrefs.accentPreset ?? "rose"));
  const ACCENT_PRESETS = [
    { id: "rose", label: "Spitify Rose", primary: "#e8b8b2", onPrimary: "#2d1413", container: "#5c2a28", onContainer: "#fce4e1" },
    { id: "crimson", label: "Crimson", primary: "#f28b82", onPrimary: "#330e0e", container: "#7a2323", onContainer: "#ffdad6" },
    { id: "emerald", label: "Smeraldo", primary: "#7be3a6", onPrimary: "#062916", container: "#195234", onContainer: "#c8f7da" },
    { id: "ocean", label: "Oceano", primary: "#8cc8ff", onPrimary: "#06243d", container: "#1a4a73", onContainer: "#d5ebff" },
    { id: "violet", label: "Viola Neon", primary: "#cdb4ff", onPrimary: "#241145", container: "#4b2c7d", onContainer: "#ecddff" },
    { id: "amber", label: "Ambra Calda", primary: "#ffd08a", onPrimary: "#332000", container: "#6b480e", onContainer: "#ffebcc" },
  ];
  const resolvedThemeAttr = $derived.by(() => {
    if (themeMode !== "system") return themeMode;
    if (typeof window !== "undefined" && window.matchMedia?.("(prefers-color-scheme: light)").matches) return "light";
    return "dark";
  });
  const activeAccentObj = $derived(ACCENT_PRESETS.find((a) => a.id === accentPreset) ?? ACCENT_PRESETS[0]);
  const rootThemeStyle = $derived(
    `--primary:${activeAccentObj.primary};--on-primary:${activeAccentObj.onPrimary};--primary-container:${activeAccentObj.container};--on-primary-container:${activeAccentObj.onContainer};--glass-blur:${Math.round(8 + (liquidGlassIntensity / 100) * 20)}px;--glass-opacity:${(0.45 + (liquidGlassIntensity / 100) * 0.35).toFixed(2)};`,
  );

  let ambientGlow = $state(savedPrefs.ambientGlow !== false);
  let liquidGlassIntensity = $state(Number(savedPrefs.liquidGlassIntensity ?? 100));
  let appIconVariant = $state(String(savedPrefs.appIconVariant ?? "original"));
  const APP_ICON_VARIANTS = [
    { id: "original", title: "Spitify Original", bg: "#141111", fg: "#ffb3ad" },
    { id: "glass", title: "Spitify Liquid Glass", bg: "linear-gradient(135deg, #2d2626, #533a39)", fg: "#ffffff" },
    { id: "crimson", title: "Spitify Crimson", bg: "#9e4747", fg: "#f3eceb" },
    { id: "light", title: "Spitify Light", bg: "#efeae7", fg: "#183a2c" },
  ];
  let streamQuality = $state<AudioQualityTier>((savedPrefs.streamQuality as AudioQualityTier) || "Automatica");
  let downloadQuality = $state<AudioQualityTier>((savedPrefs.downloadQuality as AudioQualityTier) || "Alta");
  let crossfadeSec = $state(Number(savedPrefs.crossfadeSec ?? 3));
  let normalizeAudio = $state(savedPrefs.normalizeAudio !== false);
  let gaplessPlayback = $state(savedPrefs.gaplessPlayback !== false);
  let headphoneProfile = $state(String(savedPrefs.headphoneProfile ?? "Flat (Studio)"));
  let playbackSpeed = $state(1.0);
  let ytSyncEnabled = $state(savedPrefs.ytSyncEnabled !== false);
  let ytHistorySync = $state(savedPrefs.ytHistorySync !== false);
  let spotifySyncEnabled = $state(Boolean(savedPrefs.spotifySyncEnabled));
  let spotifyProfileOrUrl = $state(String(savedPrefs.spotifyProfileOrUrl ?? ""));
  let lastfmUsername = $state(String(savedPrefs.lastfmUsername ?? ""));
  let spitifyUsername = $state(String(savedPrefs.spitifyUsername ?? savedPrefs.lastfmUsername ?? ""));
  let spitifyLoggedIn = $state(Boolean(savedPrefs.spitifyLoggedIn ?? Boolean(savedPrefs.lastfmUsername)));
  let autoScrobble = $state(savedPrefs.autoScrobble !== false);
  let syncStatsAndFriends = $state(savedPrefs.syncStatsAndFriends !== false);
  let allowExplicitContent = $state(savedPrefs.allowExplicitContent !== false);
  let downloadSyncedLyrics = $state(savedPrefs.downloadSyncedLyrics !== false);
  let customMusicFolders = $state<string[]>(Array.isArray(savedPrefs.customMusicFolders) ? (savedPrefs.customMusicFolders as string[]) : []);
  let newMusicFolderInput = $state("");
  let showPrivacyModal = $state(false);
  let currentLocale = $state<DesktopLocale>((savedPrefs.desktopLocale as DesktopLocale) || detectLocale());

  function saveDesktopPrefs() {
    try {
      localStorage.setItem(
        PREFS_KEY,
        JSON.stringify({
          themeMode,
          accentPreset,
          ambientGlow,
          liquidGlassIntensity,
          appIconVariant,
          streamQuality,
          downloadQuality,
          crossfadeSec,
          normalizeAudio,
          gaplessPlayback,
          headphoneProfile,
          ytSyncEnabled,
          ytHistorySync,
          spotifySyncEnabled,
          spotifyProfileOrUrl,
          lastfmUsername,
          spitifyUsername,
          spitifyLoggedIn,
          autoScrobble,
          syncStatsAndFriends,
          allowExplicitContent,
          downloadSyncedLyrics,
          customMusicFolders,
        }),
      );
    } catch {}
  }

  function addCustomMusicFolder() {
    const clean = newMusicFolderInput.trim();
    if (!clean) return;
    if (!customMusicFolders.some((f) => f.toLowerCase() === clean.toLowerCase())) {
      customMusicFolders = [...customMusicFolders, clean];
      saveDesktopPrefs();
      void refreshDeviceDownloads();
      showToast(`Cartella aggiunta e scansionata: ${clean}`);
    }
    newMusicFolderInput = "";
  }

  function removeCustomMusicFolder(folder: string) {
    customMusicFolders = customMusicFolders.filter((f) => f !== folder);
    saveDesktopPrefs();
    void refreshDeviceDownloads();
    showToast("Cartella rimossa dall'indice");
  }

  function clearStreamCacheOnly() {
    for (const url of offlineBlobUrls.values()) {
      try { URL.revokeObjectURL(url); } catch {}
    }
    offlineBlobUrls.clear();
    searchResults = [];
    showToast("Cache stream e copertine svuotata (preferiti e download conservati)");
  }

  function exportBackupJson() {
    const payload = {
      app: "Spitify Desktop",
      version: "5.9.6",
      exportedAt: new Date().toISOString(),
      prefs: loadJson(PREFS_KEY, {}),
      likedTracks,
      friends,
      jamRooms,
      stats: loadJson(STATS_KEY, {}),
    };
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `spitify-backup-${new Date().toISOString().slice(0, 10)}.json`;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 1500);
    showToast("Backup locale JSON esportato!");
  }

  async function importBackupJson(e: Event) {
    const input = e.currentTarget as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    try {
      const parsed = JSON.parse(await file.text());
      if (Array.isArray(parsed.likedTracks)) {
        likedTracks = parsed.likedTracks;
        localStorage.setItem(LIKED_KEY, JSON.stringify(likedTracks));
      }
      if (Array.isArray(parsed.friends)) {
        saveFriends(parsed.friends);
      }
      if (Array.isArray(parsed.jamRooms)) {
        persistJamRooms(parsed.jamRooms);
      }
      if (parsed.stats && typeof parsed.stats === "object") {
        localStorage.setItem(STATS_KEY, JSON.stringify(parsed.stats));
        loadPersistedStats();
      }
      if (parsed.prefs && typeof parsed.prefs === "object") {
        localStorage.setItem(PREFS_KEY, JSON.stringify(parsed.prefs));
      }
      showToast("Backup ripristinato correttamente!");
    } catch {
      showToast("File di backup JSON non valido");
    } finally {
      input.value = "";
    }
  }

  function applyHeadphoneProfile(profile: string) {
    headphoneProfile = profile;
    const presetMap: Record<string, string> = {
      "Flat (Studio)": "Flat",
      "Altoparlanti PC Windows": "Flat",
      "AirPods Pro": "Vocal Focus",
      "Sony WH-1000XM5": "Studio",
      "Sennheiser HD 600": "Rock",
      "Bass Boost Cuffie": "Bass Boost",
    };
    const eqKey = presetMap[profile];
    if (eqKey) applyEqPreset(eqKey);
    saveDesktopPrefs();
  }

  function openSettingsAt(target: SettingsTab = "Root", origin: "none" | "profile" = "none") {
    showProfileSheet = false;
    showAudioDevicesSheet = false;
    playerOpen = false;
    settingsOrigin = origin;
    if (target === "Spitify Jam") {
      jamOrigin = "settings";
      jamInRoomView = false;
    }
    settingsTab = target;
    showSettings = true;
    if (target === "Collegamento Dispositivi") {
      void refreshDesktopInfo(true);
      void scanAndroidDevices();
    }
  }

  function goBackInSettings() {
    if (settingsTab === "Spitify Jam") {
      if (jamInRoomView) {
        jamInRoomView = false;
        return;
      }
      if (jamOrigin === "settings") {
        settingsTab = "Root";
        return;
      }
      if (jamOrigin === "profile") {
        showSettings = false;
        settingsTab = "Root";
        showProfileSheet = true;
        return;
      }
      showSettings = false;
      settingsTab = "Root";
      return;
    }
    if (settingsTab !== "Root") {
      settingsTab = "Root";
      return;
    }
    if (settingsOrigin === "profile") {
      showSettings = false;
      settingsOrigin = "none";
      showProfileSheet = true;
      return;
    }
    showSettings = false;
  }

  function openAudioDevicesSheet() {
    showAudioDevicesSheet = true;
    void refreshDesktopInfo(false);
    void scanAndroidDevices();
  }

  async function clearAllLocalData() {
    friends = [];
    selectedFriendIds = [];
    likedTracks = [];
    offlineTracks = [];
    localTracks = [];
    totalMinutes = 0;
    trackStats = {};
    artistStats = {};
    albumStats = {};
    firstTrackStat = null;
    listeningHours = [];
    wrappedOpensCount = 1;
    try {
      localStorage.removeItem(STATS_KEY);
      localStorage.removeItem(FRIENDS_KEY);
      localStorage.removeItem(LIKED_KEY);
      localStorage.removeItem(OFFLINE_META_KEY);
      localStorage.removeItem(PREFS_KEY);
    } catch {}
    try {
      const db = await openOfflineDb();
      const tx = db.transaction("blobs", "readwrite");
      tx.objectStore("blobs").clear();
    } catch {}
    confirmClearAll = false;
    showToast("Tutti i dati locali e le statistiche sono stati cancellati");
  }

  // Remote Control State (Phone <-> PC)
  let desktopInfo = $state<DesktopRemoteInfo | null>(null);
  let qrSvg = $state<{ viewBox: string; path: string } | null>(null);
  let refreshing = $state(false);
  let remoteHint = $state("");
  let remoteAddress = $state("");
  let remoteDevices = $state<RemoteDevice[]>([]);
  let remoteConnection = $state<RemoteConnection | null>(null);
  let remoteStatus = $state<RemoteStatus | null>(null);
  let remoteBusy = $state(false);

  // Listening Stats (persisted in localStorage for Statistiche & Wrapped)
  let totalMinutes = $state(0);
  let trackStats = $state<Record<string, WrappedTrackStat>>({});
  let artistStats = $state<Record<string, WrappedArtistStat>>({});
  let albumStats = $state<Record<string, WrappedAlbumStat>>({});
  let firstTrackStat = $state<WrappedTrackStat | null>(null);
  let listeningHours = $state<number[]>([]);
  let wrappedOpensCount = $state(1);
  let wrappedMuted = $state(false);

  let statTimer: number | null = null;
  let pollTimer: number | null = null;
  let lastStatAccumMs = 0;
  let unlistenCmd: (() => void) | null = null;

  function loadJson<T>(key: string, fallback: T): T {
    try {
      let raw = localStorage.getItem(key);
      if (!raw && key.startsWith("vivify.desktop.")) {
        const legacyKey = key.replace("vivify.desktop.", "spitify.desktop.");
        raw = localStorage.getItem(legacyKey);
      }
      return raw ? (JSON.parse(raw) as T) : fallback;
    } catch {
      return fallback;
    }
  }

  function showToast(msg: string) {
    statusBanner = msg;
    if (statusTimer !== null) window.clearTimeout(statusTimer);
    statusTimer = window.setTimeout(() => {
      statusBanner = "";
    }, 3200);
  }

  // Dynamic Italian Greeting & Real Date matching Android FeedScreen
  const dynamicGreeting = $derived.by(() => {
    const h = new Date().getHours();
    if (h < 12) return "Buongiorno";
    if (h < 18) return "Buon pomeriggio";
    return "Buonasera";
  });

  const formattedDateLabel = $derived.by(() => {
    try {
      const d = new Date();
      const weekday = d.toLocaleDateString("it-IT", { weekday: "long" });
      const month = d.toLocaleDateString("it-IT", { month: "long" });
      return `${weekday}, ${month} ${d.getDate()}`.toUpperCase();
    } catch {
      return "";
    }
  });

  // IndexedDB Offline Audio Cache
  function openOfflineDb(): Promise<IDBDatabase> {
    return new Promise((resolve, reject) => {
      const req = indexedDB.open(OFFLINE_DB_NAME, 1);
      req.onupgradeneeded = () => {
        if (!req.result.objectStoreNames.contains("blobs")) {
          req.result.createObjectStore("blobs");
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error);
    });
  }

  async function putOfflineBlob(videoId: string, blob: Blob) {
    const db = await openOfflineDb();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction("blobs", "readwrite");
      tx.objectStore("blobs").put(blob, videoId);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  }

  async function getOfflineBlobUrl(videoId: string): Promise<string | null> {
    if (offlineBlobUrls.has(videoId)) return offlineBlobUrls.get(videoId)!;
    try {
      const db = await openOfflineDb();
      const blob = await new Promise<Blob | undefined>((resolve, reject) => {
        const tx = db.transaction("blobs", "readonly");
        const r = tx.objectStore("blobs").get(videoId);
        r.onsuccess = () => resolve(r.result as Blob | undefined);
        r.onerror = () => reject(r.error);
      });
      if (!blob) return null;
      const u = URL.createObjectURL(blob);
      offlineBlobUrls.set(videoId, u);
      return u;
    } catch {
      return null;
    }
  }

  async function removeOfflineTrack(videoId: string) {
    offlineTracks = offlineTracks.filter((tr) => tr.videoId !== videoId);
    try { localStorage.setItem(OFFLINE_META_KEY, JSON.stringify(offlineTracks)); } catch {}
    const u = offlineBlobUrls.get(videoId);
    if (u) {
      URL.revokeObjectURL(u);
      offlineBlobUrls.delete(videoId);
    }
    try {
      const db = await openOfflineDb();
      const tx = db.transaction("blobs", "readwrite");
      tx.objectStore("blobs").delete(videoId);
    } catch {}
    showToast("Brano rimosso dai download offline");
  }

  function isLiked(videoId: string): boolean {
    return likedTracks.some((tr) => tr.videoId === videoId);
  }

  function isDownloaded(videoId: string): boolean {
    return offlineTracks.some((tr) => tr.videoId === videoId);
  }

  function toggleLike(track: Track, e?: Event) {
    e?.stopPropagation();
    if (isLiked(track.videoId)) {
      likedTracks = likedTracks.filter((tr) => tr.videoId !== track.videoId);
      showToast(`Rimosso dai Mi piace: ${track.title}`);
    } else {
      likedTracks = [track, ...likedTracks];
      showToast(`Aggiunto ai Mi piace: ${track.title}`);
    }
    try { localStorage.setItem(LIKED_KEY, JSON.stringify(likedTracks)); } catch {}
  }

  async function downloadTrackOffline(track: Track, e?: Event) {
    e?.stopPropagation();
    if (!track.videoId || track.videoId.startsWith("local-")) {
      showToast("Brano già disponibile offline sul PC");
      return;
    }
    if (isDownloaded(track.videoId)) {
      showToast(`"${track.title}" è già salvato offline`);
      return;
    }
    if (downloadingIds[track.videoId]) return;
    downloadingIds = { ...downloadingIds, [track.videoId]: true };
    showToast(`Download offline in corso: ${track.title}…`);
    try {
      const res = await withTimeout(
        callBackend<{ url: string; mimeType: string }>("resolve_stream", { videoId: track.videoId }),
        9000,
        "Stream",
      );
      const dlUrl = res.url.includes("?") ? `${res.url}&download=1` : `${res.url}?download=1`;
      const resp = await fetch(dlUrl);
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      const blob = await resp.blob();
      if (blob.size < 1024) throw new Error("Flusso audio incompleto");
      await putOfflineBlob(track.videoId, blob);
      const saved: Track = { ...track, isOffline: true, fileSizeBytes: blob.size, formatBadge: "AUDIO" };
      offlineTracks = [saved, ...offlineTracks.filter((tr) => tr.videoId !== track.videoId)];
      try { localStorage.setItem(OFFLINE_META_KEY, JSON.stringify(offlineTracks)); } catch {}
      showToast(`Salvato offline: ${track.title}`);
    } catch (err) {
      showToast(`Download fallito: ${String(err)}`);
    } finally {
      const next = { ...downloadingIds };
      delete next[track.videoId];
      downloadingIds = next;
    }
  }

  // Friends & Wrapped Party helpers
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
        showAddFriendModal = false;
        showToast(`${n} aggiunto alle Amicizie`);
        return;
      } catch {}
    }
    const looksLikeEmail = raw.includes("@") && raw.includes(".") && !raw.startsWith("@");
    if (looksLikeEmail) {
      showToast("Privacy: usa solo @username o link invito Spitify (niente email private)");
      return;
    }
    const clean = raw.replace(/^@/, "").trim();
    if (!clean) return;
    const id = clean.toLowerCase();
    saveFriends([{ id, username: clean, displayName: clean, totalMinutes: 0, topArtists: [], topTracks: [] }, ...friends.filter((f) => f.id !== id)]);
    friendQuery = "";
    showAddFriendModal = false;
    showToast(`@${clean} aggiunto alle Amicizie`);
  }

  async function copyMyFriendLink() {
    const link = buildMyFriendLink();
    try {
      await navigator.clipboard.writeText(link);
      showToast(t("friends_link_copied"));
    } catch {
      showToast(link);
    }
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

  // Stats persistence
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
    } catch {}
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
          listeningHours: listeningHours.slice(-300),
          wrappedOpensCount,
        }),
      );
    } catch {}
  }

  function recordListeningSlice(track: Track, deltaSec: number, isNewPlay = false) {
    const mins = deltaSec / 60;
    const nowMs = Date.now();
    totalMinutes += mins;

    const tk = track.videoId || `${track.title}::${track.artist}`;
    const prevT = trackStats[tk];
    const nextT: WrappedTrackStat = {
      videoId: track.videoId,
      title: track.title,
      artist: track.artist,
      album: track.album || "",
      artworkUrl: track.artworkUrl ?? prevT?.artworkUrl ?? null,
      plays: (prevT?.plays ?? 0) + (isNewPlay ? 1 : 0),
      minutes: (prevT?.minutes ?? 0) + mins,
      firstPlayedMs: prevT?.firstPlayedMs ?? nowMs,
    };
    trackStats = { ...trackStats, [tk]: nextT };
    if (!firstTrackStat) firstTrackStat = nextT;

    const artistName = (track.artist || "Artista sconosciuto").trim();
    const ak = artistName.toLowerCase();
    const prevA = artistStats[ak];
    artistStats = {
      ...artistStats,
      [ak]: {
        name: prevA?.name ?? artistName,
        plays: (prevA?.plays ?? 0) + (isNewPlay ? 1 : 0),
        minutes: (prevA?.minutes ?? 0) + mins,
        artworkUrl: prevA?.artworkUrl ?? track.artworkUrl ?? null,
      },
    };

    const albumName = (track.album || "").trim();
    if (albumName && albumName !== "Libreria Desktop") {
      const albKey = `${albumName.toLowerCase()}::${ak}`;
      const prevAlb = albumStats[albKey];
      albumStats = {
        ...albumStats,
        [albKey]: {
          album: prevAlb?.album ?? albumName,
          artist: prevAlb?.artist ?? artistName,
          plays: (prevAlb?.plays ?? 0) + (isNewPlay ? 1 : 0),
          minutes: (prevAlb?.minutes ?? 0) + mins,
          artworkUrl: prevAlb?.artworkUrl ?? track.artworkUrl ?? null,
        },
      };
    }

    if (isNewPlay) {
      listeningHours = [...listeningHours.slice(-299), new Date().getHours()];
    }
    savePersistedStats();
  }

  function openWrappedOverlay() {
    wrappedOpensCount += 1;
    savePersistedStats();
    showWrapped = true;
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

  const allLibraryTracks = $derived.by(() => {
    const seen = new Set<string>();
    const merged: Track[] = [];
    const list =
      libraryFilter === "preferiti"
        ? likedTracks
        : libraryFilter === "offline"
          ? offlineTracks
          : libraryFilter === "locali"
            ? localTracks
            : [...likedTracks, ...offlineTracks, ...localTracks];
    for (const item of list) {
      if (!seen.has(item.videoId)) {
        seen.add(item.videoId);
        merged.push(item);
      }
    }
    return merged;
  });

  function withTimeout<T>(promise: Promise<T>, ms: number, label: string): Promise<T> {
    return new Promise((resolve, reject) => {
      const timer = window.setTimeout(() => reject(new Error(`${label}: timeout`)), ms);
      promise.then(
        (v) => { window.clearTimeout(timer); resolve(v); },
        (e) => { window.clearTimeout(timer); reject(e); },
      );
    });
  }

  function updateQr(url?: string | null) {
    if (!url) { qrSvg = null; return; }
    try { qrSvg = generateQrSvgPath(url, 2); } catch { qrSvg = null; }
  }

  const CURRENT_APP_VERSION = "5.9.6";
  let desktopUpdateAvailable = $state(false);
  let desktopUpdateVersion = $state("");
  let desktopUpdateUrl = $state("");

  function isNewerVersion(remoteVersion?: string | null, currentVersion?: string | null): boolean {
    if (!remoteVersion || !currentVersion) return false;
    const cleanRemote = remoteVersion.replace(/^v/, "").split("-")[0].trim();
    const cleanCurrent = currentVersion.replace(/^v/, "").split("-")[0].trim();
    const remoteParts = cleanRemote.split(".").map((n) => parseInt(n, 10) || 0);
    const currentParts = cleanCurrent.split(".").map((n) => parseInt(n, 10) || 0);

    for (let i = 0; i < Math.max(remoteParts.length, currentParts.length); i++) {
      const r = remoteParts[i] || 0;
      const c = currentParts[i] || 0;
      if (r > c) return true;
      if (r < c) return false;
    }
    return false;
  }

  async function checkPlatformSpecificUpdates() {
    try {
      const ua = navigator.userAgent.toLowerCase();
      const platformStr = (navigator.platform || "").toLowerCase();
      const isWin = ua.includes("windows") || platformStr.includes("win");
      const isLinux = ua.includes("linux") || platformStr.includes("linux");
      const isMac = ua.includes("mac") || platformStr.includes("mac");

      if (isWin) {
        const res = await fetch("https://displaycatalog.mp.microsoft.com/v7.0/products/9PJ17Q765V28?market=IT&languages=it-it");
        if (res.ok) {
          const data = await res.json();
          const pkgVer = data?.Products?.[0]?.DisplaySkuAvailabilities?.[0]?.Sku?.Packages?.[0]?.PackageVersion;
          if (pkgVer && isNewerVersion(pkgVer, CURRENT_APP_VERSION)) {
            desktopUpdateVersion = pkgVer;
            desktopUpdateUrl = "https://apps.microsoft.com/detail/9PJ17Q765V28";
            desktopUpdateAvailable = true;
          }
        }
      } else if (isLinux) {
        const res = await fetch("https://flathub.org/api/v2/appstream/com.gabribu.spitify");
        if (res.ok) {
          const data = await res.json();
          const remoteVer = data?.releases?.[0]?.version;
          if (remoteVer && isNewerVersion(remoteVer, CURRENT_APP_VERSION)) {
            desktopUpdateVersion = remoteVer;
            desktopUpdateUrl = "https://flathub.org/apps/com.gabribu.spitify";
            desktopUpdateAvailable = true;
          }
        }
      } else if (isMac) {
        const res = await fetch("https://vivify-download.vercel.app/manifest.json");
        if (res.ok) {
          const data = await res.json();
          const remoteVer = data?.version;
          if (remoteVer && isNewerVersion(remoteVer, CURRENT_APP_VERSION)) {
            desktopUpdateVersion = remoteVer;
            desktopUpdateUrl = "https://vivify-download.vercel.app";
            desktopUpdateAvailable = true;
          }
        }
      }
    } catch {
      desktopUpdateAvailable = false;
    }
  }

  onMount(() => {
    loadPersistedStats();
    void refreshDesktopInfo(false);
    void loadInitialHomeFeed();
    void refreshDeviceDownloads();
    void checkPlatformSpecificUpdates();

    pollTimer = window.setInterval(() => {
      void refreshDesktopInfo(false);
      void pushSnapshot();
      if (remoteConnection) void pollRemoteStatus();
    }, 2200);

    statTimer = window.setInterval(() => {
      if (playing && current) {
        const now = performance.now();
        if (lastStatAccumMs > 0) {
          const dtSec = Math.min(2, (now - lastStatAccumMs) / 1000);
          if (dtSec > 0.2) recordListeningSlice(current, dtSec, false);
        }
        lastStatAccumMs = now;
      } else {
        lastStatAccumMs = 0;
      }
    }, 300);

    unlistenCmd = subscribeRemoteCommands((p) => {
      void refreshDesktopInfo(false);
      switch (p.cmd) {
        case "play_track":
          if (p.title || p.videoId) {
            const tr: Track = {
              videoId: (p.videoId as string) || "",
              title: (p.title as string) || "",
              artist: (p.artist as string) || "",
              album: (p.album as string) || "",
              artworkUrl: (p.artworkUrl as string) || "",
            };
            void playFromQueue([tr], 0);
            showToast(`In riproduzione dal telefono: ${tr.title}`);
          }
          break;
        case "add_queue":
          if (p.title || p.videoId) {
            const tr: Track = {
              videoId: (p.videoId as string) || "",
              title: (p.title as string) || "",
              artist: (p.artist as string) || "",
              album: (p.album as string) || "",
              artworkUrl: (p.artworkUrl as string) || "",
            };
            queue = [...queue, tr];
            void pushSnapshot();
            showToast(`Aggiunto alla coda PC: ${tr.title}`);
          }
          break;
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
        case "sync_queue":
          if (Array.isArray(p.queue)) {
            queue = p.queue as Track[];
            queueIndex = p.index ?? 0;
            const posMs = p.positionMs ?? 0;
            const shouldPlay = p.playing === true;
            void playFromQueue(queue, queueIndex, posMs, shouldPlay);
            showToast("Riproduzione trasferita dal telefono!");
          }
          break;
        case "sync_account_backup":
          if (p.backup && typeof p.backup === "object") {
            const parsed = p.backup as any;
            if (Array.isArray(parsed.likedTracks)) {
              likedTracks = parsed.likedTracks;
              localStorage.setItem(LIKED_KEY, JSON.stringify(likedTracks));
            }
            if (Array.isArray(parsed.friends)) {
              saveFriends(parsed.friends);
            }
            if (Array.isArray(parsed.jamRooms)) {
              persistJamRooms(parsed.jamRooms);
            }
            if (parsed.stats && typeof parsed.stats === "object") {
              localStorage.setItem(STATS_KEY, JSON.stringify(parsed.stats));
              loadPersistedStats();
            }
            showToast("Account sincronizzato dal telefono!");
          }
          break;
      }
    });
  });

  onDestroy(() => {
    if (pollTimer !== null) window.clearInterval(pollTimer);
    if (statTimer !== null) window.clearInterval(statTimer);
    if (statusTimer !== null) window.clearTimeout(statusTimer);
    if (stepHoldTimer !== null) window.clearTimeout(stepHoldTimer);
    if (flashTimer !== null) window.clearTimeout(flashTimer);
    if (pendulumRaf !== null) cancelAnimationFrame(pendulumRaf);
    metronomeEngine.stop();
    unlistenCmd?.();
  });

  async function loadInitialHomeFeed() {
    loadingHome = true;
    try {
      const [hits, disc] = await Promise.allSettled([
        withTimeout(callBackend<Track[]>("search_music", { query: "Top Hits Italia 2026", kind: "songs" }), 6000, "Home"),
        withTimeout(callBackend<Track[]>("search_music", { query: "Nuove uscite musica italiana pop rock", kind: "songs" }), 6000, "Scopri"),
      ]);
      if (hits.status === "fulfilled" && hits.value.length > 0) {
        homePicks = hits.value.slice(0, 18);
      }
      if (disc.status === "fulfilled" && disc.value.length > 0) {
        discoverPicks = disc.value.slice(0, 14);
      }
    } catch {} finally {
      loadingHome = false;
    }
  }

  async function loadMusicGenre(genreQuery: string) {
    musicGenre = genreQuery;
    loadingMusic = true;
    try {
      const res = await withTimeout(
        callBackend<Track[]>("search_music", { query: genreQuery, kind: "songs" }),
        6500,
        "Musica",
      );
      musicTracks = res;
    } catch {
      musicTracks = homePicks;
    } finally {
      loadingMusic = false;
    }
  }

  async function loadPodcasts(topic = "Podcast Italia") {
    loadingPodcasts = true;
    try {
      const res = await withTimeout(
        callBackend<Track[]>("search_music", { query: topic, kind: "podcasts" }),
        6500,
        "Podcast",
      );
      podcastTracks = res;
    } catch {
      podcastTracks = [];
    } finally {
      loadingPodcasts = false;
    }
  }

  function selectHomeChip(chip: HomeChip) {
    tab = "Home";
    homeChip = chip;
    if (chip === "musica" && musicTracks.length === 0) {
      void loadMusicGenre(musicGenre);
    } else if (chip === "podcast" && podcastTracks.length === 0) {
      void loadPodcasts("Podcast Italia");
    }
  }

  function openSearchOverlay() {
    showSearchModal = true;
    window.setTimeout(() => searchInputEl?.focus(), 40);
  }

  async function runSearch(e?: Event) {
    e?.preventDefault();
    const q = query.trim();
    if (!q || searching) return;
    searching = true;
    try {
      searchResults = await withTimeout(
        callBackend<Track[]>("search_music", { query: q, kind: searchKind }),
        7000,
        "Ricerca",
      );
      if (searchResults.length === 0) showToast(`Nessun risultato per "${q}"`);
    } catch (err) {
      showToast(`Ricerca non riuscita: ${String(err)}`);
    } finally {
      searching = false;
    }
  }

  async function playFromQueue(list: Track[], index: number, startPosMs: number = 0, autoPlay: boolean = true) {
    if (!list.length || index < 0 || index >= list.length) return;
    queue = [...list];
    queueIndex = index;
    const track = list[index];
    current = track;
    playhead = startPosMs / 1000;
    duration = 0;
    resolvingStream = true;
    recordListeningSlice(track, 0.01, true);
    void loadLyricsFor(track);
    if (activeJamId) {
      persistJamRooms(
        jamRooms.map((r) =>
          r.id === activeJamId
            ? { ...r, lastTrackTitle: track.title, lastTrackArtist: track.artist, updatedAtMs: Date.now() }
            : r,
        ),
      );
    }

    try {
      let srcUrl = track.localUrl;
      if (!srcUrl && isDownloaded(track.videoId)) {
        const cached = await getOfflineBlobUrl(track.videoId);
        if (cached) srcUrl = cached;
      }
      if (!srcUrl) {
        const res = await withTimeout(
          callBackend<{ url: string; mimeType: string }>("resolve_stream", { videoId: track.videoId }),
          9000,
          "Stream",
        );
        srcUrl = res.url;
      }
      audio.crossOrigin = "anonymous";
      audio.src = srcUrl;
      audio.volume = volume;
      audioEngine.ensureConnected(audio);
      audioEngine.resume();
      audioEngine.setEqualizer(eqEnabled, eqGains);
      audio.currentTime = startPosMs / 1000;
      if (autoPlay) {
        await audio.play();
        playing = true;
      } else {
        playing = false;
      }
      void pushSnapshot();
    } catch (err) {
      playing = false;
      showToast(`Impossibile riprodurre "${track.title}": ${String(err)}`);
    } finally {
      resolvingStream = false;
    }
  }

  function playInfiniteRadio() {
    const pool = [...homePicks, ...discoverPicks, ...likedTracks, ...offlineTracks, ...localTracks];
    if (pool.length > 0) {
      const idx = Math.floor(Math.random() * Math.min(pool.length, 6));
      void playFromQueue(pool, idx);
    } else {
      showToast("Caricamento Radio infinita…");
      void loadInitialHomeFeed().then(() => {
        if (homePicks.length > 0) void playFromQueue(homePicks, 0);
      });
    }
  }

  function togglePlay() {
    if (!current) {
      playInfiniteRadio();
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
    if (queueIndex + 1 < queue.length) {
      void playFromQueue(queue, queueIndex + 1);
    } else if (homePicks.length > 0) {
      void playFromQueue(homePicks, 0);
    }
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
      isOffline: true,
    }));
    localTracks = [...added, ...localTracks];
    tab = "Libreria";
    showToast(`${added.length} file aggiunti alla Libreria`);
    if (!current) void playFromQueue(localTracks, 0);
  }

  async function loadLyricsFor(track: Track) {
    lyricsLoading = true;
    lyricsLines = [];
    try {
      const res = await withTimeout(
        callBackend<{ syncedLyrics?: string | null; plainLyrics?: string | null }>("fetch_lyrics", {
          title: track.title,
          artist: track.artist,
        }),
        5000,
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

  $effect(() => {
    if (activeLyricIdx >= 0 && playerRightTab === "lyrics") {
      scrollToActiveLyric();
    }
  });

  // Equalizer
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

  // Autonomous Manual Metronome (20-800 BPM slider/tap/hold + unlimited numeric input)
  function tempoMarking(bpm: number): string {
    if (bpm < 60) return "Largo";
    if (bpm <= 65) return "Larghetto";
    if (bpm <= 75) return "Adagio";
    if (bpm <= 107) return "Andante";
    if (bpm <= 119) return "Moderato";
    if (bpm <= 139) return "Allegro";
    if (bpm <= 167) return "Vivace";
    if (bpm <= 200) return "Presto";
    if (bpm <= 399) return "Prestissimo";
    return "Ultra";
  }

  function triggerMetroFlash() {
    if (!metroFlashEnabled) return;
    metroFlashOpacity = 0.85;
    if (flashTimer !== null) window.clearTimeout(flashTimer);
    flashTimer = window.setTimeout(() => {
      metroFlashOpacity = 0;
    }, 110);
  }

  function toggleMetronome() {
    metroRunning = !metroRunning;
    if (metroRunning) {
      metroStartedMs = performance.now();
      metronomeEngine.start(
        metroBpm,
        metroBeats,
        metroDiv,
        metroSound,
        (beatIdx) => {
          metroLitBeat = beatIdx;
          triggerMetroFlash();
        },
        metroBeatModes,
      );
      const stepPendulum = () => {
        if (!metroRunning) {
          pendulumDeg = 0;
          return;
        }
        const elapsed = performance.now() - metroStartedMs;
        const beatMs = 60000 / Math.max(10, metroBpm);
        const phase = (elapsed % (2 * beatMs)) / beatMs;
        pendulumDeg = Math.sin(phase * Math.PI) * 25;
        pendulumRaf = requestAnimationFrame(stepPendulum);
      };
      pendulumRaf = requestAnimationFrame(stepPendulum);
    } else {
      metronomeEngine.stop();
      metroLitBeat = -1;
      metroFlashOpacity = 0;
      pendulumDeg = 0;
    }
  }

  function syncRunningMetronome() {
    if (metroRunning) {
      metronomeEngine.updateParams(metroBpm, metroBeats, metroDiv, metroSound, metroBeatModes);
    }
  }

  function onBpmChange(nextBpm: number, capAtSliderMax = false) {
    const rounded = Math.round(nextBpm);
    metroBpm = capAtSliderMax
      ? Math.max(20, Math.min(800, rounded))
      : Math.max(10, rounded);
    syncRunningMetronome();
  }

  function applyStepBpm(delta: number) {
    const next = metroBpm + delta;
    if (delta > 0 && metroBpm <= 800) {
      metroBpm = Math.min(800, next);
    } else {
      metroBpm = Math.max(10, next);
    }
    syncRunningMetronome();
  }

  function startStepHold(step: number) {
    stopStepHold();
    applyStepBpm(step);
    let ticks = 0;
    const schedule = (waitMs: number) => {
      stepHoldTimer = window.setTimeout(() => {
        const mult =
          Math.abs(step) >= 5 && ticks >= 14
            ? 4
            : Math.abs(step) >= 5 && ticks >= 6
              ? 2
              : ticks >= 14
                ? 2
                : 1;
        applyStepBpm(step * mult);
        ticks += 1;
        schedule(ticks >= 14 ? 35 : ticks >= 6 ? 65 : 115);
      }, waitMs);
    };
    schedule(360);
  }

  function stopStepHold() {
    if (stepHoldTimer !== null) {
      window.clearTimeout(stepHoldTimer);
      stepHoldTimer = null;
    }
  }

  function openBpmModal() {
    bpmInputText = String(metroBpm);
    bpmInputError = false;
    showBpmModal = true;
    window.setTimeout(() => {
      bpmInputEl?.focus();
      bpmInputEl?.select();
    }, 30);
  }

  function applyCustomBpm(e?: Event) {
    e?.preventDefault();
    const parsed = Number.parseInt(String(bpmInputText ?? "").trim(), 10);
    if (Number.isFinite(parsed) && parsed >= 10) {
      onBpmChange(parsed, false);
      showBpmModal = false;
      bpmInputError = false;
    } else {
      bpmInputError = true;
    }
  }

  function selectMetroBeats(b: number) {
    metroBeats = b;
    metroBeatModes = Array.from({ length: b }, (_, i) => (i === 0 ? "accent" : "normal"));
    syncRunningMetronome();
  }

  function cycleMetroBeatMode(idx: number) {
    const next = [...metroBeatModes];
    const cur = next[idx] ?? (idx === 0 ? "accent" : "normal");
    next[idx] = cur === "accent" ? "normal" : cur === "normal" ? "mute" : "accent";
    metroBeatModes = next;
    syncRunningMetronome();
  }

  function tapTempo() {
    const now = performance.now();
    tapTimes = [...tapTimes.filter((ts) => now - ts < 3000), now].slice(-12);
    if (tapTimes.length >= 2) {
      const spans: number[] = [];
      for (let i = 1; i < tapTimes.length; i++) {
        const dt = tapTimes[i] - tapTimes[i - 1];
        if (dt >= 75 && dt <= 3000) spans.push(dt);
      }
      if (spans.length > 0) {
        const sorted = [...spans].sort((a, b) => a - b);
        const median =
          sorted.length % 2 === 0
            ? (sorted[sorted.length / 2 - 1] + sorted[sorted.length / 2]) / 2
            : sorted[Math.floor(sorted.length / 2)];
        const bpmDetected = Math.max(20, Math.min(800, Math.round(60000 / median)));
        onBpmChange(bpmDetected, true);
        const avgDev = spans.reduce((acc, v) => acc + Math.abs(v - median), 0) / spans.length;
        const stability = Math.max(0, Math.min(100, Math.round((1 - avgDev / Math.max(1, median)) * 100)));
        tapInfo = `Deviazione ±${Math.round(avgDev)} ms • Stabilità ${stability}%`;
      }
    }
  }

  // LAN Remote Control (Phone <-> PC)
  async function refreshDesktopInfo(force: boolean) {
    try {
      const info = await withTimeout(
        callBackend<DesktopRemoteInfo>("get_desktop_remote_info", { forceRefresh: force }),
        2500,
        "Server LAN",
      );
      desktopInfo = info;
      updateQr(info?.connectUrl ?? info?.wsUrl);
    } catch {}
  }

  async function pushSnapshot() {
    try {
      await callBackend("sync_desktop_playback_state", {
        snapshot: {
          playing,
          title: current?.title ?? "",
          artist: current?.artist ?? "",
          album: current?.album ?? "",
          positionMs: Math.round(playhead * 1000),
          durationMs: Math.round(duration * 1000),
          volume,
          queue: queue.map((tr) => ({ title: tr.title, artist: tr.artist })),
          queueIndex,
        },
      });
    } catch {}
  }

  async function regenerateToken() {
    try {
      desktopInfo = await withTimeout(callBackend<DesktopRemoteInfo>("regenerate_desktop_remote_token"), 2500, "Token");
      updateQr(desktopInfo?.connectUrl ?? desktopInfo?.wsUrl);
      remoteHint = "Nuovo token generato";
      window.setTimeout(() => (remoteHint = ""), 2200);
    } catch {}
  }

  async function copyWsUrl() {
    if (!desktopInfo?.wsUrl) return;
    try {
      await navigator.clipboard.writeText(desktopInfo.wsUrl);
      remoteHint = "URL WebSocket copiato negli appunti";
      window.setTimeout(() => (remoteHint = ""), 2200);
    } catch {}
  }

  async function scanAndroidDevices() {
    remoteBusy = true;
    try {
      remoteDevices = await withTimeout(callBackend<RemoteDevice[]>("discover_remote_devices"), 3500, "Scansione Wi-Fi");
      if (!remoteDevices.length) remoteHint = "Nessun telefono trovato. Verifica di essere sulla stessa rete Wi-Fi.";
      else remoteHint = `${remoteDevices.length} dispositivi Android trovati`;
    } catch {
      remoteHint = "Scansione LAN non disponibile";
    } finally {
      remoteBusy = false;
    }
  }

  async function pairAndroid(addr: string) {
    remoteBusy = true;
    try {
      remoteConnection = await withTimeout(
        callBackend<RemoteConnection>("pair_remote_device", { address: addr, deviceName: desktopInfo?.deviceName ?? "Spitify PC" }),
        4500,
        "Abbinamento",
      );
      remoteHint = `Connesso a ${remoteConnection.name}`;
      await pollRemoteStatus();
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
        callBackend<RemoteStatus>("get_remote_status", { address: remoteConnection.address, token: remoteConnection.token }),
        2500,
        "Stato Android",
      );
    } catch {}
  }

  async function sendToAndroid(command: string, extra: Record<string, unknown> = {}) {
    if (!remoteConnection) return;
    try {
      await withTimeout(
        callBackend("control_remote", { address: remoteConnection.address, token: remoteConnection.token, command, ...extra }),
        2500,
        "Comando Android",
      );
      await pollRemoteStatus();
    } catch {}
  }

  function fmtTime(sec: number): string {
    const s = Math.max(0, Math.floor(sec || 0));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return `${m}:${String(r).padStart(2, "0")}`;
  }

  const progressPct = $derived(duration > 0 ? Math.min(100, (playhead / duration) * 100) : 0);
</script>

<div class="app-canvas" data-theme={resolvedThemeAttr} style={rootThemeStyle}>
  <audio
    bind:this={audio}
    ontimeupdate={() => (playhead = audio?.currentTime || 0)}
    ondurationchange={() => (duration = audio?.duration || 0)}
    onended={() => { playing = false; playNext(); }}
    onplay={() => { playing = true; void pushSnapshot(); }}
    onpause={() => { playing = false; void pushSnapshot(); }}
  ></audio>

  {#if metroFlashEnabled && metroFlashOpacity > 0}
    <div class="metro-flash-overlay" style="opacity: {metroFlashOpacity};" aria-hidden="true"></div>
  {/if}

  {#if statusBanner}
    <div class="status-toast" role="status">{statusBanner}</div>
  {/if}

  <!-- ANDROID-IDENTICAL TOP HEADER (Home left; Download, Cerca, Profilo circles right) -->
  <header class="topbar-wrap">
    <div class="topbar-row">
      <h1 class="topbar-title">{tab}</h1>
      <div class="topbar-actions">
        <button class="header-circle-btn" onclick={() => openDownloadsModal(false)} aria-label="Download offline" title="Controllo Download">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
            <path d="M5 20h14v-2H5v2zm7-18v11.17l3.59-3.58L17 11l-5 5-5-5 1.41-1.41L11 13.17V2h1z"/>
          </svg>
          {#if allDownloadTracks.length > 0}<span class="badge-dot"></span>{/if}
        </button>

        <button class="header-circle-btn" onclick={openSearchOverlay} aria-label="Cerca" title="Cerca brani, artisti, podcast">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <circle cx="11" cy="11" r="7" />
            <path d="m20 20-3.8-3.8" />
          </svg>
        </button>

        <button class="header-circle-btn profile-ring" onclick={() => (showProfileSheet = true)} aria-label="Profilo" title="Profilo, Wrapped e Impostazioni">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
            <path d="M12 12c2.76 0 5-2.24 5-5s-2.24-5-5-5-5 2.24-5 5 2.24 5 5 5zm0 2c-3.33 0-10 1.67-10 5v2h20v-2c0-3.33-6.67-5-10-5z"/>
          </svg>
        </button>
      </div>
    </div>

    <!-- 5 FULL-WIDTH HOME FILTER CHIPS (Tutti | Musica | Podcast | Amici | Wrapped) -->
    {#if tab === "Home"}
      <div class="chips-strip" role="tablist" aria-label="Filtri Home">
        {#each [
          ["tutti", t("chip_all")],
          ["musica", t("chip_music")],
          ["podcast", t("chip_podcasts")],
          ["amici", t("chip_friends")],
          ["wrapped", t("chip_wrapped")],
        ] as [chipId, chipLabel]}
          <button
            role="tab"
            aria-selected={homeChip === chipId}
            class="home-chip-btn"
            class:wrapped-chip={chipId === "wrapped"}
            class:active={homeChip === chipId}
            onclick={() => selectHomeChip(chipId as HomeChip)}
          >
            {chipLabel}
          </button>
        {/each}
      </div>
    {/if}
  </header>

  <!-- MAIN SCROLLABLE WORKSPACE -->
  <main class="main-scroll">
    <div class="main-inner">
      {#if tab === "Home"}
        {#if homeChip === "tutti"}
          <!-- Dynamic Greeting & Date (1:1 Android) -->
          <section class="greeting-block">
            <h2 class="greeting-title">{dynamicGreeting}</h2>
            <p class="greeting-date">{formattedDateLabel}</p>
          </section>

          <!-- Radio Infinita Hero Card (1:1 Android) -->
          <section class="infinite-hero">
            {#if homePicks[0]?.artworkUrl}
              <div class="infinite-hero-bg" style="background-image: url('{homePicks[0].artworkUrl}');"></div>
            {/if}
            <div class="infinite-hero-scrim"></div>
            <div class="infinite-hero-content">
              <span class="made-for-you-pill">✦ CREATO PER TE</span>
              <h2>Radio infinita</h2>
              <p>Una radio infinita modellata sui tuoi ascolti</p>
              <button class="btn-primary" style="margin-top: 8px;" onclick={playInfiniteRadio}>
                <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M8 5v14l11-7z"/></svg>
                Riproduci
              </button>
            </div>
          </section>

          <!-- Accesso Rapido Section with Exact Android Gradient Cards -->
          <section class="home-section-card">
            <div class="section-heading-row">
              <h3 class="section-heading">Accesso rapido</h3>
            </div>
            <div class="quick-tiles-grid">
              <button
                class="quick-tile tile-liked"
                onclick={() => {
                  if (likedTracks.length > 0) void playFromQueue(likedTracks, 0);
                  else { tab = "Libreria"; libraryFilter = "preferiti"; showToast("Tocca il cuore su qualsiasi brano per salvarlo qui"); }
                }}
              >
                <div class="quick-tile-art">
                  <svg width="40" height="40" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                    <path d="M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z"/>
                  </svg>
                </div>
                <div>
                  <div class="quick-tile-title">Brani che ti piacciono</div>
                  <div class="quick-tile-sub">{likedTracks.length ? `${likedTracks.length} brani` : "La tua raccolta"}</div>
                </div>
              </button>

              <button
                class="quick-tile tile-discover"
                onclick={() => {
                  const pool = discoverPicks.length ? discoverPicks : homePicks;
                  if (pool.length) void playFromQueue(pool, 0);
                  else void loadInitialHomeFeed();
                }}
              >
                <div class="quick-tile-art">
                  <svg width="40" height="40" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                    <path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm2.19 12.19L6 18l3.81-8.19L18 6l-3.81 8.19zM12 10.9c-.61 0-1.1.49-1.1 1.1s.49 1.1 1.1 1.1 1.1-.49 1.1-1.1-.49-1.1-1.1-1.1z"/>
                  </svg>
                </div>
                <div>
                  <div class="quick-tile-title">Scopri</div>
                  <div class="quick-tile-sub">CREATO PER TE</div>
                </div>
              </button>

              <button
                class="quick-tile tile-mix"
                onclick={() => {
                  const pool = [...discoverPicks, ...homePicks].sort(() => Math.random() - 0.5);
                  if (pool.length) void playFromQueue(pool, 0);
                  else void loadInitialHomeFeed();
                }}
              >
                <div class="quick-tile-art">
                  <svg width="40" height="40" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                    <path d="M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z"/>
                  </svg>
                </div>
                <div>
                  <div class="quick-tile-title">Mix Scoperte</div>
                  <div class="quick-tile-sub">Nuove scoperte</div>
                </div>
              </button>

              <button
                class="quick-tile tile-downloads"
                onclick={() => openDownloadsModal(false)}
              >
                <div class="quick-tile-art">
                  <svg width="38" height="38" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                    <path d="M5 20h14v-2H5v2zm7-18v11.17l3.59-3.58L17 11l-5 5-5-5 1.41-1.41L11 13.17V2h1z"/>
                  </svg>
                </div>
                <div>
                  <div class="quick-tile-title">Download offline</div>
                  <div class="quick-tile-sub">{allDownloadTracks.length} brani • {formatBytesDesktop(allDownloadBytes)}</div>
                </div>
              </button>

              <button
                class="quick-tile tile-jam"
                onclick={() => openJamView("home", false)}
              >
                <div class="quick-tile-art">
                  <svg width="38" height="38" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                    <path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z"/>
                  </svg>
                </div>
                <div>
                  <div class="quick-tile-title">Spitify Jam</div>
                  <div class="quick-tile-sub">Ascolta con gli amici</div>
                </div>
              </button>
            </div>
          </section>

          <!-- Il tuo suono (Android 3-row multi-column track shelf expanded for widescreen) -->
          <section class="home-section-card">
            <div class="section-heading-row">
              <div>
                <h3 class="section-heading">Il tuo suono</h3>
                <div class="track-sub" style="margin-top: 2px;">Brani scelti in linea con i tuoi gusti</div>
              </div>
              <button class="btn-glass" onclick={() => void loadInitialHomeFeed()}>Aggiorna</button>
            </div>

            {#if loadingHome && homePicks.length === 0}
              <p class="track-sub" style="padding: 18px 0;">Caricamento selezioni da YouTube Music…</p>
            {:else if homePicks.length > 0}
              <div class="track-shelf-grid">
                {#each homePicks.slice(0, 9) as track, idx (track.videoId)}
                  <div
                    class="track-row-item"
                    class:playing-now={current?.videoId === track.videoId}
                    onclick={() => void playFromQueue(homePicks, idx)}
                    onkeydown={(e) => { if (e.key === "Enter") void playFromQueue(homePicks, idx); }}
                    role="button"
                    tabindex="0"
                  >
                    <div class="track-row-art">
                      {#if track.artworkUrl}<img src={track.artworkUrl} alt={track.title} loading="lazy" />{:else}♪{/if}
                    </div>
                    <div style="min-width: 0; flex: 1;">
                      <div class="track-title" style="color: {current?.videoId === track.videoId ? 'var(--primary)' : ''};">{track.title}</div>
                      <div class="track-sub">{track.artist}</div>
                    </div>
                    <button
                      class="btn-glass-circle"
                      style="width: 34px; height: 34px; background: transparent; border-color: transparent; color: {isLiked(track.videoId) ? 'var(--accent)' : 'var(--muted)'};"
                      onclick={(e) => toggleLike(track, e)}
                      aria-label="Mi piace"
                    >
                      {isLiked(track.videoId) ? "♥" : "♡"}
                    </button>
                    <button
                      class="btn-glass-circle"
                      style="width: 34px; height: 34px; background: transparent; border-color: transparent; color: {isDownloaded(track.videoId) ? 'var(--primary)' : 'var(--muted)'};"
                      onclick={(e) => void downloadTrackOffline(track, e)}
                      aria-label="Scarica offline"
                      title={isDownloaded(track.videoId) ? "Salvato offline" : "Scarica offline"}
                    >
                      {downloadingIds[track.videoId] ? "…" : isDownloaded(track.videoId) ? "✓" : "↓"}
                    </button>
                  </div>
                {/each}
              </div>
            {:else}
              <div class="row-between" style="padding: 12px 0;">
                <span class="track-sub">Connessione catalogo non raggiunta. Apri Cerca o riproduci file locali.</span>
                <button class="btn-primary" onclick={openSearchOverlay}>Cerca brani</button>
              </div>
            {/if}
          </section>

          <!-- Scopri musica widescreen grid -->
          {#if discoverPicks.length > 0}
            <section class="home-section-card">
              <div class="section-heading-row">
                <div>
                  <h3 class="section-heading">Scopri musica</h3>
                  <div class="track-sub" style="margin-top: 2px;">Nuove uscite e consigli personalizzati</div>
                </div>
              </div>
              <div class="cards-grid">
                {#each discoverPicks.slice(0, 12) as track, idx (track.videoId)}
                  <button class="track-card" onclick={() => void playFromQueue(discoverPicks, idx)}>
                    <div class="art-box">
                      {#if track.artworkUrl}<img src={track.artworkUrl} alt={track.title} loading="lazy" />{:else}♫{/if}
                    </div>
                    <div class="track-title">{track.title}</div>
                    <div class="track-sub">{track.artist}</div>
                  </button>
                {/each}
              </div>
            </section>
          {/if}

        {:else if homeChip === "musica"}
          <section class="home-section-card">
            <div class="section-heading-row" style="flex-wrap: wrap;">
              <div>
                <p class="eyebrow">ESPLORA GENERI</p>
                <h2 class="section-heading">Musica</h2>
              </div>
              <div style="display: flex; gap: 8px; flex-wrap: wrap;">
                {#each ["Top Hits Italia", "Pop Internazionale", "Hip-Hop Rap", "Rock Classico", "Indie Italia", "Colonne Sonore", "Elettronica Chill"] as genre}
                  <button
                    class="btn-glass"
                    class:active-pill={musicGenre === genre}
                    onclick={() => void loadMusicGenre(genre)}
                  >
                    {genre}
                  </button>
                {/each}
              </div>
            </div>

            {#if loadingMusic}
              <p class="track-sub" style="padding: 20px 0;">Caricamento {musicGenre}…</p>
            {:else if musicTracks.length > 0}
              <div class="cards-grid">
                {#each musicTracks as track, idx (track.videoId)}
                  <button class="track-card" onclick={() => void playFromQueue(musicTracks, idx)}>
                    <div class="art-box">
                      {#if track.artworkUrl}<img src={track.artworkUrl} alt={track.title} loading="lazy" />{:else}♪{/if}
                    </div>
                    <div class="track-title">{track.title}</div>
                    <div class="track-sub">{track.artist}</div>
                  </button>
                {/each}
              </div>
            {:else}
              <p class="track-sub">Nessun brano trovato per questo genere.</p>
            {/if}
          </section>

        {:else if homeChip === "podcast"}
          <section class="home-section-card">
            <div class="section-heading-row" style="flex-wrap: wrap;">
              <div>
                <p class="eyebrow">EPISODI E SHOW</p>
                <h2 class="section-heading">Podcast</h2>
              </div>
              <div style="display: flex; gap: 8px; flex-wrap: wrap;">
                {#each ["Podcast Italia", "Podcast Storia e Scienza", "Podcast Tecnologia", "Podcast Musica", "Podcast True Crime"] as topic}
                  <button class="btn-glass" onclick={() => void loadPodcasts(topic)}>{topic.replace("Podcast ", "")}</button>
                {/each}
              </div>
            </div>

            {#if loadingPodcasts}
              <p class="track-sub" style="padding: 20px 0;">Ricerca episodi podcast…</p>
            {:else if podcastTracks.length > 0}
              <div class="cards-grid">
                {#each podcastTracks as ep, idx (ep.videoId)}
                  <button class="track-card" onclick={() => void playFromQueue(podcastTracks, idx)}>
                    <div class="art-box">
                      {#if ep.artworkUrl}<img src={ep.artworkUrl} alt={ep.title} loading="lazy" />{:else}🎙{/if}
                    </div>
                    <div class="track-title">{ep.title}</div>
                    <div class="track-sub">{ep.artist}</div>
                  </button>
                {/each}
              </div>
            {:else}
              <p class="track-sub">Seleziona un argomento o cerca un podcast con il pulsante Cerca in alto.</p>
            {/if}
          </section>

        {:else if homeChip === "amici"}
          <section class="home-section-card" style="display: flex; flex-direction: column; gap: 18px;">
            <!-- WhatsApp-style Amicizie header matching Android FriendsScreen -->
            <div class="row-between" style="flex-wrap: wrap;">
              <div>
                <p class="eyebrow">SOCIAL &amp; PARTY</p>
                <h2 class="section-heading">{t("friends_title")}</h2>
              </div>
              <div style="display: flex; gap: 10px; align-items: center;">
                <button
                  class="header-circle-btn"
                  style="width: 42px; height: 42px; background: var(--primary-container); color: var(--on-primary-container); font-size: 22px; font-weight: 800;"
                  onclick={() => (showAddFriendModal = true)}
                  aria-label={t("friends_add")}
                  title={t("friends_add")}
                >
                  +
                </button>
                <button
                  class="btn-glass"
                  class:active-pill={friendsSelectMode}
                  onclick={() => { friendsSelectMode = !friendsSelectMode; if (!friendsSelectMode) selectedFriendIds = []; }}
                >
                  {friendsSelectMode ? t("friends_done") : t("friends_select")}
                </button>
                <button class="btn-glass" onclick={() => void copyMyFriendLink()}>
                  {t("friends_share_link")}
                </button>
              </div>
            </div>

            <!-- Multi-Jam Rooms List (In corso & Da riprendere) right inside Amici -->
            <div style="display: flex; flex-direction: column; gap: 10px;">
              <div class="row-between" style="flex-wrap: wrap;">
                <div style="display: flex; align-items: center; gap: 8px;">
                  <strong style="font-size: 16px;">Le tue Jam</strong>
                  {#if orderedJamRooms.length > 0}
                    <span class="jam-status-pill live">{orderedJamRooms.length}</span>
                  {/if}
                </div>
                <button class="btn-primary" style="height: 36px; padding: 0 14px; font-size: 13px;" onclick={() => createNewJamRoom(undefined, undefined, "amici")}>
                  + Nuova Jam
                </button>
              </div>

              {#if orderedJamRooms.length > 0}
                <div class="jam-rooms-list">
                  {#each orderedJamRooms as room (room.id)}
                    {@const isLive = room.id === activeJamId}
                    <div class="jam-room-card" class:live={isLive}>
                      <div style="min-width: 0; flex: 1; display: flex; flex-direction: column; gap: 4px;">
                        <div style="display: flex; align-items: center; gap: 8px; flex-wrap: wrap;">
                          <span class="jam-status-pill" class:live={isLive}>
                            {#if isLive}
                              <span class="jam-live-bars" aria-hidden="true"><span></span><span></span><span></span></span>
                              In corso
                            {:else}
                              Da riprendere
                            {/if}
                          </span>
                          <span style="font-family: monospace; font-size: 11.5px; color: var(--muted);">#{room.code}</span>
                        </div>
                        <div class="track-title" style="font-size: 15px;">{room.title}</div>
                        <div class="track-sub">
                          {room.participants.join(", ")} • {room.lastTrackTitle ? `♪ ${room.lastTrackTitle}${room.lastTrackArtist ? ` — ${room.lastTrackArtist}` : ""}` : "Pronta per l'ascolto"}
                        </div>
                      </div>
                      <div style="display: flex; align-items: center; gap: 6px; flex-shrink: 0;">
                        {#if isLive}
                          <button class="btn-primary" style="height: 36px; padding: 0 14px; font-size: 13px;" onclick={() => openJamView("amici", true)}>Apri</button>
                        {:else}
                          <button class="btn-primary" style="height: 36px; padding: 0 14px; font-size: 13px;" onclick={() => resumeJamRoom(room.id, "amici")}>Riprendi</button>
                          <button class="btn-glass-circle" style="width: 34px; height: 34px;" onclick={() => removeJamRoom(room.id)} aria-label="Rimuovi stanza Jam">✕</button>
                        {/if}
                      </div>
                    </div>
                  {/each}
                </div>
              {/if}
            </div>

            {#if friends.length === 0}
              <div style="padding: 36px 20px; text-align: center; border-radius: 20px; background: var(--surface);">
                <p style="color: var(--muted); margin: 0 0 16px;">{t("friends_empty")}</p>
                <div style="display: flex; gap: 10px; justify-content: center; flex-wrap: wrap;">
                  <button class="btn-primary" onclick={() => (showAddFriendModal = true)}>+ {t("friends_add")}</button>
                  <button class="btn-glass" onclick={() => void copyMyFriendLink()}>{t("friends_share_link")}</button>
                </div>
              </div>
            {:else}
              <div class="cards-grid" style="grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));">
                {#each friends as fr (fr.id)}
                  {@const sel = selectedFriendIds.includes(fr.id)}
                  <button
                    class="track-card"
                    style="flex-direction: row; align-items: center; gap: 12px; border-color: {sel ? 'var(--primary)' : ''}; background: {sel ? 'var(--primary-container)' : ''};"
                    onclick={() => friendsSelectMode ? toggleSelectFriend(fr.id) : (showWrappedParty = true)}
                  >
                    <div style="width: 48px; height: 48px; border-radius: 50%; background: linear-gradient(135deg, #9e4747, #5c2a28); display: grid; place-items: center; font-weight: 900; font-size: 18px; color: #fff; flex-shrink: 0;">
                      {fr.displayName.slice(0, 1).toUpperCase()}
                    </div>
                    <div style="flex: 1; min-width: 0;">
                      <div class="track-title">{fr.displayName}</div>
                      <div class="track-sub">@{fr.username}{fr.totalMinutes ? ` • ${fr.totalMinutes} min` : ""}</div>
                    </div>
                    {#if friendsSelectMode}
                      <span style="font-weight: 900; color: var(--primary);">{sel ? "✓" : "○"}</span>
                    {/if}
                  </button>
                {/each}
              </div>
            {/if}

            <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 12px; margin-top: 4px;">
              <button class="btn-glass" style="height: 52px; justify-content: center; font-size: 14.5px;" onclick={() => createNewJamRoom(undefined, undefined, "amici")}>
                {t("friends_start_jam")}
              </button>
              {#if isWrappedPartySeason}
                <button
                  style="height: 52px; border: 0; border-radius: 999px; background: linear-gradient(90deg, #7c3aed, #ff2e93); color: #fff; font-weight: 800; font-size: 14.5px; cursor: pointer;"
                  onclick={() => (showWrappedParty = true)}
                >
                  {t("friends_start_party")}
                </button>
              {/if}
            </div>
          </section>

        {:else if homeChip === "wrapped"}
          <section class="home-section-card" style="display: flex; flex-direction: column; gap: 18px;">
            <div>
              <p class="eyebrow">SPITIFY WRAPPED {currentYear}</p>
              <h2 class="section-heading">{t("wrapped_in_music", { year: currentYear })}</h2>
            </div>

            <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(300px, 1fr)); gap: 16px;">
              <div style="padding: 24px; border-radius: 24px; background: linear-gradient(135deg, #2d1b4e, #7c3aed 48%, #ff2e93); border: 1px solid rgba(255,255,255,0.18); display: flex; flex-direction: column; justify-content: space-between; gap: 16px;">
                <div>
                  <span style="font-size: 11px; font-weight: 800; letter-spacing: 0.1em; opacity: 0.9;">SPITIFY WRAPPED {currentYear}</span>
                  <h3 style="margin: 8px 0 6px; font-size: 28px; color: #fff;">{t("wrapped_your_wrapped", { year: currentYear })}</h3>
                  <p style="margin: 0; color: rgba(255,255,255,0.88); font-size: 14px;">{t("wrapped_sub")}</p>
                </div>
                <button class="btn-primary" style="background: #fff; color: #141111; align-self: flex-start;" onclick={openWrappedOverlay}>
                  {t("wrapped_cta")} →
                </button>
              </div>

              <div style="padding: 24px; border-radius: 24px; background: linear-gradient(135deg, #1b1736, #4338ca 52%, #ec4899); border: 1px solid rgba(255,255,255,0.18); display: flex; flex-direction: column; justify-content: space-between; gap: 16px;">
                <div>
                  <span style="font-size: 11px; font-weight: 800; letter-spacing: 0.1em; opacity: 0.9;">CLASSIFICA AMICI</span>
                  <h3 style="margin: 8px 0 6px; font-size: 28px; color: #fff;">{t("wrapped_party")}</h3>
                  <p style="margin: 0; color: rgba(255,255,255,0.88); font-size: 14px;">{t("party_welcome_sub", { year: currentYear })}</p>
                </div>
                <button class="btn-primary" style="background: #fff; color: #141111; align-self: flex-start;" onclick={() => (showWrappedParty = true)}>
                  {t("friends_start_party")} →
                </button>
              </div>
            </div>

            {#if topTracksList.length > 0}
              <div>
                <h3 style="margin: 4px 0 12px; font-size: 18px;">{t("wrapped_top_songs", { year: currentYear })}</h3>
                <div class="track-shelf-grid">
                  {#each topTracksList.slice(0, 6) as tr, idx}
                    <button
                      class="track-row-item"
                      onclick={() => void playFromQueue([{ videoId: tr.videoId, title: tr.title, artist: tr.artist, album: tr.album, artworkUrl: tr.artworkUrl }], 0)}
                    >
                      <strong style="width: 24px; color: var(--primary);">#{idx + 1}</strong>
                      <div class="track-row-art">
                        {#if tr.artworkUrl}<img src={tr.artworkUrl} alt={tr.title} />{:else}♪{/if}
                      </div>
                      <div style="min-width: 0; flex: 1;">
                        <div class="track-title">{tr.title}</div>
                        <div class="track-sub">{tr.artist} • {tr.plays} play</div>
                      </div>
                    </button>
                  {/each}
                </div>
              </div>
            {/if}
          </section>
        {/if}

      {:else if tab === "Statistiche"}
        {@const totalPlaysCount = topTracksList.reduce((acc, tr) => acc + (tr.plays || 0), 0)}
        {@const peakHour = listeningHours.length
          ? (() => {
              const buckets: Record<number, number> = {};
              for (const h of listeningHours) buckets[h] = (buckets[h] || 0) + 1;
              const best = Object.entries(buckets).sort((a, b) => b[1] - a[1])[0]?.[0];
              return best !== undefined ? `${String(best).padStart(2, "0")}:00` : "—";
            })()
          : "—"}
        <section class="home-section-card">
          <div class="section-heading-row" style="flex-wrap: wrap;">
            <div>
              <p class="eyebrow">LE TUE STATISTICHE • SU QUESTO DISPOSITIVO</p>
              <h2 class="section-heading">Statistiche di ascolto</h2>
            </div>
            <div style="display: flex; gap: 8px; flex-wrap: wrap; align-items: center;">
              {#each [["all", "Tutto"], ["30d", "30 giorni"], ["7d", "7 giorni"]] as [pId, pLbl]}
                <button
                  class="btn-glass"
                  class:active-pill={statsPeriod === pId}
                  style="height: 34px; padding: 0 14px;"
                  onclick={() => (statsPeriod = pId as typeof statsPeriod)}
                >
                  {pLbl}
                </button>
              {/each}
              <button class="btn-glass" onclick={() => (showWrappedParty = true)}>Wrapped Party</button>
              <button class="btn-primary" onclick={openWrappedOverlay}>Spitify Wrapped {currentYear}</button>
            </div>
          </div>

          <!-- 4 KPI Cards matching Android ListeningStats & HomeScreen -->
          <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 14px; margin-bottom: 22px;">
            <div class="glass-panel" style="padding: 20px; border-radius: 22px;">
              <p class="eyebrow">MINUTI ASCOLTATI</p>
              <strong style="font-size: 36px; font-variant-numeric: tabular-nums; color: var(--primary);">{Math.round(totalMinutes).toLocaleString("it-IT")}</strong>
              <div class="track-sub" style="margin-top: 2px;">minuti totali • Fascia top {peakHour}</div>
            </div>
            <div class="glass-panel" style="padding: 20px; border-radius: 22px;">
              <p class="eyebrow">BRANI TRACCIATI</p>
              <strong style="font-size: 36px; font-variant-numeric: tabular-nums;">{topTracksList.length}</strong>
              <div class="track-sub" style="margin-top: 2px;">{totalPlaysCount} ascolti registrati</div>
            </div>
            <div class="glass-panel" style="padding: 20px; border-radius: 22px; display: flex; align-items: center; gap: 14px;">
              <div style="width: 54px; height: 54px; border-radius: 50%; overflow: hidden; background: linear-gradient(135deg, #9e4747, #5c2a28); display: grid; place-items: center; font-weight: 900; font-size: 20px; color: #fff; flex-shrink: 0;">
                {#if topArtistsList[0]?.artworkUrl}
                  <img src={topArtistsList[0].artworkUrl} alt={topArtistsList[0].name} style="width: 100%; height: 100%; object-fit: cover;" />
                {:else}
                  {(topArtistsList[0]?.name || "S").slice(0, 1).toUpperCase()}
                {/if}
              </div>
              <div style="min-width: 0; flex: 1;">
                <p class="eyebrow">ARTISTA #1</p>
                <div class="track-title" style="font-size: 18px;">{topArtistsList[0]?.name ?? "Nessuno ancora"}</div>
                <div class="track-sub">{topArtistsList[0] ? `${topArtistsList[0].plays} play • ${topArtistsList[0].minutes.toFixed(1)} min` : "Inizia ad ascoltare"}</div>
              </div>
            </div>
            <div class="glass-panel" style="padding: 20px; border-radius: 22px;">
              <p class="eyebrow">LIBRERIA &amp; SOCIAL</p>
              <strong style="font-size: 36px; font-variant-numeric: tabular-nums;">{likedTracks.length}</strong>
              <div class="track-sub" style="margin-top: 2px;">Mi piace • {offlineTracks.length} offline • {friends.length} amici</div>
            </div>
          </div>

          <!-- 2-Column Widescreen Top Brani + Top Artisti -->
          <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(360px, 1fr)); gap: 20px;">
            <div>
              <h3 style="margin: 0 0 12px; font-size: 18px; font-weight: 800;">Top Brani</h3>
              {#if topTracksList.length > 0}
                <div style="display: flex; flex-direction: column; gap: 6px;">
                  {#each topTracksList.slice(0, 10) as tr, idx}
                    <button
                      class="track-row-item"
                      onclick={() => void playFromQueue([{ videoId: tr.videoId, title: tr.title, artist: tr.artist, album: tr.album, artworkUrl: tr.artworkUrl }], 0)}
                    >
                      <strong style="width: 28px; color: var(--primary); font-variant-numeric: tabular-nums;">#{idx + 1}</strong>
                      <div class="track-row-art">
                        {#if tr.artworkUrl}<img src={tr.artworkUrl} alt={tr.title} />{:else}♪{/if}
                      </div>
                      <div style="min-width: 0; flex: 1;">
                        <div class="track-title">{tr.title}</div>
                        <div class="track-sub">{tr.artist} • {tr.plays} play • {tr.minutes.toFixed(1)} min</div>
                      </div>
                    </button>
                  {/each}
                </div>
              {:else}
                <p class="track-sub">Riproduci qualsiasi brano dalla Home o da Cerca per popolare i tuoi Top Brani in tempo reale.</p>
              {/if}
            </div>

            <div>
              <h3 style="margin: 0 0 12px; font-size: 18px; font-weight: 800;">Top Artisti</h3>
              {#if topArtistsList.length > 0}
                <div style="display: flex; flex-direction: column; gap: 6px;">
                  {#each topArtistsList.slice(0, 10) as art, idx}
                    <div class="track-row-item" style="cursor: default;">
                      <strong style="width: 28px; color: var(--primary); font-variant-numeric: tabular-nums;">#{idx + 1}</strong>
                      <div class="track-row-art" style="border-radius: 50%;">
                        {#if art.artworkUrl}<img src={art.artworkUrl} alt={art.name} />{:else}<strong style="font-size: 18px;">{art.name.slice(0, 1).toUpperCase()}</strong>{/if}
                      </div>
                      <div style="min-width: 0; flex: 1;">
                        <div class="track-title">{art.name}</div>
                        <div class="track-sub">{art.plays} ascolti • {art.minutes.toFixed(1)} min</div>
                      </div>
                    </div>
                  {/each}
                </div>
              {:else}
                <p class="track-sub">I tuoi artisti più ascoltati appariranno automaticamente qui e nel tuo Spitify Wrapped.</p>
              {/if}
            </div>
          </div>
        </section>

      {:else if tab === "Libreria"}
        <section class="home-section-card">
          <div class="section-heading-row" style="flex-wrap: wrap;">
            <div>
              <p class="eyebrow">RACCOLTA & OFFLINE</p>
              <h2 class="section-heading">La tua Libreria</h2>
            </div>
            <div style="display: flex; gap: 8px; flex-wrap: wrap; align-items: center;">
              {#each [
                ["tutti", "Tutti"],
                ["preferiti", `Mi piace (${likedTracks.length})`],
                ["offline", `Offline (${offlineTracks.length})`],
                ["locali", `File PC (${localTracks.length})`],
              ] as [fId, fLbl]}
                <button
                  class="btn-glass"
                  class:active-pill={libraryFilter === fId}
                  onclick={() => (libraryFilter = fId as typeof libraryFilter)}
                >
                  {fLbl}
                </button>
              {/each}
              <label class="btn-primary" style="height: 38px; padding: 0 16px;">
                ＋ File Locali
                <input type="file" accept="audio/*" multiple hidden onchange={chooseLocalFiles} />
              </label>
            </div>
          </div>

          {#if allLibraryTracks.length > 0}
            <div class="cards-grid">
              {#each allLibraryTracks as track, i (track.videoId)}
                <button class="track-card" onclick={() => void playFromQueue(allLibraryTracks, i)}>
                  <div class="art-box">
                    {#if track.artworkUrl}<img src={track.artworkUrl} alt={track.title} />{:else}♫{/if}
                  </div>
                  <div class="track-title">{track.title}</div>
                  <div class="track-sub">{track.artist}{isDownloaded(track.videoId) || track.localUrl ? " • Offline" : ""}</div>
                </button>
              {/each}
            </div>
          {:else}
            <div style="padding: 36px 20px; text-align: center; border-radius: 20px; background: var(--surface);">
              <h3 style="margin: 0 0 6px;">La tua libreria è ancora vuota</h3>
              <p class="track-sub" style="margin: 0 0 16px;">Salva brani nei Mi piace, scaricali per l'ascolto offline o carica MP3, FLAC e WAV dal tuo computer.</p>
              <div style="display: flex; gap: 10px; justify-content: center; flex-wrap: wrap;">
                <button class="btn-primary" onclick={openSearchOverlay}>Cerca musica</button>
                <label class="btn-glass">
                  ＋ Aggiungi file audio dal PC
                  <input type="file" accept="audio/*" multiple hidden onchange={chooseLocalFiles} />
                </label>
              </div>
            </div>
          {/if}
        </section>

      {:else if tab === "Metronomo"}
        <!-- TOP ROW: 2 Liquid Glass Cards Side-by-Side (Pendolo & Battiti left, BPM right) -->
        <div class="metronome-top-row">
          <!-- LEFT CARD: Pendulum + Clickable Beat LEDs -->
          <section class="home-section-card" style="margin-bottom: 0; display: flex; flex-direction: column; align-items: center; justify-content: space-between; gap: 18px; padding: 26px;">
            <div style="text-align: center;">
              <p class="eyebrow">METRONOMO MANUALE AUTONOMO</p>
              <h2 class="section-heading">Pendolo &amp; Battiti</h2>
              <p class="track-sub" style="margin: 4px 0 0;">Studio indipendente • fino a 800+ BPM</p>
            </div>

            <svg viewBox="0 0 260 220" style="width: min(100%, 260px); height: 210px; overflow: visible;" aria-hidden="true">
              <polygon
                points="68,200 192,200 152,22 108,22"
                fill="rgba(54, 42, 43, 0.52)"
                stroke="rgba(232, 184, 178, 0.30)"
                stroke-width="2"
              />
              {#each [0, 1, 2, 3, 4, 5, 6] as stepIdx}
                {@const sy = 56 + stepIdx * 18}
                <line x1="112" y1={sy} x2="148" y2={sy} stroke="rgba(182, 164, 162, 0.30)" stroke-width="1.2" />
              {/each}
              <g transform="rotate({pendulumDeg} 130 28)">
                <line x1="130" y1="28" x2="130" y2="178" stroke="#e8b8b2" stroke-width="4.5" stroke-linecap="round" />
                <circle cx="130" cy="178" r="18" fill="rgba(232, 184, 178, 0.28)" />
                <circle cx="130" cy="178" r="11" fill="#e8b8b2" />
              </g>
              <circle cx="130" cy="28" r="5" fill="#fce4e1" />
            </svg>

            <div style="width: 100%; text-align: center;">
              <p class="track-sub" style="margin: 0 0 12px;">Battiti della misura (clicca per modificare l'accento)</p>
              <div class="led-row">
                {#each Array(metroBeats) as _, idx}
                  {@const mode = metroBeatModes[idx] ?? (idx === 0 ? "accent" : "normal")}
                  <button
                    class="beat-led-btn"
                    class:accent-mode={mode === "accent"}
                    class:mute-mode={mode === "mute"}
                    class:lit={metroLitBeat === idx && metroRunning}
                    onclick={() => cycleMetroBeatMode(idx)}
                    aria-label="Battito {idx + 1}: {mode}"
                  >
                    <span>{idx + 1}</span>
                    <span style="font-size: 9px; opacity: 0.85;">{mode === "accent" ? "⚡" : mode === "mute" ? "✕" : "•"}</span>
                  </button>
                {/each}
              </div>
            </div>
          </section>

          <!-- RIGHT CARD: BPM (Clickable unlimited + Hold-accelerating steppers + 20-800 Slider) -->
          <section class="home-section-card" style="margin-bottom: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 18px; padding: 26px;">
            <button
              class="bpm-clickable-btn"
              onclick={openBpmModal}
              aria-label="BPM attuale {metroBpm}, clicca per inserire qualsiasi velocità"
              title="Clicca per digitare qualsiasi BPM senza limiti"
            >
              <div style="display: flex; align-items: baseline; gap: 10px;">
                <span style="font-size: 68px; font-weight: 800; letter-spacing: -0.04em; line-height: 1; font-variant-numeric: tabular-nums;">{metroBpm}</span>
                <span style="font-size: 20px; font-weight: 800; color: var(--primary);">BPM</span>
                <span style="font-size: 16px; color: var(--primary); opacity: 0.8;" aria-hidden="true">✎</span>
              </div>
              <span class="made-for-you-pill">{tempoMarking(metroBpm)}</span>
              <span class="track-sub" style="font-size: 11.5px; margin-top: 2px;">Clicca il numero per digitare qualsiasi BPM</span>
            </button>

            <div style="display: flex; justify-content: center; gap: 16px;">
              {#each [-5, -1, 1, 5] as delta}
                <button
                  class="metro-step-btn"
                  onpointerdown={() => startStepHold(delta)}
                  onpointerup={stopStepHold}
                  onpointerleave={stopStepHold}
                  onpointercancel={stopStepHold}
                  onkeydown={(e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); applyStepBpm(delta); } }}
                  aria-label="Varia BPM di {delta > 0 ? `+${delta}` : delta}"
                >
                  {delta > 0 ? `+${delta}` : delta}
                </button>
              {/each}
            </div>

            <div style="width: 100%; margin-top: 4px;">
              <input
                class="slider-clean"
                type="range"
                min="20"
                max="800"
                value={Math.max(20, Math.min(800, metroBpm))}
                oninput={(e) => onBpmChange(Number((e.currentTarget as HTMLInputElement).value), true)}
                aria-label="Cursore BPM 20-800"
              />
              <div class="row-between" style="font-size: 11.5px; color: var(--muted); margin-top: 4px;">
                <span>20 BPM</span>
                <span>800 BPM</span>
              </div>
            </div>
          </section>
        </div>

        <!-- BELOW: Misure, Allenamento & Timbro, Suono Click, Switch bianco e AVVIA/FERMA METRONOMO -->
        <section class="home-section-card" style="display: flex; flex-direction: column; gap: 18px;">
          <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(280px, 1fr)); gap: 18px;">
            <div>
              <p class="eyebrow">MISURE</p>
              <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-top: 8px;">
                {#each [[2, "2/4"], [3, "3/4"], [4, "4/4"], [5, "5/4"], [6, "6/8"], [7, "7/8"], [12, "12/8"]] as [b, label]}
                  <button
                    class="btn-glass"
                    class:active-pill={metroBeats === Number(b)}
                    style="height: 38px; padding: 0 15px;"
                    onclick={() => selectMetroBeats(Number(b))}
                  >
                    {label}
                  </button>
                {/each}
              </div>
            </div>

            <div>
              <p class="eyebrow">SUDDIVISIONI</p>
              <div style="display: flex; gap: 8px; margin-top: 8px;">
                {#each [[1, "1/4"], [2, "1/8"], [3, "3/8"], [4, "1/16"]] as [d, lbl]}
                  <button
                    class="btn-glass"
                    class:active-pill={metroDiv === Number(d)}
                    style="height: 38px; flex: 1; justify-content: center;"
                    onclick={() => { metroDiv = Number(d); syncRunningMetronome(); }}
                  >
                    {lbl}
                  </button>
                {/each}
              </div>
            </div>
          </div>
        </section>

        <section class="home-section-card" style="display: flex; flex-direction: column; gap: 16px;">
          <h3 class="section-heading" style="font-size: 18px;">Allenamento &amp; Timbro</h3>

          <button
            class="btn-glass"
            style="width: 100%; height: 54px; border-radius: 18px; justify-content: center; flex-direction: column; gap: 2px; background: rgba(92, 42, 40, 0.45); border-color: rgba(232, 184, 178, 0.28);"
            onclick={tapTempo}
          >
            <span style="font-weight: 800; font-size: 14px; letter-spacing: 0.04em;">TAP TEMPO</span>
            <span style="font-size: 11.5px; color: var(--muted);">{tapInfo || "Clicca ripetutamente a tempo (fino a 800 BPM)"}</span>
          </button>

          <div>
            <p class="eyebrow">SUONO CLICK</p>
            <div style="display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; margin-top: 8px;">
              {#each [["wood", "Legno"], ["beep", "Beep"], ["rimshot", "Rimshot"], ["cowbell", "Cowbell"]] as [id, label]}
                <button
                  class="btn-glass"
                  class:active-pill={metroSound === id}
                  style="height: 40px; justify-content: center;"
                  onclick={() => { metroSound = id as ClickKind; syncRunningMetronome(); }}
                >
                  {label}
                </button>
              {/each}
            </div>
          </div>

          <div class="row-between" style="padding: 12px 16px; border-radius: 16px; background: var(--surface);">
            <span style="font-size: 14px; font-weight: 600;">⚡ Flash schermo sul battito</span>
            <button
              type="button"
              role="switch"
              aria-checked={metroFlashEnabled}
              aria-label="Flash schermo sul battito"
              class="spitify-switch"
              onclick={() => (metroFlashEnabled = !metroFlashEnabled)}
            >
              <span class="spitify-switch-thumb"></span>
            </button>
          </div>

          <button
            class="metro-start-btn"
            class:running={metroRunning}
            onclick={toggleMetronome}
          >
            <span>{metroRunning ? "❚❚ FERMA METRONOMO" : "▶ AVVIA METRONOMO"}</span>
          </button>
        </section>
      {/if}
    </div>
  </main>

  <!-- FLOATING TRANSLUCENT LIQUID GLASS MINI PLAYER + BOTTOM NAVIGATION (1:1 ANDROID) -->
  <div class="floating-dock">
    {#if current}
      <div
        class="mini-player"
        onclick={() => (playerOpen = true)}
        onkeydown={(e) => { if (e.key === "Enter" || e.key === " ") playerOpen = true; }}
        role="button"
        tabindex="0"
      >
        <div class="mini-art">
          {#if current.artworkUrl}<img src={current.artworkUrl} alt={current.title} />{:else}♫{/if}
        </div>
        <div style="min-width: 0; flex: 1;">
          <div class="track-title">{current.title}</div>
          <div class="track-sub">{current.artist}{resolvingStream ? " • Caricamento…" : ""}</div>
        </div>
        <div style="display: flex; gap: 8px; align-items: center;" onclick={(e) => e.stopPropagation()} role="none">
          <button class="mini-play-circle" onclick={togglePlay} aria-label={playing ? "Pausa" : "Riproduci"}>
            {#if playing}
              <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M6 5h4v14H6zm8 0h4v14h-4z"/></svg>
            {:else}
              <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M8 5v14l11-7z"/></svg>
            {/if}
          </button>
          <button class="btn-glass-circle" style="width: 38px; height: 38px; background: transparent; border-color: transparent;" onclick={playNext} aria-label="Successivo">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"/></svg>
          </button>
        </div>
        <div class="mini-progress-track">
          <div class="mini-progress-fill" style="width: {progressPct}%;"></div>
        </div>
      </div>
    {/if}

    <nav class="bottom-nav glass-pill" aria-label="Navigazione principale">
      <button class="nav-pill-btn" class:active={tab === "Home"} onclick={() => (tab = "Home")}>
        <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/></svg>
        <span>Home</span>
      </button>
      <button class="nav-pill-btn" class:active={tab === "Statistiche"} onclick={() => (tab = "Statistiche")}>
        <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M5 9.2h3V19H5zM10.6 5h2.8v14h-2.8zm5.6 8H19v6h-2.8z"/></svg>
        <span>Statistiche</span>
      </button>
      <button class="nav-pill-btn" class:active={tab === "Libreria"} onclick={() => (tab = "Libreria")}>
        <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18c-.31-.11-.65-.18-1-.18-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3V8h3V6h-5z"/></svg>
        <span>Libreria</span>
      </button>
      <button class="nav-pill-btn" class:active={tab === "Metronomo"} onclick={() => (tab = "Metronomo")}>
        <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M9 3h6l3.6 17.2c.1.4-.2.8-.7.8H6.1c-.5 0-.8-.4-.7-.8L9 3zm3 4-1.5 9.5h3L12 7z"/></svg>
        <span>Metronomo</span>
      </button>
    </nav>
  </div>

  <!-- WIDESCREEN SPLIT FULLSCREEN PLAYER (Left: Cover + Controls, Right: Synced Lyrics + Equalizer) -->
  {#if playerOpen && current}
    {@const remotePhoneActive = Boolean(remoteConnection)}
    {@const remoteClientsConnected = (desktopInfo?.connectedClients ?? 0) > 0}
    {@const activePillLabel = remotePhoneActive
      ? (remoteConnection?.name || "Telefono Android")
      : remoteClientsConnected
        ? "Telefono Android"
        : "Audio"}
    {@const shownTitle = remotePhoneActive && remoteStatus?.title ? remoteStatus.title : current.title}
    {@const shownArtist = remotePhoneActive && remoteStatus?.artist ? remoteStatus.artist : current.artist}
    {@const shownPlaying = remotePhoneActive && remoteStatus ? remoteStatus.playing : playing}
    {@const shownPosSec = remotePhoneActive && remoteStatus ? remoteStatus.position / 1000 : playhead}
    {@const shownDurSec = remotePhoneActive && remoteStatus && remoteStatus.duration > 0 ? remoteStatus.duration / 1000 : duration}
    <div class="overlay-full" style="padding: 20px 28px;" role="dialog" aria-label="Lettore Spitify">
      {#if ambientGlow && current.artworkUrl}
        <div
          style="
            position: fixed;
            inset: -48px;
            background-image: url('{current.artworkUrl}');
            background-size: cover;
            background-position: center;
            filter: blur(68px) brightness(0.30) saturate(1.35);
            z-index: -1;
          "
        ></div>
      {/if}

      <div style="width: min(1560px, 100%); margin: 0 auto 14px;" class="row-between">
        <button class="btn-glass" onclick={() => (playerOpen = false)}>⌄ Riduci</button>
        <div style="display: flex; gap: 8px;">
          <button
            class="btn-glass"
            class:active-pill={isLiked(current.videoId)}
            onclick={() => current && toggleLike(current)}
          >
            {isLiked(current.videoId) ? "♥ Nei Mi piace" : "♡ Mi piace"}
          </button>
          <button
            class="btn-glass"
            class:active-pill={isDownloaded(current.videoId)}
            onclick={() => current && void downloadTrackOffline(current)}
          >
            {downloadingIds[current.videoId] ? "Download…" : isDownloaded(current.videoId) ? "✓ Salvato offline" : "↓ Scarica offline"}
          </button>
        </div>
      </div>

      <div class="player-widescreen-grid">
        <!-- LEFT PANE: Artwork, Seekbar, Center Device Pill (Audio > / Telefono Android >) & Transport -->
        <section class="glass-panel" style="padding: 22px; display: flex; flex-direction: column; justify-content: space-between; gap: 12px;">
          <div class="art-box player-art-box">
            {#if current.artworkUrl}<img src={current.artworkUrl} alt={shownTitle} />{:else}♪{/if}
          </div>

          <div>
            <p class="eyebrow">{remotePhoneActive ? `IN RIPRODUZIONE SU ${activePillLabel.toUpperCase()}` : "IN RIPRODUZIONE"}</p>
            <h2 style="margin: 2px 0 4px; font-size: 22px; line-height: 1.18;">{shownTitle}</h2>
            <p class="track-sub" style="font-size: 14px; margin: 0;">{shownArtist}</p>
          </div>

          <div style="display: flex; flex-direction: column; gap: 8px;">
            <div>
              <input
                class="slider-clean"
                type="range"
                min="0"
                max={shownDurSec || 1}
                step="0.25"
                value={shownPosSec}
                oninput={(e) => {
                  const sec = Number((e.currentTarget as HTMLInputElement).value);
                  if (remotePhoneActive) void sendToAndroid("seek", Math.round(sec * 1000));
                  else if (audio) audio.currentTime = sec;
                }}
              />
              <div class="row-between" style="font-size: 12px; color: var(--muted); margin-top: 4px;">
                <span>{fmtTime(shownPosSec)}</span>
                <span>{fmtTime(shownDurSec)}</span>
              </div>
            </div>

            <!-- CENTER DEVICE PILL (Audio > when local, Telefono Android > when connected) -->
            <button
              class="player-device-pill"
              class:remote-active={remotePhoneActive || remoteClientsConnected}
              onclick={openAudioDevicesSheet}
              aria-label="Audio e Dispositivi Connessi"
            >
              {#if remotePhoneActive || remoteClientsConnected}
                <span class="live-green-dot" style="width: 7px; height: 7px;"></span>
                <span>📱</span>
              {:else}
                <span>♫</span>
              {/if}
              <span>{activePillLabel}</span>
              <span style="opacity: 0.65;">›</span>
            </button>
          </div>

          <div class="row-between" style="justify-content: center; gap: 16px;">
            <button
              class="btn-glass-circle"
              onclick={() => (remotePhoneActive ? void sendToAndroid("previous") : playPrev())}
              aria-label="Precedente"
            >⏮</button>
            <button
              class="btn-primary"
              style="height: 50px; padding: 0 28px; font-size: 15px;"
              onclick={() => (remotePhoneActive ? void sendToAndroid(shownPlaying ? "pause" : "play") : togglePlay())}
            >
              {shownPlaying ? "❚❚ Pausa" : "▶ Riproduci"}
            </button>
            <button
              class="btn-glass-circle"
              onclick={() => (remotePhoneActive ? void sendToAndroid("next") : playNext())}
              aria-label="Successivo"
            >⏭</button>
          </div>

          <div style="display: flex; align-items: center; gap: 10px;">
            <span class="track-sub" style="flex-shrink: 0;">Volume</span>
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
                if (remotePhoneActive) void sendToAndroid("volume", Math.round(volume * 100));
              }}
            />
            <span class="track-sub" style="width: 38px; text-align: right;">{Math.round(volume * 100)}%</span>
          </div>
        </section>

        <!-- RIGHT PANE: Synced Lyrics & 15-Band Equalizer -->
        <section class="glass-panel" style="padding: 22px; display: flex; flex-direction: column; gap: 16px; min-height: 460px;">
          <div class="row-between" style="flex-wrap: wrap;">
            <div style="display: flex; gap: 8px;">
              <button
                class="btn-glass"
                class:active-pill={playerRightTab === "lyrics"}
                onclick={() => (playerRightTab = "lyrics")}
              >
                Testi Sincronizzati
              </button>
              <button
                class="btn-glass"
                class:active-pill={playerRightTab === "eq"}
                onclick={() => (playerRightTab = "eq")}
              >
                Equalizzatore 15 Bande
              </button>
            </div>

            {#if playerRightTab === "lyrics"}
              <div style="display: flex; gap: 6px; align-items: center;">
                <button class="btn-glass" style="height: 30px; padding: 0 10px; font-size: 12px;" onclick={() => (syncOffsetSec = +(syncOffsetSec - 0.5).toFixed(1))}>-0.5s</button>
                <span class="track-sub">{syncOffsetSec === 0 ? "Sync 0s" : `${syncOffsetSec > 0 ? "+" : ""}${syncOffsetSec}s`}</span>
                <button class="btn-glass" style="height: 30px; padding: 0 10px; font-size: 12px;" onclick={() => (syncOffsetSec = +(syncOffsetSec + 0.5).toFixed(1))}>+0.5s</button>
              </div>
            {:else}
              <div style="display: flex; align-items: center; gap: 10px; font-size: 13px; font-weight: 700;">
                <span>{eqEnabled ? "EQ Attivo" : "EQ Disattivato"}</span>
                <button
                  type="button"
                  role="switch"
                  aria-checked={eqEnabled}
                  aria-label="Attiva Equalizzatore"
                  class="spitify-switch"
                  onclick={() => toggleEqEnabled(!eqEnabled)}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>
            {/if}
          </div>

          {#if playerRightTab === "lyrics"}
            <div
              bind:this={lyricsContainerEl}
              onwheel={handleLyricsScroll}
              ontouchmove={handleLyricsScroll}
              style="flex: 1; overflow-y: auto; display: flex; flex-direction: column; gap: 12px; padding: 8px 4px; max-height: 520px;"
            >
              {#if lyricsLoading}
                <p class="track-sub">Ricerca testi sincronizzati su LRCLIB…</p>
              {:else if lyricsLines.length > 0}
                {#each lyricsLines as line, i}
                  <button
                    class={i === activeLyricIdx ? "lyric-active" : ""}
                    style="text-align: left; border: 0; background: transparent; cursor: pointer; font-size: {i === activeLyricIdx ? '24px' : '17px'}; font-weight: {i === activeLyricIdx ? 800 : 600}; color: {i === activeLyricIdx ? '#ffffff' : 'rgba(247,241,240,0.42)'}; line-height: 1.35; transition: all 0.16s ease;"
                    onclick={() => { if (audio) audio.currentTime = line.timeSec; }}
                  >
                    {line.text}
                  </button>
                {/each}
              {:else}
                <p class="track-sub">Testo sincronizzato non trovato per "{current.title}".</p>
              {/if}
            </div>
          {:else}
            <div style="display: flex; flex-direction: column; gap: 14px;">
              <div style="display: flex; gap: 8px; flex-wrap: wrap;">
                {#each Object.keys(EQ_PRESETS) as pName}
                  <button
                    class="btn-glass"
                    class:active-pill={eqPreset === pName}
                    style="height: 32px; padding: 0 12px;"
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
                      oninput={(e) => setEqBand(idx, Number((e.currentTarget as HTMLInputElement).value))}
                    />
                    <span>{hz >= 1000 ? `${hz / 1000}k` : hz}</span>
                  </div>
                {/each}
              </div>
            </div>
          {/if}
        </section>
      </div>
    </div>
  {/if}

  <!-- SEARCH OVERLAY (Opened via Header Search Circle) -->
  {#if showSearchModal}
    <div class="overlay-full" style="padding: 24px 28px;" role="dialog" aria-label="Cerca su Spitify">
      <div style="width: min(1040px, 100%); margin: 0 auto; display: flex; flex-direction: column; gap: 18px;">
        <div class="row-between">
          <h2 style="margin: 0; font-size: 26px;">Cerca</h2>
          <button class="btn-glass-circle" onclick={() => (showSearchModal = false)} aria-label="Chiudi ricerca">✕</button>
        </div>

        <form onsubmit={runSearch} style="display: flex; gap: 10px; align-items: center; padding: 6px 8px 6px 18px; border-radius: 999px; background: var(--surface-high); border: 1px solid rgba(255,240,238,0.14);">
          <input
            bind:this={searchInputEl}
            bind:value={query}
            placeholder="Cerca brani, artisti, album o podcast…"
            style="flex: 1; background: transparent; border: 0; outline: none; font-size: 15px;"
          />
          <button type="submit" class="btn-primary" style="height: 38px;" disabled={searching}>
            {searching ? "Ricerca…" : "Cerca"}
          </button>
        </form>

        <div style="display: flex; gap: 8px; flex-wrap: wrap;">
          <button class="btn-glass" class:active-pill={searchKind === "songs"} onclick={() => (searchKind = "songs")}>Brani</button>
          <button class="btn-glass" class:active-pill={searchKind === "podcasts"} onclick={() => (searchKind = "podcasts")}>Podcast</button>
          {#each ["Daft Punk", "Måneskin", "Lazza", "Hans Zimmer", "Coldplay"] as quickQ}
            <button class="btn-glass" onclick={() => { query = quickQ; void runSearch(); }}>{quickQ}</button>
          {/each}
        </div>

        {#if searchResults.length > 0}
          <div class="track-shelf-grid">
            {#each searchResults as track, i (track.videoId)}
              <div
                class="track-row-item"
                onclick={() => { showSearchModal = false; void playFromQueue(searchResults, i); }}
                onkeydown={(e) => { if (e.key === "Enter") { showSearchModal = false; void playFromQueue(searchResults, i); } }}
                role="button"
                tabindex="0"
              >
                <div class="track-row-art">
                  {#if track.artworkUrl}<img src={track.artworkUrl} alt={track.title} />{:else}♫{/if}
                </div>
                <div style="min-width: 0; flex: 1;">
                  <div class="track-title">{track.title}</div>
                  <div class="track-sub">{track.artist}</div>
                </div>
                <button class="btn-glass-circle" style="width: 34px; height: 34px; background: transparent; border-color: transparent;" onclick={(e) => toggleLike(track, e)} aria-label="Mi piace">
                  {isLiked(track.videoId) ? "♥" : "♡"}
                </button>
                <button class="btn-glass-circle" style="width: 34px; height: 34px; background: transparent; border-color: transparent;" onclick={(e) => void downloadTrackOffline(track, e)} aria-label="Scarica offline">
                  {downloadingIds[track.videoId] ? "…" : isDownloaded(track.videoId) ? "✓" : "↓"}
                </button>
              </div>
            {/each}
          </div>
        {:else if !searching}
          <p class="track-sub">Digita un brano o un artista e premi Invio per cercare e ascoltare subito.</p>
        {/if}
      </div>
    </div>
  {/if}

  <!-- DOWNLOAD CONTROL OVERLAY (Queue + App & Local Device Audio Downloads) -->
  {#if showDownloadsModal}
    {@const activeQueueKeys = Object.keys(downloadingIds)}
    <div class="overlay-full" style="padding: 24px 28px;" role="dialog" aria-label="Controllo Download">
      <div style="width: min(920px, 100%); margin: 0 auto; display: flex; flex-direction: column; gap: 16px;">
        <div class="row-between">
          <div>
            <p class="eyebrow">CONTROLLO DOWNLOAD • DISPOSITIVO &amp; APP</p>
            <h2 style="margin: 0; font-size: 26px;">Controllo Download</h2>
            <p class="track-sub" style="margin: 4px 0 0;">{allDownloadTracks.length} brani • {formatBytesDesktop(allDownloadBytes)}</p>
          </div>
          <div style="display: flex; align-items: center; gap: 8px;">
            <button class="btn-glass" style="height: 38px;" onclick={() => void refreshDeviceDownloads()}>
              {scanningDeviceDownloads ? "Scansione…" : "↻ Aggiorna"}
            </button>
            <button class="btn-glass-circle" onclick={closeDownloadsModal} aria-label="Chiudi Download">✕</button>
          </div>
        </div>

        <div class="dl-tab-switcher">
          <button
            type="button"
            class="dl-tab-pill"
            class:active={downloadsTab === "queue"}
            onclick={() => (downloadsTab = "queue")}
          >
            <span>In corso / Coda</span>
            {#if activeQueueKeys.length > 0}<span class="dl-tab-count">{activeQueueKeys.length}</span>{/if}
          </button>
          <button
            type="button"
            class="dl-tab-pill"
            class:active={downloadsTab === "downloaded"}
            onclick={() => (downloadsTab = "downloaded")}
          >
            <span>Scaricati</span>
            <span class="dl-tab-count">{allDownloadTracks.length}</span>
          </button>
        </div>

        {#if downloadsTab === "queue"}
          {#if activeQueueKeys.length > 0}
            <div class="home-section-card" style="padding: 20px;">
              <p style="margin: 0;">Download attivi in corso: <strong>{activeQueueKeys.length}</strong></p>
            </div>
          {:else}
            <div class="home-section-card" style="text-align: center; padding: 32px;">
              <h3 style="margin: 0 0 6px;">Nessun download in coda</h3>
              <p class="track-sub" style="margin: 0;">I download avviati in Home, in Cerca o nel lettore appariranno qui in tempo reale.</p>
            </div>
          {/if}
        {:else if allDownloadTracks.length > 0}
          <div class="track-shelf-grid">
            {#each allDownloadTracks as tr, idx (tr.videoId)}
              <div
                class="track-row-item"
                onclick={() => { showDownloadsModal = false; void playFromQueue(allDownloadTracks, idx); }}
                onkeydown={(e) => { if (e.key === "Enter") { showDownloadsModal = false; void playFromQueue(allDownloadTracks, idx); } }}
                role="button"
                tabindex="0"
              >
                <div class="track-row-art">
                  {#if tr.artworkUrl}<img src={tr.artworkUrl} alt={tr.title} />{:else}♫{/if}
                </div>
                <div style="min-width: 0; flex: 1;">
                  <div class="track-title">{tr.title}</div>
                  <div class="track-sub">
                    {tr.artist} • {tr.formatBadge ?? "AUDIO"} • {tr.fileSizeBytes ? formatBytesDesktop(tr.fileSizeBytes) : "Offline"}{tr.isDeviceFile ? " • Dispositivo" : ""}
                  </div>
                </div>
                {#if !tr.isDeviceFile}
                  <button
                    class="btn-glass"
                    style="height: 30px; padding: 0 10px; font-size: 12px;"
                    onclick={(e) => { e.stopPropagation(); void removeOfflineTrack(tr.videoId); }}
                  >
                    Rimuovi
                  </button>
                {/if}
              </div>
            {/each}
          </div>
        {:else}
          <div class="home-section-card" style="text-align: center; padding: 32px;">
            <h3 style="margin: 0 0 6px;">Nessun brano scaricato trovato</h3>
            <p class="track-sub" style="margin: 0;">Scarica brani da Spitify o aggiungi file audio nelle cartelle Musica / Download del PC.</p>
          </div>
        {/if}
      </div>
    </div>
  {/if}

  <!-- PROFILE BOTTOM SHEET (1:1 Android — compact, zero Wrapped gradient card) -->
  {#if showProfileSheet}
    <div class="sheet-backdrop" onclick={() => (showProfileSheet = false)} role="none">
      <div class="profile-bottom-sheet" onclick={(e) => e.stopPropagation()} onkeydown={(e) => { if (e.key === "Escape") showProfileSheet = false; }} role="dialog" tabindex="-1" aria-label="Profilo Spitify">
        <div class="row-between" style="margin-bottom: 16px;">
          <div style="display: flex; align-items: center; gap: 12px;">
            <div class="header-circle-btn profile-ring" style="width: 46px; height: 46px;">S</div>
            <div>
              <div style="font-weight: 800; font-size: 16px;">Spitify Desktop</div>
              <div class="track-sub">{Math.round(totalMinutes)} min ascoltati • {likedTracks.length} Mi piace</div>
            </div>
          </div>
          <button class="btn-glass-circle" style="width: 36px; height: 36px;" onclick={() => (showProfileSheet = false)}>✕</button>
        </div>

        <div style="display: flex; flex-direction: column; gap: 8px;">
          <button class="btn-glass" style="height: 48px; justify-content: flex-start;" onclick={() => openSettingsAt("Root", "profile")}>
            ⚙ Impostazioni
          </button>
          <button class="btn-glass" style="height: 48px; justify-content: flex-start;" onclick={() => openSettingsAt("Collegamento Dispositivi", "profile")}>
            📱 Collegamento Dispositivi (Controllo Remoto)
          </button>
          <button class="btn-glass" style="height: 48px; justify-content: flex-start;" onclick={() => openJamView("profile", false)}>
            👥 Spitify Jam
          </button>
          <button class="btn-glass" style="height: 48px; justify-content: flex-start;" onclick={() => { showProfileSheet = false; tab = "Statistiche"; }}>
            ◔ Statistiche di ascolto
          </button>
        </div>
      </div>
    </div>
  {/if}

  <!-- SPITIFY WRAPPED 3D OVERLAY -->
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
        const match = [...homePicks, ...discoverPicks, ...likedTracks, ...offlineTracks, ...localTracks].find((tr) => tr.videoId === stat.videoId);
        if (match) {
          void playFromQueue([match], 0);
        } else if (stat.videoId && !stat.videoId.startsWith("local-")) {
          void playFromQueue([{ videoId: stat.videoId, title: stat.title, artist: stat.artist, album: stat.album ?? "", artworkUrl: stat.artworkUrl ?? null }], 0);
        }
      }}
      onPlayTopPlaylist={(stats) => {
        const tracks = stats
          .map((st) => ({ videoId: st.videoId, title: st.title, artist: st.artist, album: st.album ?? "", artworkUrl: st.artworkUrl ?? null }))
          .filter((tr) => Boolean(tr.videoId));
        if (tracks.length > 0) void playFromQueue(tracks, 0);
      }}
    />
  {/if}

  <!-- 2-CARD LIQUID GLASS SHEET (Audio Card + Dispositivi Connessi Card -> Collegamento Dispositivi) -->
  {#if showAudioDevicesSheet}
    <div class="sheet-backdrop" style="align-items: center;" onclick={() => (showAudioDevicesSheet = false)} role="none">
      <div
        class="dual-glass-modal"
        onclick={(e) => e.stopPropagation()}
        onkeydown={(e) => { if (e.key === "Escape") showAudioDevicesSheet = false; }}
        role="dialog"
        tabindex="-1"
        aria-label="Audio e Dispositivi Connessi"
      >
        <!-- CARD 1: Audio (Liquid Glass) -->
        <section class="dual-glass-card" style="display: flex; flex-direction: column; gap: 14px;">
          <div class="row-between">
            <div style="display: flex; align-items: center; gap: 12px;">
              <div class="settings-icon-badge">♫</div>
              <div>
                <h3 style="margin: 0; font-size: 18px;">Audio</h3>
                <div class="track-sub">Qualità {streamQuality} • Web Audio 44.1 kHz • EQ 15 bande</div>
              </div>
            </div>
            <button class="btn-glass-circle" style="width: 34px; height: 34px;" onclick={() => (showAudioDevicesSheet = false)} aria-label="Chiudi">✕</button>
          </div>

          <div style="padding: 12px 14px; border-radius: 16px; background: rgba(54, 42, 43, 0.55); display: flex; flex-direction: column; gap: 8px;">
            <div class="row-between" style="font-size: 13px;">
              <strong>Volume</strong>
              <span style="color: var(--primary); font-weight: 800;">{Math.round(volume * 100)}%</span>
            </div>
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
                if (remoteConnection) void sendToAndroid("volume", Math.round(volume * 100));
              }}
            />
          </div>

          <div class="row-between" style="padding: 10px 14px; border-radius: 16px; background: rgba(54, 42, 43, 0.55);">
            <div>
              <div style="font-size: 13.5px; font-weight: 700;">Velocità riproduzione</div>
              <div class="track-sub">{playbackSpeed.toFixed(2)}x • Crossfade {crossfadeSec}s • {headphoneProfile}</div>
            </div>
            <div style="display: flex; gap: 6px;">
              {#each [0.75, 1, 1.25, 1.5] as spd}
                <button
                  class="btn-glass"
                  class:active-pill={playbackSpeed === spd}
                  style="height: 30px; padding: 0 9px; font-size: 12px;"
                  onclick={() => {
                    playbackSpeed = spd;
                    if (audio) audio.playbackRate = spd;
                  }}
                >
                  {spd}x
                </button>
              {/each}
            </div>
          </div>

          <div class="row-between" style="padding: 10px 14px; border-radius: 16px; background: rgba(54, 42, 43, 0.55);">
            <span style="font-size: 13.5px; font-weight: 700;">Equalizzatore 15 Bande ({eqPreset})</span>
            <div style="display: flex; align-items: center; gap: 10px;">
              <button
                type="button"
                role="switch"
                aria-checked={eqEnabled}
                aria-label="Attiva Equalizzatore"
                class="spitify-switch"
                onclick={() => toggleEqEnabled(!eqEnabled)}
              >
                <span class="spitify-switch-thumb"></span>
              </button>
              <button
                class="btn-glass"
                style="height: 32px; padding: 0 12px; font-size: 12px;"
                onclick={() => { showAudioDevicesSheet = false; playerRightTab = "eq"; }}
              >
                Apri EQ
              </button>
            </div>
          </div>
        </section>

        <!-- CARD 2: Dispositivi Connessi (Liquid Glass -> opens Collegamento Dispositivi directly) -->
        <button
          type="button"
          class="dual-glass-card clickable-card"
          onclick={() => openSettingsAt("Collegamento Dispositivi")}
          aria-label="Dispositivi Connessi, clicca per aprire Collegamento Dispositivi"
        >
          <div class="row-between" style="margin-bottom: 14px;">
            <div style="display: flex; align-items: center; gap: 12px;">
              <div class="settings-icon-badge">📱</div>
              <div>
                <h3 style="margin: 0; font-size: 18px;">Dispositivi Connessi</h3>
                <div class="track-sub">Clicca per aprire Collegamento Dispositivi (Controllo Remoto)</div>
              </div>
            </div>
            <span style="font-size: 20px; color: var(--primary); font-weight: 800;">›</span>
          </div>

          <div style="display: flex; flex-direction: column; gap: 8px;">
            <div class="device-row-pill" class:active-device={!remoteConnection}>
              <span style="font-size: 18px;">💻</span>
              <div style="flex: 1; min-width: 0;">
                <div class="track-title">Computer Windows (Questo dispositivo)</div>
                <div class="track-sub">{desktopInfo?.lanIp ? `${desktopInfo.lanIp}:${desktopInfo.port}` : "Riproduzione locale"} • {desktopInfo?.connectedClients ? `${desktopInfo.connectedClients} telefono collegato` : "Pronto su Wi-Fi"}</div>
              </div>
              {#if !remoteConnection}<span class="live-green-dot"></span>{/if}
            </div>

            {#if remoteConnection}
              <div class="device-row-pill active-device">
                <span style="font-size: 18px;">📱</span>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">{remoteConnection.name || "Telefono Android"}</div>
                  <div class="track-sub">{remoteStatus?.title ? `${remoteStatus.title} • ${remoteStatus.artist}` : remoteConnection.address}</div>
                </div>
                <span class="live-green-dot"></span>
              </div>
            {/if}

            {#each remoteDevices as dev}
              <div class="device-row-pill">
                <span style="font-size: 18px;">📱</span>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">{dev.name}</div>
                  <div class="track-sub">{dev.address} • Rilevato su Wi-Fi • Clicca per gestire</div>
                </div>
              </div>
            {/each}

            {#if !remoteConnection && remoteDevices.length === 0}
              <div class="track-sub" style="padding: 4px 2px;">
                {remoteBusy ? "Ricerca Telefono Android sulla rete Wi-Fi…" : "Clicca qui per collegare il tuo Telefono Android tramite QR Code o Wi-Fi"}
              </div>
            {/if}
          </div>
        </button>
      </div>
    </div>
  {/if}

  <!-- IMPOSTAZIONI 1:1 ANDROID (ZERO Discord Rich Presence e ZERO Moduli provider visibili — attivi sotto il cofano) -->
  {#if showSettings}
    <div
      class="overlay-full"
      style="padding: 26px clamp(24px, 3vw, 48px);"
      role="dialog"
      tabindex="-1"
      aria-label="Impostazioni Spitify"
      onkeydown={(e) => { if (e.key === "Escape") goBackInSettings(); }}
    >
      <div style="width: min(940px, 100%); margin: 0 auto; display: flex; flex-direction: column; gap: 18px; padding-bottom: 40px;">
        <div class="row-between">
          <div style="display: flex; align-items: center; gap: 12px;">
            <button
              class="btn-glass-circle"
              onclick={goBackInSettings}
              aria-label={settingsTab === "Vivify Jam" && jamInRoomView ? "Torna alla lista Vivify Jam" : settingsTab !== "Root" ? "Torna a Impostazioni" : "Indietro"}
            >
              ←
            </button>
            <div>
              <p class="eyebrow">
                {settingsTab === "Vivify Jam"
                  ? (jamInRoomView ? "STANZA JAM ATTIVA" : "MULTI-JAM • ASCOLTA INSIEME")
                  : "PREFERENZE E SISTEMA"}
              </p>
              <h2 style="margin: 0; font-size: 28px;">
                {#if settingsTab === "Vivify Jam" && jamInRoomView && activeJamRoom}
                  {activeJamRoom.title}
                {:else}
                  {settingsTab === "Root" ? "Impostazioni" : settingsTab}
                {/if}
              </h2>
            </div>
          </div>
          <button
            class="btn-glass-circle"
            onclick={() => { showSettings = false; settingsTab = "Root"; jamInRoomView = false; settingsOrigin = "none"; }}
            aria-label="Chiudi Impostazioni"
          >
            ✕
          </button>
        </div>

        {#if settingsTab === "Root"}
          <!-- 1. Collaborazione e Social -->
          <div class="settings-group-block">
            <p class="eyebrow" style="padding-left: 6px;">Collaborazione e Social</p>
            <div class="settings-group-list">
              <button class="settings-row-btn" onclick={() => openJamView("settings", false)}>
                <div class="settings-icon-badge">👥</div>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">Vivify Jam</div>
                  <div class="track-sub">
                    {#if activeJamRoom}
                      In corso: {activeJamRoom.title} (#{activeJamRoom.code})
                    {:else if orderedJamRooms.length > 0}
                      {orderedJamRooms.length} {orderedJamRooms.length === 1 ? "stanza da riprendere" : "stanze da riprendere"}
                    {:else}
                      Ascolto insieme in tempo reale • Multi-Jam
                    {/if}
                  </div>
                </div>
                <span style="color: var(--muted); font-size: 18px;">›</span>
              </button>
            </div>
          </div>

          <!-- 2. Servizi e Collegamenti (SOLO Account Vivify, Connectors e Collegamento Dispositivi) -->
          <div class="settings-group-block">
            <p class="eyebrow" style="padding-left: 6px;">Servizi e Collegamenti</p>
            <div class="settings-group-list">
              <button class="settings-row-btn" onclick={() => (settingsTab = "Account Vivify")}>
                <div class="settings-icon-badge">👤</div>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">Account Vivify</div>
                  <div class="track-sub">{spitifyLoggedIn && spitifyUsername ? spitifyUsername : "Gestisci profilo e sincronizzazione servizi"}</div>
                </div>
                <span style="color: var(--muted); font-size: 18px;">›</span>
              </button>
              <button class="settings-row-btn" onclick={() => (settingsTab = "Connectors")}>
                <div class="settings-icon-badge">🔗</div>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">Connectors</div>
                  <div class="track-sub">YouTube Music, Spotify &amp; Scrobblers • Sincronizzazione tra dispositivi</div>
                </div>
                <span style="color: var(--muted); font-size: 18px;">›</span>
              </button>
              <button class="settings-row-btn" onclick={() => { settingsTab = "Collegamento Dispositivi"; void refreshDesktopInfo(true); void scanAndroidDevices(); }}>
                <div class="settings-icon-badge" style="background: rgba(74, 108, 92, 0.55);">📱</div>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">Collegamento Dispositivi</div>
                  <div class="track-sub">Controllo Remoto Telefono ↔ PC via Wi-Fi / LAN e QR Code</div>
                </div>
                <span style="color: var(--muted); font-size: 18px;">›</span>
              </button>
            </div>
          </div>

          <!-- 3. Riproduzione e Interfaccia -->
          <div class="settings-group-block">
            <p class="eyebrow" style="padding-left: 6px;">Riproduzione e Interfaccia</p>
            <div class="settings-group-list">
              <button class="settings-row-btn" onclick={() => (settingsTab = "Aspetto")}>
                <div class="settings-icon-badge" style="background: rgba(96, 62, 82, 0.65);">🎨</div>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">Aspetto e grafica</div>
                  <div class="track-sub">Liquid Glass, bagliore copertina, intensità vetro traslucido</div>
                </div>
                <span style="color: var(--muted); font-size: 18px;">›</span>
              </button>
              <button class="settings-row-btn" onclick={() => (settingsTab = "Audio")}>
                <div class="settings-icon-badge">🎚</div>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">Audio e riproduzione</div>
                  <div class="track-sub">EQ 15 bande, Qualità ({streamQuality}), Crossfade {crossfadeSec}s, Normalizzazione, Cuffie</div>
                </div>
                <span style="color: var(--muted); font-size: 18px;">›</span>
              </button>
              <button class="settings-row-btn" onclick={() => (settingsTab = "Libreria")}>
                <div class="settings-icon-badge" style="background: rgba(76, 54, 48, 0.72);">🎵</div>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">Libreria e contenuti</div>
                  <div class="track-sub">{offlineTracks.length} brani offline • {likedTracks.length} Mi piace • {localTracks.length} file PC</div>
                </div>
                <span style="color: var(--muted); font-size: 18px;">›</span>
              </button>
            </div>
          </div>

          <!-- 4. Sistema e Informazioni -->
          <div class="settings-group-block">
            <p class="eyebrow" style="padding-left: 6px;">Sistema e Informazioni</p>
            <div class="settings-group-list">
              <button class="settings-row-btn" onclick={() => (settingsTab = "Dati e Privacy")}>
                <div class="settings-icon-badge" style="background: rgba(88, 62, 54, 0.72);">🛡</div>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">Dati, spazio e Privacy</div>
                  <div class="track-sub">Zero email private (GDPR), backup e cancellazione dati locali</div>
                </div>
                <span style="color: var(--muted); font-size: 18px;">›</span>
              </button>
              <button class="settings-row-btn" onclick={() => (settingsTab = "Informazioni")}>
                <div class="settings-icon-badge">ℹ</div>
                <div style="flex: 1; min-width: 0;">
                  <div class="track-title">Informazioni e sistema</div>
                  <div class="track-sub">Vivify Desktop v6.2.0 • Gabribu • Sito Web</div>
                </div>
                <span style="color: var(--muted); font-size: 18px;">›</span>
              </button>
            </div>
          </div>

        {:else if settingsTab === "Account Vivify"}
          <div style="display: flex; flex-direction: column; gap: 16px;">
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 16px; border-radius: 20px;">
              {#if spitifyLoggedIn && spitifyUsername}
                <div style="display: flex; align-items: center; gap: 16px;">
                  <div class="settings-icon-badge" style="background: var(--primary); color: var(--on-primary); font-weight: 800; width: 48px; height: 48px; border-radius: 50%;">👤</div>
                  <div style="flex: 1; min-width: 0;">
                    <div class="track-title" style="font-size: 18px; font-weight: 700;">{spitifyUsername}</div>
                    <div class="track-sub" style="margin-top: 4px;">
                      Auto-sync attivo: YouTube Music{spotifySyncEnabled ? ", Spotify" : ""}{syncStatsAndFriends ? ", ListenBrainz" : ""}
                    </div>
                  </div>
                </div>
                <div style="display: flex; gap: 8px; margin-top: 4px;">
                  <button
                    class="btn-glass"
                    style="height: 38px; padding: 0 16px; font-size: 13.5px; border-radius: 9999px;"
                    onclick={() => { void loadInitialHomeFeed(); showToast("Sincronizzazione account avviata"); }}
                  >
                    ↻ Sincronizza ora
                  </button>
                  <button
                    class="btn-glass"
                    style="height: 38px; padding: 0 16px; font-size: 13.5px; border-radius: 9999px; color: var(--error);"
                    onclick={() => { spitifyLoggedIn = false; spitifyUsername = ""; saveDesktopPrefs(); showToast("Disconnesso dall'account Vivify"); }}
                  >
                    Esci
                  </button>
                </div>
              {:else}
                <div style="display: flex; flex-direction: column; gap: 14px;">
                  <div>
                    <h3 style="margin: 0 0 6px 0; font-size: 20px;">Account Vivify</h3>
                    <p class="track-sub" style="margin: 0; line-height: 1.5;">Crea o collega il tuo profilo per sincronizzare playlist, preferiti e statistiche con il Telefono Android.</p>
                  </div>
                  <div style="display: flex; gap: 10px; margin-top: 6px; flex-wrap: wrap;">
                    <button
                      class="btn-primary"
                      style="height: 40px; padding: 0 20px; font-size: 14px; border-radius: 9999px;"
                      onclick={() => {
                        const name = prompt("Inserisci il tuo @username Vivify o email:", "gabribu");
                        if (name) {
                          spitifyUsername = name.trim();
                          spitifyLoggedIn = true;
                          ytSyncEnabled = true;
                          spotifySyncEnabled = true;
                          syncStatsAndFriends = true;
                          saveDesktopPrefs();
                          showToast(`Accedi con Vivify: ${spitifyUsername} (Servizi collegati ripristinati)`);
                        }
                      }}
                    >
                      Accedi con Vivify
                    </button>
                    <button
                      class="btn-glass"
                      style="height: 40px; padding: 0 20px; font-size: 14px; border-radius: 9999px;"
                      onclick={() => {
                        const name = prompt("Crea il tuo nuovo @username Vivify:", "nuovo_utente");
                        if (name) {
                          spitifyUsername = name.trim();
                          spitifyLoggedIn = true;
                          ytSyncEnabled = true;
                          spotifySyncEnabled = true;
                          syncStatsAndFriends = true;
                          saveDesktopPrefs();
                          showToast(`Account Vivify "${spitifyUsername}" creato e sincronizzato!`);
                        }
                      }}
                    >
                      Crea account
                    </button>
                  </div>
                </div>
              {/if}
            </div>
          </div>

        {:else if settingsTab === "Spitify Jam"}
          {#if jamInRoomView && activeJamRoom}
            <!-- LIVE JAM ROOM DETAIL (Back ← returns to Spitify Jam rooms list) -->
            <div style="display: flex; flex-direction: column; gap: 16px;">
              <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 16px;">
                <div class="row-between" style="flex-wrap: wrap;">
                  <div>
                    <div style="display: flex; align-items: center; gap: 8px; margin-bottom: 6px;">
                      <span class="jam-status-pill live">
                        <span class="jam-live-bars" aria-hidden="true"><span></span><span></span><span></span></span>
                        In corso
                      </span>
                      <span style="font-family: monospace; font-size: 13px; color: var(--primary); font-weight: 800;">#{activeJamRoom.code}</span>
                    </div>
                    <h3 style="margin: 0; font-size: 22px;">{activeJamRoom.title}</h3>
                    <div class="track-sub" style="margin-top: 4px;">
                      {activeJamRoom.lastTrackTitle
                        ? `♪ ${activeJamRoom.lastTrackTitle}${activeJamRoom.lastTrackArtist ? ` — ${activeJamRoom.lastTrackArtist}` : ""}`
                        : "Avvia un brano per ascoltarlo in sincrono con la stanza"}
                    </div>
                  </div>
                  <div style="display: flex; gap: 8px; flex-wrap: wrap;">
                    <button class="btn-glass" style="height: 38px;" onclick={() => (jamInRoomView = false)}>
                      Stanze ({orderedJamRooms.length})
                    </button>
                    <button
                      class="btn-primary"
                      style="height: 38px;"
                      onclick={async () => {
                        const link = `spitify://jam?code=${activeJamRoom.code}`;
                        try { await navigator.clipboard.writeText(link); showToast("Link stanza Jam copiato!"); } catch { showToast(link); }
                      }}
                    >
                      Copia Link
                    </button>
                    <button class="btn-glass" style="height: 38px;" onclick={pauseActiveJam}>
                      Metti in pausa
                    </button>
                  </div>
                </div>

                <!-- Modalità Controllo Stanza -->
                <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 14px; align-items: center;">
                  <div style="display: flex; flex-direction: column; gap: 10px;">
                    <p class="eyebrow" style="margin: 0;">MODALITÀ STANZA</p>
                    <div style="display: flex; gap: 8px;">
                      <button
                        class="btn-glass"
                        class:active-pill={activeJamRoom.mode === "collaborative"}
                        onclick={() => setActiveJamMode("collaborative")}
                      >
                        Collaborativa
                      </button>
                      <button
                        class="btn-glass"
                        class:active-pill={activeJamRoom.mode === "host_only"}
                        onclick={() => setActiveJamMode("host_only")}
                      >
                        Solo Host
                      </button>
                    </div>
                    <p class="track-sub" style="margin: 0;">
                      {activeJamRoom.mode === "collaborative"
                        ? "Tutti i partecipanti possono riprodurre, mettere in pausa e cambiare brano."
                        : "Solo tu (Host) controlli la riproduzione; gli ospiti ascoltano in sincrono."}
                    </p>
                  </div>

                  {#if activeJamQr}
                    <div style="justify-self: end; text-align: center;">
                      <div style="background: #fff; padding: 10px; border-radius: 16px; width: 132px; margin: 0 auto 6px;">
                        <svg viewBox={activeJamQr.viewBox} style="width: 100%; display: block;">
                          <path d={activeJamQr.path} fill="#141111" />
                        </svg>
                      </div>
                      <span class="track-sub" style="font-size: 11px;">Scansiona da Telefono</span>
                    </div>
                  {/if}
                </div>
              </div>

              <!-- Gestione Partecipanti & Inviti -->
              <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 14px;">
                <div class="row-between">
                  <div>
                    <p class="eyebrow" style="margin: 0;">PARTECIPANTI ({activeJamRoom.participants.length})</p>
                    <h3 style="margin: 2px 0 0;">Gestione stanza &amp; Inviti</h3>
                  </div>
                  <button
                    class="btn-glass"
                    style="border-color: rgba(255, 110, 110, 0.45); color: #ffb4b4;"
                    onclick={() => removeJamRoom(activeJamRoom.id)}
                  >
                    Chiudi Stanza
                  </button>
                </div>

                <div style="display: flex; flex-direction: column; gap: 8px;">
                  {#each activeJamRoom.participants as participant}
                    <div class="row-between" style="padding: 10px 14px; border-radius: 14px; background: var(--surface);">
                      <div style="display: flex; align-items: center; gap: 10px;">
                        <div style="width: 32px; height: 32px; border-radius: 50%; background: var(--primary-container); color: var(--on-primary-container); display: grid; place-items: center; font-weight: 800;">
                          {participant.slice(0, 1).toUpperCase()}
                        </div>
                        <span style="font-weight: 700;">{participant}</span>
                      </div>
                      {#if participant.includes("Host")}
                        <span class="jam-status-pill live">HOST</span>
                      {:else}
                        <button class="btn-glass" style="height: 30px; font-size: 12px;" onclick={() => removeParticipantFromActiveJam(participant)}>
                          Rimuovi
                        </button>
                      {/if}
                    </div>
                  {/each}
                </div>

                {#if friends.length > 0}
                  <div>
                    <p class="eyebrow" style="margin: 0 0 8px;">INVITA DAGLI AMICI</p>
                    <div style="display: flex; gap: 8px; flex-wrap: wrap;">
                      {#each friends as fr (fr.id)}
                        <button class="btn-glass" style="height: 34px; font-size: 12.5px;" onclick={() => inviteToActiveJam(fr.displayName)}>
                          + {fr.displayName}
                        </button>
                      {/each}
                    </div>
                  </div>
                {/if}

                <div style="display: flex; gap: 8px;">
                  <input
                    bind:value={jamInviteQuery}
                    placeholder={t("friends_search_hint")}
                    style="flex: 1; padding: 10px 14px; border-radius: 14px; border: 1px solid var(--border-subtle); background: var(--surface);"
                  />
                  <button class="btn-primary" style="height: 42px;" onclick={() => { if (jamInviteQuery.trim()) { inviteToActiveJam(jamInviteQuery); jamInviteQuery = ""; } }}>
                    {t("jam_invite")}
                  </button>
                </div>
              </div>
            </div>
          {:else}
            <!-- MULTI-JAM LOBBY: Active & Resumable Rooms + Create New + Join Code/Link -->
            <div style="display: flex; flex-direction: column; gap: 16px;">
              <!-- Lista Stanze Jam -->
              <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 14px;">
                <div class="row-between" style="flex-wrap: wrap;">
                  <div>
                    <p class="eyebrow" style="margin: 0;">LE TUE STANZE ({orderedJamRooms.length})</p>
                    <h3 style="margin: 2px 0 0;">Jam in corso e da riprendere</h3>
                  </div>
                  <button class="btn-primary" style="height: 38px;" onclick={() => createNewJamRoom(undefined, undefined, jamOrigin)}>
                    + Nuova Jam
                  </button>
                </div>

                {#if orderedJamRooms.length > 0}
                  <div class="jam-rooms-list">
                    {#each orderedJamRooms as room (room.id)}
                      {@const isLive = room.id === activeJamId}
                      <div class="jam-room-card" class:live={isLive}>
                        <div style="min-width: 0; flex: 1; display: flex; flex-direction: column; gap: 4px;">
                          <div style="display: flex; align-items: center; gap: 8px; flex-wrap: wrap;">
                            <span class="jam-status-pill" class:live={isLive}>
                              {#if isLive}
                                <span class="jam-live-bars" aria-hidden="true"><span></span><span></span><span></span></span>
                                In corso
                              {:else}
                                Da riprendere
                              {/if}
                            </span>
                            <span style="font-family: monospace; font-size: 11.5px; color: var(--muted);">#{room.code}</span>
                            <span style="font-size: 11px; color: var(--muted);">• {room.mode === "host_only" ? "Solo Host" : "Collaborativa"}</span>
                          </div>
                          <div class="track-title" style="font-size: 15px;">{room.title}</div>
                          <div class="track-sub">
                            {room.participants.join(", ")} • {room.lastTrackTitle ? `♪ ${room.lastTrackTitle}` : "Pronta per l'ascolto"}
                          </div>
                        </div>
                        <div style="display: flex; align-items: center; gap: 6px; flex-shrink: 0;">
                          {#if isLive}
                            <button class="btn-primary" style="height: 36px; padding: 0 14px; font-size: 13px;" onclick={() => (jamInRoomView = true)}>Apri</button>
                          {:else}
                            <button class="btn-primary" style="height: 36px; padding: 0 14px; font-size: 13px;" onclick={() => resumeJamRoom(room.id, jamOrigin)}>Riprendi</button>
                            <button class="btn-glass-circle" style="width: 34px; height: 34px;" onclick={() => removeJamRoom(room.id)} aria-label="Rimuovi stanza Jam">✕</button>
                          {/if}
                        </div>
                      </div>
                    {/each}
                  </div>
                {:else}
                  <div style="padding: 16px; border-radius: 16px; background: var(--surface); color: var(--muted); font-size: 13.5px;">
                    Crea più stanze Jam contemporaneamente con gruppi di amici diversi e riprendile quando vuoi senza chiudere quelle esistenti.
                  </div>
                {/if}
              </div>

              <!-- Crea Nuova Jam & Unisciti con Codice/Link -->
              <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 16px;">
                <div class="glass-panel" style="padding: 22px; display: flex; flex-direction: column; gap: 12px;">
                  <div>
                    <p class="eyebrow" style="margin: 0;">CREA UNA STANZA</p>
                    <h3 style="margin: 2px 0 0;">Nuova Spitify Jam</h3>
                  </div>
                  <input
                    bind:value={jamNewRoomName}
                    placeholder="Nome stanza (es. Serata Chill, Palestra)…"
                    style="padding: 10px 14px; border-radius: 14px; border: 1px solid var(--border-subtle); background: var(--surface);"
                    onkeydown={(e) => { if (e.key === "Enter") createNewJamRoom(undefined, undefined, jamOrigin); }}
                  />
                  <div style="display: flex; gap: 8px;">
                    <button
                      class="btn-glass"
                      style="flex: 1; justify-content: center;"
                      class:active-pill={jamCreateMode === "collaborative"}
                      onclick={() => (jamCreateMode = "collaborative")}
                    >
                      Collaborativa
                    </button>
                    <button
                      class="btn-glass"
                      style="flex: 1; justify-content: center;"
                      class:active-pill={jamCreateMode === "host_only"}
                      onclick={() => (jamCreateMode = "host_only")}
                    >
                      Solo Host
                    </button>
                  </div>
                  <button class="btn-primary" style="height: 44px;" onclick={() => createNewJamRoom(undefined, undefined, jamOrigin)}>
                    + Crea Nuova Jam
                  </button>
                </div>

                <div class="glass-panel" style="padding: 22px; display: flex; flex-direction: column; gap: 12px;">
                  <div>
                    <p class="eyebrow" style="margin: 0;">PARTECIPA CON CODICE O LINK</p>
                    <h3 style="margin: 2px 0 0;">Entra in una Jam</h3>
                  </div>
                  <div style="display: flex; gap: 8px;">
                    <input
                      bind:value={jamJoinCode}
                      placeholder="Es. SPIT-A7K2 o spitify://jam?code=…"
                      style="flex: 1; padding: 10px 14px; border-radius: 14px; border: 1px solid var(--border-subtle); background: var(--surface);"
                      onkeydown={(e) => { if (e.key === "Enter") joinJamByCodeOrLink(); }}
                    />
                    <button
                      class="btn-glass"
                      onclick={async () => {
                        try {
                          const txt = await navigator.clipboard.readText();
                          if (txt) jamJoinCode = txt.trim();
                        } catch {
                          showToast("Incolla il codice con Ctrl+V");
                        }
                      }}
                    >
                      Incolla
                    </button>
                  </div>
                  <button class="btn-primary" style="height: 44px;" disabled={!jamJoinCode.trim()} onclick={joinJamByCodeOrLink}>
                    Entra nella Stanza
                  </button>
                </div>
              </div>
            </div>
          {/if}

        {:else if settingsTab === "Connectors"}
          <div style="display: flex; flex-direction: column; gap: 16px;">
            <!-- YouTube Music -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 14px;">
              <div class="row-between" style="flex-wrap: wrap;">
                <div>
                  <p class="eyebrow" style="margin: 0;">CATALOGO &amp; LIBRERIA</p>
                  <h3 style="margin: 2px 0 4px;">YouTube Music</h3>
                  <p class="track-sub" style="margin: 0;">Sincronizza libreria, playlist, preferiti e cronologia tra Telefono Android e Windows.</p>
                </div>
                <button
                  class="btn-glass"
                  onclick={() => { void loadInitialHomeFeed(); showToast("Sincronizzazione YouTube Music avviata"); }}
                >
                  ↻ Sincronizza ora
                </button>
              </div>
              <div class="row-between" style="padding: 12px 14px; border-radius: 16px; background: var(--surface);">
                <div>
                  <div style="font-weight: 700;">Sincronizzazione libreria &amp; playlist</div>
                  <div class="track-sub">Allinea Mi piace e playlist su tutti i dispositivi</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={ytSyncEnabled}
                  aria-label="Sincronizzazione YouTube Music"
                  class="spitify-switch"
                  onclick={() => { ytSyncEnabled = !ytSyncEnabled; saveDesktopPrefs(); showToast(ytSyncEnabled ? "Sync YouTube Music attiva" : "Sync YouTube Music in pausa"); }}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>
              <div class="row-between" style="padding: 12px 14px; border-radius: 16px; background: var(--surface);">
                <div>
                  <div style="font-weight: 700;">Sincronizzazione cronologia ascolti</div>
                  <div class="track-sub">Migliora Radio infinita, Scopri e statistiche Wrapped</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={ytHistorySync}
                  aria-label="Sincronizzazione cronologia YouTube Music"
                  class="spitify-switch"
                  onclick={() => { ytHistorySync = !ytHistorySync; saveDesktopPrefs(); }}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>
            </div>

            <!-- Spotify -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 14px;">
              <div class="row-between">
                <div>
                  <p class="eyebrow" style="margin: 0;">IMPORTAZIONE PLAYLIST &amp; PREFERITI</p>
                  <h3 style="margin: 2px 0 4px;">Spotify</h3>
                  <p class="track-sub" style="margin: 0;">Importa playlist pubbliche Spotify e mantieni i preferiti allineati tra Telefono e PC.</p>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={spotifySyncEnabled}
                  aria-label="Sincronizzazione Spotify"
                  class="spitify-switch"
                  onclick={() => { spotifySyncEnabled = !spotifySyncEnabled; saveDesktopPrefs(); showToast(spotifySyncEnabled ? "Connector Spotify attivato" : "Connector Spotify disattivato"); }}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>
              <div style="display: flex; gap: 8px;">
                <input
                  style="flex: 1; padding: 10px 14px; border-radius: 14px; border: 1px solid var(--border-subtle); background: var(--surface);"
                  bind:value={spotifyProfileOrUrl}
                  placeholder="Link playlist pubblica Spotify o @username pubblico"
                />
                <button
                  class="btn-primary"
                  style="height: 42px;"
                  onclick={() => {
                    spotifySyncEnabled = true;
                    saveDesktopPrefs();
                    showToast(spotifyProfileOrUrl.trim() ? "Playlist/Profilo Spotify collegato!" : "Connector Spotify pronto");
                  }}
                >
                  Collega
                </button>
              </div>
            </div>

            <!-- Last.fm / Scrobblers -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 14px;">
              <div>
                <p class="eyebrow" style="margin: 0;">STATISTICHE &amp; AMICIZIE MULTI-DISPOSITIVO</p>
                <h3 style="margin: 2px 0 4px;">Last.fm / ListenBrainz &amp; Scrobblers</h3>
                <p class="track-sub" style="margin: 0;">Usa solo il tuo @username pubblico (zero email private) per sincronizzare scrobble, statistiche e amicizie.</p>
              </div>
              <div style="display: flex; gap: 8px;">
                <input
                  style="flex: 1; padding: 10px 14px; border-radius: 14px; border: 1px solid var(--border-subtle); background: var(--surface);"
                  bind:value={lastfmUsername}
                  placeholder="@username Last.fm / ListenBrainz"
                />
                <button
                  class="btn-primary"
                  style="height: 42px;"
                  onclick={() => {
                    if (lastfmUsername.includes("@") && lastfmUsername.includes(".") && !lastfmUsername.startsWith("@")) {
                      showToast("Inserisci solo il tuo @username pubblico, non un'email privata");
                      return;
                    }
                    saveDesktopPrefs();
                    showToast("Profilo Scrobbler salvato e collegato");
                  }}
                >
                  Salva
                </button>
              </div>
              <div class="row-between" style="padding: 12px 14px; border-radius: 16px; background: var(--surface);">
                <div>
                  <div style="font-weight: 700;">Scrobble automatico</div>
                  <div class="track-sub">Registra ogni ascolto completato oltre il 50%</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={autoScrobble}
                  aria-label="Scrobble automatico"
                  class="spitify-switch"
                  onclick={() => { autoScrobble = !autoScrobble; saveDesktopPrefs(); }}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>
              <div class="row-between" style="padding: 12px 14px; border-radius: 16px; background: var(--surface);">
                <div>
                  <div style="font-weight: 700;">Sincronizza statistiche e amicizie Telefono ↔ PC</div>
                  <div class="track-sub">Condividi classifica Wrapped e lista amici nella rete locale</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={syncStatsAndFriends}
                  aria-label="Sincronizza statistiche e amicizie"
                  class="spitify-switch"
                  onclick={() => { syncStatsAndFriends = !syncStatsAndFriends; saveDesktopPrefs(); }}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>
            </div>
          </div>

        {:else if settingsTab === "Audio"}
          <div style="display: flex; flex-direction: column; gap: 16px;">
            <!-- Qualità Streaming & Download -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 16px;">
              <h3 style="margin: 0;">Qualità Streaming &amp; Download</h3>
              <div>
                <p class="eyebrow">QUALITÀ STREAMING</p>
                <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-top: 8px;">
                  {#each ["Automatica", "Bassa", "Normale", "Alta", "Lossless"] as q}
                    <button
                      class="btn-glass"
                      class:active-pill={streamQuality === q}
                      onclick={() => { streamQuality = q as AudioQualityTier; saveDesktopPrefs(); }}
                    >
                      {q}
                    </button>
                  {/each}
                </div>
              </div>
              <div>
                <p class="eyebrow">QUALITÀ DOWNLOAD OFFLINE</p>
                <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-top: 8px;">
                  {#each ["Automatica", "Bassa", "Normale", "Alta", "Lossless"] as q}
                    <button
                      class="btn-glass"
                      class:active-pill={downloadQuality === q}
                      onclick={() => { downloadQuality = q as AudioQualityTier; saveDesktopPrefs(); }}
                    >
                      {q}
                    </button>
                  {/each}
                </div>
              </div>
            </div>

            <!-- Crossfade, Normalizzazione & Profilo Cuffie -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 16px;">
              <h3 style="margin: 0;">Crossfade, Normalizzazione &amp; Profilo Cuffie</h3>
              <div>
                <div class="row-between">
                  <span style="font-weight: 700;">Crossfade fluido tra i brani</span>
                  <strong style="color: var(--primary);">{crossfadeSec === 0 ? "Disattivato" : `${crossfadeSec} s`}</strong>
                </div>
                <input
                  class="slider-clean"
                  type="range"
                  min="0"
                  max="12"
                  step="1"
                  bind:value={crossfadeSec}
                  oninput={saveDesktopPrefs}
                />
              </div>

              <div class="row-between">
                <div>
                  <div style="font-weight: 700;">Normalizzazione volume (LUFS)</div>
                  <div class="track-sub">Livello sonoro uniforme tra brani e playlist</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={normalizeAudio}
                  aria-label="Normalizzazione volume"
                  class="spitify-switch"
                  onclick={() => { normalizeAudio = !normalizeAudio; saveDesktopPrefs(); }}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>

              <div class="row-between">
                <div>
                  <div style="font-weight: 700;">Riproduzione senza pause (Gapless)</div>
                  <div class="track-sub">Elimina il silenzio tra tracce consecutive di album live e DJ mix</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={gaplessPlayback}
                  aria-label="Riproduzione senza pause Gapless"
                  class="spitify-switch"
                  onclick={() => { gaplessPlayback = !gaplessPlayback; saveDesktopPrefs(); }}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>

              <div>
                <p class="eyebrow">PROFILO CUFFIE &amp; ALTOPARLANTI WINDOWS (AUTOEQ)</p>
                <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-top: 8px;">
                  {#each ["Flat (Studio)", "Altoparlanti PC Windows", "AirPods Pro", "Sony WH-1000XM5", "Sennheiser HD 600", "Bass Boost Cuffie"] as hp}
                    <button
                      class="btn-glass"
                      class:active-pill={headphoneProfile === hp}
                      onclick={() => applyHeadphoneProfile(hp)}
                    >
                      {hp}
                    </button>
                  {/each}
                </div>
              </div>
            </div>

            <!-- Equalizzatore 15 Bande -->
            <div class="glass-panel" style="padding: 24px;">
              <div class="row-between" style="margin-bottom: 14px;">
                <div>
                  <h3 style="margin: 0;">Equalizzatore Grafico 15 Bande</h3>
                  <p class="track-sub">Attivo su streaming YouTube Music, file offline e file locali</p>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={eqEnabled}
                  aria-label="Attiva Equalizzatore 15 Bande"
                  class="spitify-switch"
                  onclick={() => toggleEqEnabled(!eqEnabled)}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>
              <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 12px;">
                {#each Object.keys(EQ_PRESETS) as pName}
                  <button class="btn-glass" class:active-pill={eqPreset === pName} onclick={() => applyEqPreset(pName)}>{pName}</button>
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
          </div>

        {:else if settingsTab === "Aspetto"}
          <div style="display: flex; flex-direction: column; gap: 16px;">
            <!-- Modalità Tema & Colore Accento -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 18px;">
              <div>
                <p class="eyebrow" style="margin: 0 0 8px;">MODALITÀ TEMA</p>
                <div style="display: flex; gap: 8px; flex-wrap: wrap;">
                  {#each [
                    ["system", "Sistema"],
                    ["dark", "Scuro"],
                    ["light", "Chiaro"],
                    ["amoled", "AMOLED Nero Puro"],
                  ] as [modeId, modeLabel]}
                    <button
                      type="button"
                      class="btn-glass"
                      class:active-pill={themeMode === modeId}
                      onclick={() => { themeMode = modeId as typeof themeMode; saveDesktopPrefs(); }}
                    >
                      {modeLabel}
                    </button>
                  {/each}
                </div>
              </div>

              <div>
                <p class="eyebrow" style="margin: 0 0 8px;">COLORE ACCENTO</p>
                <div class="accent-swatch-grid">
                  {#each ACCENT_PRESETS as pal (pal.id)}
                    <button
                      type="button"
                      class="accent-swatch-btn"
                      class:selected={accentPreset === pal.id}
                      onclick={() => { accentPreset = pal.id; saveDesktopPrefs(); }}
                    >
                      <span class="accent-dot" style="background: {pal.primary};"></span>
                      <span>{pal.label}</span>
                    </button>
                  {/each}
                </div>
              </div>
            </div>

            <!-- Liquid Glass & Icona dell'app 2x2 -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 18px;">
              <h3 style="margin: 0;">Vetro liquido (Liquid Glass) &amp; Icona</h3>
              <div class="row-between">
                <div>
                  <div style="font-weight: 700;">Bagliore copertina nel lettore</div>
                  <div class="track-sub">Adatta lo sfondo del player ai colori della copertina attiva</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={ambientGlow}
                  aria-label="Bagliore copertina nel lettore"
                  class="spitify-switch"
                  onclick={() => { ambientGlow = !ambientGlow; saveDesktopPrefs(); }}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>
              <div>
                <div class="row-between">
                  <span style="font-weight: 700;">Intensità vetro traslucido (Liquid Glass)</span>
                  <strong style="color: var(--primary);">{liquidGlassIntensity}%</strong>
                </div>
                <input class="slider-clean" type="range" min="40" max="100" bind:value={liquidGlassIntensity} oninput={saveDesktopPrefs} />
              </div>
              <div>
                <p class="eyebrow" style="margin-bottom: 10px;">ICONA DELL'APP</p>
                <div class="app-icon-grid-2x2">
                  {#each APP_ICON_VARIANTS as iconOpt (iconOpt.id)}
                    <button
                      type="button"
                      class="app-icon-tile"
                      class:selected={appIconVariant === iconOpt.id}
                      onclick={() => { appIconVariant = iconOpt.id; saveDesktopPrefs(); showToast(`Icona selezionata: ${iconOpt.title}`); }}
                    >
                      <div class="app-icon-circle" style="background: {iconOpt.bg}; color: {iconOpt.fg};">S</div>
                      <span class="app-icon-title">{iconOpt.title}</span>
                    </button>
                  {/each}
                </div>
              </div>
            </div>
          </div>

        {:else if settingsTab === "Libreria"}
          <div style="display: flex; flex-direction: column; gap: 16px;">
            <!-- Cartelle Musicali Windows -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 14px;">
              <div class="row-between" style="flex-wrap: wrap;">
                <div>
                  <p class="eyebrow" style="margin: 0;">CARTELLE LOCALI WINDOWS</p>
                  <h3 style="margin: 2px 0 0;">Cartelle musicali indicizzate</h3>
                </div>
                <button class="btn-glass" onclick={() => void refreshDeviceDownloads()}>
                  {scanningDeviceDownloads ? "Scansione…" : "↻ Scansiona ora"}
                </button>
              </div>
              <div style="display: flex; gap: 8px; flex-wrap: wrap;">
                <span class="jam-status-pill live">📁 Musica (%USERPROFILE%\Music)</span>
                <span class="jam-status-pill live">📁 Download (%USERPROFILE%\Downloads)</span>
                <span class="jam-status-pill live">📁 Musica\Spitify</span>
              </div>
              {#if customMusicFolders.length > 0}
                <div style="display: flex; flex-direction: column; gap: 8px;">
                  {#each customMusicFolders as folder}
                    <div class="row-between" style="padding: 10px 14px; border-radius: 14px; background: var(--surface);">
                      <span style="font-size: 13px; word-break: break-all;">📁 {folder}</span>
                      <button class="btn-glass" style="height: 30px; font-size: 12px;" onclick={() => removeCustomMusicFolder(folder)}>Rimuovi</button>
                    </div>
                  {/each}
                </div>
              {/if}
              <div style="display: flex; gap: 8px;">
                <input
                  bind:value={newMusicFolderInput}
                  placeholder="Aggiungi cartella Windows (es. D:\Musica)"
                  style="flex: 1; padding: 10px 14px; border-radius: 14px; border: 1px solid var(--border-subtle); background: var(--surface);"
                  onkeydown={(e) => { if (e.key === "Enter") addCustomMusicFolder(); }}
                />
                <button class="btn-primary" style="height: 42px;" onclick={addCustomMusicFolder}>+ Aggiungi</button>
              </div>
            </div>

            <!-- Download Offline & Contenuti -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 14px;">
              <h3 style="margin: 0;">Download offline &amp; Contenuti</h3>
              <div class="row-between" style="padding: 12px 14px; border-radius: 16px; background: var(--surface);">
                <div>
                  <strong>Brani scaricati (App + Dispositivo)</strong>
                  <div class="track-sub">{allDownloadTracks.length} brani • {formatBytesDesktop(allDownloadBytes)}</div>
                </div>
                <button class="btn-glass" onclick={() => openDownloadsModal(true)}>Controllo Download</button>
              </div>
              <div class="row-between" style="padding: 12px 14px; border-radius: 16px; background: var(--surface);">
                <div>
                  <strong>File audio locali caricati</strong>
                  <div class="track-sub">{localTracks.length} file aggiunti manualmente (MP3, FLAC, WAV, OGG, M4A)</div>
                </div>
                <label class="btn-primary" style="height: 38px; padding: 0 16px;">
                  ＋ Aggiungi file
                  <input type="file" accept="audio/*" multiple hidden onchange={chooseLocalFiles} />
                </label>
              </div>
              <div class="row-between" style="padding: 12px 14px; border-radius: 16px; background: var(--surface);">
                <div>
                  <strong>Consenti contenuti espliciti</strong>
                  <div class="track-sub">Mostra e riproduci brani con etichetta Explicit (E)</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={allowExplicitContent}
                  aria-label="Consenti contenuti espliciti"
                  class="spitify-switch"
                  onclick={() => { allowExplicitContent = !allowExplicitContent; saveDesktopPrefs(); }}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>
              <div class="row-between" style="padding: 12px 14px; border-radius: 16px; background: var(--surface);">
                <div>
                  <strong>Scarica testi sincronizzati con i brani</strong>
                  <div class="track-sub">Salva i testi LRCLIB offline insieme ai download</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={downloadSyncedLyrics}
                  aria-label="Scarica testi sincronizzati"
                  class="spitify-switch"
                  onclick={() => { downloadSyncedLyrics = !downloadSyncedLyrics; saveDesktopPrefs(); }}
                >
                  <span class="spitify-switch-thumb"></span>
                </button>
              </div>
            </div>
          </div>

        {:else if settingsTab === "Collegamento Dispositivi"}
          <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(340px, 1fr)); gap: 16px;">
            <!-- Telefono -> PC -->
            <div class="glass-panel" style="padding: 22px;">
              <p class="eyebrow">CONTROLLA IL PC DAL TELEFONO</p>
              <h3 style="margin: 2px 0 12px;">QR Code &amp; Indirizzo LAN</h3>
              {#if qrSvg}
                <div style="background: #fff; padding: 14px; border-radius: 18px; width: 196px; margin: 0 auto 14px;">
                  <svg viewBox={qrSvg.viewBox} style="width: 100%; display: block;">
                    <path d={qrSvg.path} fill="#141111" />
                  </svg>
                </div>
              {/if}
              <div style="font-size: 13px; color: var(--muted); display: flex; flex-direction: column; gap: 6px;">
                <div>Stato server: <strong style="color: {desktopInfo?.serverReady ? '#86efac' : 'var(--primary)'};">{desktopInfo?.serverReady ? "Attivo e in ascolto" : (desktopInfo?.serverError ?? "Avvio…")}</strong></div>
                <div>IP LAN: <strong style="color: #fff;">{desktopInfo?.lanIp ?? "127.0.0.1"}:{desktopInfo?.port ?? 8767}</strong></div>
                <div>Token: <strong style="color: var(--primary);">{desktopInfo?.token ?? "---"}</strong></div>
                <div>Telefoni connessi: <strong>{desktopInfo?.connectedClients ?? 0}</strong></div>
                <div style="word-break: break-all;">{desktopInfo?.wsUrl ?? "Avvio server WebSocket…"}</div>
              </div>
              <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-top: 14px;">
                <button class="btn-primary" style="height: 36px;" onclick={() => void copyWsUrl()}>Copia URL</button>
                <button class="btn-glass" onclick={() => void regenerateToken()}>Rigenera Token</button>
                <button class="btn-glass" disabled={refreshing} onclick={() => { refreshing = true; void refreshDesktopInfo(true).finally(() => (refreshing = false)); }}>Aggiorna IP</button>
              </div>
              {#if remoteHint}<p style="color: var(--primary); font-size: 13px; margin: 10px 0 0;">{remoteHint}</p>{/if}
            </div>

            <!-- PC -> Telefono -->
            <div class="glass-panel" style="padding: 22px;">
              <p class="eyebrow">CONTROLLA IL TELEFONO DAL PC</p>
              <h3 style="margin: 2px 0 12px;">Dispositivi Android su Wi-Fi</h3>
              <div style="display: flex; gap: 8px; margin-bottom: 10px;">
                <input
                  style="flex: 1; padding: 9px 14px; border-radius: 14px; border: 1px solid var(--border-subtle); background: var(--surface);"
                  bind:value={remoteAddress}
                  placeholder="http://192.168.1.x:8765"
                />
                <button class="btn-primary" style="height: 38px;" disabled={remoteBusy || !remoteAddress.trim()} onclick={() => void pairAndroid(remoteAddress)}>
                  Collega
                </button>
              </div>
              <button class="btn-glass" style="margin-bottom: 12px;" disabled={remoteBusy} onclick={() => void scanAndroidDevices()}>
                {remoteBusy ? "Ricerca…" : "Scansiona Rete Wi-Fi / LAN"}
              </button>

              {#each remoteDevices as dev}
                <div class="row-between" style="padding: 8px 12px; border-radius: 12px; background: var(--surface); margin-bottom: 8px;">
                  <span style="font-size: 13px;">{dev.name} ({dev.address})</span>
                  <button class="btn-glass" style="height: 30px;" onclick={() => void pairAndroid(dev.address)}>Abbina</button>
                </div>
              {/each}

              {#if remoteConnection && remoteStatus}
                <div style="padding: 14px; border-radius: 16px; background: rgba(92, 42, 40, 0.45); border: 1px solid rgba(232, 184, 178, 0.32); margin-top: 8px; display: flex; flex-direction: column; gap: 10px;">
                  <div class="row-between">
                    <div style="min-width: 0;">
                      <strong>{remoteStatus.title || "In pausa"}</strong>
                      <div class="track-sub">{remoteStatus.artist || remoteConnection.name}</div>
                    </div>
                    <button class="btn-glass" style="height: 32px; font-size: 12px;" onclick={() => { remoteConnection = null; remoteStatus = null; showToast("Dispositivo remoto disconnesso"); }}>
                      Disconnetti
                    </button>
                  </div>
                  <div style="display: flex; gap: 8px; align-items: center;">
                    <button class="btn-glass" onclick={() => void sendToAndroid("previous")}>⏮</button>
                    <button class="btn-primary" style="height: 38px;" onclick={() => void sendToAndroid(remoteStatus?.playing ? "pause" : "play")}>
                      {remoteStatus.playing ? "Pausa" : "Play"}
                    </button>
                    <button class="btn-glass" onclick={() => void sendToAndroid("next")}>⏭</button>
                    <input
                      class="slider-clean"
                      style="flex: 1;"
                      type="range"
                      min="0"
                      max="1"
                      step="0.02"
                      value={remoteStatus.volume ?? 0.8}
                      oninput={(e) => void sendToAndroid("volume", { volume: Number((e.currentTarget as HTMLInputElement).value) })}
                    />
                  </div>
                </div>
              {/if}
            </div>
          </div>

        {:else if settingsTab === "Dati e Privacy"}
          <div style="display: flex; flex-direction: column; gap: 16px;">
            <!-- Spazio & Pulizia Cache -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 14px;">
              <div>
                <p class="eyebrow" style="margin: 0;">ARCHIVIAZIONE &amp; CACHE WINDOWS</p>
                <h3 style="margin: 2px 0 0;">Spazio occupato e pulizia cache</h3>
              </div>
              <div class="row-between" style="padding: 14px 16px; border-radius: 16px; background: var(--surface);">
                <div>
                  <strong>Spazio audio offline &amp; dispositivo</strong>
                  <div class="track-sub">{allDownloadTracks.length} brani • {formatBytesDesktop(allDownloadBytes)} • {offlineBlobUrls.size} buffer attivi</div>
                </div>
                <button class="btn-glass" onclick={clearStreamCacheOnly}>Svuota cache</button>
              </div>
              <div class="row-between" style="padding: 14px 16px; border-radius: 16px; background: var(--surface); flex-wrap: wrap; gap: 10px;">
                <div>
                  <strong>Backup e ripristino locale (JSON)</strong>
                  <div class="track-sub">Salva o ripristina preferenze, Mi piace, statistiche, amicizie e stanze Jam</div>
                </div>
                <div style="display: flex; gap: 8px; flex-wrap: wrap;">
                  <button class="btn-primary" style="height: 38px;" onclick={exportBackupJson}>Esporta Backup</button>
                  <label class="btn-glass" style="height: 38px; display: inline-flex; align-items: center; cursor: pointer;">
                    Ripristina JSON
                    <input type="file" accept="application/json,.json" hidden onchange={importBackupJson} />
                  </label>
                </div>
              </div>
            </div>

            <!-- Privacy GDPR & Cancellazione Dati -->
            <div class="glass-panel" style="padding: 24px; display: flex; flex-direction: column; gap: 16px;">
              <div
                class="row-between"
                style="cursor: pointer; padding: 12px; border-radius: 16px; background: rgba(255,255,255,0.04);"
                onclick={() => (showPrivacyModal = true)}
                role="button"
                tabindex="0"
                onkeydown={(e) => { if (e.key === "Enter") showPrivacyModal = true; }}
              >
                <div>
                  <p class="eyebrow" style="margin: 0;">PRIVACY E SICUREZZA (GDPR)</p>
                  <h3 style="margin: 2px 0 4px;">Zero email private • Controllo completo sui tuoi dati</h3>
                  <p style="color: var(--muted); margin: 0; font-size: 13px;">Tocca per leggere l'informativa sulla privacy e la protezione dei dati</p>
                </div>
                <span style="color: var(--muted); font-size: 20px;">›</span>
              </div>

              <div class="row-between" style="padding: 14px 16px; border-radius: 16px; background: var(--surface); flex-wrap: wrap; gap: 10px;">
                <div>
                  <strong>Dati memorizzati e sincronizzati</strong>
                  <div class="track-sub">{Math.round(totalMinutes)} min statistiche • {friends.length} amici • {likedTracks.length} Mi piace • {jamRooms.length} Jam • {offlineTracks.length} offline</div>
                </div>
                {#if !confirmClearAll}
                  <button
                    class="btn-glass"
                    style="border-color: rgba(255, 110, 110, 0.45); color: #ffb4b4;"
                    onclick={() => (confirmClearAll = true)}
                  >
                    Cancella dati locali
                  </button>
                {:else}
                  <div style="display: flex; gap: 8px;">
                    <button class="btn-glass" onclick={() => (confirmClearAll = false)}>Annulla</button>
                    <button
                      class="btn-primary"
                      style="background: #b91c1c; color: #fff;"
                      onclick={() => void clearAllLocalData()}
                    >
                      Conferma eliminazione
                    </button>
                  </div>
                {/if}
              </div>
            </div>
          </div>

        {:else}
          <div style="display: flex; flex-direction: column; gap: 16px;">
            <!-- Main Vivify Brand & About Card -->
            <div class="glass-panel" style="padding: 28px; display: flex; flex-direction: column; align-items: center; text-align: center;">
              <!-- Vivify 5-bar Equalizer Logo Icon Badge -->
              <div style="width: 72px; height: 72px; border-radius: 50%; background: var(--surface-variant, #1e1e1e); display: flex; align-items: center; justify-content: center; margin-bottom: 14px; box-shadow: 0 8px 24px rgba(0,0,0,0.35);">
                <svg viewBox="0 0 108 108" width="40" height="40" aria-hidden="true">
                  <line x1="24" y1="44" x2="24" y2="64" stroke="url(#aboutLogoGrad)" stroke-width="10" stroke-linecap="round" />
                  <line x1="39" y1="30" x2="39" y2="78" stroke="url(#aboutLogoGrad)" stroke-width="10" stroke-linecap="round" />
                  <line x1="54" y1="16" x2="54" y2="92" stroke="url(#aboutLogoGrad)" stroke-width="10" stroke-linecap="round" />
                  <line x1="69" y1="30" x2="69" y2="78" stroke="url(#aboutLogoGrad)" stroke-width="10" stroke-linecap="round" />
                  <line x1="84" y1="44" x2="84" y2="64" stroke="url(#aboutLogoGrad)" stroke-width="10" stroke-linecap="round" />
                  <defs>
                    <linearGradient id="aboutLogoGrad" x1="0%" y1="0%" x2="100%" y2="100%">
                      <stop offset="0%" stop-color="#E8B8B2" />
                      <stop offset="50%" stop-color="#E06D7A" />
                      <stop offset="100%" stop-color="#10B981" />
                    </linearGradient>
                  </defs>
                </svg>
              </div>
              <h2 style="margin: 0 0 8px; font-size: 26px; font-weight: 800;">Vivify</h2>
              <div style="background: rgba(255,255,255,0.12); padding: 5px 16px; border-radius: 9999px; font-size: 13px; font-weight: 600; margin-bottom: 12px; color: var(--primary);">
                Version 6.2.0
              </div>
              <p style="color: var(--muted); margin: 0 0 10px; max-width: 520px; line-height: 1.55; font-size: 13.5px;">
                {t("about_desc", {}, currentLocale)}
              </p>
              <p style="color: var(--muted); margin: 0 0 20px; font-size: 13px; font-weight: 600;">
                Sviluppato da Gabribu
              </p>

              <!-- 3 Social / Official Links Row -->
              <div style="display: flex; gap: 10px; width: 100%; max-width: 480px; justify-content: center; flex-wrap: wrap;">
                <button
                  class="btn-glass"
                  style="flex: 1; min-width: 120px; justify-content: center; height: 42px; border-radius: 9999px; gap: 6px; font-weight: 600;"
                  onclick={() => openExternalUrl("https://vivify-download.vercel.app/")}
                >
                  🌐 Sito Web
                </button>
                <button
                  class="btn-glass"
                  style="flex: 1; min-width: 120px; justify-content: center; height: 42px; border-radius: 9999px; gap: 6px; font-weight: 600;"
                  onclick={() => openExternalUrl("https://discord.gg/zm5jhjxZqR")}
                >
                  💬 Discord
                </button>
                <button
                  class="btn-glass"
                  style="flex: 1; min-width: 120px; justify-content: center; height: 42px; border-radius: 9999px; gap: 6px; font-weight: 600;"
                  onclick={() => openExternalUrl("https://t.me/SpitifyMusic")}
                >
                  ✈️ Telegram
                </button>
              </div>
            </div>

            <!-- Settings Actions Block -->
            <div class="glass-panel" style="padding: 20px 24px; display: flex; flex-direction: column; gap: 12px;">
              <p class="eyebrow" style="margin: 0;">IMPOSTAZIONI E DIAGNOSTICA</p>
              <div class="row-between" style="padding: 12px 16px; border-radius: 14px; background: var(--surface);">
                <div>
                  <strong>Lingua dell'app</strong>
                  <div class="track-sub">Seleziona la lingua dell'interfaccia Vivify</div>
                </div>
                <select
                  class="select-glass"
                  bind:value={currentLocale}
                  onchange={() => saveDesktopPrefs()}
                  style="padding: 6px 12px; border-radius: 10px; background: var(--surface); color: #fff; border: 1px solid var(--border-subtle);"
                >
                  <option value="it">Italiano</option>
                  <option value="en">English</option>
                  <option value="es">Español</option>
                  <option value="fr">Français</option>
                  <option value="de">Deutsch</option>
                  <option value="pt">Português</option>
                  <option value="ru">Русский</option>
                  <option value="tr">Türkçe</option>
                  <option value="ar">العربية</option>
                  <option value="hi">हिन्दी</option>
                  <option value="id">Bahasa Indonesia</option>
                  <option value="ja">日本語</option>
                  <option value="ko">한국어</option>
                  <option value="vi">Tiếng Việt</option>
                  <option value="zh">中文</option>
                </select>
              </div>

              <div class="row-between" style="padding: 12px 16px; border-radius: 14px; background: var(--surface);">
                <div>
                  <strong>Sito Web Ufficiale</strong>
                  <div class="track-sub">vivify-download.vercel.app</div>
                </div>
                <button
                  class="btn-glass"
                  style="height: 36px; padding: 0 16px;"
                  onclick={() => openExternalUrl("https://vivify-download.vercel.app/")}
                >
                  Apri Sito
                </button>
              </div>

              <div class="row-between" style="padding: 12px 16px; border-radius: 14px; background: var(--surface);">
                <div>
                  <strong>Esporta diagnostica</strong>
                  <div class="track-sub">Salva i log di sistema per risoluzione problemi</div>
                </div>
                <button
                  class="btn-glass"
                  style="height: 36px; padding: 0 16px;"
                  onclick={() => { exportBackupJson(); showToast("Diagnostica esportata con successo!"); }}
                >
                  Esporta Log
                </button>
              </div>
            </div>
          </div>
        {/if}
      </div>
    </div>
  {/if}

  <!-- ADD FRIEND MODAL (Zero private emails, GDPR note) -->
  {#if showAddFriendModal}
    <div class="sheet-backdrop" onclick={() => (showAddFriendModal = false)} role="none">
      <div class="profile-bottom-sheet" onclick={(e) => e.stopPropagation()} onkeydown={(e) => { if (e.key === "Escape") showAddFriendModal = false; }} role="dialog" tabindex="-1" aria-label="Aggiungi amico">
        <div class="row-between" style="margin-bottom: 12px;">
          <h3 style="margin: 0;">{t("friends_add")}</h3>
          <button class="btn-glass-circle" style="width: 34px; height: 34px;" onclick={() => (showAddFriendModal = false)}>✕</button>
        </div>
        <div style="display: flex; flex-direction: column; gap: 10px;">
          <input
            style="padding: 11px 14px; border-radius: 14px; border: 1px solid var(--border-subtle); background: var(--surface);"
            bind:value={friendQuery}
            placeholder={t("friends_search_hint")}
          />
          <p class="track-sub" style="margin: 0; font-size: 11.5px;">{t("friends_privacy_note")}</p>
          <button class="btn-primary" onclick={addFriendFromInput}>{t("friends_add")}</button>
          <button class="btn-glass" style="height: 44px; justify-content: center;" onclick={() => void copyMyFriendLink()}>
            {t("friends_share_link")}
          </button>
        </div>
      </div>
    </div>
  {/if}

  <!-- PRIVACY STATEMENT MODAL (1:1 Android) -->
  {#if showPrivacyModal}
    <div class="sheet-backdrop" style="align-items: center;" onclick={() => (showPrivacyModal = false)} role="none">
      <div class="profile-bottom-sheet" style="max-width: 520px; padding: 24px;" onclick={(e) => e.stopPropagation()} onkeydown={(e) => { if (e.key === "Escape") showPrivacyModal = false; }} role="dialog" tabindex="-1" aria-label="Privacy e Sicurezza">
        <div class="row-between" style="margin-bottom: 12px;">
          <h3 style="margin: 0; font-size: 20px;">🛡 Privacy e Sicurezza</h3>
          <button class="btn-glass-circle" style="width: 34px; height: 34px;" onclick={() => (showPrivacyModal = false)}>✕</button>
        </div>
        <div style="display: flex; flex-direction: column; gap: 12px; font-size: 13.5px; line-height: 1.6; color: var(--muted);">
          <p style="margin: 0; color: #fff; font-weight: 700;">Zero email private e controllo dati locale</p>
          <p style="margin: 0;">
            Vivify non richiede, non raccoglie e non memorizza mai indirizzi email privati per Amicizie, Jam o Wrapped Party: vengono utilizzati esclusivamente nomi utente (@username) e link/codici invito generati e condivisi direttamente da te.
          </p>
          <p style="margin: 0;">
            Tutti i tuoi dati di ascolto, le playlist locali, i file scaricati e la cronologia rimangono salvati esclusivamente sul tuo dispositivo. La sincronizzazione con il telefono avviene in rete locale Wi-Fi/LAN in modo diretto e privato.
          </p>
          <p style="margin: 0;">
            Puoi esportare un backup di tutti i tuoi dati o cancellarli definitivamente in qualsiasi momento dalle Impostazioni.
          </p>
          <button class="btn-primary" style="margin-top: 10px; height: 42px; justify-content: center;" onclick={() => (showPrivacyModal = false)}>
            Ho capito
          </button>
        </div>
      </div>
    </div>
  {/if}

  <!-- UNLIMITED CUSTOM BPM MODAL -->
  {#if showBpmModal}
    <div class="sheet-backdrop" style="align-items: center;" onclick={() => (showBpmModal = false)} role="none">
      <div
        class="glass-panel"
        style="width: min(420px, calc(100vw - 32px)); padding: 24px;"
        onclick={(e) => e.stopPropagation()}
        onkeydown={(e) => { if (e.key === "Escape") showBpmModal = false; }}
        role="dialog"
        tabindex="-1"
        aria-label="Imposta BPM manuale"
      >
        <form onsubmit={applyCustomBpm} style="display: flex; flex-direction: column; gap: 14px;">
          <div class="row-between">
            <div>
              <p class="eyebrow">VELOCITÀ LIBERA</p>
              <h3 style="margin: 0; font-size: 22px;">Imposta BPM</h3>
            </div>
            <button type="button" class="btn-glass-circle" style="width: 34px; height: 34px;" onclick={() => (showBpmModal = false)}>✕</button>
          </div>
          <p class="track-sub" style="margin: 0;">Inserisci qualsiasi velocità desiderata (min. 10 BPM, nessun limite massimo).</p>
          <input
            bind:this={bpmInputEl}
            type="number"
            min="10"
            step="1"
            bind:value={bpmInputText}
            oninput={() => (bpmInputError = false)}
            placeholder="Es. 120, 480, 950…"
            style="padding: 13px 16px; border-radius: 16px; border: 1.5px solid {bpmInputError ? '#ff6b6b' : 'rgba(232, 184, 178, 0.35)'}; background: var(--surface); font-size: 22px; font-weight: 800; text-align: center;"
          />
          {#if bpmInputError}
            <span style="font-size: 12px; color: #ff8080;">Inserisci un numero intero ≥ 10 BPM.</span>
          {/if}
          <div style="display: flex; gap: 10px; justify-content: flex-end; margin-top: 4px;">
            <button type="button" class="btn-glass" onclick={() => (showBpmModal = false)}>Annulla</button>
            <button type="submit" class="btn-primary">Applica BPM</button>
          </div>
        </form>
      </div>
    </div>
  {/if}

  <!-- WRAPPED PARTY OVERLAY (5 stages + hanging V-ribbon medals) -->
  {#if showWrappedParty}
    <WrappedPartyOverlay
      year={currentYear}
      participants={partyParticipantsList()}
      allFriends={friends.map((f) => ({ id: f.id, displayName: f.displayName, username: f.username, avatarUrl: f.avatarUrl, totalMinutes: f.totalMinutes, topArtists: f.topArtists, topTracks: f.topTracks }))}
      onShareInviteLink={() => void copyMyFriendLink()}
      onClose={() => (showWrappedParty = false)}
    />
  {/if}
</div>
