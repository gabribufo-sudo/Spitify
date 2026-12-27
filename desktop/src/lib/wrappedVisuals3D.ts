export type WrappedTrackStat = {
  videoId: string;
  title: string;
  artist: string;
  album?: string;
  artworkUrl?: string | null;
  plays: number;
  minutes: number;
  peakMonthLabel?: string;
  firstPlayedMs?: number;
};

export type WrappedArtistStat = {
  name: string;
  plays: number;
  minutes: number;
  artworkUrl?: string | null;
};

export type WrappedAlbumStat = {
  album: string;
  artist: string;
  artworkUrl?: string | null;
  plays: number;
  minutes: number;
};

export type WrappedArtistCard = {
  rank: number;
  name: string;
  plays: number;
  topFanPct: number;
  artworkUrl: string | null;
  estimatedMinutes: number;
};

export type WrappedAlbumStory = {
  badge: string;
  album: string;
  artist: string;
  artworkUrl: string | null;
  subtitle: string;
  minutes: number;
};

export type WrappedGenreRow = {
  rank: number;
  name: string;
  count: number;
  sampleTrack: WrappedTrackStat | null;
};

export type DesktopWrappedState = {
  wrappedOpensCount: number;
  userDisplayName: string;
  firstTrack: WrappedTrackStat | null;
  firstTrackDateLabel: string;
  minutes: number;
  totalPlays: number;
  distinctGenresCount: number;
  topGenres: WrappedGenreRow[];
  statusHeadline: string;
  statusSummary: string;
  distinctTracksCount: number;
  tracks: WrappedTrackStat[];
  mosaicArtworks: string[];
  albumStories: WrappedAlbumStory[];
  habitatHeadline: string;
  habitatReason: string;
  habitatVibeColor: string;
  habitatFloatingTracks: WrappedTrackStat[];
  distinctArtistsCount: number;
  artistCards: WrappedArtistCard[];
  topArtistArtworkUrl: string | null;
  affinityAreaLabel: string;
  musicalAge: number;
  peakSlotLabel: string;
  bondDescription: string;
  suggestedTrack: WrappedTrackStat | null;
  listeningEraYear: number;
  topGenre: string;
  moodTitle: string;
  moodSubtitle: string;
};

export const WRAPPED_COLORS = {
  green: "#E06D7A",
  lime: "#FFD166",
  pink: "#FF2E93",
  yellow: "#FFD23F",
  violet: "#7C3AED",
  cyan: "#00E5FF",
  orange: "#FF4D2D",
};

const PALETTE_SWATCHES = [
  WRAPPED_COLORS.orange,
  WRAPPED_COLORS.yellow,
  WRAPPED_COLORS.lime,
  WRAPPED_COLORS.cyan,
  WRAPPED_COLORS.violet,
];

function hexToRgba(hex: string, alpha: number): string {
  const clean = hex.replace("#", "");
  const r = parseInt(clean.slice(0, 2), 16);
  const g = parseInt(clean.slice(2, 4), 16);
  const b = parseInt(clean.slice(4, 6), 16);
  return `rgba(${r}, ${g}, ${b}, ${Math.max(0, Math.min(1, alpha)).toFixed(3)})`;
}

export function cleanArtworkUrl(raw?: string | null): string | null {
  const s = raw?.trim();
  if (!s) return null;
  if (s.startsWith("http://") || s.startsWith("https://") || s.startsWith("data:")) return s;
  return null;
}

export function artistInitials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return "S";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
}

export function monogramGradientFor(label: string): [string, string] {
  const pairs: [string, string][] = [
    ["#00E5FF", "#7C3AED"],
    ["#FF2E93", "#FF4D2D"],
    ["#9E4747", "#00E5FF"],
    ["#FFD23F", "#FF2E93"],
    ["#FFD166", "#FF4D2D"],
    ["#7C3AED", "#FF2E93"],
  ];
  let hash = 0;
  const s = label.toLowerCase();
  for (let i = 0; i < s.length; i++) {
    hash = (hash * 31 + s.charCodeAt(i)) | 0;
  }
  return pairs[Math.abs(hash) % pairs.length];
}

export function formatItalianNumber(n: number): string {
  return Math.max(0, Math.round(n)).toLocaleString("it-IT");
}

function norm(s: string): string {
  return s.trim().replace(/\s+/g, " ").toLowerCase();
}

