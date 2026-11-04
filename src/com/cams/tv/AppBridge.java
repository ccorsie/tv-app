package com.cams.tv;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What the page may ask of Android: which shortcut apps are installed and launchable, and to open one of them.
 * Only packages in {@link #APPS} can be opened, so the page can't start arbitrary components.
 * Nothing here installs, removes or changes an app.
 */
final class AppBridge {
    /** name, hint, mark, then the package names that app ships under on Fire TV (first launchable wins). */
    private static final String[][] APPS = {
            {"YouTube", "Ad-free with YouTube Premium", "▶", "com.amazon.firetv.youtube", "com.google.android.youtube.tv"},
            {"Apple Music", "Listen to your music", "♫", "com.apple.android.music"},
            {"Jellyfin", "Your media server", "◈", "org.jellyfin.androidtv"},
            {"BBC iPlayer", "Live and on demand", "◉", "bbc.iplayer.android"},
            {"Netflix", "Films and series", "N", "com.netflix.ninja"},
            {"Prime Video", "Films and series", "▷", "com.amazon.firebat", "com.amazon.avod"},
            {"Disney+", "Films and series", "✦", "com.disney.disneyplus"},
            {"Apple TV", "Films and series", "◆", "com.apple.atve.amazon.appletv"},
            {"Spotify", "Music and podcasts", "♪", "com.spotify.tv.android"},
            {"Plex", "Your media", "›", "com.plexapp.android"},
    };

    private final MainActivity activity;
    private final PackageManager pm;

    AppBridge(MainActivity activity) {
        this.activity = activity;
        this.pm = activity.getPackageManager();
    }

    /** JSON list of the shortcuts whose app is installed, enabled and has a TV (or phone) launch entry. */
    @JavascriptInterface
    public String installedApps() {
        JSONArray out = new JSONArray();
        try {
            for (String[] app : APPS) {
                for (int i = 3; i < app.length; i++) {
                    if (launchIntent(app[i]) == null) continue;
                    out.put(new JSONObject().put("name", app[0]).put("hint", app[1]).put("mark", app[2]).put("id", app[i]));
                    break;
                }
            }
            if (settingsIntent() != null) {
                out.put(new JSONObject().put("name", "Fire TV Settings").put("hint", "Network, display and apps")
                        .put("mark", "⚙").put("id", "settings"));
            }
        } catch (JSONException ignored) {
            // values are plain strings; cannot happen
        }
        return out.toString();
    }

    /** Opens a listed app. False if it isn't listed, isn't installed any more, or won't start. */
    @JavascriptInterface
    public boolean launch(String id) {
        Intent intent = "settings".equals(id) ? settingsIntent() : listed(id) ? launchIntent(id) : null;
        if (intent == null) return false;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    @JavascriptInterface
    public void showKeyboard() {
        activity.runOnUiThread(activity::showKeyboard);
    }

    private static boolean listed(String id) {
        for (String[] app : APPS) for (int i = 3; i < app.length; i++) if (app[i].equals(id)) return true;
        return false;
    }

    private Intent launchIntent(String pkg) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            if (!info.enabled) return null;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : pm.getLaunchIntentForPackage(pkg);
    }

    private Intent settingsIntent() {
        Intent i = new Intent(android.provider.Settings.ACTION_SETTINGS);
        return i.resolveActivity(pm) != null ? i : null;
    }
}
