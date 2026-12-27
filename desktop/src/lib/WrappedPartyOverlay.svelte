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

  type SavedParty = {
    id: string;
    title: string;
    hostName: string;
    year: number;
    friendIds: string[];
    isFinished: boolean;
  };

  type Step = "welcome" | "host" | "lobby" | "my_parties" | "podium";

  let {
    year,
    participants = [],
    allFriends = [],
    onShareInviteLink,
    onClose,
  }: {
    year: number;
    participants: PartyParticipant[];
    allFriends?: PartyParticipant[];
    onShareInviteLink?: () => void;
    onClose: () => void;
  } = $props();

  const SAVED_KEY = "spitify.desktop.wrappedParties.v1";
  function loadSaved(): SavedParty[] {
    try { return JSON.parse(localStorage.getItem(SAVED_KEY) || "[]") as SavedParty[]; } catch { return []; }
  }

  let step = $state<Step>("welcome");
  let savedParties = $state<SavedParty[]>(loadSaved());
  let filterFinished = $state(false);
  let hostName = $state("");
  let failedAvatars = $state<Record<string, boolean>>({});
  let editingHost = $state(false);
  let partyTitle = $state("");
  let editingTitle = $state(false);
  let activePartyId = $state<string | null>(null);
  let activeFinished = $state(false);
  let selectedIds = $state<string[]>([]);
  let showInvitePicker = $state(false);
  let chatInput = $state("");
  let chatFeed = $state<{ sender: string; text: string }[]>([]);
  let progress = $state(0);
  let rafId = 0;
  let shareMsg = $state("");

  function persistSaved(next: SavedParty[]) {
    savedParties = next;
    try { localStorage.setItem(SAVED_KEY, JSON.stringify(next.slice(0, 25))); } catch {}
  }

  const selfBase = $derived(participants.find((p) => p.isSelf) ?? participants[0] ?? {
    id: "self", displayName: "Tu", username: "tu", avatarUrl: null, totalMinutes: 0, topTracks: [], topArtists: [], isSelf: true,
  });

  const resolvedHostName = $derived(hostName.trim() || selfBase.displayName || "Tu");

  const activeParticipants = $derived.by(() => {
    const friendsPool = allFriends.length ? allFriends : participants.filter((p) => !p.isSelf);
    const chosen = friendsPool.filter((f) => selectedIds.includes(f.id));
    return [{ ...selfBase, displayName: resolvedHostName, isSelf: true }, ...chosen];
  });

  const sorted = $derived([...activeParticipants].sort((a, b) => b.totalMinutes - a.totalMinutes));
  const top3 = $derived(sorted.slice(0, 3));
  const rest = $derived(sorted.slice(3));
  const others = $derived(sorted.filter((p) => !p.isSelf));

  const commonArtists = $derived.by(() => {
    if (others.length === 0) return [] as string[];
    const mine = new Map(selfBase.topArtists.map((a) => [a.toLowerCase(), a]));
    const found = new Set<string>();
    for (const o of others) for (const a of o.topArtists) { const h = mine.get(a.toLowerCase()); if (h) found.add(h); }
    return [...found];
  });

  const commonTracks = $derived.by(() => {
    if (others.length === 0) return [] as string[];
    const mine = new Map(selfBase.topTracks.map((a) => [a.toLowerCase(), a]));
    const found = new Set<string>();
    for (const o of others) for (const tr of o.topTracks) { const h = mine.get(tr.toLowerCase()); if (h) found.add(h); }
    return [...found];
  });

  const affinityPercent = $derived.by(() => {
    const withStats = others.filter((o) => o.topArtists.length > 0 || o.topTracks.length > 0);
    if (withStats.length === 0) return 0;
    const ap = Math.max(1, new Set([...selfBase.topArtists, ...withStats.flatMap((o) => o.topArtists)].map((s) => s.toLowerCase())).size);
    const tp = Math.max(1, new Set([...selfBase.topTracks, ...withStats.flatMap((o) => o.topTracks)].map((s) => s.toLowerCase())).size);
    const raw = Math.round(((commonArtists.length / Math.min(8, ap)) * 0.65 + (commonTracks.length / Math.min(8, tp)) * 0.35) * 100);
    return Math.min(100, Math.max(commonArtists.length || commonTracks.length ? 24 : 0, raw));
  });

  function startPodiumAnim() {
    if (rafId) cancelAnimationFrame(rafId);
    const start = performance.now();
    const tick = (now: number) => {
      const p = Math.min(1, (now - start) / 1000);
      progress = 1 - Math.pow(1 - p, 3);
      if (p < 1) rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);
  }

  function createLobby() {
    const id = `${Date.now()}`;
    const title = partyTitle.trim() || `Wrapped Party di ${hostName}`;
    partyTitle = title;
    activePartyId = id;
    activeFinished = false;
    persistSaved([{ id, title, hostName, year, friendIds: selectedIds.slice(0, 9), isFinished: false }, ...savedParties]);
    step = "lobby";
  }

  function toggleFriend(id: string) {
    if (selectedIds.includes(id)) {
      selectedIds = selectedIds.filter((x) => x !== id);
    } else if (selectedIds.length < 9) {
      selectedIds = [...selectedIds, id];
    }
    if (activePartyId) {
      persistSaved(savedParties.map((p) => (p.id === activePartyId ? { ...p, friendIds: selectedIds } : p)));
    }
  }

  function openSaved(p: SavedParty, recap: boolean) {
    activePartyId = p.id;
    partyTitle = p.title;
    hostName = p.hostName;
    selectedIds = p.friendIds;
    activeFinished = p.isFinished;
    step = recap || p.isFinished ? "podium" : "lobby";
    if (step === "podium") startPodiumAnim();
  }

  function finishActiveParty() {
    if (!activePartyId) return;
    persistSaved(savedParties.map((p) => (p.id === activePartyId ? { ...p, isFinished: true } : p)));
    activeFinished = true;
    filterFinished = true;
    step = "my_parties";
  }

  function sendChat(msg: string) {
    const clean = msg.trim();
    if (!clean) return;
    chatFeed = [...chatFeed.slice(-15), { sender: hostName, text: clean }];
  }

  function initials(name: string): string {
    const parts = name.trim().split(/\s+/).filter(Boolean);
    if (!parts.length) return "S";
    return parts.length === 1 ? parts[0].slice(0, 2).toUpperCase() : `${parts[0][0]}${parts[1][0]}`.toUpperCase();
  }

  function medalColors(rank: number): { c1: string; c2: string; c3: string; ink: string; label: string } {
    if (rank === 1) return { c1: "#FFF3B0", c2: "#FFD700", c3: "#92400E", ink: "#6B3E00", label: "#FFD700" };
    if (rank === 2) return { c1: "#FFFFFF", c2: "#DCE3EE", c3: "#475569", ink: "#334155", label: "#E2E8F0" };
    return { c1: "#FED7AA", c2: "#CD7F32", c3: "#6B240E", ink: "#4A1D08", label: "#F5B076" };
  }

  function fmt(n: number): string { return Math.round(n).toLocaleString("it-IT"); }

  async function sharePartyPoster() {
    const canvas = document.createElement("canvas");
    canvas.width = 1080; canvas.height = 1350;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;
    ctx.fillStyle = "#0a0914"; ctx.fillRect(0, 0, 1080, 1350);
    const g1 = ctx.createRadialGradient(320, 240, 20, 320, 240, 860);
    g1.addColorStop(0, "rgba(59,29,142,0.72)"); g1.addColorStop(1, "rgba(10,9,20,0)");
    ctx.fillStyle = g1; ctx.fillRect(0, 0, 1080, 1350);
    ctx.fillStyle = "#fff"; ctx.font = "900 58px system-ui, sans-serif"; ctx.textAlign = "center";
    ctx.fillText(`WRAPPED PARTY ${year}`, 540, 128);
    ctx.fillStyle = "rgba(255,255,255,0.82)"; ctx.font = "700 28px system-ui, sans-serif";
    ctx.fillText(`${t("party_affinity")}: ${affinityPercent}%`, 540, 178);
    const slots: [number, number, number][] = [[0, 540, 360], [1, 240, 430], [2, 840, 445]];
    for (const [idx, cx, cy] of slots) {
      const person = top3[idx]; if (!person) continue;
      const avR = idx === 0 ? 88 : 68; const medR = idx === 0 ? 54 : 44;
      const knotY = cy + avR + 28;
      const rg = ctx.createLinearGradient(cx, cy, cx, knotY);
      rg.addColorStop(0, "#3B1D8E"); rg.addColorStop(1, "#1E1B4B");
      ctx.fillStyle = rg;
      ctx.beginPath(); ctx.moveTo(cx - avR * 0.85, cy + avR * 0.16); ctx.lineTo(cx - avR * 0.56, cy + avR * 0.16); ctx.lineTo(cx + 8, knotY); ctx.lineTo(cx - 18, knotY); ctx.closePath(); ctx.fill();
      ctx.beginPath(); ctx.moveTo(cx + avR * 0.56, cy + avR * 0.16); ctx.lineTo(cx + avR * 0.85, cy + avR * 0.16); ctx.lineTo(cx + 18, knotY); ctx.lineTo(cx - 8, knotY); ctx.closePath(); ctx.fill();
      ctx.beginPath(); ctx.arc(cx, cy, avR, 0, Math.PI * 2); ctx.fillStyle = "#3B1D8E"; ctx.fill();
      ctx.fillStyle = "#fff"; ctx.font = `900 ${Math.round(avR * 0.6)}px system-ui, sans-serif`; ctx.fillText(initials(person.displayName), cx, cy + avR * 0.22);
      const mc = medalColors(idx + 1); const medCy = knotY + medR + 8;
      const mg = ctx.createLinearGradient(cx - medR, medCy - medR, cx + medR, medCy + medR);
      mg.addColorStop(0, mc.c1); mg.addColorStop(0.55, mc.c2); mg.addColorStop(1, mc.c3);
      ctx.beginPath(); ctx.arc(cx, medCy, medR, 0, Math.PI * 2); ctx.fillStyle = mg; ctx.fill();
      const hs = [0.24, 0.54, 0.84, 0.54, 0.24]; const xs = [0.18, 0.34, 0.5, 0.66, 0.82];
      ctx.strokeStyle = mc.ink; ctx.lineWidth = medR * 0.12; ctx.lineCap = "round";
      for (let i = 0; i < 5; i++) { const bx = cx - medR * 0.55 + medR * 1.1 * xs[i]; const bh = medR * 0.48 * hs[i]; ctx.beginPath(); ctx.moveTo(bx, medCy - bh); ctx.lineTo(bx, medCy + bh); ctx.stroke(); }
      ctx.fillStyle = "#fff"; ctx.font = "800 30px system-ui, sans-serif"; ctx.fillText(person.displayName.slice(0, 16), cx, medCy + medR + 46);
      ctx.fillStyle = mc.label; ctx.font = "700 24px system-ui, sans-serif"; ctx.fillText(`${fmt(person.totalMinutes)} min`, cx, medCy + medR + 82);
    }
    ctx.fillStyle = "#fff"; ctx.font = "900 38px system-ui, sans-serif"; ctx.textAlign = "left"; ctx.fillText("Spitify", 120, 1264);
    const blob = await new Promise<Blob | null>((res) => canvas.toBlob(res, "image/png"));
    if (blob) {
      const url = URL.createObjectURL(blob); const a = document.createElement("a");
      a.href = url; a.download = `Spitify_Wrapped_Party_${year}.png`; a.click();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      shareMsg = "PNG salvato!"; setTimeout(() => (shareMsg = ""), 2500);
    }
  }

  onMount(() => {
    const pre = participants.filter((p) => !p.isSelf).map((p) => p.id);
    if (pre.length > 0) selectedIds = pre.slice(0, 9);
  });

  onDestroy(() => { if (rafId) cancelAnimationFrame(rafId); });
