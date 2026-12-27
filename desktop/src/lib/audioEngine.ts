export type InstrumentId =
  | "vocals"
  | "drums"
  | "percussion"
  | "bass"
  | "guitar"
  | "piano"
  | "strings_synth"
  | "synth_lead"
  | "dj_deck";

export interface InstrumentDescriptor {
  id: InstrumentId;
  name: string;
  subtitle: string;
  symbol: string;
}

export const INSTRUMENTS: InstrumentDescriptor[] = [
  { id: "vocals", name: "Voce", subtitle: "Linea melodica & tonalità", symbol: "Voc" },
  { id: "drums", name: "Batteria", subtitle: "Griglia ritmica & groove", symbol: "Drm" },
  { id: "percussion", name: "Percussioni", subtitle: "Rigo ritmico & accenti", symbol: "Prc" },
  { id: "bass", name: "Basso", subtitle: "Chiave di Fa • 4 corde", symbol: "Bas" },
  { id: "guitar", name: "Chitarra", subtitle: "Chiave di Sol • EADGBE", symbol: "Gtr" },
  { id: "piano", name: "Tastiere", subtitle: "Doppio pentagramma Sol+Fa", symbol: "Key" },
  { id: "strings_synth", name: "Archi / Synth", subtitle: "Pentagramma & armonie", symbol: "Str" },
  { id: "synth_lead", name: "Synth Lead", subtitle: "Chiave di Sol • linea synth", symbol: "Syn" },
  { id: "dj_deck", name: "DJ / FX", subtitle: "Pattern elettronico & sweep", symbol: "DJ" },
];

export const EQ_BAND_FREQS = [
  25, 40, 63, 100, 160, 250, 400, 630, 1000, 1600, 2500, 4000, 6300, 10000, 16000,
] as const;

export const EQ_PRESETS: Record<string, number[]> = {
  Flat: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
  "Bass Boost": [6, 5.5, 4.5, 3, 1.5, 0, 0, 0, 0, 0, 0.5, 1, 1.5, 1.5, 1],
  "Vocal Focus": [-2, -2, -1.5, -1, 0, 1.5, 3, 4, 4.5, 4, 2.5, 1, 0, -1, -1.5],
  Rock: [4, 3, 2, 0.5, -1, -1.5, -0.5, 1.5, 2.5, 3, 3.5, 4, 3.5, 3, 2.5],
  Pop: [2, 2.5, 1.5, 0, -1, -1, 0, 2, 3, 3.5, 2.5, 1.5, 1, 1.5, 2],
  Studio: [1.5, 1, 0.5, 0, 0, 0, 0, 0.5, 1, 1.5, 2, 2.5, 2, 1.5, 1.5],
};

export const NOTE_NAMES_IT = [
  "Do", "Do#", "Re", "Mib", "Mi", "Fa", "Fa#", "Sol", "Lab", "La", "Sib", "Si",
] as const;

export interface DetectedInstrument {
  id: InstrumentId;
  confidence: number;
}

export interface ChordSnapshot {
  name: string;
  rootIndex: number;
  quality: "" | "m";
  notes: string[];
  guitarFrets: number[]; // E2 A2 D3 G3 B3 E4
  pianoKeys: number[];
}

export function guitarVoicingFor(root: number, quality: "" | "m"): number[] {
  const open = [4, 9, 2, 7, 11, 4]; // E A D G B E
  const chordTones = quality === "m"
    ? new Set([root, (root + 3) % 12, (root + 7) % 12])
    : new Set([root, (root + 4) % 12, (root + 7) % 12]);
  return open.map((s) => {
    for (let f = 0; f <= 7; f++) {
      if (chordTones.has((s + f) % 12)) return f;
    }
    return 0;
  });
}

export class DesktopAudioEngine {
  private ctx: AudioContext | null = null;
  private source: MediaElementAudioSourceNode | null = null;
  private eqFilters: BiquadFilterNode[] = [];
  private stemBassGain: GainNode | null = null;
  private stemVocalGain: GainNode | null = null;
  private stemDrumGain: GainNode | null = null;
  private stemOtherGain: GainNode | null = null;
  private analyser: AnalyserNode | null = null;
  private masterGain: GainNode | null = null;
  private attachedEl: HTMLMediaElement | null = null;
  private freqBuf: Uint8Array | null = null;
  private prevBins: Float32Array = new Float32Array(31);
  private smoothedInst = new Float32Array(INSTRUMENTS.length);
  private latchedInst = Array<boolean>(INSTRUMENTS.length).fill(false);
  private eqEnabled = true;
  private fluxHistory: Array<{ t: number; v: number; bass: number }> = [];
  private estimatedBpm = 0;
  private estimatedMeter = 4;

