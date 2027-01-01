package com.kyozx.portalhome;

import android.content.*;
import android.os.Environment;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** A few words for the player, written elsewhere: one for the page of play time, and a tip for a game. They come from the player's Google Drive,
 *  next to the saves, and a sheet with what was played goes there, for whoever writes them. Without them nothing is missing on the page. */
final class Notes {
  /** Both lie with RetroArch's saves, in a folder whose dot keeps them out of the game saves. */
  static final String SHEET = "RetroArch/.portal/played.tsv", WORDS = "RetroArch/.portal/notes.json";
  private final Context c;
  private final File at;
  private volatile JSONObject now = new JSONObject();
  private volatile Map<String, Progress> saves = new HashMap<>();
  Notes(Context c) { this.c = c; at = new File(c.getFilesDir(), "notes.json"); try { now = new JSONObject(new String(Files.readAllBytes(at.toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException e) { /* none yet */ } }

  String hello() { return now.optString("hello", ""); }
  String tip(String key) { JSONObject g = now.optJSONObject("games"); return g == null ? "" : g.optString(key, ""); }
  /** Who wrote them, and when. */
  String by() {
    long t = now.optLong("when", 0) * 1000;
    String who = now.optString("by", "");
    return t == 0 ? who : (who.isEmpty() ? "" : who + "  ·  ") + android.text.format.DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), android.text.format.DateUtils.DAY_IN_MILLIS);
  }
  /** What a game's save says, once it was looked at. */
  Progress save(String key) { return saves.get(key); }

  private static File folder() { return new File(Environment.getExternalStorageDirectory(), "RetroArch/saves"); }
  /** Reads the saves of what was played. Not on the main thread. */
  void read(Times times) {
    Map<String, Progress> m = new HashMap<>();
    if (Games.allowed()) for (String key : times.keys()) { Games.Game g = game(key); if (g != null && g.sys.core != null && !g.sys.id.equals("n3ds")) m.put(key, Progress.of(Progress.file(folder(), g.file.getName()))); }
    saves = m;
  }
  private static Games.Game game(String key) { return key.startsWith("game:") ? Games.far(key.substring(5), null, 0) : null; }

  /** What was played, as lines: the last days, and each game with its time, its days, when it was played last and what its save says. */
  private String sheet(Times times) {
    SharedPreferences used = c.getSharedPreferences("used", 0), pins = c.getSharedPreferences("pins", 0), later = c.getSharedPreferences("later", 0);
    SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
    StringBuilder s = new StringBuilder("# language\t" + (Home.vi() ? "vi" : "en") + "\n# game\tkey\tname\tconsole\tseconds\tdays\tlast\tsave\tmarks\n# on\tday\tkey\tseconds\n");
    for (String key : times.keys()) {
      Games.Game g = game(key);
      if (g == null) continue;
      Progress p = saves.get(key);
      String save = p == null ? "not looked at" : p.kind == Progress.NO_FILE ? "no save file" : p.kind == Progress.NONE ? "nothing saved in the game yet" : p.kind == Progress.SOME ? "a save from " + f.format(new Date(p.when)) + ", not read" : "saved as " + p.who + ", " + p.minutes + " min on the game's own clock";
      s.append("game\t").append(key).append('\t').append(g.title).append('\t').append(g.sys.name).append('\t').append(times.of(key) / 1000).append('\t').append(times.days(key)).append('\t')
          .append(f.format(new Date(used.getLong(key, 0)))).append('\t').append(save).append('\t').append(pins.contains(key) ? "favorite " : "").append(later.contains(key) ? "later" : "").append('\n');
    }
    for (Map.Entry<String, Long> e : times.lately().entrySet()) s.append("on\t").append(e.getKey()).append('\t').append(e.getValue() / 1000).append('\n');
    for (String key : new TreeSet<>(later.getAll().keySet())) { Games.Game g = game(key); if (g != null) s.append("later\t").append(key).append('\t').append(g.title).append('\t').append(g.sys.name).append('\n'); }
    return s.toString();
  }
  /** Sends the sheet when it is another, and takes what was written. True when there is something new. Not on the main thread. */
  boolean trade(Saves.Far far, Map<String, Saves.There> there, Times times) throws IOException {
    read(times);
    byte[] mine = sheet(times).getBytes(StandardCharsets.UTF_8);
    String sum = Saves.sum(mine);
    Saves.There t = there.get(SHEET), w = there.get(WORDS);
    if (!times.keys().isEmpty() && (t == null || !t.sum.equals(sum))) far.put(SHEET, sum, mine);
    if (w == null || at.isFile() && Saves.sum(Files.readAllBytes(at.toPath())).equals(w.sum)) return false;
    byte[] b = far.get(w.id);
    if (!Saves.sum(b).equals(w.sum)) throw new IOException("the notes came broken");
    try { now = new JSONObject(new String(b, StandardCharsets.UTF_8)); } catch (JSONException e) { throw new IOException("the notes cannot be read"); }
    Files.write(at.toPath(), b);
    return true;
  }
}
