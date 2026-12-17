package com.playwave.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Full-screen WebView shell around the Playwave web app bundled in
 * assets/www. Bridges native Android capabilities to JS via
 * window.PlaywaveNative:
 *   - MediaPlaybackService (MediaStyle notification + lock-screen / Now Bar)
 *   - Native HttpURLConnection downloader & text fetcher
 *   - Seal app integration (detect, one-tap launch, SAF Download/Seal folder sync)
 *   - Direct audio Share / Open-with import + MediaMetadataRetriever tag/cover extraction
 */
public class MainActivity extends Activity {

    private static final int PICK_FILE = 1;
    private static final int REQ_POST_NOTIFICATIONS = 2;
    private static final int PICK_SEAL_FOLDER = 3;

    private static final int FLAG_GRANT_PERSISTABLE_URI_PERMISSION = 0x00000040;
    private static final int FLAG_GRANT_PREFIX_URI_PERMISSION = 0x00000080;

    private static final String PREFS_NAME = "playwave_prefs";
    private static final String PREF_SEAL_TREE_URI = "seal_tree_uri";
    private static final String PREF_SEAL_IMPORTED = "seal_imported_fps";

    private static final String[] SEAL_PACKAGES = new String[] {
        "com.junkfood.seal",
        "com.junkfood.seal.preview"
    };
    private static final String SEAL_RELEASES_URL =
        "https://github.com/JunkFood02/Seal/releases/latest";

    // Cap single-file in-memory audio import at 80 MB to prevent WebView OOM.
    private static final long MAX_IMPORT_BYTES = 80L * 1024L * 1024L;

    private WebView web;
    private ValueCallback<Uri[]> pendingFileChooser;
    private boolean askedNotifPerm = false;
    private volatile boolean webReady = false;
    private volatile long lastAutoScanMs = 0L;

    private final AtomicBoolean scanningSeal = new AtomicBoolean(false);
    private final AtomicInteger importSeq = new AtomicInteger(0);
    private final ArrayList<Uri> pendingIncomingUris = new ArrayList<Uri>();

    private final ConcurrentHashMap<String, String> downloadResults =
            new ConcurrentHashMap<String, String>();
    private final ConcurrentHashMap<String, String> textResults =
            new ConcurrentHashMap<String, String>();
    private final ConcurrentHashMap<String, String> importedAudioPayloads =
            new ConcurrentHashMap<String, String>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        enableEdgeToEdge();