export function buildDesktopWrappedState(params: {
  totalMinutes: number;
  topTracks: WrappedTrackStat[];
  topArtists: WrappedArtistStat[];
  topAlbums: WrappedAlbumStat[];
  firstTrack: WrappedTrackStat | null;
  listeningHours: number[];
  wrappedOpensCount: number;
  userDisplayName?: string;
}): DesktopWrappedState {
  const currentYear = new Date().getFullYear();
  const {
    totalMinutes,
    topTracks,
    topArtists,
    topAlbums,
    firstTrack,
    listeningHours,
    wrappedOpensCount,
    userDisplayName = "",
  } = params;

  const tracks = topTracks
    .filter((t) => t.title.trim().length > 0)
    .map((t) => ({
      ...t,
      artworkUrl: cleanArtworkUrl(t.artworkUrl),
    }));

  const resolveTrackArt = (title: string, artist: string, existing?: string | null): string | null => {
    const clean = cleanArtworkUrl(existing);
    if (clean) return clean;
    const nt = norm(title);
    const na = norm(artist);
    const exact = tracks.find((t) => norm(t.title) === nt && norm(t.artist) === na && t.artworkUrl);
    if (exact?.artworkUrl) return exact.artworkUrl;
    const byArtist = tracks.find((t) => (norm(t.artist).includes(na) || na.includes(norm(t.artist))) && t.artworkUrl);
    if (byArtist?.artworkUrl) return byArtist.artworkUrl;
    const byAlbum = topAlbums.find((a) => norm(a.artist) === na && cleanArtworkUrl(a.artworkUrl));
    return cleanArtworkUrl(byAlbum?.artworkUrl);
  };

  const resolveArtistArt = (name: string, existing?: string | null): string | null => {
    const clean = cleanArtworkUrl(existing);
    if (clean) return clean;
    const na = norm(name);
    const tMatch = tracks.find((t) => (norm(t.artist).includes(na) || na.includes(norm(t.artist))) && t.artworkUrl);
    if (tMatch?.artworkUrl) return tMatch.artworkUrl;
    const aMatch = topAlbums.find((a) => (norm(a.artist).includes(na) || na.includes(norm(a.artist))) && cleanArtworkUrl(a.artworkUrl));
    return cleanArtworkUrl(aMatch?.artworkUrl);
  };

  const enrichedTracks: WrappedTrackStat[] = tracks.slice(0, 5).map((t) => ({
    ...t,
    artworkUrl: resolveTrackArt(t.title, t.artist, t.artworkUrl),
    peakMonthLabel: t.peakMonthLabel || "quest'anno",
  }));

  const resolvedFirstTrack = firstTrack
    ? {
        ...firstTrack,
        artworkUrl: resolveTrackArt(firstTrack.title, firstTrack.artist, firstTrack.artworkUrl),
      }
    : enrichedTracks[0] ?? null;

  let firstTrackDateLabel = "Il tuo primo brano su Spitify";
  if (resolvedFirstTrack?.firstPlayedMs && resolvedFirstTrack.firstPlayedMs > 0) {
    try {
      const dt = new Date(resolvedFirstTrack.firstPlayedMs);
      const dateStr = dt.toLocaleDateString("it-IT", { day: "numeric", month: "long" });
      const timeStr = dt.toLocaleTimeString("it-IT", { hour: "2-digit", minute: "2-digit" });
      firstTrackDateLabel = `Il giorno ${dateStr} alle ore ${timeStr}`;
    } catch {
      firstTrackDateLabel = "Il tuo primo brano su Spitify";
    }
  }

  const validArtists = topArtists.filter((a) => {
    const l = a.name.trim().toLowerCase();
    return l.length > 0 && l !== "<unknown>" && l !== "unknown" && l !== "artista sconosciuto";
  });

  const totalPlays = Math.max(
    tracks.reduce((sum, t) => sum + Math.max(1, t.plays), 0),
    validArtists.reduce((sum, a) => sum + Math.max(1, a.plays), 0),
  );
  const roundedMinutes = Math.max(
    Math.round(totalMinutes),
    tracks.length > 0 ? Math.max(1, Math.round(tracks.reduce((s, t) => s + t.minutes, 0))) : 0,
  );

  const artistWeight = Math.max(1, validArtists.slice(0, 5).reduce((s, a) => s + Math.max(1, a.plays), 0));
  const denom = Math.max(totalPlays, artistWeight, 1);
  const artistCards: WrappedArtistCard[] = validArtists.slice(0, 5).map((a, idx) => {
    const sharePct = Math.max(1, Math.min(95, Math.round((Math.max(1, a.plays) * 100) / denom)));
    const fanTier =
      idx === 0
        ? Math.max(1, Math.min(15, 100 - sharePct))
        : idx === 1
          ? Math.max(3, Math.min(25, 100 - sharePct))
          : idx === 2
            ? Math.max(6, Math.min(35, 100 - sharePct))
            : Math.max(10, Math.min(48, 100 - sharePct));
    const estMin =
      a.minutes >= 1
        ? Math.round(a.minutes)
        : roundedMinutes > 0
          ? Math.max(1, Math.round((Math.max(1, a.plays) / denom) * roundedMinutes))
          : Math.max(1, a.plays * 3);
    return {
      rank: idx + 1,
      name: a.name,
      plays: Math.max(1, a.plays),
      topFanPct: fanTier,
      artworkUrl: resolveArtistArt(a.name, a.artworkUrl),
      estimatedMinutes: estMin,
    };
  });

  const topGenres: WrappedGenreRow[] = validArtists.slice(0, 5).map((art, idx) => ({
    rank: idx + 1,
    name: `Stile ${art.name.slice(0, 18)}`,
    count: Math.max(1, art.plays),
    sampleTrack: enrichedTracks[idx % Math.max(1, enrichedTracks.length)] ?? null,
  }));
  const topGenre = topGenres[0]?.name ?? "Musica varia";

  const topArtistPlays = artistCards[0]?.plays ?? 0;
  const loyaltyPct = totalPlays > 0 ? Math.min(100, Math.round((topArtistPlays * 100) / totalPlays)) : 0;
  let statusHeadline = "IN PARTENZA";
  let statusSummary = `Inizia ad ascoltare i tuoi brani su Spitify per scoprire la tua intesa musicale del ${currentYear}.`;
  if (loyaltyPct >= 30 && artistCards.length > 0) {
    statusHeadline = "FEDELISSIMO";
    statusSummary = `Dedichi il ${loyaltyPct}% dei tuoi ascolti al tuo artista preferito, con sessioni continue su Spitify.`;
  } else if (validArtists.length >= 6) {
    statusHeadline = "ESPLORATORE";
    statusSummary = `Hai navigato tra ${validArtists.length} artisti diversi quest'anno senza fermarti mai.`;
  } else if (totalPlays > 0) {
    statusHeadline = "ECLETTICO";
    statusSummary = `Alterni i tuoi ${tracks.length} brani tra energia, ritmo e ascolti su Spitify Desktop.`;
  }

  // Album Deck Stories
  const cleanAlbums = topAlbums.filter((a) => a.album.trim().length > 0 && a.album !== "Libreria Desktop");
  const albumStories: WrappedAlbumStory[] = [];
  if (resolvedFirstTrack?.album && resolvedFirstTrack.album !== "Libreria Desktop") {
    albumStories.push({
      badge: "L'Apripista",
      album: resolvedFirstTrack.album,
      artist: resolvedFirstTrack.artist,
      artworkUrl: resolveTrackArt(resolvedFirstTrack.title, resolvedFirstTrack.artist, resolvedFirstTrack.artworkUrl),
      subtitle: `Questo è stato il primo album che hai ascoltato su Spitify nel ${currentYear}.`,
      minutes: Math.max(3, Math.round(roundedMinutes * 0.14)),
    });
  }
  const secondAlb = cleanAlbums[1];
  if (secondAlb && norm(secondAlb.album) !== norm(albumStories[0]?.album ?? "")) {
    albumStories.push({
      badge: "Tutto d'un Fiato",
      album: secondAlb.album,
      artist: secondAlb.artist,
      artworkUrl: resolveTrackArt(secondAlb.album, secondAlb.artist, secondAlb.artworkUrl),
      subtitle: `Hai ascoltato questo album senza pause, brano dopo brano (${secondAlb.plays} ascolti).`,
      minutes: Math.max(3, Math.round(secondAlb.minutes)),
    });
  }
  const topAlb = cleanAlbums[0];
  if (topAlb) {
    const min = Math.max(4, Math.round(topAlb.minutes));
    const filtered = albumStories.filter((s) => norm(s.album) !== norm(topAlb.album));
    albumStories.length = 0;
    albumStories.push(...filtered, {
      badge: "Il tuo album più ascoltato",
      album: topAlb.album,
      artist: topAlb.artist,
      artworkUrl: resolveTrackArt(topAlb.album, topAlb.artist, topAlb.artworkUrl),
      subtitle: `L'hai ascoltato per ${formatItalianNumber(min)} minuti nel ${currentYear}.`,
      minutes: min,
    });
  } else if (albumStories.length === 0 && enrichedTracks[0]) {
    const t0 = enrichedTracks[0];
    albumStories.push({
      badge: "Il tuo disco di riferimento",
      album: t0.album && t0.album.trim().length > 0 ? t0.album : t0.title,
      artist: t0.artist,
      artworkUrl: t0.artworkUrl ?? null,
      subtitle: `Un punto fermo delle tue sessioni su Spitify nel ${currentYear}.`,
      minutes: Math.max(3, Math.round(t0.minutes)),
    });
  }

  // Peak hour slot & Mood
  const nightCount = listeningHours.filter((h) => h >= 22 || h <= 4).length;
  const eveningCount = listeningHours.filter((h) => h >= 18 && h <= 21).length;
  const afternoonCount = listeningHours.filter((h) => h >= 12 && h <= 17).length;
  let peakSlotLabel = "Inizio serata";
  if (listeningHours.length > 0) {
    if (nightCount >= listeningHours.length / 3) peakSlotLabel = "Notte fonda";
    else if (eveningCount >= listeningHours.length / 3) peakSlotLabel = "Inizio serata";
    else if (afternoonCount >= listeningHours.length / 3) peakSlotLabel = "Pomeriggio";
    else peakSlotLabel = "Mattina";
  }

  let moodTitle = "Focus Acustico";
  let moodSubtitle = "Equilibrio tra melodia, dettaglio timbrico e sessioni dedicate.";
  if (totalPlays <= 0) {
    moodTitle = "Pronto a Iniziare";
    moodSubtitle = `Riproduci qualche brano su Spitify per generare il tuo Mood ${currentYear}.`;
  } else if (peakSlotLabel === "Notte fonda") {
    moodTitle = "Energia Notturna";
    moodSubtitle = "Sessioni intense a tarda notte tra atmosfere profonde e bassi avvolgenti.";
  } else if (peakSlotLabel === "Inizio serata") {
    moodTitle = "Energia Live & Groove";
    moodSubtitle = "Stile d'ascolto dinamico tra sessioni strumentali e brani preferiti.";
  }

  const distinctGenresCount = Math.max(1, topGenres.length);
  const musicalAge = Math.max(18, Math.min(42, 21 + (distinctGenresCount % 12)));
  const a1 = artistCards[0]?.name;
  const a2 = artistCards[1]?.name;
  const bondDescription =
    a1 && a2
      ? `Alterni ${a1} e ${a2} senza perdere un colpo. Tra i tuoi ${validArtists.length} artisti trovi un'età musicale di ${musicalAge} anni e affinità massima nelle ore ${peakSlotLabel}.`
      : a1
        ? `${a1} guida la tua identità sonora con un'età musicale di ${musicalAge} anni, al massimo della sintonia nella fascia ${peakSlotLabel}.`
        : "Inizia ad ascoltare su Spitify per scoprire la tua affinità sonora e la fascia oraria ideale.";

  const mosaicArtworks = Array.from(
    new Set(
      [
        ...enrichedTracks.map((t) => t.artworkUrl),
        ...artistCards.map((a) => a.artworkUrl),
        ...tracks.map((t) => t.artworkUrl),
      ].filter((u): u is string => Boolean(u)),
    ),
  ).slice(0, 12);

  const topArtistArtworkUrl =
    artistCards[0]?.artworkUrl ??
    enrichedTracks[0]?.artworkUrl ??
    resolvedFirstTrack?.artworkUrl ??
    mosaicArtworks[0] ??
    null;

  return {
    wrappedOpensCount: Math.max(1, wrappedOpensCount),
    userDisplayName,
    firstTrack: resolvedFirstTrack,
    firstTrackDateLabel,
    minutes: roundedMinutes,
    totalPlays,
    distinctGenresCount,
    topGenres,
    statusHeadline,
    statusSummary,
    distinctTracksCount: tracks.length,
    tracks: enrichedTracks,
    mosaicArtworks,
    albumStories,
    habitatHeadline: "Un palco caldo dove ogni strumento respira vicino a te",
    habitatReason: "Perché prediligi dettagli sonori, linee vocali curate e ritmi autentici.",
    habitatVibeColor: WRAPPED_COLORS.cyan,
    habitatFloatingTracks: enrichedTracks.slice(0, 4),
    distinctArtistsCount: validArtists.length,
    artistCards,
    topArtistArtworkUrl,
    affinityAreaLabel: "Italia",
    musicalAge,
    peakSlotLabel,
    bondDescription,
    suggestedTrack: enrichedTracks[enrichedTracks.length - 1] ?? resolvedFirstTrack,
    listeningEraYear: currentYear,
    topGenre,
    moodTitle,
    moodSubtitle,
  };
}

