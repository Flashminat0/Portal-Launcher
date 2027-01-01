package com.kyozx.portalhome;

import android.content.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** How long each game was played, and how long on each day. A game counts from when it is opened until the player is back on the home
 *  screen, without the time the Portal slept. Kept on the Portal only. */
final class Times {
  private static final long MOST = 4 * 3600_000L; // in one go, should the launcher have been closed meanwhile
  private final SharedPreferences p;
  Times(Context c) { p = c.getSharedPreferences("time", 0); }

  void begin(String key) { back(); p.edit().putString("now", key).putLong("since", System.currentTimeMillis()).apply(); }
  /** The player is on the home screen again. */
  void back() { if (p.contains("now")) { rest(); p.edit().remove("now").remove("since").apply(); } }
  /** The screen went off, or the game was left. */
  void rest() {
    String key = p.getString("now", null);
    long since = p.getLong("since", 0), ms = Math.min(MOST, System.currentTimeMillis() - since);
    if (key == null || since == 0) return;
    SharedPreferences.Editor e = p.edit().putLong("since", 0);
    if (ms > 5000) e.putLong("t:" + key, of(key) + ms).putLong(day(0), p.getLong(day(0), 0) + ms);
    e.apply();
  }
  /** Whether a game was opened and the player has not been back since. */
  boolean playing() { return p.contains("now"); }
  void wake() { if (p.contains("now") && p.getLong("since", 0) == 0) p.edit().putLong("since", System.currentTimeMillis()).apply(); }

  long of(String key) { return p.getLong("t:" + key, 0); }
  private static String day(int ago) { Calendar c = Calendar.getInstance(); c.add(Calendar.DATE, -ago); return "d:" + new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(c.getTime()); }
  /** The last seven days, today last. */
  long[] week() { long[] w = new long[7]; for (int i = 0; i < 7; i++) w[6 - i] = p.getLong(day(i), 0); return w; }
  long all() { long n = 0; for (Map.Entry<String, ?> e : p.getAll().entrySet()) if (e.getKey().startsWith("t:")) n += (Long) e.getValue(); return n; }
  static String words(long ms) {
    long m = ms / 60_000;
    return m < 1 ? Home.say("dưới 1 phút", "under a minute") : m < 60 ? m + Home.say(" phút", " min") : m / 60 + Home.say(" giờ", " h") + (m % 60 == 0 ? "" : " " + m % 60 + Home.say(" phút", " min"));
  }
}
