package com.myhome.tvhome;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.os.IBinder;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Tiny LAN HTTP server (port 8090) so a phone can control the home screen. Requires pairing PIN shown on the TV. */
public class ControlService extends Service {
  static final int PORT = 8090;
  volatile boolean run;
  ServerSocket server;

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public int onStartCommand(Intent i, int flags, int id) {
    NotificationManager nm = getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("tvhome", "Phone control", NotificationManager.IMPORTANCE_MIN));
    Notification n = new Notification.Builder(this, "tvhome").setSmallIcon(android.R.drawable.ic_menu_manage).setContentTitle("Phone control is on").build();
    startForeground(1, n);
    if (!run) { run = true; new Thread(new Runnable() { public void run() { serve(); }}).start(); }
    return START_STICKY;
  }

  @Override public void onDestroy() { run = false; try { if (server != null) server.close(); } catch (Exception e) { } super.onDestroy(); }

  void serve() {
    while (run) {
      try {
        if (server == null || server.isClosed()) { server = new ServerSocket(PORT, 16); }
        final Socket s = server.accept();
        new Thread(new Runnable() { public void run() { handle(s); }}).start();
      } catch (Exception e) { try { Thread.sleep(3000); } catch (Exception x) { } server = null; }
    }
  }

  static void send(OutputStream o, int code, String type, byte[] body, String extra) throws Exception {
    String head = "HTTP/1.1 " + code + (code == 200 ? " OK" : " ERR") + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
      + "\r\nConnection: close\r\nX-Content-Type-Options: nosniff\r\n" + (extra == null ? "Cache-Control: no-store\r\n" : extra) + "\r\n";
    o.write(head.getBytes(StandardCharsets.ISO_8859_1)); o.write(body); o.flush();
  }
  static void json(OutputStream o, int code, JSONObject j) throws Exception { send(o, code, "application/json", j.toString().getBytes("UTF-8"), null); }

  void handle(Socket s) {
    try {
      s.setSoTimeout(8000);
      InputStream in = s.getInputStream(); OutputStream out = s.getOutputStream();
      ByteArrayOutputStream hb = new ByteArrayOutputStream(); int st = 0, b;
      while (hb.size() < 16384 && (b = in.read()) >= 0) { hb.write(b); st = (b == '\r' || b == '\n') ? st + 1 : 0; if (st == 4) break; }
      String[] lines = hb.toString("ISO-8859-1").split("\r\n");
      String[] rl = lines[0].split(" "); if (rl.length < 2) { s.close(); return; }
      String method = rl[0], path = rl[1]; int q = path.indexOf('?'); if (q >= 0) path = path.substring(0, q);
      String token = null; int len = 0;
      for (String l : lines) { String ll = l.toLowerCase();
        if (ll.startsWith("x-token:")) token = l.substring(8).trim();
        if (ll.startsWith("content-length:")) len = Integer.parseInt(l.substring(15).trim()); }
      if (len > 65536) { send(out, 413, "text/plain", "too large".getBytes(), null); s.close(); return; }
      byte[] body = new byte[len]; int got = 0; while (got < len) { int r = in.read(body, got, len - got); if (r < 0) break; got += r; }
      JSONObject req = len > 0 ? new JSONObject(new String(body, "UTF-8")) : new JSONObject();
      route(method, path, token, req, out);
    } catch (Exception e) { /* drop bad request */ }
    try { s.close(); } catch (Exception e) { }
  }

  byte[] asset(String name) throws Exception {
    InputStream in = getAssets().open(name); ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n); in.close(); return bo.toByteArray();
  }

  void route(String method, String path, String token, JSONObject req, OutputStream out) throws Exception {
    final Context c = this;
    // ---- public: UI shell, icons, previews (nothing sensitive) ----
    if (method.equals("GET") && path.equals("/")) { send(out, 200, "text/html; charset=utf-8", asset("web/index.html"), "Cache-Control: no-cache\r\n"); return; }
    if (method.equals("GET") && path.equals("/manifest.json")) { send(out, 200, "application/manifest+json", asset("web/manifest.json"), "Cache-Control: no-cache\r\n"); return; }
    if (method.equals("GET") && path.startsWith("/icon/")) { send(out, 200, "image/png", icon(path.substring(6)), "Cache-Control: max-age=3600\r\n"); return; }
    if (method.equals("GET") && path.startsWith("/bg/")) {
      int i = Integer.parseInt(path.substring(4).replace(".jpg", ""));
      BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 6; o.inPreferredConfig = Bitmap.Config.RGB_565;
      Bitmap bm = BitmapFactory.decodeStream(getAssets().open("bg/" + Config.BG_SLUGS[i] + ".jpg"), null, o);
      ByteArrayOutputStream bo = new ByteArrayOutputStream(); bm.compress(Bitmap.CompressFormat.JPEG, 70, bo);
      send(out, 200, "image/jpeg", bo.toByteArray(), "Cache-Control: max-age=3600\r\n"); return;
    }
    if (method.equals("POST") && path.equals("/api/pair")) {
      String t = Config.tryPair(c, req.optString("pin"));
      if (t == null) json(out, 403, new JSONObject().put("error", "wrong or expired PIN")); else json(out, 200, new JSONObject().put("token", t));
      return;
    }
    // ---- everything below needs a paired token ----
    if (!Config.validToken(c, token)) { json(out, 401, new JSONObject().put("error", "not paired")); return; }
    PackageManager pm = getPackageManager();
    if (path.equals("/api/state")) {
      JSONObject j = new JSONObject(); JSONArray apps = new JSONArray();
      for (Config.App a : Config.allApps(c)) apps.put(new JSONObject().put("pkg", a.pkg).put("label", a.label));
      JSONArray dock = new JSONArray(); for (String d : Config.dock(c)) dock.put(d);
      JSONArray names = new JSONArray(); for (String n : Config.BG_NAMES) names.put(n);
      AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
      j.put("apps", apps).put("dock", dock).put("bg", Config.bg(c)).put("bgNames", names).put("maxDock", Config.MAX_DOCK)
       .put("volume", am.getStreamVolume(AudioManager.STREAM_MUSIC)).put("volumeMax", am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
      json(out, 200, j); return;
    }
    if (path.equals("/api/launch")) {
      String pkg = req.optString("pkg"); boolean ok = false;
      for (Config.App a : Config.allApps(c)) if (a.pkg.equals(pkg)) ok = true;
      Intent i = ok ? Config.launchIntent(c, pkg) : null;
      if (i == null) { json(out, 404, new JSONObject().put("error", "app not launchable")); return; }
      startActivity(i); json(out, 200, new JSONObject().put("ok", true)); return;
    }
    if (path.equals("/api/home")) {
      startActivity(new Intent(c, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
      json(out, 200, new JSONObject().put("ok", true)); return;
    }
    if (path.equals("/api/bg")) {
      int i = req.optInt("i", -1); if (i < 0 || i >= Config.BG_SLUGS.length) { json(out, 400, new JSONObject().put("error", "bad index")); return; }
      Config.setBg(c, i); HomeActivity.refresh(); json(out, 200, new JSONObject().put("ok", true)); return;
    }
    if (path.equals("/api/dock")) {
      JSONArray a = req.optJSONArray("dock"); if (a == null) { json(out, 400, new JSONObject().put("error", "bad dock")); return; }
      List<String> valid = new ArrayList<>(); for (Config.App x : Config.allApps(c)) valid.add(x.pkg);
      List<String> l = new ArrayList<>(); for (int i = 0; i < a.length(); i++) { String p = a.getString(i); if ((valid.contains(p) || Config.launchIntent(c, p) != null) && !l.contains(p)) l.add(p); }
      Config.setDock(c, l); HomeActivity.refresh(); json(out, 200, new JSONObject().put("ok", true)); return;
    }
    if (path.equals("/api/volume")) {
      AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE); String d = req.optString("dir");
      if (d.equals("up")) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
      else if (d.equals("down")) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
      else if (d.equals("mute")) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI);
      json(out, 200, new JSONObject().put("volume", am.getStreamVolume(AudioManager.STREAM_MUSIC))); return;
    }
    json(out, 404, new JSONObject().put("error", "unknown route"));
  }

  byte[] icon(String pkg) throws Exception {
    PackageManager pm = getPackageManager(); Drawable d = null; boolean banner = true;
    try { d = pm.getApplicationBanner(pkg); if (d == null) { d = pm.getApplicationIcon(pkg); banner = false; } } catch (Exception e) { }
    Bitmap bm = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888);
    if (d != null) { Canvas cv = new Canvas(bm); if (banner) d.setBounds(0, 0, 160, 90); else d.setBounds(35, 0, 125, 90); d.draw(cv); }
    ByteArrayOutputStream bo = new ByteArrayOutputStream(); bm.compress(Bitmap.CompressFormat.PNG, 100, bo); return bo.toByteArray();
  }
}