// ── Pre-allocated 3D Geometries & Film Grain Pattern (zero per-frame alloc) ─

let cachedGrainTile: HTMLCanvasElement | null = null;
function getGrainPattern(ctx: CanvasRenderingContext2D): CanvasPattern | null {
  if (!cachedGrainTile) {
    const size = 128;
    const tile = document.createElement("canvas");
    tile.width = size;
    tile.height = size;
    const tctx = tile.getContext("2d");
    if (tctx) {
      const img = tctx.createImageData(size, size);
      let seed = 2026;
      for (let i = 0; i < img.data.length; i += 4) {
        seed = (seed * 1664525 + 1013904223) >>> 0;
        const lum = 195 + (seed % 60);
        const alpha = 10 + ((seed >> 8) % 16);
        img.data[i] = lum;
        img.data[i + 1] = lum;
        img.data[i + 2] = lum;
        img.data[i + 3] = alpha;
      }
      tctx.putImageData(img, 0, 0);
    }
    cachedGrainTile = tile;
  }
  return ctx.createPattern(cachedGrainTile, "repeat");
}

type GlobeCloud = {
  cosLat: Float32Array;
  sinLat: Float32Array;
  lon: Float32Array;
  colIdx: Uint8Array;
  str: Float32Array;
  count: number;
};

let cachedGlobeCloud: GlobeCloud | null = null;
function getGlobeCloud(): GlobeCloud {
  if (cachedGlobeCloud) return cachedGlobeCloud;
  const blobs: [number, number, number, number][] = [
    [-0.95, 0.72, 0.36, 1.0],
    [-1.45, 0.62, 0.28, 0.8],
    [-1.12, 0.3, 0.22, 0.7],
    [-1.08, -0.24, 0.3, 0.95],
    [-0.84, -0.45, 0.2, 0.8],
    [0.22, 0.86, 0.24, 0.9],
    [0.34, 0.14, 0.34, 1.0],
    [0.52, -0.32, 0.22, 0.85],
    [1.38, 0.72, 0.44, 0.95],
    [1.82, 0.42, 0.32, 0.85],
    [2.12, -0.46, 0.24, 0.85],
  ];
  const tmpCos: number[] = [];
  const tmpSin: number[] = [];
  const tmpLon: number[] = [];
  const tmpCol: number[] = [];
  const tmpStr: number[] = [];
  for (let latStep = -12; latStep <= 12; latStep++) {
    const lat = (latStep / 13.0) * (Math.PI * 0.48);
    const cLat = Math.cos(lat);
    const sLat = Math.sin(lat);
    const lonSamples = Math.max(10, Math.round(36 * cLat));
    for (let j = 0; j < lonSamples; j++) {
      const lonW = (j / lonSamples) * Math.PI * 2 - Math.PI;
      let landField = 0;
      for (let b = 0; b < blobs.length; b++) {
        const [bLon, bLat, rad, weight] = blobs[b];
        const dLon = Math.atan2(Math.sin(lonW - bLon), Math.cos(lonW - bLon));
        const dLat = lat - bLat;
        const dist2 = dLon * dLon * 0.85 + dLat * dLat;
        landField += weight * Math.exp(-dist2 / (rad * rad));
      }
      if (landField <= 0.1) continue;
      tmpCos.push(cLat);
      tmpSin.push(sLat);
      tmpLon.push(lonW);
      tmpCol.push(landField > 0.92 ? 0 : landField > 0.62 ? 1 : landField > 0.36 ? 2 : landField > 0.2 ? 3 : 4);
      tmpStr.push(Math.max(0.2, Math.min(1.0, (landField - 0.1) / 1.35)));
    }
  }
  cachedGlobeCloud = {
    cosLat: new Float32Array(tmpCos),
    sinLat: new Float32Array(tmpSin),
    lon: new Float32Array(tmpLon),
    colIdx: new Uint8Array(tmpCol),
    str: new Float32Array(tmpStr),
    count: tmpCos.length,
  };
  return cachedGlobeCloud;
}

const PARTICLE_COUNT = 28;
const PARTICLE_SEEDS = (() => {
  const arr = new Float32Array(PARTICLE_COUNT * 5);
  let s = 7726;
  const rand = () => {
    s = (s * 1664525 + 1013904223) >>> 0;
    return s / 0xffffffff;
  };
  for (let i = 0; i < PARTICLE_COUNT; i++) {
    const b = i * 5;
    arr[b] = rand();
    arr[b + 1] = rand();
    arr[b + 2] = 0.4 + rand() * 0.9;
    arr[b + 3] = 1.4 + rand() * 2.8;
    arr[b + 4] = rand() * Math.PI * 2;
  }
  return arr;
})();

const WARP_RAY_COUNT = 42;
const WARP_COS = new Float32Array(WARP_RAY_COUNT);
const WARP_SIN = new Float32Array(WARP_RAY_COUNT);
for (let i = 0; i < WARP_RAY_COUNT; i++) {
  const a = (i / WARP_RAY_COUNT) * Math.PI * 2;
  WARP_COS[i] = Math.cos(a);
  WARP_SIN[i] = Math.sin(a);
}
const WARP_PALETTE = [
  WRAPPED_COLORS.lime,
  WRAPPED_COLORS.cyan,
  WRAPPED_COLORS.violet,
  WRAPPED_COLORS.pink,
  WRAPPED_COLORS.yellow,
];

const FOIL_SHARDS = (() => {
  const arr = new Float32Array(36 * 4);
  let s = 20269;
  const rand = () => {
    s = (s * 1664525 + 1013904223) >>> 0;
    return s / 0xffffffff;
  };
  for (let i = 0; i < 36; i++) {
    const b = i * 4;
    arr[b] = rand() * Math.PI * 2;
    arr[b + 1] = 0.4 + rand() * 0.85;
    arr[b + 2] = 4 + rand() * 8;
    arr[b + 3] = rand() * 360;
  }
  return arr;
})();

export function syncCanvasHiDpi(canvas: HTMLCanvasElement): { ctx: CanvasRenderingContext2D; w: number; h: number } | null {
  const w = canvas.clientWidth;
  const h = canvas.clientHeight;
  if (w <= 0 || h <= 0) return null;
  const dpr = Math.min(2, window.devicePixelRatio || 1);
  const pw = Math.round(w * dpr);
  const ph = Math.round(h * dpr);
  if (canvas.width !== pw || canvas.height !== ph) {
    canvas.width = pw;
    canvas.height = ph;
  }
  const ctx = canvas.getContext("2d");
  if (!ctx) return null;
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  return { ctx, w, h };
}

