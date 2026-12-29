(() => {
  const DEFAULT_VERSION = "5.9.6";

  // ============================================================
  // PARTICLES BACKGROUND
  // ============================================================
  function createParticles() {
    const container = document.getElementById("particles");
    if (!container) return;
    const count = Math.min(25, Math.floor(window.innerWidth / 45));
    for (let i = 0; i < count; i++) {
      const p = document.createElement("div");
      p.className = "particle";
      p.style.left = `${Math.random() * 100}%`;
      p.style.animationDelay = `${Math.random() * 15}s`;
      p.style.animationDuration = `${10 + Math.random() * 10}s`;
      p.style.opacity = (0.2 + Math.random() * 0.4).toFixed(2);
      container.appendChild(p);
    }
  }

  // ============================================================
  // PLATFORM DETECTION & AUTO RECOMMENDATION
  // ============================================================
  const ua = navigator.userAgent.toLowerCase();
  let detectedPlatform = null;
  if (ua.includes("android")) detectedPlatform = "android";
  else if (ua.includes("windows")) detectedPlatform = "windows";
  else if (ua.includes("linux")) detectedPlatform = "linux";
  else if (ua.includes("macintosh") || ua.includes("mac os") || ua.includes("iphone") || ua.includes("ipad")) {
    detectedPlatform = "apple";
  }

  if (detectedPlatform) {
    const platformPill = document.querySelector(`.platform-pill[data-platform="${detectedPlatform}"]`);
    const allPill = document.querySelector(`.platform-pill[data-platform="all"]`);
    const detectedPanel = document.getElementById(`panel-${detectedPlatform}`);
    const allPanel = document.getElementById("panel-all");

    if (platformPill && detectedPanel) {
      setTimeout(() => {
        allPill?.classList.remove("active");
        allPill?.setAttribute("aria-selected", "false");
        allPanel?.classList.remove("active");
        allPanel?.setAttribute("hidden", "");

        platformPill.classList.add("active");
        platformPill.setAttribute("aria-selected", "true");
        detectedPanel.classList.add("active");
        detectedPanel.removeAttribute("hidden");
      }, 500);
    }
  }

  // ============================================================
  // PLATFORM SELECTOR TABS (Hero Section)
  // ============================================================
  const platformPills = document.querySelectorAll(".platform-pill");
  const downloadPanels = document.querySelectorAll(".download-panel");

  platformPills.forEach((pill) => {
    pill.addEventListener("click", () => {
      const platform = pill.getAttribute("data-platform");
      if (!platform) return;

      platformPills.forEach((p) => {
        const isActive = p === pill;
        p.classList.toggle("active", isActive);
        p.setAttribute("aria-selected", String(isActive));
      });

      downloadPanels.forEach((panel) => {
        const isTarget = panel.id === `panel-${platform}`;
        panel.classList.toggle("active", isTarget);
        if (isTarget) panel.removeAttribute("hidden");
        else panel.setAttribute("hidden", "");
      });
    });
  });

  // ============================================================
  // COPY BUTTONS (SHA-256 + macOS Gatekeeper fix)
  // ============================================================
  function setupCopyButton(btn, targetId) {
    const target = document.getElementById(targetId);
    if (!target) return;
    btn.addEventListener("click", async () => {
      try {
        const textToCopy = target.textContent || target.innerText || "";
        await navigator.clipboard.writeText(textToCopy);
        const prev = btn.innerHTML;
        btn.innerHTML = `<span class="material-symbols-rounded" aria-hidden="true">check</span> Copiato!`;
        btn.style.color = "var(--emerald)";
        setTimeout(() => {
          btn.innerHTML = prev;
          btn.style.color = "";
        }, 1800);
      } catch {
        btn.textContent = "Seleziona manualmente";
      }
    });
  }

  const copyShaBtn = document.getElementById("copy-sha-btn");
  if (copyShaBtn) setupCopyButton(copyShaBtn, "verify-cmd");

  document.querySelectorAll(".btn-copy[data-copy-target]").forEach((btn) => {
    const targetId = btn.getAttribute("data-copy-target");
    setupCopyButton(btn, targetId);
  });

  // ============================================================
  // INIT & DEEP LINK ACTION HANDLER
  // ============================================================
  createParticles();

  const urlParams = new URLSearchParams(window.location.search);
  const action = urlParams.get("action");
  if (action) {
    let deepLink = "";
    let title = "Apri in Spitify";
    let desc = "Tocca per aprire direttamente nell'app Spitify installata.";

    if (action === "friend") {
      const id = urlParams.get("id") || urlParams.get("u") || "";
      const name = urlParams.get("name") || urlParams.get("n") || id;
      deepLink = `spitify://friend?id=${encodeURIComponent(id)}&name=${encodeURIComponent(name)}` + window.location.search.replace("?", "&");
      title = `Invito Amicizia da ${name || "un amico"}`;
      desc = "Collegati per condividere e confrontare le statistiche musicali in tempo reale.";
    } else if (action === "jam") {
      const code = urlParams.get("code") || "";
      const host = urlParams.get("host") || "";
      deepLink = `spitify://jam?code=${encodeURIComponent(code)}&host=${encodeURIComponent(host)}`;
      title = `Invito al Party d'Ascolto (Jam ${code})`;
      desc = "Partecipa alla stanza d'ascolto condivisa per ascoltare musica insieme.";
    } else if (action === "wrapped") {
      const id = urlParams.get("id") || "";
      deepLink = `spitify://wrapped-party?id=${encodeURIComponent(id)}` + window.location.search.replace("?", "&");
      title = "Spitify Wrapped Party";
      desc = "Partecipa ed esplora il Wrapped Party condiviso!";
    }

    if (deepLink) {
      if (/android|iphone|ipad/i.test(navigator.userAgent)) {
        window.location.href = deepLink;
      }

      const banner = document.createElement("div");
      banner.style.cssText = "position:fixed;top:20px;left:50%;transform:translateX(-50%);z-index:9999;background:#1e1a1a;border:1px solid #4ade80;border-radius:18px;padding:16px 22px;box-shadow:0 12px 32px rgba(0,0,0,0.6);text-align:center;max-width:90%;color:#fff;";
      banner.innerHTML = `
        <h3 style="margin:0 0 6px;color:#86efac;font-size:18px;">${title}</h3>
        <p style="margin:0 0 14px;color:#a3a3a3;font-size:13.5px;">${desc}</p>
        <div style="display:flex;gap:10px;justify-content:center;flex-wrap:wrap;">
          <a href="${deepLink}" style="background:#4ade80;color:#000;padding:10px 18px;border-radius:9999px;font-weight:700;text-decoration:none;font-size:14px;">▶ Apri l'App Spitify</a>
          <a href="#download" onclick="this.parentElement.parentElement.remove()" style="background:rgba(255,255,255,0.12);color:#fff;padding:10px 18px;border-radius:9999px;font-weight:600;text-decoration:none;font-size:14px;">Scarica Spitify</a>
        </div>
      `;
      document.body.appendChild(banner);
    }
  }
})();
