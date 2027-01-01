package com.kyozx.portalhome;

import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** What critics and players think of a game: its Metacritic score and its stars, from RAWG (rawg.io), with the player's own free key for it
 *  ("rawg=" and the key, in ROMs/drive.txt). Asked once for a game and kept for a month; only its name and console go there. */
final class Ratings {
  /** critics 0..100 or -1; stars 0..5 or 0 when nobody has voted. */
  static final class Score { final int critics, votes; final float stars; final boolean other; /* of the game on other consoles, where it may be quite another */ Score(int critics, float stars, int votes, boolean other) { this.critics = critics; this.stars = stars; this.votes = votes; this.other = other; } boolean none() { return critics < 0 && votes == 0; } }
  private static final long DAY = 24 * 3600_000L;
  private final SharedPreferences kept;
  private final Runnable ready;
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final ExecutorService net = Executors.newSingleThreadExecutor();
  private final Map<String, Score> known = new HashMap<>();
  private final Set<String> asked = new HashSet<>();
  private volatile String key;

  Ratings(Context c, Runnable ready) { kept = c.getSharedPreferences("ratings", 0); this.ready = ready; }
  void key(String k) { if (k != null && !k.equals(key)) { key = k; asked.clear(); } else key = k; }
  boolean on() { return key != null; }
  void again() { asked.clear(); }

  /** What is known now, or null; and asks when that is nothing yet. On the main thread. */
  Score of(Games.Game g) {
    if (key == null) return null;
    Score s = known.get(g.key());
    if (s != null) return s;
    String[] p = kept.getString(g.key(), "").split("\\|");
    if (p.length == 5) try {
      s = new Score(Integer.parseInt(p[0]), Float.parseFloat(p[1]), Integer.parseInt(p[2]), p[4].equals("other"));
      if (System.currentTimeMillis() - Long.parseLong(p[3]) < (s.none() ? 7 : 30) * DAY) { known.put(g.key(), s); return s; }
    } catch (NumberFormatException e) { s = null; }
    if (asked.add(g.key())) { String k = key; net.execute(() -> ask(g, k)); }
    return s;
  }
  private static int platform(Games.Game g) {
    switch (g.sys.id) { case "gb": return g.art.endsWith("Color") ? 43 : 26; case "gba": return 24; case "nds": return 9; case "n3ds": return 8; case "psp": return 17; default: return 0; }
  }
  private void ask(Games.Game g, String k) {
    try {
      String words = String.join(" ", Match.words(g.file.getName()));
      JSONArray a = get("https://api.rawg.io/api/games?key=" + Uri.encode(k) + "&page_size=10&platforms=" + platform(g) + "&search=" + Uri.encode(words));
      int n = pick(g, a, 9999);
      boolean other = n < 0;
      if (other) { a = get("https://api.rawg.io/api/games?key=" + Uri.encode(k) + "&page_size=10&search=" + Uri.encode(words)); n = pick(g, a, until(g)); } // the same game on another console, or one by fans
      Score s = new Score(-1, 0, 0, false);
      if (n >= 0) { JSONObject o = a.getJSONObject(n); float stars = (float) o.optDouble("rating", 0); s = new Score(o.isNull("metacritic") ? -1 : o.optInt("metacritic", -1), stars, stars > 0 ? o.optInt("ratings_count", 0) : 0, other); }
      Score found = s;
      kept.edit().putString(g.key(), s.critics + "|" + s.stars + "|" + s.votes + "|" + System.currentTimeMillis() + "|" + (s.other ? "other" : "same")).apply();
      android.util.Log.i("Ratings", g.title + ": " + s.critics + ", " + s.stars + " of 5 by " + s.votes);
      ui.post(() -> { known.put(g.key(), found); ready.run(); });
    } catch (IOException | JSONException | RuntimeException e) { android.util.Log.i("Ratings", g.title + ": " + String.valueOf(e.getMessage()).replace(k, "…")); } // asked again when the player comes back
  }
  /** The entry that is this game, out of those from before its console's time was over. */
  private static int pick(Games.Game g, JSONArray a, int until) {
    List<String> names = new ArrayList<>(); List<Integer> weight = new ArrayList<>(), at = new ArrayList<>();
    for (int i = 0; i < a.length(); i++) {
      JSONObject o = a.optJSONObject(i);
      String day = o.optString("released", "");
      if (day.matches("\\d{4}-.*") && Integer.parseInt(day.substring(0, 4)) > until) continue;
      names.add(o.optString("name")); weight.add(o.optInt("ratings_count", 0) + (o.isNull("metacritic") ? 0 : 50)); at.add(i);
    }
    int n = Match.rated(g.file.getName(), names, weight);
    return n < 0 ? -1 : at.get(n);
  }
  private static int until(Games.Game g) { switch (g.sys.id) { case "gb": return 2003; case "gba": return 2008; case "nds": return 2014; case "n3ds": return 2020; default: return 2014; } }
  private static JSONArray get(String from) throws IOException, JSONException {
    HttpURLConnection u = (HttpURLConnection) new URL(from).openConnection();
    u.setConnectTimeout(10000); u.setReadTimeout(20000);
    try {
      if (u.getResponseCode() != 200) throw new IOException("HTTP " + u.getResponseCode());
      ByteArrayOutputStream o = new ByteArrayOutputStream();
      try (InputStream in = u.getInputStream()) { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); }
      return new JSONObject(new String(o.toByteArray(), StandardCharsets.UTF_8)).getJSONArray("results");
    } finally { u.disconnect(); }
  }
}
