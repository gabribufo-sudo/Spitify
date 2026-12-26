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
  let fullSheetOpen = $state(false);
  const meta = $derived(INSTRUMENTS.find((x) => x.id === instrumentId) ?? INSTRUMENTS[0]);
  const syncedHead = $derived(Math.max(0, playhead + offsetSec));
  const safeBpm = $derived(Math.max(60, Math.min(200, bpm || 120)));
  const measureSec = $derived((60 / safeBpm) * 4);
  const measureFloat = $derived(syncedHead / measureSec);
  const beatFloat = $derived(syncedHead / (60 / safeBpm));
  const beatIndex = $derived(Math.floor(beatFloat) % 4);
  const isRhythmic = $derived(instrumentId === "drums" || instrumentId === "percussion" || instrumentId === "dj_deck");
  const isBass = $derived(instrumentId === "bass");
  const doubleStaff = $derived(!isRhythmic && (stavesMode === "double" || (stavesMode === "auto" && instrumentId === "piano")));
  const clefLabel = $derived(
    isRhythmic ? "Rigo Ritmico / Percussioni"
      : doubleStaff ? "Doppio Pentagramma (Sol + Fa)"
      : isBass ? "Chiave di Fa"
      : "Chiave di Sol",
  );
  const isWhitePaper = $derived(colorMode !== "black");
  const paperBg = $derived(isWhitePaper ? "#fcfcfa" : "#141720");
  const sheetInk = $derived(isWhitePaper ? "#141418" : "#ffffff");
  const totalMeasures = $derived(Math.max(8, Math.min(24, Math.round((duration || 96) / measureSec))));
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

  function noteY(step: number, topY: number) {
    return topY + (4 - step * 0.5) * 10;
  }

  function downloadSheetPng() {
    const w = 1240;
    const rows = Math.ceil(totalMeasures / 2);
    const rowH = doubleStaff ? 176 : 112;
    const h = 150 + rows * rowH + 60;
    const c = document.createElement("canvas");
    c.width = w;
    c.height = h;
    const ctx = c.getContext("2d");
    if (!ctx) return;
    ctx.fillStyle = "#ffffff";
    ctx.fillRect(0, 0, w, h);
    ctx.fillStyle = "#141418";
    ctx.textAlign = "center";
    ctx.font = "bold 36px Georgia, serif";
    ctx.fillText(trackTitle, w / 2, 64);
    ctx.font = "18px Georgia, serif";
    ctx.fillStyle = "#52525e";
    ctx.fillText(`${trackArtist}  •  ${meta.name}  •  ♩ = ${safeBpm} BPM`, w / 2, 98);

    ctx.textAlign = "left";
    const leftX = 64;
    const headerW = 76;
    const mW = (w - 128 - headerW) / 2;
    for (let r = 0; r < rows; r++) {
      const y0 = 150 + r * rowH;
      const by0 = y0 + 82;
      ctx.strokeStyle = "#2b2b35";
      ctx.lineWidth = 1.4;
      for (let i = 0; i < 5; i++) {
        ctx.beginPath();
        ctx.moveTo(leftX, y0 + i * 10);
        ctx.lineTo(w - 64, y0 + i * 10);
        ctx.stroke();
        if (doubleStaff) {
          ctx.beginPath();
          ctx.moveTo(leftX, by0 + i * 10);
          ctx.lineTo(w - 64, by0 + i * 10);
          ctx.stroke();
        }
      }
      ctx.fillStyle = "#141418";
      ctx.font = "44px Georgia, serif";
      ctx.fillText(isRhythmic ? "‖" : isBass ? "𝄢" : "𝄞", leftX + 8, y0 + 38);
      if (doubleStaff) {
        ctx.font = "34px Georgia, serif";
        ctx.fillText("𝄢", leftX + 10, by0 + 32);
      }
      for (let m = 0; m < 2; m++) {
        const mIdx = r * 2 + m;
        if (mIdx >= totalMeasures) break;
        const mx = leftX + headerW + m * mW;
        for (let b = 0; b < 4; b++) {
          const nx = mx + (mW / 4) * (b + 0.5);
          const step = ((chord.rootIndex * 7) / 12 + b * 2) % 8;
          const ny = noteY(step, y0);
          ctx.save();
          ctx.translate(nx, ny);
          ctx.rotate(-0.3);
          ctx.beginPath();
          ctx.ellipse(0, 0, 7, 4.8, 0, 0, Math.PI * 2);
          ctx.fill();
          ctx.restore();
          ctx.beginPath();
          ctx.moveTo(nx + 6, ny);
          ctx.lineTo(nx + 6, ny - 30);
          ctx.stroke();
        }
        ctx.beginPath();
        ctx.moveTo(mx + mW, y0);
        ctx.lineTo(mx + mW, doubleStaff ? by0 + 40 : y0 + 40);
        ctx.stroke();
      }
    }
    ctx.textAlign = "center";
    ctx.fillStyle = "#7a7a85";
    ctx.font = "15px Georgia, serif";
    ctx.fillText("Spitify — Spartito Musicale", w / 2, h - 24);
    const a = document.createElement("a");
    a.href = c.toDataURL("image/png");
    a.download = `${trackTitle.replace(/[^a-zA-Z0-9_-]+/g, "_")}_${meta.id}.png`;
    a.click();
  }