  ensureConnected(audioEl: HTMLMediaElement | null): boolean {
    if (!audioEl) return false;
    if (this.attachedEl === audioEl && this.ctx) {
      if (this.ctx.state === "suspended") void this.ctx.resume().catch(() => {});
      return true;
    }
    try {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      const ctx = new AudioCtx();
      const source = ctx.createMediaElementSource(audioEl);

      // Parallel 4-band complementary crossover matching Android StemMixer.cpp
      const lpBass = ctx.createBiquadFilter();
      lpBass.type = "lowpass";
      lpBass.frequency.value = 180;
      const bassGain = ctx.createGain();
      bassGain.gain.value = 1;

      const bpVocal = ctx.createBiquadFilter();
      bpVocal.type = "bandpass";
      bpVocal.frequency.value = 720;
      bpVocal.Q.value = 0.72;
      const vocalGain = ctx.createGain();
      vocalGain.gain.value = 1;

      const bpDrum = ctx.createBiquadFilter();
      bpDrum.type = "bandpass";
      bpDrum.frequency.value = 3200;
      bpDrum.Q.value = 0.78;
      const drumGain = ctx.createGain();
      drumGain.gain.value = 1;

      const hpOther = ctx.createBiquadFilter();
      hpOther.type = "highpass";
      hpOther.frequency.value = 5400;
      const otherGain = ctx.createGain();
      otherGain.gain.value = 1;

      const stemSum = ctx.createGain();
      stemSum.gain.value = 1;

      source.connect(lpBass).connect(bassGain).connect(stemSum);
      source.connect(bpVocal).connect(vocalGain).connect(stemSum);
      source.connect(bpDrum).connect(drumGain).connect(stemSum);
      source.connect(hpOther).connect(otherGain).connect(stemSum);

      // 15-band Equalizer chain
      const filters = EQ_BAND_FREQS.map((hz) => {
        const f = ctx.createBiquadFilter();
        f.type = "peaking";
        f.frequency.value = hz;
        f.Q.value = 1.6;
        f.gain.value = 0;
        return f;
      });
      let node: AudioNode = stemSum;
      for (const f of filters) {
        node.connect(f);
        node = f;
      }

      const analyser = ctx.createAnalyser();
      analyser.fftSize = 2048;
      analyser.smoothingTimeConstant = 0.72;

      const master = ctx.createGain();
      master.gain.value = 1;
      node.connect(analyser);
      analyser.connect(master);
      master.connect(ctx.destination);

      this.ctx = ctx;
      this.source = source;
      this.eqFilters = filters;
      this.stemBassGain = bassGain;
      this.stemVocalGain = vocalGain;
      this.stemDrumGain = drumGain;
      this.stemOtherGain = otherGain;
      this.analyser = analyser;
      this.masterGain = master;
      this.attachedEl = audioEl;
      this.freqBuf = new Uint8Array(analyser.frequencyBinCount);
      return true;
    } catch {
      return false;
    }
  }

  resume() {
    if (this.ctx && this.ctx.state === "suspended") {
      void this.ctx.resume().catch(() => {});
    }
  }

  setEqualizer(enabled: boolean, gainsDb: number[]) {
    this.eqEnabled = enabled;
    const now = this.ctx?.currentTime ?? 0;
    this.eqFilters.forEach((filter, i) => {
      const target = enabled ? Math.max(-12, Math.min(12, gainsDb[i] ?? 0)) : 0;
      filter.gain.setTargetAtTime(target, now, 0.02);
    });
  }

