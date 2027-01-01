package com.kyozx.portalhome;

import android.content.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** How long each game was played, and how long on each day. A game counts from when it is opened until the player is back on the home
 *  screen, without the time the Portal slept. Kept on the Portal only. */
final class Times {
  private static final long MOST = 4 * 3600_000L; // in one go, should the launcher have been closed meanwhile
  private final SharedPreferences p;
  Times(Context c) { p = c.getSharedPreferences("time", 0); past(); }
  /** Once: which game was played on which day was not written down at first. After a single day it is plain. */
  private void past() {
    if (p.contains("byday")) return;
    SharedPreferences.Editor e = p.edit().putBoolean("byday", true);
    String only = null; int n = 0;
    for (String k : p.getAll().keySet()) if (k.startsWith("d:")) { only = k.substring(2); n++; }
    if (n == 1) for (String k : keys()) e.putLong("g:" + only + ":" + k, of(k)).putInt("n:" + k, 1);
    e.apply();
  }

  void begin(String key) { back(); p.edit().putString("now", key).putLong("since", System.currentTimeMillis()).apply(); }
  /** The player is on the home screen again. */
  void back() { if (p.contains("now")) { rest(); p.edit().remove("now").remove("since").apply(); } }
  /** The screen went off, or the game was left. */
  void rest() {
    String key = p.getString("now", null);
    long since = p.getLong("since", 0), ms = Math.min(MOST, System.currentTimeMillis() - since);
    if (key == null || since == 0) return;
    SharedPreferences.Editor e = p.edit().putLong("since", 0);
    if (ms > 5000) {
      String on = "g:" + day(0).substring(2) + ":" + key;
      if (!p.contains(on)) e.putInt("n:" + key, days(key) + 1);
      e.putLong("t:" + key, of(key) + ms).putLong(day(0), p.getLong(day(0), 0) + ms).putLong(on, p.getLong(on, 0) + ms);
      String old = "g:" + day(60).substring(2); // by day for two months, which is plenty
      for (String k : p.getAll().keySet()) if (k.startsWith("g:") && k.compareTo(old) < 0) e.remove(k);
    }
    e.apply();
  }
  /** Whether a game was opened and the player has not been back since. */
  boolean playing() { return p.contains("now"); }
  void wake() { if (p.contains("now") && p.getLong("since", 0) == 0) p.edit().putLong("since", System.currentTimeMillis()).apply(); }

  long of(String key) { return p.getLong("t:" + key, 0); }
  /** On how many days a game was played; 0 when that is not known. */
  int days(String key) { return p.getInt("n:" + key, 0); }
  /** What was ever played, the longest first. */
  List<String> keys() { List<String> l = new ArrayList<>(); for (String k : p.getAll().keySet()) if (k.startsWith("t:")) l.add(k.substring(2)); l.sort((a, b) -> of(a) != of(b) ? Long.compare(of(b), of(a)) : a.compareTo(b)); return l; }
  /** The last two weeks: the day, a tab and the game, to how long. */
  SortedMap<String, Long> lately() {
    SortedMap<String, Long> m = new TreeMap<>();
    String from = "g:" + day(13).substring(2);
    for (Map.Entry<String, ?> e : p.getAll().entrySet()) { String k = e.getKey(); if (k.startsWith("g:") && k.compareTo(from) >= 0) m.put(k.substring(2, 10) + "\t" + k.substring(11), (Long) e.getValue()); }
    return m;
  }
  private static String day(int ago) { Calendar c = Calendar.getInstance(); c.add(Calendar.DATE, -ago); return "d:" + new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(c.getTime()); }
  /** The last seven days, today last. */
  long[] week() { long[] w = new long[7]; for (int i = 0; i < 7; i++) w[6 - i] = p.getLong(day(i), 0); return w; }
  long all() { long n = 0; for (Map.Entry<String, ?> e : p.getAll().entrySet()) if (e.getKey().startsWith("t:")) n += (Long) e.getValue(); return n; }
  static String words(long ms) {
    long m = ms / 60_000;
    return m < 1 ? Home.say("dưới 1 phút", "under a minute") : m < 60 ? m + Home.say(" phút", " min") : m / 60 + Home.say(" giờ", " h") + (m % 60 == 0 ? "" : " " + m % 60 + Home.say(" phút", " min"));
  }
}
