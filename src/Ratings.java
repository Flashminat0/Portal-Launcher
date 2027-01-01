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

/** What critics and players think of a game, and a little about it. From two places: RAWG (rawg.io), asked for each game with the player's own
 *  free key ("rawg=" and the key, in ROMs/drive.txt), and lists the player may keep in Google Drive, ratings/gba.tsv and so on, with a game on
 *  each line: name, stars of 5, votes, year, kind. A list is only looked through: what is kept on the Portal is what it says of the games here. */
final class Ratings {
  /** critics 0..100 or -1; stars 0..5 or 0 when nobody has voted; kind, year and words are empty or 0 when not known; by: whose stars they are. */
  static final class Score {
    final int critics, votes, year; final float stars; final String kind, words, by;
    final boolean other; // of the game on other consoles, where it may be quite another
    Score(int critics, float stars, int votes, boolean other, String kind, int year, String words, String by) { this.critics = critics; this.stars = stars; this.votes = votes; this.other = other; this.kind = kind; this.year = year; this.words = words; this.by = by; }
    boolean none() { return critics < 0 && votes == 0; }
  }
  private static final long DAY = 24 * 3600_000L;
  private static final int WAYS = 3; // asked at a time
  private final SharedPreferences kept, listed; // from RAWG; from the lists
  private final Runnable ready, sorted;
  private final java.util.function.Function<String, String> list;
  private final Hacks hacks; // these are in no such place
  private final Map<String, Long> failed = new ConcurrentHashMap<>(); // no answer: when; asked again after half an hour
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final ExecutorService net = Executors.newFixedThreadPool(WAYS), look = Executors.newSingleThreadExecutor();
  private final Map<String, Score> known = new HashMap<>(), both = new HashMap<>(); // from RAWG; together with the lists
  private final Set<String> asked = new HashSet<>(), coming = new HashSet<>(), telling = new HashSet<>(); // coming: not answered yet; telling: all but the words is here
  private final LinkedList<Games.Game> line = new LinkedList<>();
  private int busy;
  private volatile boolean lists;
  private volatile String key;

  /** list: where a console's list is, or null. ready: something came; sorted: the lists were looked through. */
  Ratings(Context c, java.util.function.Function<String, String> list, Hacks hacks, Runnable ready, Runnable sorted) { this.hacks = hacks; kept = c.getSharedPreferences("ratings", 0); listed = c.getSharedPreferences("listed", 0); this.list = list; this.ready = ready; this.sorted = sorted; lists = !listed.getAll().isEmpty(); }
  void key(String k) { if (k != null && !k.equals(key)) { key = k; asked.clear(); } else key = k; }
  boolean on() { return key != null || lists; }
  void again() { asked.clear(); }
  /** The list of hacks is another. */
  void anew() { both.clear(); }
  /** Asks once more about one game. */
  void refresh(Games.Game g) { failed.remove(g.key()); asked.remove(g.key()); known.remove(g.key()); both.remove(g.key()); kept.edit().remove(g.key()).apply(); }
  /** The player asks: what got no answer is asked once more. */
  void retry() { failed.clear(); asked.clear(); }

