package com.kyozx.portalhome;

import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageInstaller;
import java.io.*;
import java.net.*;
import org.json.*;

/** The launcher's own update, from its GitHub releases. It goes online when the player presses the button, and once a day
 *  while the home screen is open, which the player can turn off; that only asks, nothing is downloaded by itself.
 *  Android asks before it installs and refuses a package that is not signed with the same key. */
final class Updater {
  private static final String LATEST = "https://api.github.com/repos/kyozxx/Portal-Launcher/releases/latest", DONE = "com.kyozx.portalhome.INSTALLED";
  private final Home home;
  private String url, found;
  private boolean busy;
  String label = start();
  Updater(Home h) { home = h; }
  /** A build under another name has its own code: the original's releases would undo it. */
  private boolean original() { return home.getPackageName().equals("com.kyozx.portalhome"); }

  private static String start() { return Home.say("Kiểm tra cập nhật", "Check for updates"); }
  void reset() {
    if (!original()) { label = Home.say("Bản riêng, không tự cập nhật", "A build of your own, without updates"); return; }
    if (busy) return;
    if (url == null && waiting() != null) { url = kept().getString("url", null); found = waiting(); }
    label = url == null ? start() : Home.say("Cập nhật lên bản ", "Update to ") + found;
  }

  private static final long DAY = 24 * 3600_000L;
  private SharedPreferences kept() { return home.getSharedPreferences("updates", 0); }
  boolean daily() { return original() && kept().getBoolean("daily", true); }
  void daily(boolean on) { kept().edit().putBoolean("daily", on).apply(); }
  /** The newer version last heard of, or null. */
  String waiting() { String s = kept().getString("newest", null); return s != null && newer(s, home.version()) ? s : null; }
  /** At most one question a day, and no word of it when it fails. */
  void look() {
    long now = System.currentTimeMillis(), last = kept().getLong("asked", 0);
    if (!daily() || busy || last <= now && now - last < DAY) return;
    kept().edit().putLong("asked", now).apply();
    new Thread(() -> { try { ask(); home.runOnUiThread(home::redraw); } catch (Exception e) { android.util.Log.i("Updater", "daily: " + e); } }).start();
  }

  void press() {
    if (busy || !original()) return;
    busy = true;
    if (url == null) { label = Home.say("Đang kiểm tra…", "Checking…"); run(this::check); }
    else { label = Home.say("Đang tải…", "Downloading…"); run(this::install); }
  }

  private interface Work { void go() throws Exception; }
  private void run(Work w) {
    new Thread(() -> {
      try { w.go(); }
      catch (Exception e) { url = null; say(false, Home.say("Không kết nối được, bấm để thử lại", "Could not connect, press to try again")); }
    }).start();
  }
  private void say(boolean still, String s) { home.runOnUiThread(() -> { busy = still; label = s; home.redraw(); }); }

  private static HttpURLConnection open(String u) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
    c.setConnectTimeout(10000); c.setReadTimeout(20000);
    if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
    return c;
  }

  /** The newest release: its version and its package, kept if it is newer than this one. */
  private String[] ask() throws Exception {
    String tag, apk = null;
    try (InputStream in = open(LATEST).getInputStream()) {
      ByteArrayOutputStream o = new ByteArrayOutputStream(); copy(in, o, 0);
      JSONObject j = new JSONObject(o.toString("UTF-8"));
      tag = j.getString("tag_name").replaceFirst("^v", "");
      JSONArray a = j.getJSONArray("assets");
      for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).getString("name").equals("Portal-Launcher.apk")) apk = a.getJSONObject(i).getString("browser_download_url");
    }
    if (apk == null || !newer(tag, home.version())) return null;
    kept().edit().putString("newest", tag).putString("url", apk).apply();
    return new String[] {tag, apk};
  }
  private void check() throws Exception {
    String[] n = ask();
    if (n == null) { say(false, Home.say("Bạn đang dùng bản mới nhất", "You have the latest version")); return; }
    url = n[1]; found = n[0];
    say(false, Home.say("Cập nhật lên bản ", "Update to ") + found);
  }

  static boolean newer(String a, String b) {
    String[] x = a.split("\\."), y = b.split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int d = (i < x.length ? Integer.parseInt(x[i]) : 0) - (i < y.length ? Integer.parseInt(y[i]) : 0);
      if (d != 0) return d > 0;
    }
    return false;
  }

  private void copy(InputStream in, OutputStream out, int all) throws IOException {
    byte[] b = new byte[16384]; int n, got = 0;
    while ((n = in.read(b)) > 0) { out.write(b, 0, n); got += n; }
    if (all > 0 && got != all) throw new IOException("cut short");
  }

  private void install() throws Exception {
    PackageInstaller pi = home.getPackageManager().getPackageInstaller();
    PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    sp.setAppPackageName(home.getPackageName());
    int id = pi.createSession(sp);
    try (PackageInstaller.Session s = pi.openSession(id)) {
      HttpURLConnection c = open(url);
      try (InputStream in = c.getInputStream(); OutputStream out = s.openWrite("a", 0, -1)) { copy(in, out, c.getContentLength()); s.fsync(out); }
      home.registerReceiver(result, new IntentFilter(DONE), Context.RECEIVER_NOT_EXPORTED);
      s.commit(PendingIntent.getBroadcast(home, id, new Intent(DONE).setPackage(home.getPackageName()),
          PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE).getIntentSender());
    } catch (Exception e) { pi.abandonSession(id); throw e; }
  }

  private final BroadcastReceiver result = new BroadcastReceiver() {
    @Override public void onReceive(Context x, Intent i) {
      int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
      if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
        say(false, Home.say("Cập nhật lên bản ", "Update to ") + found);
        home.startActivity(i.getParcelableExtra(Intent.EXTRA_INTENT));
        return;
      }
      home.unregisterReceiver(this);
      if (st == PackageInstaller.STATUS_FAILURE_ABORTED) return; // the player said no: the button still offers it
      url = null;
      say(false, st == PackageInstaller.STATUS_FAILURE_CONFLICT || st == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE
          ? Home.say("Bản này khác khóa ký, không cài đè được", "Signed with another key, cannot update") : Home.say("Chưa cài được, bấm để thử lại", "Not installed, press to try again"));
    }
  };
}