export function getSlideWaveColors(slideIndex: number): { top: string[]; bottom: string[] } {
  const top =
    slideIndex === 0 || slideIndex === 9
      ? [WRAPPED_COLORS.cyan, WRAPPED_COLORS.violet, WRAPPED_COLORS.lime]
      : slideIndex === 1
        ? [WRAPPED_COLORS.green, WRAPPED_COLORS.orange, WRAPPED_COLORS.cyan]
        : slideIndex === 3
          ? [WRAPPED_COLORS.violet, WRAPPED_COLORS.pink, WRAPPED_COLORS.cyan]
          : slideIndex === 7
            ? [WRAPPED_COLORS.pink, WRAPPED_COLORS.cyan, WRAPPED_COLORS.violet]
            : slideIndex === 10
              ? [WRAPPED_COLORS.lime, WRAPPED_COLORS.cyan, WRAPPED_COLORS.violet]
              : slideIndex === 12
                ? [WRAPPED_COLORS.orange, WRAPPED_COLORS.pink, WRAPPED_COLORS.lime]
                : [WRAPPED_COLORS.lime, WRAPPED_COLORS.cyan, WRAPPED_COLORS.pink, WRAPPED_COLORS.violet];

  const bottom =
    slideIndex === 0 || slideIndex === 9
      ? [WRAPPED_COLORS.violet, WRAPPED_COLORS.cyan, WRAPPED_COLORS.pink]
      : slideIndex === 2 || slideIndex === 12
        ? [WRAPPED_COLORS.lime, WRAPPED_COLORS.orange, WRAPPED_COLORS.cyan]
        : [WRAPPED_COLORS.pink, WRAPPED_COLORS.orange, WRAPPED_COLORS.cyan, WRAPPED_COLORS.violet];

  return { top, bottom };
}

export function drawStageSpotlights(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  phase: number,
  beat: number,
  clearCanvas = true,
): void {
  if (clearCanvas) ctx.clearRect(0, 0, w, h);
  const pulse = Math.max(0.45, Math.min(1.18, 0.78 + 0.30 * beat));
  const sway1 = Math.sin(phase * 1.05) * w * 0.14;
  const sway2 = Math.cos(phase * 0.82) * w * 0.16;
  const sway3 = Math.sin(phase * 0.62 + 1.1) * w * 0.11;

  // Soft feathered volumetric cones (layered diffuse + core + radial fade) — zero hard box edges
  const drawFeatheredBeam = (
    topX: number,
    botCenterX: number,
    halfSpread: number,
    c1: string,
    c2: string,
    alpha: number,
  ) => {
    const layers = [
      { mult: 1.55, a: alpha * 0.24 },
      { mult: 1.12, a: alpha * 0.42 },
      { mult: 0.65, a: alpha * 0.62 },
    ];
    for (const layer of layers) {
      const span = halfSpread * layer.mult;
      const g = ctx.createLinearGradient(topX, -20, botCenterX, h * 0.90);
      g.addColorStop(0, hexToRgba(c1, layer.a));
      g.addColorStop(0.45, hexToRgba(c2, layer.a * 0.55));
      g.addColorStop(0.82, hexToRgba(c2, layer.a * 0.12));
      g.addColorStop(1, "rgba(0,0,0,0)");
      ctx.fillStyle = g;
      ctx.beginPath();
      ctx.moveTo(topX - span * 0.10, -28);
      ctx.lineTo(topX + span * 0.10, -28);
      ctx.lineTo(botCenterX + span, h * 0.94);
      ctx.lineTo(botCenterX - span, h * 0.94);
      ctx.closePath();
      ctx.fill();
    }
  };

  drawFeatheredBeam(w * 0.22, w * 0.28 + sway1, w * 0.24, WRAPPED_COLORS.cyan, WRAPPED_COLORS.violet, 0.42 * pulse);
  drawFeatheredBeam(w * 0.78, w * 0.72 + sway2, w * 0.24, WRAPPED_COLORS.pink, WRAPPED_COLORS.yellow, 0.40 * pulse);
  drawFeatheredBeam(w * 0.50, w * 0.50 + sway3, w * 0.20, WRAPPED_COLORS.lime, WRAPPED_COLORS.cyan, 0.28 * pulse);

  const flareR = Math.min(w, h) * 0.16;
  const drawFlare = (fx: number, fy: number, col: string, alpha: number, rad: number) => {
    const fg = ctx.createRadialGradient(fx, fy, 0, fx, fy, rad);
    fg.addColorStop(0, hexToRgba(col, alpha));
    fg.addColorStop(0.5, hexToRgba(col, alpha * 0.28));
    fg.addColorStop(1, "rgba(0,0,0,0)");
    ctx.fillStyle = fg;
    ctx.beginPath();
    ctx.arc(fx, fy, rad, 0, Math.PI * 2);
    ctx.fill();
  };
  drawFlare(w * 0.22, 0, WRAPPED_COLORS.cyan, 0.44 * pulse, flareR);
  drawFlare(w * 0.78, 0, WRAPPED_COLORS.pink, 0.42 * pulse, flareR);
  drawFlare(w * 0.50, -6, WRAPPED_COLORS.lime, 0.30 * pulse, flareR * 0.9);
}

