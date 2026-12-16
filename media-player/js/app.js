/* ========================================================================
   Playwave — player engine, library state, and cloud (home-server) client.

   Cloud source: any server that answers GET <base>/api/songs with
   [{ id, title, artist, album, duration?, url }] and streams audio at the
   given urls (see server/zima-server.js for a ready-made ZimaBoard server).
   ======================================================================== */

(() => {
  "use strict";

  const STORAGE_KEY = "playwave.serverUrl";
  const LIKES_KEY = "playwave.likes";
  const SETTINGS_KEY = "playwave.settings";
  const LAST_TRACK_KEY = "playwave.lastTrackId";

  const $ = (id) => document.getElementById(id);

  const audio = $("audio");

  const defaultSettings = {
    theme: "oled",
    reduceMotion: false,
    resumeLast: true,
    mediaNotif: true,
  };
  let settings = { ...defaultSettings };
  try {
    settings = { ...defaultSettings, ...JSON.parse(localStorage.getItem(SETTINGS_KEY) || "{}") };
  } catch {
    /* keep defaults */
  }

  // ---------- State ----------

  const state = {
    tracks: [],          // full library (cloud + local)
    queue: [],           // array of track ids in play order
    queuePos: -1,
    shuffle: false,
    repeat: "off",       // off | all | one
    serverUrl: null,
    connected: false,
    likes: new Set(JSON.parse(localStorage.getItem(LIKES_KEY) || "[]")),
    viewHistory: ["home"],
    viewPos: 0,
  };

  const currentTrack = () =>
    state.queuePos >= 0 ? byId(state.queue[state.queuePos]) : null;

  const byId = (id) => state.tracks.find((t) => t.id === id);

  // ---------- Helpers ----------

  function fmtTime(sec) {
    if (!Number.isFinite(sec) || sec < 0) return "-:--";
    const m = Math.floor(sec / 60);
    const s = Math.floor(sec % 60);
    return `${m}:${String(s).padStart(2, "0")}`;
  }

  function hashHue(str) {
    let h = 0;
    for (let i = 0; i < str.length; i++) h = (h * 31 + str.charCodeAt(i)) >>> 0;
    return h % 360;
  }

  // Deterministic per-track gradient stands in for album art when no custom cover is set.
  function coverStyle(track) {
    if (track && track.cover) return "background: #141414";
    const h = hashHue((track.artist || "") + (track.title || ""));
    const h2 = (h + 60) % 360;
    return `background: linear-gradient(135deg, hsl(${h} 70% 45%), hsl(${h2} 75% 30%))`;
  }

  function coverInner(track) {
    if (track && track.cover) {
      return `<img class="cover-img" src="${track.cover}" alt="" draggable="false">`;
    }
    return NOTE_SVG;
  }

  function applyCoverEl(el, track) {
    if (!track) {
      el.removeAttribute("style");
      el.innerHTML = NOTE_SVG;
      return;
    }
    el.setAttribute("style", coverStyle(track));
    if (track.cover) {
      const existing = el.querySelector("img.cover-img");
      if (existing && existing.getAttribute("src") === track.cover) return;
      el.innerHTML = `<img class="cover-img" src="${track.cover}" alt="" draggable="false">`;
    } else if (el.querySelector("img.cover-img") || !el.querySelector("svg")) {
      el.innerHTML = NOTE_SVG;
    }
  }

  const isEditable = (track) =>
    Boolean(track && (track.source === "local" || track.source === "saved"));

  function compressDataUrl(dataUrl, maxSize = 512) {
    return new Promise((resolve, reject) => {
      const img = new Image();
      img.onerror = () => reject(new Error("Unsupported image format"));
      img.onload = () => {
        const side = Math.min(img.naturalWidth || img.width, img.naturalHeight || img.height);
        const sx = Math.floor(((img.naturalWidth || img.width) - side) / 2);
        const sy = Math.floor(((img.naturalHeight || img.height) - side) / 2);
        const out = Math.min(side, maxSize);
        const canvas = document.createElement("canvas");
        canvas.width = out;
        canvas.height = out;
        const ctx = canvas.getContext("2d");
        ctx.drawImage(img, sx, sy, side, side, 0, 0, out, out);
        resolve(canvas.toDataURL("image/jpeg", 0.86));
      };
      img.src = dataUrl;
    });
  }

  // Center-crop and downscale a picked image to <= 512x512 JPEG data URL so
  // IndexedDB stays compact and MediaSession artwork loads instantly.
  function compressCoverImage(file, maxSize = 512) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onerror = () => reject(new Error("Couldn't read that image"));
      reader.onload = () => compressDataUrl(reader.result, maxSize).then(resolve, reject);
      reader.readAsDataURL(file);
    });
  }

  // Generates a vibrant 512x512 artwork image for tracks without custom cover art
  // so Android / One UI Now Bar always gets full artwork + accent color extraction.
  const fallbackArtCache = new Map();
  function getTrackArtworkDataUrl(track) {
    if (!track) return "";
    if (track.cover) return track.cover;
    const key = `${track.artist || ""}|${track.title || ""}`;
    if (fallbackArtCache.has(key)) return fallbackArtCache.get(key);
    try {
      const S = 512;
      const canvas = document.createElement("canvas");
      canvas.width = S;
      canvas.height = S;
      const ctx = canvas.getContext("2d");
      const h = hashHue((track.artist || "") + (track.title || ""));
      const h2 = (h + 60) % 360;
      const g = ctx.createLinearGradient(0, 0, S, S);
      g.addColorStop(0, `hsl(${h}, 72%, 46%)`);
      g.addColorStop(1, `hsl(${h2}, 78%, 26%)`);
      ctx.fillStyle = g;
      ctx.fillRect(0, 0, S, S);

      // Subtle glossy sheen + centered musical note emblem
      const rg = ctx.createRadialGradient(S * 0.28, S * 0.22, 16, S * 0.5, S * 0.5, S * 0.72);
      rg.addColorStop(0, "rgba(255,255,255,0.20)");
      rg.addColorStop(1, "rgba(0,0,0,0.22)");
      ctx.fillStyle = rg;
      ctx.fillRect(0, 0, S, S);

      ctx.fillStyle = "rgba(0, 0, 0, 0.42)";
      ctx.beginPath();
      ctx.arc(S * 0.37, S * 0.66, 36, 0, Math.PI * 2);
      ctx.arc(S * 0.63, S * 0.60, 36, 0, Math.PI * 2);
      ctx.fill();
      ctx.fillRect(S * 0.37 + 20, S * 0.30, 18, S * 0.36);
      ctx.fillRect(S * 0.63 + 20, S * 0.24, 18, S * 0.36);
      ctx.beginPath();
      ctx.moveTo(S * 0.37 + 20, S * 0.30);
      ctx.lineTo(S * 0.63 + 38, S * 0.24);
      ctx.lineTo(S * 0.63 + 38, S * 0.31);
      ctx.lineTo(S * 0.37 + 20, S * 0.37);
      ctx.closePath();
      ctx.fill();

      const dataUrl = canvas.toDataURL("image/jpeg", 0.86);
      if (fallbackArtCache.size > 40) fallbackArtCache.clear();
      fallbackArtCache.set(key, dataUrl);
      return dataUrl;
    } catch {
      return "";
    }
  }

  // Infers codec, lossless/HQ tier, bitrate (kbps), and size from track metadata.
  function getAudioQuality(track) {
    if (!track) return null;
    const rawMime = (track.mime || "").toLowerCase();
    const rawName = (track.fileName || track.url || "").toLowerCase();
    const extMatch = rawName.match(/\.([a-z0-9]{2,5})(?:[?#]|$)/);
    const ext = extMatch ? extMatch[1] : "";

    let codec = "AUDIO";
    let lossless = false;
    if (ext === "flac" || rawMime.includes("flac")) { codec = "FLAC"; lossless = true; }
    else if (ext === "wav" || rawMime.includes("wav")) { codec = "WAV"; lossless = true; }
    else if (ext === "alac" || rawMime.includes("alac")) { codec = "ALAC"; lossless = true; }
    else if (ext === "aiff" || ext === "aif" || rawMime.includes("aiff")) { codec = "AIFF"; lossless = true; }
    else if (ext === "mp3" || rawMime.includes("mpeg") || rawMime.includes("mp3")) codec = "MP3";
    else if (ext === "m4a" || ext === "aac" || rawMime.includes("mp4") || rawMime.includes("aac")) codec = "M4A · AAC";
    else if (ext === "opus" || rawMime.includes("opus")) codec = "OPUS";
    else if (ext === "ogg" || rawMime.includes("ogg")) codec = "OGG";
    else if (ext === "webm" || rawMime.includes("webm")) codec = "WEBM";

    const dur = Number.isFinite(track.duration) && track.duration > 0 ? track.duration : null;
    const size = Number.isFinite(track.size) && track.size > 0 ? track.size : null;
    const kbps = size && dur ? Math.round((size * 8) / dur / 1000) : null;
    const sizeText = size
      ? size >= 1024 * 1024
        ? `${(size / (1024 * 1024)).toFixed(1)} MB`
        : `${Math.max(1, Math.round(size / 1024))} KB`
      : null;

    let tier = "";
    if (lossless) tier = "Lossless";
    else if (kbps && kbps >= 256) tier = "High Quality";

    const parts = [codec];
    if (lossless) parts.push("Lossless");
    else if (kbps) parts.push(`${kbps} kbps`);
    if (tier === "High Quality") parts.push("HQ");
    if (sizeText) parts.push(sizeText);

    const sourceName =
      { local: "On device", saved: "Saved from YouTube", cloud: "Music server", demo: "Bundled demo" }[track.source] || "Local";

    return {
      codec,
      lossless,
      tier,
      kbps,
      sizeText,
      durationText: dur ? fmtTime(dur) : "Unknown",
      sourceName,
      badge: parts.join(" · "),
    };
  }

  const NOTE_SVG =
    '<svg viewBox="0 0 24 24"><path d="M6 3h15v15.167a3.5 3.5 0 1 1-3.5-3.5H19V5H8v13.167a3.5 3.5 0 1 1-3.5-3.5H6V3z"/></svg>';
  const PLAY_SVG =
    '<svg viewBox="0 0 24 24"><path d="m7.05 3.606 13.49 7.788a.7.7 0 0 1 0 1.212L7.05 20.394A.7.7 0 0 1 6 19.788V4.212a.7.7 0 0 1 1.05-.606z"/></svg>';
  const CLOUD_SVG =
    '<svg viewBox="0 0 24 24"><path d="M6.5 20a5.5 5.5 0 0 1-.62-10.965 7.501 7.501 0 0 1 14.55 1.9A4.5 4.5 0 0 1 19.5 20h-13z"/></svg>';
  const DEVICE_SVG =
    '<svg viewBox="0 0 24 24"><path d="M7 2a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2H7zm0 2h10v14H7V4zm5 15a1 1 0 1 0 0 2 1 1 0 0 0 0-2z"/></svg>';
  const EDIT_SVG =
    '<svg viewBox="0 0 24 24"><path d="M16.862 3.487a2.25 2.25 0 0 1 3.182 3.182L8.91 17.803a3 3 0 0 1-1.35.786l-3.22.805a.75.75 0 0 1-.91-.91l.805-3.22a3 3 0 0 1 .786-1.35L16.862 3.487zm1.768 1.414a.75.75 0 0 0-1.06 0L6.435 16.035a1.5 1.5 0 0 0-.393.675l-.504 2.018 2.018-.504a1.5 1.5 0 0 0 .675-.393L19.365 6.697a.75.75 0 0 0 0-1.06l-.735-.736z"/></svg>';

  function esc(s) {
    return String(s).replace(/[&<>"']/g, (c) =>
      ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c])
    );
  }

  function hasOpenOverlay() {
    if (document.querySelector(".modal-backdrop:not(.hidden)")) return true;
    const sheet = $("npSheet");
    return Boolean(sheet && sheet.classList.contains("open"));
  }

  function syncToastPosition() {
    $("toast").classList.toggle("top", hasOpenOverlay());
  }

  let toastTimer = null;
  let toastHideTimer = null;
  function toast(msg, isError = false) {
    const el = $("toast");
    el.textContent = msg;
    el.classList.toggle("error", isError);
    el.classList.toggle("top", hasOpenOverlay());
    el.classList.remove("hidden");
    el.classList.remove("leaving");
    clearTimeout(toastTimer);
    clearTimeout(toastHideTimer);
    toastTimer = setTimeout(() => {
      el.classList.add("leaving");
      toastHideTimer = setTimeout(() => {
        el.classList.add("hidden");
        el.classList.remove("leaving");
      }, 240);
    }, 3200);
  }

  // ---------- Views ----------

  function showView(name, pushHistory = true) {
    for (const v of ["home", "search", "library"]) {
      $(`view-${v}`).classList.toggle("hidden", v !== name);
    }
    document.querySelectorAll(".nav-item[data-view], .mobile-tab[data-view]").forEach((b) => {
      b.classList.toggle("active", b.dataset.view === name);
    });
    if (pushHistory) {
      state.viewHistory = state.viewHistory.slice(0, state.viewPos + 1);
      state.viewHistory.push(name);
      state.viewPos = state.viewHistory.length - 1;
    }
    $("content").scrollTop = 0;
    if (name === "search" && window.innerWidth > 760) $("searchInput").focus();
  }

  $("navBack").addEventListener("click", () => {
    if (state.viewPos > 0) showView(state.viewHistory[--state.viewPos], false);
  });
  $("navFwd").addEventListener("click", () => {
    if (state.viewPos < state.viewHistory.length - 1)
      showView(state.viewHistory[++state.viewPos], false);
  });

  document.querySelectorAll("[data-view]").forEach((el) => {
    el.addEventListener("click", (e) => {
      e.preventDefault();
      showView(el.dataset.view);
    });
  });

  // ---------- Rendering ----------

  // Restart a CSS animation: drop the class, force a reflow, re-add it.
  function replay(els, cls) {
    for (const el of els) {
      if (!el) continue;
      el.classList.remove(cls);
      void el.offsetWidth;
      el.classList.add(cls);
    }
  }

  // The entrance stagger is replayed only when the library's contents
  // change, so routine redraws (a duration arriving, a highlight moving)
  // don't make the whole grid flicker.
  let lastLibrarySig = null;
  let staggerThisRender = false;

  function refreshStaggerFlag() {
    const sig = state.tracks.map((t) => t.id).join("|");
    staggerThisRender = sig !== lastLibrarySig;
    lastLibrarySig = sig;
  }

  function stagger(container) {
    container.classList.toggle("stagger", staggerThisRender);
  }

  function render() {
    refreshStaggerFlag();
    renderQuickGrid();
    renderCardGrid();
    renderTable($("libraryTable"), state.tracks);
    renderSearch();
    renderSidebarList();
    $("homeEmpty").classList.toggle("hidden", state.tracks.length > 0);
    $("quickGrid").classList.toggle("hidden", state.tracks.length === 0);
    document.querySelector(".section-head").classList.toggle("hidden", state.tracks.length === 0);
    $("libMeta").textContent =
      `${state.tracks.length} song${state.tracks.length === 1 ? "" : "s"}`;
    updatePlayingHighlights();
  }

  function renderQuickGrid() {
    const grid = $("quickGrid");
    grid.innerHTML = "";
    stagger(grid);
    for (const t of state.tracks.slice(0, 6)) {
      const el = document.createElement("div");
      el.className = "quick-card";
      el.innerHTML =
        `<div class="q-art" style="${coverStyle(t)}">${coverInner(t)}</div>` +
        `<span class="q-title">${esc(t.title)}</span>` +
        `<button class="hover-play" title="Play">${PLAY_SVG}</button>`;
      el.addEventListener("click", () => playTrack(t.id));
      grid.appendChild(el);
    }
  }

  function renderCardGrid() {
    const grid = $("cardGrid");
    grid.innerHTML = "";
    stagger(grid);
    for (const t of state.tracks.slice(0, 12)) {
      const el = document.createElement("div");
      el.className = "song-card";
      el.innerHTML =
        `<div class="card-art" style="${coverStyle(t)}">${coverInner(t)}</div>` +
        `<div class="card-title">${esc(t.title)}</div>` +
        `<div class="card-sub">${esc(t.artist)}</div>` +
        `<button class="hover-play" title="Play">${PLAY_SVG}</button>`;
      el.addEventListener("click", () => playTrack(t.id));
      grid.appendChild(el);
    }
  }

  function renderTable(container, tracks) {
    container.innerHTML = "";
    stagger(container);
    if (!tracks.length) return;
    const head = document.createElement("div");
    head.className = "tt-head";
    head.innerHTML =
      '<span class="tt-num">#</span><span>Title</span><span>Album</span>' +
      "<span>Source</span><span class=\"tt-dur\">⏱</span>";
    container.appendChild(head);

    tracks.forEach((t, i) => {
      const row = document.createElement("div");
      row.className = "tt-row";
      row.dataset.trackId = t.id;
      const srcIcon =
        t.source === "cloud" ? CLOUD_SVG : t.source === "demo" ? NOTE_SVG : DEVICE_SVG;
      const srcLabel =
        { cloud: "Server", demo: "Demo", saved: "Saved" }[t.source] || "Local";
      const editable = isEditable(t);
      row.innerHTML =
        `<span class="tt-num"><span class="num">${i + 1}</span>` +
        `<button class="row-play" title="Play">${PLAY_SVG}</button></span>` +
        `<span class="tt-title-cell">` +
        `<span class="mini-art" style="${coverStyle(t)}">${coverInner(t)}</span>` +
        `<span class="tt-title-meta"><div class="tt-title">${esc(t.title)}</div>` +
        `<div class="tt-artist">${esc(t.artist)}</div></span></span>` +
        `<span class="tt-album">${esc(t.album || "—")}</span>` +
        `<span class="tt-source">${srcIcon}${srcLabel}</span>` +
        `<span class="tt-dur">` +
        (editable
          ? `<button class="row-action row-edit" title="Edit song info & cover art" aria-label="Edit">${EDIT_SVG}</button>` +
            `<button class="row-action row-remove" title="Remove from this device" aria-label="Remove">×</button>`
          : "") +
        `<span class="tt-time">${t.duration ? fmtTime(t.duration) : "–:––"}</span></span>`;
      row.addEventListener("click", () => playTrack(t.id, tracks));
      const ed = row.querySelector(".row-edit");
      if (ed) {
        ed.addEventListener("click", (e) => {
          e.stopPropagation();
          openEditModal(t.id);
        });
      }
      const rm = row.querySelector(".row-remove");
      if (rm) {
        rm.addEventListener("click", (e) => {
          e.stopPropagation();
          if (confirm(`Remove "${t.title}" from this device?`)) removeFromLibrary(t.id);
        });
      }
      container.appendChild(row);
    });
  }

  function renderSidebarList() {
    const ul = $("sideTrackList");
    ul.innerHTML = "";
    stagger(ul);
    for (const t of state.tracks) {
      const li = document.createElement("li");
      li.className = "side-track";
      li.dataset.trackId = t.id;
      li.innerHTML =
        `<span class="mini-art" style="${coverStyle(t)}">${coverInner(t)}</span>` +
        `<span class="st-meta"><div class="st-title">${esc(t.title)}</div>` +
        `<div class="st-artist">${esc(t.artist)}</div></span>`;
      li.addEventListener("click", () => playTrack(t.id));
      ul.appendChild(li);
    }
  }

  function renderSearch() {
    const q = $("searchInput").value.trim().toLowerCase();
    const results = !q
      ? state.tracks
      : state.tracks.filter(
          (t) =>
            t.title.toLowerCase().includes(q) ||
            t.artist.toLowerCase().includes(q) ||
            (t.album || "").toLowerCase().includes(q)
        );
    renderTable($("searchResults"), results);
    $("searchNone").classList.toggle("hidden", !(q && results.length === 0));
    updatePlayingHighlights();
  }

  $("searchInput").addEventListener("input", renderSearch);

  function updatePlayingHighlights() {
    const cur = currentTrack();
    document.querySelectorAll("[data-track-id]").forEach((el) => {
      const isCur = cur && el.dataset.trackId === cur.id;
      el.classList.toggle("playing", Boolean(isCur));
      if (el.classList.contains("tt-row")) {
        const num = el.querySelector(".num");
        if (isCur) {
          const paused = audio.paused ? " paused" : "";
          num.innerHTML = `<span class="eq${paused}"><span></span><span></span><span></span></span>`;
        } else {
          num.textContent =
            [...el.parentElement.querySelectorAll(".tt-row")].indexOf(el) + 1;
        }
      }
    });
  }

  // ---------- Playback ----------

  function buildQueue(fromTracks) {
    const ids = (fromTracks || state.tracks).map((t) => t.id);
    if (state.shuffle) {
      for (let i = ids.length - 1; i > 0; i--) {
        const j = Math.floor(Math.random() * (i + 1));
        [ids[i], ids[j]] = [ids[j], ids[i]];
      }
    }
    return ids;
  }

  function playTrack(id, context) {
    state.queue = buildQueue(context);
    // In shuffle mode, keep the chosen track first.
    const idx = state.queue.indexOf(id);
    if (state.shuffle && idx > 0) {
      state.queue.splice(idx, 1);
      state.queue.unshift(id);
    }
    state.queuePos = state.queue.indexOf(id);
    loadAndPlay();
  }

  function loadAndPlay() {
    const t = currentTrack();
    if (!t) return;
    audio.src = t.url;
    try { localStorage.setItem(LAST_TRACK_KEY, t.id); } catch { /* ignore */ }
    audio.play().catch((err) => {
      if (err.name !== "AbortError") toast(`Couldn't play "${t.title}"`, true);
    });
    updateNowPlaying();
    updatePlayingHighlights();
    updateMediaSession(t);
    syncNativeMedia();
  }

  function updateAmbientTint(t) {
    const root = document.documentElement;
    if (!t) {
      root.style.setProperty("--ambient-h", "145");
      root.style.setProperty("--ambient-h2", "215");
      return;
    }
    const h = hashHue((t.artist || "") + (t.title || ""));
    root.style.setProperty("--ambient-h", String(h));
    root.style.setProperty("--ambient-h2", String((h + 60) % 360));
  }

  function syncNativeMedia() {
    const bridge = window.PlaywaveNative;
    if (!bridge || typeof bridge.updateMedia !== "function") return;
    const t = currentTrack();
    if (!t || !settings.mediaNotif) {
      try { bridge.clearMedia(); } catch { /* ignore */ }
      return;
    }
    const durSec = Number.isFinite(audio.duration) && audio.duration > 0
      ? audio.duration
      : (Number.isFinite(t.duration) && t.duration > 0 ? t.duration : 0);
    const posMs = Math.max(0, Math.round((audio.currentTime || 0) * 1000));
    const durMs = Math.max(0, Math.round(durSec * 1000));
    const art = getTrackArtworkDataUrl(t);
    try {
      bridge.updateMedia(
        t.title || "Playwave",
        t.artist || "",
        t.album || "",
        !audio.paused,
        posMs,
        durMs,
        Boolean(state.shuffle),
        state.likes.has(t.id),
        art
      );
    } catch {
      /* ignore */
    }
  }

  function next(auto = false) {
    if (!state.queue.length) return;
    if (auto && state.repeat === "one") {
      audio.currentTime = 0;
      audio.play();
      return;
    }
    let pos = state.queuePos + 1;
    if (pos >= state.queue.length) {
      if (auto && state.repeat === "off") {
        state.queuePos = state.queue.length - 1;
        return; // end of queue — stop
      }
      pos = 0;
    }
    state.queuePos = pos;
    loadAndPlay();
  }

  function prev() {
    if (!state.queue.length) return;
    if (audio.currentTime > 3) {
      audio.currentTime = 0;
      return;
    }
    state.queuePos =
      state.queuePos <= 0 ? state.queue.length - 1 : state.queuePos - 1;
    loadAndPlay();
  }

  function togglePlay() {
    if (!currentTrack()) {
      if (state.tracks.length) playTrack(state.tracks[0].id);
      return;
    }
    if (audio.paused) audio.play();
    else audio.pause();
  }

  const npSheet = $("npSheet");
  const seekBar = $("seekBar");
  const sheetSeekBar = $("sheetSeekBar");
  const miniProgressFill = $("miniProgressFill");
  let seeking = false;

  function openNowPlayingSheet() {
    if (!currentTrack()) return;
    npSheet.classList.add("open");
    npSheet.setAttribute("aria-hidden", "false");
    syncToastPosition();
  }

  function closeNowPlayingSheet() {
    npSheet.classList.remove("open");
    npSheet.style.transform = "";
    npSheet.setAttribute("aria-hidden", "true");
  }

  function renderQualityUI(t) {
    const badge = $("sheetQualityBadge");
    const details = $("sheetQualityDetails");
    if (!t) {
      badge.classList.add("hidden");
      details.classList.add("hidden");
      return;
    }
    const q = getAudioQuality(t);
    if (!q) {
      badge.classList.add("hidden");
      details.classList.add("hidden");
      return;
    }
    $("sheetQualityText").textContent = q.badge;
    badge.classList.toggle("lossless", q.lossless);
    badge.classList.toggle("hq", q.tier === "High Quality");
    badge.classList.remove("hidden");

    const rows = [
      ["Format", q.lossless ? `${q.codec} (Lossless)` : q.codec],
      ["Bitrate", q.kbps ? `${q.kbps} kbps${q.tier === "High Quality" ? " · HQ" : ""}` : "Variable / Streaming"],
      ["Duration", q.durationText],
      ["File size", q.sizeText || "Streaming"],
      ["Source", q.sourceName],
    ];
    details.innerHTML = rows
      .map(([k, v]) => `<div class="qd-item"><span class="qd-k">${esc(k)}</span><span class="qd-v">${esc(v)}</span></div>`)
      .join("");
  }

  $("sheetQualityBadge").addEventListener("click", () => {
    $("sheetQualityDetails").classList.toggle("hidden");
  });

  function updateNowPlaying() {
    const t = currentTrack();
    const art = $("npArt");
    const sheetArt = $("sheetArt");
    const editable = isEditable(t);

    $("npEditBtn").classList.toggle("hidden", !editable);
    $("sheetEditBtn").classList.toggle("hidden", !editable);

    if (!t) {
      $("npTitle").textContent = "Not playing";
      $("npArtist").textContent = "Pick a song to get started";
      $("sheetTitle").textContent = "Not playing";
      $("sheetArtist").textContent = "Pick a song to get started";
      $("sheetSource").textContent = "Your Library";
      art.classList.add("idle");
      art.dataset.trackId = "";
      applyCoverEl(art, null);
      applyCoverEl(sheetArt, null);
      $("likeBtn").classList.remove("liked");
      $("sheetLikeBtn").classList.remove("liked");
      miniProgressFill.style.transform = "scaleX(0)";
      renderQualityUI(null);
      updateAmbientTint(null);
      syncNativeMedia();
      closeNowPlayingSheet();
      return;
    }

    const changed = art.dataset.trackId !== t.id;
    art.dataset.trackId = t.id;
    $("npTitle").textContent = t.title;
    $("npArtist").textContent = t.artist;
    $("sheetTitle").textContent = t.title;
    $("sheetArtist").textContent = t.artist;
    $("sheetSource").textContent =
      t.album || { cloud: "Music Server", demo: "Playwave Demo", saved: "Saved from YouTube" }[t.source] || "Local files";
    art.classList.remove("idle");
    applyCoverEl(art, t);
    applyCoverEl(sheetArt, t);
    updateAmbientTint(t);
    renderQualityUI(t);
    if (changed) $("sheetQualityDetails").classList.add("hidden");
    const liked = state.likes.has(t.id);
    $("likeBtn").classList.toggle("liked", liked);
    $("sheetLikeBtn").classList.toggle("liked", liked);
    if (changed) {
      replay([art, document.querySelector(".np-meta"), sheetArt], "pw-swap");
    }
    syncNativeMedia();
  }

  function updateMediaSession(t) {
    if (!("mediaSession" in navigator)) return;
    const art = getTrackArtworkDataUrl(t);
    const meta = {
      title: t.title,
      artist: t.artist,
      album: t.album || "",
    };
    if (art) {
      meta.artwork = [{ src: art, sizes: "512x512", type: "image/jpeg" }];
    }
    navigator.mediaSession.metadata = new MediaMetadata(meta);
    navigator.mediaSession.setActionHandler("play", () => audio.play());
    navigator.mediaSession.setActionHandler("pause", () => audio.pause());
    navigator.mediaSession.setActionHandler("previoustrack", prev);
    navigator.mediaSession.setActionHandler("nexttrack", () => next());
    try {
      navigator.mediaSession.setActionHandler("seekto", (d) => {
        if (d && Number.isFinite(d.seekTime) && Number.isFinite(audio.duration)) {
          audio.currentTime = Math.max(0, Math.min(audio.duration, d.seekTime));
          syncNativeMedia();
        }
      });
    } catch { /* ignore */ }
    updateMediaSessionPosition();
  }

  function updateMediaSessionPosition() {
    if (!("mediaSession" in navigator) || !navigator.mediaSession.setPositionState) return;
    if (!Number.isFinite(audio.duration) || audio.duration <= 0) return;
    try {
      navigator.mediaSession.setPositionState({
        duration: audio.duration,
        playbackRate: audio.paused ? 0 : 1,
        position: Math.min(audio.currentTime || 0, audio.duration),
      });
    } catch { /* ignore */ }
  }

  // ---------- Player bar & Now Playing sheet wiring ----------

  function toggleShuffle() {
    state.shuffle = !state.shuffle;
    $("shuffleBtn").classList.toggle("active", state.shuffle);
    $("sheetShuffleBtn").classList.toggle("active", state.shuffle);
    // Reshuffle the remaining queue around the current track.
    const cur = currentTrack();
    if (cur) {
      state.queue = buildQueue();
      const idx = state.queue.indexOf(cur.id);
      state.queue.splice(idx, 1);
      state.queue.unshift(cur.id);
      state.queuePos = 0;
    }
    syncNativeMedia();
  }

  function cycleRepeat() {
    state.repeat =
      state.repeat === "off" ? "all" : state.repeat === "all" ? "one" : "off";
    const active = state.repeat !== "off";
    const one = state.repeat === "one";
    $("repeatBtn").classList.toggle("active", active);
    $("sheetRepeatBtn").classList.toggle("active", active);
    $("repeatOneDot").classList.toggle("hidden", !one);
    $("sheetRepeatOneDot").classList.toggle("hidden", !one);
  }

  function toggleLike() {
    const t = currentTrack();
    if (!t) return;
    if (state.likes.has(t.id)) state.likes.delete(t.id);
    else state.likes.add(t.id);
    localStorage.setItem(LIKES_KEY, JSON.stringify([...state.likes]));
    const liked = state.likes.has(t.id);
    $("likeBtn").classList.toggle("liked", liked);
    $("sheetLikeBtn").classList.toggle("liked", liked);
    if (liked) replay([$("likeBtn"), $("sheetLikeBtn")], "pop");
    syncNativeMedia();
  }

  $("playBtn").addEventListener("click", togglePlay);
  $("sheetPlayBtn").addEventListener("click", togglePlay);
  $("miniPlayBtn").addEventListener("click", (e) => {
    e.stopPropagation();
    togglePlay();
  });

  $("nextBtn").addEventListener("click", () => next());
  $("sheetNextBtn").addEventListener("click", () => next());
  $("prevBtn").addEventListener("click", prev);
  $("sheetPrevBtn").addEventListener("click", prev);

  $("shuffleBtn").addEventListener("click", toggleShuffle);
  $("sheetShuffleBtn").addEventListener("click", toggleShuffle);

  $("repeatBtn").addEventListener("click", cycleRepeat);
  $("sheetRepeatBtn").addEventListener("click", cycleRepeat);

  $("likeBtn").addEventListener("click", (e) => {
    e.stopPropagation();
    toggleLike();
  });
  $("sheetLikeBtn").addEventListener("click", toggleLike);

  $("npEditBtn").addEventListener("click", (e) => {
    e.stopPropagation();
    const t = currentTrack();
    if (t) openEditModal(t.id);
  });
  $("sheetEditBtn").addEventListener("click", () => {
    const t = currentTrack();
    if (t) openEditModal(t.id);
  });

  $("nowPlayingTap").addEventListener("click", () => {
    if (window.innerWidth <= 760) openNowPlayingSheet();
  });
  $("sheetCloseBtn").addEventListener("click", closeNowPlayingSheet);

  // Swipe down anywhere outside the seek bar to dismiss the Now Playing sheet.
  let sheetTouchY = null;
  let sheetDeltaY = 0;
  npSheet.addEventListener(
    "touchstart",
    (e) => {
      if (e.target.closest("input, button")) return;
      sheetTouchY = e.touches[0].clientY;
      sheetDeltaY = 0;
      npSheet.classList.add("dragging");
    },
    { passive: true }
  );
  npSheet.addEventListener(
    "touchmove",
    (e) => {
      if (sheetTouchY === null) return;
      const dy = e.touches[0].clientY - sheetTouchY;
      if (dy > 0) {
        sheetDeltaY = dy;
        npSheet.style.transform = `translate3d(0, ${dy}px, 0)`;
      }
    },
    { passive: true }
  );
  npSheet.addEventListener("touchend", () => {
    if (sheetTouchY === null) return;
    npSheet.classList.remove("dragging");
    if (sheetDeltaY > 80) closeNowPlayingSheet();
    else npSheet.style.transform = "";
    sheetTouchY = null;
    sheetDeltaY = 0;
  });

  function paintSlider(el, pct) {
    el.style.setProperty("--fill", `${pct}%`);
  }

  function syncSeekUI(val, pct, curSec) {
    seekBar.value = val;
    sheetSeekBar.value = val;
    paintSlider(seekBar, pct);
    paintSlider(sheetSeekBar, pct);
    miniProgressFill.style.transform = `scaleX(${Math.max(0, Math.min(1, pct / 100))})`;
    if (curSec !== undefined) {
      const txt = fmtTime(curSec);
      $("curTime").textContent = txt;
      $("sheetCurTime").textContent = txt;
    }
  }

  audio.addEventListener("timeupdate", () => {
    if (seeking || !audio.duration) return;
    const pct = (audio.currentTime / audio.duration) * 100;
    syncSeekUI(pct * 10, pct, audio.currentTime);
  });

  audio.addEventListener("loadedmetadata", () => {
    const durTxt = fmtTime(audio.duration);
    $("durTime").textContent = durTxt;
    $("sheetDurTime").textContent = durTxt;
    const t = currentTrack();
    if (t && !t.duration && Number.isFinite(audio.duration)) {
      t.duration = audio.duration;
      if (t.source === "local") {
        LibraryDB.updateSong(t.id, { duration: t.duration }).catch(() => {});
      } else if (t.source === "saved") {
        PhoneYT.updateSong(t.id, { duration: t.duration }).catch(() => {});
      }
      render();
    }
    if (t) renderQualityUI(t);
    updateMediaSessionPosition();
    syncNativeMedia();
  });

  for (const bar of [seekBar, sheetSeekBar]) {
    bar.addEventListener("input", () => {
      seeking = true;
      const pct = bar.value / 10;
      const curSec = audio.duration ? (bar.value / 1000) * audio.duration : undefined;
      syncSeekUI(bar.value, pct, curSec);
    });
    bar.addEventListener("change", () => {
      if (audio.duration) audio.currentTime = (bar.value / 1000) * audio.duration;
      seeking = false;
      updateMediaSessionPosition();
      syncNativeMedia();
    });
  }

  const volBar = $("volBar");
  let lastVol = 0.8;
  audio.volume = 0.8;
  paintSlider(volBar, 80);

  volBar.addEventListener("input", () => {
    audio.volume = volBar.value / 100;
    audio.muted = false;
    paintSlider(volBar, volBar.value);
    updateVolIcon();
  });

  $("muteBtn").addEventListener("click", () => {
    if (audio.volume > 0 && !audio.muted) {
      lastVol = audio.volume;
      audio.muted = true;
      volBar.value = 0;
    } else {
      audio.muted = false;
      audio.volume = lastVol || 0.8;
      volBar.value = audio.volume * 100;
    }
    paintSlider(volBar, volBar.value);
    updateVolIcon();
  });

  function updateVolIcon() {
    const muted = audio.muted || audio.volume === 0;
    $("muteBtn").querySelector(".icon-vol").classList.toggle("hidden", muted);
    $("muteBtn").querySelector(".icon-muted").classList.toggle("hidden", !muted);
  }

  function updatePlayIcon() {
    for (const id of ["playBtn", "miniPlayBtn", "sheetPlayBtn"]) {
      const btn = $(id);
      if (!btn) continue;
      btn.querySelector(".icon-play").classList.toggle("hidden", !audio.paused);
      btn.querySelector(".icon-pause").classList.toggle("hidden", audio.paused);
    }
    updatePlayingHighlights();
    syncNativeMedia();
  }

  audio.addEventListener("play", updatePlayIcon);
  audio.addEventListener("pause", updatePlayIcon);
  audio.addEventListener("ended", () => next(true));
  audio.addEventListener("error", () => {
    const t = currentTrack();
    if (t) toast(`Playback failed for "${t.title}"`, true);
  });

  // Space toggles playback when not typing in a field.
  document.addEventListener("keydown", (e) => {
    if (e.code === "Space" && !/INPUT|TEXTAREA/.test(document.activeElement.tagName)) {
      e.preventDefault();
      togglePlay();
    }
  });

  // ---------- Library view buttons ----------

  $("libPlayAll").addEventListener("click", () => {
    if (state.tracks.length) playTrack(state.tracks[0].id);
  });
  $("libShuffle").addEventListener("click", () => {
    if (!state.tracks.length) return;
    state.shuffle = true;
    $("shuffleBtn").classList.add("active");
    $("sheetShuffleBtn").classList.add("active");
    const pick = state.tracks[Math.floor(Math.random() * state.tracks.length)];
    playTrack(pick.id);
  });

  // ---------- Bundled demo tracks ----------

  // Shipped alongside the app (demo/*.ogg) so there is something to play
  // before any server or local files are set up. Relative URLs work both
  // hosted and from file:// (the Android WebView loads assets this way).
  const DEMO_TRACKS = [
    { file: "neon-dusk.ogg", title: "Neon Dusk", duration: 21 },
    { file: "glass-waves.ogg", title: "Glass Waves", duration: 23 },
    { file: "midnight-transit.ogg", title: "Midnight Transit", duration: 19 },
    { file: "sunset-loop.ogg", title: "Sunset Loop", duration: 25 },
  ];

  function addDemoTracks(andPlay) {
    let firstId = null;
    for (const d of DEMO_TRACKS) {
      const id = `demo:${d.file}`;
      if (!firstId) firstId = id;
      if (byId(id)) continue;
      state.tracks.push({
        id,
        title: d.title,
        artist: "Playwave",
        album: "Playwave Demo",
        duration: d.duration,
        mime: "audio/ogg",
        size: null,
        fileName: d.file,
        cover: null,
        url: `demo/${d.file}`,
        source: "demo",
      });
    }
    render();
    if (andPlay && firstId) playTrack(firstId);
  }

  $("emptyDemoBtn").addEventListener("click", () => addDemoTracks(true));

  // ---------- Local files ----------
  // Picked files are copied into LibraryDB (IndexedDB) so they are still in
  // the library the next time the app starts.

  const AUDIO_EXT = /\.(mp3|m4a|flac|ogg|opus|wav|aac|webm)$/i;

  function addLocalTrack(song) {
    if (byId(song.id)) return false;
    state.tracks.push({
      id: song.id,
      title: song.title,
      artist: song.artist,
      album: song.album || "Local files",
      duration: song.duration || null,
      mime: song.type || (song.blob && song.blob.type) || "",
      size: song.size || (song.blob && song.blob.size) || null,
      fileName: song.name || "",
      cover: song.cover || null,
      url: URL.createObjectURL(song.blob),
      source: "local",
    });
    return true;
  }

  async function addLocalFiles(files) {
    let added = 0;
    let unsaved = 0;
    for (const f of files) {
      if (!f.type.startsWith("audio/") && !AUDIO_EXT.test(f.name)) continue;
      const id = `local:${f.name}:${f.size}`;
      if (byId(id)) continue;
      const base = f.name.replace(/\.[^.]+$/, "");
      const dash = base.split(" - ");
      const meta = {
        id,
        title: dash.length > 1 ? dash.slice(1).join(" - ").trim() : base,
        artist: dash.length > 1 ? dash[0].trim() : "Unknown artist",
        album: "Local files",
        duration: null,
      };
      try {
        addLocalTrack(await LibraryDB.saveSong({ ...meta, file: f }));
      } catch (err) {
        // Database unavailable or full: still play it this session.
        console.warn("Couldn't save to library", err);
        unsaved++;
        addLocalTrack({ ...meta, blob: f });
      }
      added++;
      render();
    }
    if (unsaved) {
      toast(`Couldn't save ${unsaved} song${unsaved === 1 ? "" : "s"} — they'll be gone after restart`, true);
    } else if (added) {
      toast(`Added ${added} song${added === 1 ? "" : "s"} to your library`);
    }
  }

  async function removeFromLibrary(id) {
    const t = byId(id);
    if (!t) return;
    try {
      if (t.source === "local") await LibraryDB.removeSong(id);
      else if (t.source === "saved") await PhoneYT.removeSong(id);
      else return;
    } catch {
      toast("Couldn't remove that song", true);
      return;
    }
    const wasCurrent = currentTrack() && currentTrack().id === id;
    state.tracks = state.tracks.filter((x) => x.id !== id);
    if (wasCurrent) {
      audio.pause();
      audio.removeAttribute("src");
      audio.load();
      state.queue = [];
      state.queuePos = -1;
    } else {
      const qi = state.queue.indexOf(id);
      if (qi !== -1) {
        state.queue.splice(qi, 1);
        if (qi < state.queuePos) state.queuePos--;
      }
    }
    if (state.likes.has(id)) {
      state.likes.delete(id);
      localStorage.setItem(LIKES_KEY, JSON.stringify([...state.likes]));
    }
    URL.revokeObjectURL(t.url);
    render();
    updateNowPlaying();
    toast(`Removed "${t.title}"`);
  }

  const filePicker = $("filePicker");
  filePicker.addEventListener("change", () => {
    addLocalFiles([...filePicker.files]);
    filePicker.value = "";
  });
  for (const id of ["addLocalBtn", "addLocalBtn2", "emptyLocalBtn", "mobileAddBtn", "libAddBtn"]) {
    $(id).addEventListener("click", () => filePicker.click());
  }

  // ---------- Cloud server ----------

  function normalizeBase(url) {
    let u = url.trim();
    if (!u) return null;
    if (!/^https?:\/\//i.test(u)) u = `http://${u}`;
    return u.replace(/\/+$/, "");
  }

  async function fetchManifest(base) {
    // Preferred: the bundled zima-server API. Fallback: a static songs.json
    // (for plain file hosts that can't run Node).
    for (const path of ["/api/songs", "/songs.json"]) {
      try {
        const res = await fetch(base + path, { signal: AbortSignal.timeout(8000) });
        if (!res.ok) continue;
        const data = await res.json();
        const list = Array.isArray(data) ? data : data.songs;
        if (Array.isArray(list)) return list;
      } catch {
        /* try next path */
      }
    }
    throw new Error(
      "No music API found at that address. Is zima-server.js running there?"
    );
  }

  async function connectServer(base, { silent = false } = {}) {
    const songs = await fetchManifest(base);
    // Replace any previous cloud tracks; keep local ones.
    state.tracks = state.tracks.filter((t) => t.source !== "cloud");
    for (const s of songs) {
      state.tracks.push({
        id: `cloud:${s.id ?? s.url}`,
        title: s.title || "Untitled",
        artist: s.artist || "Unknown artist",
        album: s.album || "",
        duration: s.duration || null,
        url: new URL(s.url, base + "/").href,
        source: "cloud",
      });
    }
    state.serverUrl = base;
    state.connected = true;
    localStorage.setItem(STORAGE_KEY, base);
    updateConnBadge();
    render();
    if (!silent)
      toast(`Connected — ${songs.length} song${songs.length === 1 ? "" : "s"} on your server`);
  }

  function disconnectServer() {
    state.tracks = state.tracks.filter((t) => t.source !== "cloud");
    state.connected = false;
    state.serverUrl = null;
    localStorage.removeItem(STORAGE_KEY);
    updateConnBadge();
    render();
    toast("Disconnected from server");
  }

  function updateConnBadge() {
    const badge = $("connBadge");
    badge.classList.toggle("online", state.connected);
    $("connBadgeText").textContent = state.connected
      ? new URL(state.serverUrl).host
      : "Offline";
    $("cloudCardSub").textContent = state.connected
      ? `Streaming from ${state.serverUrl}`
      : "Connect a ZimaBoard or any home server running the Playwave music server.";
    $("connectBtn").textContent = state.connected ? "Manage server" : "Connect server";
  }

  // ---------- Connect modal ----------

  const modal = $("connectModal");

  function openModal() {
    $("serverUrlInput").value = state.serverUrl || "";
    $("connectError").classList.add("hidden");
    $("disconnectBtn").classList.toggle("hidden", !state.connected);
    modal.classList.remove("hidden");
    $("serverUrlInput").focus();
  }
  const closeModal = () => modal.classList.add("hidden");

  for (const id of ["connectBtn", "emptyConnectBtn", "connBadge"]) {
    $(id).addEventListener("click", openModal);
  }
  $("cancelConnectBtn").addEventListener("click", closeModal);
  modal.addEventListener("click", (e) => {
    if (e.target === modal) closeModal();
  });
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") closeModal();
  });

  async function submitConnect() {
    const base = normalizeBase($("serverUrlInput").value);
    if (!base) return;
    const btn = $("doConnectBtn");
    btn.disabled = true;
    btn.textContent = "Connecting…";
    $("connectError").classList.add("hidden");
    try {
      await connectServer(base);
      closeModal();
    } catch (err) {
      const el = $("connectError");
      el.textContent = err.message || "Couldn't reach the server.";
      el.classList.remove("hidden");
    } finally {
      btn.disabled = false;
      btn.textContent = "Connect";
    }
  }

  $("doConnectBtn").addEventListener("click", submitConnect);
  $("serverUrlInput").addEventListener("keydown", (e) => {
    if (e.key === "Enter") submitConnect();
  });
  $("disconnectBtn").addEventListener("click", () => {
    disconnectServer();
    closeModal();
  });

  // ---------- Save from YouTube ----------

  const ytModal = $("ytModal");
  const ytJobs = new Map(); // id -> {title, status, progress, error}

  function openYtModal() {
    // Drop finished/failed jobs from earlier attempts so the list stays clean.
    for (const [key, job] of ytJobs) {
      if (job.status !== "downloading") ytJobs.delete(key);
    }
    renderYtJobs();
    $("ytModalSub").textContent = state.connected
      ? "The computer running your Playwave server downloads the audio with yt-dlp " +
        "and drops it into your music folder. Only save music you have the rights to " +
        "(your own uploads, Creative Commons, and so on)."
      : "No server connected, so the audio is downloaded on this device and kept in " +
        "the app's own storage. Only save music you have the rights to (your own " +
        "uploads, Creative Commons, and so on).";
    $("ytError").classList.add("hidden");
    ytModal.classList.remove("hidden");
    $("ytUrlInput").focus();
  }
  const closeYtModal = () => ytModal.classList.add("hidden");

  $("ytOpenBtn").addEventListener("click", openYtModal);
  $("ytCardBtn").addEventListener("click", openYtModal);
  $("ytCloseBtn").addEventListener("click", closeYtModal);
  ytModal.addEventListener("click", (e) => {
    if (e.target === ytModal) closeYtModal();
  });

  function renderYtJobs() {
    const box = $("ytJobs");
    box.innerHTML = "";
    for (const job of ytJobs.values()) {
      const el = document.createElement("div");
      el.className = `yt-job ${job.status}`;
      const label =
        job.status === "downloading"
          ? `${Math.round(job.progress)}%`
          : job.status === "done"
          ? "Saved"
          : "Failed";
      el.innerHTML =
        `<div class="yt-job-row"><span class="yt-job-title">${esc(job.title)}</span>` +
        `<span class="yt-job-status">${label}</span></div>` +
        `<div class="yt-job-bar"><div style="width:${job.progress}%"></div></div>` +
        (job.error ? `<div class="yt-job-error">${esc(job.error)}</div>` : "");
      box.appendChild(el);
    }
  }

  let deviceJobSeq = 0;

  // No server connected: download on this device via PhoneYT (works inside
  // the Android app's WebView; a normal browser tab gets a clear error).
  async function deviceYtDownload(raw) {
    const key = `device-${++deviceJobSeq}`;
    ytJobs.set(key, { title: raw, status: "downloading", progress: 0, error: null });
    renderYtJobs();
    try {
      const song = await PhoneYT.download(raw, (p) => {
        const j = ytJobs.get(key);
        j.progress = p;
        renderYtJobs();
      });
      ytJobs.set(key, {
        title: `${song.artist} - ${song.title}`,
        status: "done",
        progress: 100,
        error: null,
      });
      renderYtJobs();
      addSavedTrack(song);
      render();
      toast(`Saved "${song.title}" to this device`);
    } catch (err) {
      ytJobs.set(key, {
        ...ytJobs.get(key),
        status: "error",
        error: PhoneYT.friendlyError(err),
      });
      renderYtJobs();
      toast("YouTube download failed", true);
    }
  }

  function addSavedTrack(song) {
    if (byId(song.id)) return;
    state.tracks.push({
      id: song.id,
      title: song.title,
      artist: song.artist,
      album: song.album || "Saved from YouTube",
      duration: song.duration,
      mime: song.mime || (song.blob && song.blob.type) || "audio/mp4",
      size: (song.blob && song.blob.size) || null,
      fileName: "",
      cover: song.cover || null,
      url: URL.createObjectURL(song.blob),
      source: "saved",
    });
  }

  async function submitYtDownload() {
    const raw = $("ytUrlInput").value.trim();
    if (!raw) return;
    const errEl = $("ytError");
    errEl.classList.add("hidden");
    const btn = $("ytDownloadBtn");
    btn.disabled = true;
    if (!state.connected) {
      $("ytUrlInput").value = "";
      deviceYtDownload(raw).finally(() => (btn.disabled = false));
      return;
    }
    try {
      const res = await fetch(`${state.serverUrl}/api/download`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ url: raw }),
      });
      const data = await res.json();
      if (!res.ok) {
        errEl.textContent = data.hint ? `${data.error}. ${data.hint}` : data.error;
        errEl.classList.remove("hidden");
        return;
      }
      $("ytUrlInput").value = "";
      ytJobs.set(data.id, { title: raw, status: "downloading", progress: 0, error: null });
      renderYtJobs();
      pollYtJob(data.id);
    } catch {
      errEl.textContent = "Couldn't reach the server.";
      errEl.classList.remove("hidden");
    } finally {
      btn.disabled = false;
    }
  }

  function pollYtJob(id) {
    const timer = setInterval(async () => {
      let job;
      try {
        const res = await fetch(`${state.serverUrl}/api/download/${id}`);
        if (!res.ok) throw new Error();
        job = await res.json();
      } catch {
        clearInterval(timer);
        ytJobs.set(id, { ...ytJobs.get(id), status: "error", error: "Lost contact with the server." });
        renderYtJobs();
        return;
      }
      ytJobs.set(id, {
        title: job.title || ytJobs.get(id).title,
        status: job.status,
        progress: job.progress,
        error: job.error,
      });
      renderYtJobs();
      if (job.status === "done") {
        clearInterval(timer);
        toast(`Saved "${job.title || "song"}" to your library`);
        connectServer(state.serverUrl, { silent: true }).catch(() => {});
      } else if (job.status === "error") {
        clearInterval(timer);
        toast("YouTube download failed", true);
      }
    }, 1500);
  }

  $("ytDownloadBtn").addEventListener("click", submitYtDownload);
  $("ytUrlInput").addEventListener("keydown", (e) => {
    if (e.key === "Enter") submitYtDownload();
  });

  // ---------- Edit song (artist, title, album, cover art) ----------

  const editModal = $("editModal");
  const coverPicker = $("coverPicker");
  const coverBrowser = $("coverBrowser");
  const coverSearchInput = $("coverSearchInput");
  const coverGrid = $("coverGrid");
  const coverSearchStatus = $("coverSearchStatus");
  let editingId = null;
  let editDraftCover = null;
  let textReqSeq = 0;
  const nativeTextPending = new Map();

  window.PlaywaveNativeTextDone = (id, ok, errMsg) => {
    const p = nativeTextPending.get(id);
    if (!p) return;
    nativeTextPending.delete(id);
    if (!ok) {
      p.reject(new Error(errMsg || "Request failed"));
      return;
    }
    try {
      p.resolve(window.PlaywaveNative.takeText(id) || "");
    } catch (e) {
      p.reject(e);
    }
  };

  function fetchTextSmart(url) {
    if (window.PlaywaveNative && typeof window.PlaywaveNative.fetchText === "function") {
      return new Promise((resolve, reject) => {
        const id = `txt-${++textReqSeq}-${Date.now()}`;
        nativeTextPending.set(id, { resolve, reject });
        try {
          window.PlaywaveNative.fetchText(id, url);
        } catch (e) {
          nativeTextPending.delete(id);
          reject(e);
        }
      });
    }
    return fetch(url).then((r) => {
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      return r.text();
    });
  }

  function fetchImageBlobSmart(url) {
    // Inside Android WebView (file://), XHR has universal access; on http(s), fetch() works cleanly.
    if (location.protocol === "file:") {
      return new Promise((resolve, reject) => {
        const x = new XMLHttpRequest();
        x.open("GET", url, true);
        x.responseType = "blob";
        x.onload = () => {
          if (x.status >= 200 && x.status < 300 && x.response) resolve(x.response);
          else reject(new Error(`HTTP ${x.status}`));
        };
        x.onerror = () => reject(new Error("Network error"));
        x.send();
      });
    }
    return fetch(url).then((r) => {
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      return r.blob();
    });
  }

  function renderEditAudioInfo(t) {
    const box = $("editAudioInfo");
    const q = getAudioQuality(t);
    if (!q) {
      box.classList.add("hidden");
      return;
    }
    box.classList.remove("hidden");
    box.innerHTML =
      `<div class="eai-head">Audio quality</div>` +
      `<div class="eai-grid">` +
      `<span><b>Format</b>${esc(q.lossless ? `${q.codec} (Lossless)` : q.codec)}</span>` +
      `<span><b>Bitrate</b>${esc(q.kbps ? `${q.kbps} kbps` : "Variable")}</span>` +
      `<span><b>Duration</b>${esc(q.durationText)}</span>` +
      `<span><b>Size</b>${esc(q.sizeText || "—")}</span>` +
      `</div>`;
  }

  function renderEditCoverPreview() {
    const t = byId(editingId);
    const previewTrack = {
      title: $("editTitleInput").value.trim() || (t && t.title) || "",
      artist: $("editArtistInput").value.trim() || (t && t.artist) || "",
      cover: editDraftCover,
    };
    applyCoverEl($("editCoverPreview"), previewTrack);
    $("editResetCoverBtn").classList.toggle("hidden", !editDraftCover);
  }

  function openEditModal(id) {
    const t = byId(id);
    if (!isEditable(t)) return;
    editingId = id;
    editDraftCover = t.cover || null;
    $("editArtistInput").value = t.artist || "";
    $("editTitleInput").value = t.title || "";
    $("editAlbumInput").value = t.album || "";
    coverBrowser.classList.add("hidden");
    coverGrid.innerHTML = "";
    coverSearchStatus.classList.add("hidden");
    const defaultQ = [t.artist, t.album && t.album !== "Local files" && t.album !== "Saved from YouTube" ? t.album : t.title]
      .filter((x) => x && x !== "Unknown artist")
      .join(" ")
      .trim();
    coverSearchInput.value = defaultQ || "Kanye West";
    renderEditCoverPreview();
    renderEditAudioInfo(t);
    editModal.classList.remove("hidden");
    syncToastPosition();
  }

  function closeEditModal() {
    editModal.classList.add("hidden");
    coverBrowser.classList.add("hidden");
    editingId = null;
    editDraftCover = null;
  }

  let coverSearchToken = 0;

  async function searchOnlineCovers(query) {
    const q = (query || "").trim();
    if (!q) return;
    const tok = ++coverSearchToken;
    coverSearchInput.value = q;
    coverBrowser.classList.remove("hidden");
    coverSearchStatus.textContent = `Searching covers for "${q}"…`;
    coverSearchStatus.classList.remove("hidden");
    coverGrid.innerHTML = "";

    document.querySelectorAll("#coverChips .chip-btn").forEach((c) => {
      c.classList.toggle("active", c.dataset.coverQ.toLowerCase() === q.toLowerCase());
    });

    try {
      const apiUrl = `https://itunes.apple.com/search?term=${encodeURIComponent(q)}&entity=album&limit=24`;
      const raw = await fetchTextSmart(apiUrl);
      if (tok !== coverSearchToken) return;
      const data = JSON.parse(raw);
      const seen = new Set();
      const items = [];
      for (const r of data.results || []) {
        if (!r.artworkUrl100) continue;
        const hiRes = r.artworkUrl100.replace(/100x100bb/g, "600x600bb");
        if (seen.has(hiRes)) continue;
        seen.add(hiRes);
        items.push({
          thumb: r.artworkUrl100.replace(/100x100bb/g, "300x300bb"),
          hiRes,
          album: r.collectionName || "",
          artist: r.artistName || "",
        });
        if (items.length >= 18) break;
      }

      if (!items.length) {
        coverSearchStatus.textContent = "No album covers found. Try another artist or album name.";
        return;
      }

      coverSearchStatus.classList.add("hidden");
      for (const item of items) {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "cover-pick-tile";
        btn.title = `${item.album} — ${item.artist}`;
        btn.innerHTML =
          `<img src="${esc(item.thumb)}" alt="${esc(item.album)}" loading="lazy" referrerpolicy="no-referrer">` +
          `<span class="cover-pick-cap">${esc(item.album)}</span>`;
        btn.addEventListener("click", async () => {
          btn.classList.add("loading");
          try {
            const blob = await fetchImageBlobSmart(item.hiRes);
            editDraftCover = await compressCoverImage(blob, 512);
            renderEditCoverPreview();
            const curAlb = $("editAlbumInput").value.trim();
            if ((!curAlb || curAlb === "Local files" || curAlb === "Saved from YouTube") && item.album) {
              $("editAlbumInput").value = item.album;
            }
            toast(`Selected "${item.album || "cover art"}"`);
          } catch {
            toast("Couldn't download that cover", true);
          } finally {
            btn.classList.remove("loading");
          }
        });
        coverGrid.appendChild(btn);
      }
    } catch {
      if (tok !== coverSearchToken) return;
      coverSearchStatus.textContent = "Couldn't reach the cover catalog. Check your internet connection.";
    }
  }

  $("editPickCoverBtn").addEventListener("click", () => coverPicker.click());
  $("editBrowseCoverBtn").addEventListener("click", () => {
    const opening = coverBrowser.classList.contains("hidden");
    coverBrowser.classList.toggle("hidden");
    if (opening && !coverGrid.children.length) {
      searchOnlineCovers(coverSearchInput.value || "Kanye West");
    }
  });
  $("coverSearchBtn").addEventListener("click", () => searchOnlineCovers(coverSearchInput.value));
  coverSearchInput.addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      searchOnlineCovers(coverSearchInput.value);
    }
  });
  document.querySelectorAll("#coverChips .chip-btn").forEach((chip) => {
    chip.addEventListener("click", () => searchOnlineCovers(chip.dataset.coverQ));
  });

  $("editResetCoverBtn").addEventListener("click", () => {
    editDraftCover = null;
    renderEditCoverPreview();
  });

  coverPicker.addEventListener("change", async () => {
    const f = coverPicker.files && coverPicker.files[0];
    coverPicker.value = "";
    if (!f) return;
    try {
      editDraftCover = await compressCoverImage(f, 512);
      renderEditCoverPreview();
    } catch {
      toast("Couldn't use that image", true);
    }
  });

  async function saveEditModal() {
    const t = byId(editingId);
    if (!t) return;
    const artist = $("editArtistInput").value.trim() || "Unknown artist";
    const title = $("editTitleInput").value.trim() || t.title || "Untitled";
    const album = $("editAlbumInput").value.trim() || (t.source === "saved" ? "Saved from YouTube" : "Local files");
    const changes = { artist, title, album, cover: editDraftCover };

    const btn = $("editSaveBtn");
    btn.disabled = true;
    try {
      if (t.source === "local") await LibraryDB.updateSong(t.id, changes);
      else if (t.source === "saved") await PhoneYT.updateSong(t.id, changes);
      Object.assign(t, changes);
      render();
      if (currentTrack() && currentTrack().id === t.id) {
        updateNowPlaying();
        updateMediaSession(t);
      }
      closeEditModal();
      toast(`Saved "${t.title}"`);
    } catch {
      toast("Couldn't save changes", true);
    } finally {
      btn.disabled = false;
    }
  }

  $("editSaveBtn").addEventListener("click", saveEditModal);
  $("editCancelBtn").addEventListener("click", closeEditModal);
  $("editRemoveBtn").addEventListener("click", () => {
    const t = byId(editingId);
    if (!t) return;
    if (confirm(`Remove "${t.title}" from this device?`)) {
      const id = t.id;
      closeEditModal();
      removeFromLibrary(id);
    }
  });
  editModal.addEventListener("click", (e) => {
    if (e.target === editModal) closeEditModal();
  });
  for (const id of ["editArtistInput", "editTitleInput", "editAlbumInput"]) {
    $(id).addEventListener("keydown", (e) => {
      if (e.key === "Enter") saveEditModal();
    });
  }

  // ---------- Settings ----------

  const settingsModal = $("settingsModal");

  function saveSettings() {
    try { localStorage.setItem(SETTINGS_KEY, JSON.stringify(settings)); } catch { /* ignore */ }
  }

  function applySettings() {
    const root = document.documentElement;
    if (settings.theme === "glass") root.dataset.theme = "glass";
    else delete root.dataset.theme;

    if (settings.reduceMotion) root.dataset.reduceMotion = "true";
    else delete root.dataset.reduceMotion;

    $("themeOledBtn").classList.toggle("active", settings.theme !== "glass");
    $("themeGlassBtn").classList.toggle("active", settings.theme === "glass");
    $("reduceMotionToggle").checked = Boolean(settings.reduceMotion);
    $("resumeLastToggle").checked = Boolean(settings.resumeLast);
    $("mediaNotifToggle").checked = Boolean(settings.mediaNotif);

    syncNativeMedia();
  }

  async function refreshSettingsMeta() {
    $("settingsServerMeta").textContent = state.connected
      ? new URL(state.serverUrl).host
      : "Not connected";
    try {
      const [local, yt] = await Promise.all([
        LibraryDB.allSongs().catch(() => []),
        PhoneYT.allSaved().catch(() => []),
      ]);
      const all = [...local, ...yt];
      let bytes = 0;
      for (const s of all) {
        if (s.blob && s.blob.size) bytes += s.blob.size;
        if (s.cover) bytes += s.cover.length;
      }
      const mb = (bytes / (1024 * 1024)).toFixed(1);
      $("settingsStorageMeta").textContent =
        `${all.length} song${all.length === 1 ? "" : "s"} · ${mb} MB`;
      $("settingsClearBtn").disabled = all.length === 0;
    } catch {
      $("settingsStorageMeta").textContent = "Unavailable";
    }
  }

  function openSettingsModal() {
    applySettings();
    refreshSettingsMeta();
    settingsModal.classList.remove("hidden");
    syncToastPosition();
  }
  const closeSettingsModal = () => settingsModal.classList.add("hidden");

  $("settingsBtn").addEventListener("click", openSettingsModal);
  $("settingsCloseBtn").addEventListener("click", closeSettingsModal);
  settingsModal.addEventListener("click", (e) => {
    if (e.target === settingsModal) closeSettingsModal();
  });

  for (const btn of [$("themeOledBtn"), $("themeGlassBtn")]) {
    btn.addEventListener("click", () => {
      settings.theme = btn.dataset.themeChoice;
      saveSettings();
      applySettings();
    });
  }

  $("reduceMotionToggle").addEventListener("change", (e) => {
    settings.reduceMotion = e.target.checked;
    saveSettings();
    applySettings();
  });

  $("resumeLastToggle").addEventListener("change", (e) => {
    settings.resumeLast = e.target.checked;
    saveSettings();
  });

  $("mediaNotifToggle").addEventListener("change", (e) => {
    settings.mediaNotif = e.target.checked;
    saveSettings();
    if (settings.mediaNotif && window.PlaywaveNative && window.PlaywaveNative.requestNotificationPermission) {
      try { window.PlaywaveNative.requestNotificationPermission(); } catch { /* ignore */ }
    }
    applySettings();
  });

  $("settingsServerBtn").addEventListener("click", () => {
    closeSettingsModal();
    openModal();
  });

  $("settingsClearBtn").addEventListener("click", async () => {
    if (!confirm("Delete all songs saved on this device? This cannot be undone.")) return;
    try {
      await Promise.all([
        LibraryDB.clearAll().catch(() => {}),
        PhoneYT.clearAll().catch(() => {}),
      ]);
      const cur = currentTrack();
      for (const t of state.tracks) {
        if (t.source === "local" || t.source === "saved") {
          try { URL.revokeObjectURL(t.url); } catch { /* ignore */ }
        }
      }
      state.tracks = state.tracks.filter((t) => t.source !== "local" && t.source !== "saved");
      if (cur && (cur.source === "local" || cur.source === "saved")) {
        audio.pause();
        audio.removeAttribute("src");
        audio.load();
        state.queue = [];
        state.queuePos = -1;
        updateNowPlaying();
      }
      render();
      refreshSettingsMeta();
      toast("Cleared on-device library");
    } catch {
      toast("Couldn't clear library", true);
    }
  });

  // Apply saved theme & motion preference immediately before first paint.
  applySettings();

  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") {
      closeSettingsModal();
      closeYtModal();
      closeEditModal();
      closeNowPlayingSheet();
    }
  });

  // Android back button hook: closes open overlays before exiting the activity.
  window.PlaywaveBack = () => {
    if (!settingsModal.classList.contains("hidden")) { closeSettingsModal(); return true; }
    if (!editModal.classList.contains("hidden")) { closeEditModal(); return true; }
    if (!ytModal.classList.contains("hidden")) { closeYtModal(); return true; }
    if (!modal.classList.contains("hidden")) { closeModal(); return true; }
    if (npSheet.classList.contains("open")) { closeNowPlayingSheet(); return true; }
    return false;
  };

  // Android media notification / lock-screen / One UI Now Bar action hook.
  window.PlaywaveNativeAction = (action) => {
    if (!action) return;
    if (action.startsWith("seek:")) {
      const ms = Number(action.slice(5));
      if (Number.isFinite(ms) && Number.isFinite(audio.duration) && audio.duration > 0) {
        const sec = Math.max(0, Math.min(audio.duration, ms / 1000));
        audio.currentTime = sec;
        const pct = (sec / audio.duration) * 100;
        syncSeekUI(pct * 10, pct, sec);
        updateMediaSessionPosition();
        syncNativeMedia();
      }
      return;
    }
    if (action === "play") {
      if (!currentTrack() && state.tracks.length) playTrack(state.tracks[0].id);
      else audio.play().catch(() => {});
    } else if (action === "pause") {
      audio.pause();
    } else if (action === "toggle") {
      togglePlay();
    } else if (action === "prev") {
      prev();
    } else if (action === "next") {
      next();
    } else if (action === "shuffle") {
      toggleShuffle();
    } else if (action === "like") {
      toggleLike();
    } else if (action === "stop") {
      audio.pause();
    }
  };

  // ---------- Boot ----------

  function setGreeting() {
    const h = new Date().getHours();
    $("greeting").textContent =
      h < 5 ? "Good night" : h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening";
  }

  function restoreLastTrack() {
    if (!settings.resumeLast || currentTrack()) return;
    const lastId = localStorage.getItem(LAST_TRACK_KEY);
    if (!lastId) return;
    const t = byId(lastId);
    if (!t) return;
    state.queue = buildQueue();
    state.queuePos = state.queue.indexOf(t.id);
    if (state.queuePos < 0) return;
    audio.src = t.url;
    updateNowPlaying();
    updatePlayingHighlights();
    updateMediaSession(t);
  }

  async function boot() {
    setGreeting();
    applySettings();

    // Songs previously added from this device's files.
    try {
      for (const song of await LibraryDB.allSongs()) addLocalTrack(song);
    } catch {
      /* IndexedDB unavailable — nothing to restore */
    }

    // Songs previously saved from YouTube onto this device.
    try {
      const saved = await PhoneYT.allSaved();
      saved.sort((a, b) => (a.savedAt || 0) - (b.savedAt || 0));
      for (const song of saved) addSavedTrack(song);
    } catch {
      /* IndexedDB unavailable — nothing to restore */
    }

    render();
    restoreLastTrack();
    updateConnBadge();

    // 1. If the app is being served by zima-server itself, use it directly.
    // 2. Otherwise reconnect to the last-used server.
    const candidates = [];
    if (location.protocol.startsWith("http")) candidates.push(location.origin);
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved && !candidates.includes(saved)) candidates.push(saved);

    for (const base of candidates) {
      try {
        await connectServer(base, { silent: true });
        restoreLastTrack();
        toast(`Connected to ${new URL(base).host}`);
        return;
      } catch {
        /* try next candidate */
      }
    }
  }

  boot();
})();
