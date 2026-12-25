// Minimal self-contained QR Code SVG generator (ISO/IEC 18004, byte mode, ECC Level L, versions 1-6).
// Zero external dependencies so desktop pairing works offline and in every Tauri target.

type VersionSpec = {
  version: number;
  size: number;
  dataCodewords: number;
  ecCodewords: number;
  alignment: number[];
};

const VERSIONS: VersionSpec[] = [
  { version: 1, size: 21, dataCodewords: 19, ecCodewords: 7, alignment: [] },
  { version: 2, size: 25, dataCodewords: 34, ecCodewords: 10, alignment: [6, 18] },
  { version: 3, size: 29, dataCodewords: 55, ecCodewords: 15, alignment: [6, 22] },
  { version: 4, size: 33, dataCodewords: 80, ecCodewords: 20, alignment: [6, 26] },
  { version: 5, size: 37, dataCodewords: 108, ecCodewords: 26, alignment: [6, 30] },
  { version: 6, size: 41, dataCodewords: 136, ecCodewords: 18, alignment: [6, 34] }, // 2 blocks of 68+18
];

const GF_EXP = new Uint8Array(512);
const GF_LOG = new Uint8Array(256);
(() => {
  let x = 1;
  for (let i = 0; i < 255; i++) {
    GF_EXP[i] = x;
    GF_LOG[x] = i;
    x <<= 1;
    if (x & 0x100) x ^= 0x11d;
  }
  for (let i = 255; i < 512; i++) GF_EXP[i] = GF_EXP[i - 255];
})();

function gfMul(a: number, b: number): number {
  return a === 0 || b === 0 ? 0 : GF_EXP[GF_LOG[a] + GF_LOG[b]];
}

function rsGenerator(degree: number): Uint8Array {
  let poly = new Uint8Array([1]);
  for (let i = 0; i < degree; i++) {
    const next = new Uint8Array(poly.length + 1);
    const factor = GF_EXP[i];
    for (let j = 0; j < poly.length; j++) {
      next[j] ^= poly[j];
      next[j + 1] ^= gfMul(poly[j], factor);
    }
    poly = next;
  }
  return poly;
}

function rsEncode(data: Uint8Array, ecCount: number): Uint8Array {
  const gen = rsGenerator(ecCount);
  const rem = new Uint8Array(data.length + ecCount);
  rem.set(data);
  for (let i = 0; i < data.length; i++) {
    const coef = rem[i];
    if (coef !== 0) {
      for (let j = 1; j < gen.length; j++) {
        rem[i + j] ^= gfMul(gen[j], coef);
      }
    }
  }
  return rem.slice(data.length);
}

function encodeDataCodewords(bytes: Uint8Array, spec: VersionSpec): number[] {
  const bits: number[] = [];
  const push = (val: number, len: number) => {
    for (let i = len - 1; i >= 0; i--) bits.push((val >>> i) & 1);
  };
  // Mode 0100 (byte), 8-bit count (versions 1-9)
  push(0b0100, 4);
  push(bytes.length, 8);
  for (const b of bytes) push(b, 8);
  const maxBits = spec.dataCodewords * 8;
  push(0, Math.min(4, maxBits - bits.length));
  while (bits.length % 8 !== 0) bits.push(0);
  const out: number[] = [];
  for (let i = 0; i < bits.length; i += 8) {
    let v = 0;
    for (let j = 0; j < 8; j++) v = (v << 1) | bits[i + j];
    out.push(v);
  }
  let padIdx = 0;
  while (out.length < spec.dataCodewords) {
    out.push(padIdx++ % 2 === 0 ? 0xec : 0x11);
  }
  return out;
}

function buildCodewordsWithEc(data: number[], spec: VersionSpec): number[] {
  if (spec.version !== 6) {
    const ec = rsEncode(new Uint8Array(data), spec.ecCodewords);
    return [...data, ...ec];
  }
  // Version 6-L uses 2 RS blocks of 68 data + 18 EC codewords each, interleaved.
  const b1 = new Uint8Array(data.slice(0, 68));
  const b2 = new Uint8Array(data.slice(68, 136));
  const ec1 = rsEncode(b1, 18);
  const ec2 = rsEncode(b2, 18);
  const out: number[] = [];
  for (let i = 0; i < 68; i++) out.push(b1[i], b2[i]);
  for (let i = 0; i < 18; i++) out.push(ec1[i], ec2[i]);
  return out;
}

function formatBitsForMask(mask: number): number {
  // ECC L = 01
  const data = (0b01 << 3) | mask;
  let bch = data << 10;
  const poly = 0x537;
  for (let i = 14; i >= 10; i--) {
    if ((bch >>> i) & 1) bch ^= poly << (i - 10);
  }
  return ((data << 10) | bch) ^ 0x5412;
}

