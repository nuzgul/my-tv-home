# Progress
- [verified] One Google TV device found on LAN (details in private/device-inventory.md). Route: Android TV / Google TV. ADB (5555) closed -> developer options not enabled yet.
- [verified] tools/phonecam server+page written; local smoke test passed: bad/expired/reused pairing rejected, upload w/o session rejected, a stale-epoch frame does NOT satisfy `wait`, fresh one does, shutdown revokes sessions and deletes captures.
- [verified] Laptop webcam watcher works via local page (no tunnel); fresh frame read shows Google TV home (clock 15:35, apps row). Phone camera via Windows connected-camera gave black frames - avoid. Pairing TTL now 30 min.
- ADB authorized and connected (Android 11, 1.7 GB RAM, /data 91% full). Leanback apps inventoried (private/leanback-apps.txt).
- Next: install JDK17-compatible Android build toolchain, build + install/uninstall minimal test APK, then home app. Need user prefs: weather city, timezone, units, app order.
- Next: tunnel + QR, inspect a real frame; then adb pairing; test APK install/uninstall; build home app.
