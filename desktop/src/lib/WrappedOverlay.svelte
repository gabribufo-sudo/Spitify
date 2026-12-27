<script lang="ts">
  import { onDestroy, onMount } from "svelte";
  import {
    artistInitials,
    buildDesktopWrappedState,
    drawChromeHeart3D,
    drawFloatingCube3D,
    drawFoilTearBurst,
    drawIridescentDice3D,
    drawIridescentPadlock3D,
    drawMetallicCherries3D,
    drawStageSpotlights,
    drawThermalBackdropAndParticles,
    drawThermalGlobe3D,
    exportWrappedPosterPng,
    formatItalianNumber,
    monogramGradientFor,
    syncCanvasHiDpi,
    WRAPPED_COLORS,
    type WrappedAlbumStat,
    type WrappedArtistStat,
    type WrappedTrackStat,
  } from "./wrappedVisuals3D";
  import { DesktopWrappedSfx } from "./wrappedSfx";

  const sfx = new DesktopWrappedSfx();
  let lastRipTickAt = 0;

  export type { WrappedAlbumStat, WrappedArtistStat, WrappedTrackStat };

  let {
    totalMinutes = 0,
    topTracks = [],
    topArtists = [],
    topAlbums = [],
    firstTrack = null,
    listeningHours = [],
    wrappedOpensCount = 1,
    userDisplayName = "",
    currentTrack = null,
    isPlaying = false,
    isMuted = false,
    onClose,
    onCreateParty,
    onPlayTrack,
    onPlayTopPlaylist,
    onToggleMute,
    onTogglePlayPause,
  }: {
    totalMinutes: number;
    topTracks: WrappedTrackStat[];
    topArtists: WrappedArtistStat[];
    topAlbums?: WrappedAlbumStat[];
    firstTrack?: WrappedTrackStat | null;
    listeningHours?: number[];
    wrappedOpensCount?: number;
    userDisplayName?: string;
    currentTrack?: { title: string; artist: string } | null;
    isPlaying?: boolean;
    isMuted?: boolean;
    onClose: () => void;
    onCreateParty: () => void;
    onPlayTrack: (track: WrappedTrackStat) => void;
    onPlayTopPlaylist?: (tracks: WrappedTrackStat[]) => void;
    onToggleMute?: () => void;
    onTogglePlayPause?: () => void;
  } = $props();

  const currentYear = new Date().getFullYear();
  const WATCHED_KEY = `spitify.desktop.wrappedWatched.${currentYear}`;
  const SLIDE_COUNT = 13;
  const SHAREABLE_SLIDES = new Set([1, 3, 4, 5, 6, 8, 9, 10, 11]);

  let currentIndex = $state(0);
  let isManuallyPaused = $state(false);
  let isHolding = $state(false);
  let showReplayHub = $state(typeof localStorage !== "undefined" && localStorage.getItem(WATCHED_KEY) === "1");
  let progress = $state(0);
  let shareNotice = $state("");

  // Continuous 120Hz animation clocks
  let continuousPhase = $state(0);
  let warpPhase = $state(0);
  let beatPulse = $state(0.35);
  let rollOpenCount = $state(1);
  let rollMinutes = $state(0);

  // Per-slide interactive states
  let songSubView = $state<0 | 1>(1);
  let albumCursor = $state(0);
  let albumInitDone = $state(false);
  let habitatPanPx = $state(0);
  let habitatDragging = false;
  let habitatDragLastX = 0;

  let foilOpened = $state(false);
  let foilTearProgress = $state(0);
  let foilBurstProgress = $state(0);
  let foilDragStartY = 0;
  let foilDragging = false;
  let artistCursor = $state(0);
  let artistFlipped = $state(false);

  // Track broken image URLs to guarantee fallback to gradient monogram
  let failedArtUrls = $state<Record<string, boolean>>({});

  // Canvas refs
  let bgCanvas: HTMLCanvasElement | undefined = $state();
  let introGlobeCanvas: HTMLCanvasElement | undefined = $state();
  let diceCanvas: HTMLCanvasElement | undefined = $state();
  let heartCanvas: HTMLCanvasElement | undefined = $state();
  let padlockCanvas: HTMLCanvasElement | undefined = $state();
  let cubeStatusCanvas: HTMLCanvasElement | undefined = $state();
  let cherriesCanvas: HTMLCanvasElement | undefined = $state();
  let habitatSpotlightCanvas: HTMLCanvasElement | undefined = $state();
  let foilBurstCanvas: HTMLCanvasElement | undefined = $state();
  let stageCube1Canvas: HTMLCanvasElement | undefined = $state();
  let stageCube2Canvas: HTMLCanvasElement | undefined = $state();
  let stageHeartCanvas: HTMLCanvasElement | undefined = $state();
  let affinityGlobeCanvas: HTMLCanvasElement | undefined = $state();

  const wState = $derived(
    buildDesktopWrappedState({
      totalMinutes,
      topTracks,
      topArtists,
      topAlbums,
      firstTrack,
      listeningHours,
      wrappedOpensCount,
      userDisplayName,
    }),
  );

  $effect(() => {
    if (!albumInitDone && wState.albumStories.length > 0) {
      albumCursor = Math.max(0, wState.albumStories.length - 1);
      albumInitDone = true;
    }
  });

  const descendingArtists = $derived([...wState.artistCards].reverse());
  const slideDurationMs = $derived(
    currentIndex === 4 || currentIndex === 7 || currentIndex === 8
      ? 10500
      : currentIndex === 11
        ? 14000
        : 7500,
  );

  function goToSlide(target: number) {
    showReplayHub = false;
    if (target >= 11 && typeof localStorage !== "undefined") localStorage.setItem(WATCHED_KEY, "1");
    const next = Math.max(0, Math.min(SLIDE_COUNT - 1, target));
    if (next !== currentIndex) {
      currentIndex = next;
      progress = 0;
    }
  }

  function markArtError(url: string) {
    failedArtUrls = { ...failedArtUrls, [url]: true };
  }

  function canRenderImg(url?: string | null): url is string {
    return Boolean(url && !failedArtUrls[url]);
  }

  function cardAccentColor(rank: number): string {
    switch (rank) {
      case 1:
        return WRAPPED_COLORS.yellow;
      case 2:
        return WRAPPED_COLORS.pink;
      case 3:
        return WRAPPED_COLORS.cyan;
      case 4:
        return WRAPPED_COLORS.violet;
      default:
        return WRAPPED_COLORS.lime;
    }
  }

  async function handleShare() {
    shareNotice = "Creazione poster PNG…";
    try {
      const msg = await exportWrappedPosterPng(wState);
      shareNotice = msg;
    } catch {
      shareNotice = `Spitify Wrapped ${currentYear} — ${formatItalianNumber(wState.minutes)} minuti`;
    }
    window.setTimeout(() => (shareNotice = ""), 3200);
  }

  function onKeyDown(e: KeyboardEvent) {
    if (e.key === "Escape") {
      onClose();
    } else if (e.key === "ArrowRight" || e.key === "ArrowDown") {
      e.preventDefault();
      goToSlide(currentIndex + 1);
    } else if (e.key === "ArrowLeft" || e.key === "ArrowUp") {
      e.preventDefault();
      goToSlide(currentIndex - 1);
    } else if (e.key === " " && (e.target as HTMLElement | null)?.tagName !== "BUTTON") {
      e.preventDefault();
      isManuallyPaused = !isManuallyPaused;
      onTogglePlayPause?.();
    }
  }

  let rafId: number | null = null;
  let lastFrameTs = 0;
  let totalElapsed = 0;
  let slideElapsedMs = 0;
  let lastRenderedSlide = -1;

  onMount(() => {
    if (wState.tracks.length > 0 && !isPlaying) {
      onPlayTrack(wState.tracks[0]);
    }
    window.addEventListener("keydown", onKeyDown);

    const tick = (now: number) => {
      const dt = lastFrameTs === 0 ? 0.016 : Math.max(0, Math.min(0.05, (now - lastFrameTs) / 1000));
      lastFrameTs = now;
      totalElapsed += dt;

      const phase = (totalElapsed * ((2 * Math.PI) / 8.5)) % (2 * Math.PI);
      const warp = (totalElapsed / 2.0) % 1;
      const beat = isPlaying
        ? 0.5 + 0.5 * Math.sin(totalElapsed * 2 * Math.PI * 1.92)
        : 0.22 + 0.14 * (0.5 + 0.5 * Math.sin(totalElapsed * 1.5));

      continuousPhase = phase;
      warpPhase = warp;
      beatPulse = beat;

      // Roll-up counters on Slides 0 & 2
      if (currentIndex === 0) {
        rollOpenCount += (wState.wrappedOpensCount - rollOpenCount) * Math.min(1, dt * 4.5);
      } else {
        rollOpenCount = wState.wrappedOpensCount;
      }
      if (currentIndex === 2) {
        rollMinutes += (wState.minutes - rollMinutes) * Math.min(1, dt * 4.0);
      } else {
        rollMinutes = 0;
      }

      if (foilOpened && foilBurstProgress < 1) {
        foilBurstProgress = Math.min(1, foilBurstProgress + dt * 1.15);
      }

      // Story timer progression + contextual slide soundtrack switch
      if (lastRenderedSlide !== currentIndex) {
        lastRenderedSlide = currentIndex;
        slideElapsedMs = 0;
        progress = 0;
        sfx.muted = isMuted;
        const tracks = wState.tracks;
        const firstT = wState.firstTrack;
        const top1 = tracks[0] ?? firstT;
        const top2 = tracks[1] ?? top1;
        const top3 = tracks[2] ?? top2;
        const topAlb = wState.albumStories[0];
        const albumLead = topAlb
          ? tracks.find((t) => t.album.toLowerCase() === topAlb.album.toLowerCase())
            ?? tracks.find((t) => t.artist.toLowerCase() === topAlb.artist.toLowerCase())
            ?? top2
          : top2;
        const art1 = wState.artistCards[0];
        const art1Lead = art1 ? (tracks.find((t) => t.artist.toLowerCase() === art1.name.toLowerCase()) ?? top1) : top1;
        const art2 = wState.artistCards[1];
        const art2Lead = art2 ? (tracks.find((t) => t.artist.toLowerCase() === art2.name.toLowerCase()) ?? top2) : top3;
        const slideTrack =
          currentIndex === 1 ? firstT ?? top1
          : currentIndex === 2 ? top2
          : currentIndex === 3 ? top3
          : currentIndex === 4 ? top1
          : currentIndex === 5 ? albumLead
          : currentIndex === 6 ? top2
          : currentIndex === 7 ? art2Lead
          : currentIndex === 8 ? art1Lead
          : currentIndex === 9 ? top3
          : currentIndex === 10 ? art1Lead
          : top1;
        if (slideTrack) {
          const same = currentTrack &&
            currentTrack.title.toLowerCase() === slideTrack.title.toLowerCase() &&
            currentTrack.artist.toLowerCase() === slideTrack.artist.toLowerCase();
          if (!same) onPlayTrack(slideTrack);
        }
        if (currentIndex === 0) sfx.playOpenChime();
        else if (currentIndex === 4) sfx.playSpotlightZoom();
        else if (currentIndex === 9) sfx.playWarpRiser();
        else if (currentIndex === 5) sfx.playPaperWhoosh();
      }
      if (!isManuallyPaused && !isHolding) {
        if (currentIndex >= SLIDE_COUNT - 1) {
          progress = Math.min(1, progress + (dt * 1000) / 2600);
        } else {
          slideElapsedMs += dt * 1000;
          progress = Math.min(1, slideElapsedMs / slideDurationMs);
          if (slideElapsedMs >= slideDurationMs) {
            currentIndex = Math.min(SLIDE_COUNT - 1, currentIndex + 1);
            slideElapsedMs = 0;
            progress = 0;
          }
        }
      }

      // Render active high-DPI canvases directly
      if (bgCanvas) {
        const s = syncCanvasHiDpi(bgCanvas);
        if (s) drawThermalBackdropAndParticles(s.ctx, s.w, s.h, phase, beat, warp, currentIndex);
      }
      if (currentIndex === 0 && introGlobeCanvas) {
        const s = syncCanvasHiDpi(introGlobeCanvas);
        if (s) drawThermalGlobe3D(s.ctx, s.w, s.h, phase);
      }
      if (currentIndex === 3) {
        if (diceCanvas) {
          const s = syncCanvasHiDpi(diceCanvas);
          if (s) drawIridescentDice3D(s.ctx, s.w, s.h, phase);
        }
        if (heartCanvas) {
          const s = syncCanvasHiDpi(heartCanvas);
          if (s) drawChromeHeart3D(s.ctx, s.w, s.h, phase);
        }
        if (padlockCanvas) {
          const s = syncCanvasHiDpi(padlockCanvas);
          if (s) drawIridescentPadlock3D(s.ctx, s.w, s.h, phase);
        }
        if (cubeStatusCanvas) {
          const s = syncCanvasHiDpi(cubeStatusCanvas);
          if (s) drawFloatingCube3D(s.ctx, s.w, s.h, phase, 1);
        }
        if (cherriesCanvas) {
          const s = syncCanvasHiDpi(cherriesCanvas);
          if (s) drawMetallicCherries3D(s.ctx, s.w, s.h, phase);
        }
      }
      if (currentIndex === 6 && habitatSpotlightCanvas) {
        const s = syncCanvasHiDpi(habitatSpotlightCanvas);
        if (s) drawStageSpotlights(s.ctx, s.w, s.h, phase + habitatPanPx * 0.004, beat);
      }
      if (currentIndex === 7 && foilOpened && foilBurstProgress < 1 && foilBurstCanvas) {
        const s = syncCanvasHiDpi(foilBurstCanvas);
        if (s) drawFoilTearBurst(s.ctx, s.w, s.h, foilBurstProgress);
      }
      if (currentIndex === 8) {
        if (stageCube1Canvas) {
          const s = syncCanvasHiDpi(stageCube1Canvas);
          if (s) drawFloatingCube3D(s.ctx, s.w, s.h, phase, 0);
        }
        if (stageCube2Canvas) {
          const s = syncCanvasHiDpi(stageCube2Canvas);
          if (s) drawFloatingCube3D(s.ctx, s.w, s.h, phase + 1.4, 1);
        }
        if (stageHeartCanvas) {
          const s = syncCanvasHiDpi(stageHeartCanvas);
          if (s) drawChromeHeart3D(s.ctx, s.w, s.h, phase);
        }
      }
      if (currentIndex === 9 && affinityGlobeCanvas) {
        const s = syncCanvasHiDpi(affinityGlobeCanvas);
        if (s) drawThermalGlobe3D(s.ctx, s.w, s.h, phase * 0.75);
      }

      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);
  });

  onDestroy(() => {
    sfx.dispose();
    window.removeEventListener("keydown", onKeyDown);
    if (rafId !== null) cancelAnimationFrame(rafId);
  });

  function handleBackgroundClick(e: MouseEvent) {
    const target = e.target as HTMLElement | null;
    if (target?.closest("button, a, [data-interactive='true']")) return;
    const rect = (e.currentTarget as HTMLElement).getBoundingClientRect();
    const relX = (e.clientX - rect.left) / Math.max(1, rect.width);
    if (relX < 0.24 && currentIndex > 0) {
      goToSlide(currentIndex - 1);
    } else if (relX > 0.76 && currentIndex < SLIDE_COUNT - 1) {
      goToSlide(currentIndex + 1);
    }
  }
