<script lang="ts">
  import { INSTRUMENTS, type ChordSnapshot, type InstrumentId } from "./audioEngine";

  let {
    instrumentId,
    trackTitle,
    trackArtist,
    artworkUrl = null,
    playing = false,
    playhead = 0,
    duration = 0,
    chord,
    bpm = 120,
    colorMode = "adaptive",
    stavesMode = "auto",
    scrollDirection = "vertical",
    offsetSec = 0,
    metronomeOn = false,
    onToggleMetronome = () => {},
    onOffsetChange = (_delta: number) => {},
    onTogglePlay,
    onPrev,
    onNext,
    onSeek,
    onClose,
  }: {
    instrumentId: InstrumentId;
    trackTitle: string;
    trackArtist: string;
    artworkUrl?: string | null;
    playing: boolean;
    playhead: number;
    duration: number;
    chord: ChordSnapshot;
    bpm: number;
    colorMode?: "white" | "black" | "adaptive";
    stavesMode?: "auto" | "single" | "double";
    scrollDirection?: "vertical" | "horizontal";
    offsetSec?: number;
    metronomeOn?: boolean;
    onToggleMetronome?: () => void;
    onOffsetChange?: (deltaSec: number) => void;
    onTogglePlay: () => void;
    onPrev: () => void;
    onNext: () => void;
    onSeek: (sec: number) => void;
    onClose: () => void;
  } = $props();

  let menuOpen = $state(false);
  const meta = $derived(INSTRUMENTS.find((x) => x.id === instrumentId) ?? INSTRUMENTS[0]);
  const syncedHead = $derived(Math.max(0, playhead + offsetSec));
  const beatFloat = $derived((syncedHead * 1000) / (60000 / Math.max(60, bpm)));
  const beatIndex = $derived(Math.floor(beatFloat) % 4);
  const doubleStaff = $derived(stavesMode === "double" || (stavesMode === "auto" && instrumentId === "piano"));
  const ink = $derived(colorMode === "black" ? "#121216" : "#ffffff");
  const panelBg = $derived(colorMode === "black" ? "rgba(255,255,255,0.58)" : "rgba(255,255,255,0.14)");
  const pianoKeys = Array.from({ length: 12 }, (_, i) => i);
  const blackSet = new Set([1, 3, 6, 8, 10]);
  const keyNames = ["C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"];
  const stringNames = ["E", "B", "G", "D", "A", "E"];

  function fmt(s: number) {
    if (!Number.isFinite(s) || s < 0) return "0:00";
    const m = Math.floor(s / 60);
    const r = Math.floor(s % 60);
    return `${m}:${String(r).padStart(2, "0")}`;
  }
</script>