export function drawThermalBackdropAndParticles(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  phase: number,
  beat: number,
  warpPhase: number,
  slideIndex: number,
): void {
  ctx.fillStyle = "#090A0F";
  ctx.fillRect(0, 0, w, h);

  const { top, bottom } = getSlideWaveColors(slideIndex);
  const palette = [...top, ...bottom];
  const intensifyWaves = slideIndex !== 6 && slideIndex !== 7 && slideIndex !== 11;
  const energy = (intensifyWaves ? 1.0 : 0.62) * (0.90 + 0.24 * beat);
  const baseDim = Math.max(w, h);
  const bxArr = [
    0.16 + ((slideIndex * 19) % 37) / 100,
    0.78 - ((slideIndex * 13) % 35) / 100,
    0.28 + ((slideIndex * 23) % 41) / 100,
    0.84 - ((slideIndex * 17) % 39) / 100,
    0.50 + (((slideIndex * 29) % 40) - 20) / 100,
    0.20 + ((slideIndex * 31) % 52) / 100,
  ];
  const byArr = [
    0.14 + ((slideIndex * 11) % 28) / 100,
    0.22 + ((slideIndex * 17) % 30) / 100,
    0.52 + (((slideIndex * 19) % 30) - 15) / 100,
    0.78 - ((slideIndex * 13) % 26) / 100,
    0.86 - ((slideIndex * 23) % 24) / 100,
    0.40 + (((slideIndex * 29) % 36) - 18) / 100,
  ];

  for (let i = 0; i < 6; i++) {
    const c = palette[i % palette.length];
    const speed = 0.65 + (i % 3) * 0.28;
    const dir = i % 2 === 0 ? 1 : -1;
    const angle = phase * speed * dir + i * 1.18 + slideIndex * 0.7;
    const cx = w * bxArr[i] + Math.cos(angle) * w * (0.12 + (i % 3) * 0.04);
    const cy = h * byArr[i] + Math.sin(angle * 0.85) * h * (0.09 + ((i + 1) % 3) * 0.035);
    const rx = Math.max(1, baseDim * (0.44 + (i % 3) * 0.14) * energy);
    const ry = Math.max(1, baseDim * (0.38 + ((i + 1) % 3) * 0.13) * energy);
    ctx.save();
    ctx.translate(cx, cy);
    ctx.scale(rx, ry);
    const grad = ctx.createRadialGradient(0, 0, 0, 0, 0, 1);
    grad.addColorStop(0, hexToRgba(c, intensifyWaves ? 0.56 : 0.36));
    grad.addColorStop(0.36, hexToRgba(c, intensifyWaves ? 0.28 : 0.16));
    grad.addColorStop(0.72, hexToRgba(c, 0.07));
    grad.addColorStop(1, "rgba(0,0,0,0)");
    ctx.fillStyle = grad;
    ctx.fillRect(-1.5, -1.5, 3, 3);
    ctx.restore();
  }
  // Soft top & bottom neon thermal waves vibrating fluidly to the music beat
  const waveAlpha = (intensifyWaves ? 0.42 : 0.24) * (0.75 + 0.45 * beat);
  const topGrad = ctx.createLinearGradient(0, 0, w, 0);
  topGrad.addColorStop(0, hexToRgba(top[0] ?? "#00E5FF", waveAlpha));
  topGrad.addColorStop(0.5, hexToRgba(top[1] ?? "#FF2E93", waveAlpha * 0.85));
  topGrad.addColorStop(1, hexToRgba(top[2] ?? top[0] ?? "#00E5FF", waveAlpha));
  const botGrad = ctx.createLinearGradient(0, 0, w, 0);
  botGrad.addColorStop(0, hexToRgba(bottom[0] ?? "#FF2E93", waveAlpha));
  botGrad.addColorStop(0.5, hexToRgba(bottom[1] ?? "#FFD600", waveAlpha * 0.80));
  botGrad.addColorStop(1, hexToRgba(bottom[2] ?? bottom[0] ?? "#FF2E93", waveAlpha));
  const steps = 24;
  const dx = w / steps;
  for (let layer = 0; layer < 2; layer++) {
    const amp = h * (0.022 + layer * 0.012) * (0.65 + beat * 0.75);
    const freq = 2.0 + layer * 0.85;
    const spd = (layer === 0 ? 1.35 : -1.05) * phase + slideIndex * 0.9;
    const baseTop = h * (0.095 + layer * 0.045 + beat * 0.018);
    ctx.beginPath();
    ctx.moveTo(0, 0);
    ctx.lineTo(0, baseTop);
    for (let s = 0; s <= steps; s++) {
      const norm = s / steps;
      const y = baseTop + Math.sin(norm * Math.PI * freq + spd) * amp +
        Math.cos(norm * Math.PI * freq * 0.65 - spd * 0.8) * amp * 0.45;
      ctx.lineTo(s * dx, y);
    }
    ctx.lineTo(w, 0);
    ctx.closePath();
    ctx.fillStyle = topGrad;
    ctx.globalAlpha = layer === 0 ? 0.58 : 0.32;
    ctx.fill();

    const baseBot = h * (0.905 - layer * 0.045 - beat * 0.018);
    ctx.beginPath();
    ctx.moveTo(0, h);
    ctx.lineTo(0, baseBot);
    for (let s = 0; s <= steps; s++) {
      const norm = s / steps;
      const y = baseBot - Math.sin(norm * Math.PI * freq - spd * 1.1) * amp -
        Math.cos(norm * Math.PI * freq * 0.7 + spd * 0.7) * amp * 0.45;
      ctx.lineTo(s * dx, y);
    }
    ctx.lineTo(w, h);
    ctx.closePath();
    ctx.fillStyle = botGrad;
    ctx.fill();
  }
  ctx.globalAlpha = 1;
  const pattern = getGrainPattern(ctx);
  if (pattern) {
    ctx.fillStyle = pattern;
    ctx.fillRect(0, 0, w, h);
  }

  // Ambient 3D floating particles
  const pCount = slideIndex === 11 ? 20 : PARTICLE_COUNT;
  const particlePalette = ["#FFFFFF", top[0], WRAPPED_COLORS.lime, WRAPPED_COLORS.pink];
  for (let i = 0; i < pCount; i++) {
    const b = i * 5;
    const bx = PARTICLE_SEEDS[b];
    const by = PARTICLE_SEEDS[b + 1];
    const spd = PARTICLE_SEEDS[b + 2];
    const r = PARTICLE_SEEDS[b + 3];
    const off = PARTICLE_SEEDS[b + 4];
    const px = (bx + Math.sin(phase * spd + off) * 0.035) * w;
    const py = (((by - (phase / (Math.PI * 2)) * spd * 0.16) % 1 + 1) % 1) * h;
    const twinkle = 0.35 + 0.65 * ((Math.sin(phase * 2.4 + off) + 1) * 0.5);
    ctx.fillStyle = hexToRgba(particlePalette[i % particlePalette.length], twinkle * 0.42);
    ctx.beginPath();
    ctx.arc(px, py, r * (0.7 + 0.4 * twinkle), 0, Math.PI * 2);
    ctx.fill();
  }

  if (slideIndex === 8) {
    drawStageSpotlights(ctx, w, h, phase, beat, false);
  } else if (slideIndex === 10) {
    const cx = w * 0.5;
    const cy = h * 0.48;
    const maxR = Math.hypot(cx, cy) * 1.12;
    ctx.lineCap = "round";
    for (let i = 0; i < WARP_RAY_COUNT; i++) {
      const p = (warpPhase + i * 0.137) % 1;
      const startR = maxR * (0.06 + p * 0.64);
      const midR = Math.min(maxR, startR + maxR * 0.16);
      const endR = Math.min(maxR, startR + maxR * 0.28);
      const ca = WARP_COS[i];
      const sa = WARP_SIN[i];
      const lw = 2.2 + p * 4.8;
      ctx.strokeStyle = hexToRgba(WARP_PALETTE[i % WARP_PALETTE.length], 0.88 * (1 - p * 0.35));
      ctx.lineWidth = lw;
      ctx.beginPath();
      ctx.moveTo(cx + ca * startR, cy + sa * startR);
      ctx.lineTo(cx + ca * endR, cy + sa * endR);
      ctx.stroke();

      ctx.strokeStyle = hexToRgba("#FFFFFF", 0.65 * (1 - p * 0.4));
      ctx.lineWidth = lw * 0.45;
      ctx.beginPath();
      ctx.moveTo(cx + ca * midR, cy + sa * midR);
      ctx.lineTo(cx + ca * endR, cy + sa * endR);
      ctx.stroke();
    }
  }
}

export function drawThermalGlobe3D(ctx: CanvasRenderingContext2D, w: number, h: number, rotationRad: number): void {
  // Always clear canvas each frame so halo never accumulates into a dark clipped square/octagon
  ctx.clearRect(0, 0, w, h);
  const cloud = getGlobeCloud();
  const r = Math.min(w, h) * 0.41;
  const cx = w * 0.5;
  const cy = h * 0.5;

  // Keep halo strictly within 0.49 * min(w,h) so it fades cleanly to 0 before touching the square edge
  const haloR = Math.min(w, h) * 0.49;
  const halo = ctx.createRadialGradient(cx, cy, r * 0.86, cx, cy, haloR);
  halo.addColorStop(0, hexToRgba(WRAPPED_COLORS.cyan, 0.28));
  halo.addColorStop(0.55, hexToRgba(WRAPPED_COLORS.violet, 0.12));
  halo.addColorStop(1, "rgba(0,0,0,0)");
  ctx.fillStyle = halo;
  ctx.beginPath();
  ctx.arc(cx, cy, haloR, 0, Math.PI * 2);
  ctx.fill();

  ctx.save();
  ctx.beginPath();
  ctx.arc(cx, cy, r, 0, Math.PI * 2);
  ctx.clip();

  const ocean = ctx.createRadialGradient(cx - r * 0.24, cy - r * 0.24, 0, cx, cy, r * 1.18);
  ocean.addColorStop(0, "#1A2F68");
  ocean.addColorStop(0.55, "#0B1430");
  ocean.addColorStop(1, "#040711");
  ctx.fillStyle = ocean;
  ctx.fillRect(cx - r, cy - r, r * 2, r * 2);

  ctx.strokeStyle = hexToRgba(WRAPPED_COLORS.cyan, 0.1);
  ctx.lineWidth = 1;
  ctx.beginPath();
  for (let latDeg = -2; latDeg <= 2; latDeg++) {
    const py = cy + r * (latDeg * 0.28);
    const halfW = Math.sqrt(Math.max(0, r * r - (py - cy) * (py - cy)));
    ctx.moveTo(cx - halfW, py);
    ctx.lineTo(cx + halfW, py);
  }
  ctx.stroke();

  for (let i = 0; i < cloud.count; i++) {
    const cLat = cloud.cosLat[i];
    const sLat = cloud.sinLat[i];
    const lonRel = cloud.lon[i] + rotationRad;
    const z = cLat * Math.cos(lonRel);
    if (z <= 0.02) continue;
    const sx = cx + r * cLat * Math.sin(lonRel);
    const sy = cy - r * sLat;
    const baseR = r * (0.09 + cloud.str[i] * 0.085) * Math.sqrt(z);
    const col = PALETTE_SWATCHES[cloud.colIdx[i]];
    ctx.fillStyle = hexToRgba(col, Math.max(0.06, Math.min(0.28, 0.24 * z)));
    ctx.beginPath();
    ctx.arc(sx, sy, baseR * 1.55, 0, Math.PI * 2);
    ctx.fill();
    ctx.fillStyle = hexToRgba(col, Math.max(0.16, Math.min(0.78, 0.68 * z)));
    ctx.beginPath();
    ctx.arc(sx, sy, baseR * 0.85, 0, Math.PI * 2);
    ctx.fill();
  }

  const rim = ctx.createRadialGradient(cx - r * 0.34, cy - r * 0.34, 0, cx, cy, r * 1.15);
  rim.addColorStop(0, "rgba(255,255,255,0.22)");
  rim.addColorStop(0.5, "rgba(0,0,0,0)");
  rim.addColorStop(1, "rgba(0,0,0,0.52)");
  ctx.fillStyle = rim;
  ctx.fillRect(cx - r, cy - r, r * 2, r * 2);
  ctx.restore();

  const border = ctx.createLinearGradient(cx - r, cy - r, cx + r, cy + r);
  border.addColorStop(0, hexToRgba(WRAPPED_COLORS.cyan, 0.72));
  border.addColorStop(0.5, hexToRgba(WRAPPED_COLORS.pink, 0.42));
  border.addColorStop(1, hexToRgba(WRAPPED_COLORS.lime, 0.55));
  ctx.strokeStyle = border;
  ctx.lineWidth = 1.8;
  ctx.beginPath();
  ctx.arc(cx, cy, r, 0, Math.PI * 2);
  ctx.stroke();
}