</script>

<div class="party-backdrop">
  <div class="party-glow-a"></div>
  <div class="party-glow-b"></div>

  <div class="party-shell">
    <header class="party-header">
      <button class="party-icon-btn" onclick={() => {
        if (step === "welcome") onClose();
        else if (step === "podium") step = activeFinished ? "my_parties" : "lobby";
        else step = "welcome";
      }} aria-label="Indietro">←</button>
      <div class="party-brand">
        <svg width="22" height="22" viewBox="0 0 100 100" aria-hidden="true">
          <defs>
            <linearGradient id="spitifyPartyGrad" gradientUnits="userSpaceOnUse" x1="12" y1="12" x2="88" y2="88">
              <stop offset="0%" stop-color="#00E5FF" />
              <stop offset="48%" stop-color="#7C3AED" />
              <stop offset="100%" stop-color="#FF2E93" />
            </linearGradient>
          </defs>
          {#each [[18,12],[34,27],[50,42],[66,27],[82,12]] as [x, h]}
            <rect x={x - 4.5} y={50 - h} width="9" height={h * 2} rx="4.5" fill="url(#spitifyPartyGrad)" />
          {/each}
        </svg>
        <strong>{t("wrapped_party")}</strong>
      </div>
      <span class="party-year">{year}</span>
    </header>

    {#if step === "welcome"}
      <div class="party-center">
        <div class="welcome-orb">
          <svg width="46" height="46" viewBox="0 0 100 100" aria-hidden="true">
            <defs>
              <linearGradient id="spitifyPartyOrbGrad" gradientUnits="userSpaceOnUse" x1="12" y1="12" x2="88" y2="88">
                <stop offset="0%" stop-color="#00E5FF" />
                <stop offset="48%" stop-color="#7C3AED" />
                <stop offset="100%" stop-color="#FF2E93" />
              </linearGradient>
            </defs>
            {#each [[18,12],[34,27],[50,42],[66,27],[82,12]] as [x, h]}
              <rect x={x - 4.5} y={50 - h} width="9" height={h * 2} rx="4.5" fill="url(#spitifyPartyOrbGrad)" />
            {/each}
          </svg>
        </div>
        <h1 style="margin: 18px 0 8px; font-size: 34px; text-align: center;">WRAPPED PARTY {year}</h1>
        <p class="party-sub" style="margin-bottom: 28px;">{t("party_welcome_sub", { year })}</p>
        <button class="party-grad-btn" onclick={() => (step = "host")}>{t("party_host_btn")}</button>
        <button class="party-dark-btn" onclick={() => (step = "my_parties")}>
          {t("party_your_parties")} {savedParties.length ? `(${savedParties.length})` : ""}
        </button>
      </div>

    {:else if step === "host"}
      <div class="party-center">
        <h1 style="margin: 0 0 24px; font-size: 28px; text-align: center;">{t("party_you_are_host")}</h1>
        <div class="host-ring">
          <div class="party-avatar" style="width: 108px; height: 108px; font-size: 36px;">
            {#if selfBase.avatarUrl && !failedAvatars["host"]}
              <img src={selfBase.avatarUrl} alt={resolvedHostName} onerror={() => (failedAvatars = { ...failedAvatars, host: true })} />
            {:else}
              {initials(resolvedHostName)}
            {/if}
          </div>
        </div>
        {#if editingHost}
          <div style="display: flex; gap: 8px; margin-top: 20px;">
            <input class="party-input" bind:value={hostName} placeholder={selfBase.displayName || "Tu"} />
            <button class="party-small-white" onclick={() => (editingHost = false)}>OK</button>
          </div>
        {:else}
          <button class="name-pill" onclick={() => { if (!hostName) hostName = resolvedHostName; editingHost = true; }}>{resolvedHostName} ✎</button>
        {/if}
        <div style="display: flex; gap: 12px; width: 100%; max-width: 380px; margin-top: 32px;">
          <button class="party-dark-btn" style="flex: 1;" onclick={() => (step = "welcome")}>{t("party_cancel")}</button>
          <button class="party-share-btn" style="flex: 1;" onclick={createLobby}>{t("party_lets_go")}</button>
        </div>
      </div>

    {:else if step === "lobby"}
      <div class="party-scroll">
        <div style="text-align: center;">
          {#if editingTitle}
            <div style="display: flex; gap: 8px; justify-content: center;">
              <input class="party-input" bind:value={partyTitle} />
              <button class="party-small-white" onclick={() => {
                editingTitle = false;
                if (activePartyId) persistSaved(savedParties.map((p) => (p.id === activePartyId ? { ...p, title: partyTitle } : p)));
              }}>OK</button>
            </div>
          {:else}
            <button class="title-edit-btn" onclick={() => (editingTitle = true)}>{partyTitle || `Wrapped Party di ${resolvedHostName}`} ✎</button>
          {/if}
          <div class="counter-pill">{activeParticipants.length}/10</div>
        </div>

        <div class="lobby-avatars">
          {#each activeParticipants as p (p.id)}
            <div class="lobby-person">
              <div class="party-avatar" style="width: 58px; height: 58px; font-size: 20px;">
                {#if p.avatarUrl && !failedAvatars[p.id]}
                  <img src={p.avatarUrl} alt={p.displayName} onerror={() => (failedAvatars = { ...failedAvatars, [p.id]: true })} />
                {:else}
                  {initials(p.displayName)}
                {/if}
              </div>
              <span>{p.displayName}</span>
            </div>
          {/each}
          {#if activeParticipants.length < 10}
            <button class="lobby-add-slot" onclick={() => (showInvitePicker = !showInvitePicker)}>＋</button>
          {/if}
        </div>

        <div style="display: flex; gap: 10px;">
          <button class="party-dark-btn" style="flex: 1;" onclick={() => (showInvitePicker = !showInvitePicker)}>{t("party_invite_friends")}</button>
          <button class="party-grad-btn" style="flex: 1;" onclick={() => { step = "podium"; startPodiumAnim(); }}>{t("party_start_compare")}</button>
        </div>

        {#if showInvitePicker}
          <div class="party-card">
            <div class="party-row-between">
              <strong>{t("party_invite_friends")}</strong>
              {#if onShareInviteLink}<button class="party-small-white" onclick={onShareInviteLink}>{t("friends_share_link")}</button>{/if}
            </div>
            {#each allFriends as f (f.id)}
              <button class="rest-row" style="border: 0; cursor: pointer; text-align: left;" onclick={() => toggleFriend(f.id)}>
                <span class="rest-name">{f.displayName} (@{f.username})</span>
                <span>{selectedIds.includes(f.id) ? "✓" : "＋"}</span>
              </button>
            {:else}
              <p class="empty-txt">{t("party_no_friends")}</p>
            {/each}
          </div>
        {/if}

        {#if chatFeed.length}
          <div class="party-card">
            {#each chatFeed.slice(-5) as msg}
              <div style="font-size: 13px;"><strong style="color: #00E5FF;">{msg.sender}:</strong> {msg.text}</div>
            {/each}
          </div>
        {/if}
      </div>

      <div class="party-footer">
        <div style="display: flex; justify-content: space-evenly; margin-bottom: 10px;">
          {#each ["🔥", "🎵", "💜", "👑", "🤯"] as emo}
            <button class="party-icon-btn" onclick={() => sendChat(emo)}>{emo}</button>
          {/each}
        </div>
        <div style="display: flex; gap: 8px;">
          <input class="party-input" style="flex: 1;" bind:value={chatInput} placeholder="Chat..." onkeydown={(e) => { if (e.key === "Enter") { sendChat(chatInput); chatInput = ""; } }} />
          <button class="party-small-white" onclick={() => { sendChat(chatInput); chatInput = ""; }}>➤</button>
        </div>
      </div>

    {:else if step === "my_parties"}
      <div class="party-scroll">
        <div style="display: flex; gap: 10px;">
          <button class={filterFinished ? "party-dark-btn" : "party-share-btn"} style="flex: 1; height: 42px;" onclick={() => (filterFinished = false)}>{t("party_filter_play")}</button>
          <button class={filterFinished ? "party-share-btn" : "party-dark-btn"} style="flex: 1; height: 42px;" onclick={() => (filterFinished = true)}>{t("party_filter_recap")}</button>
        </div>
        {#each savedParties.filter((p) => p.isFinished === filterFinished) as p (p.id)}
          <div class="party-card" style="flex-direction: row; align-items: center; justify-content: space-between;">
            <div>
              <strong>{p.title}</strong>
              <div class="empty-txt">{p.friendIds.length + 1}/10 • {p.year}{p.isFinished ? ` • ${t("party_ended")}` : ""}</div>
            </div>
            <button class="party-small-white" onclick={() => openSaved(p, p.isFinished)}>
              {p.isFinished ? t("party_filter_recap") : t("party_filter_play")}
            </button>
          </div>
        {:else}
          <div class="party-card muted-center">
            <p style="margin: 0 0 12px;">{t("party_empty_parties")}</p>
            <button class="party-share-btn" onclick={() => (step = "host")}>{t("party_host_btn")}</button>
          </div>
        {/each}
      </div>

    {:else}
      <div class="party-scroll">
        <p class="party-sub">{partyTitle || t("party_sub")}</p>

        <div class="podium-row">
          {#each [[top3[1], 2], [top3[0], 1], [top3[2], 3]] as [person, rank]}
            {#if person}
              {@const mc = medalColors(rank as number)}
              {@const avSize = rank === 1 ? 86 : rank === 2 ? 68 : 64}
              {@const medSize = rank === 1 ? 56 : 44}
              <div class="podium-slot" class:first={rank === 1}>
                <div class="avatar-medal-stack" style="width: {avSize + 18}px; height: {avSize + medSize + 18}px;">
                  <div class="party-avatar" style="width: {avSize}px; height: {avSize}px; font-size: {Math.round(avSize * 0.34)}px;">
                    {#if person.avatarUrl && !failedAvatars[`podium-${person.id}`]}<img src={person.avatarUrl} alt={person.displayName} onerror={() => (failedAvatars = { ...failedAvatars, [`podium-${person.id}`]: true })} />{:else}{initials(person.displayName)}{/if}
                  </div>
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
                      <clipPath id="clip_med_{rank}"><circle cx={(avSize + 18) / 2} cy={avSize + 12 + medSize / 2} r={medSize / 2} /></clipPath>
                    </defs>
                    <polygon points="{(avSize + 18) / 2 - avSize * 0.44 - 2},{avSize * 0.62} {(avSize + 18) / 2 - avSize * 0.44 + 8},{avSize * 0.62} {(avSize + 18) / 2 + 2},{avSize + 14} {(avSize + 18) / 2 - 8},{avSize + 14}" fill="url(#rib_{rank})" stroke="rgba(255,255,255,0.18)" stroke-width="0.8" />
                    <polygon points="{(avSize + 18) / 2 + avSize * 0.44 - 8},{avSize * 0.62} {(avSize + 18) / 2 + avSize * 0.44 + 2},{avSize * 0.62} {(avSize + 18) / 2 + 8},{avSize + 14} {(avSize + 18) / 2 - 2},{avSize + 14}" fill="url(#rib_{rank})" stroke="rgba(255,255,255,0.18)" stroke-width="0.8" />
                    <circle cx={(avSize + 18) / 2} cy={avSize + 13} r="4.5" fill="none" stroke={mc.c2} stroke-width="2" />
                    <circle cx={(avSize + 18) / 2} cy={avSize + 14 + medSize / 2} r={medSize / 2} fill="rgba(0,0,0,0.4)" />
                    <circle cx={(avSize + 18) / 2} cy={avSize + 12 + medSize / 2} r={medSize / 2} fill="url(#med_{rank})" />
                    <circle cx={(avSize + 18) / 2} cy={avSize + 12 + medSize / 2} r={medSize * 0.42} fill="none" stroke="rgba(255,255,255,0.46)" stroke-width="1.2" />
                    {#each [[0.18,0.24],[0.34,0.54],[0.50,0.84],[0.66,0.54],[0.82,0.24]] as [fx, fh]}
                      {@const bx = (avSize + 18) / 2 - medSize * 0.28 + medSize * 0.56 * fx}
                      {@const by = avSize + 12 + medSize / 2}
                      <line x1={bx} y1={by - medSize * 0.24 * fh} x2={bx} y2={by + medSize * 0.24 * fh} stroke={mc.ink} stroke-width={medSize * 0.055} stroke-linecap="round" />
                    {/each}
                    <rect class="medal-sheen" x={(avSize + 18) / 2 - medSize * 1.4} y={avSize + 8} width={medSize * 0.5} height={medSize * 1.2} fill="rgba(255,255,255,0.48)" clip-path="url(#clip_med_{rank})" />
                  </svg>
                </div>
                <strong class="podium-name">{person.displayName}</strong>
                <span class="podium-min" style="color: {mc.label};">{fmt(person.totalMinutes * progress)} min</span>
              </div>
            {/if}
          {/each}
        </div>

        {#if sorted.length === 1}<div class="party-card muted-center">{t("party_no_friends")}</div>{/if}

        {#if rest.length > 0}
          <div class="rest-list">
            {#each rest as p, i}
              <div class="rest-row"><span class="rest-rank">{i + 4}</span><span class="rest-name">{p.displayName}</span><span class="rest-min">{fmt(p.totalMinutes * progress)} min</span></div>
            {/each}
          </div>
        {/if}

        <div class="party-card">
          <div class="party-row-between"><strong>{t("party_affinity")}</strong><span class="affinity-val">{Math.round(affinityPercent * progress)}%</span></div>
          <div class="affinity-track"><div class="affinity-fill" style="width: {affinityPercent * progress}%;"></div></div>
        </div>

        <div class="party-card">
          <strong>{t("party_common_artists")}</strong>
          {#if commonArtists.length}<div class="chip-wrap">{#each commonArtists.slice(0, 8) as a}<span class="tag-pill">{a}</span>{/each}</div>{:else}<p class="empty-txt">{t("party_none_common")}</p>{/if}
        </div>

        <div class="party-card">
          <strong>{t("party_common_tracks")}</strong>
          {#if commonTracks.length}<div class="chip-wrap">{#each commonTracks.slice(0, 8) as tr}<span class="tag-pill">{tr}</span>{/each}</div>{:else}<p class="empty-txt">{t("party_none_common")}</p>{/if}
        </div>
      </div>

      <div class="party-footer" style="display: flex; gap: 10px;">
        {#if activePartyId && !activeFinished}
          <button class="party-dark-btn" style="padding: 0 18px;" onclick={finishActiveParty}>{t("party_finish")}</button>
        {/if}
        <button class="party-share-btn" style="flex: 1;" onclick={() => void sharePartyPoster()}>{shareMsg || t("party_share")}</button>
      </div>
    {/if}
  </div>
</div>

<style>
  .party-backdrop { position: fixed; inset: 0; z-index: 120; background: #0a0914; overflow: hidden; display: flex; align-items: center; justify-content: center; }
  .party-glow-a, .party-glow-b { position: absolute; border-radius: 999px; filter: blur(90px); pointer-events: none; }
  .party-glow-a { width: 520px; height: 520px; top: -120px; left: 10%; background: rgba(59, 29, 142, 0.58); }
  .party-glow-b { width: 460px; height: 460px; bottom: 80px; right: 10%; background: rgba(255, 46, 147, 0.32); }
  .party-shell { position: relative; z-index: 2; width: min(760px, 100vw); height: 100vh; display: flex; flex-direction: column; padding: 18px 22px 22px; box-sizing: border-box; }
  .party-header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
  .party-icon-btn { width: 42px; height: 42px; border-radius: 999px; background: rgba(255,255,255,0.12); border: 1px solid rgba(255,255,255,0.22); color: #fff; font-size: 18px; cursor: pointer; }
  .party-brand { display: flex; align-items: center; gap: 8px; color: #fff; font-size: 18px; }
  .party-year { background: rgba(255,255,255,0.12); padding: 6px 12px; border-radius: 999px; color: rgba(255,255,255,0.84); font-weight: 800; font-size: 12px; }
  .party-center { flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 10px; max-width: 440px; width: 100%; margin: 0 auto; }
  .welcome-orb { width: 92px; height: 92px; border-radius: 999px; background: rgba(255,255,255,0.1); border: 2px solid #7C3AED; display: flex; align-items: center; justify-content: center; }
  .host-ring { padding: 7px; border-radius: 999px; background: conic-gradient(#00E5FF, #3B1D8E, #FF2E93, #FFD23F, #00E5FF); }
  .name-pill { margin-top: 18px; background: rgba(255,255,255,0.14); border: 1px solid rgba(255,255,255,0.28); color: #fff; padding: 10px 20px; border-radius: 999px; font-weight: 900; font-size: 16px; cursor: pointer; }
  .title-edit-btn { background: transparent; border: 0; color: #fff; font-size: 22px; font-weight: 900; cursor: pointer; }
  .counter-pill { display: inline-block; margin-top: 6px; padding: 5px 14px; border-radius: 999px; background: rgba(255,255,255,0.14); font-weight: 900; font-size: 13px; color: #00E5FF; }
  .lobby-avatars { display: flex; flex-wrap: wrap; gap: 14px; justify-content: center; padding: 12px 0; }
  .lobby-person { display: flex; flex-direction: column; align-items: center; gap: 5px; font-size: 12px; font-weight: 700; width: 72px; }
  .lobby-add-slot { width: 58px; height: 58px; border-radius: 999px; background: rgba(255,255,255,0.1); border: 1.5px dashed rgba(255,255,255,0.4); color: #fff; font-size: 22px; cursor: pointer; }
  .party-grad-btn { width: 100%; height: 50px; border: 1px solid rgba(255,255,255,0.3); border-radius: 999px; background: linear-gradient(120deg, #00E5FF, #3B1D8E, #FF2E93, #FFD23F); color: #fff; font-weight: 900; font-size: 15px; cursor: pointer; }
  .party-dark-btn { width: 100%; height: 48px; border: 1px solid rgba(255,255,255,0.24); border-radius: 999px; background: rgba(255,255,255,0.1); color: #fff; font-weight: 800; font-size: 14px; cursor: pointer; }
  .party-small-white { border: 0; border-radius: 999px; padding: 8px 16px; background: #fff; color: #000; font-weight: 900; font-size: 12px; cursor: pointer; }
  .party-input { background: rgba(255,255,255,0.1); border: 1px solid rgba(255,255,255,0.28); border-radius: 999px; color: #fff; padding: 10px 16px; outline: none; }
  .party-scroll { flex: 1; overflow-y: auto; display: flex; flex-direction: column; gap: 16px; padding-right: 4px; }
  .party-sub { text-align: center; color: rgba(255,255,255,0.78); margin: 0; font-size: 14px; }
  .podium-row { display: flex; align-items: flex-end; justify-content: space-evenly; padding: 24px 0 8px; }
  .podium-slot { display: flex; flex-direction: column; align-items: center; gap: 4px; flex: 1; }
  .podium-slot.first { transform: translateY(-18px); }
  .avatar-medal-stack { position: relative; display: flex; justify-content: center; }
  .party-avatar { border-radius: 999px; overflow: hidden; background: linear-gradient(135deg, #3B1D8E, #FF2E93); display: flex; align-items: center; justify-content: center; font-weight: 900; color: #fff; position: relative; z-index: 2; }
  .party-avatar img { width: 100%; height: 100%; object-fit: cover; }
  .ribbon-medal-svg { position: absolute; inset: 0; z-index: 1; pointer-events: none; }
  .medal-sheen { transform: skewX(-24deg); animation: medalSweep 2.6s linear infinite; }
  @keyframes medalSweep { 0% { transform: translateX(-20px) skewX(-24deg); } 100% { transform: translateX(180px) skewX(-24deg); } }
  .podium-name { color: #fff; font-size: 14px; font-weight: 900; text-align: center; }
  .podium-min { font-size: 13px; font-weight: 800; font-variant-numeric: tabular-nums; }
  .party-card { background: rgba(255,255,255,0.09); border: 1px solid rgba(255,255,255,0.18); border-radius: 22px; padding: 16px 18px; display: flex; flex-direction: column; gap: 10px; }
  .muted-center { text-align: center; color: rgba(255,255,255,0.82); font-size: 13px; }
  .party-row-between { display: flex; align-items: center; justify-content: space-between; }
  .affinity-val { color: #FFD23F; font-size: 28px; font-weight: 900; font-variant-numeric: tabular-nums; }
  .affinity-track { height: 10px; border-radius: 999px; background: rgba(255,255,255,0.14); overflow: hidden; }
  .affinity-fill { height: 100%; border-radius: 999px; background: linear-gradient(90deg, #3B1D8E, #FF2E93, #FFD23F); }
  .chip-wrap { display: flex; flex-wrap: wrap; gap: 8px; }
  .tag-pill { background: rgba(255,255,255,0.14); padding: 6px 12px; border-radius: 999px; font-size: 12px; font-weight: 700; color: #fff; }
  .empty-txt { margin: 0; font-size: 13px; color: rgba(255,255,255,0.72); }
  .rest-list { display: flex; flex-direction: column; gap: 8px; }
  .rest-row { display: flex; align-items: center; gap: 12px; padding: 10px 14px; border-radius: 16px; background: rgba(255,255,255,0.08); color: #fff; }
  .rest-rank { width: 22px; color: rgba(255,255,255,0.7); font-weight: 900; }
  .rest-name { flex: 1; font-weight: 700; color: #fff; }
  .rest-min { font-weight: 800; font-variant-numeric: tabular-nums; }
  .party-footer { padding-top: 14px; }
  .party-share-btn { width: 100%; height: 50px; border: 0; border-radius: 999px; background: #fff; color: #090a0f; font-size: 15px; font-weight: 900; cursor: pointer; }
</style>