<div class="overlay-full" style="padding: 20px 28px;" role="dialog" aria-label="Spartito {meta.name}">
  {#if artworkUrl}
    <!-- Keep album artwork bright and clearly visible behind Liquid Glass score -->
    <div
      style="
        position: fixed;
        inset: -24px;
        background-image: url('{artworkUrl}');
        background-size: cover;
        background-position: center;
        filter: blur(28px) saturate(1.25) brightness(0.76);
        z-index: -1;
      "
    ></div>
  {/if}

  <div style="width: min(960px, 100%); margin: 0 auto; display: flex; flex-direction: column; gap: 14px; height: 100%;">
    <div class="glass-panel row-between" style="padding: 10px 16px;">
      <div style="display: flex; align-items: center; gap: 12px; min-width: 0;">
        <div class="mini-art">
          {#if artworkUrl}<img src={artworkUrl} alt="" />{:else}<span>♪</span>{/if}
        </div>
        <div style="min-width: 0;">
          <div style="font-size: 12px; font-weight: 800; color: var(--accent);">
            {meta.name} • {meta.subtitle}
          </div>
          <div class="track-title">{trackTitle} — {trackArtist}</div>
        </div>
      </div>

      <div style="display: flex; align-items: center; gap: 8px; flex-shrink: 0; position: relative;">
        <button
          class="btn-glass-circle"
          style="width: 38px; height: 38px; border-color: {metronomeOn ? 'var(--accent)' : ''}; background: {metronomeOn ? 'rgba(224,109,122,0.34)' : ''};"
          onclick={onToggleMetronome}
          title="Metronomo {bpm} BPM"
          aria-label="Metronomo sincronizzato"
        >
          ♩
        </button>
        <button class="btn-glass-circle" style="width: 38px; height: 38px;" onclick={onPrev} title="Precedente">⏮</button>
        <button class="btn-primary" style="height: 38px;" onclick={onTogglePlay}>
          {playing ? "⏸ Pausa" : "▶ Riproduci"}
        </button>
        <button class="btn-glass-circle" style="width: 38px; height: 38px;" onclick={onNext} title="Successivo">⏭</button>
        <button class="btn-glass-circle" style="width: 38px; height: 38px;" onclick={() => (menuOpen = !menuOpen)} title="Anticipa / Ritarda">⋮</button>
        {#if menuOpen}
          <div class="glass-panel" style="position: absolute; top: 46px; right: 44px; z-index: 40; padding: 10px; min-width: 220px; display: flex; flex-direction: column; gap: 6px;">
            <div style="font-size: 11px; font-weight: 800; opacity: 0.78;">Sync: {offsetSec >= 0 ? `+${offsetSec.toFixed(1)}s` : `${offsetSec.toFixed(1)}s`}</div>
            <button class="btn-glass" style="height: 32px;" onclick={() => onOffsetChange(-0.5)}>Anticipa (-0.5s)</button>
            <button class="btn-glass" style="height: 32px;" onclick={() => onOffsetChange(0.5)}>Ritarda (+0.5s)</button>
            <button class="btn-glass" style="height: 32px;" onclick={() => onOffsetChange(-offsetSec)}>Azzera (0.0s)</button>
          </div>
        {/if}
        <button class="btn-glass-circle" style="width: 38px; height: 38px;" onclick={onClose} title="Chiudi spartito">✕</button>
      </div>
    </div>

    <div style="display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px;">
      <div class="glass-panel" style="padding: 12px 16px; border-color: rgba(224,109,122,0.5);">
        <div class="eyebrow">ACCORDO LIVE</div>
        <strong style="font-size: 20px;">{chord.name}</strong>
      </div>
      <div class="glass-panel" style="padding: 12px 16px;">
        <div class="eyebrow">NOTE SINCRONIZZATE</div>
        <strong style="font-size: 18px;">{chord.notes.join(" • ")}</strong>
      </div>
      <div class="glass-panel" style="padding: 12px 16px;">
        <div class="eyebrow">RITMO BATTUTA</div>
        <strong style="font-size: 18px;">{bpm} BPM • {beatIndex + 1}/4</strong>
      </div>
    </div>

    <div
      class="glass-panel"
      style="flex: 1; padding: 24px; background: {panelBg}; color: {ink}; display: flex; flex-direction: column; gap: 18px; justify-content: center; overflow: {scrollDirection === 'horizontal' ? 'auto hidden' : 'hidden auto'};"
    >
      <!-- Live 5-line / Grand Staff (doppio pentagramma for Piano) -->
      <svg viewBox="0 0 680 {doubleStaff ? 170 : 92}" style="width: {scrollDirection === 'horizontal' ? '680px' : '100%'}; height: {doubleStaff ? '170px' : '92px'}; flex-shrink: 0;">
        {#each [0, 1, 2, 3, 4] as lineIdx}
          <line x1="16" y1={16 + lineIdx * 12} x2="664" y2={16 + lineIdx * 12} stroke={ink} stroke-opacity="0.48" stroke-width="1.4" />
        {/each}
        {#if doubleStaff}
          {#each [0, 1, 2, 3, 4] as lineIdx}
            <line x1="16" y1={96 + lineIdx * 12} x2="664" y2={96 + lineIdx * 12} stroke={ink} stroke-opacity="0.48" stroke-width="1.4" />
          {/each}
          <line x1="16" y1="16" x2="16" y2="144" stroke={ink} stroke-width="3" />
        {/if}
        <line x1={120 + ((beatFloat % 4) / 4) * 460} y1="6" x2={120 + ((beatFloat % 4) / 4) * 460} y2={doubleStaff ? 160 : 82} stroke="var(--accent)" stroke-width="2.5" />
        {#each chord.pianoKeys as pc, nIdx}
          {@const nx = 140 + nIdx * 96}
          {@const ny = 60 - (pc % 5) * 9}
          <circle cx={nx} cy={ny} r="7" fill="var(--accent)" />
          <line x1={nx + 6} y1={ny} x2={nx + 6} y2={ny - 26} stroke="var(--accent)" stroke-width="2" />
          {#if doubleStaff}
            <circle cx={nx} cy={138 - (pc % 5) * 8} r="6.5" fill={ink} fill-opacity="0.86" />
          {/if}
        {/each}
      </svg>

      {#if instrumentId === "guitar"}
        <div style="display: flex; flex-direction: column; gap: 10px;">
          {#each stringNames as sName, sIdx}
            {@const fret = chord.guitarFrets[5 - sIdx] ?? 0}
            <div style="display: flex; align-items: center; gap: 12px;">
              <strong style="width: 24px; color: var(--accent);">{sName}</strong>
              <div style="flex: 1; height: 2px; background: currentColor; opacity: 0.3; position: relative;">
                <div style="position: absolute; top: -11px; left: {8 + fret * 12}%; padding: 2px 9px; border-radius: 99px; background: var(--accent); color: #fff; font-weight: 800; font-size: 12px; opacity: 1;">
                  {fret}
                </div>
              </div>
            </div>
          {/each}
        </div>
      {:else if instrumentId === "piano"}
        <div style="display: grid; grid-template-columns: repeat(12, 1fr); gap: 6px; height: 120px;">
          {#each pianoKeys as k}
            {@const active = chord.pianoKeys.includes(k)}
            {@const isBlack = blackSet.has(k)}
            <div
              style="
                border-radius: 12px;
                display: flex;
                flex-direction: column;
                justify-content: flex-end;
                align-items: center;
                padding: 10px 4px;
                font-weight: 800;
                font-size: 12px;
                border: 1px solid rgba(255,255,255,0.22);
                background: {active ? 'var(--accent)' : isBlack ? 'rgba(12,16,26,0.9)' : 'rgba(255,255,255,0.2)'};
                color: {active ? '#fff' : ink};
              "
            >
              {keyNames[k]}
            </div>
          {/each}
        </div>
      {:else if instrumentId === "drums"}
        <div style="display: flex; flex-direction: column; gap: 10px;">
          {#each [["Kick", [0, 8, 10]], ["Snare", [4, 12]], ["Hi-Hat", [0, 2, 4, 6, 8, 10, 12, 14]]] as [part, steps]}
            <div style="display: flex; align-items: center; gap: 10px;">
              <strong style="width: 64px; font-size: 13px;">{part}</strong>
              <div style="flex: 1; display: grid; grid-template-columns: repeat(16, 1fr); gap: 4px;">
                {#each Array(16) as _, step}
                  {@const curStep = Math.floor(beatFloat * 4) % 16}
                  {@const hit = (steps as number[]).includes(step)}
                  <div
                    style="
                      height: 26px;
                      border-radius: 6px;
                      background: {curStep === step && playing ? '#ffd166' : hit ? 'var(--accent)' : 'rgba(255,255,255,0.1)'};
                      opacity: {hit || curStep === step ? 0.92 : 0.45};
                    "
                  ></div>
                {/each}
              </div>
            </div>
          {/each}
        </div>
      {/if}
    </div>

    <div class="glass-panel" style="padding: 10px 16px; display: flex; align-items: center; gap: 12px;">
      <span style="font-size: 12px; opacity: 0.8;">{fmt(playhead)}</span>
      <input
        class="slider-clean"
        type="range"
        min="0"
        max={duration || 1}
        step="0.25"
        value={playhead}
        oninput={(e) => onSeek(Number((e.currentTarget as HTMLInputElement).value))}
      />
      <span style="font-size: 12px; opacity: 0.8;">{fmt(duration)}</span>
    </div>
  </div>
</div>