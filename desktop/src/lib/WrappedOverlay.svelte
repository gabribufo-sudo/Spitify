<script lang="ts">
  import { onDestroy, onMount } from "svelte";

  export type WrappedTrackStat = {
    videoId: string;
    title: string;
    artist: string;
    artworkUrl?: string | null;
    plays: number;
    minutes: number;
  };

  export type WrappedArtistStat = {
    name: string;
    plays: number;
    minutes: number;
  };

  let {
    totalMinutes = 0,
    topTracks = [],
    topArtists = [],
    moodTitle = "Focus Acustico",
    moodDesc = "Equilibrio tra melodia, dettaglio timbrico e sessioni dedicate.",
    onClose,
    onCreateParty,
    onPlayTopTrack,
  }: {
    totalMinutes: number;
    topTracks: WrappedTrackStat[];
    topArtists: WrappedArtistStat[];
    moodTitle: string;
    moodDesc: string;
    onClose: () => void;
    onCreateParty: () => void;
    onPlayTopTrack: (track: WrappedTrackStat) => void;
  } = $props();

  const SLIDE_COUNT = 7;
  const SLIDE_MS = 5000;
  let slide = $state(0);
  let elapsed = $state(0);
  let paused = $state(false);
  let shareNotice = $state("");
  let timer: number | null = null;
  let lastTick = performance.now();

  onMount(() => {
    if (topTracks.length > 0) {
      onPlayTopTrack(topTracks[0]);
    }
    lastTick = performance.now();
    timer = window.setInterval(() => {
      const now = performance.now();
      const dt = now - lastTick;
      lastTick = now;
      if (paused || slide >= SLIDE_COUNT - 1) return;
      elapsed += dt;
      if (elapsed >= SLIDE_MS) {
        elapsed = 0;
        slide = Math.min(SLIDE_COUNT - 1, slide + 1);
      }
    }, 40);
  });

  onDestroy(() => {
    if (timer !== null) window.clearInterval(timer);
  });

  function nextSlide() {
    elapsed = 0;
    if (slide < SLIDE_COUNT - 1) slide++;
  }

  function prevSlide() {
    elapsed = 0;
    if (slide > 0) slide--;
  }

  async function shareSummary() {
    const topSong = topTracks[0]?.title ?? "I tuoi ascolti Spitify";
    const topArt = topArtists[0]?.name ?? "Artisti preferiti";
    const summary = `Spitify Wrapped 2026 — ${Math.max(1, Math.round(totalMinutes))} minuti • Brano #1: ${topSong} • Artista #1: ${topArt} • Mood: ${moodTitle}`;
    try {
      await navigator.clipboard.writeText(summary);
      shareNotice = "Riepilogo copiato negli appunti!";
    } catch {
      shareNotice = summary;
    }
    window.setTimeout(() => (shareNotice = ""), 2600);
  }
</script>

<div
  class="overlay-full"
  style="
    background:
      radial-gradient(circle at 20% 20%, rgba(30, 215, 96, 0.34), transparent 46%),
      radial-gradient(circle at 82% 28%, rgba(232, 121, 249, 0.28), transparent 46%),
      radial-gradient(circle at 50% 88%, rgba(118, 184, 255, 0.26), transparent 50%),
      #090c14;
    padding: 20px 28px;
  "
  onpointerdown={() => (paused = true)}
  onpointerup={() => (paused = false)}
  onpointercancel={() => (paused = false)}
  role="dialog"
  tabindex="-1"
  aria-label="Spitify Wrapped 2026"