  /** What is known of the game the player is at, or null; what is not yet is asked before everything else. On the main thread. */
  Score of(Games.Game g) { want(g, true); return have(g); }
  /** The same without asking. */
  Score have(Games.Game g) {
    Score s = both.get(g.key());
    if (s != null) return s;
    Hacks.Hack h = hacks.of(g);
    if (h != null) { // the lists know the stars of some
      String[] p = listed.getString(g.key(), "").split("\\|", -1);
      s = p.length == 4 ? new Score(-1, Float.parseFloat(p[0]), Integer.parseInt(p[1]), false, h.score.kind, h.year, h.words, "LaunchBox") : h.score;
      both.put(g.key(), s);
      return s;
    }
    Score web = web(g);
    String[] p = listed.getString(g.key(), "").split("\\|", -1);
    if (p.length == 4) { // the stars of whom more people voted for; a list's are for this very console
      float stars = Float.parseFloat(p[0]); int votes = Integer.parseInt(p[1]), year = p[2].isEmpty() ? 0 : Integer.parseInt(p[2]);
      boolean mine = web == null || web.other || web.votes < votes;
      s = new Score(web == null ? -1 : web.critics, mine ? stars : web.stars, mine ? votes : web.votes, !mine && web.other, web == null || web.kind.isEmpty() ? p[3] : web.kind, year > 0 ? year : web == null ? 0 : web.year, web == null ? "" : web.words, mine ? "LaunchBox" : "RAWG");
    } else s = web;
    if (s != null) both.put(g.key(), s);
    return s;
  }
  private Score web(Games.Game g) {
    Score s = known.get(g.key());
    if (s != null) return s;
    String had = kept.getString(g.key(), "");
    if (had.startsWith("{")) try {
      JSONObject o = new JSONObject(had);
      s = new Score(o.getInt("critics"), (float) o.getDouble("stars"), o.getInt("votes"), o.getBoolean("other"), o.getString("kind"), o.getInt("year"), o.getString("words"), "RAWG");
      if (o.optInt("v") == 2 && (!s.none() || System.currentTimeMillis() - o.getLong("at") < 30 * DAY)) known.put(g.key(), s); // found once is enough; what nobody had rated is asked again after a month
    } catch (JSONException e) { s = null; }
    return s;
  }
  /** Whether the critics' number is still on its way, and whether the words are. */
  boolean waits(Games.Game g) { return coming.contains(g.key()); }
  boolean waitsForWords(Games.Game g) { return coming.contains(g.key()) || telling.contains(g.key()); }

  /** Gets what is not known of these games, little by little, behind the one the player is at. */
  void all(List<Games.Game> games) { for (Games.Game g : games) want(g, false); look.execute(() -> lists(games)); }
  private void want(Games.Game g, boolean first) {
    if (key == null || known.containsKey(g.key()) || hacks.of(g) != null) return;
    Long no = failed.get(g.key());
    if (no != null && System.currentTimeMillis() - no < 30 * 60_000L) return;
    boolean there = coming.contains(g.key()); // in the line, or asked right now
    if (!there && asked.add(g.key())) { web(g); if (known.containsKey(g.key())) return; coming.add(g.key()); if (first) line.addFirst(g); else line.addLast(g); }
    else if (there && first && !line.isEmpty() && !line.getFirst().key().equals(g.key())) for (Games.Game x : line) if (x.key().equals(g.key())) { line.remove(x); line.addFirst(x); break; }
    next();
  }
  private void next() {
    while (busy < WAYS && !line.isEmpty()) {
      Games.Game g = line.removeFirst(); String k = key;
      if (k == null) { coming.clear(); line.clear(); return; }
      busy++;
      net.execute(() -> { ask(g, k); ui.post(() -> { busy--; coming.remove(g.key()); telling.remove(g.key()); next(); ready.run(); }); });
    }
  }

  /** Looks the games up in their consoles' lists, those that were not yet, or all of them when a list is another. Not on the main thread. */
  private void lists(List<Games.Game> games) {
    Map<String, List<Games.Game>> by = new HashMap<>();
    for (Games.Game g : games) by.computeIfAbsent(g.sys.id, x -> new ArrayList<>()).add(g);
    boolean news = false;
    for (Map.Entry<String, List<Games.Game>> e : by.entrySet()) {
      String id = list.apply(e.getKey());
      if (id == null) continue;
      boolean same = id.equals(listed.getString("list " + e.getKey(), null));
      List<Games.Game> which = new ArrayList<>();
      for (Games.Game g : e.getValue()) if (!same || !listed.contains(g.key())) which.add(g);
      if (which.isEmpty()) continue;
      try {
        List<String> names = new ArrayList<>(), rest = new ArrayList<>(); List<Integer> votes = new ArrayList<>();
        for (String l : new String(Cloud.small(id, 4 << 20), StandardCharsets.UTF_8).split("\n")) {
          String[] p = l.trim().split("\t", -1);
          if (p.length < 3 || !p[1].matches("\\d(\\.\\d+)?") || !p[2].matches("\\d{1,8}")) continue;
          names.add(p[0]); votes.add(Integer.parseInt(p[2]));
          rest.add(p[1] + "|" + p[2] + "|" + (p.length > 3 && p[3].matches("\\d{4}") ? p[3] : "") + "|" + (p.length > 4 ? p[4].replace('|', ' ') : ""));
        }
        if (names.isEmpty()) continue;
        Match.Names in = new Match.Names(names, votes);
        SharedPreferences.Editor ed = listed.edit().putString("list " + e.getKey(), id);
        int n = 0;
        for (Games.Game g : which) { int i = in.of(g.file.getName()); ed.putString(g.key(), i < 0 ? "-" : rest.get(i)); if (i >= 0) n++; }
        ed.apply(); news = true; lists = true;
        android.util.Log.i("Ratings", e.getKey() + ": " + n + " of " + which.size() + " in a list of " + names.size());
      } catch (IOException | RuntimeException x) { android.util.Log.i("Ratings", e.getKey() + " list: " + x); } // the next time
    }
    if (news) ui.post(() -> { both.clear(); sorted.run(); });
  }