export function drawChromeHeart3D(ctx: CanvasRenderingContext2D, w: number, h: number, phase: number): void {
  ctx.clearRect(0, 0, w, h);
  const cx = w * 0.5;
  const cy = h * 0.52;
  const spin = 0.78 + 0.22 * Math.abs(Math.cos(phase * 0.85));
  const s = Math.min(w, h) * 0.38;
  const layers = 7;
  for (let layer = 0; layer < layers; layer++) {
    const depthOffset = (layers - 1 - layer) * (s * 0.044);
    const sx = s * spin;
    ctx.beginPath();
    ctx.moveTo(cx, cy + s * 0.82 + depthOffset);
    ctx.bezierCurveTo(cx - sx * 1.28, cy + s * 0.12 + depthOffset, cx - sx * 1.12, cy - s * 0.88 + depthOffset, cx, cy - s * 0.26 + depthOffset);
    ctx.bezierCurveTo(cx + sx * 1.12, cy - s * 0.88 + depthOffset, cx + sx * 1.28, cy + s * 0.12 + depthOffset, cx, cy + s * 0.82 + depthOffset);
    ctx.closePath();
    if (layer === layers - 1) {
      const shift = Math.sin(phase) * s * 0.8;
      const g = ctx.createLinearGradient(cx - s + shift, cy - s, cx + s + shift * 0.5, cy + s);
      g.addColorStop(0, WRAPPED_COLORS.cyan);
      g.addColorStop(0.25, WRAPPED_COLORS.lime);
      g.addColorStop(0.5, WRAPPED_COLORS.yellow);
      g.addColorStop(0.75, WRAPPED_COLORS.pink);
      g.addColorStop(1, WRAPPED_COLORS.violet);
      ctx.fillStyle = g;
      ctx.fill();
      ctx.strokeStyle = "rgba(255,255,255,0.72)";
      ctx.lineWidth = 1.8;
      ctx.stroke();
    } else {
      ctx.fillStyle = layer % 2 === 0 ? "#1E293B" : "#334155";
      ctx.fill();
    }
  }
}

export function drawMetallicCherries3D(ctx: CanvasRenderingContext2D, w: number, h: number, phase: number): void {
  ctx.clearRect(0, 0, w, h);
  const r = Math.min(w, h) * 0.22;
  const sway = Math.sin(phase * 1.2) * r * 0.12;
  const lx = w * 0.34 + sway;
  const ly = h * 0.67;
  const rx = w * 0.66 + sway * 0.7;
  const ry = h * 0.64;
  const topX = w * 0.53;
  const topY = h * 0.15;

  const stemG = ctx.createLinearGradient(lx, topY, rx, ly);
  stemG.addColorStop(0, WRAPPED_COLORS.cyan);
  stemG.addColorStop(0.5, "#FFFFFF");
  stemG.addColorStop(1, WRAPPED_COLORS.pink);
  ctx.strokeStyle = stemG;
  ctx.lineWidth = 4.6;
  ctx.lineCap = "round";
  ctx.beginPath();
  ctx.moveTo(lx, ly - r * 0.7);
  ctx.quadraticCurveTo(w * 0.42, h * 0.32, topX, topY);
  ctx.moveTo(rx, ry - r * 0.7);
  ctx.quadraticCurveTo(w * 0.58, h * 0.34, topX, topY);
  ctx.stroke();

  const leafG = ctx.createLinearGradient(topX, topY - r * 0.3, topX + r, topY + r * 0.3);
  leafG.addColorStop(0, WRAPPED_COLORS.lime);
  leafG.addColorStop(0.5, WRAPPED_COLORS.cyan);
  leafG.addColorStop(1, WRAPPED_COLORS.green);
  ctx.fillStyle = leafG;
  ctx.beginPath();
  ctx.moveTo(topX, topY);
  ctx.quadraticCurveTo(topX + r * 0.75, topY - r * 0.32, topX + r * 0.95, topY + r * 0.22);
  ctx.quadraticCurveTo(topX + r * 0.28, topY + r * 0.28, topX, topY);
  ctx.fill();

  const sweep = Math.sin(phase) * r * 0.38;
  const drawBerry = (cx: number, cy: number, isLeft: boolean) => {
    const g = ctx.createRadialGradient(cx - r * 0.28 + sweep, cy - r * 0.28, 0, cx, cy, r * 1.45);
    g.addColorStop(0, "#FFFFFF");
    g.addColorStop(0.26, isLeft ? WRAPPED_COLORS.pink : WRAPPED_COLORS.cyan);
    g.addColorStop(0.56, isLeft ? WRAPPED_COLORS.orange : WRAPPED_COLORS.lime);
    g.addColorStop(0.82, isLeft ? WRAPPED_COLORS.lime : WRAPPED_COLORS.pink);
    g.addColorStop(1, isLeft ? "#1A1025" : "#102025");
    ctx.fillStyle = g;
    ctx.beginPath();
    ctx.arc(cx, cy, r, 0, Math.PI * 2);
    ctx.fill();

    ctx.fillStyle = "rgba(255,255,255,0.78)";
    ctx.beginPath();
    ctx.arc(cx - r * 0.35, cy - r * 0.34, r * 0.16, 0, Math.PI * 2);
    ctx.fill();

    ctx.fillStyle = "rgba(255,255,255,0.35)";
    ctx.beginPath();
    ctx.arc(cx + r * 0.32, cy + r * 0.32, r * 0.08, 0, Math.PI * 2);
    ctx.fill();
  };
  drawBerry(lx, ly, true);
  drawBerry(rx, ry, false);
}

