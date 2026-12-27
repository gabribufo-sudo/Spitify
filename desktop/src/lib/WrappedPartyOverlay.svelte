<script lang="ts">
  import { onDestroy, onMount } from "svelte";
  import { t } from "./i18n";

  export type PartyParticipant = {
    id: string;
    displayName: string;
    username: string;
    avatarUrl?: string | null;
    totalMinutes: number;
    topTracks: string[];
    topArtists: string[];
    isSelf?: boolean;
  };

  let {
    year,
    participants = [],
    onClose,
  }: {
    year: number;
    participants: PartyParticipant[];
    onClose: () => void;
  } = $props();

  let progress = $state(0);
  let rafId = 0;
  let shareMsg = $state("");

  const sorted = $derived([...participants].sort((a, b) => b.totalMinutes - a.totalMinutes));
  const top3 = $derived(sorted.slice(0, 3));
  const rest = $derived(sorted.slice(3));

  const selfP = $derived(sorted.find((p) => p.isSelf) ?? sorted[0]);
  const others = $derived(sorted.filter((p) => p !== selfP));

  const commonArtists = $derived.by(() => {
    if (!selfP || others.length === 0) return [] as string[];
    const mine = new Map(selfP.topArtists.map((a) => [a.toLowerCase(), a]));
    const found = new Set<string>();
    for (const o of others) {
      for (const a of o.topArtists) {
        const hit = mine.get(a.toLowerCase());
        if (hit) found.add(hit);
      }
    }
    return [...found];
  });

  const commonTracks = $derived.by(() => {
    if (!selfP || others.length === 0) return [] as string[];
    const mine = new Map(selfP.topTracks.map((a) => [a.toLowerCase(), a]));
    const found = new Set<string>();
    for (const o of others) {
      for (const tr of o.topTracks) {
        const hit = mine.get(tr.toLowerCase());
        if (hit) found.add(hit);
      }
    }
    return [...found];
  });

  const affinityPercent = $derived.by(() => {
    const withStats = others.filter((o) => o.topArtists.length > 0 || o.topTracks.length > 0);
    if (!selfP || withStats.length === 0) return 0;
    const artistPool = Math.max(1, new Set([...selfP.topArtists, ...withStats.flatMap((o) => o.topArtists)].map((s) => s.toLowerCase())).size);
    const trackPool = Math.max(1, new Set([...selfP.topTracks, ...withStats.flatMap((o) => o.topTracks)].map((s) => s.toLowerCase())).size);
    const raw = Math.round(((commonArtists.length / Math.min(8, artistPool)) * 0.65 + (commonTracks.length / Math.min(8, trackPool)) * 0.35) * 100);
    return Math.min(100, Math.max(commonArtists.length || commonTracks.length ? 24 : 0, raw));
  });

  function initials(name: string): string {
    const parts = name.trim().split(/\s+/).filter(Boolean);
    if (!parts.length) return "S";
    if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
    return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
  }

  function medalColors(rank: number): { c1: string; c2: string; c3: string; ink: string; label: string } {
    if (rank === 1) return { c1: "#FFF3B0", c2: "#FFD700", c3: "#92400E", ink: "#6B3E00", label: "#FFD700" };
    if (rank === 2) return { c1: "#FFFFFF", c2: "#DCE3EE", c3: "#475569", ink: "#334155", label: "#E2E8F0" };
    return { c1: "#FED7AA", c2: "#CD7F32", c3: "#6B240E", ink: "#4A1D08", label: "#F5B076" };
  }

  function fmt(n: number): string {
    return Math.round(n).toLocaleString("it-IT");
  }

  async function sharePartyPoster() {
    const canvas = document.createElement("canvas");
    canvas.width = 1080;
    canvas.height = 1350;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;
    ctx.fillStyle = "#0a0914";
    ctx.fillRect(0, 0, 1080, 1350);
    const g1 = ctx.createRadialGradient(320, 240, 20, 320, 240, 860);
    g1.addColorStop(0, "rgba(59,29,142,0.72)");
    g1.addColorStop(1, "rgba(10,9,20,0)");
    ctx.fillStyle = g1;
    ctx.fillRect(0, 0, 1080, 1350);
    const g2 = ctx.createRadialGradient(840, 520, 20, 840, 520, 760);
    g2.addColorStop(0, "rgba(255,46,147,0.42)");
    g2.addColorStop(1, "rgba(10,9,20,0)");
    ctx.fillStyle = g2;
    ctx.fillRect(0, 0, 1080, 1350);

    ctx.fillStyle = "#fff";
    ctx.font = "900 58px system-ui, sans-serif";
    ctx.textAlign = "center";
    ctx.fillText(`WRAPPED PARTY ${year}`, 540, 128);
    ctx.fillStyle = "rgba(255,255,255,0.82)";
    ctx.font = "700 28px system-ui, sans-serif";
    ctx.fillText(`${t("party_affinity")}: ${affinityPercent}%`, 540, 178);

    const slots: [number, number, number][] = [[0, 540, 360], [1, 240, 430], [2, 840, 445]];
    for (const [idx, cx, cy] of slots) {
      const person = top3[idx];
      if (!person) continue;
      const avR = idx === 0 ? 88 : 68;
      const medR = idx === 0 ? 54 : 44;
      ctx.beginPath();
      ctx.arc(cx, cy, avR, 0, Math.PI * 2);
      ctx.fillStyle = "#3B1D8E";
      ctx.fill();
      ctx.fillStyle = "#fff";
      ctx.font = `900 ${Math.round(avR * 0.6)}px system-ui, sans-serif`;
      ctx.fillText(initials(person.displayName), cx, cy + avR * 0.22);

      const knotY = cy + avR + 28;
      const rg = ctx.createLinearGradient(cx, cy, cx, knotY);
      rg.addColorStop(0, "#3B1D8E");
      rg.addColorStop(1, "#1E1B4B");
      ctx.fillStyle = rg;
      ctx.beginPath();
      ctx.moveTo(cx - avR * 0.85, cy + avR * 0.16);
      ctx.lineTo(cx - avR * 0.56, cy + avR * 0.16);
      ctx.lineTo(cx + 8, knotY);
      ctx.lineTo(cx - 18, knotY);
      ctx.closePath();
      ctx.fill();
      ctx.beginPath();
      ctx.moveTo(cx + avR * 0.56, cy + avR * 0.16);
      ctx.lineTo(cx + avR * 0.85, cy + avR * 0.16);
      ctx.lineTo(cx + 18, knotY);
      ctx.lineTo(cx - 8, knotY);
      ctx.closePath();
      ctx.fill();

      const mc = medalColors(idx + 1);
      const medCy = knotY + medR + 8;
      const mg = ctx.createLinearGradient(cx - medR, medCy - medR, cx + medR, medCy + medR);
      mg.addColorStop(0, mc.c1);
      mg.addColorStop(0.55, mc.c2);
      mg.addColorStop(1, mc.c3);
      ctx.beginPath();
      ctx.arc(cx, medCy, medR, 0, Math.PI * 2);
      ctx.fillStyle = mg;
      ctx.fill();

      const hs = [0.24, 0.54, 0.84, 0.54, 0.24];
      const xs = [0.18, 0.34, 0.5, 0.66, 0.82];
      ctx.strokeStyle = mc.ink;
      ctx.lineWidth = medR * 0.12;
      ctx.lineCap = "round";
      for (let i = 0; i < 5; i++) {
        const bx = cx - medR * 0.55 + medR * 1.1 * xs[i];
        const bh = medR * 0.48 * hs[i];
        ctx.beginPath();
        ctx.moveTo(bx, medCy - bh);
        ctx.lineTo(bx, medCy + bh);
        ctx.stroke();
      }

      ctx.fillStyle = "#fff";
      ctx.font = "800 30px system-ui, sans-serif";
      ctx.fillText(person.displayName.slice(0, 16), cx, medCy + medR + 46);
      ctx.fillStyle = mc.label;
      ctx.font = "700 24px system-ui, sans-serif";
      ctx.fillText(`${fmt(person.totalMinutes)} min`, cx, medCy + medR + 82);
    }

    ctx.fillStyle = "rgba(255,255,255,0.12)";
    ctx.fillRect(80, 860, 920, 260);
    ctx.textAlign = "left";
    ctx.fillStyle = "#fff";
    ctx.font = "800 30px system-ui, sans-serif";
    ctx.fillText(t("party_common_artists"), 120, 930);
    ctx.fillStyle = "rgba(255,255,255,0.8)";
    ctx.font = "600 24px system-ui, sans-serif";
    ctx.fillText(commonArtists.slice(0, 4).join(" • ") || t("party_none_common"), 120, 976);
    ctx.fillStyle = "#fff";
    ctx.font = "800 30px system-ui, sans-serif";
    ctx.fillText(t("party_common_tracks"), 120, 1044);
    ctx.fillStyle = "rgba(255,255,255,0.8)";
    ctx.font = "600 24px system-ui, sans-serif";
    ctx.fillText(commonTracks.slice(0, 3).join(" • ") || t("party_none_common"), 120, 1090);

    ctx.fillStyle = "#fff";
    ctx.font = "900 38px system-ui, sans-serif";
    ctx.fillText("Spitify", 120, 1264);

    const blob = await new Promise<Blob | null>((res) => canvas.toBlob(res, "image/png"));
    if (blob) {
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `Spitify_Wrapped_Party_${year}.png`;
      a.click();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      shareMsg = "PNG salvato!";
      setTimeout(() => (shareMsg = ""), 2500);
    }
  }

  onMount(() => {
    const start = performance.now();
    const tick = (now: number) => {
      const p = Math.min(1, (now - start) / 1050);
      progress = 1 - Math.pow(1 - p, 3);
      if (p < 1) rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);
  });

  onDestroy(() => {
    if (rafId) cancelAnimationFrame(rafId);
  });