  private static int platform(Games.Game g) {
    switch (g.sys.id) { case "gb": return g.art.endsWith("Color") ? 43 : 26; case "gbc": return 43; case "nes": return 49; case "snes": return 79; case "n64": return 83; case "gba": return 24; case "nds": return 9; case "n3ds": return 8; case "psp": return 17; default: return 0; }
  }
  private void ask(Games.Game g, String k) {
    try {
      String words = String.join(" ", Match.words(g.file.getName())), at = "https://api.rawg.io/api/games", with = "?key=" + Uri.encode(k);
      int on = platform(g); // 0 for a console it does not know
      JSONArray a = on == 0 ? new JSONArray() : get(at + with + "&page_size=10&platforms=" + on + "&search=" + Uri.encode(words));
      int n = pick(g, a, 9999);
      boolean other = false;
      if (n < 0 || bare(a.getJSONObject(n))) { // the same game on another console, or one by fans
        JSONArray b = get(at + with + "&page_size=10&search=" + Uri.encode(words));
        int m = pick(g, b, until(g));
        if (m >= 0 && (n < 0 || !bare(b.getJSONObject(m)))) { a = b; n = m; other = true; }
      }
      JSONObject o = n < 0 ? null : a.getJSONObject(n);
      Score s = score(o, other, "");
      android.util.Log.i("Ratings", g.title + ": " + s.critics + ", " + s.stars + " of 5 by " + s.votes);
      if (o != null) { // the number at once, the words after it
        ui.post(() -> { known.put(g.key(), s); both.remove(g.key()); coming.remove(g.key()); telling.add(g.key()); ready.run(); });
        String told = Match.brief(read(at + "/" + o.getInt("id") + with).optString("description_raw", ""));
        Score all = score(o, other, told);
        keep(g, all);
        ui.post(() -> { known.put(g.key(), all); both.remove(g.key()); });
      } else { keep(g, s); ui.post(() -> { known.put(g.key(), s); both.remove(g.key()); }); }
    } catch (IOException | JSONException | RuntimeException e) { android.util.Log.i("Ratings", g.title + ": " + String.valueOf(e.getMessage()).replace(k, "…")); failed.put(g.key(), System.currentTimeMillis()); }
  }
  private static boolean bare(JSONObject o) { return o.isNull("metacritic") && o.optDouble("rating", 0) <= 0; }
  private static Score score(JSONObject o, boolean other, String words) throws JSONException {
    if (o == null) return new Score(-1, 0, 0, false, "", 0, "", "RAWG");
    float stars = (float) o.optDouble("rating", 0);
    JSONArray kinds = o.optJSONArray("genres");
    String day = o.optString("released", "");
    return new Score(o.isNull("metacritic") ? -1 : o.optInt("metacritic", -1), stars, stars > 0 ? o.optInt("ratings_count", 0) : 0, other, kinds == null || kinds.length() == 0 ? "" : kinds.getJSONObject(0).optString("name"), day.matches("\\d{4}-.*") ? Integer.parseInt(day.substring(0, 4)) : 0, words, "RAWG");
  }
  private void keep(Games.Game g, Score s) throws JSONException {
    kept.edit().putString(g.key(), new JSONObject().put("v", 2).put("critics", s.critics).put("stars", s.stars).put("votes", s.votes).put("other", s.other).put("kind", s.kind).put("year", s.year).put("words", s.words).put("at", System.currentTimeMillis()).toString()).apply();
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