export function drawIridescentDice3D(ctx: CanvasRenderingContext2D, w: number, h: number, phase: number): void {
  ctx.clearRect(0, 0, w, h);
  const s = Math.min(w, h) * 0.62;
  const cx = w * 0.5;
  const cy = h * 0.5;
  const tilt = (Math.sin(phase * 1.1) * 14 - 18) * (Math.PI / 180);
  const rad = s * 0.22;

  ctx.save();
  ctx.translate(cx, cy);
  ctx.rotate(tilt);
  ctx.fillStyle = "#182235";
  ctx.beginPath();
  ctx.roundRect(-s * 0.44, -s * 0.42, s, s, rad);
  ctx.fill();

  const g = ctx.createLinearGradient(-s * 0.52, -s * 0.52, s * 0.48, s * 0.48);
  g.addColorStop(0, WRAPPED_COLORS.cyan);
  g.addColorStop(0.35, WRAPPED_COLORS.violet);
  g.addColorStop(0.7, WRAPPED_COLORS.pink);
  g.addColorStop(1, WRAPPED_COLORS.orange);
  ctx.fillStyle = g;
  ctx.beginPath();
  ctx.roundRect(-s * 0.52, -s * 0.52, s, s, rad);
  ctx.fill();
  ctx.strokeStyle = "rgba(255,255,255,0.65)";
  ctx.lineWidth = 1.6;
  ctx.stroke();

  const pipR = s * 0.085;
  const off = s * 0.24;
  const px0 = -s * 0.02;
  const py0 = -s * 0.02;
  const pips = [
    [px0, py0],
    [px0 - off, py0 - off],
    [px0 + off, py0 - off],
    [px0 - off, py0 + off],
    [px0 + off, py0 + off],
  ];
  for (const [px, py] of pips) {
    ctx.fillStyle = "#0A0C12";
    ctx.beginPath();
    ctx.arc(px, py, pipR, 0, Math.PI * 2);
    ctx.fill();
    ctx.fillStyle = "rgba(255,255,255,0.55)";
    ctx.beginPath();
    ctx.arc(px - pipR * 0.28, py - pipR * 0.28, pipR * 0.35, 0, Math.PI * 2);
    ctx.fill();
  }
  ctx.restore();
}

export function drawIridescentPadlock3D(ctx: CanvasRenderingContext2D, w: number, h: number, phase: number): void {
  ctx.clearRect(0, 0, w, h);
  const s = Math.min(w, h);
  const cx = w * 0.5;
  const bodyW = s * 0.56;
  const bodyH = s * 0.44;
  const bodyTop = s * 0.44;
  const tilt = (Math.sin(phase * 0.9) * 12 + 10) * (Math.PI / 180);

  ctx.save();
  ctx.translate(cx, s * 0.55);
  ctx.rotate(tilt);
  ctx.translate(-cx, -s * 0.55);

  const shackleG = ctx.createLinearGradient(cx - bodyW * 0.3, s * 0.16, cx + bodyW * 0.3, s * 0.62);
  shackleG.addColorStop(0, WRAPPED_COLORS.cyan);
  shackleG.addColorStop(0.5, "#FFFFFF");
  shackleG.addColorStop(1, WRAPPED_COLORS.violet);
  ctx.strokeStyle = shackleG;
  ctx.lineWidth = s * 0.09;
  ctx.lineCap = "round";
  ctx.beginPath();
  ctx.ellipse(cx, s * 0.39, bodyW * 0.3, s * 0.23, 0, Math.PI, 0);
  ctx.stroke();

  const bodyG = ctx.createLinearGradient(cx - bodyW * 0.5, bodyTop, cx + bodyW * 0.5, bodyTop + bodyH);
  bodyG.addColorStop(0, "#60A5FA");
  bodyG.addColorStop(0.35, WRAPPED_COLORS.violet);
  bodyG.addColorStop(0.7, WRAPPED_COLORS.pink);
  bodyG.addColorStop(1, WRAPPED_COLORS.cyan);
  ctx.fillStyle = bodyG;
  ctx.beginPath();
  ctx.roundRect(cx - bodyW * 0.5, bodyTop, bodyW, bodyH, s * 0.12);
  ctx.fill();
  ctx.strokeStyle = "rgba(255,255,255,0.6)";
  ctx.lineWidth = 1.4;
  ctx.stroke();

  ctx.fillStyle = "#0A0C12";
  ctx.beginPath();
  ctx.arc(cx, bodyTop + bodyH * 0.42, s * 0.065, 0, Math.PI * 2);
  ctx.fill();
  ctx.beginPath();
  ctx.roundRect(cx - s * 0.025, bodyTop + bodyH * 0.44, s * 0.05, bodyH * 0.3, 3);
  ctx.fill();
  ctx.restore();
}

export function drawFloatingCube3D(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  phase: number,
  colorSeed: number,
): void {
  ctx.clearRect(0, 0, w, h);
  const s = Math.min(w, h) * 0.64;
  const cx = w * 0.5;
  const cy = h * 0.5;
  const tilt = (24 + Math.sin(phase + colorSeed) * 20) * (Math.PI / 180);

  ctx.save();
  ctx.translate(cx, cy);
  ctx.rotate(tilt);
  const g = ctx.createLinearGradient(-s * 0.5, -s * 0.5, s * 0.5, s * 0.5);
  if (colorSeed % 2 === 0) {
    g.addColorStop(0, WRAPPED_COLORS.cyan);
    g.addColorStop(0.5, WRAPPED_COLORS.violet);
    g.addColorStop(1, WRAPPED_COLORS.pink);
  } else {
    g.addColorStop(0, WRAPPED_COLORS.lime);
    g.addColorStop(0.5, WRAPPED_COLORS.cyan);
    g.addColorStop(1, WRAPPED_COLORS.yellow);
  }
  ctx.fillStyle = g;
  ctx.beginPath();
  ctx.roundRect(-s * 0.5, -s * 0.5, s, s, s * 0.24);
  ctx.fill();
  ctx.strokeStyle = "rgba(255,255,255,0.6)";
  ctx.lineWidth = 1.4;
  ctx.stroke();
  ctx.restore();
}

export function drawFoilTearBurst(ctx: CanvasRenderingContext2D, w: number, h: number, progress: number): void {
  ctx.clearRect(0, 0, w, h);
  const p = Math.max(0, Math.min(1, progress));
  if (p <= 0 || p >= 1) return;
  const cx = w * 0.5;
  const cy = h * 0.46;
  const maxR = Math.min(w, h) * 0.62;
  const alpha = Math.max(0, 1 - p);
  const palette = ["#FFFFFF", WRAPPED_COLORS.cyan, WRAPPED_COLORS.pink, WRAPPED_COLORS.lime, WRAPPED_COLORS.yellow];

  for (let i = 0; i < 36; i++) {
    const b = i * 4;
    const ang = FOIL_SHARDS[b];
    const dist = FOIL_SHARDS[b + 1] * maxR * p;
    const sz = FOIL_SHARDS[b + 2];
    const px = cx + Math.cos(ang) * dist;
    const py = cy + Math.sin(ang) * dist + p * p * 110;
    const rot = ((FOIL_SHARDS[b + 3] + p * 280) * Math.PI) / 180;
    ctx.save();
    ctx.translate(px, py);
    ctx.rotate(rot);
    ctx.fillStyle = hexToRgba(palette[i % palette.length], alpha);
    ctx.fillRect(-sz * 0.5, -sz * 0.28, sz, sz * 0.56);
    ctx.restore();
  }
}

async function loadImageForExport(url: string | null): Promise<HTMLImageElement | null> {
  if (!url) return null;
  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = "anonymous";
    const timer = window.setTimeout(() => resolve(null), 2600);
    img.onload = () => {
      window.clearTimeout(timer);
      resolve(img);
    };
    img.onerror = () => {
      window.clearTimeout(timer);
      resolve(null);
    };
    img.src = url;
  });
}

function ellipsize(ctx: CanvasRenderingContext2D, text: string, maxWidth: number): string {
  if (ctx.measureText(text).width <= maxWidth) return text;
  let s = text;
  while (s.length > 1 && ctx.measureText(`${s}…`).width > maxWidth) {
    s = s.slice(0, -1);
  }
  return `${s}…`;
}

