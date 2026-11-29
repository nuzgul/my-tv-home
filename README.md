# my-tv-home

Lightweight custom home screen for a Google TV (Android 11, ~1.7 GB RAM). Plain Android Views, no blur, ~25 KB APK.
Shows clock/date (Africa/Tunis, English), Tunis weather (Open-Meteo, cached), a dock of installed streaming apps, and selectable backgrounds.

## Layout
- `android/home` - the home app (`com.myhome.tvhome`); `android/testapp` - minimal install/uninstall test app
- `android/scripts/build.sh` - build without Gradle (needs Android SDK build-tools 34 + platform 30 in `C:\tvsdk`, JDK 17)
- `tools/phonecam` - temporary private camera watcher (loopback only; pairing secret single-use, sessions scoped)
- `tools/shot.py` - TV screenshot over ADB (second feedback channel)
- `private/` - git-ignored: inventory, keystore, APKs, screenshots

## Install / update
1. TV: Settings > System > About > tap Build 7x; Developer options > USB debugging + Wireless debugging. Accept the RSA prompt.
2. `adb connect <tv-ip>:5555`
3. `bash android/scripts/build.sh android/home private/home.apk` (creates `private/release.jks` on first run; KEEP it for updates)
4. `adb install -r private/home.apk` then `adb shell am start -n com.myhome.tvhome/.HomeActivity`
Open it later from the TV's Apps row ("My TV Home").

## Phone control
- TV: dock > "Phone control" shows `http://<tv-ip>:8090` and a one-time 6-digit code (5 min). Phone (same Wi-Fi) opens the address, enters the code, and can: open any app, reorder/add/remove dock apps (max 8), pick backgrounds, change volume, bring the home screen back. "Sign out all phones" revokes every token.
- One-time setup so phones can open apps while another app is on screen: `adb shell appops set com.myhome.tvhome SYSTEM_ALERT_WINDOW allow`.
- The service runs as a foreground service and restarts after boot. It speaks plain HTTP on your LAN; control needs a paired token.
- Standby: the TV drops off Wi-Fi completely (tested: all ports closed, ADB offline), so a phone cannot wake it. Use the remote or the Google TV phone app. The service came back by itself after waking.

## Customize
- Dock: hold OK on an app (TV) or use the phone page. Default dock list: `Config.DEFAULT_DOCK`. City/units: `CITY/LAT/LON` in `HomeActivity.java`.
- Backgrounds: `python tools/fetch_backgrounds.py` (CC0 only, writes `android/home/assets/bg` and `CREDITS.md`); names in `Config.BG_NAMES`.

## Default Home (tested: not honored on this TV)
`adb shell cmd package set-home-activity com.myhome.tvhome/.HomeActivity` reported Success but the Home key still opened Google TV's launcher, so the HOME filter was removed from the manifest. Stock launcher untouched. If you try it yourself, undo with
`adb shell cmd package set-home-activity com.google.android.apps.tv.launcherx/.home.HomeActivity`.

## Rollback
- Stock home was never replaced; press Home on the remote to get the stock launcher.
- Remove: `adb uninstall com.myhome.tvhome`. Revoke debugging: Developer options > Revoke USB debugging authorizations, then turn debugging off.

## Not done / limits
- Prime Video is installed but exposes no launcher intent, so it is hidden.
- Reboot tested (app stays installed, TV boots to stock home). Smart lights not built.
- Phone page tested through its API from a PC, not yet on a physical phone.
