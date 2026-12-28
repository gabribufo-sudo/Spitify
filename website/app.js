(() => {
  const REPO = "gabribufo-sudo/Spitify";
  const DEFAULT_VERSION = "5.7.5";
  const RELEASE_API = `https://api.github.com/repos/${REPO}/releases/latest`;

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
  // INIT
  // ============================================================
  createParticles();
})();
