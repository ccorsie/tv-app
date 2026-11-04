package com.cams.tv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;

/**
 * Cam's TV on Fire TV: the approved web design, served from the APK's assets on a private https origin
 * (so localStorage and fetch behave as on a normal page), with {@link AppBridge} for app discovery and launch.
 * A regular app, not a HOME activity: Amazon's launcher stays the system home screen.
 */
public class MainActivity extends Activity {
    // Reserved for apps' own assets (the androidx WebViewAssetLoader convention); never reaches the network.
    static final String ORIGIN = "https://appassets.androidplatform.net";
    private static final String PREFIX = ORIGIN + "/web/";
    // camserver's read-only Glances API, fetched here so the https page never loads http content itself.
    // Only GET, only /api/4/<plugin>, only this host (cleartext is allowed for it alone in network_security_config).
    private static final String GLANCES_PREFIX = ORIGIN + "/glances/api/4/";
    private static final String GLANCES = "http://192.168.0.17:61208/api/4/";

    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window w = getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.rgb(0x17, 0x11, 0x0E)));
    }

    /**
     * The page exists only while Cam's TV is on screen. Kept in the background, the WebView held about 260 MB on the
     * 1.7 GB Stick (measured), enough to starve Amazon's launcher, which then showed a black screen. Rebuilding it
     * from the APK's assets takes about a second, and Home should land on the main screen anyway.
     */
    @Override
    protected void onStart() {
        super.onStart();
        if (web == null) createWebView();
    }

    @Override
    protected void onStop() {
        if (web != null) {
            setContentView(new android.view.View(this));
            web.destroy();
            web = null;
        }
        super.onStop();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void createWebView() {
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(0x17, 0x11, 0x0E));
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);   // screensaver music after an idle timer
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        web.addJavascriptInterface(new AppBridge(this), "CamsTV");
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                // Page errors reach `adb logcat -s CamsTV` (no page data beyond the message itself).
                if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR || m.messageLevel() == ConsoleMessage.MessageLevel.WARNING) {
                    Log.w("CamsTV", m.message() + " @" + m.sourceId() + ":" + m.lineNumber());
                }
                return true;
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (request.getUrl().toString().startsWith(GLANCES_PREFIX)) return glances(request);
                return asset(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // Only our own pages load in the WebView; nothing navigates away to the web.
                return !request.getUrl().toString().startsWith(PREFIX);
            }
        });
        setContentView(web);
        web.loadUrl(PREFIX + "index.html");
        web.requestFocus();
    }

    private WebResourceResponse asset(Uri url) {
        String u = url.toString();
        if (!u.startsWith(PREFIX)) return null;   // Open-Meteo (and a dashboard URL, if one is ever set)
        String path = url.getPath();
        if (path == null || path.contains("..")) return notFound();
        try {
            InputStream in = getAssets().open(path.substring(1));
            WebResourceResponse r = new WebResourceResponse(mime(path), mime(path).startsWith("text/") || path.endsWith(".js") ? "utf-8" : null, in);
            return r;
        } catch (IOException e) {
            return notFound();
        }
    }

    /** Runs on WebView's network thread. */
    private static WebResourceResponse glances(WebResourceRequest request) {
        String plugin = request.getUrl().toString().substring(GLANCES_PREFIX.length());
        if (!"GET".equals(request.getMethod()) || !plugin.matches("[a-z]{2,20}")) return notFound();
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(GLANCES + plugin).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(4000);
            c.setReadTimeout(5000);
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            if (code != 200) return status(502, "Glances " + code);
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[16384];
                for (int n; (n = in.read(buf)) > 0; ) {
                    body.write(buf, 0, n);
                    if (body.size() > 4_000_000) return status(502, "Response too large");
                }
            }
            return new WebResourceResponse("application/json", "utf-8", 200, "OK",
                    Collections.singletonMap("Cache-Control", "no-store"), new ByteArrayInputStream(body.toByteArray()));
        } catch (IOException e) {
            return status(504, "camserver unreachable");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static WebResourceResponse status(int code, String reason) {
        return new WebResourceResponse("text/plain", "utf-8", code, reason, null, null);
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
    }

    private static String mime(String path) {
        if (path.endsWith(".html")) return "text/html";
        if (path.endsWith(".css")) return "text/css";
        if (path.endsWith(".js")) return "application/javascript";
        if (path.endsWith(".woff2")) return "font/woff2";
        if (path.endsWith(".mp3")) return "audio/mpeg";
        if (path.endsWith(".wav")) return "audio/wav";
        if (path.endsWith(".png")) return "image/png";
        if (path.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    /** Remote keys the page handles itself instead of Android: Back steps back inside the app, Menu opens settings. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_MENU) {
            if (e.getAction() == KeyEvent.ACTION_UP && web != null) {
                String key = code == KeyEvent.KEYCODE_BACK ? "back" : "menu";
                web.evaluateJavascript("window.camsRemote&&window.camsRemote('" + key + "')", null);
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    void showKeyboard() {
        if (web == null) return;
        web.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(web, InputMethodManager.SHOW_IMPLICIT);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web == null) return;
        web.onResume();
        web.evaluateJavascript("window.camsResume&&window.camsResume()", null);
    }

    @Override
    protected void onPause() {
        // Another app is in front: no screensaver or music behind it.
        if (web != null) {
            web.evaluateJavascript("window.camsPause&&window.camsPause()", null);
            web.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
