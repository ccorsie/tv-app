# Cam's TV for Fire TV

Cam's TV home screen for the Fire TV Stick 4K Plus (AFTMA08C15, Fire OS 8.1.8.5), ported from the webOS app in
`..\Cams-TV` (left unchanged). A regular Android TV app: Amazon's launcher stays the system home screen, and
[Home on Fire](https://github.com/toolicious/home-on-fire) redirects the remote's Home button to it.

## What's in it

- Main screen: clock, date and Aberdeen weather (Open-Meteo, every 15 min). Down → apps; Up / Back → main screen.
- Apps: a shortcut appears only when that app is installed, enabled and has a launch entry (`AppBridge.APPS`:
  YouTube, Apple Music, Jellyfin, BBC iPlayer, Netflix, Prime Video, Disney+, Apple TV, Spotify, Plex), plus Fire TV
  Settings. Nothing is ever installed or removed.
- Wi-Fi QR: made on the TV with the bundled qrcodejs; nothing is sent anywhere. Fire TV's keyboard offers "type on
  your phone" (an Amazon service); type on the TV instead if you'd rather not use it for a Wi-Fi password.
- Cams Server: the supplied static identity; live metrics stay blank because `CONFIG.dashboardUrl` in
  `assets/web/app.js` is empty, so no request is ever made to the server. Setting it to a plain `http://` LAN URL
  also needs a cleartext exception (the app ships `usesCleartextTraffic="false"`).
- Screensaver: in-app, low brightness, foreground only (default 10 min, in Home Settings).
- Remote: D-pad moves focus; OK activates, toggles a checkbox, steps through a dropdown, or opens the keyboard on a
  text field; Back closes a panel or returns to the main screen; Menu opens Home Settings.
- TV Input: explains that the app can't switch the LG's inputs (see below).

Fonts (DM Sans, Manrope; SIL OFL) and the QR library are bundled: the only network calls are Open-Meteo.

## Permissions

- Cam's TV: `INTERNET` only.
- Home on Fire: its accessibility service is enabled through `settings put secure enabled_accessibility_services`
  over ADB. `WRITE_SECURE_SETTINGS` is declared in its manifest but **not granted**; `READ_LOGS` is not requested.
  Its only grant is the normal `RECEIVE_BOOT_COMPLETED` (launch on boot).

## Getting back to Amazon Home

- Hold Home on the remote: from Cam's TV it goes to Amazon Home; hold it again on Amazon Home to come back.
- Or press Home twice, about a second apart.
- To turn the redirect off: open Home on Fire (Your Apps, or hold Menu) and switch off *Replace Home button*.
- To remove it completely (from a computer):
  ```
  adb shell settings delete secure enabled_accessibility_services
  adb uninstall io.github.toolicious.homeonfire
  ```
  (No other accessibility service was enabled before; if you add one later, remove only Home on Fire's entry.)
  Amazon's launcher was never disabled or changed, so it is the Home button again right away.

## LG C5: starting on the Fire TV input

Cam's TV can't select HDMI inputs. To have the TV come up on the Fire Stick's input:

- On the LG: Settings → General → System → Additional Settings → Home Settings → turn **Home Auto Launch** off, so
  the TV starts on the input you last used (LG calls this the recent/last input; names vary a little by firmware).
- Optional HDMI-CEC: turn on **SIMPLINK (HDMI-CEC)** on the LG (Settings → General → Devices → External Devices)
  and **HDMI CEC Device Control** on the Fire Stick (Settings → Display & Sounds), so waking the Fire Stick switches
  the TV to it.

## Fire TV's own screensaver

Fire TV's screensaver starts after 5 minutes (as found on this Stick), before the in-app one at 10. To see Cam's TV's
screensaver, raise Fire TV's (Settings → Display & Sounds → Screensaver → Start Time) above the app's, or lower the
app's delay in Home Settings.

## Building

JDK 17 and the Android SDK (build-tools 34.0.0, platforms;android-34) under `%LOCALAPPDATA%`:

```
powershell -ExecutionPolicy Bypass -File build.ps1          # dist\cams-tv.apk
adb connect <fire-stick-ip>:5555
adb install -r dist\cams-tv.apk
```

No Gradle: aapt2 → javac → d8 → `tools/FixAssets.java` (Windows aapt2 asset paths) → zipalign → apksigner, as Free My
TV and Home on Fire build. The signing key is created once in `keystore\` (git-ignored); updates need the same key.

Home on Fire was built with the same script from its source at commit `f629042`, unmodified:
`build.ps1 -Project ..\reference\home-on-fire -Out dist\home-on-fire.apk -KeyName home-on-fire`.
