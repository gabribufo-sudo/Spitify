(() => {
  const REPO = "gabribufo-sudo/Spitify";
  const DEFAULT_VERSION = "5.6.3";
  const RELEASE_API = `https://api.github.com/repos/${REPO}/releases/latest`;

  // ============================================================
  // PARTICLES BACKGROUND
  // ============================================================
  function createParticles() {
    const container = document.getElementById("particles");
    if (!container) return;
    const count = Math.min(30, Math.floor(window.innerWidth / 40));
    for (let i = 0; i < count; i++) {
      const p = document.createElement("div");
      p.className = "particle";
      p.style.left = `${Math.random() * 100}%`;
      p.style.animationDelay = `${Math.random() * 15}s`;
      p.style.animationDuration = `${12 + Math.random() * 8}s`;
      p.style.opacity = 0.2 + Math.random() * 0.3;
      container.appendChild(p);
    }
  }

  // ============================================================
  // PLATFORM DETECTION & RECOMMENDATION
  // ============================================================
  const ua = navigator.userAgent.toLowerCase();
  let detectedPlatform = null;
  if (ua.includes("android")) detectedPlatform = "android";
  else if (ua.includes("windows")) detectedPlatform = "windows";
  else if (ua.includes("linux")) detectedPlatform = "linux";
  else if (ua.includes("macintosh") || ua.includes("mac os")) detectedPlatform = "macos";

  if (detectedPlatform) {
    // Highlight the card in "All" panel
    const activeCard = document.querySelector(`.download-panel#panel-all .download-card[data-platform="${detectedPlatform}"]`);
    activeCard?.classList.add("recommended");

    // Auto-switch to detected platform tab
    const platformPill = document.querySelector(`.platform-pill[data-platform="${detectedPlatform}"]`);
    const allPill = document.querySelector(`.platform-pill[data-platform="all"]`);
    const detectedPanel = document.getElementById(`panel-${detectedPlatform}`);
    const allPanel = document.getElementById("panel-all");

    if (platformPill && detectedPanel) {
      // Small delay to let CSS animations settle
      setTimeout(() => {
        allPill?.classList.remove("active");
        allPill?.setAttribute("aria-selected", "false");
        allPanel?.classList.remove("active");
        allPanel?.setAttribute("hidden", "");

        platformPill.classList.add("active");
        platformPill.setAttribute("aria-selected", "true");
        detectedPanel.classList.add("active");
        detectedPanel.removeAttribute("hidden");
      }, 600);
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

      // Update pills
      platformPills.forEach((p) => {
        const isActive = p === pill;
        p.classList.toggle("active", isActive);
        p.setAttribute("aria-selected", String(isActive));
      });

      // Update panels
      downloadPanels.forEach((panel) => {
        const isTarget = panel.id === `panel-${platform}`;
        panel.classList.toggle("active", isTarget);
        if (isTarget) panel.removeAttribute("hidden");
        else panel.setAttribute("hidden", "");
      });

      // Smooth scroll to download grid on mobile
      if (window.innerWidth < 768) {
        const targetPanel = document.getElementById(`panel-${platform}`);
        targetPanel?.scrollIntoView({ behavior: "smooth", block: "start" });
      }
    });
  });

  // ============================================================
  // GUIDE TABS (Install Section)
  // ============================================================
  const tabButtons = document.querySelectorAll(".tab-btn");
  const guideGrid = document.querySelector(".guide-grid");
  const guideCards = document.querySelectorAll(".guide-card");

  tabButtons.forEach((button) => {
    button.addEventListener("click", () => {
      const filter = button.getAttribute("data-filter") || "all";

      tabButtons.forEach((btn) => {
        const isSelected = btn === button;
        btn.classList.toggle("active", isSelected);
        btn.setAttribute("aria-selected", String(isSelected));
      });

      guideGrid?.classList.toggle("single-col", filter !== "all");
      guideCards.forEach((card) => {
        const guide = card.getAttribute("data-guide");
        card.classList.toggle("hidden", filter !== "all" && guide !== filter);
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
        await navigator.clipboard.writeText(target.textContent || "");
        const prev = btn.innerHTML;
        btn.innerHTML = `<svg class="icon-svg" aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="currentColor"><path d="M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41L9 16.17z"/></svg> Copiato!`;
        btn.style.color = "var(--accent)";
        setTimeout(() => {
          btn.innerHTML = prev;
          btn.style.color = "";
        }, 1800);
      } catch {
        btn.textContent = "Seleziona manualmente";
      }
    });
  }

  // SHA-256 copy button
  const copyShaBtn = document.getElementById("copy-sha-btn");
  const verifyCmd = document.getElementById("verify-cmd");
  if (copyShaBtn && verifyCmd) {
    setupCopyButton(copyShaBtn, "verify-cmd");
  }

  // macOS Gatekeeper fix copy buttons
  document.querySelectorAll(".btn-copy[data-copy-target]").forEach((btn) => {
    const targetId = btn.getAttribute("data-copy-target");
    setupCopyButton(btn, targetId);
  });

  // ============================================================
  // UTIL: Format file size
  // ============================================================
  function formatSize(bytes) {
    if (!bytes || bytes <= 0) return "";
    const mb = bytes / (1024 * 1024);
    return `${mb.toFixed(1)} MB`;
  }

  // ============================================================
  // HYDRATE LATEST RELEASE METADATA FROM GITHUB RELEASES
  // ============================================================
  async function syncLatestRelease() {
    try {
      const res = await fetch(RELEASE_API, {
        headers: { Accept: "application/vnd.github+json" },
      });
      if (!res.ok) return;

      const data = await res.json();
      const tag = String(data.tag_name || `v${DEFAULT_VERSION}`);
      const cleanVersion = tag.replace(/^v/i, "");
      const assets = Array.isArray(data.assets) ? data.assets : [];

      // Update badge
      const badgeText = document.querySelector("#release-badge span:last-child");
      if (badgeText) badgeText.textContent = `v${cleanVersion} • Ultima Release`;

      // Find assets by filename patterns
      const apkAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-universal.apk"),
      );
      const zipAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-windows-x64-portable.zip"),
      );
      const exeAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-windows-x64-setup.exe"),
      );
      const shaAsset = assets.find((a) => String(a.name || "") === "SHA256SUMS.txt");
      const appImageAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-linux-x86_64.appimage"),
      );
      const debAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-linux-x86_64.deb"),
      );
      const dmgUniversalAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-macos-universal.dmg"),
      );
      const dmgArmAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-macos-arm64.dmg"),
      );
      const dmgX64Asset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-macos-x64.dmg"),
      );

      // Update all download buttons with latest URLs
      const updateBtn = (id, asset) => {
        const btn = document.getElementById(id);
        if (asset && btn) {
          btn.setAttribute("href", asset.browser_download_url);
        }
      };

      updateBtn("btn-download-android", apkAsset);
      updateBtn("btn-download-windows-portable", zipAsset);
      updateBtn("btn-download-windows-installer", exeAsset);
      updateBtn("btn-download-linux-appimage", appImageAsset);
      updateBtn("btn-download-linux-deb", debAsset);
      updateBtn("btn-download-macos-universal", dmgUniversalAsset);
      updateBtn("btn-download-macos-arm", dmgArmAsset);
      updateBtn("btn-download-macos-intel", dmgX64Asset);
      // Also update legacy single macOS button if present
      updateBtn("btn-download-macos", dmgUniversalAsset);

      // Update Android size
      const androidSize = document.getElementById("android-size");
      if (apkAsset && androidSize) {
        const sizeText = formatSize(apkAsset.size);
        androidSize.textContent = sizeText ? `APK firmato • ${sizeText}` : "APK firmato • Universal";
      }

      // Update SHA link
      const shaLink = document.getElementById("sha-link");
      if (shaAsset && shaLink) {
        shaLink.setAttribute("href", shaAsset.browser_download_url);
        shaLink.innerHTML = `<svg class="icon-svg" aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="currentColor"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 15l-4-4 1.41-1.41L11 14.17l6.59-6.59L18 9l-8 8z"/></svg> Scarica SHA256SUMS.txt (v${cleanVersion})`;
      }

      // Update all version references in page
      document.querySelectorAll("[data-version]").forEach((el) => {
        el.setAttribute("data-version", cleanVersion);
      });
    } catch (err) {
      // Fallback silently to the static v5.6.3 links
      console.debug("Release sync fallback:", err);
    }
  }

  // ============================================================
  // INTERSECTION OBSERVER FOR SCROLL ANIMATIONS
  // ============================================================
  function initScrollAnimations() {
    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add("in-view");
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.1, rootMargin: "0px 0px -50px 0px" }
    );

    document.querySelectorAll(".download-card, .guide-card, .feature-card, .changelog-card, .section-header").forEach((el) => {
      observer.observe(el);
    });
  }

  // ============================================================
  // INIT
  // ============================================================
  createParticles();
  syncLatestRelease();
  initScrollAnimations();

  // Handle theme change
  const mediaQuery = window.matchMedia("(prefers-color-scheme: dark)");
  mediaQuery.addEventListener("change", () => {
    // Re-create particles for theme change
    const container = document.getElementById("particles");
    if (container) {
      container.innerHTML = "";
      createParticles();
    }
  });
})();