package com.myhome.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Calm, lightweight TV home. Plain Views, no blur (device has ~1.7 GB RAM). */
public class HomeActivity extends Activity {
  static final String CITY = "Tunis";
  static final double LAT = 36.8065, LON = 10.1815;
  static final String TZ = "Africa/Tunis";
  static final int UI = View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
      | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
  static volatile HomeActivity live;

  Handler h = new Handler(Looper.getMainLooper());
  float dp;
  ImageView bgView;
  TextView clock, date, wNow, wCond, wCity, wStatus;
  LinearLayout forecast, dock;
  FrameLayout root, overlay;
  View pillBg, pillPhone, focusAfterClose;
  SimpleDateFormat timeF, dateF;

  /** Called by ControlService after a phone change. */
  static void refresh() {
    final HomeActivity a = live;
    if (a != null) a.h.post(new Runnable() { public void run() { a.applyBackground(); a.buildDock(); }});
  }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    dp = getResources().getDisplayMetrics().density;
    TimeZone tz = TimeZone.getTimeZone(TZ);
    timeF = new SimpleDateFormat("HH:mm", Locale.ENGLISH); timeF.setTimeZone(tz);
    dateF = new SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH); dateF.setTimeZone(tz);
    getWindow().getDecorView().setSystemUiVisibility(UI);
    build();
    applyBackground();
    showWeatherFromCache();
    try { startForegroundService(new Intent(this, ControlService.class)); } catch (Exception e) { }
  }

  @Override protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    if (overlay.getVisibility() == View.VISIBLE) closeOverlay();
    if (dock.getChildCount() > 0) dock.getChildAt(0).requestFocus();
  }

  int px(float v) { return Math.round(v * dp); }

  TextView tv(float sp, int color, boolean bold) {
    TextView t = new TextView(this); t.setTextSize(sp); t.setTextColor(color);
    t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.create("sans-serif-light", Typeface.NORMAL));
    t.setShadowLayer(px(3), 0, px(1), 0x99000000); return t;
  }

  GradientDrawable glass(int fill, float radius, int stroke) {
    GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(px(radius)); g.setStroke(px(1), stroke); return g;
  }

  void build() {
    root = new FrameLayout(this);
    root.setBackgroundColor(0xFF0B1B2E);
    bgView = new ImageView(this); bgView.setScaleType(ImageView.ScaleType.CENTER_CROP);
    root.addView(bgView, new FrameLayout.LayoutParams(-1, -1));
    View scrim = new View(this);
    scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x66000000, 0x11000000, 0x00000000, 0xAA000000}));
    root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

    LinearLayout left = new LinearLayout(this); left.setOrientation(LinearLayout.VERTICAL);
    clock = tv(84, Color.WHITE, false); date = tv(22, 0xEEFFFFFF, false);
    left.addView(clock); left.addView(date);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START); lp.setMargins(px(56), px(40), 0, 0);
    root.addView(left, lp);

    LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(glass(0x99101820, 20, 0x44FFFFFF)); card.setPadding(px(24), px(16), px(24), px(16));
    wCity = tv(16, 0xCCFFFFFF, false); wNow = tv(44, Color.WHITE, false); wCond = tv(18, 0xDDFFFFFF, false);
    forecast = new LinearLayout(this); forecast.setOrientation(LinearLayout.HORIZONTAL);
    wStatus = tv(12, 0x99FFFFFF, false);
    card.addView(wCity); card.addView(wNow); card.addView(wCond); card.addView(forecast); card.addView(wStatus);
    FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(px(300), -2, Gravity.TOP | Gravity.END); cp.setMargins(0, px(36), px(56), 0);
    root.addView(card, cp);

    // utility pills above the dock
    LinearLayout pills = new LinearLayout(this); pills.setOrientation(LinearLayout.HORIZONTAL); pills.setGravity(Gravity.CENTER_VERTICAL);
    TextView hint = tv(13, 0xDDFFFFFF, false); hint.setText("Hold OK on an app to move or remove it"); hint.setBackground(glass(0x99101820, 16, 0x00000000)); hint.setPadding(px(14), px(6), px(14), px(6));
    pills.addView(hint, new LinearLayout.LayoutParams(-2, -2));
    pillPhone = pill("Phone control", new Runnable() { public void run() { openPhone(); }});
    pillBg = pill("Backgrounds", new Runnable() { public void run() { openBackgrounds(); }});
    pills.addView(pillPhone); pills.addView(pillBg);
    FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); pp.bottomMargin = px(196);
    root.addView(pills, pp);

    LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
    panel.setBackground(glass(0x99101820, 28, 0x44FFFFFF)); panel.setPadding(px(16), px(14), px(16), px(12));
    dock = new LinearLayout(this); dock.setOrientation(LinearLayout.HORIZONTAL); dock.setGravity(Gravity.CENTER_VERTICAL);
    panel.addView(dock);
    FrameLayout.LayoutParams dpp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); dpp.bottomMargin = px(36);
    root.addView(panel, dpp);
    buildDock();

    overlay = new FrameLayout(this); overlay.setVisibility(View.GONE); overlay.setBackgroundColor(0xDD000000);
    root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
    setContentView(root);
  }

  TextView pill(String label, final Runnable r) {
    final TextView t = tv(15, Color.WHITE, false); t.setText(label); t.setFocusable(true); t.setClickable(true);
    t.setPadding(px(18), px(8), px(18), px(8)); t.setBackground(glass(0x99101820, 20, 0x55FFFFFF));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMargins(px(6), 0, px(6), 0); t.setLayoutParams(lp);
    t.setOnFocusChangeListener(new View.OnFocusChangeListener() { public void onFocusChange(View v, boolean f) {
      v.setBackground(f ? glass(0xAAFFFFFF, 20, 0xFFFFFFFF) : glass(0x99101820, 20, 0x55FFFFFF)); t.setTextColor(f ? 0xFF101820 : Color.WHITE); }});
    t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { focusAfterClose = v; r.run(); }});
    return t;
  }

  View tile(Drawable icon, String label, final Runnable onClick) {
    LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setGravity(Gravity.CENTER_HORIZONTAL);
    t.setFocusable(true); t.setClickable(true); t.setPadding(px(7), px(7), px(7), px(5));
    ImageView iv = new ImageView(this); iv.setImageDrawable(icon); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
    t.addView(iv, new LinearLayout.LayoutParams(px(92), px(52)));
    TextView l = tv(12, Color.WHITE, false); l.setText(label); l.setSingleLine(true); l.setEllipsize(TextUtils.TruncateAt.END); l.setGravity(Gravity.CENTER);
    t.addView(l, new LinearLayout.LayoutParams(px(92), -2));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMargins(px(3), 0, px(3), 0); t.setLayoutParams(lp);
    t.setBackground(glass(0x00000000, 14, 0x00000000));
    t.setOnFocusChangeListener(new View.OnFocusChangeListener() { public void onFocusChange(View v, boolean f) {
      v.animate().scaleX(f ? 1.1f : 1f).scaleY(f ? 1.1f : 1f).setDuration(120).start();
      v.setBackground(f ? glass(0x55FFFFFF, 14, 0xFFFFFFFF) : glass(0x00000000, 14, 0x00000000)); }});
    t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { focusAfterClose = v; onClick.run(); }});
    return t;
  }

  void buildDock() {
    boolean hadFocus = dock.hasFocus();
    dock.removeAllViews();
    PackageManager pm = getPackageManager();
    for (final String pkg : Config.dock(this)) {
      if (dock.getChildCount() >= Config.MAX_DOCK) break;
      final Intent launch = Config.launchIntent(this, pkg);
      if (launch == null) continue; // not installed / not launchable: hidden, never faked
      Drawable ic = null; String label = pkg;
      try {
        ic = pm.getApplicationBanner(pkg); if (ic == null) ic = pm.getApplicationIcon(pkg);
        label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
      } catch (Exception e) { }
      View t = tile(ic, label, new Runnable() { public void run() {
        try { startActivity(launch); } catch (Exception e) { wStatus.setText("Could not open app"); } }});
      t.setTag(pkg);
      t.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { openEdit(v); return true; }});
      dock.addView(t);
    }
    if (hadFocus && dock.getChildCount() > 0) dock.getChildAt(0).requestFocus();
    else if (!root.hasFocus() && dock.getChildCount() > 0) dock.getChildAt(0).requestFocus();
  }

  // ---- overlays (all restore focus to their opener on close) ----
  void showOverlay() { overlay.removeAllViews(); overlay.setVisibility(View.VISIBLE); }

  void openBackgrounds() {
    showOverlay();
    LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER);
    for (int n = 0; n < Config.BG_SLUGS.length; n++) {
      final int idx = n;
      Bitmap bm = loadBg(n, 8);
      row.addView(tile(bm == null ? null : new BitmapDrawable(getResources(), bm), Config.BG_NAMES[n], new Runnable() { public void run() { Config.setBg(HomeActivity.this, idx); applyBackground(); }}));
    }
    overlay.addView(row, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    TextView hint = tv(16, 0xCCFFFFFF, false); hint.setText("Choose a background  -  Back to close");
    FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER); hp.topMargin = px(-110); overlay.addView(hint, hp);
    row.getChildAt(Config.bg(this)).requestFocus();
  }

  void openPhone() {
    showOverlay();
    LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL);
    TextView a = tv(18, 0xCCFFFFFF, false); a.setText("On your phone (same Wi-Fi), open");
    TextView u = tv(34, Color.WHITE, false); u.setText("http://" + ip() + ":" + ControlService.PORT);
    TextView b = tv(18, 0xCCFFFFFF, false); b.setText("and enter this code (valid 5 minutes, one use)"); b.setPadding(0, px(18), 0, 0);
    TextView p = tv(72, Color.WHITE, false); p.setText(Config.newPin()); p.setLetterSpacing(0.15f);
    TextView c = tv(14, 0x99FFFFFF, false); c.setText("Paired phones can open apps, edit the dock, change backgrounds and set volume.  Back to close."); c.setPadding(0, px(18), 0, 0);
    col.addView(a); col.addView(u); col.addView(b); col.addView(p); col.addView(c);
    overlay.addView(col, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    TextView reset = pill("Sign out all phones", new Runnable() { public void run() { Config.revokeAll(HomeActivity.this); closeOverlay(); }});
    FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); rp.bottomMargin = px(60);
    overlay.addView(reset, rp); reset.requestFocus();
  }

  void openEdit(final View tile) {
    final String pkg = (String) tile.getTag(); focusAfterClose = tile;
    showOverlay();
    LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL);
    TextView t = tv(20, Color.WHITE, false); t.setText("Edit dock"); t.setPadding(0, 0, 0, px(14)); col.addView(t);
    col.addView(menuBtn("Move left", new Runnable() { public void run() { moveInDock(pkg, -1); }}));
    col.addView(menuBtn("Move right", new Runnable() { public void run() { moveInDock(pkg, 1); }}));
    col.addView(menuBtn("Remove from dock", new Runnable() { public void run() { moveInDock(pkg, 0); }}));
    col.addView(menuBtn("Cancel", new Runnable() { public void run() { closeOverlay(); }}));
    overlay.addView(col, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    col.getChildAt(1).requestFocus();
  }

  TextView menuBtn(String s, final Runnable r) {
    TextView b = pill(s, r); b.setGravity(Gravity.CENTER);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(260), -2); lp.setMargins(0, px(5), 0, px(5)); b.setLayoutParams(lp); return b;
  }

  void moveInDock(String pkg, int dir) {
    List<String> shown = new ArrayList<>();
    for (int i = 0; i < dock.getChildCount(); i++) shown.add((String) dock.getChildAt(i).getTag());
    int i = shown.indexOf(pkg); int target = i;
    if (i >= 0) {
      if (dir == 0) { shown.remove(i); target = Math.max(0, Math.min(i, shown.size() - 1)); }
      else { int j = i + dir; if (j >= 0 && j < shown.size()) { Collections.swap(shown, i, j); target = j; } }
    }
    Config.setDock(this, shown);
    overlay.setVisibility(View.GONE); overlay.removeAllViews(); buildDock();
    if (dock.getChildCount() > 0) dock.getChildAt(Math.max(0, Math.min(target, dock.getChildCount() - 1))).requestFocus(); else pillBg.requestFocus();
  }

  void closeOverlay() {
    overlay.setVisibility(View.GONE); overlay.removeAllViews();
    if (focusAfterClose != null && focusAfterClose.getParent() != null) focusAfterClose.requestFocus();
    else if (dock.getChildCount() > 0) dock.getChildAt(0).requestFocus();
  }

  @Override public boolean onKeyDown(int k, KeyEvent e) {
    if (k == KeyEvent.KEYCODE_BACK) { if (overlay.getVisibility() == View.VISIBLE) closeOverlay(); return true; }
    return super.onKeyDown(k, e);
  }

  static String ip() {
    try { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
      for (InetAddress a : Collections.list(n.getInetAddresses())) if (!a.isLoopbackAddress() && a instanceof Inet4Address) return a.getHostAddress();
    } catch (Exception e) { }
    return "?";
  }

  Bitmap loadBg(int i, int sample) {
    try {
      InputStream in = getAssets().open("bg/" + Config.BG_SLUGS[i] + ".jpg");
      BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = sample; o.inPreferredConfig = Bitmap.Config.RGB_565;
      Bitmap b = BitmapFactory.decodeStream(in, null, o); in.close(); return b;
    } catch (Exception e) { return null; }
  }

  void applyBackground() { Bitmap b = loadBg(Config.bg(this), 1); if (b != null) bgView.setImageBitmap(b); }

  final Runnable tick = new Runnable() { public void run() { Date d = new Date(); clock.setText(timeF.format(d)); date.setText(dateF.format(d)); h.postDelayed(this, 10000); }};
  final Runnable refreshWx = new Runnable() { public void run() { fetchWeather(); h.postDelayed(this, 30 * 60 * 1000L); }};

  @Override protected void onResume() { super.onResume(); live = this; h.post(tick); h.postDelayed(refreshWx, 1500); getWindow().getDecorView().setSystemUiVisibility(UI); }
  @Override protected void onPause() { super.onPause(); live = null; h.removeCallbacksAndMessages(null); }

  void fetchWeather() {
    new Thread(new Runnable() { public void run() {
      try {
        URL u = new URL("https://api.open-meteo.com/v1/forecast?latitude=" + LAT + "&longitude=" + LON
          + "&current=temperature_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=Africa%2FTunis&forecast_days=4");
        HttpURLConnection c = (HttpURLConnection) u.openConnection(); c.setConnectTimeout(8000); c.setReadTimeout(8000);
        InputStream in = c.getInputStream(); ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] buf = new byte[4096]; int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        String body = bo.toString("UTF-8"); new JSONObject(body);
        Config.p(HomeActivity.this).edit().putString("wx", body).putLong("wxAt", System.currentTimeMillis()).apply();
      } catch (Exception e) { }
      h.post(new Runnable() { public void run() { showWeatherFromCache(); }});
    }}).start();
  }

  static String cond(int c) {
    if (c == 0) return "Clear"; if (c <= 2) return "Partly cloudy"; if (c == 3) return "Overcast"; if (c <= 48) return "Fog";
    if (c <= 57) return "Drizzle"; if (c <= 67) return "Rain"; if (c <= 77) return "Snow"; if (c <= 82) return "Showers";
    if (c <= 86) return "Snow showers"; return "Thunderstorm";
  }

  void showWeatherFromCache() {
    wCity.setText(CITY.toUpperCase(Locale.ENGLISH)); forecast.removeAllViews();
    String body = Config.p(this).getString("wx", null);
    if (body == null) { wNow.setText("--"); wCond.setText(""); wStatus.setText("Weather unavailable (offline)"); return; }
    try {
      JSONObject j = new JSONObject(body), cur = j.getJSONObject("current"), d = j.getJSONObject("daily");
      wNow.setText(Math.round(cur.getDouble("temperature_2m")) + "°C"); wCond.setText(cond(cur.getInt("weather_code")));
      JSONArray days = d.getJSONArray("time"), mx = d.getJSONArray("temperature_2m_max"), mn = d.getJSONArray("temperature_2m_min"), wc = d.getJSONArray("weather_code");
      SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH), out = new SimpleDateFormat("EEE", Locale.ENGLISH);
      for (int i = 1; i < days.length() && i <= 3; i++) {
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView a = tv(13, 0xCCFFFFFF, false), b2 = tv(15, Color.WHITE, false), c2 = tv(11, 0xAAFFFFFF, false);
        a.setText(out.format(in.parse(days.getString(i))));
        b2.setText(Math.round(mx.getDouble(i)) + "° / " + Math.round(mn.getDouble(i)) + "°"); c2.setText(cond(wc.getInt(i)));
        col.addView(a); col.addView(b2); col.addView(c2);
        forecast.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
      }
      long age = (System.currentTimeMillis() - Config.p(this).getLong("wxAt", 0)) / 60000;
      wStatus.setText(age > 90 ? "Offline - updated " + (age / 60) + " h ago" : "Updated " + age + " min ago");
    } catch (Exception e) { wStatus.setText("Weather data unreadable"); }
  }
}
