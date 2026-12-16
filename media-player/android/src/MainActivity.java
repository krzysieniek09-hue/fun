package com.playwave.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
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
import java.util.concurrent.ConcurrentHashMap;

/**
 * Full-screen WebView shell around the Playwave web app bundled in
 * assets/www. Bridges native Android capabilities to JS via
 * window.PlaywaveNative:
 *   - MediaPlaybackService (MediaStyle notification + lock-screen / Now Bar)
 *   - Native HttpURLConnection downloader (for on-device YouTube audio saving)
 */
public class MainActivity extends Activity {

    private static final int PICK_FILE = 1;
    private static final int REQ_POST_NOTIFICATIONS = 2;

    private WebView web;
    private ValueCallback<Uri[]> pendingFileChooser;
    private boolean askedNotifPerm = false;
    private final ConcurrentHashMap<String, String> downloadResults =
            new ConcurrentHashMap<String, String>();
    private final ConcurrentHashMap<String, String> textResults =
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

        setContentView(web);
        web.loadUrl("file:///android_asset/www/index.html");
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
            else sb.append(c);
        }
        sb.append('"');
        return sb.toString();
    }

    /** Exposed to the web app as window.PlaywaveNative. */
    private final class PlaywaveBridge {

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
                        conn.setRequestProperty("User-Agent", "Playwave/1.9 (Android)");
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
         * Reports progress via PlaywaveNativeDownloadProgress(id, pct) and completion
         * via PlaywaveNativeDownloadDone(id, ok, err); JS reads the base64 payload
         * with takeDownload(id).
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
