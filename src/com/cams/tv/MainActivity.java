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

import java.io.IOException;
import java.io.InputStream;

/**
 * Cam's TV on Fire TV: the approved web design, served from the APK's assets on a private https origin
 * (so localStorage and fetch behave as on a normal page), with {@link AppBridge} for app discovery and launch.
 * A regular app, not a HOME activity: Amazon's launcher stays the system home screen.
 */
public class MainActivity extends Activity {
    // Reserved for apps' own assets (the androidx WebViewAssetLoader convention); never reaches the network.
    static final String ORIGIN = "https://appassets.androidplatform.net";
    private static final String PREFIX = ORIGIN + "/web/";

    private WebView web;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window w = getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.rgb(0x17, 0x11, 0x0E)));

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
            if (e.getAction() == KeyEvent.ACTION_UP) {
                String key = code == KeyEvent.KEYCODE_BACK ? "back" : "menu";
                web.evaluateJavascript("window.camsRemote&&window.camsRemote('" + key + "')", null);
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    void showKeyboard() {
        web.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(web, InputMethodManager.SHOW_IMPLICIT);
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        web.evaluateJavascript("window.camsResume&&window.camsResume()", null);
    }

    @Override
    protected void onPause() {
        // Another app is in front: no screensaver or music behind it.
        web.evaluateJavascript("window.camsPause&&window.camsPause()", null);
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
