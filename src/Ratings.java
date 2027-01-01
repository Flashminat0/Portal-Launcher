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

/** What critics and players think of a game, and a little about it: its Metacritic score and its stars, its kind, year and a few words, from RAWG (rawg.io), with the player's own free key for it
 *  ("rawg=" and the key, in ROMs/drive.txt). Asked once for a game and kept for a month; only its name and console go there. */
final class Ratings {
  /** critics 0..100 or -1; stars 0..5 or 0 when nobody has voted; kind, year and words are empty or 0 when not known. */
  static final class Score {
    final int critics, votes, year; final float stars; final String kind, words;
    final boolean other; // of the game on other consoles, where it may be quite another
    Score(int critics, float stars, int votes, boolean other, String kind, int year, String words) { this.critics = critics; this.stars = stars; this.votes = votes; this.other = other; this.kind = kind; this.year = year; this.words = words; }
    boolean none() { return critics < 0 && votes == 0; }
  }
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
    String had = kept.getString(g.key(), "");
    if (had.startsWith("{")) try {
      JSONObject o = new JSONObject(had);
      s = new Score(o.getInt("critics"), (float) o.getDouble("stars"), o.getInt("votes"), o.getBoolean("other"), o.getString("kind"), o.getInt("year"), o.getString("words"));
      if (System.currentTimeMillis() - o.getLong("at") < (s.none() ? 7 : 30) * DAY) { known.put(g.key(), s); return s; }
    } catch (JSONException e) { s = null; }
    if (asked.add(g.key())) { String k = key; net.execute(() -> ask(g, k)); }
    return s;
  }
  private static int platform(Games.Game g) {
    switch (g.sys.id) { case "gb": return g.art.endsWith("Color") ? 43 : 26; case "gbc": return 43; case "nes": return 49; case "snes": return 79; case "n64": return 83; case "gba": return 24; case "nds": return 9; case "n3ds": return 8; case "psp": return 17; default: return 0; }
  }
  private void ask(Games.Game g, String k) {
    try {
      String words = String.join(" ", Match.words(g.file.getName()));
      int on = platform(g); // 0 for a console it does not know
      JSONArray a = on == 0 ? new JSONArray() : get("https://api.rawg.io/api/games?key=" + Uri.encode(k) + "&page_size=10&platforms=" + on + "&search=" + Uri.encode(words));
      int n = pick(g, a, 9999);
      boolean other = n < 0;
      if (other) { a = get("https://api.rawg.io/api/games?key=" + Uri.encode(k) + "&page_size=10&search=" + Uri.encode(words)); n = pick(g, a, until(g)); } // the same game on another console, or one by fans
      Score s = new Score(-1, 0, 0, false, "", 0, "");
      if (n >= 0) {
        JSONObject o = a.getJSONObject(n);
        float stars = (float) o.optDouble("rating", 0);
        JSONArray kinds = o.optJSONArray("genres");
        String kind = kinds == null || kinds.length() == 0 ? "" : kinds.getJSONObject(0).optString("name"), day = o.optString("released", "");
        String told = Match.brief(read("https://api.rawg.io/api/games/" + o.getInt("id") + "?key=" + Uri.encode(k)).optString("description_raw", ""));
        s = new Score(o.isNull("metacritic") ? -1 : o.optInt("metacritic", -1), stars, stars > 0 ? o.optInt("ratings_count", 0) : 0, other, kind, day.matches("\\d{4}-.*") ? Integer.parseInt(day.substring(0, 4)) : 0, told);
      }
      Score found = s;
      kept.edit().putString(g.key(), new JSONObject().put("critics", s.critics).put("stars", s.stars).put("votes", s.votes).put("other", s.other).put("kind", s.kind).put("year", s.year).put("words", s.words).put("at", System.currentTimeMillis()).toString()).apply();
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
  private static int until(Games.Game g) { switch (g.sys.id) { case "nes": return 1995; case "virtualboy": return 1996; case "snes": return 1999; case "gb": case "gbc": case "n64": case "pokemini": return 2003; case "gba": return 2008; case "nds": return 2014; case "n3ds": return 2020; default: return 2014; } }
  private static JSONArray get(String from) throws IOException, JSONException { return read(from).getJSONArray("results"); }
  private static JSONObject read(String from) throws IOException, JSONException {
    HttpURLConnection u = (HttpURLConnection) new URL(from).openConnection();
    u.setConnectTimeout(10000); u.setReadTimeout(20000);
    try {
      if (u.getResponseCode() != 200) throw new IOException("HTTP " + u.getResponseCode());
      ByteArrayOutputStream o = new ByteArrayOutputStream();
      try (InputStream in = u.getInputStream()) { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); }
      return new JSONObject(new String(o.toByteArray(), StandardCharsets.UTF_8));
    } finally { u.disconnect(); }
  }
}
