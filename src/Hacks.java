package com.kyozx.portalhome;

import android.content.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Games made by players out of others, ROM hacks, which no collection of covers or ratings knows. The player may keep a list of them in Google
 *  Drive, ratings/hacks.tsv: who made each, when, a few words about it, and where its cover and its scenes are, which lie together in a few large
 *  files of which only the piece that is needed is fetched. The list is small and stays on the Portal, so that a new game is known at once. */
final class Hacks {
  static final class Hack {
    final String by, level, words, pack; final int year, cover, coverSize, scenes, scenesSize, count;
    final Ratings.Score score;
    Hack(String[] p, String pack) {
      by = p[2]; level = p[4]; words = p[11]; this.pack = pack; year = p[3].isEmpty() ? 0 : Integer.parseInt(p[3]);
      cover = Integer.parseInt(p[6]); coverSize = Integer.parseInt(p[7]); scenes = Integer.parseInt(p[8]); scenesSize = Integer.parseInt(p[9]); count = Integer.parseInt(p[10]);
      String kind = level.equals("Hard") ? Home.say("ROM hack khó", "Hard ROM hack") : level.startsWith("Begin") ? Home.say("ROM hack dễ", "Easy ROM hack") : "ROM hack";
      score = new Ratings.Score(-1, 0, 0, false, by.isEmpty() ? kind : kind + Home.say(" của ", " by ") + (by.length() > 30 ? by.substring(0, by.lastIndexOf(',', 30) > 0 ? by.lastIndexOf(',', 30) : 30) + "…" : by), year, words, "");
    }
    /** Names its cover, so that another one is noticed. */
    String id() { return pack + ":" + cover + ":" + coverSize; }
  }
  private final File at;
  private final SharedPreferences kept;
  private volatile Map<String, List<Hack>> all = new HashMap<>(); private volatile Map<String, Match.Made> names = new HashMap<>(); // by console
  private final Map<String, Hack> known = Collections.synchronizedMap(new HashMap<>());
  Hacks(Context c) { at = new File(c.getFilesDir(), "hacks.tsv"); kept = c.getSharedPreferences("covers", 0); try { if (at.isFile()) read(Files.readAllBytes(at.toPath())); } catch (IOException | RuntimeException e) { android.util.Log.w("Hacks", e); } }

  private void read(byte[] b) {
    Map<String, String> packs = new HashMap<>(); Map<String, List<Hack>> l = new HashMap<>(); Map<String, Match.Made> n = new HashMap<>();
    for (String s : new String(b, StandardCharsets.UTF_8).split("\n")) {
      String[] p = s.trim().split("\t", -1);
      if (p[0].equals("#pack") && p.length == 3) { packs.put(p[1], p[2]); continue; }
      if (p.length != 12 || !packs.containsKey(p[5])) continue;
      List<Hack> of = l.computeIfAbsent(p[1], x -> new ArrayList<>());
      n.computeIfAbsent(p[1], x -> new Match.Made()).add(p[0].split(";"), of.size());
      of.add(new Hack(p, packs.get(p[5])));
    }
    if (l.isEmpty()) throw new IllegalArgumentException("no list of hacks");
    all = l; names = n; known.clear();
  }
  /** Fetches the list when it is another than the one here. True when it was. Not on the main thread. */
  boolean look(String id) {
    if (id == null || id.equals(kept.getString("hacks", null)) && at.isFile()) return false;
    try {
      byte[] b = Cloud.small(id, 2 << 20);
      read(b);
      Files.write(at.toPath(), b);
      kept.edit().putString("hacks", id).apply();
      return true;
    } catch (IOException | RuntimeException e) { android.util.Log.i("Hacks", String.valueOf(e)); return false; }
  }
  /** The hack a game is, or null. */
  Hack of(Games.Game g) {
    if (known.containsKey(g.key())) return known.get(g.key());
    Hack h = null;
    for (String s : g.sys.id.equals("gb") ? new String[] {"gb", "gbc"} : new String[] {g.sys.id}) { Match.Made m = names.get(s); int i = m == null ? -1 : m.of(g.file.getName()); if (i >= 0) { h = all.get(s).get(i); break; } }
    known.put(g.key(), h);
    return h;
  }
}