</script>

<div class="party-backdrop">
  <div class="party-glow-a"></div>
  <div class="party-glow-b"></div>

  <div class="party-shell">
    <header class="party-header">
      <button class="party-icon-btn" onclick={onClose} aria-label="Chiudi">←</button>
      <div class="party-brand">
        <svg width="22" height="22" viewBox="0 0 100 100" aria-hidden="true">
          <defs>
            <linearGradient id="spitifyPartyGrad" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0%" stop-color="#00E5FF" />
              <stop offset="48%" stop-color="#7C3AED" />
              <stop offset="100%" stop-color="#FF2E93" />
            </linearGradient>
          </defs>
          {#each [[18,12],[34,27],[50,42],[66,27],[82,12]] as [x, h]}
            <line x1={x} y1={50 - h} x2={x} y2={50 + h} stroke="url(#spitifyPartyGrad)" stroke-width="9" stroke-linecap="round" />
          {/each}
        </svg>
        <strong>{t("wrapped_party")}</strong>
      </div>
      <span class="party-year">{year}</span>
    </header>

    <div class="party-scroll">
      <p class="party-sub">{t("party_sub")}</p>

      <div class="podium-row">
        {#each [[top3[1], 2], [top3[0], 1], [top3[2], 3]] as [person, rank]}
          {#if person}
            {@const mc = medalColors(rank as number)}
            {@const avSize = rank === 1 ? 86 : rank === 2 ? 68 : 64}
            {@const medSize = rank === 1 ? 56 : 44}
            <div class="podium-slot" class:first={rank === 1}>
              <div class="avatar-medal-stack" style="width: {avSize + 18}px; height: {avSize + medSize + 18}px;">
                <!-- Crisp circular avatar: ZERO glowing rings around photo -->
                <div class="party-avatar" style="width: {avSize}px; height: {avSize}px; font-size: {Math.round(avSize * 0.34)}px;">
                  {#if person.avatarUrl}
                    <img src={person.avatarUrl} alt={person.displayName} />
                  {:else}
                    {initials(person.displayName)}
                  {/if}
                </div>

                <!-- Hanging bicolor V-shaped purple-blue ribbon (#3B1D8E -> #1E1B4B) + metallic medal -->
                <svg class="ribbon-medal-svg" width={avSize + 18} height={avSize + medSize + 18} viewBox="0 0 {avSize + 18} {avSize + medSize + 18}">
                  <defs>
                    <linearGradient id="rib_{rank}" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stop-color="#3B1D8E" />
                      <stop offset="100%" stop-color="#1E1B4B" />
                    </linearGradient>
                    <linearGradient id="med_{rank}" x1="0" y1="0" x2="1" y2="1">
                      <stop offset="0%" stop-color={mc.c1} />
                      <stop offset="52%" stop-color={mc.c2} />
                      <stop offset="100%" stop-color={mc.c3} />
                    </linearGradient>
                    <clipPath id="clip_med_{rank}">
                      <circle cx={(avSize + 18) / 2} cy={avSize + 12 + medSize / 2} r={medSize / 2} />
                    </clipPath>
                  </defs>
                  <polygon
                    points="{(avSize + 18) / 2 - avSize * 0.44 - 2},{avSize * 0.62} {(avSize + 18) / 2 - avSize * 0.44 + 8},{avSize * 0.62} {(avSize + 18) / 2 + 2},{avSize + 14} {(avSize + 18) / 2 - 8},{avSize + 14}"
                    fill="url(#rib_{rank})"
                    stroke="rgba(255,255,255,0.18)"
                    stroke-width="0.8"
                  />
                  <polygon
                    points="{(avSize + 18) / 2 + avSize * 0.44 - 8},{avSize * 0.62} {(avSize + 18) / 2 + avSize * 0.44 + 2},{avSize * 0.62} {(avSize + 18) / 2 + 8},{avSize + 14} {(avSize + 18) / 2 - 2},{avSize + 14}"
                    fill="url(#rib_{rank})"
                    stroke="rgba(255,255,255,0.18)"
                    stroke-width="0.8"
                  />
                  <circle cx={(avSize + 18) / 2} cy={avSize + 13} r="4.5" fill="none" stroke={mc.c2} stroke-width="2" />
                  <circle cx={(avSize + 18) / 2} cy={avSize + 14 + medSize / 2} r={medSize / 2} fill="rgba(0,0,0,0.4)" />
                  <circle cx={(avSize + 18) / 2} cy={avSize + 12 + medSize / 2} r={medSize / 2} fill="url(#med_{rank})" />
                  <circle cx={(avSize + 18) / 2} cy={avSize + 12 + medSize / 2} r={medSize * 0.42} fill="none" stroke="rgba(255,255,255,0.46)" stroke-width="1.2" />
                  {#each [[0.18,0.24],[0.34,0.54],[0.50,0.84],[0.66,0.54],[0.82,0.24]] as [fx, fh]}
                    {@const bx = (avSize + 18) / 2 - medSize * 0.28 + medSize * 0.56 * fx}
                    {@const by = avSize + 12 + medSize / 2}
                    <line x1={bx} y1={by - medSize * 0.24 * fh} x2={bx} y2={by + medSize * 0.24 * fh} stroke={mc.ink} stroke-width={medSize * 0.055} stroke-linecap="round" />
                  {/each}
                  <rect
                    class="medal-sheen"
                    x={(avSize + 18) / 2 - medSize * 1.4}
                    y={avSize + 8}
                    width={medSize * 0.5}
                    height={medSize * 1.2}
                    fill="rgba(255,255,255,0.48)"
                    clip-path="url(#clip_med_{rank})"
                  />
                </svg>
              </div>
              <strong class="podium-name">{person.displayName}</strong>
              <span class="podium-min" style="color: {mc.label};">{fmt(person.totalMinutes * progress)} min</span>
            </div>
          {/if}
        {/each}
      </div>

      {#if sorted.length === 1}
        <div class="party-card muted-center">{t("party_no_friends")}</div>
      {/if}

      {#if rest.length > 0}
        <div class="rest-list">
          {#each rest as p, i}
            <div class="rest-row">
              <span class="rest-rank">{i + 4}</span>
              <span class="rest-name">{p.displayName}</span>
              <span class="rest-min">{fmt(p.totalMinutes * progress)} min</span>
            </div>
          {/each}
        </div>
      {/if}

      <div class="party-card" style="opacity: {Math.min(1, progress * 1.15)}; transform: translateY({(1 - progress) * 18}px);">
        <div class="party-row-between">
          <strong>{t("party_affinity")}</strong>
          <span class="affinity-val">{Math.round(affinityPercent * progress)}%</span>
        </div>
        <div class="affinity-track">
          <div class="affinity-fill" style="width: {affinityPercent * progress}%;"></div>
        </div>
      </div>

      <div class="party-card">
        <strong>{t("party_common_artists")}</strong>
        {#if commonArtists.length}
          <div class="chip-wrap">{#each commonArtists.slice(0, 8) as a}<span class="tag-pill">{a}</span>{/each}</div>
        {:else}
          <p class="empty-txt">{t("party_none_common")}</p>
        {/if}
      </div>

      <div class="party-card">
        <strong>{t("party_common_tracks")}</strong>
        {#if commonTracks.length}
          <div class="chip-wrap">{#each commonTracks.slice(0, 8) as tr}<span class="tag-pill">{tr}</span>{/each}</div>
        {:else}
          <p class="empty-txt">{t("party_none_common")}</p>
        {/if}
      </div>
    </div>

    <div class="party-footer">
      <button class="party-share-btn" onclick={() => void sharePartyPoster()}>
        {shareMsg || t("party_share")}
      </button>
    </div>
  </div>
</div>

<style>
  .party-backdrop {
    position: fixed; inset: 0; z-index: 120;
    background: #0a0914;
    overflow: hidden;
    display: flex; align-items: center; justify-content: center;
  }
  .party-glow-a, .party-glow-b {
    position: absolute; border-radius: 999px; filter: blur(90px); pointer-events: none;
  }
  .party-glow-a { width: 520px; height: 520px; top: -120px; left: 10%; background: rgba(59, 29, 142, 0.58); }
  .party-glow-b { width: 460px; height: 460px; bottom: 80px; right: 10%; background: rgba(255, 46, 147, 0.32); }
  .party-shell {
    position: relative; z-index: 2;
    width: min(760px, 100vw); height: 100vh;
    display: flex; flex-direction: column;
    padding: 18px 22px 22px; box-sizing: border-box;
  }
  .party-header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
  .party-icon-btn {
    width: 42px; height: 42px; border-radius: 999px;
    background: rgba(255,255,255,0.12); border: 1px solid rgba(255,255,255,0.22);
    color: #fff; font-size: 18px; cursor: pointer;
  }
  .party-brand { display: flex; align-items: center; gap: 8px; color: #fff; font-size: 18px; }
  .party-year {
    background: rgba(255,255,255,0.12); padding: 6px 12px; border-radius: 999px;
    color: rgba(255,255,255,0.84); font-weight: 800; font-size: 12px;
  }
  .party-scroll { flex: 1; overflow-y: auto; display: flex; flex-direction: column; gap: 16px; padding-right: 4px; }
  .party-sub { text-align: center; color: rgba(255,255,255,0.78); margin: 0; font-size: 14px; }
  .podium-row { display: flex; align-items: flex-end; justify-content: space-evenly; padding: 24px 0 8px; }
  .podium-slot { display: flex; flex-direction: column; align-items: center; gap: 4px; flex: 1; }
  .podium-slot.first { transform: translateY(-18px); }
  .avatar-medal-stack { position: relative; display: flex; justify-content: center; }
  .party-avatar {
    border-radius: 999px; overflow: hidden;
    background: linear-gradient(135deg, #3B1D8E, #FF2E93);
    display: flex; align-items: center; justify-content: center;
    font-weight: 900; color: #fff; position: relative; z-index: 2;
  }
  .party-avatar img { width: 100%; height: 100%; object-fit: cover; }
  .ribbon-medal-svg { position: absolute; inset: 0; z-index: 1; pointer-events: none; }
  .medal-sheen {
    transform: skewX(-24deg);
    animation: medalSweep 2.6s linear infinite;
  }
  @keyframes medalSweep {
    0% { transform: translateX(-20px) skewX(-24deg); }
    100% { transform: translateX(180px) skewX(-24deg); }
  }
  .podium-name { color: #fff; font-size: 14px; font-weight: 900; text-align: center; }
  .podium-min { font-size: 13px; font-weight: 800; font-variant-numeric: tabular-nums; }
  .party-card {
    background: rgba(255,255,255,0.09); border: 1px solid rgba(255,255,255,0.18);
    border-radius: 22px; padding: 16px 18px; display: flex; flex-direction: column; gap: 10px;
  }
  .muted-center { text-align: center; color: rgba(255,255,255,0.82); font-size: 13px; }
  .party-row-between { display: flex; align-items: center; justify-content: space-between; }
  .affinity-val { color: #FFD23F; font-size: 28px; font-weight: 900; font-variant-numeric: tabular-nums; }
  .affinity-track { height: 10px; border-radius: 999px; background: rgba(255,255,255,0.14); overflow: hidden; }
  .affinity-fill { height: 100%; border-radius: 999px; background: linear-gradient(90deg, #3B1D8E, #FF2E93, #FFD23F); }
  .chip-wrap { display: flex; flex-wrap: wrap; gap: 8px; }
  .tag-pill { background: rgba(255,255,255,0.14); padding: 6px 12px; border-radius: 999px; font-size: 12px; font-weight: 700; color: #fff; }
  .empty-txt { margin: 0; font-size: 13px; color: rgba(255,255,255,0.72); }
  .rest-list { display: flex; flex-direction: column; gap: 8px; }
  .rest-row {
    display: flex; align-items: center; gap: 12px; padding: 10px 14px;
    border-radius: 16px; background: rgba(255,255,255,0.08);
  }
  .rest-rank { width: 22px; color: rgba(255,255,255,0.7); font-weight: 900; }
  .rest-name { flex: 1; font-weight: 700; color: #fff; }
  .rest-min { font-weight: 800; font-variant-numeric: tabular-nums; }
  .party-footer { padding-top: 14px; }
  .party-share-btn {
    width: 100%; height: 50px; border: 0; border-radius: 999px;
    background: #fff; color: #090a0f; font-size: 15px; font-weight: 900; cursor: pointer;
  }
</style>