  applyStemLevels(levels: Record<InstrumentId, number>) {
    if (!this.ctx) return;
    const now = this.ctx.currentTime;
    const clamp = (v: number | undefined) => Math.max(0, Math.min(1, v ?? 1));
    const vocals = clamp(levels.vocals);
    const rhythm = clamp(levels.drums) * 0.65 + clamp(levels.percussion) * 0.35;
    const bass = clamp(levels.bass);
    const harmonic = (
      clamp(levels.guitar) * 0.26 +
      clamp(levels.piano) * 0.24 +
      clamp(levels.strings_synth) * 0.18 +
      clamp(levels.synth_lead) * 0.18 +
      clamp(levels.dj_deck) * 0.14
    );

    this.stemVocalGain?.gain.setTargetAtTime(vocals, now, 0.03);
    this.stemDrumGain?.gain.setTargetAtTime(rhythm, now, 0.03);
    this.stemBassGain?.gain.setTargetAtTime(bass, now, 0.03);
    this.stemOtherGain?.gain.setTargetAtTime(harmonic, now, 0.03);
  }

  resetDetection() {
    this.smoothedInst.fill(0);
    this.latchedInst.fill(false);
    this.prevBins.fill(0);
    this.fluxHistory = [];
    this.estimatedBpm = 0;
    this.estimatedMeter = 4;
  }

