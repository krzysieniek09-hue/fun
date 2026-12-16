package com.playwave.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.util.ArrayList;

/**
 * Full-screen WebView shell around the Playwave web app bundled in
 * assets/www. The app itself handles its music sources: bundled demo
 * tracks, files picked from this device, or streaming from a home
 * server (ZimaBoard) over the local network.
 */
public class MainActivity extends Activity {

    private static final int PICK_FILE = 1;

    private WebView web;
    private ValueCallback<Uri[]> pendingFileChooser;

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
        s.setDomStorageEnabled(true);      // localStorage: saved server URL, likes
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
            // Fallback for API 24–29: layout behind status & nav bars.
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
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