</script>

<div class="overlay-full" style="padding: 20px 28px;" role="dialog" aria-label="Spartito {meta.name}">
  {#if artworkUrl}
    <div
      style="
        position: fixed;
        inset: -24px;
        background-image: url('{artworkUrl}');
        background-size: cover;
        background-position: center;
        filter: blur(28px) saturate(1.22) brightness(0.76);
        z-index: -1;
      "
    ></div>
  {/if}

  <div style="width: min(980px, 100%); margin: 0 auto; display: flex; flex-direction: column; gap: 14px; height: 100%;">
    <div class="glass-panel row-between" style="padding: 10px 16px;">
      <div style="display: flex; align-items: center; gap: 12px; min-width: 0;">
        <div class="mini-art">
          {#if artworkUrl}<img src={artworkUrl} alt="" />{:else}<span>♪</span>{/if}
        </div>
        <div style="min-width: 0;">
          <div style="font-size: 12px; font-weight: 800; color: var(--accent);">
            {meta.name} • {clefLabel}
          </div>
          <div class="track-title">{trackTitle} — {trackArtist}</div>
        </div>
      </div>

      <div style="display: flex; align-items: center; gap: 8px; flex-shrink: 0; position: relative;">
        <button class="btn-glass" style="height: 36px; padding: 0 12px; font-weight: 800;" onclick={() => (fullSheetOpen = true)}>
          Foglio Intero & Condividi
        </button>
        <button
          class="btn-glass-circle"
          style="width: 38px; height: 38px; border-color: {metronomeOn ? 'var(--accent)' : ''}; background: {metronomeOn ? 'rgba(224,109,122,0.34)' : ''};"
          onclick={onToggleMetronome}
          title="Metronomo {safeBpm} BPM"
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
        <strong style="font-size: 18px;">{safeBpm} BPM • {beatIndex + 1}/4</strong>
      </div>
    </div>

    <div
      class="glass-panel"
      style="flex: 1; padding: 20px; background: rgba(16, 19, 28, 0.78); color: #ffffff; display: flex; flex-direction: column; gap: 16px; overflow: hidden auto;"
    >
      <!-- Authentic classical sheet music on clean WHITE paper -->
      <div style="background: {paperBg}; color: {sheetInk}; border-radius: 18px; padding: 14px; overflow: {scrollDirection === 'horizontal' ? 'auto hidden' : 'hidden auto'};">
        <svg viewBox="0 0 {Math.max(760, totalMeasures * 190 + 90)} {doubleStaff ? 174 : 102}" style="width: {scrollDirection === 'horizontal' ? `${Math.max(760, totalMeasures * 190 + 90)}px` : '100%'}; min-width: 720px; height: {doubleStaff ? '174px' : '102px'}; display: block;">
          {#each [0, 1, 2, 3, 4] as l}
            <line x1="16" y1={24 + l * 10} x2={totalMeasures * 190 + 76} y2={24 + l * 10} stroke={sheetInk} stroke-opacity="0.72" stroke-width="1.1" />
          {/each}
          {#if doubleStaff}
            {#each [0, 1, 2, 3, 4] as l}
              <line x1="16" y1={104 + l * 10} x2={totalMeasures * 190 + 76} y2={104 + l * 10} stroke={sheetInk} stroke-opacity="0.72" stroke-width="1.1" />
            {/each}
            <line x1="16" y1="24" x2="16" y2="144" stroke={sheetInk} stroke-width="2.6" />
          {/if}
          <text x="24" y="62" font-family="Georgia, serif" font-size="48" fill={sheetInk}>{isRhythmic ? "‖" : isBass ? "𝄢" : "𝄞"}</text>
          {#if doubleStaff}
            <text x="26" y="138" font-family="Georgia, serif" font-size="36" fill={sheetInk}>𝄢</text>
          {/if}
          <text x="58" y="42" font-family="Georgia, serif" font-weight="700" font-size="18" fill={sheetInk}>4</text>
          <text x="58" y="62" font-family="Georgia, serif" font-weight="700" font-size="18" fill={sheetInk}>4</text>

          {#each Array(totalMeasures) as _, mIdx}
            {@const mx = 80 + mIdx * 190}
            <text x={mx + 4} y="15" font-size="10" font-weight="700" fill={sheetInk} opacity="0.65">{mIdx + 1} · {chord.name}</text>
            {#each [0, 1, 2, 3] as b}
              {@const nx = mx + (190 / 4) * (b + 0.5)}
              {@const step = ((chord.rootIndex * 7) / 12 + b * 2) % 8}
              {@const ny = noteY(step, 24)}
              {@const active = Math.abs(mIdx + (b + 0.5) / 4 - measureFloat) < 0.22}
              {#if isRhythmic && (b === 1 || b === 3)}
                <line x1={nx - 5} y1={ny - 5} x2={nx + 5} y2={ny + 5} stroke={active ? "#c24157" : sheetInk} stroke-width="2" />
                <line x1={nx - 5} y1={ny + 5} x2={nx + 5} y2={ny - 5} stroke={active ? "#c24157" : sheetInk} stroke-width="2" />
              {:else}
                <ellipse cx={nx} cy={ny} rx="6.2" ry="4.4" transform="rotate(-18 {nx} {ny})" fill={active ? "#c24157" : sheetInk} />
              {/if}
              <line x1={nx + 5.2} y1={ny} x2={nx + 5.2} y2={ny - 28} stroke={active ? "#c24157" : sheetInk} stroke-width="1.6" />
              {#if doubleStaff}
                {@const by = noteY((step + 2) % 6, 104)}
                <ellipse cx={nx} cy={by} rx="5.8" ry="4.2" transform="rotate(-18 {nx} {by})" fill={active ? "#c24157" : sheetInk} />
              {/if}
            {/each}
            <line x1={mx + 190} y1="24" x2={mx + 190} y2={doubleStaff ? 144 : 64} stroke={sheetInk} stroke-width={mIdx === totalMeasures - 1 ? 2.6 : 1.2} />
          {/each}
          <line x1={80 + Math.min(totalMeasures, measureFloat) * 190} y1="12" x2={80 + Math.min(totalMeasures, measureFloat) * 190} y2={doubleStaff ? 156 : 78} stroke="#c24157" stroke-width="2.6" />
        </svg>
      </div>

      {#if instrumentId === "guitar"}
        <div style="display: flex; flex-direction: column; gap: 10px;">
          {#each stringNames as sName, sIdx}
            {@const fret = chord.guitarFrets[5 - sIdx] ?? 0}
            <div style="display: flex; align-items: center; gap: 12px;">
              <strong style="width: 24px; color: var(--accent);">{sName}</strong>
              <div style="flex: 1; height: 2px; background: currentColor; opacity: 0.3; position: relative;">
                <div style="position: absolute; top: -11px; left: {8 + fret * 12}%; padding: 2px 9px; border-radius: 99px; background: var(--accent); color: #fff; font-weight: 800; font-size: 12px;">
                  {fret}
                </div>
              </div>
            </div>
          {/each}
        </div>
      {:else if instrumentId === "piano"}
        <div style="display: grid; grid-template-columns: repeat(12, 1fr); gap: 6px; height: 112px;">
          {#each pianoKeys as k}
            {@const active = chord.pianoKeys.includes(k)}
            {@const isBlack = blackSet.has(k)}
            <div
              style="border-radius: 12px; display: flex; flex-direction: column; justify-content: flex-end; align-items: center; padding: 10px 4px; font-weight: 800; font-size: 12px; border: 1px solid rgba(255,255,255,0.22); background: {active ? 'var(--accent)' : isBlack ? 'rgba(12,16,26,0.9)' : 'rgba(255,255,255,0.18)'}; color: #fff;"
            >
              {keyNames[k]}
            </div>
          {/each}
        </div>
      {:else if isRhythmic}
        <div style="display: flex; flex-direction: column; gap: 10px;">
          {#each [["Kick", [0, 8, 10]], ["Snare", [4, 12]], ["Hi-Hat / FX", [0, 2, 4, 6, 8, 10, 12, 14]]] as [part, steps]}
            <div style="display: flex; align-items: center; gap: 10px;">
              <strong style="width: 96px; font-size: 13px;">{part}</strong>
              <div style="flex: 1; display: grid; grid-template-columns: repeat(16, 1fr); gap: 4px;">
                {#each Array(16) as _, step}
                  {@const curStep = Math.floor(beatFloat * 4) % 16}
                  {@const hit = (steps as number[]).includes(step)}
                  <div style="height: 24px; border-radius: 6px; background: {curStep === step && playing ? '#ffd166' : hit ? 'var(--accent)' : 'rgba(255,255,255,0.1)'}; opacity: {hit || curStep === step ? 0.92 : 0.45};"></div>
                {/each}
              </div>
            </div>
          {/each}
        </div>
      {/if}
    </div>

    <div class="glass-panel" style="padding: 10px 16px; display: flex; align-items: center; gap: 12px;">
      <span style="font-size: 12px; opacity: 0.8;">{fmt(playhead)}</span>
      <input class="slider-clean" type="range" min="0" max={duration || 1} step="0.25" value={playhead} oninput={(e) => onSeek(Number((e.currentTarget as HTMLInputElement).value))} />
      <span style="font-size: 12px; opacity: 0.8;">{fmt(duration)}</span>
    </div>
  </div>
</div>

{#if fullSheetOpen}
  <div style="position: fixed; inset: 0; z-index: 90; background: #fcfcfa; color: #141418; display: flex; flex-direction: column;">
    <div style="padding: 14px 24px; background: #f3f1ec; display: flex; align-items: center; justify-content: space-between; border-bottom: 1px solid rgba(0,0,0,0.08);">
      <div>
        <div style="font-size: 12px; font-weight: 800; color: #9e4747;">Foglio Intero — {meta.name}</div>
        <div style="font-family: Georgia, serif; font-size: 20px; font-weight: 700;">{trackTitle} · {trackArtist}</div>
      </div>
      <div style="display: flex; gap: 10px;">
        <button style="border: 0; border-radius: 99px; background: #141418; color: #fff; font-weight: 700; padding: 10px 18px; cursor: pointer;" onclick={downloadSheetPng}>
          Condividi PNG
        </button>
        <button style="border: 1px solid rgba(0,0,0,0.18); border-radius: 99px; background: transparent; color: #141418; font-weight: 700; padding: 10px 14px; cursor: pointer;" onclick={() => (fullSheetOpen = false)}>
          ✕ Chiudi
        </button>
      </div>
    </div>
    <div style="flex: 1; overflow-y: auto; padding: 28px; display: flex; flex-direction: column; align-items: center; gap: 18px;">
      <div style="font-family: Georgia, serif; font-size: 28px; font-weight: 700;">{trackTitle}</div>
      <div style="font-family: Georgia, serif; color: #52525e;">{trackArtist}  •  {meta.name}  •  ♩ = {safeBpm} BPM</div>
      {#each Array(Math.ceil(totalMeasures / 2)) as _, rowIdx}
        <svg viewBox="0 0 760 {doubleStaff ? 168 : 96}" style="width: min(760px, 100%); height: auto;">
          {#each [0, 1, 2, 3, 4] as l}
            <line x1="16" y1={24 + l * 10} x2="744" y2={24 + l * 10} stroke="#141418" stroke-opacity="0.72" stroke-width="1.1" />
          {/each}
          {#if doubleStaff}
            {#each [0, 1, 2, 3, 4] as l}
              <line x1="16" y1={98 + l * 10} x2="744" y2={98 + l * 10} stroke="#141418" stroke-opacity="0.72" stroke-width="1.1" />
            {/each}
          {/if}
          <text x="24" y="62" font-family="Georgia, serif" font-size="44" fill="#141418">{isRhythmic ? "‖" : isBass ? "𝄢" : "𝄞"}</text>
          {#each [0, 1] as col}
            {#if rowIdx * 2 + col < totalMeasures}
              {@const mx = 74 + col * 335}
              {#each [0, 1, 2, 3] as b}
                {@const nx = mx + (335 / 4) * (b + 0.5)}
                {@const ny = noteY(((chord.rootIndex * 7) / 12 + b * 2) % 8, 24)}
                <ellipse cx={nx} cy={ny} rx="6" ry="4.2" transform="rotate(-18 {nx} {ny})" fill="#141418" />
                <line x1={nx + 5} y1={ny} x2={nx + 5} y2={ny - 26} stroke="#141418" stroke-width="1.4" />
              {/each}
              <line x1={mx + 335} y1="24" x2={mx + 335} y2={doubleStaff ? 138 : 64} stroke="#141418" stroke-width="1.3" />
            {/if}
          {/each}
        </svg>
      {/each}
    </div>
  </div>
{/if}