export async function exportWrappedPosterPng(snapshot: DesktopWrappedState): Promise<string> {
  const w = 1080;
  const h = 1350;
  const canvas = document.createElement("canvas");
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext("2d");
  if (!ctx) return "Impossibile generare il poster.";

  const heroImg = await loadImageForExport(snapshot.topArtistArtworkUrl);

  // Obsidian thermal background
  const bg = ctx.createLinearGradient(0, 0, w, h);
  bg.addColorStop(0, "#090A10");
  bg.addColorStop(0.48, "#15192E");
  bg.addColorStop(1, "#090A10");
  ctx.fillStyle = bg;
  ctx.fillRect(0, 0, w, h);

  const glowTop = ctx.createRadialGradient(w * 0.22, h * 0.14, 0, w * 0.22, h * 0.14, 520);
  glowTop.addColorStop(0, "rgba(0, 229, 255, 0.34)");
  glowTop.addColorStop(1, "rgba(0, 0, 0, 0)");
  ctx.fillStyle = glowTop;
  ctx.fillRect(0, 0, w, h);

  const glowBot = ctx.createRadialGradient(w * 0.8, h * 0.86, 0, w * 0.8, h * 0.86, 560);
  glowBot.addColorStop(0, "rgba(255, 46, 147, 0.34)");
  glowBot.addColorStop(1, "rgba(0, 0, 0, 0)");
  ctx.fillStyle = glowBot;
  ctx.fillRect(0, 0, w, h);

  // Liquid Glass card frame
  const cardFill = ctx.createLinearGradient(64, 64, w - 64, h - 64);
  cardFill.addColorStop(0, "rgba(26, 31, 48, 0.85)");
  cardFill.addColorStop(0.5, "rgba(16, 19, 30, 0.85)");
  cardFill.addColorStop(1, "rgba(24, 26, 40, 0.85)");
  ctx.fillStyle = cardFill;
  ctx.beginPath();
  ctx.roundRect(64, 64, w - 128, h - 128, 48);
  ctx.fill();

  const cardStroke = ctx.createLinearGradient(64, 64, w - 64, h - 64);
  cardStroke.addColorStop(0, "rgba(255, 255, 255, 0.66)");
  cardStroke.addColorStop(0.35, "rgba(0, 229, 255, 0.55)");
  cardStroke.addColorStop(0.7, "rgba(255, 46, 147, 0.55)");
  cardStroke.addColorStop(1, "rgba(180, 255, 39, 0.45)");
  ctx.strokeStyle = cardStroke;
  ctx.lineWidth = 3.5;
  ctx.stroke();

  ctx.fillStyle = "#00E5FF";
  ctx.font = "900 28px Inter, Segoe UI, system-ui, sans-serif";
  ctx.fillText("IL TUO ANNO IN MUSICA", 116, 134);

  // Hero portrait box
  const hx = 116;
  const hy = 162;
  const hw = w - 232;
  const hh = 430;
  ctx.save();
  ctx.beginPath();
  ctx.roundRect(hx, hy, hw, hh, 34);
  ctx.clip();
  if (heroImg) {
    const scale = Math.max(hw / heroImg.width, hh / heroImg.height);
    const sw = heroImg.width * scale;
    const sh = heroImg.height * scale;
    ctx.drawImage(heroImg, hx + (hw - sw) * 0.5, hy + (hh - sh) * 0.5, sw, sh);
    const scrim = ctx.createLinearGradient(0, hy + hh - 170, 0, hy + hh);
    scrim.addColorStop(0, "rgba(0,0,0,0)");
    scrim.addColorStop(1, "rgba(9,11,18,0.82)");
    ctx.fillStyle = scrim;
    ctx.fillRect(hx, hy, hw, hh);
  } else {
    const fallbackName = snapshot.artistCards[0]?.name ?? "Spitify";
    const grad = ctx.createLinearGradient(hx, hy, hx + hw, hy + hh);
    grad.addColorStop(0, "#00E5FF");
    grad.addColorStop(0.5, "#7C3AED");
    grad.addColorStop(1, "#FF2E93");
    ctx.fillStyle = grad;
    ctx.fillRect(hx, hy, hw, hh);
    ctx.fillStyle = "#FFFFFF";
    ctx.font = "900 146px Inter, Segoe UI, system-ui, sans-serif";
    ctx.textAlign = "center";
    ctx.fillText(artistInitials(fallbackName), hx + hw * 0.5, hy + hh * 0.5 + 48);
    ctx.textAlign = "left";
  }
  const top1Name = snapshot.artistCards[0]?.name ?? "Spitify";
  ctx.fillStyle = "#FFFFFF";
  ctx.font = "900 44px Inter, Segoe UI, system-ui, sans-serif";
  ctx.fillText(ellipsize(ctx, top1Name, hw - 60), hx + 30, hy + hh - 34);
  ctx.restore();

  // Top 5 Artists & Top 5 Tracks
  ctx.fillStyle = "rgba(255,255,255,0.68)";
  ctx.font = "700 24px Inter, Segoe UI, system-ui, sans-serif";
  ctx.fillText("Artisti più ascoltati", 116, 650);
  ctx.fillText("Brani più ascoltati", 560, 650);

  let y = 702;
  for (let i = 0; i < Math.min(5, snapshot.artistCards.length); i++) {
    ctx.fillStyle = "#FFD166";
    ctx.font = "900 30px Inter, Segoe UI, system-ui, sans-serif";
    ctx.fillText(`${i + 1}`, 116, y);
    ctx.fillStyle = "#FFFFFF";
    ctx.font = "700 29px Inter, Segoe UI, system-ui, sans-serif";
    ctx.fillText(ellipsize(ctx, snapshot.artistCards[i].name, 365), 152, y);
    y += 62;
  }

  y = 702;
  for (let i = 0; i < Math.min(5, snapshot.tracks.length); i++) {
    ctx.fillStyle = "#FFD166";
    ctx.font = "900 30px Inter, Segoe UI, system-ui, sans-serif";
    ctx.fillText(`${i + 1}`, 560, y);
    ctx.fillStyle = "#FFFFFF";
    ctx.font = "700 29px Inter, Segoe UI, system-ui, sans-serif";
    ctx.fillText(ellipsize(ctx, snapshot.tracks[i].title, 365), 596, y);
    y += 62;
  }

  // Bottom metrics
  ctx.fillStyle = "rgba(255,255,255,0.68)";
  ctx.font = "700 24px Inter, Segoe UI, system-ui, sans-serif";
  ctx.fillText("Minuti ascoltati", 116, 1054);
  ctx.fillText("Genere più ascoltato", 560, 1054);

  ctx.fillStyle = "#FFFFFF";
  ctx.font = "900 58px Inter, Segoe UI, system-ui, sans-serif";
  ctx.fillText(formatItalianNumber(snapshot.minutes), 116, 1122);

  ctx.fillStyle = "#FFD166";
  ctx.font = "900 40px Inter, Segoe UI, system-ui, sans-serif";
  ctx.fillText(ellipsize(ctx, snapshot.topGenre, 400), 560, 1114);

  // Official 5-bar Spitify mark + wordmark ONLY
  const bx = 122;
  const by = 1212;
  const barHeights = [14, 28, 42, 28, 14];
  ctx.strokeStyle = "#FF6B9D";
  ctx.lineWidth = 7;
  ctx.lineCap = "round";
  for (let i = 0; i < barHeights.length; i++) {
    const x = bx + i * 11;
    ctx.beginPath();
    ctx.moveTo(x, by - barHeights[i] * 0.5);
    ctx.lineTo(x, by + barHeights[i] * 0.5);
    ctx.stroke();
  }
  ctx.fillStyle = "#FFFFFF";
  ctx.font = "900 36px Inter, Segoe UI, system-ui, sans-serif";
  ctx.fillText("Spitify", 192, 1224);

  ctx.fillStyle = "rgba(255,255,255,0.68)";
  ctx.font = "700 24px Inter, Segoe UI, system-ui, sans-serif";
  ctx.textAlign = "right";
  ctx.fillText(`WRAPPED ${new Date().getFullYear()}`, w - 116, 1220);

  // Export PNG file download + clipboard summary fallback
  const dataUrl = canvas.toDataURL("image/png");
  const a = document.createElement("a");
  a.href = dataUrl;
  a.download = "Spitify_Wrapped_2026.png";
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);

  const summary = `Spitify Wrapped ${new Date().getFullYear()} — ${formatItalianNumber(snapshot.minutes)} minuti • Brano #1: ${snapshot.tracks[0]?.title ?? "Spitify"} • Artista #1: ${top1Name}`;
  try {
    await navigator.clipboard.writeText(summary);
    return "Poster PNG salvato e riepilogo copiato!";
  } catch {
    return "Poster PNG Spitify_Wrapped_2026.png salvato!";
  }
}
