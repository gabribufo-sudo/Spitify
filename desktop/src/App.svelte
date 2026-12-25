<script lang="ts">
  import { onMount } from "svelte";
  import { invoke } from "@tauri-apps/api/core";
  import { listen } from "@tauri-apps/api/event";
  import { generateQrSvgPath } from "./qr";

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
  type RemoteTrack = {
    title: string;
    artist: string;
    album?: string | null;
    videoId?: string | null;
    artworkUrl?: string | null;
    durationMs?: number | null;
  };
  type RemoteConnection = { name: string; address: string; token: string };

  let page = "Home";
  let query = "";
  let results: Track[] = [];
  let library: Track[] = [];
  let queue: Track[] = [];
  let queueIndex = -1;
  let current: Track | null = null;
  let playing = false;
  let busy = false;
  let message = "";
  let audio: HTMLAudioElement;
  let playhead = 0;
  let duration = 0;
  let volume = 0.8;

  let desktopInfo: DesktopRemoteInfo | null = null;
  let qrSvg: { viewBox: string; path: string } | null = null;
  let copyHint = "";
  let refreshing = false;
  let desktopStatusNote = "";

  function withTimeout<T>(promise: Promise<T>, ms: number, label: string): Promise<T> {
    return new Promise<T>((resolve, reject) => {
      const timer = window.setTimeout(() => reject(new Error(`${label}: timeout`)), ms);
      promise.then(
        (value) => { window.clearTimeout(timer); resolve(value); },
        (error) => { window.clearTimeout(timer); reject(error); },
      );
    });
  }

  // Optional reverse control: PC controlling Android
  let showReverseRemote = false;
  let remoteAddress = "";
  let remoteDevices: RemoteDevice[] = [];
  let remoteConnection: RemoteConnection | null = null;
  let remoteStatus: RemoteStatus | null = null;
  let remoteQueue: RemoteTrack[] = [];
  let remoteBusy = false;
  let remoteMessage = "";

  function updateQr(url?: string) {
    if (!url) {
      qrSvg = null;
      return;
    }
    try {
      qrSvg = generateQrSvgPath(url, 2);
    } catch {
      qrSvg = null;
    }
  }

  onMount(() => {
    void loadDesktopRemoteInfo();
    const poll = window.setInterval(() => {
      void loadDesktopRemoteInfo();
      void pushPlaybackSnapshot();
      if (remoteConnection) void refreshRemoteStatus(true);
    }, 2000);

    let unlisten: (() => void) | null = null;
    void listen<{ cmd?: string; positionMs?: number; volume?: number; index?: number }>(
      "desktop-remote-command",
      (event) => {
        const p = event.payload ?? {};
        switch (p.cmd) {
          case "play":
            if (current) {
              void audio.play().then(() => { playing = true; void pushPlaybackSnapshot(); }).catch(() => {});
            } else if (queue.length > 0) {
              void playFromQueue(queue, Math.max(0, queueIndex));
            } else if (library.length > 0) {
              void playFromQueue(library, 0);
            } else {
              void pushPlaybackSnapshot();
            }
            break;
          case "pause":
            audio?.pause();
            playing = false;
            void pushPlaybackSnapshot();
            break;
          case "toggle":
            togglePlayback();
            break;
          case "next":
            playNext();
            break;
          case "previous":
            playPrevious();
            break;
          case "seek":
            if (typeof p.positionMs === "number" && audio) {
              const target = Math.max(0, p.positionMs / 1000);
              audio.currentTime = target;
              playhead = target;
              void pushPlaybackSnapshot();
            }
            break;
          case "volume":
            if (typeof p.volume === "number" && audio) {
              volume = Math.max(0, Math.min(1, p.volume));
              audio.volume = volume;
              void pushPlaybackSnapshot();
            }
            break;
          case "playIndex":
            if (typeof p.index === "number" && p.index >= 0 && p.index < queue.length) {
              void playFromQueue(queue, p.index);
            }
            break;
        }
      },
    ).then((fn) => (unlisten = fn));

    return () => {
      window.clearInterval(poll);
      unlisten?.();
    };
  });

  async function loadDesktopRemoteInfo(forceRefresh = false) {
    try {
      const info = await withTimeout(
        invoke<DesktopRemoteInfo>("get_desktop_remote_info", { forceRefresh }),
        3500,
        "Stato server desktop",
      );
      desktopInfo = info;
      updateQr(info?.wsUrl);
      desktopStatusNote = info?.serverError
        ? info.serverError
        : info?.serverReady === false
          ? "Server WebSocket in avvio…"
          : "";
    } catch {
      desktopStatusNote = "Modalità locale pronta (server LAN non disponibile)";
    }
  }

  async function refreshAll() {
    if (refreshing) return;
    refreshing = true;
    try {
      await loadDesktopRemoteInfo(true);
      await pushPlaybackSnapshot();
      if (remoteConnection) {
        await refreshRemoteStatus(false);
        await syncRemoteQueue();
      }
      copyHint = desktopInfo?.serverReady
        ? "Stato aggiornato"
        : desktopStatusNote || "Aggiornato";
      window.setTimeout(() => {
        if (copyHint === "Stato aggiornato" || copyHint === "Aggiornato") copyHint = "";
      }, 2200);
    } finally {
      refreshing = false;
    }
  }

  async function regenerateToken() {
    try {
      desktopInfo = await withTimeout(
        invoke<DesktopRemoteInfo>("regenerate_desktop_remote_token"),
        3500,
        "Rigenera token",
      );
      updateQr(desktopInfo?.wsUrl);
      copyHint = "Nuovo token generato";
      window.setTimeout(() => (copyHint = ""), 2200);
    } catch (error) {
      message = String(error);
    }
  }

  async function copyPairingUrl() {
    if (!desktopInfo?.wsUrl) return;
    try {
      await navigator.clipboard.writeText(desktopInfo.wsUrl);
      copyHint = "Link copiato";
      window.setTimeout(() => (copyHint = ""), 2000);
    } catch {
      copyHint = "Copia non disponibile";
    }
  }

  async function pushPlaybackSnapshot() {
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
      // ignore in browser-only preview
    }
  }

  async function openExternalUrl(url: string) {
    try {
      await invoke("open_external_url", { url });
    } catch (error) {
      message = String(error);
    }
  }

  async function search() {
    const term = query.trim();
    if (!term) return;
    page = "Search";
    busy = true;
    message = "";
    try {
      results = await invoke<Track[]>("search_music", { query: term });
      if (results.length === 0) message = "Nessun brano trovato.";
    } catch (error) {
      message = String(error);
    } finally {
      busy = false;
    }
  }

  async function playFromQueue(list: Track[], index: number) {
    if (index < 0 || index >= list.length) return;
    queue = list;
    queueIndex = index;
    const track = list[index];
    current = track;
    playing = false;
    message = "";
    try {
      if (!track.localUrl) {
        const stream = await invoke<{ url: string; mimeType: string }>("resolve_stream", {
          videoId: track.videoId,
        });
        audio.src = stream.url;
      } else {
        audio.src = track.localUrl;
      }
      audio.volume = volume;
      await audio.play();
      playing = true;
      void pushPlaybackSnapshot();
    } catch (error) {
      message = String(error);
    }
  }

  function playNext() {
    if (queue.length === 0) return;
    const nextIdx = queueIndex + 1;
    if (nextIdx < queue.length) {
      void playFromQueue(queue, nextIdx);
    } else {
      playing = false;
      void pushPlaybackSnapshot();
    }
  }

  function playPrevious() {
    if (queue.length === 0) return;
    if (playhead > 3) {
      audio.currentTime = 0;
      playhead = 0;
      void pushPlaybackSnapshot();
      return;
    }
    const prevIdx = Math.max(0, queueIndex - 1);
    void playFromQueue(queue, prevIdx);
  }

  function togglePlayback() {
    if (!current) return;
    if (playing) {
      audio.pause();
      playing = false;
      void pushPlaybackSnapshot();
    } else {
      void audio
        .play()
        .then(() => {
          playing = true;
          void pushPlaybackSnapshot();
        })
        .catch((error) => (message = String(error)));
    }
  }

  function chooseLocalFiles(event: Event) {
    const input = event.currentTarget as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    const additions = files.map((file, index): Track => ({
      videoId: `local:${Date.now()}:${index}`,
      title: file.name.replace(/\.[^.]+$/, ""),
      artist: "File locale",
      album: "",
      localUrl: URL.createObjectURL(file),
    }));
    library = [...library, ...additions];
    input.value = "";
  }

  function formatTime(value: number) {
    if (!Number.isFinite(value) || value <= 0) return "0:00";
    const mins = Math.floor(value / 60);
    const secs = Math.floor(value % 60).toString().padStart(2, "0");
    return `${mins}:${secs}`;
  }

  function onAudioTime() {
    playhead = audio.currentTime || 0;
  }

  function onAudioMetadata() {
    duration = audio.duration || 0;
    void pushPlaybackSnapshot();
  }

  function onEnded() {
    playNext();
  }

  function setVolume(event: Event) {
    volume = Number((event.currentTarget as HTMLInputElement).value);
    if (audio) audio.volume = volume;
    void pushPlaybackSnapshot();
  }

  async function discoverRemote() {
    remoteBusy = true;
    remoteMessage = "";
    try {
      remoteDevices = await invoke<RemoteDevice[]>("discover_remote_devices");
      if (remoteDevices.length === 0) {
        remoteMessage = "Nessun telefono Spitify trovato sulla rete Wi-Fi.";
      }
    } catch (error) {
      remoteMessage = String(error);
    } finally {
      remoteBusy = false;
    }
  }

  async function connectRemote(address = remoteAddress) {
    const target = address.trim();
    if (!target) return;
    remoteBusy = true;
    remoteMessage = "";
    try {
      const connection = await invoke<RemoteConnection>("pair_remote_device", {
        address: target,
        deviceName: "Spitify Desktop",
      });
      remoteConnection = connection;
      remoteAddress = connection.address;
      remoteQueue = [];
      await refreshRemoteStatus();
      await syncRemoteQueue();
      remoteMessage = `Connesso a ${connection.name}.`;
    } catch (error) {
      remoteConnection = null;
      remoteStatus = null;
      remoteMessage = String(error);
    } finally {
      remoteBusy = false;
    }
  }

  function disconnectRemote() {
    remoteConnection = null;
    remoteStatus = null;
    remoteQueue = [];
    remoteMessage = "Disconnesso da Android.";
  }

  async function refreshRemoteStatus(silent = false) {
    if (!remoteConnection) return;
    try {
      remoteStatus = await invoke<RemoteStatus>("get_remote_status", {
        address: remoteConnection.address,
        token: remoteConnection.token,
      });
    } catch (error) {
      if (!silent) remoteMessage = String(error);
    }
  }

  async function syncRemoteQueue() {
    if (!remoteConnection) return;
    remoteBusy = true;
    try {
      const result = await invoke<{ queue: RemoteTrack[] }>("get_remote_queue", {
        address: remoteConnection.address,
        token: remoteConnection.token,
      });
      remoteQueue = result.queue;
      remoteMessage = `Coda sincronizzata (${remoteQueue.length} brani).`;
    } catch (error) {
      remoteMessage = String(error);
    } finally {
      remoteBusy = false;
    }
  }

  async function controlRemote(command: string, value?: number) {
    if (!remoteConnection) return;
    remoteBusy = true;
    try {
      await invoke("control_remote", {
        address: remoteConnection.address,
        token: remoteConnection.token,
        command,
        positionMs: command === "seek" ? value : null,
        volume: command === "volume" ? value : null,
      });
      await refreshRemoteStatus();
    } catch (error) {
      remoteMessage = String(error);
    } finally {
      remoteBusy = false;
    }
  }