        web = new WebView(this);
        web.setBackgroundColor(0xFF000000);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        try {
            web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        } catch (Exception ignored) {
        }

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);      // localStorage: settings, server URL, likes
        s.setDatabaseEnabled(true);        // IndexedDB: songs added from the phone
        s.setAllowFileAccess(true);
        // The page lives on file:// but streams from http://<server> on the
        // LAN; universal access keeps those fetches from being blocked.
        s.setAllowUniversalAccessFromFileURLs(true);

        // Let audio started by the page keep controlling playback (API 17+).
        try {
            WebSettings.class
                .getMethod("setMediaPlaybackRequiresUserGesture", boolean.class)
                .invoke(s, false);
        } catch (Exception ignored) {
        }

        web.addJavascriptInterface(new PlaywaveBridge(), "PlaywaveNative");

        MediaPlaybackService.setActionListener(new MediaPlaybackService.ActionListener() {
            @Override
            public void onMediaAction(final String action) {
                evalJs("window.PlaywaveNativeAction && window.PlaywaveNativeAction(" + jsString(action) + ")");
            }
        });

        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view,
                    ValueCallback<Uri[]> callback,
                    WebChromeClient.FileChooserParams params) {
                if (pendingFileChooser != null) {
                    pendingFileChooser.onReceiveValue(null);
                }
                pendingFileChooser = callback;

                boolean wantImage = false;
                boolean allowMultiple = false;
                if (params != null) {
                    allowMultiple = params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
                    String[] accepts = params.getAcceptTypes();
                    if (accepts != null) {
                        for (String a : accepts) {
                            if (a != null && a.startsWith("image/")) {
                                wantImage = true;
                                break;
                            }
                        }
                    }
                }

                Intent pick = new Intent(Intent.ACTION_GET_CONTENT)
                        .setType(wantImage ? "image/*" : "audio/*")
                        .addCategory(Intent.CATEGORY_OPENABLE);
                if (allowMultiple) {
                    pick.putExtra("android.intent.extra.ALLOW_MULTIPLE", true);
                }
                String title = wantImage ? "Select cover art" : "Select songs";
                try {
                    startActivityForResult(
                            Intent.createChooser(pick, title), PICK_FILE);
                } catch (Exception e) {
                    pendingFileChooser = null;
                    return false;
                }
                return true;
            }
        });

        collectIncomingAudioUris(getIntent());

        setContentView(web);
        web.loadUrl("file:///android_asset/www/index.html");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        collectIncomingAudioUris(intent);
        if (webReady) {
            flushIncomingAudioUris();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webReady) {
            // Re-check Seal install status & auto-scan synced Seal folder when returning from Seal.
            evalJs("window.PlaywaveSealRefresh && window.PlaywaveSealRefresh()");
            long now = System.currentTimeMillis();
            if (getSavedSealTreeUri() != null && now - lastAutoScanMs >= 2500L) {
                lastAutoScanMs = now;
                scanSealFolderInternal(true);
            }
        }
    }

    /**
     * Draw edge-to-edge behind transparent status and gesture-navigation bars
     * and into the punch-hole display cutout, so CSS env(safe-area-inset-*)
     * handles spacing cleanly on tall OLED phones like the Galaxy S26 Ultra.
     */
    private void enableEdgeToEdge() {
        Window w = getWindow();
        if (w == null) return;

        // FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS (0x80000000) arrived in API 21.
        w.addFlags(0x80000000);
        try {
            Window.class.getMethod("setStatusBarColor", int.class).invoke(w, 0x00000000);
            Window.class.getMethod("setNavigationBarColor", int.class).invoke(w, 0x00000000);
        } catch (Exception ignored) {
        }

        // Extend into the punch-hole camera cutout (LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES = 1, API 28+).
        try {
            WindowManager.LayoutParams lp = w.getAttributes();
            WindowManager.LayoutParams.class
                .getField("layoutInDisplayCutoutMode")
                .setInt(lp, 1);
            w.setAttributes(lp);
        } catch (Exception ignored) {
        }

        // API 30+: Window.setDecorFitsSystemWindows(false).
        try {
            Window.class.getMethod("setDecorFitsSystemWindows", boolean.class).invoke(w, false);
        } catch (Exception ignored) {
            View decor = w.getDecorView();
            if (decor != null) {
                decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | 0x00000200 // SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                );
            }
        }
    }

    private void ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33 || askedNotifPerm) return;
        askedNotifPerm = true;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    int granted = (Integer) Activity.class
                        .getMethod("checkSelfPermission", String.class)
                        .invoke(MainActivity.this, "android.permission.POST_NOTIFICATIONS");
                    if (granted != 0) {
                        Activity.class
                            .getMethod("requestPermissions", String[].class, int.class)
                            .invoke(
                                MainActivity.this,
                                new String[] { "android.permission.POST_NOTIFICATIONS" },
                                REQ_POST_NOTIFICATIONS
                            );
                    }
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void evalJs(final String script) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (web == null) return;
                try {
                    WebView.class
                        .getMethod("evaluateJavascript", String.class, ValueCallback.class)
                        .invoke(web, script, null);
                } catch (Exception e) {
                    try {
                        web.loadUrl("javascript:" + script);
                    } catch (Exception ignored) {
                    }
                }
            }
        });
    }

    private static String jsString(String s) {
        if (s == null) return "null";
        StringBuilder sb = new StringBuilder(s.length() + 2);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' || c == '"') sb.append('\\').append(c);
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else if (c == '\t') sb.append("\\t");
            else if (c == '\u2028') sb.append("\\u2028");
            else if (c == '\u2029') sb.append("\\u2029");
            else if (c < 0x20) sb.append(String.format(Locale.US, "\\u%04x", (int) c));
            else sb.append(c);
        }
        sb.append('"');
        return sb.toString();
    }

    // ---------- Seal app detection, SAF folder sync & audio import ----------

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    }

    private String findSealPackage() {
        PackageManager pm = getPackageManager();
        for (String pkg : SEAL_PACKAGES) {
            try {
                pm.getPackageInfo(pkg, 0);
                return pkg;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private Uri getSavedSealTreeUri() {
        String raw = prefs().getString(PREF_SEAL_TREE_URI, null);
        if (raw == null || raw.length() == 0) return null;
        try {
            return Uri.parse(raw);
        } catch (Exception e) {
            return null;
        }
    }

    private String formatTreeFolderName(Uri treeUri) {
        if (treeUri == null) return "";
        try {
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            if (docId != null && docId.length() > 0) {
                int colon = docId.indexOf(':');
                String path = colon >= 0 ? docId.substring(colon + 1) : docId;
                if (path.length() > 0) return path;
                if (colon > 0) return docId.substring(0, colon);
            }
        } catch (Exception ignored) {
        }
        String last = treeUri.getLastPathSegment();
        return last != null && last.length() > 0 ? last : "Seal folder";
    }

    private Set<String> loadImportedFingerprints() {
        HashSet<String> set = new HashSet<String>();
        String raw = prefs().getString(PREF_SEAL_IMPORTED, "");
        if (raw != null && raw.length() > 0) {
            for (String line : raw.split("\n")) {
                if (line.length() > 0) set.add(line);
            }
        }
        return set;
    }

    private void saveImportedFingerprints(Set<String> fps) {
        StringBuilder sb = new StringBuilder();
        for (String fp : fps) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(fp);
        }
        prefs().edit().putString(PREF_SEAL_IMPORTED, sb.toString()).apply();
    }

    private static boolean isAudioFile(String name, String mime) {
        if (mime != null && mime.toLowerCase(Locale.US).startsWith("audio/")) return true;
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.US);
        return lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".opus")
            || lower.endsWith(".ogg") || lower.endsWith(".flac") || lower.endsWith(".wav")
            || lower.endsWith(".aac") || lower.endsWith(".webm");
    }

    private static String inferMime(String name, String mime) {
        if (mime != null && mime.toLowerCase(Locale.US).startsWith("audio/")) return mime;
        String lower = name == null ? "" : name.toLowerCase(Locale.US);
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".m4a") || lower.endsWith(".aac")) return "audio/mp4";
        if (lower.endsWith(".opus")) return "audio/opus";
        if (lower.endsWith(".ogg")) return "audio/ogg";
        if (lower.endsWith(".flac")) return "audio/flac";
        if (lower.endsWith(".wav")) return "audio/wav";
        if (lower.endsWith(".webm")) return "audio/webm";
        return "audio/mpeg";
    }

    private static String encodeCoverArt(byte[] rawPic) {
        if (rawPic == null || rawPic.length == 0) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(rawPic, 0, rawPic.length, bounds);
            int w = bounds.outWidth;
            int h = bounds.outHeight;
            if (w <= 0 || h <= 0) return null;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            int sample = 1;
            while (Math.min(w / sample, h / sample) > 1024) sample *= 2;
            opts.inSampleSize = sample;

            Bitmap bmp = BitmapFactory.decodeByteArray(rawPic, 0, rawPic.length, opts);
            if (bmp == null) return null;

            int bw = bmp.getWidth();
            int bh = bmp.getHeight();
            int side = Math.min(bw, bh);
            Bitmap cropped = bmp;
            if (bw != bh) {
                cropped = Bitmap.createBitmap(bmp, (bw - side) / 2, (bh - side) / 2, side, side);
                if (cropped != bmp) bmp.recycle();
            }
            Bitmap finalBmp = cropped;
            if (side > 512) {
                finalBmp = Bitmap.createScaledBitmap(cropped, 512, 512, true);
                if (finalBmp != cropped) cropped.recycle();
            }
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream(32768);
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 86, jpeg);
            finalBmp.recycle();
            return "data:image/jpeg;base64," + Base64.encodeToString(jpeg.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean extractAndDispatchAudio(Uri uri, String displayName, String mime,
            long sizeHint, String fingerprint, boolean autoPlay) {
        ContentResolver cr = getContentResolver();
        String name = displayName;
        long size = sizeHint;
        if (name == null || name.length() == 0 || size <= 0) {
            Cursor c = null;
            try {
                c = cr.query(uri, new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE },
                    null, null, null);
                if (c != null && c.moveToFirst()) {
                    if (name == null || name.length() == 0) {
                        int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if (idx >= 0) name = c.getString(idx);
                    }
                    if (size <= 0) {
                        int idx = c.getColumnIndex(OpenableColumns.SIZE);
                        if (idx >= 0 && !c.isNull(idx)) size = c.getLong(idx);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) try { c.close(); } catch (Exception ignored) {}
            }
        }
        if (name == null || name.length() == 0) {
            String seg = uri.getLastPathSegment();
            name = (seg != null && seg.length() > 0) ? seg : ("Audio-" + System.currentTimeMillis() + ".m4a");
            int slash = name.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < name.length()) name = name.substring(slash + 1);
        }
        if (mime == null || mime.length() == 0) {
            try { mime = cr.getType(uri); } catch (Exception ignored) {}
        }
        if (!isAudioFile(name, mime)) return false;
        if (size > MAX_IMPORT_BYTES) return false;
        mime = inferMime(name, mime);

        // Extract embedded ID3 / MP4 metadata + cover artwork via MediaMetadataRetriever.
        String title = null;
        String artist = null;
        String album = null;
        double durationSec = 0;
        String coverDataUrl = null;
        MediaMetadataRetriever mmr = null;
        try {
            mmr = new MediaMetadataRetriever();
            mmr.setDataSource(MainActivity.this, uri);
            title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            if (artist == null || artist.trim().length() == 0) {
                artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST);
            }
            if (artist == null || artist.trim().length() == 0) {
                artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR);
            }
            album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
            String durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (durMs != null && durMs.length() > 0) {
                try { durationSec = Double.parseDouble(durMs) / 1000.0; } catch (Exception ignored) {}
            }
            coverDataUrl = encodeCoverArt(mmr.getEmbeddedPicture());
        } catch (Throwable ignored) {
        } finally {
            if (mmr != null) {
                try { mmr.release(); } catch (Exception ignored) {}
            }
        }

        // Read audio bytes into base64 stash so JS fetches it cleanly via takeImportedAudio().
        InputStream in = null;
        byte[] audioBytes;
        try {
            in = cr.openInputStream(uri);
            if (in == null) return false;
            int initCap = (size > 0 && size < 16 * 1024 * 1024) ? (int) size : 262144;
            ByteArrayOutputStream out = new ByteArrayOutputStream(initCap);
            byte[] buf = new byte[65536];
            long total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > MAX_IMPORT_BYTES) return false;
                out.write(buf, 0, n);
            }
            audioBytes = out.toByteArray();
            if (audioBytes.length == 0) return false;
            size = audioBytes.length;
        } catch (Throwable e) {
            return false;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) {}
        }

        String importId = "imp-" + importSeq.incrementAndGet() + "-" + System.currentTimeMillis();
        importedAudioPayloads.put(importId, Base64.encodeToString(audioBytes, Base64.NO_WRAP));

        StringBuilder json = new StringBuilder(512);
        json.append('{');
        json.append("\"name\":").append(jsString(name));
        json.append(",\"mime\":").append(jsString(mime));
        json.append(",\"size\":").append(size);
        json.append(",\"title\":").append(jsString(title));
        json.append(",\"artist\":").append(jsString(artist));
        json.append(",\"album\":").append(jsString(album));
        json.append(",\"duration\":").append(durationSec > 0 ? String.format(Locale.US, "%.3f", durationSec) : "null");
        json.append(",\"cover\":").append(jsString(coverDataUrl));
        json.append(",\"fingerprint\":").append(jsString(fingerprint));
        json.append('}');

        evalJs("window.PlaywaveNativeAudioImport && window.PlaywaveNativeAudioImport("
            + jsString(importId) + "," + json.toString() + "," + (autoPlay ? "true" : "false") + ")");
        return true;
    }

    private int scanDirectoryTree(Uri treeUri, String parentDocId, int depth, Set<String> importedFps) {
        if (depth > 2) return 0;
        int imported = 0;
        ContentResolver cr = getContentResolver();
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        String[] projection = new String[] {
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        };
        Cursor c = null;
        try {
            c = cr.query(childrenUri, projection, null, null, null);
            if (c == null) return 0;
            while (c.moveToNext()) {
                String docId = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                long lastMod = c.isNull(3) ? 0L : c.getLong(3);
                long size = c.isNull(4) ? 0L : c.getLong(4);
                if (docId == null) continue;

                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    imported += scanDirectoryTree(treeUri, docId, depth + 1, importedFps);
                    continue;
                }
                if (!isAudioFile(name, mime)) continue;

                Uri docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId);
                String fp = docUri.toString() + "|" + lastMod + "|" + size;
                if (importedFps.contains(fp)) continue;

                if (extractAndDispatchAudio(docUri, name, mime, size, fp, false)) {
                    importedFps.add(fp);
                    imported++;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Exception ignored) {}
        }
        return imported;
    }

    private void scanSealFolderInternal(final boolean silent) {
        final Uri treeUri = getSavedSealTreeUri();
        if (treeUri == null) {
            if (!silent) {
                evalJs("window.PlaywaveSealSyncDone && window.PlaywaveSealSyncDone(0,false,"
                    + jsString("Pick your Seal download folder first") + ")");
            }
            return;
        }
        if (!scanningSeal.compareAndSet(false, true)) return;

        new Thread(new Runnable() {
            @Override
            public void run() {
                int count = 0;
                String errMsg = null;
                try {
                    String rootDocId = DocumentsContract.getTreeDocumentId(treeUri);
                    Set<String> importedFps = loadImportedFingerprints();
                    count = scanDirectoryTree(treeUri, rootDocId, 0, importedFps);
                    if (count > 0) {
                        saveImportedFingerprints(importedFps);
                    }
                } catch (Throwable e) {
                    errMsg = e.getMessage();
                    if (errMsg == null || errMsg.length() == 0) errMsg = "Couldn't read Seal folder";
                } finally {
                    scanningSeal.set(false);
                }
                evalJs("window.PlaywaveSealSyncDone && window.PlaywaveSealSyncDone("
                    + count + "," + (silent ? "true" : "false") + "," + jsString(errMsg) + ")");
            }
        }).start();
    }

    private void collectIncomingAudioUris(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (action == null) return;
        ArrayList<Uri> found = new ArrayList<Uri>();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri u = (Uri) intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) found.add(u);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> list = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) {
                for (Uri u : list) {
                    if (u != null) found.add(u);
                }
            }
        } else if (Intent.ACTION_VIEW.equals(action)) {
            Uri u = intent.getData();
            if (u != null) found.add(u);
        }
        if (!found.isEmpty()) {
            synchronized (pendingIncomingUris) {
                pendingIncomingUris.addAll(found);
            }
        }
    }

    private void flushIncomingAudioUris() {
        final ArrayList<Uri> batch;
        synchronized (pendingIncomingUris) {
            if (pendingIncomingUris.isEmpty()) return;
            batch = new ArrayList<Uri>(pendingIncomingUris);
            pendingIncomingUris.clear();
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean first = true;
                for (Uri uri : batch) {
                    if (extractAndDispatchAudio(uri, null, null, 0L, "", first)) {
                        first = false;
                    }
                }
            }
        }).start();
    }

    /** Exposed to the web app as window.PlaywaveNative. */
    private final class PlaywaveBridge {

        @JavascriptInterface
        public void onAppReady() {
            webReady = true;
            flushIncomingAudioUris();
            if (getSavedSealTreeUri() != null) {
                lastAutoScanMs = System.currentTimeMillis();
                scanSealFolderInternal(true);
            }
        }

        @JavascriptInterface
        public boolean isSealInstalled() {
            return findSealPackage() != null;
        }

        @JavascriptInterface
        public boolean openInSeal(final String urlStr) {
            final String pkg = findSealPackage();
            if (pkg == null) {
                openSealReleases();
                return false;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        String trimmed = urlStr == null ? "" : urlStr.trim();
                        if (trimmed.length() > 0) {
                            Intent share = new Intent(Intent.ACTION_SEND);
                            share.setType("text/plain");
                            share.putExtra(Intent.EXTRA_TEXT, trimmed);
                            share.setPackage(pkg);
                            share.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(share);
                        } else {
                            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                            if (launch != null) {
                                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                startActivity(launch);
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            });
            return true;
        }

        @JavascriptInterface
        public void openSealReleases() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(SEAL_RELEASES_URL));
                        view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(view);
                    } catch (Exception ignored) {
                    }
                }
            });
        }

        @JavascriptInterface
        public void pickSealFolder() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent pick = new Intent("android.intent.action.OPEN_DOCUMENT_TREE");
                        pick.addFlags(
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                            | FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                            | FLAG_GRANT_PREFIX_URI_PERMISSION
                        );
                        startActivityForResult(pick, PICK_SEAL_FOLDER);
                    } catch (Exception ignored) {
                    }
                }
            });
        }

        @JavascriptInterface
        public String getSealFolderName() {
            return formatTreeFolderName(getSavedSealTreeUri());
        }

        @JavascriptInterface
        public void clearSealFolder() {
            Uri prev = getSavedSealTreeUri();
            if (prev != null) {
                try {
                    ContentResolver.class
                        .getMethod("releasePersistableUriPermission", Uri.class, int.class)
                        .invoke(getContentResolver(), prev, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {
                }
            }
            prefs().edit()
                .remove(PREF_SEAL_TREE_URI)
                .remove(PREF_SEAL_IMPORTED)
                .apply();
            evalJs("window.PlaywaveSealFolderChanged && window.PlaywaveSealFolderChanged(\"\")");
        }

        @JavascriptInterface
        public void resetSealImportCache() {
            prefs().edit().remove(PREF_SEAL_IMPORTED).apply();
        }

        @JavascriptInterface
        public void scanSealFolder() {
            scanSealFolderInternal(false);
        }

        @JavascriptInterface
        public String takeImportedAudio(String importId) {
            return importedAudioPayloads.remove(importId);
        }

        @JavascriptInterface
        public void updateMedia(String title, String artist, String album,
                boolean playing, long positionMs, long durationMs,
                boolean shuffle, boolean liked, String coverDataUrl) {
            ensureNotificationPermission();
            MediaPlaybackService.update(
                getApplicationContext(), title, artist, album,
                playing, positionMs, durationMs, shuffle, liked, coverDataUrl
            );
        }

        @JavascriptInterface
        public void clearMedia() {
            MediaPlaybackService.stop(getApplicationContext());
        }

        @JavascriptInterface
        public void requestNotificationPermission() {
            askedNotifPerm = false;
            ensureNotificationPermission();
        }

        /**
         * Fetches UTF-8 text (e.g. iTunes Search JSON) via HttpURLConnection so
         * the file:// WebView can search online album covers without CORS issues.
         */
        @JavascriptInterface
        public void fetchText(final String reqId, final String urlStr) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    HttpURLConnection conn = null;
                    try {
                        URL u = new URL(urlStr);
                        conn = (HttpURLConnection) u.openConnection();
                        conn.setInstanceFollowRedirects(true);
                        conn.setConnectTimeout(15000);
                        conn.setReadTimeout(20000);
                        conn.setRequestProperty("Accept", "application/json, */*");
                        conn.setRequestProperty("User-Agent", "Playwave/2.1 (Android)");
                        int code = conn.getResponseCode();
                        if (code < 200 || code >= 300) {
                            throw new Exception("HTTP " + code);
                        }
                        InputStream in = conn.getInputStream();
                        ByteArrayOutputStream out = new ByteArrayOutputStream(32768);
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                        in.close();
                        conn.disconnect();
                        conn = null;
                        textResults.put(reqId, new String(out.toByteArray(), "UTF-8"));
                        evalJs("window.PlaywaveNativeTextDone && window.PlaywaveNativeTextDone("
                            + jsString(reqId) + ",true,null)");
                    } catch (Exception e) {
                        if (conn != null) {
                            try { conn.disconnect(); } catch (Exception ignored) {}
                        }
                        String msg = e.getMessage();
                        if (msg == null || msg.length() == 0) msg = e.getClass().getSimpleName();
                        evalJs("window.PlaywaveNativeTextDone && window.PlaywaveNativeTextDone("
                            + jsString(reqId) + ",false," + jsString(msg) + ")");
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public String takeText(String reqId) {
            return textResults.remove(reqId);
        }

        /**
         * Downloads a URL on a background thread using Android's HttpURLConnection
         * (no WebView CORS restrictions, follows redirects, supports custom User-Agent).
         */
        @JavascriptInterface
        public void downloadUrl(final String reqId, final String urlStr, final String userAgent) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    HttpURLConnection conn = null;
                    try {
                        String current = urlStr;
                        int code = 0;
                        for (int hops = 0; hops < 6; hops++) {
                            URL u = new URL(current);
                            conn = (HttpURLConnection) u.openConnection();
                            conn.setInstanceFollowRedirects(false);
                            conn.setConnectTimeout(20000);
                            conn.setReadTimeout(30000);
                            conn.setRequestProperty("Accept", "*/*");
                            conn.setRequestProperty("Accept-Encoding", "identity");
                            if (userAgent != null && userAgent.length() > 0) {
                                conn.setRequestProperty("User-Agent", userAgent);
                            }
                            code = conn.getResponseCode();
                            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                                String loc = conn.getHeaderField("Location");
                                conn.disconnect();
                                if (loc == null || loc.length() == 0) {
                                    throw new Exception("Redirect without Location header");
                                }
                                current = new URL(u, loc).toString();
                                continue;
                            }
                            break;
                        }

                        if (code < 200 || code >= 300) {
                            throw new Exception("Audio stream HTTP " + code);
                        }

                        long total = -1;
                        String cl = conn.getHeaderField("Content-Length");
                        if (cl != null) {
                            try { total = Long.parseLong(cl.trim()); } catch (Exception ignored) {}
                        }

                        InputStream in = conn.getInputStream();
                        ByteArrayOutputStream out = new ByteArrayOutputStream(
                            total > 0 && total < 32 * 1024 * 1024 ? (int) total : 262144
                        );
                        byte[] buf = new byte[65536];
                        long loaded = 0;
                        long lastReport = 0;
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            out.write(buf, 0, n);
                            loaded += n;
                            long now = System.currentTimeMillis();
                            if (total > 0 && now - lastReport >= 150) {
                                lastReport = now;
                                int pct = (int) Math.min(99, (loaded * 100L) / total);
                                evalJs("window.PlaywaveNativeDownloadProgress && window.PlaywaveNativeDownloadProgress("
                                    + jsString(reqId) + "," + pct + ")");
                            }
                        }
                        in.close();
                        conn.disconnect();
                        conn = null;

                        String b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
                        downloadResults.put(reqId, b64);
                        evalJs("window.PlaywaveNativeDownloadDone && window.PlaywaveNativeDownloadDone("
                            + jsString(reqId) + ",true,null)");
                    } catch (Exception e) {
                        if (conn != null) {
                            try { conn.disconnect(); } catch (Exception ignored) {}
                        }
                        String msg = e.getMessage();
                        if (msg == null || msg.length() == 0) msg = e.getClass().getSimpleName();
                        evalJs("window.PlaywaveNativeDownloadDone && window.PlaywaveNativeDownloadDone("
                            + jsString(reqId) + ",false," + jsString(msg) + ")");
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public String takeDownload(String reqId) {
            return downloadResults.remove(reqId);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == PICK_SEAL_FOLDER) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri treeUri = data.getData();
                int takeFlags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
                if (takeFlags == 0) takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION;
                try {
                    ContentResolver.class
                        .getMethod("takePersistableUriPermission", Uri.class, int.class)
                        .invoke(getContentResolver(), treeUri, takeFlags);
                } catch (Exception ignored) {
                }
                prefs().edit().putString(PREF_SEAL_TREE_URI, treeUri.toString()).apply();
                String folderName = formatTreeFolderName(treeUri);
                evalJs("window.PlaywaveSealFolderChanged && window.PlaywaveSealFolderChanged("
                    + jsString(folderName) + ")");
                lastAutoScanMs = System.currentTimeMillis();
                scanSealFolderInternal(false);
            }
            return;
        }
        if (requestCode != PICK_FILE) {
            super.onActivityResult(requestCode, resultCode, data);
            return;
        }
        if (pendingFileChooser == null) return;
        Uri[] uris = null;
        if (resultCode == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) {
                ArrayList<Uri> list = new ArrayList<Uri>();
                for (int i = 0; i < clip.getItemCount(); i++) {
                    list.add(clip.getItemAt(i).getUri());
                }
                uris = list.toArray(new Uri[0]);
            } else if (data.getData() != null) {
                uris = new Uri[] { data.getData() };
            }
        }
        pendingFileChooser.onReceiveValue(uris);
        pendingFileChooser = null;
    }

    @Override
    public void onBackPressed() {
        if (web != null) {
            try {
                WebView.class
                    .getMethod("evaluateJavascript", String.class, ValueCallback.class)
                    .invoke(web, "window.PlaywaveBack && window.PlaywaveBack()",
                        new ValueCallback<String>() {
                            @Override
                            public void onReceiveValue(String value) {
                                if (!"true".equals(value)) {
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (web != null && web.canGoBack()) web.goBack();
                                            else MainActivity.super.onBackPressed();
                                        }
                                    });
                                }
                            }
                        });
                return;
            } catch (Exception ignored) {
            }
            if (web.canGoBack()) {
                web.goBack();
                return;
            }
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        MediaPlaybackService.setActionListener(null);
        MediaPlaybackService.stop(getApplicationContext());
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
