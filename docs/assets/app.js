(() => {
  const DEFAULT_HIGHLIGHTS = [
    "Secure in-app document viewer with screenshot protection for students",
    "Organized subject folders, multi-file upload, and automatic Google Drive sync",
    "Admin multi-select floating action bar for Copy, Cut, Move, Hide/Show, and Delete",
    "In-app APK updates with live download progress and Install Later option",
    "One-tap Share & Invite synced directly with the latest production release",
  ];

  let currentRelease = null;

  function detectRepoSlug(manifestRepo) {
    if (manifestRepo && /^[a-zA-Z0-9._-]+\/[a-zA-Z0-9._-]+$/.test(manifestRepo.trim())) {
      return manifestRepo.trim();
    }
    const host = window.location.hostname || "";
    const pathParts = window.location.pathname.split("/").filter(Boolean);
    if (host.endsWith(".github.io")) {
      const owner = host.slice(0, -".github.io".length);
      if (owner && pathParts.length > 0 && pathParts[0] !== "index.html" && pathParts[0] !== "download.html") {
        return `${owner}/${pathParts[0]}`;
      }
      if (owner) {
        return `${owner}/${owner}.github.io`;
      }
    }
    return "";
  }

  function isNonProductionTag(tag) {
    const lower = (tag || "").toLowerCase();
    return (
      lower.includes("-demo") ||
      lower.includes("-alpha") ||
      lower.includes("-beta") ||
      lower.includes("-rc")
    );
  }

  function parseVersionParts(version) {
    const cleaned = String(version || "")
      .trim()
      .replace(/^[vV]/, "")
      .split("-")[0]
      .split("+")[0];
    return cleaned
      .split(".")
      .map((part) => parseInt(part, 10))
      .filter((n) => Number.isFinite(n));
  }

  function compareVersions(a, b) {
    const pa = parseVersionParts(a);
    const pb = parseVersionParts(b);
    const maxLen = Math.max(pa.length, pb.length);
    for (let i = 0; i < maxLen; i += 1) {
      const va = pa[i] || 0;
      const vb = pb[i] || 0;
      if (va > vb) return 1;
      if (va < vb) return -1;
    }
    return 0;
  }

  function formatBytes(bytes) {
    const n = Number(bytes);
    if (!Number.isFinite(n) || n <= 0) return "Android APK";
    const mb = n / (1024 * 1024);
    if (mb >= 1) return `${mb.toFixed(1)} MB APK`;
    const kb = n / 1024;
    return `${kb.toFixed(0)} KB APK`;
  }

  function formatDate(iso) {
    if (!iso) return "Latest production release";
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return "Latest production release";
    return `Released ${d.toLocaleDateString(undefined, {
      year: "numeric",
      month: "short",
      day: "numeric",
    })}`;
  }

  function cleanFeatureLine(raw) {
    return String(raw || "")
      .replace(/^[\s>*\-•+]+/, "")
      .replace(/\*\*([^*]+)\*\*/g, "$1")
      .replace(/`([^`]+)`/g, "$1")
      .replace(/\[([^\]]+)\]\([^)]+\)/g, "$1")
      .trim();
  }

  function extractHighlightsFromBody(body) {
    if (!body) return [];
    const lines = String(body)
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean);

    const picked = [];
    for (const line of lines) {
      if (line.startsWith("#") || line.startsWith("<!--") || line.startsWith("---")) continue;
      if (line.toLowerCase().includes("full changelog:")) continue;
      if (line.toLowerCase().startsWith("🚀")) continue;
      if (line.toLowerCase().startsWith("🧪")) continue;
      const cleaned = cleanFeatureLine(line);
      if (cleaned.length >= 4) {
        picked.push(cleaned);
      }
      if (picked.length >= 8) break;
    }
    return picked;
  }

  function showToast(message) {
    const toast = document.getElementById("toast");
    if (!toast) return;
    toast.textContent = message;
    toast.classList.add("show");
    clearTimeout(showToast._timer);
    showToast._timer = setTimeout(() => toast.classList.remove("show"), 2800);
  }

  function buildShareUrl(rel) {
    if (rel && rel.pagesUrl) return rel.pagesUrl;
    const url = new URL(window.location.href);
    url.search = "";
    url.hash = "";
    return url.toString();
  }

  function setText(id, text) {
    const el = document.getElementById(id);
    if (el) el.textContent = text;
  }

  function setHref(id, href) {
    const el = document.getElementById(id);
    if (el && href) el.setAttribute("href", href);
  }

  function renderRelease(rel, syncSource) {
    currentRelease = rel;
    const versionTag = rel.tagName || "v1.0.0";
    const downloadUrl = rel.apkDownloadUrl || rel.releasePageUrl || "#";
    const releasePageUrl = rel.releasePageUrl || downloadUrl;

    document.title = `CampusVault ${versionTag} — Download Latest Android App`;

    setText("header-version-pill", `${versionTag} Live`);
    setText("hero-version-tag", `Latest Production · ${versionTag}`);
    setText("release-version", versionTag);
    setText("release-date", formatDate(rel.publishedAt));
    setText("release-size", formatBytes(rel.apkSizeBytes));
    setText("hero-download-label", `Download ${versionTag}`);
    setText("card-download-label", `Download APK (${versionTag})`);
    setText("hero-size-meta", formatBytes(rel.apkSizeBytes));
    setText("footer-version", `Latest: ${versionTag}`);

    setHref("header-download-btn", downloadUrl);
    setHref("hero-download-btn", downloadUrl);
    setHref("card-download-btn", downloadUrl);
    setHref("hero-releases-btn", releasePageUrl);
    setHref("card-releases-btn", releasePageUrl);
    setHref("footer-releases-link", releasePageUrl);
    setHref("auto-download-retry", downloadUrl);

    if (rel.repo) {
      setHref("footer-repo-link", `https://github.com/${rel.repo}`);
      setText("footer-repo-link", rel.repo);
    }

    const listEl = document.getElementById("feature-list");
    if (listEl) {
      listEl.textContent = "";
      const items = Array.isArray(rel.highlights) && rel.highlights.length > 0
        ? rel.highlights
        : DEFAULT_HIGHLIGHTS;
      items.forEach((feature) => {
        const li = document.createElement("li");
        const check = document.createElement("span");
        check.className = "feature-check";
        check.setAttribute("aria-hidden", "true");
        check.textContent = "✓";
        const span = document.createElement("span");
        span.textContent = feature;
        li.appendChild(check);
        li.appendChild(span);
        listEl.appendChild(li);
      });
    }

    const syncEl = document.getElementById("sync-note");
    if (syncEl) {
      syncEl.textContent =
        syncSource === "github-api"
          ? "Synced live with GitHub Releases (Production only)"
          : "Auto-synced on every Production release · Demo builds excluded";
    }
  }

  function handleDeepDownload(rel) {
    const params = new URLSearchParams(window.location.search);
    const shouldDownload =
      params.get("download") === "1" ||
      params.get("download") === "true" ||
      window.location.hash === "#download";
    if (!shouldDownload) return;

    const target = rel.apkDownloadUrl || rel.releasePageUrl;
    if (!target || target === "#") return;

    const banner = document.getElementById("auto-download-banner");
    if (banner) banner.classList.remove("hidden");
    setText("auto-download-version", rel.tagName || "latest version");

    setTimeout(() => {
      window.location.href = target;
    }, 350);
  }

  async function loadManifest() {
    try {
      const res = await fetch(`./latest-release.json?t=${Date.now()}`, { cache: "no-store" });
      if (!res.ok) return null;
      return await res.json();
    } catch {
      return null;
    }
  }

  async function loadLiveGitHubRelease(repoSlug) {
    if (!repoSlug) return null;
    try {
      const res = await fetch(`https://api.github.com/repos/${repoSlug}/releases/latest`, {
        headers: { Accept: "application/vnd.github+json" },
        cache: "no-store",
      });
      if (!res.ok) return null;
      const json = await res.json();
      if (json.draft || json.prerelease || isNonProductionTag(json.tag_name)) {
        return null;
      }
      const assets = Array.isArray(json.assets) ? json.assets : [];
      const apkAsset = assets.find((a) => String(a.name || "").toLowerCase().endsWith(".apk"));
      const extracted = extractHighlightsFromBody(json.body);
      return {
        repo: repoSlug,
        tagName: json.tag_name || "",
        version: String(json.tag_name || "").replace(/^[vV]/, ""),
        title: json.name || `CampusVault ${json.tag_name}`,
        channel: "production",
        publishedAt: json.published_at || "",
        apkName: apkAsset ? apkAsset.name : "",
        apkSizeBytes: apkAsset ? apkAsset.size : 0,
        apkDownloadUrl: apkAsset ? apkAsset.browser_download_url : "",
        releasePageUrl: json.html_url || `https://github.com/${repoSlug}/releases/latest`,
        pagesUrl: buildShareUrl(null),
        highlights: extracted,
      };
    } catch {
      return null;
    }
  }

  function wireShareButtons() {
    const copyHandler = async () => {
      const shareUrl = buildShareUrl(currentRelease);
      try {
        await navigator.clipboard.writeText(shareUrl);
        showToast("Invite link copied — always points to latest release!");
      } catch {
        const tmp = document.createElement("textarea");
        tmp.value = shareUrl;
        document.body.appendChild(tmp);
        tmp.select();
        document.execCommand("copy");
        tmp.remove();
        showToast("Invite link copied!");
      }
    };

    const shareHandler = async () => {
      const shareUrl = buildShareUrl(currentRelease);
      const version = (currentRelease && currentRelease.tagName) || "latest";
      const dlLink =
        (currentRelease && (currentRelease.apkDownloadUrl || currentRelease.releasePageUrl)) ||
        shareUrl;
      const text = `Join CampusVault (${version}) — study notes, organized folders, and instant updates.\nDownload: ${dlLink}`;

      if (navigator.share) {
        try {
          await navigator.share({
            title: `CampusVault ${version}`,
            text,
            url: shareUrl,
          });
          return;
        } catch (err) {
          if (err && err.name === "AbortError") return;
        }
      }
      await copyHandler();
    };

    ["copy-invite-btn", "banner-copy-btn"].forEach((id) => {
      const el = document.getElementById(id);
      if (el) el.addEventListener("click", copyHandler);
    });

    ["share-invite-btn", "banner-share-btn"].forEach((id) => {
      const el = document.getElementById(id);
      if (el) el.addEventListener("click", shareHandler);
    });
  }

  async function init() {
    wireShareButtons();

    const manifest = await loadManifest();
    const repoSlug = detectRepoSlug(manifest && manifest.repo);

    let chosen = manifest && !isNonProductionTag(manifest.tagName)
      ? {
          ...manifest,
          repo: repoSlug || manifest.repo || "",
          releasePageUrl:
            manifest.releasePageUrl ||
            (repoSlug ? `https://github.com/${repoSlug}/releases/latest` : ""),
          pagesUrl: manifest.pagesUrl || buildShareUrl(null),
        }
      : {
          repo: repoSlug,
          tagName: "v1.0.0",
          version: "1.0.0",
          publishedAt: "",
          apkSizeBytes: 0,
          apkDownloadUrl: "",
          releasePageUrl: repoSlug ? `https://github.com/${repoSlug}/releases/latest` : "#",
          pagesUrl: buildShareUrl(null),
          highlights: DEFAULT_HIGHLIGHTS,
        };

    renderRelease(chosen, "manifest");

    const live = await loadLiveGitHubRelease(repoSlug);
    if (live) {
      const liveIsNewerOrSame =
        !chosen.apkDownloadUrl || compareVersions(live.tagName, chosen.tagName) >= 0;
      if (liveIsNewerOrSame) {
        chosen = {
          ...chosen,
          ...live,
          highlights: live.highlights.length > 0 ? live.highlights : chosen.highlights,
          pagesUrl: chosen.pagesUrl || buildShareUrl(null),
        };
        renderRelease(chosen, "github-api");
      }
    }

    handleDeepDownload(chosen);
  }

  document.addEventListener("DOMContentLoaded", init);
})();