  sampleAnalysis(): { instruments: DetectedInstrument[]; chord: ChordSnapshot; estimatedBpm: number; estimatedMeter: number } {
    const defaultChord: ChordSnapshot = {
      name: "Do",
      rootIndex: 0,
      quality: "",
      notes: ["Do", "Mi", "Sol"],
      guitarFrets: guitarVoicingFor(0, ""),
      pianoKeys: [0, 4, 7],
    };
    if (!this.analyser || !this.freqBuf || !this.ctx) {
      return { instruments: [], chord: defaultChord, estimatedBpm: this.estimatedBpm || 96, estimatedMeter: this.estimatedMeter };
    }
    this.analyser.getByteFrequencyData(this.freqBuf);

    // Build 31 log bands (20 Hz .. 18 kHz)
    const sampleRate = this.ctx.sampleRate || 44100;
    const binHz = sampleRate / this.analyser.fftSize;
    const rta = new Float32Array(31);
    let totalEnergy = 0;
    for (let b = 0; b < 31; b++) {
      const fLow = 20 * Math.pow(1.245, b);
      const fHigh = fLow * 1.245;
      const iStart = Math.max(1, Math.floor(fLow / binHz));
      const iEnd = Math.min(this.freqBuf.length - 1, Math.ceil(fHigh / binHz));
      let peak = 0;
      for (let i = iStart; i <= iEnd; i++) {
        const val = this.freqBuf[i] / 255;
        if (val > peak) peak = val;
      }
      rta[b] = peak;
      totalEnergy += peak;
    }

    if (totalEnergy > 1.2) {
      const sub = (rta[0] + rta[1] + rta[2] + rta[3]) / 4;
      const bassMid = (rta[4] + rta[5] + rta[6] + rta[7] + rta[8]) / 5;
      const lowMid = (rta[9] + rta[10] + rta[11] + rta[12] + rta[13]) / 5;
      const vocalPresence = (rta[14] + rta[15] + rta[16] + rta[17] + rta[18] + rta[19]) / 6;
      const upperMid = (rta[20] + rta[21] + rta[22] + rta[23]) / 4;
      const highs = (rta[24] + rta[25] + rta[26] + rta[27] + rta[28] + rta[29] + rta[30]) / 7;

      let lowFlux = 0;
      let highFlux = 0;
      for (let i = 0; i <= 7; i++) lowFlux += Math.max(0, rta[i] - this.prevBins[i]);
      for (let i = 20; i <= 29; i++) highFlux += Math.max(0, rta[i] - this.prevBins[i]);

      const rawScores = [
        Math.min(1, vocalPresence * 1.45 + upperMid * 0.45 - highs * 0.2), // vocals
        Math.min(1, sub * 0.7 + highs * 0.75 + lowFlux * 0.9 + highFlux * 0.7), // drums
        Math.min(1, highFlux * 1.1 + upperMid * 0.65 + highs * 0.5 - sub * 0.25), // percussion
        Math.min(1, sub * 1.25 + bassMid * 0.7 - vocalPresence * 0.15), // bass
        Math.min(1, lowMid * 0.9 + upperMid * 0.85 + bassMid * 0.35), // guitar
        Math.min(1, bassMid * 0.7 + lowMid * 0.85 + upperMid * 0.7), // piano
        Math.min(1, lowMid * 0.7 + vocalPresence * 0.65 + highs * 0.35 - highFlux * 0.25), // strings_synth
        Math.min(1, upperMid * 0.95 + vocalPresence * 0.45 + highs * 0.45 - lowFlux * 0.25), // synth_lead
        Math.min(1, sub * 0.55 + highs * 0.9 + highFlux * 0.85 - lowMid * 0.2), // dj_deck
      ];
      for (let i = 0; i < INSTRUMENTS.length; i++) {
        this.smoothedInst[i] = this.smoothedInst[i] === 0
          ? rawScores[i]
          : this.smoothedInst[i] * 0.72 + rawScores[i] * 0.28;
        const enter = i === 0 ? 0.42 : 0.48;
        if (this.smoothedInst[i] >= enter) this.latchedInst[i] = true;
        else if (this.smoothedInst[i] < 0.24) this.latchedInst[i] = false;
      }
      this.prevBins.set(rta);
      const nowMs = performance.now();
      this.fluxHistory.push({ t: nowMs, v: lowFlux * 1.4 + highFlux * 0.7, bass: sub * 0.6 + bassMid * 0.4 });
      if (this.fluxHistory.length > 260) this.fluxHistory.shift();
      if (this.fluxHistory.length >= 40) {
        const t0 = this.fluxHistory[0].t;
        const span = nowMs - t0;
        if (span >= 2200) {
          const stepMs = 20;
          const gSize = Math.floor(span / stepMs);
          const grid = new Float32Array(gSize);
          let p = 0;
          for (let i = 0; i < gSize; i++) {
            const tt = t0 + i * stepMs;
            while (p + 1 < this.fluxHistory.length && this.fluxHistory[p + 1].t < tt) p++;
            grid[i] = this.fluxHistory[p].v;
          }
          const minLag = Math.floor(60000 / (200 * stepMs));
          const maxLag = Math.min(Math.floor(gSize * 0.46), Math.floor(60000 / (60 * stepMs)));
          let bestLag = minLag;
          let bestScore = -1;
          for (let lag = minLag; lag <= maxLag; lag++) {
            let acc = 0;
            const c = gSize - lag;
            for (let i = 0; i < c; i++) acc += grid[i] * grid[i + lag];
            const score = acc / Math.max(1, c);
            if (score > bestScore) { bestScore = score; bestLag = lag; }
          }
          const bpm = Math.round(60000 / (bestLag * stepMs));
          if (bpm >= 60 && bpm <= 200) this.estimatedBpm = bpm;
          // Periodic 3/4 vs 4/4 accent contrast
          const contrast = (m: number) => {
            let down = 0, dn = 0, oth = 0, on = 0;
            for (let k = 0; k * bestLag < gSize; k++) {
              const val = grid[k * bestLag];
              if (k % m === 0) { down += val; dn++; } else { oth += val; on++; }
            }
            return dn && on ? down / dn - oth / on : -1;
          };
          this.estimatedMeter = contrast(3) > contrast(4) * 1.08 ? 3 : 4;
        }
      }
    }

    const instruments: DetectedInstrument[] = [];
    INSTRUMENTS.forEach((desc, i) => {
      if (this.latchedInst[i]) {
        instruments.push({ id: desc.id, confidence: this.smoothedInst[i] });
      }
    });
    instruments.sort((a, b) => {
      if (a.id === "vocals") return -1;
      if (b.id === "vocals") return 1;
      return b.confidence - a.confidence;
    });

    // Derive live 12-tone chromagram from 65 Hz .. 2.1 kHz
    const chroma = new Float32Array(12);
    for (let i = 1; i < this.freqBuf.length; i++) {
      const hz = i * binHz;
      if (hz < 65 || hz > 2100) continue;
      const midi = Math.round(69 + 12 * Math.log2(hz / 440));
      chroma[((midi % 12) + 12) % 12] += this.freqBuf[i] / 255;
    }
    let bestName = "Do";
    let bestRoot = 0;
    let bestQual: "" | "m" = "";
    let bestScore = -1;
    for (let r = 0; r < 12; r++) {
      const maj = chroma[r] + chroma[(r + 4) % 12] * 0.85 + chroma[(r + 7) % 12] * 0.9;
      if (maj > bestScore) {
        bestScore = maj;
        bestRoot = r;
        bestQual = "";
        bestName = NOTE_NAMES_IT[r];
      }
      const min = chroma[r] + chroma[(r + 3) % 12] * 0.85 + chroma[(r + 7) % 12] * 0.9;
      if (min > bestScore) {
        bestScore = min;
        bestRoot = r;
        bestQual = "m";
        bestName = `${NOTE_NAMES_IT[r]}m`;
      }
    }

    const chord: ChordSnapshot = {
      name: bestScore > 0.2 ? bestName : defaultChord.name,
      rootIndex: bestScore > 0.2 ? bestRoot : 0,
      quality: bestScore > 0.2 ? bestQual : "",
      notes: [
        NOTE_NAMES_IT[bestRoot],
        NOTE_NAMES_IT[(bestRoot + (bestQual === "m" ? 3 : 4)) % 12],
        NOTE_NAMES_IT[(bestRoot + 7) % 12],
      ],
      guitarFrets: guitarVoicingFor(bestRoot, bestQual),
      pianoKeys: [bestRoot, (bestRoot + (bestQual === "m" ? 3 : 4)) % 12, (bestRoot + 7) % 12],
    };

    return { instruments, chord, estimatedBpm: this.estimatedBpm || 96, estimatedMeter: this.estimatedMeter };
  }
}

