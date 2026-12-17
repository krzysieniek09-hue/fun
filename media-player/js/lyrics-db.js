/* ========================================================================
   Playwave offline lyrics cache & LRC parser.

   Stores both automatically fetched LRCLIB lyrics (keyed by normalized
   "artist|title") and per-track custom/pasted lyrics (keyed by "track:<id>")
   in IndexedDB so synced & plain lyrics work completely offline.
   ======================================================================== */

window.LyricsDB = (() => {
  "use strict";

  const DB_NAME = "playwave-lyrics";
  const DB_VERSION = 1;
  const STORE = "lyrics";

  let dbPromise = null;

  function openDb() {
    if (!dbPromise) {
      dbPromise = new Promise((resolve, reject) => {
        if (!window.indexedDB) {
          reject(new Error("IndexedDB is not available"));
          return;
        }
        const req = indexedDB.open(DB_NAME, DB_VERSION);
        req.onupgradeneeded = () => {
          if (!req.result.objectStoreNames.contains(STORE)) {
            req.result.createObjectStore(STORE, { keyPath: "key" });
          }
        };
        req.onsuccess = () => resolve(req.result);
        req.onerror = () => reject(req.error);
      }).catch((err) => {
        dbPromise = null;
        throw err;
      });
    }
    return dbPromise;
  }

  function run(mode, fn) {
    return openDb().then(
      (db) =>
        new Promise((resolve, reject) => {
          const tx = db.transaction(STORE, mode);
          const req = fn(tx.objectStore(STORE));
          tx.oncomplete = () => resolve(req && "result" in req ? req.result : undefined);
          tx.onerror = () => reject(tx.error);
          tx.onabort = () => reject(tx.error || new Error("Transaction aborted"));
        })
    );
  }

  async function get(key) {
    if (!key) return null;
    try {
      return (await run("readonly", (s) => s.get(key))) || null;
    } catch {
      return null;
    }
  }

  async function put(key, record) {
    if (!key) return null;
    const item = {
      key,
      synced: record.synced || "",
      plain: record.plain || "",
      source: record.source || "lrclib",
      updatedAt: Date.now(),
    };
    await run("readwrite", (s) => s.put(item));
    return item;
  }

  async function remove(key) {
    if (!key) return;
    await run("readwrite", (s) => s.delete(key));
  }

  async function clearAll() {
    await run("readwrite", (s) => s.clear());
  }

  function normPart(s) {
    return String(s || "")
      .toLowerCase()
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .replace(/[^a-z0-9]+/g, " ")
      .trim();
  }

  function cleanTrackTitle(title) {
    return String(title || "")
      .replace(/\s*[\(\[]\s*(feat\.?|ft\.?|featuring|official\s*(music\s*)?(video|audio)|lyrics?|lyric\s*video|visualizer|explicit|clean|hd|hq|remastered?|bonus\s*track|\d{4})[^\)\]]*[\)\]]/gi, "")
      .replace(/\s+-\s+(official\s*(audio|video)|lyrics?)\s*$/i, "")
      .trim();
  }

  function cleanArtistName(artist) {
    return String(artist || "")
      .replace(/\s*-\s*topic\s*$/i, "")
      .replace(/\s*(feat\.?|ft\.?|featuring)\s+.*$/i, "")
      .trim();
  }

  function makeCacheKey(artist, title) {
    const a = normPart(cleanArtistName(artist));
    const t = normPart(cleanTrackTitle(title) || title);
    return a || t ? `meta:${a}|${t}` : "";
  }

  function makeTrackKey(id) {
    return id ? `track:${id}` : "";
  }

  /**
   * Parses standard LRC timestamps ([mm:ss.xx], [mm:ss.xxx], [mm:ss]) into
   * sorted [{ time, text }] entries. Supports multiple timestamps on one line.
   */
  function parseLrc(lrcText) {
    if (!lrcText || typeof lrcText !== "string") return [];
    const lines = [];
    const tsRe = /\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?\]/g;
    for (const rawLine of lrcText.split(/\r?\n/)) {
      const times = [];
      tsRe.lastIndex = 0;
      let m;
      while ((m = tsRe.exec(rawLine)) !== null) {
        const min = parseInt(m[1], 10);
        const sec = parseInt(m[2], 10);
        const fracRaw = m[3] || "0";
        const frac = fracRaw.length === 1
          ? parseInt(fracRaw, 10) / 10
          : fracRaw.length === 2
            ? parseInt(fracRaw, 10) / 100
            : parseInt(fracRaw, 10) / 1000;
        times.push(min * 60 + sec + frac);
      }
      if (!times.length) continue;
      const text = rawLine.replace(tsRe, "").trim();
      for (const time of times) {
        lines.push({ time, text });
      }
    }
    lines.sort((a, b) => a.time - b.time);
    // Drop trailing empty lines and collapse consecutive blanks
    const cleaned = [];
    for (const item of lines) {
      if (!item.text && (!cleaned.length || !cleaned[cleaned.length - 1].text)) continue;
      cleaned.push(item);
    }
    while (cleaned.length && !cleaned[cleaned.length - 1].text) cleaned.pop();
    return cleaned;
  }

  function hasLrcTimestamps(text) {
    return /\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\]/.test(String(text || ""));
  }

  return {
    get,
    put,
    remove,
    clearAll,
    cleanTrackTitle,
    cleanArtistName,
    makeCacheKey,
    makeTrackKey,
    parseLrc,
    hasLrcTimestamps,
  };
})();
