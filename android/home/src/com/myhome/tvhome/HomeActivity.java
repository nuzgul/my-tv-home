package com.myhome.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Calm, lightweight TV home. Plain Views, no blur (device has ~1.7 GB RAM). */
public class HomeActivity extends Activity {
  // Verified on this TV via ADB (private/leanback-apps.txt). Order = dock order. Missing apps are hidden.
  static final String[] DOCK = {
    "com.google.android.youtube.tv", "com.netflix.ninja", "net.mbc.shahidTV",
    "com.stremio.one", "com.amazon.amazonvideo.livingroom", "com.android.vending", "com.android.tv.settings"};
  static final String CITY = "Tunis";
  static final double LAT = 36.8065, LON = 10.1815;
  static final String TZ = "Africa/Tunis";
  static final int[][] BG = {
    {0xFF0B1B2E, 0xFF23406B, 0xFFE59A6B}, {0xFF06232B, 0xFF0F5A66, 0xFF8FD3C9},
    {0xFF101820, 0xFF2B3A2F, 0xFF9DB08A}, {0xFF14141C, 0xFF2D2F3F, 0xFF70758C},
    {0xFF1B0F1A, 0xFF5A2A3A, 0xFFF0B27A}, {0xFF0A1022, 0xFF2A2060, 0xFF6FB6E8}};
  static final String[] BG_NAMES = {"Dusk", "Coast", "Forest", "Slate", "Ember", "Aurora"};
  static final int UI = View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
      | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;