export type ClickKind = "wood" | "beep" | "rimshot" | "cowbell";
export type BeatMode = "accent" | "normal" | "mute";

/**
 * Hardware-locked cyclic Web Audio metronome (`AudioBufferSourceNode` with `loop = true`).
 * Pre-renders a single exact measure cycle at `ctx.sampleRate` (`totalCycleSamples = samplesPerBeat * beatsPerBar`):
 * - Supports 10..800+ BPM (safely clamped up to 6000 BPM in hardware audio synthesis)
 * - Clamps click envelope to 85% of the beat/subdivision span so clicks stay sharp at 800+ BPM
 * - Exact zero silence between clicks — physically impossible to drift.
 */
export class DesktopMetronomeEngine {
  private ctx: AudioContext | null = null;
  private source: AudioBufferSourceNode | null = null;
  private watchTimer: number | null = null;
  private running = false;
  private startedAt = 0;
  private bpm = 120;
  private beatsPerBar = 4;
  private divisions = 1;
  private sound: ClickKind = "wood";
  private beatModes: BeatMode[] = [];
  private lastBeatIdx = -1;
  private beatCb: ((beat: number, accent: boolean) => void) | null = null;

  start(
    bpm: number,
    beatsPerBar: number,
    divisions: number,
    sound: ClickKind,
    onBeat: (beat: number, accent: boolean) => void,
    beatModes: BeatMode[] = [],
  ) {
    this.stop();
    const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
    this.ctx = new AudioCtx();
    void this.ctx.resume().catch(() => {});
    this.bpm = Math.max(10, Math.min(6000, bpm));
    this.beatsPerBar = Math.max(1, beatsPerBar);
    this.divisions = Math.max(1, divisions);
    this.sound = sound;
    this.beatModes = [...beatModes];
    this.beatCb = onBeat;
    this.running = true;
    this.launchCyclicBuffer();
  }

  updateParams(
    bpm: number,
    beatsPerBar: number,
    divisions: number,
    sound: ClickKind,
    beatModes: BeatMode[] = this.beatModes,
  ) {
    const nextBpm = Math.max(10, Math.min(6000, bpm));
    const nextBeats = Math.max(1, beatsPerBar);
    const nextDiv = Math.max(1, divisions);
    const modesChanged =
      beatModes.length !== this.beatModes.length ||
      beatModes.some((m, i) => m !== this.beatModes[i]);
    const changed =
      nextBpm !== this.bpm ||
      nextBeats !== this.beatsPerBar ||
      nextDiv !== this.divisions ||
      sound !== this.sound ||
      modesChanged;
    this.bpm = nextBpm;
    this.beatsPerBar = nextBeats;
    this.divisions = nextDiv;
    this.sound = sound;
    this.beatModes = [...beatModes];
    if (changed && this.running && this.ctx) {
      this.launchCyclicBuffer();
    }
  }

