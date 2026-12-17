/* ========================================================================
   Playwave on-device library database.

   Songs added with "Add files" are copied into IndexedDB (audio blob +
   title/artist metadata), so the Android app — and the browser version —
   remembers them across restarts instead of forgetting them as soon as the
   app is closed. Inside the APK the database lives in the app's private
   WebView storage; uninstalling the app (or clearing its data) wipes it.

   Kept in its own database, separate from PhoneYT's "playwave-device"
   store, so neither module has to coordinate schema versions.
   ======================================================================== */

window.LibraryDB = (() => {
  "use strict";

  const DB_NAME = "playwave-library";
  const DB_VERSION = 1;
  const STORE = "songs";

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
          const store = req.result.createObjectStore(STORE, { keyPath: "id" });
          store.createIndex("addedAt", "addedAt");
        };
        req.onsuccess = () => resolve(req.result);
        req.onerror = () => reject(req.error);
      }).catch((err) => {
        dbPromise = null; // allow a retry later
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
          const result = fn(tx.objectStore(STORE));
          tx.oncomplete = () => resolve(result && "result" in result ? result.result : undefined);
          tx.onerror = () => reject(tx.error);
          tx.onabort = () => reject(tx.error || new Error("Transaction aborted"));
        })
    );
  }

  // Ask the browser not to evict our data under storage pressure. Harmless
  // where unsupported; the WebView's app-private storage is not evicted anyway.
  function requestPersistence() {
    try {
      if (navigator.storage && navigator.storage.persist) navigator.storage.persist();
    } catch {
      /* ignore */
    }
  }

  /**
   * Stores a song. The file's bytes are read up front and saved as a plain
   * Blob: a picked File on Android can be backed by a content:// URI whose
   * permission expires, so we must own a real copy of the audio.
   */
  async function saveSong({ id, title, artist, album, duration, cover, fingerprint, file, blob, name, type, size }) {
    let audioBlob = blob;
    let fileName = name || (file && file.name) || "";
    let mimeType = type || (file && file.type) || (blob && blob.type) || "";
    let byteSize = size || (file && file.size) || (blob && blob.size) || 0;
    if (!audioBlob && file) {
      const buf = await file.arrayBuffer();
      audioBlob = new Blob([buf], { type: mimeType || "application/octet-stream" });
      byteSize = byteSize || audioBlob.size;
    }
    const song = {
      id,
      title,
      artist,
      album,
      duration: duration || null,
      cover: cover || null,
      fingerprint: fingerprint || null,
      name: fileName,
      type: mimeType,
      size: byteSize,
      addedAt: Date.now(),
      blob: audioBlob,
    };
    await run("readwrite", (s) => s.put(song));
    requestPersistence();
    return song;
  }

  /** All stored songs, oldest first. */
  async function allSongs() {
    const songs = (await run("readonly", (s) => s.getAll())) || [];
    return songs.sort((a, b) => (a.addedAt || 0) - (b.addedAt || 0));
  }

  async function updateSong(id, changes) {
    await run("readwrite", (s) => {
      const req = s.get(id);
      req.onsuccess = () => {
        if (req.result) s.put({ ...req.result, ...changes });
      };
    });
  }

  async function removeSong(id) {
    await run("readwrite", (s) => s.delete(id));
  }

  async function clearAll() {
    await run("readwrite", (s) => s.clear());
  }

  return { saveSong, addSong: saveSong, allSongs, updateSong, removeSong, clearAll };
})();
