<script lang="ts">
  import { onMount } from "svelte";
  import { invoke } from "@tauri-apps/api/core";

  type Track = {
    videoId: string;
    title: string;
    artist: string;
    album: string;
    artworkUrl?: string | null;
    localUrl?: string;
  };

  type UpdateCheckResult = {
    currentVersion: string;
    latestVersion: string;
    updateAvailable: boolean;
    releaseUrl: string;
    downloadUrl?: string | null;
    releaseNotes: string;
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
  let current: Track | null = null;
  let playing = false;
  let busy = false;
  let message = "";
  let audio: HTMLAudioElement;
  let playhead = 0;
  let duration = 0;
  let volume = 0.8;
  let updateInfo: UpdateCheckResult | null = null;
  let checkingUpdate = false;
  let remoteAddress = "";
  let remoteDevices: RemoteDevice[] = [];
  let remoteConnection: RemoteConnection | null = null;
  let remoteStatus: RemoteStatus | null = null;
  let remoteQueue: RemoteTrack[] = [];
  let remoteBusy = false;
  let remoteMessage = "";

  onMount(() => {
    void checkForUpdates(true);
    const poll = window.setInterval(() => {
      if (remoteConnection) void refreshRemoteStatus(true);
    }, 2500);
    return () => window.clearInterval(poll);
  });

  async function checkForUpdates(silent = false) {
    if (checkingUpdate) return;
    checkingUpdate = true;
    try {
      const result = await invoke<UpdateCheckResult>("check_for_updates");
      updateInfo = result;
      if (!silent && !result.updateAvailable) {
        message = `You're on the latest version (v${result.currentVersion}).`;
      }
    } catch (error) {
      if (!silent) {
        message = String(error);
      }
    } finally {
      checkingUpdate = false;
    }
  }

  async function openReleaseUrl(url: string) {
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
      if (results.length === 0) message = "No tracks found.";
    } catch (error) {
      message = String(error);
    } finally {
      busy = false;
    }
  }

  async function play(track: Track) {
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
      await audio.play();
      playing = true;
    } catch (error) {
      message = String(error);
    }
  }

  function togglePlayback() {
    if (!current) return;
    if (playing) {
      audio.pause();
      playing = false;
    } else {
      void audio.play().then(() => (playing = true)).catch((error) => (message = String(error)));
    }
  }

  function chooseLocalFiles(event: Event) {
    const input = event.currentTarget as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    const additions = files.map((file, index): Track => ({
      videoId: `local:${Date.now()}:${index}`,
      title: file.name.replace(/\.[^.]+$/, ""),
      artist: "Local file",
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
  }

  function onEnded() {
    playing = false;
    playhead = 0;
  }

  function setVolume(event: Event) {
    volume = Number((event.currentTarget as HTMLInputElement).value);
    audio.volume = volume;
  }

  async function discoverRemote() {
    remoteBusy = true;
    remoteMessage = "";
    try {
      remoteDevices = await invoke<RemoteDevice[]>("discover_remote_devices");
      if (remoteDevices.length === 0) remoteMessage = "No Spitify phone found. Check Wi-Fi and make sure Desktop Remote is enabled on Android.";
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
      remoteMessage = `Connected to ${connection.name}.`;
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
    remoteMessage = "Disconnected from Android.";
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
      remoteMessage = `Queue synchronized (${remoteQueue.length} tracks).`;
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
      {#each ["Home", "Search", "Your Library", "Desktop Remote"] as item}
        <button class:active={page === item} class="nav-item" onclick={() => (page = item)}>
          {#if item === "Home"}
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z" /></svg>
          {:else if item === "Search"}
            <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10.8" cy="10.8" r="6.8" /><path d="m16 16 5 5" /></svg>
          {:else if item === "Your Library"}
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 5h16M4 12h16M4 19h16" /><path d="M7 5v14" /></svg>
          {:else}
            <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="18" height="13" rx="2" /><path d="M8 21h8M12 18v3M7 10h10M7 13h6" /></svg>
          {/if}
          <span>{item}</span>
        </button>
      {/each}
    </nav>

    <div class="sidebar-bottom">
      <div class="profile-mark">G</div>
      <div class="profile-copy"><strong>Spitify</strong><span>Spitify for Windows</span></div>
    </div>
  </aside>

  <main class="content">
    <header class="topbar">
      <div class="back-forward" aria-hidden="true"><span>‹</span><span>›</span></div>
      <form class="search-box" onsubmit={(event) => { event.preventDefault(); void search(); }}>
        <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10.8" cy="10.8" r="6.8" /><path d="m16 16 5 5" /></svg>
        <input id="main-search" bind:value={query} placeholder="What do you want to play?" aria-label="Search music" />
        <button type="submit" disabled={busy || !query.trim()}>{busy ? "Searching…" : "Search"}</button>
      </form>
      <button
        class="version"
        class:update-ready={Boolean(updateInfo?.updateAvailable)}
        onclick={() => {
          if (updateInfo?.updateAvailable) {
            void openReleaseUrl(updateInfo.downloadUrl || updateInfo.releaseUrl);
          } else {
            void checkForUpdates(false);
          }
        }}
        title={updateInfo?.updateAvailable ? `Update available: v${updateInfo.latestVersion}` : "Check for updates"}
      >
        {#if checkingUpdate}
          Checking…
        {:else if updateInfo?.updateAvailable}
          Update v{updateInfo.latestVersion}
        {:else}
          v{updateInfo?.currentVersion ?? "5.3.7"}
        {/if}
      </button>
    </header>

    <section class="page-scroll">
      {#if updateInfo?.updateAvailable}
        <div class="update-banner" role="status">
          <div>
            <strong>Update available: v{updateInfo.latestVersion}</strong>
            <span>You are running v{updateInfo.currentVersion}.</span>
          </div>
          <div class="update-actions">
            {#if updateInfo.downloadUrl}
              <button class="primary-button" onclick={() => openReleaseUrl(updateInfo!.downloadUrl!)}>Download .zip</button>
            {/if}
            <button class="text-button" onclick={() => openReleaseUrl(updateInfo!.releaseUrl)}>GitHub Releases</button>
          </div>
        </div>
      {/if}
      {#if page === "Home"}
        <div class="hero">
          <div class="hero-copy">
            <p class="eyebrow">YOUR MUSIC, AT YOUR DESK</p>
            <h1>Find your next<br />repeat.</h1>
            <p>Search YouTube Music or add audio from your PC to start listening.</p>
            <button class="primary-button" onclick={() => document.querySelector<HTMLInputElement>("#main-search")?.focus()}>Explore music</button>
          </div>
          <div class="hero-orbit"><div class="hero-disc"><div class="disc-center"></div></div></div>
        </div>

        <div class="section-heading">
          <div><p class="eyebrow">START HERE</p><h2>Listen your way</h2></div>
        </div>
        <div class="quick-grid">
          <button class="quick-card" onclick={() => (page = "Search")}>
            <span class="quick-icon">⌕</span><strong>Search music</strong><span>Find tracks and start playback</span>
          </button>
          <label class="quick-card file-card">
            <span class="quick-icon">＋</span><strong>Local library</strong><span>Add audio files from this PC</span>
            <input type="file" accept="audio/*" multiple onchange={chooseLocalFiles} />
          </label>
        </div>

        {#if results.length}
          <div class="section-heading"><div><p class="eyebrow">RECENT SEARCH</p><h2>Results</h2></div><button class="text-button" onclick={() => (page = "Search")}>See all</button></div>
          {@render TrackList(results, play)}
        {/if}
      {:else if page === "Search"}
        <div class="section-heading page-title"><div><p class="eyebrow">DISCOVER</p><h1>Search music</h1></div></div>
        {#if busy}
          <div class="empty-state"><div class="spinner"></div><p>Searching YouTube Music…</p></div>
        {:else if results.length}
          {@render TrackList(results, play)}
        {:else}
          <div class="empty-state"><div class="empty-note">⌕</div><h2>Search for a song or artist</h2><p>Results will appear here.</p></div>
        {/if}
      {:else if page === "Your Library"}
        <div class="section-heading page-title">
          <div><p class="eyebrow">ON THIS PC</p><h1>Your library</h1></div>
          <label class="primary-button file-button">Add audio files<input type="file" accept="audio/*" multiple onchange={chooseLocalFiles} /></label>
        </div>
        {#if library.length}
          {@render TrackList(library, play)}
        {:else}
          <div class="empty-state"><div class="empty-note">♫</div><h2>Your library starts here</h2><p>Add audio files stored on this PC.</p></div>
        {/if}
      {:else}
        <div class="section-heading page-title">
          <div><p class="eyebrow">SPITIFY CONNECT</p><h1>Desktop Remote</h1></div>
          {#if remoteConnection}
            <button class="text-button" onclick={disconnectRemote}>Disconnect</button>
          {/if}
        </div>
        <div class="remote-card">
          {#if remoteConnection && remoteStatus}
            <div class="remote-connected">
              <div class="remote-device-heading">
                <div><p class="eyebrow">CONNECTED DEVICE</p><h2>Spitify on Android</h2><span>{remoteConnection.address}</span></div>
                <button class="secondary-button" disabled={remoteBusy} onclick={syncRemoteQueue}>Sync queue</button>
              </div>
              <div class="remote-track">
                <div class="cover-placeholder">♫</div>
                <div class="track-copy"><strong>{remoteStatus.title || "Nothing playing"}</strong><span>{remoteStatus.artist || remoteStatus.album || "Start playback on Android"}</span></div>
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
              <div class="quick-icon"><svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="18" height="13" rx="2" /><path d="M8 21h8M12 18v3M7 10h10M7 13h6" /></svg></div>
              <h2>Connect to Spitify on your phone</h2>
              <p>Enable Desktop Remote in Android Settings while both devices are on the same Wi-Fi network.</p>
            </div>
            <button class="primary-button" disabled={remoteBusy} onclick={discoverRemote}>{remoteBusy ? "Searching…" : "Find Android device"}</button>
            {#if remoteDevices.length}
              <div class="device-list">
                {#each remoteDevices as device (device.address)}
                  <button class="device-row" disabled={remoteBusy} onclick={() => connectRemote(device.address)}>
                    <span><strong>{device.name}</strong><small>{device.address}</small></span><span class="row-play">Connect</span>
                  </button>
                {/each}
              </div>
            {/if}
            <form class="manual-connect" onsubmit={(event) => { event.preventDefault(); void connectRemote(); }}>
              <label for="remote-address">Or enter the Android IP address</label>
              <div><input id="remote-address" bind:value={remoteAddress} placeholder="192.168.1.25" autocomplete="off" /><button class="secondary-button" disabled={remoteBusy || !remoteAddress.trim()}>Connect</button></div>
            </form>
          {/if}
          {#if remoteMessage}<p class="remote-message" role="status">{remoteMessage}</p>{/if}
        </div>
        {#if remoteConnection}
          <div class="section-heading"><div><p class="eyebrow">ANDROID PLAYBACK</p><h2>Queue</h2></div><button class="text-button" disabled={remoteBusy} onclick={syncRemoteQueue}>Refresh</button></div>
          {#if remoteQueue.length}
            <div class="remote-queue">
              {#each remoteQueue as track, index (`${index}-${track.title}`)}
                <div class="remote-queue-row"><span>{String(index + 1).padStart(2, "0")}</span><div class="track-copy"><strong>{track.title}</strong><span>{track.artist}</span></div><small>{track.album || ""}</small></div>
              {/each}
            </div>
          {:else}
            <p class="remote-empty">No tracks are currently queued.</p>
          {/if}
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
        <strong title={current?.title ?? ""}>{current?.title ?? "Choose something to play"}</strong>
        <span>{current?.artist ?? "Spitify"}</span>
      </div>
    </div>
    <div class="player-controls">
      <div class="control-row">
        <button class="icon-button secondary-control" aria-label="Previous track" disabled>‹</button>
        <button class="play-button" aria-label={playing ? "Pause" : "Play"} onclick={togglePlayback}>{playing ? "Ⅱ" : "▶"}</button>
        <button class="icon-button secondary-control" aria-label="Next track" disabled>›</button>
      </div>
      <div class="seek-row">
        <span>{formatTime(playhead)}</span>
        <input aria-label="Seek" type="range" min="0" max={duration || 1} step="1" value={playhead} oninput={(event) => { playhead = Number((event.currentTarget as HTMLInputElement).value); if (audio) audio.currentTime = playhead; }} />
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

{#snippet TrackList(tracks: Track[], play: (track: Track) => void)}
  <div class="track-list">
    <div class="track-header"><span>#</span><span>Title</span><span>Album</span><span class="duration-heading">Action</span></div>
    {#each tracks as track, index (track.videoId)}
      <button class="track-row" onclick={() => play(track)}>
        <span class="track-number">{String(index + 1).padStart(2, "0")}</span>
        <span class="track-title">
          {#if track.artworkUrl}<img src={track.artworkUrl} alt="" />{:else}<span class="cover-placeholder small">♫</span>{/if}
          <span class="track-copy"><strong>{track.title}</strong><span>{track.artist}</span></span>
        </span>
        <span class="album-name">{track.album || (track.localUrl ? "Local file" : "YouTube Music")}</span>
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
  .window { height: 100vh; display: grid; grid-template-columns: 224px minmax(0, 1fr); grid-template-rows: minmax(0, 1fr) 92px; background: #111312; }
  .sidebar { grid-row: 1 / 3; background: #171a18; border-right: 1px solid #252a27; display: flex; flex-direction: column; padding: 26px 14px 18px; min-width: 0; }
  .brand { display: flex; align-items: center; gap: 12px; padding: 0 12px 34px; font-size: 22px; font-weight: 750; letter-spacing: -.5px; }
  .brand-mark { width: 25px; height: 25px; display: flex; align-items: center; justify-content: space-between; }
  .brand-mark span { width: 3px; border-radius: 6px; background: #2ed276; }
  .brand-mark span:nth-child(1), .brand-mark span:nth-child(5) { height: 9px; }
  .brand-mark span:nth-child(2), .brand-mark span:nth-child(4) { height: 17px; }
  .brand-mark span:nth-child(3) { height: 24px; }
  nav { display: grid; gap: 5px; }
  .nav-item { width: 100%; height: 48px; border: 0; border-radius: 12px; background: transparent; color: #9da69f; display: flex; align-items: center; gap: 14px; padding: 0 13px; text-align: left; cursor: pointer; font-size: 14px; font-weight: 600; }
  .nav-item svg, .search-box svg { width: 19px; height: 19px; fill: none; stroke: currentColor; stroke-width: 1.8; stroke-linecap: round; stroke-linejoin: round; }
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
  .version { margin-left: auto; font-size: 11px; color: #89928b; letter-spacing: .5px; border: 1px solid #2a312c; background: #191d1a; border-radius: 999px; padding: 6px 12px; cursor: pointer; }
  .version:hover { color: #e9eee9; border-color: #3b5745; }
  .version.update-ready { background: #2ed27622; color: #65e49a; border-color: #2ed27666; font-weight: 650; }
  .update-banner { margin-bottom: 18px; padding: 12px 16px; border-radius: 12px; background: #19261e; border: 1px solid #2f5c41; display: flex; align-items: center; justify-content: space-between; gap: 14px; }
  .update-banner strong { display: block; font-size: 13px; color: #e9eee9; }
  .update-banner span { font-size: 11px; color: #9eb3a5; }
  .update-actions { display: flex; align-items: center; gap: 12px; }
  .page-scroll { overflow: auto; padding: 28px 34px 36px; }
  .hero { min-height: 260px; border-radius: 20px; padding: 32px 38px; display: flex; align-items: center; justify-content: space-between; overflow: hidden; background: radial-gradient(ellipse at 75% 30%, #234f36 0%, #1c3326 25%, #1c2420 66%, #1b201d 100%); border: 1px solid #2a3a2f; }
  .hero-copy { position: relative; z-index: 1; }
  .eyebrow { margin: 0 0 10px; color: #66dd95; font-size: 10px; letter-spacing: 1.6px; font-weight: 750; }
  h1, h2, p { margin-top: 0; }
  .hero h1 { margin: 0; font-size: clamp(32px, 3.5vw, 48px); line-height: 1.02; letter-spacing: -1.7px; }
  .hero-copy > p:not(.eyebrow) { margin: 13px 0 21px; color: #b6c1b9; font-size: 13px; }
  .primary-button { display: inline-flex; align-items: center; justify-content: center; }
  .primary-button:hover, .search-box button:hover { background: #55e292; }
  .hero-orbit { width: 230px; height: 230px; margin-right: 45px; border-radius: 50%; display: grid; place-items: center; background: #6bed9c12; box-shadow: 0 0 0 24px #6bed9c0b, 0 0 0 50px #6bed9c08; }
  .hero-disc { width: 165px; height: 165px; border-radius: 50%; background: repeating-radial-gradient(circle, #151b17 0 2px, #202c24 3px 4px); display: grid; place-items: center; box-shadow: 0 24px 60px #0008; }
  .disc-center { width: 48px; height: 48px; border-radius: 50%; background: linear-gradient(135deg, #39d97d, #157443); border: 8px solid #222b25; }
  .section-heading { display: flex; justify-content: space-between; align-items: end; margin: 30px 0 13px; }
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
  .remote-card { max-width: 820px; padding: 24px; border: 1px solid #2a3a2f; border-radius: 18px; background: linear-gradient(145deg, #1d2720, #171b18 72%); }
  .remote-intro { display: grid; justify-items: start; gap: 12px; margin-bottom: 20px; }
  .remote-intro .quick-icon { width: 48px; height: 48px; }
  .remote-intro .quick-icon svg { width: 24px; height: 24px; fill: none; stroke: currentColor; stroke-width: 1.8; stroke-linecap: round; stroke-linejoin: round; }
  .remote-intro h2, .remote-device-heading h2 { margin: 0; font-size: 19px; }
  .remote-intro p { max-width: 540px; margin: 0; color: #9da69f; font-size: 12px; line-height: 1.6; }
  .remote-card > .primary-button { min-height: 38px; }
  .secondary-button { min-height: 36px; border: 1px solid #34463a; border-radius: 9px; padding: 0 14px; background: #222c25; color: #b9dfc6; font-size: 12px; font-weight: 650; cursor: pointer; }
  .secondary-button:hover { border-color: #4a9367; background: #29382e; }
  .secondary-button:disabled { opacity: .55; cursor: default; }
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
  .remote-message { margin: 16px 0 0; color: #b7c8bb; font-size: 11px; }
  .remote-device-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
  .remote-device-heading .eyebrow { margin-bottom: 6px; }
  .remote-device-heading span { display: inline-block; margin-top: 6px; color: #87938a; font-size: 11px; }
  .remote-track { display: flex; align-items: center; gap: 13px; margin: 27px 0 18px; padding: 15px; border-radius: 12px; background: #111613; }
  .remote-track .track-copy { flex: 1; }
  .remote-controls { display: flex; justify-content: center; align-items: center; gap: 20px; }
  .remote-controls .icon-button { width: 38px; height: 38px; border-radius: 50%; font-size: 26px; }
  .remote-controls .icon-button:hover { color: #f2f5f2; background: #28332b; }
  .remote-controls .play-button { width: 42px; height: 42px; }
  .remote-seek { display: grid; grid-template-columns: 38px 1fr 38px; gap: 10px; align-items: center; margin-top: 16px; color: #87918a; font-size: 10px; font-variant-numeric: tabular-nums; }
  .remote-volume { display: grid; grid-template-columns: 55px minmax(100px, 240px) 42px; justify-content: center; gap: 12px; align-items: center; margin-top: 15px; }
  .remote-volume > span:last-child { color: #9da69f; font-size: 10px; text-align: right; }
  .remote-queue { max-width: 820px; }
  .remote-queue-row { min-height: 54px; display: grid; grid-template-columns: 34px minmax(160px, 1fr) minmax(100px, .7fr); gap: 12px; align-items: center; padding: 7px 12px; border-bottom: 1px solid #252c28; color: #818c84; font-size: 11px; }
  .remote-queue-row .track-copy { color: #f2f5f2; }
  .remote-queue-row > small { overflow: hidden; color: #929c94; text-overflow: ellipsis; white-space: nowrap; }
  .remote-empty { color: #929c94; font-size: 12px; }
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
    .sidebar { padding-inline: 9px; }
    .content { min-width: 0; }
    .page-scroll { padding-inline: 22px; }
    .hero-orbit { margin-right: 0; transform: scale(.8); }
    .track-header, .track-row { grid-template-columns: 30px minmax(180px, 1.5fr) minmax(90px, 1fr) 30px; gap: 7px; }
  }
  @media (max-width: 760px) {
    .window { grid-template-columns: 70px minmax(0, 1fr); }
    .brand { padding-inline: 8px; }
    .brand > span, .nav-item span, .profile-copy { display: none; }
    .nav-item { justify-content: center; padding: 0; }
    .sidebar-bottom { justify-content: center; padding-inline: 0; }
    .topbar { gap: 10px; padding-inline: 14px; }
    .search-box { width: 100%; }
    .back-forward, .version { display: none; }
    .hero { min-height: 220px; padding: 24px; }
    .hero-orbit { display: none; }
    .quick-grid { grid-template-columns: 1fr; }
    .player-bar { grid-template-columns: minmax(120px, 1fr) minmax(180px, 1.2fr); gap: 10px; padding-inline: 10px; }
    .player-volume { display: none; }
    .remote-card { padding: 17px; }
    .remote-device-heading { align-items: start; }
    .remote-device-heading .secondary-button { flex: 0 0 auto; }
    .album-name, .track-header span:nth-child(3) { display: none; }
    .track-header, .track-row { grid-template-columns: 26px minmax(130px, 1fr) 30px; }
  }
</style>