export function generateQrMatrix(text: string): boolean[][] {
  const bytes = new TextEncoder().encode(text);
  const spec = VERSIONS.find((v) => bytes.length + 2 <= v.dataCodewords);
  if (!spec) {
    throw new Error(`QR payload too long (${bytes.length} bytes)`);
  }
  const n = spec.size;
  const grid: boolean[][] = Array.from({ length: n }, () => Array(n).fill(false));
  const reserved: boolean[][] = Array.from({ length: n }, () => Array(n).fill(false));

  const set = (r: number, c: number, dark: boolean, lock = true) => {
    if (r < 0 || r >= n || c < 0 || c >= n) return;
    grid[r][c] = dark;
    if (lock) reserved[r][c] = true;
  };

  const placeFinder = (top: number, left: number) => {
    for (let r = -1; r <= 7; r++) {
      for (let c = -1; c <= 7; c++) {
        const rr = top + r;
        const cc = left + c;
        if (rr < 0 || rr >= n || cc < 0 || cc >= n) continue;
        const inOuter = r >= 0 && r <= 6 && c >= 0 && c <= 6;
        const border = r === 0 || r === 6 || c === 0 || c === 6;
        const center = r >= 2 && r <= 4 && c >= 2 && c <= 4;
        set(rr, cc, inOuter && (border || center));
      }
    }
  };
  placeFinder(0, 0);
  placeFinder(0, n - 7);
  placeFinder(n - 7, 0);

  // Timing patterns
  for (let i = 8; i < n - 8; i++) {
    set(6, i, i % 2 === 0);
    set(i, 6, i % 2 === 0);
  }

  // Alignment pattern (bottom-right for versions 2-6)
  if (spec.alignment.length >= 2) {
    const pos = spec.alignment[spec.alignment.length - 1];
    for (let r = -2; r <= 2; r++) {
      for (let c = -2; c <= 2; c++) {
        const dark = Math.max(Math.abs(r), Math.abs(c)) === 2 || (r === 0 && c === 0);
        set(pos + r, pos + c, dark);
      }
    }
  }

  // Dark module
  set(4 * spec.version + 9, 8, true);

  // Reserve format info cells
  for (let i = 0; i < 9; i++) {
    reserved[8][i] = true;
    reserved[i][8] = true;
  }
  for (let i = 0; i < 8; i++) {
    reserved[8][n - 1 - i] = true;
    reserved[n - 1 - i][8] = true;
  }

  // Place data bits (zig-zag)
  const codewords = buildCodewordsWithEc(encodeDataCodewords(bytes, spec), spec);
  const bitStream: boolean[] = [];
  for (const cw of codewords) {
    for (let i = 7; i >= 0; i--) bitStream.push(((cw >>> i) & 1) === 1);
  }
  let bitIdx = 0;
  let goingUp = true;
  for (let col = n - 1; col > 0; col -= 2) {
    if (col === 6) col--;
    for (let step = 0; step < n; step++) {
      const r = goingUp ? n - 1 - step : step;
      for (let dc = 0; dc < 2; dc++) {
        const c = col - dc;
        if (!reserved[r][c]) {
          grid[r][c] = bitIdx < bitStream.length ? bitStream[bitIdx++] : false;
        }
      }
    }
    goingUp = !goingUp;
  }

  const applyFormat = (m: boolean[][], mask: number) => {
    const bits = formatBitsForMask(mask);
    for (let i = 0; i < 15; i++) {
      const bit = ((bits >>> i) & 1) === 1;
      if (i < 6) m[i][8] = bit;
      else if (i < 8) m[i + 1][8] = bit;
      else m[n - 15 + i][8] = bit;

      if (i < 8) m[8][n - 1 - i] = bit;
      else if (i < 9) m[8][7] = bit;
      else m[8][14 - i] = bit;
    }
  };

  const maskFn = (mask: number, r: number, c: number): boolean => {
    switch (mask) {
      case 0: return (r + c) % 2 === 0;
      case 1: return r % 2 === 0;
      case 2: return c % 3 === 0;
      case 3: return (r + c) % 3 === 0;
      case 4: return (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0;
      case 5: return ((r * c) % 2) + ((r * c) % 3) === 0;
      case 6: return (((r * c) % 2) + ((r * c) % 3)) % 2 === 0;
      default: return (((r + c) % 2) + ((r * c) % 3)) % 2 === 0;
    }
  };

  const penalty = (m: boolean[][]): number => {
    let score = 0;
    for (let r = 0; r < n; r++) {
      let run = 1;
      for (let c = 1; c < n; c++) {
        if (m[r][c] === m[r][c - 1]) run++;
        else { if (run >= 5) score += run - 2; run = 1; }
      }
      if (run >= 5) score += run - 2;
    }
    for (let c = 0; c < n; c++) {
      let run = 1;
      for (let r = 1; r < n; r++) {
        if (m[r][c] === m[r - 1][c]) run++;
        else { if (run >= 5) score += run - 2; run = 1; }
      }
      if (run >= 5) score += run - 2;
    }
    return score;
  };

  let bestMatrix = grid;
  let bestScore = Number.POSITIVE_INFINITY;
  for (let mask = 0; mask < 8; mask++) {
    const candidate = grid.map((row, r) =>
      row.map((val, c) => (reserved[r][c] ? val : maskFn(mask, r, c) ? !val : val)),
    );
    applyFormat(candidate, mask);
    const s = penalty(candidate);
    if (s < bestScore) {
      bestScore = s;
      bestMatrix = candidate;
    }
  }
  return bestMatrix;
}

export function generateQrSvgPath(text: string, margin = 2): { viewBox: string; path: string } {
  const matrix = generateQrMatrix(text);
  const size = matrix.length;
  const total = size + margin * 2;
  const parts: string[] = [];
  for (let r = 0; r < size; r++) {
    for (let c = 0; c < size; c++) {
      if (matrix[r][c]) {
        parts.push(`M${c + margin},${r + margin}h1v1h-1z`);
      }
    }
  }
  return { viewBox: `0 0 ${total} ${total}`, path: parts.join("") };
}