  Handler h = new Handler(Looper.getMainLooper());
  SharedPreferences prefs;
  float dp;
  View bgView;
  TextView clock, date, wNow, wCond, wCity, wStatus;
  LinearLayout forecast, dock;
  FrameLayout root, overlay;
  View opener;
  SimpleDateFormat timeF, dateF;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = getSharedPreferences("home", MODE_PRIVATE);
    dp = getResources().getDisplayMetrics().density;
    TimeZone tz = TimeZone.getTimeZone(TZ);
    timeF = new SimpleDateFormat("HH:mm", Locale.ENGLISH); timeF.setTimeZone(tz);
    dateF = new SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH); dateF.setTimeZone(tz);
    getWindow().getDecorView().setSystemUiVisibility(UI);
    build();
    applyBackground();
    showWeatherFromCache();
  }

  int px(float v) { return Math.round(v * dp); }

  TextView tv(float sp, int color, boolean bold) {
    TextView t = new TextView(this); t.setTextSize(sp); t.setTextColor(color);
    t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.create("sans-serif-light", Typeface.NORMAL));
    t.setShadowLayer(px(2), 0, px(1), 0x66000000); return t;
  }

  GradientDrawable glass(int fill, float radius, int stroke) {
    GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(px(radius)); g.setStroke(px(1), stroke); return g;
  }

  void build() {
    root = new FrameLayout(this);
    bgView = new View(this); root.addView(bgView, new FrameLayout.LayoutParams(-1, -1));
    View scrim = new View(this);
    scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x22000000, 0x00000000, 0x88000000}));
    root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

    LinearLayout left = new LinearLayout(this); left.setOrientation(LinearLayout.VERTICAL);
    clock = tv(84, Color.WHITE, false); date = tv(22, 0xCCFFFFFF, false);
    left.addView(clock); left.addView(date);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START); lp.setMargins(px(56), px(40), 0, 0);
    root.addView(left, lp);

    LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(glass(0x33FFFFFF, 20, 0x44FFFFFF)); card.setPadding(px(24), px(16), px(24), px(16));
    wCity = tv(16, 0xCCFFFFFF, false); wNow = tv(44, Color.WHITE, false); wCond = tv(18, 0xDDFFFFFF, false);
    forecast = new LinearLayout(this); forecast.setOrientation(LinearLayout.HORIZONTAL);
    wStatus = tv(12, 0x99FFFFFF, false);
    card.addView(wCity); card.addView(wNow); card.addView(wCond); card.addView(forecast); card.addView(wStatus);
    FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(px(300), -2, Gravity.TOP | Gravity.END); cp.setMargins(0, px(36), px(56), 0);
    root.addView(card, cp);

    LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
    panel.setBackground(glass(0x33FFFFFF, 28, 0x44FFFFFF)); panel.setPadding(px(20), px(16), px(20), px(14));
    dock = new LinearLayout(this); dock.setOrientation(LinearLayout.HORIZONTAL); dock.setGravity(Gravity.CENTER_VERTICAL);
    panel.addView(dock);
    FrameLayout.LayoutParams dpp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); dpp.bottomMargin = px(44);
    root.addView(panel, dpp);
    buildDock();

    overlay = new FrameLayout(this); overlay.setVisibility(View.GONE); overlay.setBackgroundColor(0xCC000000);
    root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
    setContentView(root);
  }

  View tile(Drawable icon, String label, final Runnable onClick) {
    LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setGravity(Gravity.CENTER_HORIZONTAL);
    t.setFocusable(true); t.setClickable(true); t.setPadding(px(8), px(8), px(8), px(6));
    ImageView iv = new ImageView(this); iv.setImageDrawable(icon); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
    t.addView(iv, new LinearLayout.LayoutParams(px(100), px(57)));
    TextView l = tv(12, Color.WHITE, false); l.setText(label); l.setSingleLine(true); l.setEllipsize(android.text.TextUtils.TruncateAt.END); l.setGravity(Gravity.CENTER);
    t.addView(l, new LinearLayout.LayoutParams(px(100), -2));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMargins(px(5), 0, px(5), 0); t.setLayoutParams(lp);
    t.setBackground(glass(0x00000000, 14, 0x00000000));
    t.setOnFocusChangeListener(new View.OnFocusChangeListener() { public void onFocusChange(View v, boolean f) {
      v.animate().scaleX(f ? 1.1f : 1f).scaleY(f ? 1.1f : 1f).setDuration(120).start();
      v.setBackground(f ? glass(0x55FFFFFF, 14, 0xFFFFFFFF) : glass(0x00000000, 14, 0x00000000)); }});
    t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { opener = v; onClick.run(); }});
    return t;
  }

  void buildDock() {
    dock.removeAllViews();
    PackageManager pm = getPackageManager();
    for (String pkg : DOCK) {
      Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
      if (i == null) i = pm.getLaunchIntentForPackage(pkg);
      if (i == null) continue;
      final Intent launch = i; launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      Drawable ic = null; String label = pkg;
      try {
        ic = pm.getApplicationBanner(pkg); if (ic == null) ic = pm.getApplicationIcon(pkg);
        label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
      } catch (Exception e) { }
      dock.addView(tile(ic, label, new Runnable() { public void run() {
        try { startActivity(launch); } catch (Exception e) { wStatus.setText("Could not open app"); } }}));
    }
    GradientDrawable sw = new GradientDrawable(GradientDrawable.Orientation.TL_BR, BG[prefs.getInt("bg", 0)]); sw.setCornerRadius(px(10));
    dock.addView(tile(sw, "Backgrounds", new Runnable() { public void run() { openBackgrounds(); }}));
    if (dock.getChildCount() > 0) dock.getChildAt(0).requestFocus();
  }

  void openBackgrounds() {
    overlay.removeAllViews(); overlay.setVisibility(View.VISIBLE);
    LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER);
    for (int n = 0; n < BG.length; n++) {
      final int idx = n;
      GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, BG[n]); g.setCornerRadius(px(10));
      row.addView(tile(g, BG_NAMES[n], new Runnable() { public void run() { prefs.edit().putInt("bg", idx).apply(); applyBackground(); }}));
    }
    overlay.addView(row, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    TextView hint = tv(16, 0xCCFFFFFF, false); hint.setText("Choose a background  -  Back to close");
    FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER); hp.topMargin = px(-120); overlay.addView(hint, hp);
    row.getChildAt(prefs.getInt("bg", 0)).requestFocus();
  }

  void closeOverlay() {
    overlay.setVisibility(View.GONE); overlay.removeAllViews(); buildDock();
    if (dock.getChildCount() > 0) dock.getChildAt(dock.getChildCount() - 1).requestFocus(); // the Backgrounds tile (opener)
  }

  @Override public boolean onKeyDown(int k, KeyEvent e) {
    if (k == KeyEvent.KEYCODE_BACK) { if (overlay.getVisibility() == View.VISIBLE) closeOverlay(); return true; }
    return super.onKeyDown(k, e);
  }

  void applyBackground() { bgView.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, BG[prefs.getInt("bg", 0)])); }

  final Runnable tick = new Runnable() { public void run() { Date d = new Date(); clock.setText(timeF.format(d)); date.setText(dateF.format(d)); h.postDelayed(this, 10000); }};
  final Runnable refresh = new Runnable() { public void run() { fetchWeather(); h.postDelayed(this, 30 * 60 * 1000L); }};

  @Override protected void onResume() { super.onResume(); h.post(tick); h.postDelayed(refresh, 1500); getWindow().getDecorView().setSystemUiVisibility(UI); }
  @Override protected void onPause() { super.onPause(); h.removeCallbacksAndMessages(null); }

  void fetchWeather() {
    new Thread(new Runnable() { public void run() {
      try {
        URL u = new URL("https://api.open-meteo.com/v1/forecast?latitude=" + LAT + "&longitude=" + LON
          + "&current=temperature_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=Africa%2FTunis&forecast_days=4");
        HttpURLConnection c = (HttpURLConnection) u.openConnection(); c.setConnectTimeout(8000); c.setReadTimeout(8000);
        InputStream in = c.getInputStream(); ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] buf = new byte[4096]; int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        String body = bo.toString("UTF-8"); new JSONObject(body);
        prefs.edit().putString("wx", body).putLong("wxAt", System.currentTimeMillis()).apply();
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
    String body = prefs.getString("wx", null);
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
      long age = (System.currentTimeMillis() - prefs.getLong("wxAt", 0)) / 60000;
      wStatus.setText(age > 90 ? "Offline - updated " + (age / 60) + " h ago" : "Updated " + age + " min ago");
    } catch (Exception e) { wStatus.setText("Weather data unreadable"); }
  }
}
