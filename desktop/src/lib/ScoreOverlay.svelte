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
    onTogglePlay: () => void;
    onPrev: () => void;
    onNext: () => void;
    onSeek: (sec: number) => void;
    onClose: () => void;
  } = $props();

  const meta = $derived(INSTRUMENTS.find((x) => x.id === instrumentId) ?? INSTRUMENTS[0]);
  const beatFloat = $derived((Math.max(0, playhead) * 1000) / (60000 / Math.max(60, bpm)));
  const beatIndex = $derived(Math.floor(beatFloat) % 4);
  const pianoKeys = Array.from({ length: 12 }, (_, i) => i);
  const blackSet = new Set([1, 3, 6, 8, 10]);
  const keyNames = ["C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"];
  const stringNames = ["E", "B", "G", "D", "A", "E"]; // High E -> Low E

  function fmt(s: number) {
    if (!Number.isFinite(s) || s < 0) return "0:00";
    const m = Math.floor(s / 60);
    const r = Math.floor(s % 60);
    return `${m}:${String(r).padStart(2, "0")}`;
  }
</script>

<div class="overlay-full" style="padding: 20px 28px;" role="dialog" aria-label="Partitura {meta.name}">
  {#if artworkUrl}
    <div
      style="
        position: fixed;
        inset: -30px;
        background-image: url('{artworkUrl}');
        background-size: cover;
        background-position: center;
        filter: blur(52px) saturate(1.4) brightness(0.42);
        z-index: -1;
      "
    ></div>
  {/if}

  <div style="width: min(920px, 100%); margin: 0 auto; display: flex; flex-direction: column; gap: 14px; height: 100%;">
    <!-- Top Mini Transport Bar matching Lyrics / InstrumentScoreTopBar -->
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

      <div style="display: flex; align-items: center; gap: 8px; flex-shrink: 0;">
        <button class="btn-glass-circle" style="width: 38px; height: 38px;" onclick={onPrev} title="Precedente">⏮</button>
        <button class="btn-primary" style="height: 38px;" onclick={onTogglePlay}>
          {playing ? "❚❚ Pausa" : "▶ Riproduci"}
        </button>
        <button class="btn-glass-circle" style="width: 38px; height: 38px;" onclick={onNext} title="Successivo">⏭</button>
        <button class="btn-glass-circle" style="width: 38px; height: 38px;" onclick={onClose} title="Chiudi partitura">✕</button>
      </div>
    </div>

    <!-- Synchronized chord / notes / beat pills -->
    <div style="display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px;">
      <div class="glass-panel" style="padding: 12px 16px; border-color: rgba(110,247,178,0.45);">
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

    <!-- Per-Instrument Notation Canvas -->
    <div class="glass-panel" style="flex: 1; padding: 24px; display: flex; flex-direction: column; gap: 18px; justify-content: center;">
      {#if instrumentId === "guitar"}
        <p class="eyebrow">DIAGRAMMA & TABLATURA CHITARRA (EADGBE)</p>
        <div style="display: flex; flex-direction: column; gap: 10px;">
          {#each stringNames as sName, sIdx}
            {@const fret = chord.guitarFrets[5 - sIdx] ?? 0}
            <div style="display: flex; align-items: center; gap: 12px;">
              <strong style="width: 24px; color: var(--accent);">{sName}</strong>
              <div style="flex: 1; height: 2px; background: rgba(255,255,255,0.28); position: relative;">
                <div style="position: absolute; top: -11px; left: {8 + fret * 12}%; padding: 2px 9px; border-radius: 99px; background: #6ef7b2; color: #05130c; font-weight: 800; font-size: 12px;">
                  {fret}
                </div>
              </div>
            </div>
          {/each}
        </div>
      {:else if instrumentId === "bass"}
        <p class="eyebrow">LINEE & TABLATURA BASSO (EADG)</p>
        <div style="display: flex; flex-direction: column; gap: 12px;">
          {#each ["G", "D", "A", "E"] as bStr, idx}
            {@const bassFret = idx === 3 ? chord.guitarFrets[0] : idx === 2 ? chord.guitarFrets[1] : 0}
            <div style="display: flex; align-items: center; gap: 12px;">
              <strong style="width: 24px; color: var(--accent-2);">{bStr}</strong>
              <div style="flex: 1; height: 3px; background: rgba(255,255,255,0.26); position: relative;">
                <div style="position: absolute; top: -12px; left: {12 + bassFret * 13}%; padding: 3px 11px; border-radius: 99px; background: var(--accent-2); color: #05101a; font-weight: 800; font-size: 13px;">
                  {bassFret}
                </div>
              </div>
            </div>
          {/each}
        </div>
      {:else if instrumentId === "piano"}
        <p class="eyebrow">TASTIERA SINCRONIZZATA ({chord.name})</p>
        <div style="display: grid; grid-template-columns: repeat(12, 1fr); gap: 6px; height: 150px;">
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
                border: 1px solid rgba(255,255,255,0.2);
                background: {active ? 'linear-gradient(180deg, #6ef7b2, #54d6ff)' : isBlack ? 'rgba(12,16,26,0.9)' : 'rgba(255,255,255,0.14)'};
                color: {active ? '#05130c' : '#fff'};
              "
            >
              {keyNames[k]}
            </div>
          {/each}
        </div>
      {:else if instrumentId === "drums"}
        <p class="eyebrow">GRIGLIA RITMICA BATTERIA (4/4)</p>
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
                      background: {curStep === step && playing ? '#ffd166' : hit ? 'rgba(110,247,178,0.45)' : 'rgba(255,255,255,0.08)'};
                      border: 1px solid {curStep === step ? '#ffd166' : 'rgba(255,255,255,0.1)'};
                    "
                  ></div>
                {/each}
              </div>
            </div>
          {/each}
        </div>
      {:else}
        <p class="eyebrow">{meta.name.toUpperCase()} — PENTAGRAMMA & ARMONIE</p>
        <div style="position: relative; padding: 28px 16px;">
          {#each Array(5) as _, lineIdx}
            <div style="height: 1px; background: rgba(255,255,255,0.28); margin: 14px 0;"></div>
          {/each}
          <div style="display: flex; justify-content: space-around; margin-top: 12px;">
            {#each chord.notes as note, idx}
              <div class="glass-pill" style="padding: 10px 20px; border-color: rgba(110,247,178,0.5);">
                <strong style="color: #6ef7b2;">♪ {note}</strong>
              </div>
            {/each}
          </div>
        </div>
      {/if}
    </div>

    <!-- Bottom Scrub Bar -->
    <div class="glass-panel row-between" style="padding: 10px 18px;">
      <span style="font-size: 12px; color: var(--muted); width: 42px;">{fmt(playhead)}</span>
      <input
        class="slider-clean"
        type="range"
        min="0"
        max={duration || 1}
        step="0.25"
        value={playhead}
        oninput={(e) => onSeek(Number((e.currentTarget as HTMLInputElement).value))}
      />
      <span style="font-size: 12px; color: var(--muted); width: 42px; text-align: right;">{fmt(duration)}</span>
    </div>
  </div>
</div>