</script>

<svelte:head>
  <title>Spitify</title>
  <meta name="theme-color" content="#111312" />
</svelte:head>

<div class="window">
  <aside class="sidebar">
    <div class="brand">
      <div class="brand-mark" aria-hidden="true"><span></span><span></span><span></span><span></span><span></span></div>
      <span>Spitify</span>
    </div>

    <nav aria-label="Main navigation">
      {#each ["Home", "Search", "Your Library", "Controllo Remoto / Dispositivi"] as item}
        <button class:active={page === item} class="nav-item" onclick={() => (page = item)}>
          {#if item === "Home"}
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z" /></svg>
          {:else if item === "Search"}
            <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10.8" cy="10.8" r="6.8" /><path d="m16 16 5 5" /></svg>
          {:else if item === "Your Library"}
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 5h16M4 12h16M4 19h16" /><path d="M7 5v14" /></svg>
          {:else}
            <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="4" width="14" height="12" rx="2" /><rect x="15" y="9" width="6" height="11" rx="1.5" /></svg>
          {/if}
          <span>{item}</span>
        </button>
      {/each}
    </nav>

    <div class="sidebar-bottom">
      <div class="profile-mark">G</div>
      <div class="profile-copy"><strong>Sviluppato da Gabribu</strong><span>Spitify Desktop Console</span></div>
    </div>
  </aside>

  <main class="content">
    <header class="topbar">
      <div class="back-forward" aria-hidden="true"><span>‹</span><span>›</span></div>
      <form class="search-box" onsubmit={(event) => { event.preventDefault(); void search(); }}>
        <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10.8" cy="10.8" r="6.8" /><path d="m16 16 5 5" /></svg>
        <input id="main-search" bind:value={query} placeholder="Cosa vuoi ascoltare?" aria-label="Search music" />
        <button type="submit" disabled={busy || !query.trim()}>{busy ? "Cerco…" : "Cerca"}</button>
      </form>
      <button
        class="refresh-button"
        disabled={refreshing}
        onclick={() => void refreshAll()}
        title="Aggiorna stato server e connessione LAN"
      >
        {refreshing ? "Aggiorno…" : "↻ Aggiorna"}
      </button>
      <button
        class="version"
        onclick={() => void openExternalUrl("https://spitify-website.vercel.app/")}
        title="spitify-website.vercel.app"
      >
        v5.9.4
      </button>
    </header>

    <section class="page-scroll">
      {#if page === "Home"}
        <div class="hero">
          <div class="hero-copy">
            <p class="eyebrow">CONSOLE DESKTOP SPITIFY</p>
            <h1>La tua musica,<br />su grande schermo.</h1>
            <p>Cerca brani, riproduci file locali o controlla il PC direttamente dal telefono con QR Code.</p>
            <div class="hero-actions">
              <button class="primary-button" onclick={() => document.querySelector<HTMLInputElement>("#main-search")?.focus()}>Esplora musica</button>
              <button class="secondary-button" onclick={() => (page = "Controllo Remoto / Dispositivi")}>Abbina telefono (QR)</button>
            </div>
          </div>
          <div class="hero-orbit"><div class="hero-disc"><div class="disc-center"></div></div></div>
        </div>

        <div class="section-heading">
          <div><p class="eyebrow">ACCESSO RAPIDO</p><h2>Inizia da qui</h2></div>
        </div>
        <div class="quick-grid">
          <button class="quick-card" onclick={() => (page = "Search")}>
            <span class="quick-icon">⌕</span><strong>Cerca brani</strong><span>Trova tracce e avvia la coda PC</span>
          </button>
          <label class="quick-card file-card">
            <span class="quick-icon">＋</span><strong>Libreria locale</strong><span>Aggiungi file audio da questo PC</span>
            <input type="file" accept="audio/*" multiple onchange={chooseLocalFiles} />
          </label>
        </div>

        {#if results.length}
          <div class="section-heading"><div><p class="eyebrow">RICERCA RECENTE</p><h2>Risultati</h2></div><button class="text-button" onclick={() => (page = "Search")}>Vedi tutti</button></div>
          {@render TrackList(results)}
        {/if}
      {:else if page === "Search"}
        <div class="section-heading page-title"><div><p class="eyebrow">SCOPRI</p><h1>Cerca musica</h1></div></div>
        {#if busy}
          <div class="empty-state"><div class="spinner"></div><p>Ricerca in corso…</p></div>
        {:else if results.length}
          {@render TrackList(results)}
        {:else}
          <div class="empty-state"><div class="empty-note">⌕</div><h2>Cerca un brano o un artista</h2><p>I risultati compariranno qui.</p></div>
        {/if}
      {:else if page === "Your Library"}
        <div class="section-heading page-title">
          <div><p class="eyebrow">SU QUESTO PC</p><h1>La tua libreria</h1></div>
          <label class="primary-button file-button">Aggiungi file audio<input type="file" accept="audio/*" multiple onchange={chooseLocalFiles} /></label>
        </div>
        {#if library.length}
          {@render TrackList(library)}
        {:else}
          <div class="empty-state"><div class="empty-note">♫</div><h2>La tua libreria inizia qui</h2><p>Aggiungi file audio salvati sul PC.</p></div>
        {/if}
      {:else}
        <div class="section-heading page-title">
          <div><p class="eyebrow">SPITIFY CONNECT • LAN / WI-FI</p><h1>Controllo Remoto / Dispositivi</h1></div>
          <button class="secondary-button" onclick={() => (showReverseRemote = !showReverseRemote)}>
            {showReverseRemote ? "Mostra QR PC" : "Controlla telefono da PC"}
          </button>
        </div>

        {#if !showReverseRemote}
          <div class="remote-card pairing-grid">
            <div class="qr-panel">
              {#if qrSvg}
                <svg class="qr-svg" viewBox={qrSvg.viewBox} role="img" aria-label="QR Code abbinamento LAN">
                  <rect width="100%" height="100%" fill="#ffffff" />
                  <path d={qrSvg.path} fill="#111312" />
                </svg>
              {:else}
                <div class="qr-placeholder">QR non pronto</div>
              {/if}
            </div>
            <div class="pairing-details">
              <p class="eyebrow">SCANSIONA DALL'APP ANDROID</p>
              <h2>{desktopInfo?.deviceName ?? "Spitify Desktop"}</h2>
              <p class="pairing-sub">
                Apri <strong>Impostazioni → Collegamento Desktop</strong> sul telefono sulla stessa rete Wi-Fi.
                Il PC è anche rilevabile automaticamente via UDP (porta {desktopInfo?.discoveryPort ?? 8768}).
              </p>
              <div class="url-box">
                <code>{desktopInfo?.wsUrl ?? "Avvio server WebSocket…"}</code>
              </div>
              <div class="pairing-actions">
                <button class="primary-button" onclick={copyPairingUrl}>Copia link</button>
                <button class="secondary-button" disabled={refreshing} onclick={() => void refreshAll()}>
                  {refreshing ? "Aggiorno…" : "Aggiorna"}
                </button>
                <button class="secondary-button" onclick={regenerateToken}>Rigenera token</button>
                <span class="status-pill" class:online={(desktopInfo?.connectedClients ?? 0) > 0}>
                  {(desktopInfo?.connectedClients ?? 0) > 0
                    ? `${desktopInfo?.connectedClients} telefono connesso`
                    : desktopInfo?.serverError
                      ? "Errore porta 8767"
                      : "In attesa di connessione"}
                </span>
              </div>
              {#if desktopStatusNote}<p class="remote-message">{desktopStatusNote}</p>{/if}
              {#if copyHint}<p class="remote-message">{copyHint}</p>{/if}
            </div>
          </div>

          {#if queue.length}
            <div class="section-heading"><div><p class="eyebrow">CODA PC SINCRONIZZATA</p><h2>Coda attiva ({queue.length})</h2></div></div>
            <div class="remote-queue">
              {#each queue as track, index (`${index}-${track.videoId}`)}
                <button class="remote-queue-row" class:current-row={index === queueIndex} onclick={() => playFromQueue(queue, index)}>
                  <span>{String(index + 1).padStart(2, "0")}</span>
                  <div class="track-copy"><strong>{track.title}</strong><span>{track.artist}</span></div>
                  <small>{index === queueIndex ? "In riproduzione" : ""}</small>
                </button>
              {/each}
            </div>
          {/if}
        {:else}
          <div class="remote-card">
            {#if remoteConnection && remoteStatus}
              <div class="remote-connected">
                <div class="remote-device-heading">
                  <div><p class="eyebrow">DISPOSITIVO CONNESSO</p><h2>Spitify su Android</h2><span>{remoteConnection.address}</span></div>
                  <div class="pairing-actions">
                    <button class="secondary-button" disabled={remoteBusy} onclick={syncRemoteQueue}>Sincronizza coda</button>
                    <button class="text-button" onclick={disconnectRemote}>Disconnetti</button>
                  </div>
                </div>
                <div class="remote-track">
                  <div class="cover-placeholder">♫</div>
                  <div class="track-copy"><strong>{remoteStatus.title || "Nessun brano"}</strong><span>{remoteStatus.artist || remoteStatus.album || "Avvia la riproduzione su Android"}</span></div>
                </div>
                <div class="remote-controls">
                  <button class="icon-button" aria-label="Previous track" disabled={remoteBusy} onclick={() => controlRemote("previous")}>‹</button>
                  <button class="play-button" aria-label={remoteStatus.playing ? "Pause" : "Play"} disabled={remoteBusy} onclick={() => controlRemote(remoteStatus!.playing ? "pause" : "play")}>{remoteStatus.playing ? "Ⅱ" : "▶"}</button>
                  <button class="icon-button" aria-label="Next track" disabled={remoteBusy} onclick={() => controlRemote("next")}>›</button>
                </div>
                <div class="remote-seek">
                  <span>{formatTime(remoteStatus.position / 1000)}</span>
                  <input aria-label="Seek Android playback" type="range" min="0" max={remoteStatus.duration || 1} step="1000" value={remoteStatus.position} oninput={(event) => controlRemote("seek", Number((event.currentTarget as HTMLInputElement).value))} />
                  <span>{formatTime(remoteStatus.duration / 1000)}</span>
                </div>
                <label class="remote-volume"><span>Volume</span><input aria-label="Android volume" type="range" min="0" max="1" step="0.01" value={remoteStatus.volume} oninput={(event) => controlRemote("volume", Number((event.currentTarget as HTMLInputElement).value))} /><span>{Math.round(remoteStatus.volume * 100)}%</span></label>
              </div>
            {:else}
              <div class="remote-intro">
                <h2>Controlla Android dal PC</h2>
                <p>Attiva il server remoto su Android mentre entrambi i dispositivi sono sullo stesso Wi-Fi.</p>
              </div>
              <button class="primary-button" disabled={remoteBusy} onclick={discoverRemote}>{remoteBusy ? "Ricerca…" : "Trova dispositivo Android"}</button>
              {#if remoteDevices.length}
                <div class="device-list">
                  {#each remoteDevices as device (device.address)}
                    <button class="device-row" disabled={remoteBusy} onclick={() => connectRemote(device.address)}>
                      <span><strong>{device.name}</strong><small>{device.address}</small></span><span class="row-play">Connetti</span>
                    </button>
                  {/each}
                </div>
              {/if}
              <form class="manual-connect" onsubmit={(event) => { event.preventDefault(); void connectRemote(); }}>
                <label for="remote-address">Oppure inserisci l'IP Android</label>
                <div><input id="remote-address" bind:value={remoteAddress} placeholder="192.168.1.25" autocomplete="off" /><button class="secondary-button" disabled={remoteBusy || !remoteAddress.trim()}>Connetti</button></div>
              </form>
            {/if}
            {#if remoteMessage}<p class="remote-message" role="status">{remoteMessage}</p>{/if}
          </div>
        {/if}
      {/if}

      {#if message}
        <div class="notice" role="status">{message}</div>
      {/if}
    </section>
  </main>

  <footer class="player-bar">
    <div class="now-playing">
      {#if current?.artworkUrl}
        <img src={current.artworkUrl} alt="" />
      {:else}
        <div class="cover-placeholder">♫</div>
      {/if}
      <div class="track-copy">
        <strong title={current?.title ?? ""}>{current?.title ?? "Scegli un brano"}</strong>
        <span>{current?.artist ?? "Spitify"}</span>
      </div>
    </div>
    <div class="player-controls">
      <div class="control-row">
        <button class="icon-button secondary-control" aria-label="Previous track" disabled={!queue.length} onclick={playPrevious}>‹</button>
        <button class="play-button" aria-label={playing ? "Pause" : "Play"} onclick={togglePlayback}>{playing ? "Ⅱ" : "▶"}</button>
        <button class="icon-button secondary-control" aria-label="Next track" disabled={!queue.length} onclick={playNext}>›</button>
      </div>
      <div class="seek-row">
        <span>{formatTime(playhead)}</span>
        <input aria-label="Seek" type="range" min="0" max={duration || 1} step="1" value={playhead} oninput={(event) => { playhead = Number((event.currentTarget as HTMLInputElement).value); if (audio) audio.currentTime = playhead; void pushPlaybackSnapshot(); }} />
        <span>{formatTime(duration)}</span>
      </div>
    </div>
    <div class="player-volume">
      <span aria-hidden="true">◖</span>
      <input aria-label="Volume" type="range" min="0" max="1" step="0.01" value={volume} oninput={setVolume} />
    </div>
  </footer>

  <audio bind:this={audio} ontimeupdate={onAudioTime} onloadedmetadata={onAudioMetadata} onended={onEnded}></audio>
</div>

{#snippet TrackList(tracks: Track[])}
  <div class="track-list">
    <div class="track-header"><span>#</span><span>Titolo</span><span>Album</span><span class="duration-heading">Azione</span></div>
    {#each tracks as track, index (track.videoId)}
      <button class="track-row" onclick={() => playFromQueue(tracks, index)}>
        <span class="track-number">{String(index + 1).padStart(2, "0")}</span>
        <span class="track-title">
          {#if track.artworkUrl}<img src={track.artworkUrl} alt="" />{:else}<span class="cover-placeholder small">♫</span>{/if}
          <span class="track-copy"><strong>{track.title}</strong><span>{track.artist}</span></span>
        </span>
        <span class="album-name">{track.album || (track.localUrl ? "File locale" : "YouTube Music")}</span>
        <span class="row-play">▶</span>
      </button>
    {/each}
  </div>
{/snippet}

<style>
  :global(*) { box-sizing: border-box; }
  :global(html, body, #app) { margin: 0; width: 100%; height: 100%; overflow: hidden; background: #111312; color: #f3f5f2; font-family: "Segoe UI", "Inter", sans-serif; }
  :global(button, input) { font: inherit; }
  :global(button) { color: inherit; }
  .window { height: 100vh; display: grid; grid-template-columns: 244px minmax(0, 1fr); grid-template-rows: minmax(0, 1fr) 92px; background: #111312; }
  .sidebar { grid-row: 1 / 3; background: #171a18; border-right: 1px solid #252a27; display: flex; flex-direction: column; padding: 26px 14px 18px; min-width: 0; }
  .brand { display: flex; align-items: center; gap: 12px; padding: 0 12px 34px; font-size: 22px; font-weight: 750; letter-spacing: -.5px; }
  .brand-mark { width: 25px; height: 25px; display: flex; align-items: center; justify-content: space-between; }
  .brand-mark span { width: 3px; border-radius: 6px; background: #2ed276; }
  .brand-mark span:nth-child(1), .brand-mark span:nth-child(5) { height: 9px; }
  .brand-mark span:nth-child(2), .brand-mark span:nth-child(4) { height: 17px; }
  .brand-mark span:nth-child(3) { height: 24px; }
  nav { display: grid; gap: 5px; }
  .nav-item { width: 100%; min-height: 46px; border: 0; border-radius: 12px; background: transparent; color: #9da69f; display: flex; align-items: center; gap: 12px; padding: 8px 13px; text-align: left; cursor: pointer; font-size: 13.5px; font-weight: 600; }
  .nav-item svg, .search-box svg { width: 19px; height: 19px; flex: 0 0 auto; fill: none; stroke: currentColor; stroke-width: 1.8; stroke-linecap: round; stroke-linejoin: round; }
  .nav-item:hover { color: #e9eee9; background: #202522; }
  .nav-item.active { color: #f3f5f2; background: #222a25; }
  .nav-item.active svg { color: #55db8b; }
  .sidebar-bottom { margin-top: auto; display: flex; align-items: center; gap: 10px; padding: 14px 9px 2px; border-top: 1px solid #2a302c; }
  .profile-mark { width: 35px; height: 35px; border-radius: 50%; display: grid; place-items: center; background: #29352d; color: #5ae08d; font-weight: 700; }
  .profile-copy, .track-copy { min-width: 0; display: grid; gap: 4px; }
  .profile-copy strong { font-size: 12px; }
  .profile-copy span { color: #89928b; font-size: 11px; }
  .content { display: grid; grid-template-rows: 76px minmax(0, 1fr); min-width: 0; }
  .topbar { display: flex; align-items: center; gap: 20px; padding: 0 32px; border-bottom: 1px solid #252a27; }
  .back-forward { display: flex; gap: 8px; color: #79827b; font-size: 26px; }
  .search-box { height: 42px; max-width: 650px; width: min(58vw, 650px); background: #1d221f; border: 1px solid #2a312c; border-radius: 12px; display: flex; align-items: center; gap: 10px; padding: 0 9px 0 13px; color: #9da69f; }
  .search-box:focus-within { border-color: #4a9367; box-shadow: 0 0 0 3px #2b6b4638; }
  .search-box input { flex: 1; min-width: 0; border: 0; outline: 0; color: #f3f5f2; background: transparent; font-size: 13px; }
  .search-box input::placeholder { color: #818b83; }
  .search-box button, .primary-button { border: 0; border-radius: 9px; background: #2ed276; color: #10251a; padding: 9px 15px; font-weight: 700; font-size: 12px; cursor: pointer; }
  .search-box button:disabled { opacity: .5; cursor: default; }
  .refresh-button { margin-left: auto; font-size: 11.5px; font-weight: 600; color: #b6c1b9; border: 1px solid #2e3b32; background: #19211c; border-radius: 999px; padding: 6px 13px; cursor: pointer; }
  .refresh-button:hover:not(:disabled) { color: #f3f5f2; border-color: #4a9367; }
  .refresh-button:disabled { opacity: .6; cursor: default; }
  .version { font-size: 11px; color: #89928b; letter-spacing: .5px; border: 1px solid #2a312c; background: #191d1a; border-radius: 999px; padding: 6px 12px; cursor: pointer; }
  .version:hover { color: #e9eee9; border-color: #3b5745; }
  .page-scroll { overflow: auto; padding: 28px 34px 36px; }
  .hero { min-height: 260px; border-radius: 20px; padding: 32px 38px; display: flex; align-items: center; justify-content: space-between; overflow: hidden; background: radial-gradient(ellipse at 75% 30%, #234f36 0%, #1c3326 25%, #1c2420 66%, #1b201d 100%); border: 1px solid #2a3a2f; }
  .hero-copy { position: relative; z-index: 1; }
  .hero-actions { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; }
  .eyebrow { margin: 0 0 10px; color: #66dd95; font-size: 10px; letter-spacing: 1.6px; font-weight: 750; }
  h1, h2, p { margin-top: 0; }
  .hero h1 { margin: 0; font-size: clamp(32px, 3.5vw, 48px); line-height: 1.02; letter-spacing: -1.7px; }
  .hero-copy > p:not(.eyebrow) { margin: 13px 0 21px; color: #b6c1b9; font-size: 13px; max-width: 480px; }
  .primary-button { display: inline-flex; align-items: center; justify-content: center; }
  .primary-button:hover, .search-box button:hover { background: #55e292; }
  .hero-orbit { width: 230px; height: 230px; margin-right: 45px; border-radius: 50%; display: grid; place-items: center; background: #6bed9c12; box-shadow: 0 0 0 24px #6bed9c0b, 0 0 0 50px #6bed9c08; }
  .hero-disc { width: 165px; height: 165px; border-radius: 50%; background: repeating-radial-gradient(circle, #151b17 0 2px, #202c24 3px 4px); display: grid; place-items: center; box-shadow: 0 24px 60px #0008; }
  .disc-center { width: 48px; height: 48px; border-radius: 50%; background: linear-gradient(135deg, #39d97d, #157443); border: 8px solid #222b25; }
  .section-heading { display: flex; justify-content: space-between; align-items: end; margin: 30px 0 13px; gap: 16px; }
  .section-heading .eyebrow { margin-bottom: 5px; }
  .section-heading h2 { margin: 0; font-size: 20px; letter-spacing: -.4px; }
  .page-title { margin: 4px 0 24px; }
  .page-title h1 { margin: 0; font-size: 30px; letter-spacing: -1px; }
  .quick-grid { display: grid; grid-template-columns: repeat(2, minmax(190px, 1fr)); gap: 13px; max-width: 760px; }
  .quick-card { min-height: 112px; display: grid; grid-template-columns: 46px 1fr; grid-template-rows: 1fr 1fr; align-items: end; column-gap: 13px; text-align: left; padding: 17px; border: 1px solid #2a302c; border-radius: 14px; background: #191d1a; cursor: pointer; }
  .quick-card:hover { background: #202722; border-color: #3b5745; }
  .quick-icon { grid-row: 1 / 3; align-self: center; width: 42px; height: 42px; display: grid; place-items: center; border-radius: 12px; color: #65e49a; background: #2ed27618; font-size: 27px; }
  .quick-card strong { align-self: end; font-size: 14px; }
  .quick-card > span:last-of-type { align-self: start; color: #929c94; font-size: 11px; margin-top: 5px; }
  .quick-card input, .file-button input { display: none; }
  .file-card { cursor: pointer; }
  .text-button { padding: 5px 0; border: 0; background: none; color: #74d99a; cursor: pointer; font-size: 12px; }
  .track-list { display: grid; }
  .track-header, .track-row { display: grid; grid-template-columns: 38px minmax(240px, 1.6fr) minmax(130px, 1fr) 48px; gap: 12px; align-items: center; }
  .track-header { padding: 0 12px 9px; border-bottom: 1px solid #303632; color: #858f87; font-size: 10px; text-transform: uppercase; letter-spacing: .9px; }
  .track-row { width: 100%; min-height: 62px; padding: 6px 12px; text-align: left; border: 0; border-radius: 9px; background: transparent; cursor: pointer; color: #b9c1bb; font-size: 12px; }
  .track-row:hover { background: #1e2420; color: #f2f5f2; }
  .track-number { color: #7f8981; font-variant-numeric: tabular-nums; }
  .track-title { min-width: 0; display: flex; align-items: center; gap: 12px; }
  .track-title img, .cover-placeholder.small { width: 42px; height: 42px; border-radius: 7px; object-fit: cover; flex: 0 0 auto; }
  .track-copy strong, .track-copy span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .track-copy strong { color: #f2f5f2; font-size: 12px; font-weight: 650; }
  .track-copy span { color: #909b92; font-size: 11px; }
  .album-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: #9ea79f; }
  .row-play { justify-self: center; color: #62dd91; opacity: 0; }
  .track-row:hover .row-play { opacity: 1; }
  .cover-placeholder { width: 46px; height: 46px; border-radius: 9px; background: linear-gradient(135deg, #254532, #17241b); color: #68e19a; display: grid; place-items: center; font-size: 20px; }
  .empty-state { min-height: 350px; display: grid; justify-items: center; align-content: center; gap: 8px; color: #929c94; text-align: center; }
  .empty-state h2 { margin: 7px 0 0; color: #e9eee9; font-size: 18px; }
  .empty-state p { margin: 0; font-size: 12px; }
  .empty-note { width: 54px; height: 54px; display: grid; place-items: center; border-radius: 16px; background: #202a23; color: #61df94; font-size: 26px; }
  .spinner { width: 25px; height: 25px; border: 2px solid #2b3a30; border-top-color: #5ddb91; border-radius: 50%; animation: spin .8s linear infinite; }
  @keyframes spin { to { transform: rotate(360deg); } }
  .notice { margin: 20px 0; padding: 12px 14px; border: 1px solid #614b35; border-radius: 10px; background: #2b231a; color: #e8c99e; font-size: 12px; }
  .remote-card { max-width: 860px; padding: 24px; border: 1px solid #2a3a2f; border-radius: 18px; background: linear-gradient(145deg, #1d2720, #171b18 72%); }
  .pairing-grid { display: grid; grid-template-columns: 220px minmax(0, 1fr); gap: 26px; align-items: center; }
  .qr-panel { width: 220px; height: 220px; padding: 12px; border-radius: 18px; background: #ffffff; display: grid; place-items: center; box-shadow: 0 18px 40px #0006; }
  .qr-svg { width: 100%; height: 100%; display: block; shape-rendering: crispEdges; }
  .qr-placeholder { color: #333; font-size: 12px; }
  .pairing-details { display: grid; gap: 12px; }
  .pairing-details h2 { margin: 0; font-size: 22px; }
  .pairing-sub { margin: 0; color: #b4c0b7; font-size: 12.5px; line-height: 1.55; }
  .url-box { padding: 10px 14px; border-radius: 10px; background: #101512; border: 1px solid #2c3830; overflow: auto; }
  .url-box code { color: #69e49c; font-size: 12px; word-break: break-all; }
  .pairing-actions { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; }
  .status-pill { font-size: 11px; padding: 6px 12px; border-radius: 999px; background: #232a25; color: #9ea9a1; border: 1px solid #303932; }
  .status-pill.online { background: #2ed27622; color: #6be59d; border-color: #2ed27666; font-weight: 650; }
  .secondary-button { min-height: 36px; border: 1px solid #34463a; border-radius: 9px; padding: 0 14px; background: #222c25; color: #b9dfc6; font-size: 12px; font-weight: 650; cursor: pointer; }
  .secondary-button:hover { border-color: #4a9367; background: #29382e; }
  .secondary-button:disabled { opacity: .55; cursor: default; }
  .remote-intro { display: grid; justify-items: start; gap: 10px; margin-bottom: 18px; }
  .remote-intro h2, .remote-device-heading h2 { margin: 0; font-size: 19px; }
  .remote-intro p { max-width: 540px; margin: 0; color: #9da69f; font-size: 12px; line-height: 1.6; }
  .device-list { display: grid; gap: 7px; margin-top: 16px; }
  .device-row { display: flex; align-items: center; justify-content: space-between; gap: 16px; min-height: 58px; padding: 9px 13px; border: 1px solid #2c3730; border-radius: 10px; background: #1c231e; text-align: left; cursor: pointer; }
  .device-row:hover { border-color: #4a9367; }
  .device-row span:first-child { display: grid; gap: 4px; }
  .device-row strong { font-size: 12px; }
  .device-row small { color: #8d9990; font-size: 11px; }
  .device-row .row-play { opacity: 1; }
  .manual-connect { display: grid; gap: 9px; max-width: 560px; margin-top: 22px; }
  .manual-connect label, .remote-volume > span:first-child { color: #a4aea6; font-size: 11px; font-weight: 650; }
  .manual-connect > div { display: flex; gap: 9px; }
  .manual-connect input { min-width: 0; flex: 1; height: 38px; padding: 0 11px; border: 1px solid #303a33; border-radius: 8px; outline: 0; background: #121613; color: #f3f5f2; font-size: 12px; }
  .manual-connect input:focus { border-color: #4a9367; }
  .remote-message { margin: 8px 0 0; color: #b7c8bb; font-size: 11.5px; }
  .remote-device-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
  .remote-device-heading span { display: inline-block; margin-top: 4px; color: #87938a; font-size: 11px; }
  .remote-track { display: flex; align-items: center; gap: 13px; margin: 22px 0 16px; padding: 14px; border-radius: 12px; background: #111613; }
  .remote-track .track-copy { flex: 1; }
  .remote-controls { display: flex; justify-content: center; align-items: center; gap: 20px; }
  .remote-controls .icon-button { width: 38px; height: 38px; border-radius: 50%; font-size: 26px; }
  .remote-controls .icon-button:hover { color: #f2f5f2; background: #28332b; }
  .remote-controls .play-button { width: 42px; height: 42px; }
  .remote-seek { display: grid; grid-template-columns: 38px 1fr 38px; gap: 10px; align-items: center; margin-top: 16px; color: #87918a; font-size: 10px; font-variant-numeric: tabular-nums; }
  .remote-volume { display: grid; grid-template-columns: 55px minmax(100px, 240px) 42px; justify-content: center; gap: 12px; align-items: center; margin-top: 15px; }
  .remote-volume > span:last-child { color: #9da69f; font-size: 10px; text-align: right; }
  .remote-queue { max-width: 860px; display: grid; gap: 4px; }
  .remote-queue-row { width: 100%; min-height: 54px; display: grid; grid-template-columns: 34px minmax(160px, 1fr) minmax(100px, .5fr); gap: 12px; align-items: center; padding: 7px 12px; border: 0; border-radius: 10px; background: transparent; text-align: left; cursor: pointer; color: #818c84; font-size: 11px; }
  .remote-queue-row:hover { background: #1e2420; }
  .remote-queue-row.current-row { background: #223027; color: #6be59d; }
  .remote-queue-row .track-copy { color: #f2f5f2; }
  .remote-queue-row > small { overflow: hidden; color: #6be59d; text-overflow: ellipsis; white-space: nowrap; text-align: right; }
  .player-bar { grid-column: 1 / 3; display: grid; grid-template-columns: minmax(180px, 1fr) minmax(280px, 1.5fr) minmax(140px, 1fr); align-items: center; gap: 24px; padding: 0 22px; background: #181c19; border-top: 1px solid #2a302c; z-index: 2; }
  .now-playing { min-width: 0; display: flex; align-items: center; gap: 11px; }
  .now-playing img { width: 48px; height: 48px; border-radius: 7px; object-fit: cover; }
  .now-playing .track-copy { flex: 1; }
  .player-controls { display: grid; justify-items: center; gap: 4px; }
  .control-row { display: flex; align-items: center; gap: 17px; }
  .icon-button, .play-button { border: 0; display: grid; place-items: center; cursor: pointer; }
  .icon-button { background: transparent; color: #a4aea6; font-size: 22px; }
  .icon-button:disabled { opacity: .4; cursor: default; }
  .play-button { width: 31px; height: 31px; border-radius: 50%; color: #10251a; background: #f0f3f0; font-size: 13px; }
  .play-button:hover { background: #6be599; transform: scale(1.05); }
  .seek-row { width: min(100%, 520px); display: grid; grid-template-columns: 32px 1fr 32px; align-items: center; gap: 8px; color: #87918a; font-size: 10px; font-variant-numeric: tabular-nums; }
  input[type="range"] { width: 100%; accent-color: #3ad77d; }
  .player-volume { display: flex; align-items: center; justify-content: end; gap: 10px; color: #9aa39b; }
  .player-volume input { width: 92px; }
  @media (max-width: 1000px) {
    .window { grid-template-columns: 185px minmax(0, 1fr); }
    .pairing-grid { grid-template-columns: 1fr; }
    .sidebar { padding-inline: 9px; }
    .page-scroll { padding-inline: 22px; }
    .hero-orbit { margin-right: 0; transform: scale(.8); }
  }
</style>
