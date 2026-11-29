# Progress
- [verified] One Google TV device found on LAN (details in private/device-inventory.md). Route: Android TV / Google TV. ADB (5555) closed -> developer options not enabled yet.
- [verified] tools/phonecam server+page written; local smoke test passed: bad/expired/reused pairing rejected, upload w/o session rejected, a stale-epoch frame does NOT satisfy `wait`, fresh one does, shutdown revokes sessions and deletes captures.
- [NOT yet verified] real phone camera over HTTPS; no tunnel tool installed (cloudflared needs download approval).
- Blockers: (1) approve cloudflared download, (2) user enables Developer options + Wireless debugging on TV.
- Next: tunnel + QR, inspect a real frame; then adb pairing; test APK install/uninstall; build home app.