</script>

{#snippet spitifyEmblem(sizePx: number, thermal: boolean, solidColor?: string)}
  {@const strokeCol = thermal ? "url(#spitifyThermalGrad)" : (solidColor ?? "#FFFFFF")}
  <svg width={sizePx} height={sizePx} viewBox="0 0 100 100" aria-hidden="true" style="flex-shrink: 0; display: block;">
    {#if thermal}
      <defs>
        <linearGradient id="spitifyThermalGrad" x1="0" y1="0" x2="100" y2="100" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#00E5FF" />
          <stop offset="28%" stop-color="#E06D7A" />
          <stop offset="56%" stop-color="#FFD166" />
          <stop offset="80%" stop-color="#FFD23F" />
          <stop offset="100%" stop-color="#FF2E93" />
        </linearGradient>
      </defs>
    {/if}
    <line x1="18" y1="38" x2="18" y2="62" stroke={strokeCol} stroke-width="8.8" stroke-linecap="round" />
    <line x1="34" y1="23" x2="34" y2="77" stroke={strokeCol} stroke-width="8.8" stroke-linecap="round" />
    <line x1="50" y1="8" x2="50" y2="92" stroke={strokeCol} stroke-width="8.8" stroke-linecap="round" />
    <line x1="66" y1="23" x2="66" y2="77" stroke={strokeCol} stroke-width="8.8" stroke-linecap="round" />
    <line x1="82" y1="38" x2="82" y2="62" stroke={strokeCol} stroke-width="8.8" stroke-linecap="round" />
  </svg>
{/snippet}

{#snippet artworkOrMonogram(url: string | null | undefined, label: string, round: boolean)}
  {@const safeLabel = label.trim() || "Spitify"}
  {@const grad = monogramGradientFor(safeLabel)}
  {#if canRenderImg(url)}
    <img
      src={url}
      alt={safeLabel}
      style="width: 100%; height: 100%; object-fit: cover; display: block; border-radius: {round ? '50%' : 'inherit'};"
      onerror={() => markArtError(url)}
    />
  {:else}
    <div
      style="
        width: 100%;
        height: 100%;
        display: grid;
        place-items: center;
        background: linear-gradient(135deg, {grad[0]}, {grad[1]});
        color: #fff;
        font-weight: 900;
        font-size: 24px;
        letter-spacing: 0.04em;
        border-radius: {round ? '50%' : 'inherit'};
      "
    >
      {artistInitials(safeLabel)}
    </div>
  {/if}
{/snippet}

<div
  class="wrapped-root"
  role="dialog"
  tabindex="-1"
  aria-label="Spitify Wrapped {currentYear}"
  onclick={handleBackgroundClick}
  onkeydown={(e) => {
    e.stopPropagation();
    onKeyDown(e);
  }}
  onpointerdown={(e) => {
    const t = e.target as HTMLElement | null;
    if (!t?.closest("button, [data-interactive='true']")) isHolding = true;
  }}
  onpointerup={() => (isHolding = false)}
  onpointercancel={() => (isHolding = false)}
>
  <!-- Continuous 120fps thermal wave + film grain + particles + spotlights/warp canvas -->
  <canvas bind:this={bgCanvas} class="wrapped-bg-canvas"></canvas>

  <!-- TOP HUD: Close | Spitify live pill | Mute -->
  <header class="wrapped-top-hud">
    <button
      class="wrapped-circle-glass"
      onclick={onClose}
      aria-label="Chiudi Wrapped"
      title="Chiudi Wrapped"
    >
      ←
    </button>

    <div class="wrapped-glass-pill wrapped-live-pill">
      {@render spitifyEmblem(18, !currentTrack, "#FFFFFF")}
      {#if currentTrack}
        <span class="wrapped-eq-bars" aria-hidden="true">
          {#each [0, 1, 2] as barIdx}
            {@const factor = isPlaying && !isMuted
              ? 0.3 + 0.7 * ((Math.sin(continuousPhase * 3.8 + barIdx * 1.45) + 1) * 0.5)
              : 0.28}
            <span class="wrapped-eq-bar" style="height: {Math.round(factor * 13)}px;"></span>
          {/each}
        </span>
        <span class="wrapped-live-text">{currentTrack.title} • {currentTrack.artist}</span>
      {:else}
        <span class="wrapped-live-text" style="font-weight: 900;">Spitify</span>
      {/if}
    </div>

    <button
      class="wrapped-circle-glass"
      onclick={() => onToggleMute?.()}
      aria-label={isMuted ? "Riattiva audio" : "Silenzia audio"}
      title={isMuted ? "Riattiva audio" : "Silenzia audio"}
    >
      {isMuted ? "🔇" : "🔊"}
    </button>
  </header>

  <!-- RIGHT FLOATING VERTICAL 3 BUTTONS (Prev, Next, Pause/Play) -->
  <aside class="wrapped-right-hud" aria-label="Controlli storia">
    <button
      class="wrapped-circle-glass wrapped-circle-sm"
      disabled={currentIndex === 0}
      onclick={() => goToSlide(currentIndex - 1)}
      aria-label="Slide precedente"
      title="Slide precedente"
    >
      ▲
    </button>
    <button
      class="wrapped-circle-glass wrapped-circle-sm"
      disabled={currentIndex >= SLIDE_COUNT - 1}
      onclick={() => goToSlide(currentIndex + 1)}
      aria-label="Slide successiva"
      title="Slide successiva"
    >
      ▼
    </button>
    <button
      class="wrapped-circle-glass wrapped-circle-sm"
      onclick={() => {
        isManuallyPaused = !isManuallyPaused;
        onTogglePlayPause?.();
      }}
      aria-label={isManuallyPaused ? "Riprendi" : "Pausa"}
      title={isManuallyPaused ? "Riprendi" : "Pausa"}
    >
      {isManuallyPaused ? "▶" : "❚❚"}
    </button>
  </aside>

  <!-- MAIN 12-SLIDE (+ PARTY) 3D STAGE -->
  {#if showReplayHub}
    <section class="wrapped-replay-hub" style="position:relative;z-index:6;flex:1;display:flex;flex-direction:column;gap:18px;padding:74px 28px 24px;max-width:1080px;width:100%;margin:0 auto;overflow-y:auto;">
      <div style="text-align:center;">
        <h1 style="margin:0;font-size:28px;font-weight:900;">Rivivi il tuo Wrapped {currentYear}</h1>
      </div>
      <div style="display:grid;grid-template-columns:minmax(260px,0.9fr) 1.35fr;gap:20px;align-items:start;flex:1;">
        <button class="wrapped-poster-card" style="text-align:left;cursor:pointer;border:1px solid rgba(255,255,255,0.28);background:rgba(16,18,28,0.68);backdrop-filter:blur(24px);border-radius:26px;padding:18px;color:#fff;" onclick={() => goToSlide(11)}>
          <div style="font-size:12px;font-weight:900;color:#00E5FF;margin-bottom:10px;">Il tuo riepilogo</div>
          <div style="height:180px;border-radius:16px;overflow:hidden;background:linear-gradient(135deg,#7C3AED,#FF2E93,#00E5FF);display:flex;align-items:flex-end;position:relative;margin-bottom:12px;">
            {#if wState.topArtistArtworkUrl}<img src={wState.topArtistArtworkUrl} alt="" style="position:absolute;inset:0;width:100%;height:100%;object-fit:cover;" />{/if}
            <div style="position:relative;z-index:1;width:100%;padding:14px;background:linear-gradient(transparent,rgba(9,11,18,0.88));">
              <div style="font-size:20px;font-weight:900;">{wState.artistCards[0]?.name ?? "Spitify"}</div>
              <div style="font-size:12px;opacity:0.85;">{formatItalianNumber(wState.minutes)} min • {wState.topGenre}</div>
            </div>
          </div>
          <div style="display:flex;justify-content:space-between;align-items:center;font-size:11px;font-weight:900;opacity:0.82;">
            <span>SPITIFY {currentYear}</span>
            <span style="background:#fff;color:#000;padding:5px 12px;border-radius:99px;">Apri</span>
          </div>
        </button>
        <div style="display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px;">
          {#each [[0,"Intro & Globo"],[1,"Primo brano"],[2,"Minuti & Generi"],[3,"Status musicale"],[4,"Top 5 Brani"],[5,"Mazzo Album"],[6,"Habitat musicale"],[7,"Bustina Artisti"],[8,"Artista #1"],[10,"Macchina del tempo"],[11,"Il tuo poster"],[12,"Wrapped Party"]] as [idx, lbl]}
            <button style="text-align:left;cursor:pointer;padding:14px 16px;border-radius:18px;border:1px solid rgba(255,255,255,0.2);background:rgba(255,255,255,0.08);backdrop-filter:blur(18px);color:#fff;font-weight:800;display:flex;justify-content:space-between;align-items:center;" onclick={() => goToSlide(Number(idx))}>
              <span>{lbl}</span>
              <span style="opacity:0.7;">▶</span>
            </button>
          {/each}
        </div>
      </div>
      <button style="width:100%;height:50px;border:0;border-radius:999px;background:#fff;color:#000;font-weight:900;font-size:15px;cursor:pointer;" onclick={() => { showReplayHub = false; currentIndex = 0; progress = 0; }}>
        ▶ Riproduci di nuovo
      </button>
    </section>
  {:else}
  <main class="wrapped-stage">
    {#if currentIndex === 0}
      <!-- SLIDE 0: Intro + 3D Rotating Thermal Globe + Real Spitify Open Counter -->
      <section class="wrapped-slide">
        <p class="wrapped-greeting">
          {wState.userDisplayName ? `Allaccia le cinture, ${wState.userDisplayName}` : "Allaccia le cinture"}
        </p>
        <div class="wrapped-globe-stack">
          <canvas bind:this={introGlobeCanvas} class="wrapped-globe-canvas"></canvas>
          <div class="wrapped-glass-card wrapped-counter-pill">
            {formatItalianNumber(Math.max(1, Math.round(rollOpenCount)))}
          </div>
        </div>
        <p class="wrapped-subcopy">
          {wState.wrappedOpensCount === 1
            ? "persona ha aperto il suo Wrapped su Spitify.\nOra tocca a te."
            : "persone hanno aperto il loro Wrapped su Spitify.\nOra tocca a te."}
        </p>
      </section>

    {:else if currentIndex === 1}
      <!-- SLIDE 1: Partiamo dall'inizio -> Primo brano reale 2026 -->
      <section class="wrapped-slide">
        <p class="wrapped-soft-title">Partiamo dall'inizio</p>
        <h2 class="wrapped-lime-subtitle">All'inizio del tuo {currentYear}</h2>

        <div
          class="wrapped-first-stack"
          data-interactive="true"
          role="button"
          tabindex="0"
          onclick={() => wState.firstTrack && onPlayTrack(wState.firstTrack)}
          onkeydown={(e) => e.key === "Enter" && wState.firstTrack && onPlayTrack(wState.firstTrack)}
        >
          <div
            class="wrapped-art-card wrapped-art-back"
            style="transform: translate(-32px, {-6 + Math.sin(continuousPhase) * 5}px) rotate({-7 + Math.sin(continuousPhase) * 2.5}deg);"
          >
            {@render artworkOrMonogram(wState.firstTrack?.artworkUrl, wState.firstTrack?.artist ?? "Spitify", false)}
          </div>
          <div
            class="wrapped-art-card wrapped-art-front"
            style="transform: translate(30px, {8 - Math.sin(continuousPhase) * 6}px) rotate({4.5 - Math.sin(continuousPhase) * 2.2}deg);"
          >
            {@render artworkOrMonogram(wState.firstTrack?.artworkUrl, wState.firstTrack?.title ?? "Spitify", false)}
          </div>
        </div>

        <p class="wrapped-orange-label">{wState.firstTrackDateLabel}</p>
        <p class="wrapped-muted-label">Il tuo primo brano del {currentYear}</p>
        <h1 class="wrapped-hero-track">
          {wState.firstTrack ? `${wState.firstTrack.title} di ${wState.firstTrack.artist}` : "Nessun ascolto ancora registrato"}
        </h1>
      </section>

    {:else if currentIndex === 2}
      <!-- SLIDE 2: Minuti Ascoltati & Top 5 Generi cliccabili -->
      <section class="wrapped-slide wrapped-scroll-col">
        <p class="wrapped-lime-label">Hai ascoltato un sacco di musica quest'anno</p>
        <div class="wrapped-big-num">{formatItalianNumber(rollMinutes)}</div>
        <p class="wrapped-sub-metric">minuti ascoltati  •  {wState.distinctGenresCount} stili esplorati</p>

        <h3 class="wrapped-section-title">I tuoi generi più ascoltati</h3>
        <div class="wrapped-list-stack">
          {#each wState.topGenres as row}
            <button
              class="wrapped-glass-card wrapped-list-row"
              style="background: {row.rank === 1 ? 'rgba(26, 30, 46, 0.72)' : 'rgba(14, 16, 24, 0.56)'};"
              onclick={() => row.sampleTrack && onPlayTrack(row.sampleTrack)}
            >
              <span class="wrapped-row-rank" style="color: {row.rank === 1 ? '#fff' : WRAPPED_COLORS.orange};">{row.rank}</span>
              <div class="wrapped-row-meta">
                <div class="wrapped-row-title" style="color: {row.rank === 1 ? '#fff' : WRAPPED_COLORS.orange};">{row.name}</div>
                {#if row.rank === 1}
                  <div class="wrapped-row-sub">Tocca per ascoltare</div>
                {/if}
              </div>
              <span style="color: {row.rank === 1 ? WRAPPED_COLORS.lime : WRAPPED_COLORS.orange}; font-weight: 900;">▶</span>
            </button>
          {/each}
        </div>
      </section>

    {:else if currentIndex === 3}
      <!-- SLIDE 3: Status Musicale 3D (Heart, Cherries, Dice, Padlock, Cubes) -->
      <section class="wrapped-slide">
        <p class="wrapped-soft-title">Tra te e la tua musica c'è intesa</p>
        <p class="wrapped-cyan-eyebrow">IL TUO STATUS MUSICALE</p>
        <h1 class="wrapped-status-headline">{wState.statusHeadline}</h1>

        <div class="wrapped-status-3d-stage">
          <canvas
            bind:this={diceCanvas}
            class="wrapped-obj-canvas"
            style="left: 16px; top: 4px; width: 68px; height: 68px; transform: translateY({Math.sin(continuousPhase) * 9}px);"
          ></canvas>
          <canvas
            bind:this={heartCanvas}
            class="wrapped-obj-canvas"
            style="right: 16px; top: 2px; width: 72px; height: 72px; transform: translateY({-Math.sin(continuousPhase) * 10}px);"
          ></canvas>
          <canvas
            bind:this={padlockCanvas}
            class="wrapped-obj-canvas"
            style="left: 24px; bottom: 10px; width: 60px; height: 60px; transform: translateY({-Math.sin(continuousPhase + 0.8) * 8}px);"
          ></canvas>
          <canvas
            bind:this={cubeStatusCanvas}
            class="wrapped-obj-canvas"
            style="right: 24px; bottom: 12px; width: 52px; height: 52px; transform: translateY({Math.sin(continuousPhase + 1.2) * 9}px);"
          ></canvas>
          <canvas
            bind:this={cherriesCanvas}
            class="wrapped-cherries-canvas"
            style="transform: translateY({Math.sin(continuousPhase) * 6}px) scale({1 + Math.sin(continuousPhase * 1.4) * 0.025});"
          ></canvas>
        </div>

        <div class="wrapped-glass-card wrapped-summary-box">
          {wState.statusSummary}
        </div>
      </section>

    {:else if currentIndex === 4}
      <!-- SLIDE 4: Mosaico Brani + #1 + Top 5 + Playlist 2026 -->
      <section class="wrapped-slide wrapped-scroll-col">
        <p class="wrapped-lime-label">{wState.distinctTracksCount} brani ti hanno tenuto compagnia</p>

        <div class="wrapped-seg-tabs" data-interactive="true">
          <button
            class="wrapped-seg-btn"
            class:active={songSubView === 0}
            onclick={() => (songSubView = 0)}
          >
            Mosaico &amp; #1
          </button>
          <button
            class="wrapped-seg-btn"
            class:active={songSubView === 1}
            onclick={() => (songSubView = 1)}
          >
            Top 5 &amp; Playlist
          </button>
        </div>

        {#if songSubView === 0}
          <div class="wrapped-mosaic-grid">
            {#each Array(8) as _, idx}
              {@const tiles = wState.mosaicArtworks}
              {@const url = tiles.length ? tiles[idx % tiles.length] : null}
              {@const fallback = wState.tracks[idx % Math.max(1, wState.tracks.length)]?.artist ?? "S"}
              {@const highlighted = idx === 2 || idx === 5}
              <div
                class="wrapped-mosaic-tile"
                style="opacity: {highlighted ? 1 : 0.56}; border-color: {highlighted ? WRAPPED_COLORS.cyan : 'rgba(255,255,255,0.12)'};"
              >
                {@render artworkOrMonogram(url, fallback, false)}
              </div>
            {/each}
          </div>

          {#if wState.tracks[0]}
            {@const top1 = wState.tracks[0]}
            <button class="wrapped-glass-card wrapped-top1-card" onclick={() => onPlayTrack(top1)}>
              <div class="wrapped-thumb-68">
                {@render artworkOrMonogram(top1.artworkUrl, top1.artist, false)}
              </div>
              <div style="text-align: left; min-width: 0; flex: 1;">
                <div style="font-size: 11px; font-weight: 900; color: {WRAPPED_COLORS.lime};">IL TUO BRANO PIÙ ASCOLTATO (#1)</div>
                <div class="wrapped-ellipsis-title">{top1.title}</div>
                <div class="wrapped-ellipsis-sub">{top1.artist} • {top1.plays} ascolti ({top1.peakMonthLabel ?? "quest'anno"})</div>
              </div>
            </button>
          {/if}
        {:else}
          <div class="wrapped-list-stack">
            {#each wState.tracks.slice(0, 5) as track, idx}
              <button
                class="wrapped-glass-card wrapped-track-row"
                style="background: {idx === 0 ? 'rgba(26, 30, 46, 0.72)' : 'rgba(14, 16, 24, 0.56)'};"
                onclick={() => onPlayTrack(track)}
              >
                <span class="wrapped-row-rank" style="color: {idx === 0 ? WRAPPED_COLORS.lime : 'rgba(255,255,255,0.85)'};">{idx + 1}</span>
                <div class="wrapped-thumb-42">
                  {@render artworkOrMonogram(track.artworkUrl, track.artist, false)}
                </div>
                <div class="wrapped-row-meta">
                  <div class="wrapped-row-title">{track.title}</div>
                  <div class="wrapped-row-sub">{track.artist}</div>
                </div>
                <span style="color: {WRAPPED_COLORS.cyan}; font-weight: 800; font-size: 13px;">{track.plays}</span>
              </button>
            {/each}

            {#if wState.tracks.length > 0}
              <button
                class="wrapped-playlist-cta"
                onclick={() => (onPlayTopPlaylist ? onPlayTopPlaylist(wState.tracks) : onPlayTrack(wState.tracks[0]))}
              >
                {@render spitifyEmblem(28, true)}
                <div style="flex: 1; text-align: left; min-width: 0;">
                  <div style="font-weight: 900; font-size: 14px; color: #fff;">I tuoi brani più ascoltati {currentYear}</div>
                  <div style="font-size: 11px; color: rgba(255,255,255,0.84);">Tocca per riprodurre la tua Top 5</div>
                </div>
                <span style="font-size: 18px; color: #fff;">▶</span>
              </button>
            {:else}
              <p class="wrapped-muted-label">Riproduci un brano dalla Home o dalla Libreria per popolare la tua Top 5.</p>
            {/if}
          </div>
        {/if}
      </section>

    {:else if currentIndex === 5}
      <!-- SLIDE 5: Mazzo Album Interattivo 3D -->
      <section class="wrapped-slide">
        <p class="wrapped-soft-title">Alcuni album ti hanno davvero conquistato</p>
        <p class="wrapped-muted-label" style="margin-bottom: 14px;">← Scorri per esplorare →</p>

        {#if wState.albumStories.length === 0}
          <div class="wrapped-glass-card wrapped-summary-box">
            Ascolta album completi su Spitify per sbloccare il mazzo 3D degli album.
          </div>
        {:else}
          <div class="wrapped-album-deck">
            {#each wState.albumStories as story, idx}
              {@const delta = idx - albumCursor}
              {@const absD = Math.abs(delta)}
              {@const scale = Math.max(0.82, 1 - absD * 0.14)}
              <button
                class="wrapped-glass-card wrapped-album-card"
                style="
                  transform: translateX({delta * 210}px) scale({scale}) rotateY({-delta * 16}deg);
                  opacity: {absD > 1 ? 0.25 : 1 - absD * 0.32};
                  z-index: {10 - absD};
                  pointer-events: {absD <= 1 ? 'auto' : 'none'};
                "
                onclick={() => {
                  if (idx !== albumCursor) {
                    albumCursor = idx;
                  } else {
                    const m = wState.tracks.find((t) => (t.album ?? "").toLowerCase() === story.album.toLowerCase()) ?? wState.tracks[0];
                    if (m) onPlayTrack(m);
                  }
                }}
              >
                <div class="wrapped-album-art">
                  {@render artworkOrMonogram(story.artworkUrl, story.artist || story.album, false)}
                </div>
                <span class="wrapped-cyan-eyebrow" style="margin-top: 12px;">{story.badge}</span>
                <div class="wrapped-album-title">{story.album}</div>
                <div class="wrapped-row-sub">{story.artist}</div>
                <div class="wrapped-album-sub">{story.subtitle}</div>
              </button>
            {/each}
          </div>

          {#if wState.albumStories.length > 1}
            <div class="wrapped-card-controls" data-interactive="true">
              <button class="wrapped-chip-btn" disabled={albumCursor <= 0} onclick={() => (albumCursor = Math.max(0, albumCursor - 1))}>Precedente</button>
              <button class="wrapped-chip-btn light" disabled={albumCursor >= wState.albumStories.length - 1} onclick={() => (albumCursor = Math.min(wState.albumStories.length - 1, albumCursor + 1))}>Successivo</button>
            </div>
          {/if}
        {/if}
      </section>

    {:else if currentIndex === 6}
      <!-- SLIDE 6: Habitat Musicale Interattivo Liquid Glass -->
      <section
        class="wrapped-slide wrapped-habitat-stage"
        data-interactive="true"
        aria-label="Habitat musicale"
        onpointerdown={(e) => {
          habitatDragging = true;
          habitatDragLastX = e.clientX;
        }}
        onpointermove={(e) => {
          if (!habitatDragging) return;
          const dx = e.clientX - habitatDragLastX;
          habitatDragLastX = e.clientX;
          habitatPanPx = Math.max(-340, Math.min(340, habitatPanPx + dx));
        }}
        onpointerup={() => (habitatDragging = false)}
        onpointercancel={() => (habitatDragging = false)}
      >
        <canvas
          bind:this={habitatSpotlightCanvas}
          class="wrapped-habitat-canvas"
          style="transform: translateX({habitatPanPx * 0.35}px);"
        ></canvas>

        <div class="wrapped-habitat-head">
          <span style="color: {wState.habitatVibeColor}; font-weight: 800; font-size: 13px;">Il tuo habitat musicale</span>
          <h2 class="wrapped-habitat-title">{wState.habitatHeadline}</h2>
        </div>

        <div class="wrapped-habitat-pills" style="transform: translateX({habitatPanPx * 0.5}px);">
          <p class="wrapped-muted-label" style="margin: 0 0 6px;">← Guardati intorno →</p>
          {#each wState.habitatFloatingTracks as track, idx}
            <button
              class="wrapped-glass-card wrapped-habitat-pill"
              style="transform: translateX({idx % 2 === 0 ? -16 : 16}px);"
              onclick={() => onPlayTrack(track)}
            >
              <div class="wrapped-thumb-40">
                {@render artworkOrMonogram(track.artworkUrl, track.artist, false)}
              </div>
              <div style="text-align: left; min-width: 0; flex: 1;">
                <div class="wrapped-row-title">{track.title}</div>
                <div class="wrapped-row-sub">{track.artist}</div>
              </div>
              <span style="color: {wState.habitatVibeColor}; font-weight: 900;">ılı</span>
            </button>
          {/each}
        </div>

        <p class="wrapped-habitat-reason">{wState.habitatReason}</p>
      </section>

    {:else if currentIndex === 7}
      <!-- SLIDE 7: Busta Olografica Foil + 5 Carte 3D (n. 5 -> n. 1 -> Riepilogo) -->
      <section class="wrapped-slide" style="position: relative;">
        {#if foilOpened && foilBurstProgress < 1}
          <canvas bind:this={foilBurstCanvas} class="wrapped-foil-burst-canvas"></canvas>
        {/if}

        {#if !foilOpened}
          <p style="color: {WRAPPED_COLORS.cyan}; font-weight: 900; font-size: 16px; margin: 0 0 14px;">
            Hai ascoltato {wState.distinctArtistsCount} artisti
          </p>

          <button
            class="wrapped-foil-pack"
            style="
              transform: perspective(1000px)
                translateY({-foilTearProgress * 34 + Math.sin(continuousPhase) * 5}px)
                rotateZ({-foilTearProgress * 2.5}deg)
                rotateY({Math.sin(continuousPhase * 0.9) * 6}deg);
            "
            onpointerdown={(e) => {
              foilDragging = true;
              foilDragStartY = e.clientY;
            }}
            onpointermove={(e) => {
              if (!foilDragging) return;
              const dy = Math.abs(e.clientY - foilDragStartY);
              foilTearProgress = Math.min(1, dy / 110);
              const nowMs = performance.now();
              if (nowMs - lastRipTickAt > 75) {
                lastRipTickAt = nowMs;
                sfx.muted = isMuted;
                sfx.playFoilRipTick(foilTearProgress);
              }
              if (foilTearProgress >= 0.65) {
                foilDragging = false;
                sfx.muted = isMuted;
                sfx.playPaperWhoosh();
                foilOpened = true;
                foilBurstProgress = 0;
              }
            }}
            onpointerup={() => (foilDragging = false)}
            onclick={() => {
              sfx.muted = isMuted;
              sfx.playFoilRipTick(1);
              sfx.playPaperWhoosh();
              foilOpened = true;
              foilBurstProgress = 0;
            }}
          >
            <span class="wrapped-foil-crimp top"></span>
            <span class="wrapped-foil-crimp bottom"></span>

            <div class="wrapped-foil-body">
              <div class="wrapped-foil-left">
                <div class="wrapped-foil-title">I tuoi<br />artisti più<br />ascoltati</div>
                <div class="wrapped-foil-footer">
                  <span style="font-size: 10px; font-weight: 800; color: #141820;">PACCHETTO DI CARTE</span>
                  <span style="font-size: 13px; font-weight: 900; color: #141820;">N.1–5</span>
                </div>
              </div>
              <div class="wrapped-foil-spine">
                {@render spitifyEmblem(20, false, "#0A0C10")}
                <span class="wrapped-foil-vertical">S<br />P<br />I<br />T<br />I<br />F<br />Y</span>
                <span style="font-size: 10px; font-weight: 900; color: #0A0C10;">{currentYear}</span>
              </div>
            </div>
          </button>

          <p class="wrapped-muted-label" style="margin-top: 14px; white-space: pre-line;">
            Scorri o tocca per scartare{"\n"}*cric cric*
          </p>

        {:else if descendingArtists.length === 0}
          <p class="wrapped-soft-title">Nessun artista ancora</p>

        {:else if artistCursor >= descendingArtists.length}
          <!-- Combined Top 5 Artists Summary Card -->
          {@const topFive = wState.artistCards.slice(0, 5)}
          <div class="wrapped-glass-card wrapped-summary-top5-card">
            <h3 style="margin: 0; font-size: 17px; font-weight: 900; text-align: center;">I tuoi artisti più ascoltati</h3>

            <div class="wrapped-avatar-cluster">
              {#each topFive as card, idx}
                {@const offsetX = (idx - (topFive.length - 1) * 0.5) * 38}
                {@const sz = idx === 0 ? 82 : 56}
                {@const accent = cardAccentColor(card.rank)}
                <div
                  class="wrapped-cluster-avatar"
                  style="
                    width: {sz}px;
                    height: {sz}px;
                    border-color: {accent};
                    transform: translate({offsetX}px, {idx === 0 ? -10 : 16}px);
                    z-index: {10 - idx};
                  "
                >
                  {@render artworkOrMonogram(card.artworkUrl, card.name, true)}
                </div>
              {/each}
            </div>

            <div style="width: 100%; display: flex; flex-direction: column; gap: 6px;">
              {#each topFive as card}
                <div style="display: flex; align-items: center; gap: 8px; font-size: 13px;">
                  <strong style="color: {cardAccentColor(card.rank)}; width: 16px;">{card.rank}</strong>
                  <span class="wrapped-row-title" style="flex: 1; text-align: left;">{card.name}</span>
                  <span style="color: rgba(255,255,255,0.65); font-size: 11px;">Top {card.topFanPct}%</span>
                </div>
              {/each}
            </div>

            <div style="display: flex; align-items: center; gap: 8px;">
              {@render spitifyEmblem(16, true)}
              <span style="font-size: 10px; font-weight: 900; color: rgba(255,255,255,0.72); letter-spacing: 0.08em;">SPITIFY WRAPPED {currentYear}</span>
            </div>
          </div>

          <div class="wrapped-card-controls" data-interactive="true">
            <button class="wrapped-chip-btn" onclick={() => (artistCursor = Math.max(0, descendingArtists.length - 1))}>Rivedi carte</button>
            <button class="wrapped-chip-btn light" onclick={() => goToSlide(8)}>Scopri il #1</button>
          </div>

        {:else}
          {@const activeCard = descendingArtists[Math.max(0, Math.min(descendingArtists.length - 1, artistCursor))]}
          {@const cardAccent = cardAccentColor(activeCard.rank)}
          {@const nextCard = descendingArtists[artistCursor + 1] ?? null}

          <div style="font-size: 22px; font-weight: 900; margin-bottom: 10px;">n. {activeCard.rank}</div>

          <div class="wrapped-card-stack">
            {#if nextCard}
              <div
                class="wrapped-peek-card"
                style="border-color: {cardAccentColor(nextCard.rank)};"
              ></div>
            {/if}

            <button
              class="wrapped-3d-card-scene"
              onclick={() => (artistFlipped = !artistFlipped)}
            >
              <div
                class="wrapped-3d-card-inner"
                style="transform: rotateY({(artistFlipped ? 180 : 0) + Math.sin(continuousPhase) * 4.5}deg);"
              >
                <!-- Card Front -->
                <div class="wrapped-3d-face wrapped-3d-front" style="border-color: {cardAccent};">
                  <div class="wrapped-card-main-col">
                    <div class="wrapped-card-avatar" style="border-color: {cardAccent};">
                      {@render artworkOrMonogram(activeCard.artworkUrl, activeCard.name, true)}
                    </div>
                    <div class="wrapped-card-artist-name">{activeCard.name}</div>
                    <div class="wrapped-card-stats-row">
                      <div style="text-align: left;">
                        <div class="wrapped-tiny-cap">TOP FAN</div>
                        <div style="font-size: 16px; font-weight: 900;">{activeCard.topFanPct}%</div>
                      </div>
                      <div style="text-align: right;">
                        <div class="wrapped-tiny-cap">ASCOLTI</div>
                        <div style="font-size: 16px; font-weight: 900; color: {cardAccent};">{activeCard.plays}</div>
                      </div>
                    </div>
                  </div>

                  <div class="wrapped-card-spine" style="background: linear-gradient(180deg, {cardAccent}, {WRAPPED_COLORS.violet});">
                    {@render spitifyEmblem(18, false, "#000000")}
                    <span style="font-weight: 900; font-size: 13px; color: #000;">{activeCard.rank}°</span>
                    <span style="font-weight: 900; font-size: 10px; color: #000;">{currentYear}</span>
                  </div>
                </div>

                <!-- Card Back -->
                <div class="wrapped-3d-face wrapped-3d-back" style="border-color: {cardAccent};">
                  {@render spitifyEmblem(36, true)}
                  <span style="color: {cardAccent}; font-size: 12px; font-weight: 900; margin-top: 12px;">SPITIFY WRAPPED {currentYear}</span>
                  <div style="font-size: 22px; font-weight: 900; margin-top: 10px;">{activeCard.name}</div>
                  <p style="color: rgba(255,255,255,0.8); font-size: 13px; margin-top: 8px; line-height: 1.4;">
                    {activeCard.plays} riproduzioni • ~{activeCard.estimatedMinutes} min<br />
                    Top {activeCard.topFanPct}% dei tuoi ascolti
                  </p>
                </div>
              </div>
            </button>
          </div>

          <div class="wrapped-card-controls" data-interactive="true">
            <button
              class="wrapped-chip-btn"
              disabled={artistCursor === 0}
              onclick={() => {
                artistFlipped = false;
                artistCursor = Math.max(0, artistCursor - 1);
              }}
            >
              Precedente
            </button>
            <span class="wrapped-muted-label" style="font-size: 12px;">Tocca per girare</span>
            <button
              class="wrapped-chip-btn light"
              onclick={() => {
                artistFlipped = false;
                artistCursor++;
              }}
            >
              {artistCursor < descendingArtists.length - 1 ? "Prossima" : "Top 5"}
            </button>
          </div>
        {/if}
      </section>

    {:else if currentIndex === 8}
      <!-- SLIDE 8: Artista #1 + Stage Lights Pulsanti + Oggetti 3D -->
      {@const top1 = wState.artistCards[0] ?? null}
      <section class="wrapped-slide">
        <p class="wrapped-lime-label">L'artista che hai ascoltato di più</p>
        <p class="wrapped-muted-label" style="margin: 4px 0 16px;">
          {top1
            ? `Avete trascorso ${formatItalianNumber(top1.estimatedMinutes)} minuti insieme • Top ${top1.topFanPct}%`
            : "Ascolta i tuoi artisti preferiti su Spitify"}
        </p>

        <div class="wrapped-artist1-stage">
          <canvas
            bind:this={stageCube1Canvas}
            class="wrapped-obj-canvas"
            style="left: 0; top: 0; width: 46px; height: 46px; transform: translateY({Math.sin(continuousPhase) * 11}px);"
          ></canvas>
          <canvas
            bind:this={stageCube2Canvas}
            class="wrapped-obj-canvas"
            style="right: 0; bottom: 0; width: 50px; height: 50px; transform: translateY({-Math.sin(continuousPhase) * 11}px);"
          ></canvas>
          <canvas
            bind:this={stageHeartCanvas}
            class="wrapped-obj-canvas"
            style="right: 0; top: 0; width: 60px; height: 60px; transform: translateY({-Math.sin(continuousPhase) * 8}px);"
          ></canvas>

          <div
            class="wrapped-artist1-portrait"
            style="transform: scale({1 + beatPulse * 0.045});"
          >
            {@render artworkOrMonogram(wState.topArtistArtworkUrl, top1?.name ?? "Spitify", true)}
          </div>
        </div>

        <h1 class="wrapped-artist1-name">{top1?.name ?? "Il tuo Artista #1"}</h1>

        <div class="wrapped-glass-card wrapped-thank-pill">
          {@render spitifyEmblem(20, true)}
          <span style="font-size: 13px; font-weight: 600;">
            {top1
              ? `Grazie da Spitify: ${top1.plays} ascolti di ${top1.name} quest'anno`
              : "Pronto a creare nuovi ricordi su Spitify"}
          </span>
        </div>
      </section>

    {:else if currentIndex === 9}
      <!-- SLIDE 9: Affinità Musicale sul Mappamondo Termico 3D -->
      <section class="wrapped-slide wrapped-affinity-stage">
        <canvas bind:this={affinityGlobeCanvas} class="wrapped-affinity-globe"></canvas>

        <div class="wrapped-affinity-content">
          <div class="wrapped-glass-card wrapped-sparkle-badge">✦</div>
          <div class="wrapped-muted-label" style="margin-top: 8px;">Affinità Musicale</div>
          <div style="font-size: 30px; font-weight: 900; color: {WRAPPED_COLORS.lime};">{wState.affinityAreaLabel}</div>

          <div class="wrapped-affinity-metrics">
            <div>
              <div class="wrapped-tiny-cap">Età Musicale</div>
              <div style="font-size: 18px; font-weight: 900;">{wState.musicalAge} anni</div>
            </div>
            <div>
              <div class="wrapped-tiny-cap">Fascia preferita</div>
              <div style="font-size: 18px; font-weight: 900;">{wState.peakSlotLabel}</div>
            </div>
          </div>

          <div class="wrapped-glass-card wrapped-summary-box" style="margin-top: 10px;">
            {wState.bondDescription}
          </div>

          {#if wState.suggestedTrack}
            {@const sug = wState.suggestedTrack}
            <button class="wrapped-glass-card wrapped-suggested-pill" onclick={() => onPlayTrack(sug)}>
              <div class="wrapped-thumb-36">
                {@render artworkOrMonogram(sug.artworkUrl, sug.artist, false)}
              </div>
              <div style="text-align: left; min-width: 0; flex: 1;">
                <div class="wrapped-row-title" style="font-size: 13px;">Riascolta ora • {sug.title}</div>
                <div style="font-size: 11px; color: {WRAPPED_COLORS.cyan};">{sug.artist}</div>
              </div>
            </button>
          {/if}
        </div>
      </section>

    {:else if currentIndex === 10}
      <!-- SLIDE 10: Macchina del Tempo & Simbolo Ufficiale Spitify 2026 -->
      <section class="wrapped-slide">
        <p class="wrapped-lime-label">Abbiamo costruito una macchina del tempo</p>
        <div class="wrapped-glass-pill" style="padding: 7px 18px; font-weight: 800; font-size: 13px; margin: 10px 0 28px;">
          Era musicale: {wState.listeningEraYear}
        </div>

        <div class="wrapped-timemachine-logo" style="transform: scale({1 + Math.sin(continuousPhase) * 0.045});">
          {@render spitifyEmblem(86, true)}
          <div style="text-align: left;">
            <div style="font-size: 20px; font-weight: 900; color: {WRAPPED_COLORS.cyan}; letter-spacing: 0.06em;">Spitify</div>
            <div style="font-size: 64px; line-height: 1; font-weight: 900; letter-spacing: -0.04em;">{currentYear}</div>
          </div>
        </div>
      </section>

    {:else if currentIndex === 11}
      <!-- SLIDE 11: Card Poster Finale Liquid Glass "Il tuo anno in musica" -->
      {@const top1Name = wState.artistCards[0]?.name ?? "Spitify"}
      <section class="wrapped-slide wrapped-scroll-col">
        <p class="wrapped-soft-title" style="margin-bottom: 10px;">Il tuo anno in musica</p>

        <div class="wrapped-glass-card wrapped-poster-card">
          <div class="wrapped-poster-hero">
            {@render artworkOrMonogram(wState.topArtistArtworkUrl, top1Name, false)}
            <div class="wrapped-poster-scrim"></div>
            <div class="wrapped-poster-hero-name">{top1Name}</div>
          </div>

          <div class="wrapped-poster-cols">
            <div>
              <div class="wrapped-poster-cap">Artisti più ascoltati</div>
              {#each wState.artistCards.slice(0, 5) as art, idx}
                <div class="wrapped-poster-row">{idx + 1} {art.name}</div>
              {/each}
              {#if !wState.artistCards.length}
                <div class="wrapped-poster-row" style="opacity: 0.5;">In attesa di ascolti</div>
              {/if}
            </div>
            <div>
              <div class="wrapped-poster-cap">Brani più ascoltati</div>
              {#each wState.tracks.slice(0, 5) as tr, idx}
                <div class="wrapped-poster-row">{idx + 1} {tr.title}</div>
              {/each}
              {#if !wState.tracks.length}
                <div class="wrapped-poster-row" style="opacity: 0.5;">In attesa di ascolti</div>
              {/if}
            </div>
          </div>

          <div class="wrapped-poster-cols">
            <div>
              <div class="wrapped-poster-cap">Minuti ascoltati</div>
              <div style="font-size: 28px; font-weight: 900;">{formatItalianNumber(wState.minutes)}</div>
            </div>
            <div>
              <div class="wrapped-poster-cap">Genere più ascoltato</div>
              <div style="font-size: 16px; font-weight: 900; color: {WRAPPED_COLORS.lime};">{wState.topGenre}</div>
            </div>
          </div>

          <div class="wrapped-poster-brand">
            <div style="display: flex; align-items: center; gap: 8px;">
              {@render spitifyEmblem(20, true)}
              <strong style="font-size: 16px; font-weight: 900;">Spitify</strong>
            </div>
            <span style="font-size: 11px; font-weight: 900; color: rgba(255,255,255,0.74); letter-spacing: 0.08em;">WRAPPED {currentYear}</span>
          </div>
        </div>
        <span class="wrapped-muted-label" style="font-size: 11px; margin-top: 8px;">Scorri per altro...</span>
      </section>

    {:else}
      <!-- SLIDE 12: Avvia Wrapped Party -->
      <section class="wrapped-slide">
        <div
          class="wrapped-glass-pill"
          style="padding: 10px 18px; display: inline-flex; align-items: center; gap: 10px; margin-bottom: 18px; transform: scale({1 + Math.sin(continuousPhase) * 0.04});"
        >
          {@render spitifyEmblem(24, true)}
          <span style="font-weight: 900; font-size: 13px;">Spitify Party</span>
        </div>
        <h1 style="font-size: 36px; font-weight: 900; margin: 0 0 10px;">Avvia Wrapped Party</h1>
        <p class="wrapped-soft-title" style="max-width: 460px; margin-bottom: 24px;">
          Riunisci i tuoi amici e metti a confronto i vostri ascolti del {currentYear}.
        </p>
        <button class="wrapped-party-btn" onclick={onCreateParty}>Avvia un party</button>
      </section>
    {/if}
  </main>
  {/if}

  {#if !showReplayHub}
  <!-- BOTTOM HUD: Thin progress line + ↓ Avanti + Condividi storia -->
  <footer class="wrapped-bottom-hud">
    <div class="wrapped-progress-track">
      <div class="wrapped-progress-fill" style="width: {Math.round(Math.max(0, Math.min(1, progress)) * 100)}%;"></div>
    </div>

    <div class="wrapped-bottom-row">
      {#if currentIndex < SLIDE_COUNT - 1}
        <button class="wrapped-next-btn" onclick={() => goToSlide(currentIndex + 1)}>
          <span class="wrapped-circle-glass wrapped-circle-sm">↓</span>
          <span style="font-weight: 800; font-size: 13px;">Avanti</span>
        </button>
      {:else}
        <span></span>
      {/if}

      {#if shareNotice}
        <span style="color: {WRAPPED_COLORS.lime}; font-size: 12px; font-weight: 700;">{shareNotice}</span>
      {/if}

      {#if SHAREABLE_SLIDES.has(currentIndex)}
        <button class="wrapped-share-btn" onclick={() => void handleShare()}>
          {currentIndex === 11 ? "Condividi" : "Condividi storia"}
        </button>
      {/if}
    </div>
  </footer>
  {/if}
</div>

<style>
  .wrapped-root {
    position: fixed;
    inset: 0;
    z-index: 80;
    background: #090a0f;
    color: #fff;
    overflow: hidden;
    display: flex;
    flex-direction: column;
    user-select: none;
  }

  .wrapped-bg-canvas {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
    z-index: 0;
  }

  .wrapped-top-hud {
    position: relative;
    z-index: 10;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    padding: 14px 18px 8px;
  }

  .wrapped-circle-glass {
    width: 40px;
    height: 40px;
    border-radius: 50%;
    border: 1.2px solid rgba(255, 255, 255, 0.34);
    background: linear-gradient(145deg, rgba(26, 30, 46, 0.68), rgba(14, 16, 24, 0.52));
    backdrop-filter: blur(20px) saturate(165%);
    -webkit-backdrop-filter: blur(20px) saturate(165%);
    color: #fff;
    display: grid;
    place-items: center;
    font-size: 16px;
    font-weight: 800;
    cursor: pointer;
    flex-shrink: 0;
    transition: transform 0.14s ease, opacity 0.14s ease;
  }

  .wrapped-circle-glass:hover:not(:disabled) {
    transform: scale(1.06);
  }

  .wrapped-circle-glass:disabled {
    opacity: 0.35;
    cursor: default;
  }

  .wrapped-circle-sm {
    width: 36px;
    height: 36px;
    font-size: 13px;
  }

  .wrapped-glass-pill {
    border-radius: 999px;
    border: 1.2px solid rgba(255, 255, 255, 0.32);
    background: linear-gradient(145deg, rgba(26, 30, 46, 0.68), rgba(14, 16, 24, 0.52));
    backdrop-filter: blur(22px) saturate(165%);
    -webkit-backdrop-filter: blur(22px) saturate(165%);
  }

  .wrapped-glass-card {
    border-radius: 20px;
    border: 1.2px solid rgba(255, 255, 255, 0.32);
    background: linear-gradient(145deg, rgba(26, 30, 46, 0.66), rgba(14, 16, 24, 0.54));
    backdrop-filter: blur(22px) saturate(165%);
    -webkit-backdrop-filter: blur(22px) saturate(165%);
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.22), 0 18px 42px rgba(0, 0, 0, 0.42);
    color: #fff;
  }

  .wrapped-live-pill {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 7px 14px;
    max-width: min(460px, 65vw);
    overflow: hidden;
  }

  .wrapped-live-text {
    font-size: 12px;
    font-weight: 700;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .wrapped-eq-bars {
    display: inline-flex;
    align-items: flex-end;
    gap: 2px;
    height: 13px;
    width: 12px;
    flex-shrink: 0;
  }

  .wrapped-eq-bar {
    width: 2.5px;
    border-radius: 2px;
    background: #ffd166;
    display: block;
  }

  .wrapped-right-hud {
    position: absolute;
    right: 12px;
    top: 50%;
    transform: translateY(-50%);
    z-index: 12;
    display: flex;
    flex-direction: column;
    gap: 10px;
  }

  .wrapped-stage {
    position: relative;
    z-index: 5;
    flex: 1;
    display: flex;
    align-items: center;
    justify-content: center;
    min-height: 0;
    padding: 8px 64px 8px 24px;
  }

  .wrapped-slide {
    width: min(620px, 100%);
    height: 100%;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    text-align: center;
    position: relative;
  }

  .wrapped-scroll-col {
    overflow-y: auto;
    justify-content: safe center;
    padding: 6px 4px;
  }

  .wrapped-greeting {
    font-size: 22px;
    font-weight: 800;
    margin: 0 0 18px;
  }

  .wrapped-globe-stack {
    position: relative;
    width: 244px;
    height: 244px;
    border-radius: 50%;
    overflow: hidden;
    display: grid;
    place-items: center;
  }

  .wrapped-globe-canvas {
    width: 244px;
    height: 244px;
    border-radius: 50%;
    display: block;
  }

  .wrapped-counter-pill {
    position: absolute;
    padding: 9px 22px;
    font-size: 36px;
    font-weight: 900;
    border-radius: 18px;
  }

  .wrapped-subcopy {
    margin: 18px 0 0;
    white-space: pre-line;
    font-size: 16px;
    font-weight: 600;
    color: rgba(255, 255, 255, 0.9);
    line-height: 1.4;
  }

  .wrapped-soft-title {
    margin: 0;
    font-size: 17px;
    font-weight: 700;
    color: rgba(255, 255, 255, 0.86);
  }

  .wrapped-lime-subtitle {
    margin: 4px 0 22px;
    font-size: 24px;
    font-weight: 900;
    color: #ffd166;
  }

  .wrapped-lime-label {
    margin: 0;
    font-size: 16px;
    font-weight: 900;
    color: #ffd166;
  }

  .wrapped-orange-label {
    margin: 20px 0 6px;
    font-size: 13px;
    font-weight: 800;
    color: #ff4d2d;
  }

  .wrapped-muted-label {
    margin: 0;
    font-size: 13px;
    color: rgba(255, 255, 255, 0.76);
  }

  .wrapped-first-stack {
    position: relative;
    width: 240px;
    height: 176px;
    display: grid;
    place-items: center;
    cursor: pointer;
  }

  .wrapped-art-card {
    position: absolute;
    border-radius: 22px;
    overflow: hidden;
    box-shadow: 0 18px 36px rgba(0, 0, 0, 0.45);
  }

  .wrapped-art-back {
    width: 138px;
    height: 138px;
    border: 1.5px solid rgba(0, 229, 255, 0.65);
  }

  .wrapped-art-front {
    width: 148px;
    height: 148px;
    border: 1.6px solid rgba(255, 255, 255, 0.82);
  }

  .wrapped-hero-track {
    margin: 6px 0 0;
    font-size: 24px;
    line-height: 1.2;
    font-weight: 900;
    max-width: 480px;
  }

  .wrapped-big-num {
    font-size: clamp(54px, 7vw, 70px);
    font-weight: 900;
    letter-spacing: -0.04em;
    line-height: 1;
    margin: 10px 0 4px;
  }

  .wrapped-sub-metric {
    margin: 0 0 18px;
    font-size: 14px;
    font-weight: 600;
    color: rgba(255, 255, 255, 0.84);
  }

  .wrapped-section-title {
    width: min(460px, 100%);
    text-align: left;
    margin: 0 0 10px;
    font-size: 16px;
    font-weight: 800;
  }

  .wrapped-list-stack {
    width: min(460px, 100%);
    display: flex;
    flex-direction: column;
    gap: 8px;
  }

  .wrapped-list-row,
  .wrapped-track-row {
    width: 100%;
    padding: 10px 14px;
    border-radius: 15px;
    display: flex;
    align-items: center;
    gap: 10px;
    cursor: pointer;
    text-align: left;
  }

  .wrapped-row-rank {
    width: 22px;
    font-weight: 900;
    font-size: 16px;
    flex-shrink: 0;
  }

  .wrapped-row-meta {
    flex: 1;
    min-width: 0;
  }

  .wrapped-row-title {
    font-weight: 800;
    font-size: 14px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .wrapped-row-sub {
    font-size: 12px;
    color: rgba(255, 255, 255, 0.74);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .wrapped-cyan-eyebrow {
    font-size: 12px;
    font-weight: 900;
    letter-spacing: 0.09em;
    color: #00e5ff;
    margin: 6px 0 4px;
  }

  .wrapped-status-headline {
    margin: 0;
    font-size: clamp(34px, 5vw, 44px);
    font-weight: 900;
    letter-spacing: -0.02em;
  }

  .wrapped-status-3d-stage {
    position: relative;
    width: min(380px, 100%);
    height: 244px;
    margin: 10px 0;
    display: grid;
    place-items: center;
  }

  .wrapped-obj-canvas {
    position: absolute;
    display: block;
    pointer-events: none;
  }

  .wrapped-cherries-canvas {
    width: 204px;
    height: 204px;
    display: block;
    pointer-events: none;
  }

  .wrapped-summary-box {
    width: min(460px, 100%);
    padding: 13px 18px;
    font-size: 14px;
    line-height: 1.4;
    color: rgba(255, 255, 255, 0.92);
  }

  .wrapped-seg-tabs {
    display: inline-flex;
    gap: 8px;
    margin: 10px 0 14px;
  }

  .wrapped-seg-btn {
    border: 0;
    border-radius: 999px;
    padding: 7px 14px;
    font-size: 12px;
    font-weight: 800;
    background: rgba(255, 255, 255, 0.14);
    color: #fff;
    cursor: pointer;
  }

  .wrapped-seg-btn.active {
    background: #fff;
    color: #000;
  }

  .wrapped-mosaic-grid {
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    gap: 6px;
    width: min(320px, 100%);
    margin-bottom: 14px;
  }

  .wrapped-mosaic-tile {
    aspect-ratio: 1;
    border-radius: 10px;
    overflow: hidden;
    border: 1.6px solid rgba(255, 255, 255, 0.12);
    background: rgba(255, 255, 255, 0.08);
  }

  .wrapped-top1-card {
    width: min(460px, 100%);
    padding: 14px;
    display: flex;
    align-items: center;
    gap: 12px;
    cursor: pointer;
  }

  .wrapped-thumb-68 {
    width: 68px;
    height: 68px;
    border-radius: 14px;
    overflow: hidden;
    flex-shrink: 0;
  }

  .wrapped-thumb-42 {
    width: 42px;
    height: 42px;
    border-radius: 8px;
    overflow: hidden;
    flex-shrink: 0;
  }

  .wrapped-thumb-40 {
    width: 40px;
    height: 40px;
    border-radius: 10px;
    overflow: hidden;
    flex-shrink: 0;
  }

  .wrapped-thumb-36 {
    width: 36px;
    height: 36px;
    border-radius: 8px;
    overflow: hidden;
    flex-shrink: 0;
  }

  .wrapped-ellipsis-title {
    font-size: 16px;
    font-weight: 900;
    color: #fff;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .wrapped-ellipsis-sub {
    font-size: 12px;
    color: rgba(255, 255, 255, 0.78);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .wrapped-playlist-cta {
    width: 100%;
    margin-top: 4px;
    padding: 12px 16px;
    border-radius: 20px;
    border: 1.4px solid rgba(0, 229, 255, 0.72);
    background: linear-gradient(90deg, rgba(255, 46, 147, 0.58), rgba(0, 229, 255, 0.44));
    display: flex;
    align-items: center;
    gap: 12px;
    cursor: pointer;
    color: #fff;
  }

  .wrapped-album-deck {
    position: relative;
    width: min(560px, 100%);
    height: 350px;
    perspective: 1100px;
    display: grid;
    place-items: center;
  }

  .wrapped-album-card {
    position: absolute;
    width: 268px;
    height: 340px;
    padding: 18px;
    border-radius: 26px;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    cursor: pointer;
    transition: transform 0.16s cubic-bezier(0.2, 0.8, 0.2, 1), opacity 0.16s ease;
  }

  .wrapped-album-art {
    width: 164px;
    height: 164px;
    border-radius: 18px;
    overflow: hidden;
  }

  .wrapped-album-title {
    font-size: 18px;
    font-weight: 900;
    max-width: 100%;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .wrapped-album-sub {
    font-size: 12px;
    color: rgba(255, 255, 255, 0.74);
    margin-top: 6px;
    line-height: 1.35;
  }

  .wrapped-habitat-stage {
    justify-content: space-between;
    padding: 8px 0;
    cursor: grab;
  }

  .wrapped-habitat-canvas {
    position: fixed;
    inset: -48px;
    width: calc(100vw + 96px);
    height: calc(100vh + 96px);
    filter: blur(26px);
    pointer-events: none;
    z-index: 0;
  }

  .wrapped-habitat-head,
  .wrapped-habitat-pills,
  .wrapped-habitat-reason {
    position: relative;
    z-index: 2;
  }

  .wrapped-habitat-title {
    margin: 4px 0 0;
    font-size: 24px;
    font-weight: 900;
    max-width: 480px;
  }

  .wrapped-habitat-pills {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 10px;
  }

  .wrapped-habitat-pill {
    padding: 9px 12px;
    border-radius: 18px;
    display: flex;
    align-items: center;
    gap: 10px;
    width: min(320px, 80vw);
    cursor: pointer;
  }

  .wrapped-habitat-reason {
    max-width: 460px;
    font-size: 13px;
    color: rgba(255, 255, 255, 0.86);
    margin: 0;
  }

  .wrapped-foil-burst-canvas {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
    z-index: 20;
  }

  .wrapped-foil-pack {
    width: 256px;
    height: 344px;
    border-radius: 14px;
    border: 1.8px solid rgba(0, 229, 255, 0.9);
    background: linear-gradient(135deg, #e8eef6, #b4f4ff, #f6c6f7, #d2ffd8, #dfe6ee);
    position: relative;
    padding: 0;
    cursor: pointer;
    overflow: hidden;
    box-shadow: 0 24px 48px rgba(0, 0, 0, 0.52);
  }

  .wrapped-foil-crimp {
    position: absolute;
    left: 0;
    right: 0;
    height: 14px;
    display: block;
  }

  .wrapped-foil-crimp.top {
    top: 0;
    background: rgba(255, 255, 255, 0.45);
  }

  .wrapped-foil-crimp.bottom {
    bottom: 0;
    background: rgba(0, 0, 0, 0.14);
  }

  .wrapped-foil-body {
    height: 100%;
    padding: 22px 8px 22px 18px;
    display: flex;
  }

  .wrapped-foil-left {
    flex: 1;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
    text-align: left;
  }

  .wrapped-foil-title {
    color: #0a0c10;
    font-size: 30px;
    line-height: 1.06;
    font-weight: 900;
  }

  .wrapped-foil-footer {
    display: flex;
    justify-content: space-between;
    align-items: flex-end;
    padding-right: 8px;
  }

  .wrapped-foil-spine {
    width: 34px;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: space-between;
    padding-left: 4px;
    white-space: nowrap;
  }

  .wrapped-foil-vertical {
    font-size: 9px;
    line-height: 1.1;
    font-weight: 900;
    color: #0a0c10;
    text-align: center;
  }

  .wrapped-card-stack {
    position: relative;
    width: 268px;
    height: 352px;
    display: grid;
    place-items: center;
  }

  .wrapped-peek-card {
    position: absolute;
    inset: 0;
    border-radius: 22px;
    background: #141824;
    border: 1.4px solid;
    transform: translate(18px, 8px) rotate(4.5deg) scale(0.94);
    opacity: 0.65;
  }

  .wrapped-3d-card-scene {
    width: 268px;
    height: 352px;
    perspective: 1100px;
    background: transparent;
    border: 0;
    padding: 0;
    cursor: pointer;
  }

  .wrapped-3d-card-inner {
    width: 100%;
    height: 100%;
    position: relative;
    transform-style: preserve-3d;
    transition: transform 0.21s cubic-bezier(0.2, 0.8, 0.2, 1);
  }

  .wrapped-3d-face {
    position: absolute;
    inset: 0;
    border-radius: 22px;
    background: #0d0f16;
    border: 1.8px solid;
    backface-visibility: hidden;
    -webkit-backface-visibility: hidden;
    overflow: hidden;
    color: #fff;
  }

  .wrapped-3d-front {
    display: flex;
  }

  .wrapped-card-main-col {
    flex: 1;
    padding: 16px;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: space-between;
  }

  .wrapped-card-avatar {
    width: 160px;
    height: 160px;
    border-radius: 50%;
    border: 2.2px solid;
    overflow: hidden;
  }

  .wrapped-card-artist-name {
    font-size: 21px;
    line-height: 1.15;
    font-weight: 900;
  }

  .wrapped-card-stats-row {
    width: 100%;
    display: flex;
    justify-content: space-between;
  }

  .wrapped-tiny-cap {
    font-size: 10px;
    font-weight: 800;
    color: rgba(255, 255, 255, 0.65);
    text-transform: uppercase;
  }

  .wrapped-card-spine {
    width: 34px;
    padding: 12px 0;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: space-between;
  }

  .wrapped-3d-back {
    transform: rotateY(180deg);
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    padding: 20px;
  }

  .wrapped-summary-top5-card {
    width: min(300px, 100%);
    padding: 18px;
    border-radius: 24px;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 12px;
  }

  .wrapped-avatar-cluster {
    position: relative;
    width: 100%;
    height: 112px;
    display: grid;
    place-items: center;
  }

  .wrapped-cluster-avatar {
    position: absolute;
    border-radius: 50%;
    border: 2px solid;
    overflow: hidden;
    background: #10131e;
  }

  .wrapped-card-controls {
    display: flex;
    align-items: center;
    gap: 10px;
    margin-top: 12px;
  }

  .wrapped-chip-btn {
    border: 0;
    border-radius: 999px;
    padding: 7px 14px;
    font-size: 12px;
    font-weight: 700;
    background: rgba(255, 255, 255, 0.14);
    color: #fff;
    cursor: pointer;
  }

  .wrapped-chip-btn.light {
    background: #fff;
    color: #000;
    font-weight: 800;
  }

  .wrapped-chip-btn:disabled {
    opacity: 0.35;
    cursor: default;
  }

  .wrapped-artist1-stage {
    position: relative;
    width: 260px;
    height: 260px;
    display: grid;
    place-items: center;
  }

  .wrapped-artist1-portrait {
    width: 196px;
    height: 196px;
    border-radius: 50%;
    border: 2px solid rgba(0, 229, 255, 0.85);
    overflow: hidden;
    background: #000;
    box-shadow: 0 0 36px rgba(0, 229, 255, 0.25);
  }

  .wrapped-artist1-name {
    margin: 16px 0 12px;
    font-size: 30px;
    font-weight: 900;
  }

  .wrapped-thank-pill {
    padding: 10px 16px;
    border-radius: 18px;
    display: inline-flex;
    align-items: center;
    gap: 10px;
  }

  .wrapped-affinity-stage {
    justify-content: flex-start;
    overflow: hidden;
  }

  .wrapped-affinity-globe {
    position: absolute;
    bottom: -66px;
    width: 292px;
    height: 292px;
    border-radius: 50%;
    overflow: hidden;
    pointer-events: none;
  }

  .wrapped-affinity-content {
    position: relative;
    z-index: 2;
    width: min(460px, 100%);
    max-height: calc(100% - 140px);
    overflow-y: auto;
    display: flex;
    flex-direction: column;
    align-items: center;
  }

  .wrapped-sparkle-badge {
    width: 60px;
    height: 60px;
    border-radius: 50%;
    display: grid;
    place-items: center;
    font-size: 28px;
    color: #00e5ff;
  }

  .wrapped-affinity-metrics {
    width: 100%;
    display: flex;
    justify-content: space-evenly;
    margin-top: 10px;
  }

  .wrapped-suggested-pill {
    margin-top: 10px;
    padding: 8px 12px;
    border-radius: 16px;
    display: inline-flex;
    align-items: center;
    gap: 10px;
    max-width: 100%;
    cursor: pointer;
  }

  .wrapped-timemachine-logo {
    display: flex;
    align-items: center;
    gap: 16px;
  }

  .wrapped-poster-card {
    width: min(440px, 100%);
    padding: 18px;
    border-radius: 28px;
    display: flex;
    flex-direction: column;
    gap: 14px;
    text-align: left;
  }

  .wrapped-poster-hero {
    position: relative;
    width: 100%;
    height: 176px;
    border-radius: 18px;
    overflow: hidden;
    border: 1px solid rgba(255, 255, 255, 0.22);
  }

  .wrapped-poster-scrim {
    position: absolute;
    inset: 0;
    background: linear-gradient(180deg, transparent 35%, rgba(9, 11, 18, 0.85));
  }

  .wrapped-poster-hero-name {
    position: absolute;
    left: 14px;
    right: 14px;
    bottom: 12px;
    font-size: 22px;
    font-weight: 900;
  }

  .wrapped-poster-cols {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 14px;
  }

  .wrapped-poster-cap {
    font-size: 11px;
    font-weight: 800;
    color: rgba(255, 255, 255, 0.66);
    margin-bottom: 4px;
  }

  .wrapped-poster-row {
    font-size: 13px;
    font-weight: 800;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    line-height: 1.45;
  }

  .wrapped-poster-brand {
    display: flex;
    align-items: center;
    justify-content: space-between;
  }

  .wrapped-party-btn {
    border: 0;
    border-radius: 999px;
    padding: 14px 28px;
    font-size: 16px;
    font-weight: 900;
    background: #ffffff;
    color: #090a0f;
    cursor: pointer;
  }

  .wrapped-bottom-hud {
    position: relative;
    z-index: 10;
    padding: 8px 18px 14px;
    display: flex;
    flex-direction: column;
    gap: 10px;
  }

  .wrapped-progress-track {
    width: 100%;
    height: 3px;
    border-radius: 99px;
    background: rgba(255, 255, 255, 0.22);
    overflow: hidden;
  }

  .wrapped-progress-fill {
    height: 100%;
    background: #fff;
    transition: width 40ms linear;
  }

  .wrapped-bottom-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    min-height: 44px;
    gap: 12px;
  }

  .wrapped-next-btn {
    border: 0;
    background: transparent;
    color: rgba(255, 255, 255, 0.9);
    display: inline-flex;
    align-items: center;
    gap: 8px;
    cursor: pointer;
    padding: 0;
  }

  .wrapped-share-btn {
    border: 0;
    border-radius: 999px;
    background: #fff;
    color: #000;
    font-size: 13px;
    font-weight: 900;
    padding: 10px 20px;
    cursor: pointer;
  }
</style>
