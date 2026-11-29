package com.myhome.tvhome;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import org.json.JSONArray;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Persistent settings + shared helpers (dock order, background, phone pairing). */
final class Config {
  static final String[] DEFAULT_DOCK = {
    "com.google.android.youtube.tv", "com.netflix.ninja", "net.mbc.shahidTV",
    "com.stremio.one", "com.amazon.amazonvideo.livingroom", "com.android.vending"};
  static final String[] BG_SLUGS = {"dusk", "coast", "forest", "quebec", "city", "tuscany"};
  static final String[] BG_NAMES = {"Mountain Dusk", "Coast", "Misty Forest", "Old Quebec", "City Night", "Tuscan Sunset"};
  static final int MAX_DOCK = 8;
  static final SecureRandom RNG = new SecureRandom();

  static String pin; static long pinExp; static int failures; static long lockUntil;

  static final class App { String pkg, label; App(String p, String l) { pkg = p; label = l; } }

  static SharedPreferences p(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

  static List<String> dock(Context c) {
    try {
      String s = p(c).getString("dock", null);
      if (s != null) { JSONArray a = new JSONArray(s); List<String> l = new ArrayList<>(); for (int i = 0; i < a.length(); i++) l.add(a.getString(i)); return l; }
    } catch (Exception e) { }
    return new ArrayList<>(Arrays.asList(DEFAULT_DOCK));
  }
  static void setDock(Context c, List<String> l) {
    JSONArray a = new JSONArray(); for (String s : l) { if (a.length() < MAX_DOCK) a.put(s); }
    p(c).edit().putString("dock", a.toString()).apply();
  }
  static int bg(Context c) { int i = p(c).getInt("bg", 0); return (i >= 0 && i < BG_SLUGS.length) ? i : 0; }
  static void setBg(Context c, int i) { p(c).edit().putInt("bg", i).apply(); }

  /** Every app that can be opened from a TV launcher (our own app excluded). */
  static List<App> allApps(Context c) {
    PackageManager pm = c.getPackageManager();
    Map<String, App> m = new LinkedHashMap<>();
    Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
    for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
      String pkg = r.activityInfo.packageName;
      if (pkg.equals(c.getPackageName()) || m.containsKey(pkg)) continue;
      m.put(pkg, new App(pkg, String.valueOf(r.loadLabel(pm))));
    }
    return new ArrayList<>(m.values());
  }

  static Intent launchIntent(Context c, String pkg) {
    PackageManager pm = c.getPackageManager();
    Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
    if (i == null) i = pm.getLaunchIntentForPackage(pkg);
    if (i != null) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    return i;
  }

  // ---- phone pairing: 6-digit PIN shown on the TV, exchanged once for a token ----
  static synchronized String newPin() {
    pin = String.format("%06d", RNG.nextInt(1000000)); pinExp = System.currentTimeMillis() + 5 * 60000L; failures = 0; return pin;
  }
  static synchronized String tryPair(Context c, String given) {
    long now = System.currentTimeMillis();
    if (now < lockUntil) return null;
    if (pin != null && now < pinExp && pin.equals(given)) {
      pin = null; byte[] b = new byte[24]; RNG.nextBytes(b);
      StringBuilder sb = new StringBuilder(); for (byte x : b) sb.append(String.format("%02x", x));
      JSONArray a = tokens(c); a.put(sb.toString());
      p(c).edit().putString("tokens", a.toString()).apply();
      return sb.toString();
    }
    if (++failures >= 5) { lockUntil = now + 60000L; failures = 0; }
    return null;
  }
  static JSONArray tokens(Context c) { try { return new JSONArray(p(c).getString("tokens", "[]")); } catch (Exception e) { return new JSONArray(); } }
  static boolean validToken(Context c, String t) {
    if (t == null || t.length() < 20) return false;
    JSONArray a = tokens(c); for (int i = 0; i < a.length(); i++) if (a.optString(i).equals(t)) return true; return false;
  }
  static void revokeAll(Context c) { p(c).edit().remove("tokens").apply(); }
}