>
  <div style="width: min(760px, 100%); margin: 0 auto; display: flex; flex-direction: column; height: 100%;">
    <!-- Segmented top story progress bars -->
    <div style="display: grid; grid-template-columns: repeat(7, 1fr); gap: 6px; margin-bottom: 14px;">
      {#each Array(SLIDE_COUNT) as _, i}
        <div style="height: 4px; border-radius: 99px; background: rgba(255,255,255,0.22); overflow: hidden;">
          <div
            style="height: 100%; background: #fff; width: {i < slide ? 100 : i > slide ? 0 : Math.min(100, (elapsed / SLIDE_MS) * 100)}%; transition: width 40ms linear;"
          ></div>
        </div>
      {/each}
    </div>

    <div class="row-between" style="margin-bottom: 18px;">
      <span style="font-weight: 800; letter-spacing: 0.08em; font-size: 12px; color: #6ef7b2;">SPITIFY WRAPPED 2026</span>
      <div style="display: flex; gap: 8px;">
        <button class="btn-glass" onclick={prevSlide} disabled={slide === 0}>‹ Indietro</button>
        <button class="btn-glass" onclick={nextSlide} disabled={slide === SLIDE_COUNT - 1}>Avanti ›</button>
        <button class="btn-glass-circle" style="width: 38px; height: 38px;" onclick={onClose} aria-label="Chiudi Wrapped">✕</button>
      </div>
    </div>

    <div style="flex: 1; display: grid; place-items: center;">
      {#if slide === 0}
        <div style="text-align: center; max-width: 560px;">
          <p class="eyebrow" style="color: #ffd166;">LA TUA STORIA SONORA</p>
          <h1 style="font-size: clamp(36px, 5vw, 56px); margin: 10px 0; line-height: 1.04;">
            Il tuo<br /><span style="color: #6ef7b2;">Spitify Wrapped</span> 2026
          </h1>
          <p style="color: var(--muted); font-size: 16px;">
            Ogni brano, ogni ritmo e i tuoi momenti migliori dell'anno, racchiusi in Liquid Glass.
          </p>
        </div>
      {:else if slide === 1}
        <div class="glass-panel" style="padding: 34px; width: 100%; max-width: 560px; text-align: center;">
          <p class="eyebrow">TEMPO D'ASCOLTO</p>
          <div style="font-size: clamp(54px, 7vw, 76px); font-weight: 900; color: #6ef7b2; line-height: 1;">
            {Math.max(1, Math.round(totalMinutes))}
          </div>
          <h2 style="margin: 6px 0 8px;">minuti insieme alla tua musica</h2>
          <p style="color: var(--muted); margin: 0;">
            Equivalenti a {(Math.max(1, totalMinutes) / 60).toFixed(1)} ore di ascolto su Spitify.
          </p>
        </div>
      {:else if slide === 2}
        {@const t1 = topTracks[0]}
        <div class="glass-panel" style="padding: 32px; width: 100%; max-width: 560px; text-align: center;">
          <p class="eyebrow">IL TUO BRANO #1 IN ASSOLUTO</p>
          <h2 style="font-size: 30px; margin: 10px 0 4px;">{t1?.title ?? "Nessun brano ancora"}</h2>
          <p style="color: var(--muted); margin: 0 0 18px;">{t1?.artist ?? "Riproduci un brano per tracciarlo"}</p>
          <div class="glass-pill" style="display: inline-block; padding: 10px 22px; font-weight: 800; color: #6ef7b2;">
            {t1?.plays ?? 0} riproduzioni • {Math.round(t1?.minutes ?? 0)} min
          </div>
        </div>
      {:else if slide === 3}
        <div class="glass-panel" style="padding: 28px; width: 100%; max-width: 580px;">
          <p class="eyebrow">TOP 5 BRANI DELL'ANNO</p>
          <h2 style="margin: 4px 0 16px;">Le tracce che hai amato di più</h2>
          <div style="display: flex; flex-direction: column; gap: 10px;">
            {#each topTracks.slice(0, 5) as track, idx}
              <div class="row-between" style="padding: 10px 14px; border-radius: 14px; background: rgba(255,255,255,0.06);">
                <div style="display: flex; align-items: center; gap: 12px; min-width: 0;">
                  <strong style="color: #6ef7b2; width: 22px;">#{idx + 1}</strong>
                  <div style="min-width: 0;">
                    <div class="track-title">{track.title}</div>
                    <div class="track-sub">{track.artist}</div>
                  </div>
                </div>
                <span style="color: var(--muted); font-size: 13px; flex-shrink: 0;">{track.plays} ascolti</span>
              </div>
            {/each}
            {#if !topTracks.length}
              <p style="color: var(--muted);">Inizia ad ascoltare dalla Home o dalla Libreria per popolare la tua Top 5.</p>
            {/if}
          </div>
        </div>
      {:else if slide === 4}
        <div class="glass-panel" style="padding: 28px; width: 100%; max-width: 580px;">
          <p class="eyebrow">ARTISTA #1 & TOP 5 ARTISTI</p>
          <h2 style="margin: 4px 0 16px;">{topArtists[0]?.name ?? "I tuoi artisti principali"}</h2>
          <div style="display: flex; flex-direction: column; gap: 10px;">
            {#each topArtists.slice(0, 5) as art, idx}
              <div class="row-between" style="padding: 10px 14px; border-radius: 14px; background: rgba(255,255,255,0.06);">
                <span><strong style="color: #76b8ff;">#{idx + 1}</strong> &nbsp;{art.name}</span>
                <span style="color: var(--muted); font-size: 13px;">{Math.round(art.minutes)} min • {art.plays} brani</span>
              </div>
            {/each}
            {#if !topArtists.length}
              <p style="color: var(--muted);">Nessun artista registrato finora.</p>
            {/if}
          </div>
        </div>
      {:else if slide === 5}
        <div class="glass-panel" style="padding: 34px; width: 100%; max-width: 560px; text-align: center;">
          <p class="eyebrow" style="color: #e879f9;">MOOD FOR YOU</p>
          <h2 style="font-size: 34px; margin: 10px 0;">{moodTitle}</h2>
          <p style="color: var(--muted); font-size: 15px; margin: 0;">{moodDesc}</p>
        </div>
      {:else}
        <div class="glass-panel" style="padding: 30px; width: 100%; max-width: 580px;">
          <div class="row-between" style="margin-bottom: 14px;">
            <div>
              <p class="eyebrow">SPITIFY WRAPPED 2026</p>
              <h2 style="margin: 2px 0 0;">Il tuo Poster Ufficiale</h2>
            </div>
            <div class="glass-pill" style="padding: 6px 14px; font-weight: 800; color: #6ef7b2;">
              {Math.max(1, Math.round(totalMinutes))} min
            </div>
          </div>
          <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 14px; margin-bottom: 18px;">
            <div style="padding: 14px; border-radius: 16px; background: rgba(255,255,255,0.06);">
              <p class="eyebrow">BRANO #1</p>
              <strong>{topTracks[0]?.title ?? "Pronto a iniziare"}</strong>
              <div class="track-sub">{topTracks[0]?.artist ?? "Spitify Desktop"}</div>
            </div>
            <div style="padding: 14px; border-radius: 16px; background: rgba(255,255,255,0.06);">
              <p class="eyebrow">PERSONALITÀ</p>
              <strong>{moodTitle}</strong>
              <div class="track-sub">{topArtists[0]?.name ?? "Audio Pure"}</div>
            </div>
          </div>
          <div style="display: flex; gap: 10px; flex-wrap: wrap;">
            <button class="btn-primary" onclick={() => void shareSummary()}>Condividi Immagine / Riepilogo</button>
            <button class="btn-glass" onclick={onCreateParty}>Crea Party d'Ascolto</button>
          </div>
          {#if shareNotice}
            <p style="margin: 12px 0 0; color: #6ef7b2; font-size: 13px;">{shareNotice}</p>
          {/if}
        </div>
      {/if}
    </div>
  </div>
</div>
