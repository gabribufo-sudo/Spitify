(() => {
  const REPO = "gabribufo-sudo/Spitify";
  const DEFAULT_VERSION = "5.3.6";
  const RELEASE_API = `https://api.github.com/repos/${REPO}/releases/latest`;

  // Highlight the card matching the visitor's OS
  const ua = navigator.userAgent.toLowerCase();
  const detectedPlatform = ua.includes("android")
    ? "android"
    : ua.includes("windows")
      ? "windows"
      : ua.includes("linux")
        ? "linux"
        : ua.includes("macintosh") || ua.includes("mac os")
          ? "macos"
          : null;

  if (detectedPlatform) {
    const activeCard = document.querySelector(`.download-card[data-platform="${detectedPlatform}"]`);
    activeCard?.classList.add("recommended");
  }

  // Filter guide cards by platform tab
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

  // Copy SHA-256 verification command
  const copyBtn = document.getElementById("copy-sha-btn");
  const verifyCmd = document.getElementById("verify-cmd");
  if (copyBtn && verifyCmd) {
    copyBtn.addEventListener("click", async () => {
      try {
        await navigator.clipboard.writeText(verifyCmd.textContent || "");
        const prev = copyBtn.textContent;
        copyBtn.textContent = "Copiato!";
        setTimeout(() => {
          copyBtn.textContent = prev || "Copia comando";
        }, 1800);
      } catch {
        copyBtn.textContent = "Seleziona manualmente";
      }
    });
  }

  function formatSize(bytes) {
    if (!bytes || bytes <= 0) return "";
    const mb = bytes / (1024 * 1024);
    return `${mb.toFixed(1)} MB`;
  }

  // Hydrate latest release metadata from GitHub Releases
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

      const badgeText = document.querySelector("#release-badge span:last-child");
      if (badgeText) badgeText.textContent = `v${cleanVersion} • Ultima Release`;

      const apkAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-universal.apk"),
      );
      const zipAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-windows-x64.zip"),
      );
      const exeAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-setup.exe"),
      );
      const shaAsset = assets.find((a) => String(a.name || "") === "SHA256SUMS.txt");
      const appImageAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-linux-x86_64.appimage"),
      );
      const debAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-linux-x86_64.deb"),
      );
      const dmgAsset = assets.find((a) =>
        String(a.name || "").toLowerCase().endsWith("-macos-universal.dmg"),
      );

      const androidBtn = document.getElementById("btn-download-android");
      const androidSize = document.getElementById("android-size");
      if (apkAsset && androidBtn) {
        androidBtn.setAttribute("href", apkAsset.browser_download_url);
        if (androidSize) {
          const sizeText = formatSize(apkAsset.size);
          androidSize.textContent = sizeText ? `APK firmato • ${sizeText}` : "APK firmato • Universal";
        }
      }

      const winBtn = document.getElementById("btn-download-windows");
      if (zipAsset && winBtn) {
        winBtn.setAttribute("href", zipAsset.browser_download_url);
      }

      const exeBtn = document.getElementById("btn-download-windows-exe");
      if (exeAsset && exeBtn) {
        exeBtn.setAttribute("href", exeAsset.browser_download_url);
      }

      const linuxAppImageBtn = document.getElementById("btn-download-linux-appimage");
      if (appImageAsset && linuxAppImageBtn) {
        linuxAppImageBtn.setAttribute("href", appImageAsset.browser_download_url);
      }

      const linuxDebBtn = document.getElementById("btn-download-linux-deb");
      if (debAsset && linuxDebBtn) {
        linuxDebBtn.setAttribute("href", debAsset.browser_download_url);
      }

      const macosBtn = document.getElementById("btn-download-macos");
      if (dmgAsset && macosBtn) {
        macosBtn.setAttribute("href", dmgAsset.browser_download_url);
      }

      const shaLink = document.getElementById("sha-link");
      if (shaAsset && shaLink) {
        shaLink.setAttribute("href", shaAsset.browser_download_url);
        shaLink.textContent = `Scarica SHA256SUMS.txt (v${cleanVersion})`;
      }
    } catch {
      // Fallback silently to the static v5.3.6 links
    }
  }

  void syncLatestRelease();
})();
