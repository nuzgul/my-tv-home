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

## Customize
- Dock apps/order: `DOCK` in `HomeActivity.java` (apps not installed are hidden). City/units: `CITY/LAT/LON`. Backgrounds: Backgrounds tile on the dock (gradients in `BG`).

## Rollback
- Stock home was never replaced; press Home on the remote to get the stock launcher.
- Remove: `adb uninstall com.myhome.tvhome`. Revoke debugging: Developer options > Revoke USB debugging authorizations, then turn debugging off.

## Not done / limits
- Not set as default Home; reorder/hide UI, real photo backgrounds (need vetted licenses), smart lights, phone PWA are not built.
- Prime Video is installed but exposes no launcher intent, so it is hidden.
- Reboot tested: app stays installed, TV boots to stock home (we are not default Home). Standby wake not tested.
