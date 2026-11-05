package com.cams.tv;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.Base64;
import java.io.ByteArrayOutputStream;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** TV app shortcuts that are installed, enabled and launchable. This bridge never installs or removes apps. */
final class AppBridge {
    /** App label, hint, mark, then known Fire TV package names (first launchable wins). */
    private static final String[][] APPS = {
            {"NordVPN", "Secure your connection", "◉", "com.nordvpn.android"},
            {"SmartTube", "Ad-free YouTube player", "▶", "com.teamsmart.videomanager.tv", "org.smarttube.beta"},
            {"Cinema HQ", "Open Cinema HQ", "▶"},
            {"Apple Music", "Listen to your music", "♫", "com.apple.android.music"},
    };

    private final MainActivity activity;
    private final PackageManager pm;
    private final Set<String> discoveredCinemaPackages = new HashSet<>();
    private final Set<String> discoveredAllPackages = new HashSet<>();

    AppBridge(MainActivity activity) {
        this.activity = activity;
        this.pm = activity.getPackageManager();
    }

    /** Return only installed, enabled apps that currently have a launch entry. */
    @JavascriptInterface
    public String installedApps() {
        JSONArray out = new JSONArray();
        discoveredCinemaPackages.clear();
        try {
            for (String[] app : APPS) {
                if (app.length == 3) {
                    addCinemaIfInstalled(out, app);
                    continue;
                }
                for (int i = 3; i < app.length; i++) {
                    if (launchIntent(app[i]) == null) continue;
                    out.put(appItem(app[0], app[1], app[2], app[i]));
                    break;
                }
            }
        } catch (JSONException ignored) {
            // Values are plain strings; cannot happen.
        }
        return out.toString();
    }

    /** Return all installed, enabled, launchable apps for the separate All Apps view. */
    @JavascriptInterface
    public String allApps() {
        JSONArray out = new JSONArray();
        discoveredAllPackages.clear();
        // A map's keySet() can't be added to, so collect into a set, then sort by label (package breaks ties).
        Set<String> packages = new HashSet<>();
        collectPackages(packages, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER));
        collectPackages(packages, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER));
        Map<String, String> byLabel = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String pkg : packages) {
            if (activity.getPackageName().equals(pkg) || launchIntent(pkg) == null) continue;
            byLabel.put(applicationLabel(pkg) + "\u0000" + pkg, pkg);
        }
        try {
            for (Map.Entry<String, String> entry : byLabel.entrySet()) {
                String pkg = entry.getValue();
                String label = entry.getKey().substring(0, entry.getKey().indexOf('\u0000'));
                discoveredAllPackages.add(pkg);
                out.put(appItem(label, "Installed app", markFor(label), pkg));
            }
        } catch (JSONException ignored) {
            // Values are plain strings; cannot happen.
        }
        return out.toString();
    }

    /** Open an app shown by either app list. False if it is no longer launchable. */
    @JavascriptInterface
    public boolean launch(String id) {
        Intent intent;
        if (id != null && (discoveredCinemaPackages.contains(id) || discoveredAllPackages.contains(id))) {
            intent = launchIntent(id);
        } else {
            intent = listed(id) ? launchIntent(id) : null;
        }
        if (intent == null) return false;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    

    /** Open the standard device Settings screen exposed by Fire TV. */
    @JavascriptInterface
    public boolean openFireTvSettings() {
        try {
            activity.startActivity(new Intent(Settings.ACTION_SETTINGS));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    @JavascriptInterface
    public void showKeyboard() {
        activity.runOnUiThread(activity::showKeyboard);
    }

    private JSONObject appItem(String name, String hint, String mark, String packageName) throws JSONException {
        return new JSONObject().put("name", name).put("hint", hint).put("mark", mark)
                .put("id", packageName).put("icon", iconDataUri(packageName));
    }

    /** Render the installed launcher icon into a small local data URI for the WebView app tiles. */
    private String iconDataUri(String packageName) {
        Bitmap bitmap = null;
        try {
            Drawable drawable = pm.getApplicationIcon(packageName);
            int size = 96;
            bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            drawable.setBounds(0, 0, size, size);
            drawable.draw(new Canvas(bitmap));
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) return "";
            return "data:image/png;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP);
        } catch (Exception ignored) {
            return "";
        } finally {
            if (bitmap != null) bitmap.recycle();
        }
    }
    private void addCinemaIfInstalled(JSONArray out, String[] app) throws JSONException {
        Intent leanback = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> candidates = new HashSet<>();
        collectPackages(candidates, leanback);
        collectPackages(candidates, launcher);
        for (String pkg : candidates) {
            String normalized = applicationLabel(pkg).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if (!normalized.equals("cinemahq") && !normalized.startsWith("cinemahq")) continue;
            if (launchIntent(pkg) == null) continue;
            discoveredCinemaPackages.add(pkg);
            out.put(appItem(app[0], app[1], app[2], pkg));
            return;
        }
    }

    private void collectPackages(Set<String> out, Intent query) {
        for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
            if (info.activityInfo != null && info.activityInfo.packageName != null) {
                out.add(info.activityInfo.packageName);
            }
        }
    }

    private String applicationLabel(String pkg) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(info));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static String markFor(String label) {
        String clean = label == null ? "" : label.trim();
        return clean.isEmpty() ? "•" : clean.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    private static boolean listed(String id) {
        if (id == null) return false;
        for (String[] app : APPS) {
            for (int i = 3; i < app.length; i++) if (app[i].equals(id)) return true;
        }
        return false;
    }

    private Intent launchIntent(String pkg) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            if (!info.enabled) return null;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
        Intent intent = pm.getLeanbackLaunchIntentForPackage(pkg);
        return intent != null ? intent : pm.getLaunchIntentForPackage(pkg);
    }
}
