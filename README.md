# Cam's TV for Fire TV

Cam's TV home screen for the Fire TV Stick 4K Plus (AFTMA08C15, Fire OS 8.1.8.5), ported from the webOS app in
`..\Cams-TV` (left unchanged). A regular Android TV app: Amazon's launcher stays the system home screen, and
[Home on Fire](https://github.com/toolicious/home-on-fire) redirects the remote's Home button to it.

## What's in it

- Main screen: a minimal, Apple-inspired layout in espresso brown, cream and champagne, with clock, date and Aberdeen weather (Open-Meteo, every 15 min). A subtle home-server status opens the dashboard; Now Playing reopens the last app you used. Down → apps; Up / Back → main screen.
- Apps shown below the main screen: favourites are stored on this Fire TV and can be added or removed from each app card in All Apps. Only installed, enabled and launchable apps appear. NordVPN, SmartTube, Cinema HQ and Apple Music are included when present; Cinema HQ is discovered by its installed app label. Nothing is installed or removed by Cam's TV.
- Wi-Fi QR: opens a fixed QR for the saved network immediately. The code is generated on the TV with bundled qrcodejs; network fields are not editable in the app, and nothing is sent to a server. Anyone who scans the code can join the network.
- Cams Server: read-only Glances API at http://192.168.0.17:61208, refreshed every 10 seconds. It reads CPU, memory, root storage, uptime, system identity and container statuses with GET requests; it does not query the process list or make changes. The page has a manual refresh, last successful update time and a clear offline or authentication message. Cleartext traffic is allowed only to this server IP. Live access still needs verification on the Fire Stick.
- Screensaver: after the idle delay (10 min by default), the screen shows only a bouncing CAM'S TV wordmark on the same espresso/champagne palette; no clock, weather or help text. An original local jazz/chill-house loop starts automatically and can be muted or disabled in Home Settings.
- Remote: D-pad moves focus; OK activates, toggles a checkbox, steps through a dropdown, or opens the keyboard on a
  text field; Back closes a panel or returns to the main screen; Menu opens Home Settings.
- Fire TV Settings: the home-screen shortcut opens the device settings using the standard Android settings intent.

Fonts (DM Sans, Manrope; SIL OFL), the QR library and the audio loop are bundled. Network access is used for Open-Meteo weather and read-only Glances data on the LAN.

## Permissions

- Cam's TV: `INTERNET` only.
- Home on Fire: its accessibility service is enabled through `settings put secure enabled_accessibility_services`
  over ADB. `WRITE_SECURE_SETTINGS` is declared in its manifest but **not granted**; `READ_LOGS` is not requested.
  Its only grant is the normal `RECEIVE_BOOT_COMPLETED` (launch on boot).

## Getting back to Amazon Home

- Hold Home on the remote: from Cam's TV it goes to Amazon Home; hold it again on Amazon Home to come back.
- Home on Fire's double-press escape is switched off: a double press left the screen black once (cause not
  confirmed), so each Home press simply returns to Cam's TV.
- To turn the redirect off: open Home on Fire (Your Apps, or hold Menu) and switch off *Replace Home button*.
- To remove it completely, turn off *Replace Home button* first, then uninstall Home on Fire from Fire TV
  Settings → Applications → Manage Installed Applications. Amazon's launcher remains enabled.

## LG C5: starting on the Fire TV input

Cam's TV can't select HDMI inputs. To have the TV come up on the Fire Stick's input:

- On the LG: Settings → General → System → Additional Settings → Home Settings → turn **Home Auto Launch** off, so
  the TV starts on the input you last used (LG calls this the recent/last input; names vary a little by firmware).
- Optional HDMI-CEC: turn on **SIMPLINK (HDMI-CEC)** on the LG (Settings → General → Devices → External Devices)
  and **HDMI CEC Device Control** on the Fire Stick (Settings → Display & Sounds), so waking the Fire Stick switches
  the TV to it.

## Fire TV's own screensaver

- [ ] Set Fire TV Screensaver → Start Time → Never, so Amazon screensaver does not cover the app. Cam's TV still starts its own screensaver after the app idle delay.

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
