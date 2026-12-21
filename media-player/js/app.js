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
    libTab: "all",       // all | liked | albums | artists
    libDetail: null,     // null | { type: "album"|"artist", key: string, title: string }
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

    const shortCodec = codec.split(" · ")[0];
    const shortBadge = lossless
      ? "Lossless"
      : kbps
        ? `${shortCodec} · ${kbps} kbps`
        : shortCodec;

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
      shortBadge,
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
  const HEART_SVG =
    '<svg viewBox="0 0 24 24"><path d="M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z"/></svg>';
  const GENERIC_ALBUMS = new Set(["", "Local files", "Saved from YouTube", "Playwave Demo", "Music Server"]);

  function esc(s) {
    return String(s).replace(/[&<>"']/g, (c) =>
      ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c])
    );
  }

  const CHECK_SVG =
    '<svg viewBox="0 0 24 24"><path d="M9.9 15.9a1 1 0 0 1-.71-.29l-3.1-3.1a1 1 0 1 1 1.42-1.42l2.39 2.4 5.6-5.6a1 1 0 1 1 1.42 1.42l-6.31 6.3a1 1 0 0 1-.71.29z"/></svg>';

  function prefersReducedMotion() {
    return Boolean(
      settings.reduceMotion ||
      (window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches)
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
  let toastActionHandler = null;

  function dismissToast() {
    const el = $("toast");
    clearTimeout(toastTimer);
    clearTimeout(toastHideTimer);
    el.classList.add("leaving");
    toastHideTimer = setTimeout(() => {
      el.classList.add("hidden");
      el.classList.remove("leaving", "has-action");
      toastActionHandler = null;
    }, 200);
  }

  $("toastAction").addEventListener("click", (e) => {
    e.stopPropagation();
    const fn = toastActionHandler;
    dismissToast();
    if (typeof fn === "function") fn();
  });

  function toast(msg, opts = false) {
    const isError = typeof opts === "boolean" ? opts : Boolean(opts && opts.isError);
    const actionLabel = typeof opts === "object" && opts ? opts.actionLabel || "" : "";
    const onAction = typeof opts === "object" && opts ? opts.onAction || null : null;
    const el = $("toast");
    const textEl = $("toastText");
    const actEl = $("toastAction");
    textEl.textContent = msg;
    const hasAct = Boolean(actionLabel && typeof onAction === "function");
    toastActionHandler = hasAct ? onAction : null;
    actEl.textContent = actionLabel;
    actEl.classList.toggle("hidden", !hasAct);
    el.classList.toggle("has-action", hasAct);
    el.classList.toggle("error", isError);
    el.classList.toggle("top", hasOpenOverlay());
    el.classList.remove("hidden", "leaving");
    clearTimeout(toastTimer);
    clearTimeout(toastHideTimer);
    toastTimer = setTimeout(dismissToast, hasAct ? 3800 : 3200);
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
    if (name === "library") {
      requestAnimationFrame(() => syncLibChipSlider(false));
    }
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

  function getLikedTracks() {
    return state.tracks.filter((t) => state.likes.has(t.id));
  }

  function formatTotalRuntime(tracks) {
    let total = 0;
    for (const t of tracks) {
      if (Number.isFinite(t.duration) && t.duration > 0) total += t.duration;
    }
    if (total <= 0) return "";
    const hrs = Math.floor(total / 3600);
    const mins = Math.floor((total % 3600) / 60);
    const secs = Math.floor(total % 60);
    if (hrs > 0) return `${hrs} hr ${mins} min`;
    if (mins >= 10) return `${mins} min`;
    if (mins > 0) return `${mins} min ${secs} sec`;
    return `${secs} sec`;
  }

  function getAlbums(fromTracks = state.tracks) {
    const hasRealAlbum = fromTracks.some((t) => {
      const a = (t.album || "").trim();
      return a && !GENERIC_ALBUMS.has(a);
    });
    const map = new Map();
    for (const t of fromTracks) {
      const raw = (t.album || "").trim();
      const isGeneric = !raw || GENERIC_ALBUMS.has(raw);
      if (hasRealAlbum && isGeneric) continue;
      const title = raw || "Local files";
      const key = title.toLowerCase();
      let entry = map.get(key);
      if (!entry) {
        entry = { key, title, tracks: [], artists: new Set(), coverTrack: null };
        map.set(key, entry);
      }
      entry.tracks.push(t);
      if (t.artist && t.artist !== "Unknown artist") entry.artists.add(t.artist);
      if (!entry.coverTrack && t.cover) entry.coverTrack = t;
    }
    return [...map.values()]
      .map((a) => ({
        ...a,
        artistLabel:
          a.artists.size === 0
            ? "Unknown artist"
            : a.artists.size === 1
              ? [...a.artists][0]
              : "Various Artists",
        coverTrack: a.coverTrack || a.tracks[0] || null,
      }))
      .sort((a, b) => b.tracks.length - a.tracks.length || a.title.localeCompare(b.title));
  }

  function getArtists(fromTracks = state.tracks) {
    const map = new Map();
    for (const t of fromTracks) {
      const name = (t.artist || "Unknown artist").trim() || "Unknown artist";
      const key = name.toLowerCase();
      let entry = map.get(key);
      if (!entry) {
        entry = { key, name, tracks: [], coverTrack: null };
        map.set(key, entry);
      }
      entry.tracks.push(t);
      if (!entry.coverTrack && t.cover) entry.coverTrack = t;
    }
    return [...map.values()]
      .map((ar) => {
        const realAlbums = getAlbums(
          ar.tracks.filter((t) => {
            const a = (t.album || "").trim();
            return a && !GENERIC_ALBUMS.has(a);
          })
        );
        return {
          ...ar,
          albums: realAlbums,
          coverTrack: ar.coverTrack || ar.tracks[0] || null,
        };
      })
      .sort((a, b) => b.tracks.length - a.tracks.length || a.name.localeCompare(b.name));
  }

  let detailAccentToken = 0;
  function applyDetailHeroAccent(track) {
    const hero = $("libDetailHero");
    if (!hero) return;
    const tok = ++detailAccentToken;
    const paint = (pal) => {
      if (!pal || pal.mono) {
        hero.style.setProperty("--detail-bg-top", "#26262a");
        hero.style.setProperty("--detail-bg-bot", "rgba(14, 14, 16, 0.3)");
        return;
      }
      const h = pal.h;
      const sTop = Math.round(Math.max(46, Math.min(82, pal.s * 94)));
      const sBot = Math.round(Math.max(30, Math.min(62, pal.s * 72)));
      hero.style.setProperty("--detail-bg-top", `hsl(${h} ${sTop}% 30%)`);
      hero.style.setProperty("--detail-bg-bot", `hsla(${h}, ${sBot}%, 11%, 0.36)`);
    };
    if (!track) {
      paint(null);
      return;
    }
    const fallbackH = hashHue((track.artist || "") + (track.title || ""));
    if (!track.cover) {
      paint({ h: fallbackH, s: 0.68, mono: false });
      return;
    }
    extractCoverColor(track.cover).then((pal) => {
      if (tok !== detailAccentToken) return;
      paint(pal || { h: fallbackH, s: 0.65, mono: false });
    });
  }

  let activeDetailTracks = [];

  function syncLibChipSlider(animate = true) {
    const bar = $("libFilterBar");
    const slider = $("libChipSlider");
    if (!bar || !slider) return;
    const active = bar.querySelector(".lib-chip.active");
    if (!active || active.offsetWidth <= 0) return;
    const noAnim = !animate || prefersReducedMotion();
    if (noAnim) bar.classList.add("no-anim");
    slider.style.width = `${active.offsetWidth}px`;
    slider.style.transform = `translate3d(${active.offsetLeft}px, 0, 0)`;
    bar.classList.add("has-slider");
    if (noAnim) {
      void slider.offsetWidth;
      bar.classList.remove("no-anim");
    }
  }

  window.addEventListener("resize", () => {
    if (!$("view-library").classList.contains("hidden")) syncLibChipSlider(false);
  });

  function openAlbumDetail(key) {
    staggerThisRender = false;
    state.libTab = "albums";
    state.libDetail = { type: "album", key };
    renderLibrary();
    if (!prefersReducedMotion()) replay([$("libDetailWrap")], "pw-detail-in");
    $("content").scrollTop = 0;
  }

  function openArtistDetail(key) {
    staggerThisRender = false;
    state.libTab = "artists";
    state.libDetail = { type: "artist", key };
    renderLibrary();
    if (!prefersReducedMotion()) replay([$("libDetailWrap")], "pw-detail-in");
    $("content").scrollTop = 0;
  }

  function closeLibDetail() {
    if (!state.libDetail) return false;
    staggerThisRender = false;
    state.libDetail = null;
    renderLibrary();
    if (!prefersReducedMotion()) {
      const target =
        state.libTab === "albums" || state.libTab === "artists"
          ? $("libGridWrap")
          : $("libListWrap");
      replay([target], "pw-detail-back");
    }
    $("content").scrollTop = 0;
    return true;
  }

  function openLikedSongsView() {
    staggerThisRender = false;
    state.libTab = "liked";
    state.libDetail = null;
    showView("library");
    renderLibrary();
  }

  function renderEntityCard({ title, sub, coverTrack, round = false, onClick }) {
    const card = document.createElement("button");
    card.type = "button";
    card.className = "entity-card";
    card.innerHTML =
      `<div class="entity-art${round ? " artist-round" : ""}" style="${coverTrack ? coverStyle(coverTrack) : ""}">${coverTrack ? coverInner(coverTrack) : NOTE_SVG}</div>` +
      `<div class="entity-title">${esc(title)}</div>` +
      `<div class="entity-sub">${esc(sub)}</div>`;
    card.addEventListener("click", onClick);
    return card;
  }

  function renderLibrary() {
    document.querySelectorAll("#libFilterBar .lib-chip").forEach((chip) => {
      const active = chip.dataset.libTab === state.libTab;
      chip.classList.toggle("active", active);
      chip.setAttribute("aria-selected", active ? "true" : "false");
    });
    syncLibChipSlider(true);

    const listWrap = $("libListWrap");
    const gridWrap = $("libGridWrap");
    const detailWrap = $("libDetailWrap");

    // Validate open detail target still exists after track edits/removals.
    if (state.libDetail) {
      if (state.libDetail.type === "album") {
        const album = getAlbums().find((a) => a.key === state.libDetail.key);
        if (album) {
          listWrap.classList.add("hidden");
          gridWrap.classList.add("hidden");
          detailWrap.classList.remove("hidden");
          $("libDetailBackLabel").textContent = "Albums";
          const art = $("libDetailArt");
          art.classList.remove("artist-round");
          applyCoverEl(art, album.coverTrack);
          $("libDetailKicker").textContent = "Album";
          $("libDetailTitle").textContent = album.title;
          $("libDetailSub").textContent = album.artistLabel;
          const rt = formatTotalRuntime(album.tracks);
          $("libDetailMeta").textContent =
            `${album.tracks.length} song${album.tracks.length === 1 ? "" : "s"}${rt ? ` · ${rt}` : ""}`;
          $("libDetailAlbumsWrap").classList.add("hidden");
          applyDetailHeroAccent(album.coverTrack);
          activeDetailTracks = album.tracks;
          renderTable($("libDetailTable"), album.tracks);
          updatePlayingHighlights();
          return;
        }
        state.libDetail = null;
      } else if (state.libDetail.type === "artist") {
        const artist = getArtists().find((a) => a.key === state.libDetail.key);
        if (artist) {
          listWrap.classList.add("hidden");
          gridWrap.classList.add("hidden");
          detailWrap.classList.remove("hidden");
          $("libDetailBackLabel").textContent = "Artists";
          const art = $("libDetailArt");
          art.classList.add("artist-round");
          applyCoverEl(art, artist.coverTrack);
          $("libDetailKicker").textContent = "Artist";
          $("libDetailTitle").textContent = artist.name;
          $("libDetailSub").textContent = artist.albums.length
            ? `${artist.albums.length} album${artist.albums.length === 1 ? "" : "s"}`
            : "Library Artist";
          const rt = formatTotalRuntime(artist.tracks);
          $("libDetailMeta").textContent =
            `${artist.tracks.length} song${artist.tracks.length === 1 ? "" : "s"}${rt ? ` · ${rt}` : ""}`;
          applyDetailHeroAccent(artist.coverTrack);

          const albWrap = $("libDetailAlbumsWrap");
          const albGrid = $("libDetailAlbums");
          albGrid.innerHTML = "";
          if (artist.albums.length) {
            albWrap.classList.remove("hidden");
            for (const alb of artist.albums) {
              albGrid.appendChild(
                renderEntityCard({
                  title: alb.title,
                  sub: `${alb.tracks.length} song${alb.tracks.length === 1 ? "" : "s"}`,
                  coverTrack: alb.coverTrack,
                  onClick: () => openAlbumDetail(alb.key),
                })
              );
            }
          } else {
            albWrap.classList.add("hidden");
          }

          activeDetailTracks = artist.tracks;
          renderTable($("libDetailTable"), artist.tracks);
          updatePlayingHighlights();
          return;
        }
        state.libDetail = null;
      }
    }

    detailWrap.classList.add("hidden");

    if (state.libTab === "all" || state.libTab === "liked") {
      listWrap.classList.remove("hidden");
      gridWrap.classList.add("hidden");
      const isLiked = state.libTab === "liked";
      const tracks = isLiked ? getLikedTracks() : state.tracks;
      const heroArt = $("libHeroArt");
      heroArt.classList.toggle("liked-art", isLiked);
      heroArt.innerHTML = isLiked ? HEART_SVG : NOTE_SVG;
      $("libHeroKicker").textContent = isLiked ? "Collection" : "Playlist";
      $("libHeroTitle").textContent = isLiked ? "Liked Songs" : "All Songs";
      const rt = formatTotalRuntime(tracks);
      $("libMeta").textContent =
        `${tracks.length} song${tracks.length === 1 ? "" : "s"}${rt ? ` · ${rt}` : ""}`;
      renderTable($("libraryTable"), tracks);
      const emptyEl = $("libEmptyNote");
      if (!tracks.length) {
        emptyEl.textContent = isLiked
          ? "No liked songs yet — tap the + circle on any playing track to save it here."
          : "Your library is empty — add audio files from your phone or download with Seal.";
        emptyEl.classList.remove("hidden");
      } else {
        emptyEl.classList.add("hidden");
      }
      updatePlayingHighlights();
      return;
    }

    // Albums or Artists grid
    listWrap.classList.add("hidden");
    gridWrap.classList.remove("hidden");
    const grid = $("libGrid");
    const empty = $("libGridEmpty");
    grid.innerHTML = "";
    stagger(grid);

    if (state.libTab === "albums") {
      const albums = getAlbums();
      if (!albums.length) {
        empty.textContent = "No albums yet — edit a song's album tag or import tagged music files.";
        empty.classList.remove("hidden");
        return;
      }
      empty.classList.add("hidden");
      for (const alb of albums) {
        grid.appendChild(
          renderEntityCard({
            title: alb.title,
            sub: `${alb.artistLabel} · ${alb.tracks.length} song${alb.tracks.length === 1 ? "" : "s"}`,
            coverTrack: alb.coverTrack,
            onClick: () => openAlbumDetail(alb.key),
          })
        );
      }
      return;
    }

    const artists = getArtists();
    if (!artists.length) {
      empty.textContent = "No artists yet — add songs to your library to browse by artist.";
      empty.classList.remove("hidden");
      return;
    }
    empty.classList.add("hidden");
    for (const ar of artists) {
      const albPart = ar.albums.length
        ? `${ar.albums.length} album${ar.albums.length === 1 ? "" : "s"} · `
        : "";
      grid.appendChild(
        renderEntityCard({
          title: ar.name,
          sub: `${albPart}${ar.tracks.length} song${ar.tracks.length === 1 ? "" : "s"}`,
          coverTrack: ar.coverTrack,
          round: true,
          onClick: () => openArtistDetail(ar.key),
        })
      );
    }
  }

  function render() {
    refreshStaggerFlag();
    renderQuickGrid();
    renderCardGrid();
    renderLibrary();
    renderSearch();
    renderSidebarList();
    $("homeEmpty").classList.toggle("hidden", state.tracks.length > 0);
    $("quickGrid").classList.toggle("hidden", state.tracks.length === 0);
    document.querySelector(".section-head").classList.toggle("hidden", state.tracks.length === 0);
    updatePlayingHighlights();
  }

  function renderQuickGrid() {
    const grid = $("quickGrid");
    grid.innerHTML = "";
    stagger(grid);
    const likedTracks = getLikedTracks();
    const maxTrackCards = likedTracks.length > 0 ? 5 : 6;
    if (likedTracks.length > 0) {
      const card = document.createElement("div");
      card.className = "quick-card";
      card.id = "homeLikedCard";
      card.innerHTML =
        `<div class="q-art liked-art">${HEART_SVG}</div>` +
        `<span class="q-title">Liked Songs</span>` +
        `<button class="hover-play" title="Play Liked Songs">${PLAY_SVG}</button>`;
      card.addEventListener("click", () => openLikedSongsView());
      card.querySelector(".hover-play").addEventListener("click", (e) => {
        e.stopPropagation();
        const curLiked = getLikedTracks();
        if (curLiked.length) playTrack(curLiked[0].id, curLiked);
      });
      grid.appendChild(card);
    }
    for (const t of state.tracks.slice(0, maxTrackCards)) {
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
    const rawVal = $("searchInput").value;
    const q = rawVal.trim().toLowerCase();
    const clearBtn = $("searchClearBtn");
    if (clearBtn) clearBtn.classList.toggle("hidden", rawVal.length === 0);
    const results = !q
      ? state.tracks
      : state.tracks.filter(
          (t) =>
            t.title.toLowerCase().includes(q) ||
            t.artist.toLowerCase().includes(q) ||
            (t.album || "").toLowerCase().includes(q)
        );
    staggerThisRender = false;
    renderTable($("searchResults"), results);
    $("searchNone").classList.toggle("hidden", !(q && results.length === 0));
    updatePlayingHighlights();
  }

  $("searchInput").addEventListener("input", renderSearch);
  if ($("searchClearBtn")) {
    $("searchClearBtn").addEventListener("click", () => {
      $("searchInput").value = "";
      renderSearch();
      $("searchInput").focus();
    });
  }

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

  const coverColorCache = new Map();
  let accentToken = 0;

  function rgbToHsl(r, g, b) {
    r /= 255; g /= 255; b /= 255;
    const max = Math.max(r, g, b), min = Math.min(r, g, b);
    const l = (max + min) / 2;
    if (max === min) return [0, 0, l];
    const d = max - min;
    const s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
    let h = 0;
    if (max === r) h = ((g - b) / d + (g < b ? 6 : 0)) / 6;
    else if (max === g) h = ((b - r) / d + 2) / 6;
    else h = ((r - g) / d + 4) / 6;
    return [h * 360, s, l];
  }

  // Samples a 24x24 canvas to find the most vibrant dominant accent hue (e.g.
  // Yeezus's red tape over the white CD case) while handling monochrome covers cleanly.
  function extractCoverColor(dataUrl) {
    const key = dataUrl.length > 160
      ? `${dataUrl.length}:${dataUrl.slice(0, 64)}:${dataUrl.slice(-64)}`
      : dataUrl;
    if (coverColorCache.has(key)) return Promise.resolve(coverColorCache.get(key));
    return new Promise((resolve) => {
      const img = new Image();
      img.onload = () => {
        try {
          const S = 24;
          const canvas = document.createElement("canvas");
          canvas.width = S;
          canvas.height = S;
          const ctx = canvas.getContext("2d", { willReadFrequently: true });
          ctx.drawImage(img, 0, 0, S, S);
          const data = ctx.getImageData(0, 0, S, S).data;
          const buckets = Array.from({ length: 12 }, () => ({ w: 0, r: 0, g: 0, b: 0 }));
          let totalW = 0;
          for (let i = 0; i < data.length; i += 4) {
            if (data[i + 3] < 128) continue;
            const r = data[i], g = data[i + 1], b = data[i + 2];
            const [h, s, l] = rgbToHsl(r, g, b);
            if (s < 0.22 || l < 0.08 || l > 0.92) continue;
            const lumWeight = 0.35 + 0.65 * (1 - Math.abs(l - 0.5) * 2);
            const w = s * s * lumWeight;
            const bi = Math.floor(((h % 360) + 360) % 360 / 30) % 12;
            buckets[bi].w += w;
            buckets[bi].r += r * w;
            buckets[bi].g += g * w;
            buckets[bi].b += b * w;
            totalW += w;
          }
          let best = null;
          for (const bk of buckets) {
            if (bk.w > 0 && (!best || bk.w > best.w)) best = bk;
          }
          let result;
          if (best && totalW > 0.35) {
            const [h, s] = rgbToHsl(best.r / best.w, best.g / best.w, best.b / best.w);
            result = { h: Math.round(h), s: Math.max(0.42, Math.min(0.86, s)), mono: false };
          } else {
            result = { h: 220, s: 0.06, mono: true };
          }
          if (coverColorCache.size > 60) coverColorCache.clear();
          coverColorCache.set(key, result);
          resolve(result);
        } catch {
          resolve(null);
        }
      };
      img.onerror = () => resolve(null);
      img.src = dataUrl;
    });
  }

  function applyNowPlayingPalette(pal) {
    const root = document.documentElement;
    const sheet = $("npSheet");
    const bar = $("playerBar");
    if (!pal || pal.mono) {
      root.style.setProperty("--ambient-h", "215");
      root.style.setProperty("--ambient-h2", "250");
      if (sheet) {
        sheet.style.setProperty("--np-bg-top", "#2a2a2c");
        sheet.style.setProperty("--np-bg-mid", "#151517");
        sheet.style.setProperty("--np-bg-bot", "#0a0a0b");
        sheet.style.setProperty("--np-card", "#2b2b2e");
        sheet.style.setProperty("--np-aura", "rgba(255, 255, 255, 0.22)");
        sheet.style.setProperty("--np-bg-top-glass", "rgba(44, 46, 52, 0.86)");
        sheet.style.setProperty("--np-bg-mid-glass", "rgba(18, 20, 26, 0.90)");
        sheet.style.setProperty("--np-card-glass", "rgba(255, 255, 255, 0.13)");
      }
      if (bar) {
        bar.style.setProperty("--np-mini-bg", "#18181a");
        bar.style.setProperty("--np-mini-bg-glass", "rgba(24, 26, 32, 0.62)");
      }
      return;
    }
    const h = pal.h;
    const sTop = Math.round(Math.max(46, Math.min(82, pal.s * 96)));
    const sMid = Math.round(Math.max(36, Math.min(72, pal.s * 82)));
    const sBot = Math.round(Math.max(24, Math.min(54, pal.s * 62)));
    const sCard = Math.round(Math.max(42, Math.min(80, pal.s * 90)));

    root.style.setProperty("--ambient-h", String(h));
    root.style.setProperty("--ambient-h2", String((h + 48) % 360));
    if (sheet) {
      sheet.style.setProperty("--np-bg-top", `hsl(${h} ${sTop}% 30%)`);
      sheet.style.setProperty("--np-bg-mid", `hsl(${h} ${sMid}% 13%)`);
      sheet.style.setProperty("--np-bg-bot", `hsl(${h} ${sBot}% 6%)`);
      sheet.style.setProperty("--np-card", `hsl(${h} ${sCard}% 25%)`);
      sheet.style.setProperty("--np-aura", `hsla(${h}, ${Math.min(92, sTop + 12)}%, 52%, 0.48)`);
      sheet.style.setProperty("--np-bg-top-glass", `hsla(${h}, ${sTop}%, 28%, 0.86)`);
      sheet.style.setProperty("--np-bg-mid-glass", `hsla(${h}, ${sMid}%, 12%, 0.91)`);
      sheet.style.setProperty("--np-card-glass", `hsla(${h}, ${sCard}%, 26%, 0.68)`);
    }
    if (bar) {
      bar.style.setProperty("--np-mini-bg", `hsl(${h} ${sTop}% 22%)`);
      bar.style.setProperty("--np-mini-bg-glass", `hsla(${h}, ${sTop}%, 22%, 0.78)`);
    }
  }

  function updateAmbientTint(t) {
    const tok = ++accentToken;
    const root = document.documentElement;
    if (!t) {
      root.style.setProperty("--ambient-h", "145");
      root.style.setProperty("--ambient-h2", "215");
      applyNowPlayingPalette({ mono: true });
      return;
    }
    const fallbackH = hashHue((t.artist || "") + (t.title || ""));
    if (!t.cover) {
      applyNowPlayingPalette({ h: fallbackH, s: 0.72, mono: false });
      return;
    }
    extractCoverColor(t.cover).then((pal) => {
      if (tok !== accentToken) return;
      applyNowPlayingPalette(pal || { h: fallbackH, s: 0.65, mono: false });
    });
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

  let pendingSkipDir = null; // "next" | "prev" | null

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
    pendingSkipDir = "next";
    state.queuePos = pos;
    loadAndPlay();
  }

  function prev() {
    if (!state.queue.length) return;
    if (audio.currentTime > 3) {
      audio.currentTime = 0;
      return;
    }
    pendingSkipDir = "prev";
    state.queuePos =
      state.queuePos <= 0 ? state.queue.length - 1 : state.queuePos - 1;
    loadAndPlay();
  }

  function togglePlay() {
    if (!prefersReducedMotion()) {
      replay([$("sheetPlayBtn"), $("miniPlayBtn"), $("playBtn")], "pw-tap-pop");
    }
    if (!currentTrack()) {
      if (state.tracks.length) playTrack(state.tracks[0].id);
      return;
    }
    if (audio.paused) audio.play();
    else audio.pause();
  }

  const npSheet = $("npSheet");
  const sheetBottomCard = $("sheetBottomCard");
  const seekBar = $("seekBar");
  const sheetSeekBar = $("sheetSeekBar");
  const miniProgressFill = $("miniProgressFill");
  let seeking = false;

  // ---------- Live Synced Lyrics (LRCLIB + Offline Cache + Custom Editor) ----------

  const lyricsModal = $("lyricsModal");
  let activeLyrics = {
    trackId: null,
    synced: [],
    rawSynced: "",
    plain: "",
    source: "",
    loading: false,
    activeIdx: -1,
  };
  let lyricsReqToken = 0;
  let cardTab = "lyrics"; // "lyrics" | "queue"
  let userScrolledLyricsAt = 0;
  let editingLyricsTrackId = null;

  $("sheetLyricsList").addEventListener(
    "scroll",
    () => {
      if (sheetBottomCard && sheetBottomCard.classList.contains("expanded") && cardTab === "lyrics") {
        userScrolledLyricsAt = Date.now();
      }
    },
    { passive: true }
  );

  function hasAnyLyrics() {
    return activeLyrics.synced.length > 0 || Boolean(activeLyrics.plain && activeLyrics.plain.trim());
  }

  function updateCardPeekingTitle() {
    const titleEl = $("sheetCardTitle");
    if (!titleEl) return;
    if (sheetBottomCard && sheetBottomCard.classList.contains("expanded")) {
      titleEl.textContent = cardTab === "lyrics" ? "Lyrics" : "Up Next & Audio";
    } else {
      titleEl.textContent = hasAnyLyrics() || activeLyrics.loading ? "Lyrics" : "Up Next & Audio";
    }
  }

  function setBottomCardTab(tab) {
    cardTab = tab === "queue" ? "queue" : "lyrics";
    const isLyrics = cardTab === "lyrics";
    $("sheetTabLyrics").classList.toggle("active", isLyrics);
    $("sheetTabLyrics").setAttribute("aria-selected", isLyrics ? "true" : "false");
    $("sheetTabQueue").classList.toggle("active", !isLyrics);
    $("sheetTabQueue").setAttribute("aria-selected", !isLyrics ? "true" : "false");
    $("sheetLyricsPanel").classList.toggle("hidden", !isLyrics);
    $("sheetQueuePanel").classList.toggle("hidden", isLyrics);
    updateCardPeekingTitle();
    if (!isLyrics) {
      renderSheetQueue();
    } else {
      syncActiveLyricLine(audio.currentTime || 0, true);
    }
  }

  function setBottomCardExpanded(expanded) {
    if (!sheetBottomCard) return;
    const exp = Boolean(expanded);
    sheetBottomCard.classList.toggle("expanded", exp);
    updateCardPeekingTitle();
    if (exp) {
      if (cardTab === "queue") renderSheetQueue();
      else syncActiveLyricLine(audio.currentTime || 0, true);
    }
  }

  function openNowPlayingSheet() {
    if (!currentTrack()) return;
    setBottomCardExpanded(false);
    npSheet.style.transform = "";
    npSheet.style.opacity = "";
    npSheet.classList.toggle("is-paused", audio.paused);
    npSheet.classList.add("open");
    npSheet.setAttribute("aria-hidden", "false");
    renderSheetQueue();
    syncActiveLyricLine(audio.currentTime || 0, false);
    syncToastPosition();
  }

  function closeNowPlayingSheet() {
    setBottomCardExpanded(false);
    npSheet.classList.remove("open");
    npSheet.style.transform = "";
    npSheet.style.opacity = "";
    npSheet.setAttribute("aria-hidden", "true");
    syncToastPosition();
  }

  function seekToSeconds(sec) {
    if (!Number.isFinite(sec)) return;
    const dur = Number.isFinite(audio.duration) && audio.duration > 0
      ? audio.duration
      : (currentTrack() && currentTrack().duration) || 0;
    const target = dur > 0 ? Math.max(0, Math.min(dur, sec)) : Math.max(0, sec);
    try { audio.currentTime = target; } catch { /* ignore */ }
    if (dur > 0) {
      const pct = (target / dur) * 100;
      syncSeekUI(pct * 10, pct, target);
    } else {
      syncActiveLyricLine(target, true);
    }
    updateMediaSessionPosition();
    syncNativeMedia();
  }

  function renderLyricsView() {
    const list = $("sheetLyricsList");
    const status = $("sheetLyricsStatus");
    const badge = $("sheetLyricsSource");
    const preview = $("sheetLyricPreview");
    const previewText = $("sheetLyricPreviewText");

    list.innerHTML = "";
    activeLyrics.activeIdx = -1;

    if (activeLyrics.loading) {
      badge.textContent = "LRCLIB";
      status.textContent = "Searching synced lyrics…";
      status.classList.remove("hidden");
      preview.classList.add("hidden");
      updateCardPeekingTitle();
      return;
    }

    if (activeLyrics.synced.length > 0) {
      badge.textContent = activeLyrics.source === "custom" ? "Synced · Custom" : "Synced · LRCLIB";
      status.classList.add("hidden");
      activeLyrics.synced.forEach((line, idx) => {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "lyric-line";
        btn.dataset.lidx = String(idx);
        btn.textContent = line.text || "♪";
        btn.addEventListener("click", () => {
          userScrolledLyricsAt = 0;
          seekToSeconds(line.time);
        });
        list.appendChild(btn);
      });
      syncActiveLyricLine(audio.currentTime || 0, false);
      updateCardPeekingTitle();
      return;
    }

    if (activeLyrics.plain && activeLyrics.plain.trim()) {
      badge.textContent = activeLyrics.source === "custom" ? "Plain · Custom" : "Plain · LRCLIB";
      status.classList.add("hidden");
      preview.classList.add("hidden");
      for (const raw of activeLyrics.plain.split(/\r?\n/)) {
        const p = document.createElement("p");
        p.className = "lyric-line plain-line";
        p.textContent = raw.trim() || "\u00a0";
        list.appendChild(p);
      }
      updateCardPeekingTitle();
      return;
    }

    badge.textContent = "No lyrics";
    status.textContent =
      "No lyrics found for this song yet. Tap Edit lyrics to paste synced LRC or plain lyrics, or edit the song title/artist and Retry lookup.";
    status.classList.remove("hidden");
    preview.classList.add("hidden");
    previewText.textContent = "";
    updateCardPeekingTitle();
  }

  function syncActiveLyricLine(sec, forceScroll = false) {
    const lines = activeLyrics.synced;
    const preview = $("sheetLyricPreview");
    const previewText = $("sheetLyricPreviewText");
    if (!lines.length) {
      preview.classList.add("hidden");
      return;
    }

    const t = Number.isFinite(sec) ? sec + 0.15 : 0;
    let idx = -1;
    for (let i = 0; i < lines.length; i++) {
      if (lines[i].time <= t) idx = i;
      else break;
    }

    const displayIdx = idx >= 0 ? idx : 0;
    const displayLine = (lines[displayIdx] && lines[displayIdx].text) || "";
    if (displayLine) {
      previewText.textContent = displayLine;
      preview.classList.remove("hidden");
    } else {
      preview.classList.add("hidden");
    }

    if (idx === activeLyrics.activeIdx && !forceScroll) return;
    activeLyrics.activeIdx = idx;

    const list = $("sheetLyricsList");
    const nodes = list.querySelectorAll(".lyric-line");
    let activeEl = null;
    nodes.forEach((node, i) => {
      const isActive = i === idx;
      const isPast = idx >= 0 && i < idx;
      node.classList.toggle("active", isActive);
      node.classList.toggle("past", isPast);
      if (isActive) activeEl = node;
    });

    if (
      activeEl &&
      sheetBottomCard &&
      sheetBottomCard.classList.contains("expanded") &&
      cardTab === "lyrics" &&
      (forceScroll || Date.now() - userScrolledLyricsAt > 3000)
    ) {
      const top = activeEl.offsetTop - list.clientHeight * 0.36;
      list.scrollTo({
        top: Math.max(0, top),
        behavior: settings.reduceMotion ? "auto" : "smooth",
      });
    }
  }

  async function fetchLrclib(track) {
    const artist = LyricsDB.cleanArtistName(track.artist || "");
    const title = LyricsDB.cleanTrackTitle(track.title || "") || (track.title || "").trim();
    if (!title) return null;
    const rawAlbum = (track.album || "").trim();
    const album = rawAlbum && !GENERIC_ALBUMS.has(rawAlbum) ? rawAlbum : "";
    const dur = Number.isFinite(track.duration) && track.duration > 10 ? Math.round(track.duration) : 0;

    // 1. Exact LRCLIB lookup when artist is known.
    if (artist && artist.toLowerCase() !== "unknown artist") {
      const qs = new URLSearchParams({ artist_name: artist, track_name: title });
      if (album) qs.set("album_name", album);
      if (dur) qs.set("duration", String(dur));
      try {
        const raw = await fetchTextSmart(`https://lrclib.net/api/get?${qs.toString()}`);
        const d = JSON.parse(raw);
        if (d && (d.syncedLyrics || d.plainLyrics)) {
          return { synced: d.syncedLyrics || "", plain: d.plainLyrics || "", source: "lrclib" };
        }
      } catch {
        /* fall through to search */
      }
    }

    // 2. Search fallback with clean artist + title.
    const qStr = [artist && artist.toLowerCase() !== "unknown artist" ? artist : "", title]
      .filter(Boolean)
      .join(" ");
    try {
      const raw = await fetchTextSmart(`https://lrclib.net/api/search?q=${encodeURIComponent(qStr)}`);
      const arr = JSON.parse(raw);
      if (!Array.isArray(arr) || !arr.length) return null;
      const tNorm = title.toLowerCase();
      const aNorm = artist.toLowerCase();
      let best = null;
      let bestScore = -1e9;
      for (const item of arr) {
        if (!item || (!item.syncedLyrics && !item.plainLyrics)) continue;
        let sc = item.syncedLyrics ? 30 : 10;
        const itTitle = String(item.trackName || "").toLowerCase();
        const itArtist = String(item.artistName || "").toLowerCase();
        if (itTitle === tNorm) sc += 25;
        else if (itTitle.includes(tNorm) || tNorm.includes(itTitle)) sc += 12;
        if (aNorm && aNorm !== "unknown artist") {
          if (itArtist === aNorm) sc += 20;
          else if (itArtist.includes(aNorm) || aNorm.includes(itArtist)) sc += 10;
        }
        if (dur && Number.isFinite(item.duration)) {
          sc -= Math.min(20, Math.abs(item.duration - dur) * 0.5);
        }
        if (sc > bestScore) {
          bestScore = sc;
          best = item;
        }
      }
      if (best) {
        return { synced: best.syncedLyrics || "", plain: best.plainLyrics || "", source: "lrclib" };
      }
    } catch {
      /* offline or unavailable */
    }
    return null;
  }

  async function loadLyricsForTrack(track, { forceRefresh = false } = {}) {
    const tok = ++lyricsReqToken;
    if (!track) {
      activeLyrics = { trackId: null, synced: [], rawSynced: "", plain: "", source: "", loading: false, activeIdx: -1 };
      renderLyricsView();
      return;
    }

    activeLyrics = {
      trackId: track.id,
      synced: [],
      rawSynced: "",
      plain: "",
      source: "",
      loading: true,
      activeIdx: -1,
    };
    renderLyricsView();

    const trackKey = LyricsDB.makeTrackKey(track.id);
    const cacheKey = LyricsDB.makeCacheKey(track.artist, track.title);

    // 1. Always check user's custom offline lyrics first (unless explicitly retrying LRCLIB).
    if (!forceRefresh) {
      const custom = await LyricsDB.get(trackKey);
      if (tok !== lyricsReqToken) return;
      if (custom && (custom.synced || custom.plain)) {
        activeLyrics = {
          trackId: track.id,
          synced: LyricsDB.parseLrc(custom.synced),
          rawSynced: custom.synced || "",
          plain: custom.plain || "",
          source: "custom",
          loading: false,
          activeIdx: -1,
        };
        renderLyricsView();
        return;
      }

      // 2. Check cached LRCLIB lyrics offline.
      if (cacheKey) {
        const cached = await LyricsDB.get(cacheKey);
        if (tok !== lyricsReqToken) return;
        if (cached && (cached.synced || cached.plain)) {
          activeLyrics = {
            trackId: track.id,
            synced: LyricsDB.parseLrc(cached.synced),
            rawSynced: cached.synced || "",
            plain: cached.plain || "",
            source: cached.source || "lrclib",
            loading: false,
            activeIdx: -1,
          };
          renderLyricsView();
          return;
        }
      }
    }

    // 3. Query LRCLIB online & persist offline on success.
    const fetched = await fetchLrclib(track);
    if (tok !== lyricsReqToken) return;
    if (fetched && (fetched.synced || fetched.plain)) {
      if (cacheKey) {
        LyricsDB.put(cacheKey, fetched).catch(() => {});
      }
      activeLyrics = {
        trackId: track.id,
        synced: LyricsDB.parseLrc(fetched.synced),
        rawSynced: fetched.synced || "",
        plain: fetched.plain || "",
        source: fetched.source || "lrclib",
        loading: false,
        activeIdx: -1,
      };
      renderLyricsView();
      return;
    }

    activeLyrics = {
      trackId: track.id,
      synced: [],
      rawSynced: "",
      plain: "",
      source: "",
      loading: false,
      activeIdx: -1,
    };
    renderLyricsView();
  }

  async function openLyricsModal(trackId) {
    const t = byId(trackId) || currentTrack();
    if (!t) return;
    editingLyricsTrackId = t.id;
    $("lyricsModalSub").innerHTML =
      `Editing lyrics for <strong>${esc(t.title)}</strong> — paste synced LRC timestamps like <code>[00:12.50] Line</code> or plain text.`;

    let existingText = "";
    const custom = await LyricsDB.get(LyricsDB.makeTrackKey(t.id));
    if (custom && (custom.synced || custom.plain)) {
      existingText = custom.synced || custom.plain;
    } else if (activeLyrics.trackId === t.id && (activeLyrics.rawSynced || activeLyrics.plain)) {
      existingText = activeLyrics.rawSynced || activeLyrics.plain;
    } else {
      const ck = LyricsDB.makeCacheKey(t.artist, t.title);
      const cached = ck ? await LyricsDB.get(ck) : null;
      if (cached && (cached.synced || cached.plain)) existingText = cached.synced || cached.plain;
    }

    $("lyricsTextarea").value = existingText;
    lyricsModal.classList.remove("hidden");
    syncToastPosition();
    $("lyricsTextarea").focus();
  }

  function closeLyricsModal() {
    lyricsModal.classList.add("hidden");
    editingLyricsTrackId = null;
  }

  async function saveLyricsModal() {
    const t = byId(editingLyricsTrackId);
    if (!t) return;
    const raw = $("lyricsTextarea").value.trim();
    const trackKey = LyricsDB.makeTrackKey(t.id);
    try {
      if (!raw) {
        await LyricsDB.remove(trackKey);
        closeLyricsModal();
        if (currentTrack() && currentTrack().id === t.id) loadLyricsForTrack(t);
        toast("Cleared custom lyrics");
        return;
      }
      const isLrc = LyricsDB.hasLrcTimestamps(raw);
      await LyricsDB.put(trackKey, {
        synced: isLrc ? raw : "",
        plain: isLrc ? "" : raw,
        source: "custom",
      });
      closeLyricsModal();
      if (currentTrack() && currentTrack().id === t.id) {
        await loadLyricsForTrack(t);
      }
      toast(isLrc ? "Saved synced lyrics offline" : "Saved lyrics offline");
    } catch {
      toast("Couldn't save lyrics", true);
    }
  }

  $("lyricsSaveBtn").addEventListener("click", saveLyricsModal);
  $("lyricsCancelBtn").addEventListener("click", closeLyricsModal);
  $("lyricsClearBtn").addEventListener("click", async () => {
    const t = byId(editingLyricsTrackId);
    if (!t) return;
    try {
      await LyricsDB.remove(LyricsDB.makeTrackKey(t.id));
      $("lyricsTextarea").value = "";
      if (currentTrack() && currentTrack().id === t.id) loadLyricsForTrack(t);
      toast("Cleared custom lyrics");
    } catch {
      toast("Couldn't clear lyrics", true);
    }
  });
  lyricsModal.addEventListener("click", (e) => {
    if (e.target === lyricsModal) closeLyricsModal();
  });

  $("sheetRetryLyricsBtn").addEventListener("click", () => {
    const t = currentTrack();
    if (!t) return;
    toast("Refreshing lyrics from LRCLIB…");
    loadLyricsForTrack(t, { forceRefresh: true });
  });
  $("sheetEditLyricsBtn").addEventListener("click", () => {
    const t = currentTrack();
    if (t) openLyricsModal(t.id);
  });
  $("editLyricsShortcutBtn").addEventListener("click", () => {
    if (editingId) openLyricsModal(editingId);
  });

  function renderQualityUI(t) {
    const badge = $("sheetQualityBadge");
    const details = $("sheetQualityDetails");
    const miniQ = $("npMiniQuality");
    if (!t) {
      badge.classList.add("hidden");
      if (miniQ) {
        miniQ.textContent = "";
        miniQ.classList.add("hidden");
      }
      details.innerHTML = "";
      return;
    }
    const q = getAudioQuality(t);
    if (!q) {
      badge.classList.add("hidden");
      if (miniQ) {
        miniQ.textContent = "";
        miniQ.classList.add("hidden");
      }
      details.innerHTML = "";
      return;
    }
    $("sheetQualityText").textContent = q.shortBadge;
    badge.classList.toggle("lossless", q.lossless);
    badge.classList.toggle("hq", q.tier === "High Quality");
    badge.classList.remove("hidden");
    if (miniQ) {
      miniQ.textContent = q.shortBadge;
      miniQ.classList.remove("hidden");
    }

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

  function renderSheetQueue() {
    const list = $("sheetQueueList");
    if (!list) return;
    const upcoming = [];
    if (state.queue.length > 1 && state.queuePos >= 0) {
      for (let i = state.queuePos + 1; i < state.queue.length && upcoming.length < 18; i++) {
        const track = byId(state.queue[i]);
        if (track) upcoming.push({ track, qIndex: i });
      }
      if (state.repeat === "all") {
        for (let i = 0; i < state.queuePos && upcoming.length < 18; i++) {
          const track = byId(state.queue[i]);
          if (track) upcoming.push({ track, qIndex: i });
        }
      }
    }
    if (!upcoming.length) {
      list.innerHTML = `<p class="np-queue-empty">End of queue — add more songs or enable repeat.</p>`;
      return;
    }
    list.innerHTML = upcoming
      .map(
        ({ track, qIndex }) => `
        <button class="np-queue-row" type="button" data-qidx="${qIndex}">
          <div class="np-queue-art" style="${coverStyle(track)}">${coverInner(track)}</div>
          <div class="np-queue-meta">
            <span class="np-queue-title">${esc(track.title)}</span>
            <span class="np-queue-artist">${esc(track.artist)}</span>
          </div>
        </button>`
      )
      .join("");
    list.querySelectorAll(".np-queue-row").forEach((btn) => {
      btn.addEventListener("click", () => {
        const idx = Number(btn.dataset.qidx);
        if (Number.isInteger(idx) && idx >= 0 && idx < state.queue.length) {
          state.queuePos = idx;
          loadAndPlay();
          renderSheetQueue();
        }
      });
    });
  }

  function openBottomCardOnTab(tab) {
    setBottomCardTab(tab);
    setBottomCardExpanded(true);
  }

  function toggleBottomCard() {
    const willExpand = !sheetBottomCard.classList.contains("expanded");
    if (willExpand) {
      setBottomCardTab(hasAnyLyrics() || activeLyrics.loading ? "lyrics" : "queue");
    }
    setBottomCardExpanded(willExpand);
  }

  $("sheetTabLyrics").addEventListener("click", () => setBottomCardTab("lyrics"));
  $("sheetTabQueue").addEventListener("click", () => setBottomCardTab("queue"));
  $("sheetLyricPreview").addEventListener("click", () => openBottomCardOnTab("lyrics"));
  $("sheetQualityBadge").addEventListener("click", () => openBottomCardOnTab("queue"));
  $("sheetQueueBtn").addEventListener("click", () => openBottomCardOnTab("queue"));
  $("sheetCardHead").addEventListener("click", toggleBottomCard);
  $("sheetCardExpandBtn").addEventListener("click", (e) => {
    e.stopPropagation();
    toggleBottomCard();
  });
  $("miniDeviceBtn").addEventListener("click", (e) => {
    e.stopPropagation();
    if (!currentTrack()) return;
    openNowPlayingSheet();
    openBottomCardOnTab("queue");
  });

  function updateNowPlaying() {
    const t = currentTrack();
    const art = $("npArt");
    const sheetArt = $("sheetArt");
    const editable = isEditable(t);

    $("npEditBtn").classList.toggle("hidden", !editable);
    $("sheetEditBtn").classList.toggle("is-dim", !editable);
    $("sheetEditBtn2").classList.toggle("hidden", !editable);

    if (!t) {
      $("npTitle").textContent = "Not playing";
      $("npArtist").textContent = "Pick a song to get started";
      $("sheetTitle").textContent = "Not playing";
      $("sheetArtist").textContent = "Pick a song to get started";
      $("sheetKicker").textContent = "Playing from Library";
      $("sheetSource").textContent = "Your Library";
      art.classList.add("idle");
      art.dataset.trackId = "";
      applyCoverEl(art, null);
      applyCoverEl(sheetArt, null);
      $("likeBtn").classList.remove("liked");
      $("sheetLikeBtn").classList.remove("liked");
      document.body.classList.remove("is-playing");
      npSheet.classList.add("is-paused");
      miniProgressFill.style.transform = "scaleX(0)";
      renderQualityUI(null);
      renderSheetQueue();
      loadLyricsForTrack(null);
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
    const rawAlbum = (t.album || "").trim();
    const hasRealAlbum = rawAlbum && !GENERIC_ALBUMS.has(rawAlbum);
    $("sheetKicker").textContent = hasRealAlbum ? "Playing from Album" : "Playing from Library";
    $("sheetSource").textContent =
      rawAlbum || { cloud: "Music Server", demo: "Playwave Demo", saved: "Saved from YouTube" }[t.source] || "Local files";
    art.classList.remove("idle");
    applyCoverEl(art, t);
    applyCoverEl(sheetArt, t);
    updateAmbientTint(t);
    renderQualityUI(t);
    renderSheetQueue();
    const liked = state.likes.has(t.id);
    $("likeBtn").classList.toggle("liked", liked);
    $("sheetLikeBtn").classList.toggle("liked", liked);
    document.body.classList.toggle("is-playing", !audio.paused);
    npSheet.classList.toggle("is-paused", audio.paused);
    if (changed) {
      const skipCls =
        pendingSkipDir === "next"
          ? "pw-skip-next"
          : pendingSkipDir === "prev"
            ? "pw-skip-prev"
            : "pw-swap";
      pendingSkipDir = null;
      if (!prefersReducedMotion()) {
        const sheetMeta = document.querySelector(".np-sheet-meta");
        for (const el of [sheetArt, sheetMeta]) {
          if (el) el.classList.remove("pw-swap", "pw-skip-next", "pw-skip-prev");
        }
        replay([art, document.querySelector(".np-meta")], "pw-swap");
        replay([sheetArt, sheetMeta], skipCls);
      }
      loadLyricsForTrack(t);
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
      renderSheetQueue();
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
    renderSheetQueue();
  }

  function findLikeDestination() {
    const sheetOpen = npSheet && npSheet.classList.contains("open");
    if (!sheetOpen && !$("view-home").classList.contains("hidden")) {
      const homeCard = $("homeLikedCard");
      if (homeCard) {
        const r = homeCard.getBoundingClientRect();
        if (r.width > 0 && r.height > 0) return { el: homeCard, rect: r };
      }
    }
    const mobileLib = document.querySelector('.mobile-tab[data-view="library"]');
    if (mobileLib) {
      const r = mobileLib.getBoundingClientRect();
      if (r.width > 0 && r.height > 0) return { el: mobileLib, rect: r };
    }
    const desktopLib = document.querySelector(".library-head .lib-title");
    if (desktopLib) {
      const r = desktopLib.getBoundingClientRect();
      if (r.width > 0 && r.height > 0) return { el: desktopLib, rect: r };
    }
    return null;
  }

  function animateLikeToLibrary(track, sourceEl) {
    if (prefersReducedMotion()) return;
    const origin =
      sourceEl && sourceEl.getBoundingClientRect && sourceEl.getBoundingClientRect().width > 0
        ? sourceEl
        : npSheet.classList.contains("open")
          ? $("sheetLikeBtn")
          : $("likeBtn");
    const dest = findLikeDestination();
    if (!origin || !dest) return;

    const sr = origin.getBoundingClientRect();
    const tr = dest.rect;
    const sx = sr.left + sr.width * 0.5;
    const sy = sr.top + sr.height * 0.5;
    const ex = tr.left + tr.width * 0.5;
    const ey = tr.top + tr.height * 0.5;
    // Control point lifts upward in a graceful Spotify-like parabolic arc.
    const cx = (sx + ex) * 0.5 + (ex >= sx ? 26 : -26);
    const cy = Math.min(sy, ey) - Math.max(54, Math.min(130, Math.abs(ey - sy) * 0.32 + 44));

    const orb = document.createElement("div");
    orb.className = "like-fly-orb";
    orb.setAttribute("aria-hidden", "true");
    orb.innerHTML =
      `<div class="like-fly-orb-inner" style="${coverStyle(track)}">${coverInner(track)}</div>` +
      `<span class="like-fly-orb-badge">${CHECK_SVG}</span>`;
    document.body.appendChild(orb);

    const STEPS = 18;
    const frames = [];
    for (let i = 0; i <= STEPS; i++) {
      const u = i / STEPS;
      const inv = 1 - u;
      const x = inv * inv * sx + 2 * inv * u * cx + u * u * ex;
      const y = inv * inv * sy + 2 * inv * u * cy + u * u * ey;
      const sc = u < 0.25
        ? 0.72 + (u / 0.25) * 0.36
        : 1.08 - ((u - 0.25) / 0.75) * 0.66;
      const rot = (u - 0.3) * 14;
      const op = u > 0.82 ? Math.max(0, 1 - (u - 0.82) / 0.18) : 1;
      frames.push({
        transform: `translate3d(${x.toFixed(1)}px, ${y.toFixed(1)}px, 0) scale(${sc.toFixed(3)}) rotate(${rot.toFixed(1)}deg)`,
        opacity: op,
      });
    }

    const pulseDest = () => {
      if (orb.parentNode) orb.remove();
      if (dest.el) {
        replay([dest.el], "lib-receive-pulse");
        setTimeout(() => dest.el && dest.el.classList.remove("lib-receive-pulse"), 560);
      }
    };

    if (typeof orb.animate === "function") {
      const anim = orb.animate(frames, {
        duration: 560,
        easing: "cubic-bezier(0.22, 0.86, 0.32, 1)",
        fill: "forwards",
      });
      anim.onfinish = pulseDest;
      anim.oncancel = () => orb.remove();
    } else {
      pulseDest();
    }
  }

  function toggleLike(sourceEl = null) {
    const t = currentTrack();
    if (!t) return;
    if (state.likes.has(t.id)) state.likes.delete(t.id);
    else state.likes.add(t.id);
    localStorage.setItem(LIKES_KEY, JSON.stringify([...state.likes]));
    const liked = state.likes.has(t.id);
    const likeBtns = [$("likeBtn"), $("sheetLikeBtn")];
    for (const b of likeBtns) {
      b.classList.toggle("liked", liked);
      b.classList.remove("burst", "pop", "unlike");
    }

    // Re-render without re-staggering existing grids/rows so the UI never flickers.
    staggerThisRender = false;
    renderQuickGrid();
    renderLibrary();
    syncNativeMedia();

    if (liked) {
      if (!prefersReducedMotion()) {
        replay(likeBtns, "burst");
        animateLikeToLibrary(t, sourceEl);
      }
      toast("Added to Liked Songs", {
        actionLabel: "View",
        onAction: () => {
          closeNowPlayingSheet();
          openLikedSongsView();
        },
      });
    } else {
      if (!prefersReducedMotion()) replay(likeBtns, "unlike");
      toast("Removed from Liked Songs");
    }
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
    toggleLike(e.currentTarget);
  });
  $("sheetLikeBtn").addEventListener("click", (e) => toggleLike(e.currentTarget));

  $("npEditBtn").addEventListener("click", (e) => {
    e.stopPropagation();
    const t = currentTrack();
    if (t) openEditModal(t.id);
  });
  $("sheetEditBtn").addEventListener("click", () => {
    const t = currentTrack();
    if (!t) return;
    if (isEditable(t)) openEditModal(t.id);
    else toggleBottomCard();
  });
  $("sheetEditBtn2").addEventListener("click", () => {
    const t = currentTrack();
    if (t && isEditable(t)) openEditModal(t.id);
  });

  $("nowPlayingTap").addEventListener("click", () => {
    if (window.innerWidth <= 760) openNowPlayingSheet();
  });
  $("sheetCloseBtn").addEventListener("click", closeNowPlayingSheet);

  // Swipe down anywhere outside controls / expanded card to dismiss the Now Playing sheet.
  let sheetTouchY = null;
  let sheetDeltaY = 0;
  npSheet.addEventListener(
    "touchstart",
    (e) => {
      if (e.target.closest("input, button, .np-bottom-card.expanded")) return;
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
        npSheet.style.opacity = String(Math.max(0.68, 1 - dy / 720));
      }
    },
    { passive: true }
  );
  npSheet.addEventListener("touchend", () => {
    if (sheetTouchY === null) return;
    npSheet.classList.remove("dragging");
    if (sheetDeltaY > 80) {
      closeNowPlayingSheet();
    } else {
      npSheet.style.transform = "";
      npSheet.style.opacity = "";
    }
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
      syncActiveLyricLine(curSec);
    }
  }

  audio.addEventListener("timeupdate", () => {
    if (seeking) return;
    if (audio.duration) {
      const pct = (audio.currentTime / audio.duration) * 100;
      syncSeekUI(pct * 10, pct, audio.currentTime);
    } else {
      syncActiveLyricLine(audio.currentTime || 0);
    }
  });

  audio.addEventListener("seeked", () => {
    syncActiveLyricLine(audio.currentTime || 0, true);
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
    const playing = Boolean(currentTrack() && !audio.paused);
    document.body.classList.toggle("is-playing", playing);
    npSheet.classList.toggle("is-paused", !playing);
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

  // ---------- Library view buttons & filter pills ----------

  document.querySelectorAll("#libFilterBar .lib-chip").forEach((chip) => {
    chip.addEventListener("click", () => {
      staggerThisRender = false;
      state.libTab = chip.dataset.libTab || "all";
      state.libDetail = null;
      renderLibrary();
      $("content").scrollTop = 0;
    });
  });

  $("libDetailBack").addEventListener("click", closeLibDetail);

  function playSubset(list, shuffleMode) {
    if (!list || !list.length) return;
    if (shuffleMode) {
      state.shuffle = true;
      $("shuffleBtn").classList.add("active");
      $("sheetShuffleBtn").classList.add("active");
      const pick = list[Math.floor(Math.random() * list.length)];
      playTrack(pick.id, list);
    } else {
      playTrack(list[0].id, list);
    }
  }

  $("libPlayAll").addEventListener("click", () => {
    const list = state.libTab === "liked" ? getLikedTracks() : state.tracks;
    playSubset(list, false);
  });
  $("libShuffle").addEventListener("click", () => {
    const list = state.libTab === "liked" ? getLikedTracks() : state.tracks;
    playSubset(list, true);
  });
  $("libDetailPlayAll").addEventListener("click", () => playSubset(activeDetailTracks, false));
  $("libDetailShuffle").addEventListener("click", () => playSubset(activeDetailTracks, true));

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
    if (song.fingerprint && state.tracks.some((x) => x.fingerprint === song.fingerprint)) return false;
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
      fingerprint: song.fingerprint || null,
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

  // ---------- Save from YouTube & Seal integration ----------

  const ytModal = $("ytModal");
  const ytJobs = new Map(); // id -> {title, status, progress, error}

  function hasSealBridge() {
    return Boolean(window.PlaywaveNative && typeof window.PlaywaveNative.openInSeal === "function");
  }

  function isSealInstalled() {
    if (!hasSealBridge() || typeof window.PlaywaveNative.isSealInstalled !== "function") return false;
    try { return Boolean(window.PlaywaveNative.isSealInstalled()); } catch { return false; }
  }

  function getSealFolderName() {
    if (!hasSealBridge() || typeof window.PlaywaveNative.getSealFolderName !== "function") return "";
    try { return String(window.PlaywaveNative.getSealFolderName() || ""); } catch { return ""; }
  }

  function refreshSealUI() {
    const bridge = hasSealBridge();
    const useSeal = bridge && !state.connected;
    const installed = bridge ? isSealInstalled() : false;
    const folder = bridge ? getSealFolderName() : "";

    const panel = $("sealPanel");
    if (panel) panel.classList.toggle("hidden", !useSeal);

    if (useSeal) {
      $("ytModalTitle").textContent = "Download with Seal";
      $("ytModalSub").textContent = installed
        ? "Paste any YouTube link to open it straight in Seal. Link your Download/Seal folder once so finished songs appear here automatically."
        : "Playwave uses the open-source Seal app (yt-dlp) to save songs reliably on your phone. Install Seal from GitHub, then link your Download/Seal folder.";
      $("sealDot").classList.toggle("ok", installed);
      $("sealDot").classList.toggle("warn", !installed);
      $("sealStatusText").textContent = installed ? "Seal app installed" : "Seal app not detected";
      $("sealInstallBtn").classList.toggle("hidden", installed);
      $("sealFolderStatus").textContent = folder
        ? `Synced: ${folder} (auto-imports on return)`
        : "Not linked — tap Pick folder and select Download/Seal";
      $("sealPickFolderBtn").textContent = folder ? "Change folder" : "Pick folder";
      $("sealSyncNowBtn").classList.toggle("hidden", !folder);
      $("ytDownloadBtn").textContent = installed ? "Download with Seal" : "Install Seal";
    } else {
      $("ytModalTitle").textContent = "Save a song from YouTube";
      $("ytModalSub").textContent = state.connected
        ? "The computer running your Playwave server downloads the audio with yt-dlp " +
          "and drops it into your music folder. Only save music you have the rights to " +
          "(your own uploads, Creative Commons, and so on)."
        : "No server connected, so the audio is downloaded on this device and kept in " +
          "the app's own storage. Only save music you have the rights to (your own " +
          "uploads, Creative Commons, and so on).";
      $("ytDownloadBtn").textContent = "Save to library";
    }

    // Mirror Seal sync folder controls in Settings -> Library & Server.
    const settingsRow = $("settingsSealRow");
    if (settingsRow) {
      settingsRow.classList.toggle("hidden", !bridge);
      if (bridge) {
        $("settingsSealFolderMeta").textContent = folder
          ? `${folder} · auto-syncs on resume`
          : "Not linked — pick Download/Seal";
        $("settingsSealPickBtn").textContent = folder ? "Change" : "Pick";
        $("settingsSealSyncBtn").classList.toggle("hidden", !folder);
        $("settingsSealClearBtn").classList.toggle("hidden", !folder);
      }
    }
  }

  function decodeBase64ToBytes(b64) {
    const bin = atob(b64);
    const bytes = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
    return bytes;
  }

  // Receives audio imported either from Seal folder sync or Android Share / Open-with intents.
  window.PlaywaveNativeAudioImport = async (importId, meta, autoPlay) => {
    try {
      if (!window.PlaywaveNative || typeof window.PlaywaveNative.takeImportedAudio !== "function") return;
      const b64 = window.PlaywaveNative.takeImportedAudio(importId);
      if (!b64) return;
      const m = typeof meta === "string" ? JSON.parse(meta) : (meta || {});
      const bytes = decodeBase64ToBytes(b64);
      const mime = m.mime || "audio/mpeg";
      const fileName = m.name || `Song-${Date.now()}.m4a`;
      const size = m.size || bytes.byteLength;
      const id = `local:${fileName}:${size}`;

      // If already imported, optionally jump to playback when opened directly via Share/View.
      const existing = byId(id) || (m.fingerprint && state.tracks.find((x) => x.fingerprint === m.fingerprint));
      if (existing) {
        if (autoPlay) {
          playTrack(existing.id);
          toast(`Playing "${existing.title}"`);
        }
        return;
      }

      const base = fileName.replace(/\.[^.]+$/, "");
      const dash = base.split(" - ");
      const fallbackTitle = dash.length > 1 ? dash.slice(1).join(" - ").trim() : base;
      const fallbackArtist = dash.length > 1 ? dash[0].trim() : "Unknown artist";

      const title = (m.title && String(m.title).trim()) || fallbackTitle || "Untitled";
      const artist = (m.artist && String(m.artist).trim()) || fallbackArtist || "Unknown artist";
      const album = (m.album && String(m.album).trim()) || "Local files";
      const duration = Number.isFinite(Number(m.duration)) && Number(m.duration) > 0 ? Number(m.duration) : null;
      const cover = m.cover || null;
      const fingerprint = m.fingerprint || null;
      const blob = new Blob([bytes], { type: mime });

      let stored;
      try {
        stored = await LibraryDB.addSong({
          id, title, artist, album, duration, cover, fingerprint,
          blob, name: fileName, type: mime, size,
        });
      } catch (err) {
        console.warn("Couldn't persist imported song", err);
        stored = { id, title, artist, album, duration, cover, fingerprint, blob, name: fileName, type: mime, size };
      }

      addLocalTrack(stored);
      render();
      refreshSettingsMeta();

      if (autoPlay) {
        playTrack(stored.id);
        toast(`Imported & playing "${stored.title}"`);
      }
    } catch (err) {
      console.warn("Native audio import failed", err);
      if (autoPlay) toast("Couldn't import that audio file", true);
    }
  };

  window.PlaywaveSealRefresh = () => {
    refreshSealUI();
  };

  window.PlaywaveSealFolderChanged = (folderName) => {
    refreshSealUI();
    if (folderName) toast(`Linked "${folderName}" — syncing…`);
    else toast("Disconnected Seal folder");
  };

  window.PlaywaveSealSyncDone = (count, silent, errMsg) => {
    const btn = $("sealSyncNowBtn");
    const sBtn = $("settingsSealSyncBtn");
    if (btn) btn.disabled = false;
    if (sBtn) sBtn.disabled = false;
    if (errMsg) {
      if (!silent) toast(errMsg, true);
      return;
    }
    if (count > 0) {
      toast(`Imported ${count} new song${count === 1 ? "" : "s"} from Seal`);
    } else if (!silent) {
      toast("Seal folder is up to date");
    }
  };

  function triggerSealSync() {
    if (!hasSealBridge() || typeof window.PlaywaveNative.scanSealFolder !== "function") return;
    if (!getSealFolderName()) {
      window.PlaywaveNative.pickSealFolder();
      return;
    }
    const btn = $("sealSyncNowBtn");
    const sBtn = $("settingsSealSyncBtn");
    if (btn) btn.disabled = true;
    if (sBtn) sBtn.disabled = true;
    toast("Scanning Seal folder…");
    window.PlaywaveNative.scanSealFolder();
  }

  $("sealInstallBtn").addEventListener("click", () => {
    if (window.PlaywaveNative && typeof window.PlaywaveNative.openSealReleases === "function") {
      window.PlaywaveNative.openSealReleases();
    } else {
      window.open("https://github.com/JunkFood02/Seal/releases/latest", "_blank", "noopener");
    }
  });
  $("sealPickFolderBtn").addEventListener("click", () => {
    if (window.PlaywaveNative && typeof window.PlaywaveNative.pickSealFolder === "function") {
      window.PlaywaveNative.pickSealFolder();
    }
  });
  $("sealSyncNowBtn").addEventListener("click", triggerSealSync);

  function openYtModal() {
    // Drop finished/failed jobs from earlier attempts so the list stays clean.
    for (const [key, job] of ytJobs) {
      if (job.status !== "downloading") ytJobs.delete(key);
    }
    renderYtJobs();
    refreshSealUI();
    $("ytError").classList.add("hidden");
    ytModal.classList.remove("hidden");
    syncToastPosition();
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

  // No server connected (browser fallback): download via PhoneYT.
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
    const errEl = $("ytError");
    errEl.classList.add("hidden");

    // Inside the Android APK with no music server connected: hand off directly to Seal.
    if (!state.connected && hasSealBridge()) {
      if (!isSealInstalled()) {
        window.PlaywaveNative.openInSeal(raw);
        toast("Opening Seal on GitHub Releases…");
        return;
      }
      if (!raw) {
        errEl.textContent = "Paste a YouTube link first.";
        errEl.classList.remove("hidden");
        return;
      }
      const opened = window.PlaywaveNative.openInSeal(raw);
      if (opened) {
        $("ytUrlInput").value = "";
        closeYtModal();
        const folder = getSealFolderName();
        toast(
          folder
            ? `Sent to Seal — returns auto-sync "${folder}"`
            : "Sent to Seal — link Download/Seal or share the audio back"
        );
      } else {
        toast("Seal not installed — opening GitHub Releases");
      }
      return;
    }

    if (!raw) return;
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
  let kanyeCatalogCache = null;

  const COVER_SPAM_RE = /\b(karaoke|tribute|lullaby|ringtone|in the style of|made famous by|8-bit|8 bit|piano covers?|instrumental cover|backing track|soundalike|originally performed by|kids bop|kidz bop)\b/i;

  function normCoverText(s) {
    return String(s || "")
      .toLowerCase()
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .replace(/[^a-z0-9¥$]+/g, " ")
      .trim();
  }

  function stripEditionSuffix(title) {
    return String(title || "")
      .replace(/\s*[\(\[]\s*(deluxe|explicit|clean|exclusive|expanded|bonus|remaster|anniversary|special|standard|collector)[^\)\]]*[\)\]]/gi, "")
      .replace(/\s*[-–—]\s*(deluxe|explicit|clean|exclusive|single|ep)\s*$/i, "")
      .trim();
  }

  function toCoverItem(r) {
    return {
      thumb: r.artworkUrl100.replace(/100x100bb/g, "300x300bb"),
      hiRes: r.artworkUrl100.replace(/100x100bb/g, "600x600bb"),
      album: r.collectionName || "",
      artist: r.artistName || "",
      trackCount: Number(r.trackCount) || 0,
      explicit: r.collectionExplicitness === "explicit",
      releaseDate: r.releaseDate || "",
      artistId: r.artistId || 0,
    };
  }

  // Canonical Kanye West discography order (most iconic / studio releases first).
  const KANYE_ORDER = [
    "the college dropout",
    "late registration",
    "graduation",
    "808s heartbreak",
    "my beautiful dark twisted fantasy",
    "watch the throne",
    "yeezus",
    "the life of pablo",
    "ye",
    "kids see ghosts",
    "jesus is king",
    "donda",
    "donda 2",
    "vultures 1",
    "vultures 2",
    "bully",
    "jesus is born",
  ];

  async function loadKanyeCatalog() {
    if (kanyeCatalogCache) return kanyeCatalogCache;
    const urls = [
      "https://itunes.apple.com/lookup?id=2715720&entity=album&limit=50",
      "https://itunes.apple.com/lookup?id=1718573158&entity=album&limit=15",
    ];
    const settled = await Promise.allSettled(urls.map((u) => fetchTextSmart(u)));
    const allowedArtistIds = new Set([2715720, 1718573158, 1396520066, 1352449404, 1714710847, 1484936942]);
    const byBase = new Map();

    for (const res of settled) {
      if (res.status !== "fulfilled") continue;
      let parsed;
      try { parsed = JSON.parse(res.value); } catch { continue; }
      for (const r of parsed.results || []) {
        if (r.wrapperType !== "collection" || !r.artworkUrl100) continue;
        if ((Number(r.trackCount) || 0) < 6) continue;
        const name = r.collectionName || "";
        if (/\s*-\s*(single|ep)\s*$/i.test(name)) continue;
        if (!allowedArtistIds.has(r.artistId)) continue;
        if (COVER_SPAM_RE.test(name) || COVER_SPAM_RE.test(r.artistName || "")) continue;

        const baseKey = normCoverText(stripEditionSuffix(name));
        if (!baseKey) continue;
        const item = toCoverItem(r);
        const existing = byBase.get(baseKey);
        // Prefer standard explicit studio edition over clean/deluxe duplicates.
        const isStandard = normCoverText(name) === baseKey;
        const rank = (item.explicit ? 4 : 0) + (isStandard ? 2 : 0);
        if (!existing || rank > existing._rank) {
          item._rank = rank;
          item._baseKey = baseKey;
          byBase.set(baseKey, item);
        }
      }
    }

    const list = [...byBase.values()].sort((a, b) => {
      const ia = KANYE_ORDER.indexOf(a._baseKey);
      const ib = KANYE_ORDER.indexOf(b._baseKey);
      if (ia !== -1 && ib !== -1) return ia - ib;
      if (ia !== -1) return -1;
      if (ib !== -1) return 1;
      return (b.releaseDate || "").localeCompare(a.releaseDate || "");
    });

    if (list.length) kanyeCatalogCache = list;
    return list;
  }

  function scoreCoverResult(r, queryTokens, targetArtist, targetAlbum) {
    const albumNorm = normCoverText(r.collectionName);
    const artistNorm = normCoverText(r.artistName);
    const combined = `${artistNorm} ${albumNorm}`;
    if (COVER_SPAM_RE.test(r.collectionName || "") || COVER_SPAM_RE.test(r.artistName || "")) {
      return -100;
    }

    let score = 0;
    let matchedTokens = 0;
    for (const tk of queryTokens) {
      if (albumNorm.includes(tk)) { score += 5; matchedTokens++; }
      else if (artistNorm.includes(tk)) { score += 4; matchedTokens++; }
    }
    if (queryTokens.length && matchedTokens === 0) return -10;
    if (queryTokens.length > 1 && matchedTokens === queryTokens.length) score += 10;

    if (targetAlbum) {
      const ta = normCoverText(targetAlbum);
      if (albumNorm === ta || normCoverText(stripEditionSuffix(r.collectionName)) === ta) score += 28;
      else if (albumNorm.includes(ta)) score += 16;
      else score -= 12;
    }
    if (targetArtist) {
      const tar = normCoverText(targetArtist);
      if (artistNorm.includes(tar)) score += 18;
      else if (combined.includes(tar)) score += 6;
      else score -= 16;
    }

    const tracks = Number(r.trackCount) || 0;
    const isSingle = /\s*-\s*single\s*$/i.test(r.collectionName || "");
    if (!isSingle && tracks >= 6) score += 8;
    else if (!isSingle && tracks >= 4) score += 4;
    else if (isSingle || tracks <= 2) score -= 6;
    if (r.collectionExplicitness === "explicit") score += 2;
    return score;
  }

  function renderCoverGrid(items) {
    coverSearchStatus.classList.add("hidden");
    coverGrid.innerHTML = "";
    for (const item of items) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "cover-pick-tile";
      btn.title = `${item.album} — ${item.artist}`;
      btn.innerHTML =
        `<img src="${esc(item.thumb)}" alt="${esc(item.album)}" loading="lazy" referrerpolicy="no-referrer">` +
        `<span class="cover-pick-cap">` +
        `<span class="cover-pick-title">${esc(item.album)}</span>` +
        `<span class="cover-pick-artist">${esc(item.artist)}</span>` +
        `</span>`;
      btn.addEventListener("click", async () => {
        btn.classList.add("loading");
        try {
          const blob = await fetchImageBlobSmart(item.hiRes);
          editDraftCover = await compressCoverImage(blob, 512);
          renderEditCoverPreview();
          const curAlb = $("editAlbumInput").value.trim();
          if ((!curAlb || curAlb === "Local files" || curAlb === "Saved from YouTube") && item.album) {
            $("editAlbumInput").value = stripEditionSuffix(item.album) || item.album;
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
  }

  async function searchOnlineCovers(query, opts = {}) {
    const q = (query || "").trim();
    if (!q && !opts.kanyeAll) return;
    const tok = ++coverSearchToken;
    const displayQ = q || "Kanye West";
    coverSearchInput.value = displayQ;
    coverBrowser.classList.remove("hidden");
    coverSearchStatus.textContent = `Searching covers for "${displayQ}"…`;
    coverSearchStatus.classList.remove("hidden");
    coverGrid.innerHTML = "";

    document.querySelectorAll("#coverChips .chip-btn").forEach((c) => {
      const match = opts.kanyeAll
        ? c.dataset.kanyeAll === "true"
        : opts.album
          ? (c.dataset.coverAlbum || "").toLowerCase() === opts.album.toLowerCase()
          : c.dataset.coverQ.toLowerCase() === displayQ.toLowerCase();
      c.classList.toggle("active", match);
    });

    const normQ = normCoverText(displayQ);
    const isKanyeAll = Boolean(opts.kanyeAll) || normQ === "kanye west" || normQ === "kanye";

    try {
      let items = [];

      if (isKanyeAll) {
        items = await loadKanyeCatalog();
        if (tok !== coverSearchToken) return;
      } else if (opts.album && opts.artist && /kanye|¥\$|kids see ghosts/i.test(opts.artist)) {
        // Filter directly from the verified official Kanye studio catalog first!
        const catalog = await loadKanyeCatalog();
        if (tok !== coverSearchToken) return;
        const target = normCoverText(opts.album);
        const exact = catalog.filter((x) => (x._baseKey || normCoverText(stripEditionSuffix(x.album))) === target);
        items = exact.length
          ? exact
          : catalog.filter((x) => (x._baseKey || normCoverText(stripEditionSuffix(x.album))).includes(target));
      }

      if (!items.length) {
        const apiUrl = `https://itunes.apple.com/search?term=${encodeURIComponent(displayQ)}&entity=album&limit=35`;
        const raw = await fetchTextSmart(apiUrl);
        if (tok !== coverSearchToken) return;
        const data = JSON.parse(raw);
        const tokens = normQ.split(/\s+/).filter((w) => w.length >= 2 || w === "ye");
        const scored = [];
        for (const r of data.results || []) {
          if (!r.artworkUrl100) continue;
          const sc = scoreCoverResult(r, tokens, opts.artist, opts.album);
          if (sc < 0) continue;
          scored.push({ sc, item: toCoverItem(r) });
        }
        scored.sort((a, b) => b.sc - a.sc);
        const seen = new Set();
        for (const { item } of scored) {
          const dedupKey = `${normCoverText(item.artist)}|${normCoverText(stripEditionSuffix(item.album))}`;
          if (seen.has(dedupKey) || seen.has(item.hiRes)) continue;
          seen.add(dedupKey);
          seen.add(item.hiRes);
          items.push(item);
          if (items.length >= 18) break;
        }
      }

      if (!items.length) {
        coverSearchStatus.textContent = "No matching album covers found. Try another artist or album name.";
        return;
      }

      renderCoverGrid(items);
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
    chip.addEventListener("click", () =>
      searchOnlineCovers(chip.dataset.coverQ, {
        kanyeAll: chip.dataset.kanyeAll === "true",
        artist: chip.dataset.coverArtist || "",
        album: chip.dataset.coverAlbum || "",
      })
    );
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
    const prevArtist = t.artist;
    const prevTitle = t.title;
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
        if (prevArtist !== artist || prevTitle !== title) {
          loadLyricsForTrack(t);
        }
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
    refreshSealUI();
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

  $("settingsSealPickBtn").addEventListener("click", () => {
    if (window.PlaywaveNative && typeof window.PlaywaveNative.pickSealFolder === "function") {
      window.PlaywaveNative.pickSealFolder();
    }
  });
  $("settingsSealSyncBtn").addEventListener("click", triggerSealSync);
  $("settingsSealClearBtn").addEventListener("click", () => {
    if (window.PlaywaveNative && typeof window.PlaywaveNative.clearSealFolder === "function") {
      window.PlaywaveNative.clearSealFolder();
    }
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
        LyricsDB.clearAll().catch(() => {}),
      ]);
      if (window.PlaywaveNative && typeof window.PlaywaveNative.resetSealImportCache === "function") {
        try { window.PlaywaveNative.resetSealImportCache(); } catch { /* ignore */ }
      }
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
      if (!lyricsModal.classList.contains("hidden")) {
        closeLyricsModal();
        return;
      }
      if (sheetBottomCard && sheetBottomCard.classList.contains("expanded")) {
        setBottomCardExpanded(false);
        return;
      }
      closeSettingsModal();
      closeYtModal();
      closeEditModal();
      closeNowPlayingSheet();
    }
  });

  // Android back button hook: closes open overlays before exiting the activity.
  window.PlaywaveBack = () => {
    if (!lyricsModal.classList.contains("hidden")) { closeLyricsModal(); return true; }
    if (!settingsModal.classList.contains("hidden")) { closeSettingsModal(); return true; }
    if (!editModal.classList.contains("hidden")) { closeEditModal(); return true; }
    if (!ytModal.classList.contains("hidden")) { closeYtModal(); return true; }
    if (!modal.classList.contains("hidden")) { closeModal(); return true; }
    if (sheetBottomCard && sheetBottomCard.classList.contains("expanded")) {
      setBottomCardExpanded(false);
      return true;
    }
    if (npSheet.classList.contains("open")) { closeNowPlayingSheet(); return true; }
    if (!$("view-library").classList.contains("hidden") && state.libDetail) {
      closeLibDetail();
      return true;
    }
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
    refreshSealUI();
    if (window.PlaywaveNative && typeof window.PlaywaveNative.onAppReady === "function") {
      try { window.PlaywaveNative.onAppReady(); } catch { /* ignore */ }
    }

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