  stop() {
    this.running = false;
    if (this.watchTimer !== null) {
      window.clearInterval(this.watchTimer);
      this.watchTimer = null;
    }
    if (this.source) {
      try { this.source.stop(); } catch { /* noop */ }
      try { this.source.disconnect(); } catch { /* noop */ }
      this.source = null;
    }
    if (this.ctx) {
      void this.ctx.close().catch(() => {});
      this.ctx = null;
    }
    this.lastBeatIdx = -1;
  }

  private launchCyclicBuffer() {
    if (!this.ctx) return;
    if (this.source) {
      try { this.source.stop(); } catch { /* noop */ }
      try { this.source.disconnect(); } catch { /* noop */ }
      this.source = null;
    }
    if (this.watchTimer !== null) {
      window.clearInterval(this.watchTimer);
      this.watchTimer = null;
    }

    const sr = this.ctx.sampleRate || 44100;
    const spb = Math.max(441, Math.round((sr * 60) / this.bpm));
    const totalSamples = spb * this.beatsPerBar;
    const buffer = this.ctx.createBuffer(1, totalSamples, sr);
    const data = buffer.getChannelData(0);

    const accentFreq =
      this.sound === "wood" ? 1200 : this.sound === "beep" ? 1560 : this.sound === "rimshot" ? 1780 : 1040;
    const normalFreq =
      this.sound === "wood" ? 800 : this.sound === "beep" ? 1040 : this.sound === "rimshot" ? 1120 : 680;
    const maxClickSamples = Math.max(24, Math.floor((spb / this.divisions) * 0.85));

    const stamp = (start: number, freq: number, ms: number, gain: number, decay: number) => {
      const rawLen = Math.max(24, Math.round((sr * ms) / 1000));
      const len = Math.min(rawLen, maxClickSamples);
      const effectiveDecay = decay * (len / rawLen);
      const atk = Math.max(1, Math.min(Math.round(sr * 0.0012), Math.floor(len / 4)));
      for (let i = 0; i < len; i++) {
        const idx = start + i;
        if (idx >= totalSamples) break;
        const t = i / sr;
        const env = (i < atk ? i / atk : 1) * Math.exp(-t / effectiveDecay);
        const tone = Math.sin(2 * Math.PI * freq * t) * 0.82 + Math.sin(4 * Math.PI * freq * t) * 0.18;
        data[idx] = Math.max(-0.98, Math.min(0.98, data[idx] + tone * env * gain));
      }
    };

    for (let b = 0; b < this.beatsPerBar; b++) {
      const base = b * spb;
      const mode: BeatMode = this.beatModes[b] ?? (b === 0 ? "accent" : "normal");
      if (mode === "accent") stamp(base, accentFreq, 35, 0.94, 0.009);
      else if (mode === "normal") stamp(base, normalFreq, 30, 0.72, 0.008);
      if (this.divisions > 1) {
        for (let s = 1; s < this.divisions; s++) {
          stamp(Math.round(base + (s * spb) / this.divisions), 600, 18, 0.34, 0.005);
        }
      }
    }

    const src = this.ctx.createBufferSource();
    src.buffer = buffer;
    src.loop = true;
    src.loopStart = 0;
    src.loopEnd = totalSamples / sr;
    src.connect(this.ctx.destination);
    this.startedAt = this.ctx.currentTime + 0.015;
    src.start(this.startedAt);
    this.source = src;
    this.lastBeatIdx = -1;

    const cycleSec = totalSamples / sr;
    const beatSec = spb / sr;
    const pollMs = Math.max(4, Math.min(10, Math.floor((beatSec * 1000) / 3)));
    this.watchTimer = window.setInterval(() => {
      if (!this.running || !this.ctx) return;
      const elapsed = Math.max(0, this.ctx.currentTime - this.startedAt);
      const pos = elapsed % cycleSec;
      const beatIdx = Math.min(this.beatsPerBar - 1, Math.floor(pos / beatSec));
      if (beatIdx !== this.lastBeatIdx) {
        this.lastBeatIdx = beatIdx;
        this.beatCb?.(beatIdx, beatIdx === 0);
      }
    }, pollMs);
  }
}
