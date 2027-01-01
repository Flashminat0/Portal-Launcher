package com.kyozx.portalhome;

import android.content.*;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;

/** The games in the player's shared Google Drive folder, whose link is in ROMs/drive.txt. They show with the others. One is brought in
 *  when it is played, and when room is short the ones brought in and unplayed the longest leave again; what the player put there stays. */
final class Drive {
  static final long SPARE = 500_000_000L; // always left free
  static final int NO = 0, WAITS = 1, COMES = 2;
  /** What the home screen hears, on the main thread; only tight, when room is short, at once and where it happens. */
  interface Told { void listed(); void moved(); void came(String key); void failed(Games.Game g, String why); void cleared(String title); void saved(int down, String failed); void pictured(); void tight(); void checked(int fresh, boolean reached, boolean asked); }
  private static final class Row { final String path, id; final long size; Row(String path, String id, long size) { this.path = path; this.id = id; this.size = size; } }

  private final Told told;
  private final File list, pictures;
  private final File away; // saves that gave way to newer ones
  private final SharedPreferences kept, brought, used, pins, synced; // the folder; what came from it and when; the home screen's own two; the saves as both sides last had them
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final ExecutorService seek = Executors.newSingleThreadExecutor(), look = Executors.newSingleThreadExecutor(), net = Executors.newSingleThreadExecutor();
  private final Set<String> waiting = Collections.synchronizedSet(new LinkedHashSet<>()), stopped = Collections.synchronizedSet(new HashSet<>());
  private volatile List<Row> rows;
  private volatile Map<String, String> art; // the player's own pictures: console/name, or */name, to where it is
  private volatile String folder, now;
  private volatile boolean looking;
  private volatile long looked, got, all;

  Drive(Context c, Told told) {
    this.told = told;
    list = new File(c.getFilesDir(), "drive.tsv"); pictures = new File(c.getFilesDir(), "drive-art.tsv");
    kept = c.getSharedPreferences("drive", 0); brought = c.getSharedPreferences("brought", 0);
    used = c.getSharedPreferences("used", 0); pins = c.getSharedPreferences("pins", 0); synced = c.getSharedPreferences("saves", 0);
    away = new File(c.getFilesDir(), "saves");
  }

  /** ROMs/drive.txt: the folder's link, and after it, for the saves, the address of the player's script. */
  private static String[] links() {
    try { return new String(Files.readAllBytes(new File(Games.root(), "drive.txt").toPath()), StandardCharsets.UTF_8).trim().split("\\s+"); }
    catch (IOException | RuntimeException e) { return new String[] {""}; }
  }
  private static String link() { return Cloud.folder(links()[0]); }
  /** The player's key for the ratings, or null. Not on the main thread. */
  static String rawg() { for (String s : links()) if (s.startsWith("rawg=") && s.length() > 5) return s.substring(5); return null; }

  private volatile boolean saving;
  /** Makes the saves here and in Google Drive the same. Quietly, unless something came or went wrong. */
  void saves(Notes notes, Times times) {
    if (saving || !Games.allowed()) return;
    saving = true;
    look.execute(() -> {
      int down = 0; String failed = null;
      try {
        String[] l = links();
        String script = null;
        for (String s : l) if (s.startsWith("https://script.google.com/")) script = s;
        if (script == null) return; // no script, no saves there
        File shared = Environment.getExternalStorageDirectory(), ra = new File(shared, "RetroArch/saves"), one = new File(Games.root(), "psp/PSP"), two = new File(shared, "PSP");
        Map<String, String> last = new HashMap<>();
        for (Map.Entry<String, ?> e : synced.getAll().entrySet()) last.put(e.getKey(), (String) e.getValue());
        Saves.Script far = new Saves.Script(script);
        Map<String, Saves.There> there = far.list();
        Saves.Did d = Saves.sync(Saves.find(ra, one, two), new Saves.Far() { // asked for the list once
          @Override public Map<String, Saves.There> list() { return there; }
          @Override public byte[] get(String id) throws IOException { return far.get(id); }
          @Override public void put(String path, String sum, byte[] b) throws IOException { far.put(path, sum, b); }
        }, last, away, ra, two.isDirectory() && !one.isDirectory() ? two : one, open());
        SharedPreferences.Editor ed = synced.edit();
        for (Map.Entry<String, String> e : last.entrySet()) ed.putString(e.getKey(), e.getValue());
        ed.apply();
        down = d.down;
        if (!d.failed.isEmpty()) { failed = d.failed.get(0); android.util.Log.w("Drive", "saves: " + d.failed); }
        android.util.Log.i("Drive", "saves: " + d.up + " up, " + d.down + " down");
        try { if (notes.trade(far, there, times)) ui.post(told::moved); } catch (IOException | RuntimeException e) { android.util.Log.w("Drive", "notes", e); } // the saves are what matters
      } catch (IOException | RuntimeException e) { android.util.Log.w("Drive", "saves", e); failed = String.valueOf(e.getMessage()); }
      finally {
        saving = false;
        int n = down; String why = failed;
        ui.post(() -> told.saved(n, why));
      }
    });
  }
  /** The saves of the game played last: its emulator may still hold them, and would write over what comes. */
  private java.util.function.Predicate<String> open() {
    String last = null; long t = 0;
    for (Map.Entry<String, ?> e : used.getAll().entrySet()) if (e.getKey().startsWith("game:") && (Long) e.getValue() > t) { t = (Long) e.getValue(); last = e.getKey().substring(5); }
    if (last == null || System.currentTimeMillis() - t > 12 * 3600_000L) return p -> false;
    String name = new File(last).getName().replaceFirst("\\.[^.]+$", ""), kind = last.startsWith("psp/") ? "PSP/" : last.startsWith("n3ds/") || last.startsWith("3ds/") ? "3DS/" : null;
    return p -> kind != null ? p.startsWith(kind) : p.substring(p.lastIndexOf('/') + 1).startsWith(name + ".");
  }
  private List<Row> rows() {
    List<Row> l = rows;
    if (l != null) return l;
    l = new ArrayList<>();
    try { for (String s : new String(Files.readAllBytes(list.toPath()), StandardCharsets.UTF_8).split("\n")) { String[] p = s.split("\t"); if (p.length == 3) l.add(new Row(p[0], p[1], Long.parseLong(p[2]))); } }
    catch (IOException | RuntimeException e) { /* none yet */ }
    return rows = l;
  }
  private Map<String, String> art() {
    Map<String, String> m = art;
    if (m != null) return m;
    m = new TreeMap<>();
    try { for (String s : new String(Files.readAllBytes(pictures.toPath()), StandardCharsets.UTF_8).split("\n")) { String[] p = s.split("\t"); if (p.length == 2) m.put(p[0], p[1]); } }
    catch (IOException | RuntimeException e) { /* none yet */ }
    return art = m;
  }
  /** Where the player's own picture of a game is in the folder, or null. Not on the main thread. */
  String picture(Games.Game g) { return own(g, Match::picture); }
  /** Where the list of ratings for a console is in the folder, or null. Not on the main thread. */
  String ratings(String console) { return art().get("ratings/" + console + ".tsv"); }
  /** And a clip of it. */
  String clip(Games.Game g) { return own(g, Match::clip); }
  private String own(Games.Game g, java.util.function.Predicate<String> kind) {
    Map<String, String> m = art();
    List<String> l = new ArrayList<>();
    for (String k : m.keySet()) if (kind.test(k)) l.add(k);
    String p = l.isEmpty() ? null : Match.own(g.sys.id, g.file.getName(), l);
    return p == null ? null : m.get(p);
  }

  /** The games on the Portal and those in the folder as one list. Not on the main thread. */
  List<Games.Game> merge(List<Games.Game> here) {
    folder = link();
    if (folder == null) return here;
    if (!folder.equals(kept.getString("folder", null))) { list.delete(); pictures.delete(); rows = new ArrayList<>(); art = new TreeMap<>(); looked = 0; kept.edit().putString("folder", folder).apply(); }
    Map<String, Games.Game> by = new HashMap<>();
    for (Games.Game g : here) by.put(g.path, g);
    List<Games.Game> out = new ArrayList<>(here);
    for (Row r : rows()) {
      Games.Game g = by.get(r.path);
      if (g != null) g.id = r.id;
      else if ((g = Games.far(r.path, r.id, r.size)) != null) out.add(g);
    }
    return out;
  }

  boolean linked() { return folder != null; }
  /** Whether the player asked for a look that is still going on. */
  boolean checking() { return asked; }
  private volatile boolean asked;
  /** Asks the folder what is in it, unless that was done less than gap ago; at once when it is the player who asks. */
  void look(long gap, boolean player) {
    long t = SystemClock.elapsedRealtime();
    if (folder == null) return;
    if (player) { asked = true; told.moved(); }
    if (looking || !player && looked != 0 && t - looked < gap) return;
    looking = true; looked = t;
    seek.execute(() -> {
      int fresh = 0; boolean reached = false;
      long began = SystemClock.elapsedRealtime();
      try {
        Map<String, String> seen = new TreeMap<>();
        List<Row> l = listing(folder, seen);
        StringBuilder b = new StringBuilder(), old = new StringBuilder();
        for (Row r : l) b.append(r.path).append('\t').append(r.id).append('\t').append(r.size).append('\n');
        for (Row r : rows()) old.append(r.path).append('\t').append(r.id).append('\t').append(r.size).append('\n');
        boolean news = !b.toString().contentEquals(old);
        Set<String> had = new HashSet<>();
        for (Row r : rows()) had.add(r.path);
        for (Row r : l) if (!had.contains(r.path)) fresh++;
        reached = true;
        android.util.Log.i("Drive", "list: " + l.size() + " games, " + fresh + " new, " + (SystemClock.elapsedRealtime() - began) + " ms");
        if (news) { Files.write(list.toPath(), b.toString().getBytes(StandardCharsets.UTF_8)); rows = l; }
        if (!seen.equals(art())) {
          StringBuilder a = new StringBuilder();
          for (Map.Entry<String, String> e : seen.entrySet()) a.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
          Files.write(pictures.toPath(), a.toString().getBytes(StandardCharsets.UTF_8)); art = seen;
          ui.post(told::pictured);
        }
        if (news) ui.post(told::listed);
      } catch (IOException | RuntimeException e) { android.util.Log.i("Drive", "list: " + e); } // the last list stays
      finally {
        int n = fresh; boolean ok = reached;
        ui.post(() -> { boolean by = asked; asked = false; looking = false; told.checked(n, ok, by); }); // where look is called too, so neither misses the other
      }
    });
  }
  private static final Set<String> ART = new HashSet<>(Arrays.asList("art", "covers", "cover", "boxart", "images", "pictures", "video", "videos", "clips", "previews"));
  private static Games.Sys sys(String folder) { for (Games.Sys s : Games.ALL) for (String d : s.dirs) if (d.equalsIgnoreCase(folder.trim())) return s; return null; }
  private static void pictures(String id, String console, int deep, Map<String, String> out) throws IOException {
    for (Cloud.Item i : Cloud.list(id)) {
      if (i.folder) { Games.Sys s = sys(i.name); if (deep < 2) pictures(i.id, s != null ? s.id : console, deep + 1, out); }
      else if ((Match.picture(i.name) || Match.clip(i.name)) && i.name.indexOf('\t') < 0) out.put(console + "/" + i.name.replace('\n', ' '), i.id);
    }
  }
  private List<Row> listing(String id, Map<String, String> seen) throws IOException {
    List<Cloud.Item> top = Cloud.list(id);
    if (top.isEmpty()) throw new IOException("nothing to see: is it shared with anyone with the link?");
    boolean any = false;
    for (Cloud.Item i : top) any |= i.folder && sys(i.name) != null;
    if (!any) for (Cloud.Item i : top) if (i.folder && i.name.trim().equalsIgnoreCase("ROMs")) { top = Cloud.list(i.id); break; } // the whole folder was put inside the shared one
    Map<String, Long> sizes = new ConcurrentHashMap<>();
    for (Row r : rows()) if (r.size > 0) sizes.put(r.id, r.size);
    List<Row> l = Collections.synchronizedList(new ArrayList<>());
    Set<String> had = ConcurrentHashMap.newKeySet();
    Map<String, String> art = new ConcurrentHashMap<>();
    List<Callable<Void>> ways = new ArrayList<>(); // all folders at once: one after the other took ten seconds
    for (Cloud.Item i : top) if (i.folder) for (Games.Sys s : Games.ALL) for (String d : s.dirs) if (d.equalsIgnoreCase(i.name.trim())) ways.add(() -> { walk(i.id, d, s, 0, l, had, art); return null; });
    for (Cloud.Item i : top) if (i.folder && ART.contains(i.name.trim().toLowerCase(Locale.ROOT))) ways.add(() -> { pictures(i.id, "*", 0, art); return null; });
    for (Cloud.Item i : top) if (i.folder && i.name.trim().equalsIgnoreCase("ratings")) ways.add(() -> { for (Cloud.Item f : Cloud.list(i.id)) if (!f.folder && f.name.toLowerCase(Locale.ROOT).endsWith(".tsv") && f.name.indexOf('\t') < 0) art.put("ratings/" + f.name.toLowerCase(Locale.ROOT), f.id); return null; });
    ExecutorService four = Executors.newFixedThreadPool(8);
    try { for (Future<Void> f : four.invokeAll(ways)) f.get(); }
    catch (InterruptedException | ExecutionException e) { four.shutdownNow(); throw new IOException(e.getCause() != null ? e.getCause() : e); } // not half a list
    seen.putAll(art);
    l.sort(Comparator.comparing(r -> r.path));
    for (Row r : l) if (!sizes.containsKey(r.id)) four.execute(() -> { try { sizes.put(r.id, Cloud.size(r.id)); } catch (IOException e) { /* asked again when it is played */ } });
    four.shutdown();
    try { four.awaitTermination(3, TimeUnit.MINUTES); } catch (InterruptedException e) { throw new IOException(e); }
    List<Row> out = new ArrayList<>();
    for (Row r : l) out.add(new Row(r.path, r.id, sizes.getOrDefault(r.id, 0L)));
    return out;
  }
  private static void walk(String id, String path, Games.Sys s, int deep, List<Row> out, Set<String> had, Map<String, String> seen) throws IOException {
    for (Cloud.Item i : Cloud.list(id)) {
      String n = Cloud.safe(i.name);
      if (n == null) continue;
      if (i.folder) { if (deep < 2) walk(i.id, path + "/" + n, s, deep + 1, out, had, seen); }
      else if (Match.picture(n) || Match.clip(n)) seen.put(s.id + "/" + n, i.id); // beside its game
      else if (s.takes(n) && had.add(path + "/" + n)) out.add(new Row(path + "/" + n, i.id, 0));
    }
  }

  int state(String key) { return key.equals(now) ? COMES : waiting.contains(key) ? WAITS : NO; }
  boolean busy() { return now != null || !waiting.isEmpty(); }
  /** 0..1, and the bytes of it. */
  float part() { return all > 0 ? Math.min(1, got / (float) all) : 0; }
  long got() { return got; }
  long all() { return all; }
  void stop(String key) { if (state(key) != NO) { stopped.add(key); waiting.remove(key); told.moved(); } }

  void fetch(Games.Game g) {
    String key = g.key();
    if (g.id == null || state(key) != NO) return;
    stopped.remove(key); waiting.add(key); told.moved();
    net.execute(() -> {
      if (!waiting.remove(key) || stopped.remove(key)) return;
      got = 0; all = 0; now = key;
      String why = null; boolean done = false;
      try {
        long size = Cloud.size(g.id);
        File to = null, part = null;
        for (File r : Games.roots()) { File p = new File(new File(r, g.path).getParentFile(), "." + g.id + ".part"); if (p.length() > 0) { to = new File(r, g.path); part = p; } } // begun before
        got = part == null ? 0 : part.length(); all = size;
        ui.post(told::moved);
        File in = place(size - Math.min(size, got), g, part, to == null ? null : part.getPath().startsWith(Games.root().getPath() + "/") ? Games.root() : Games.extra());
        to = new File(in, g.path); part = new File(to.getParentFile(), "." + g.id + ".part");
        to.getParentFile().mkdirs();
        long[] drawn = {0};
        done = Cloud.fetch(g.id, part, size, n -> {
          got = n;
          long t = SystemClock.uptimeMillis();
          if (t - drawn[0] > 200) { drawn[0] = t; ui.post(told::moved); }
          return !stopped.contains(key);
        });
        if (!done) Cloud.drop(part);
        else if (!part.renameTo(to)) throw new IOException("could not keep it");
        else brought.edit().putLong(g.path, System.currentTimeMillis()).apply();
      }
      catch (NoRoom e) { why = Home.say("Thiếu chỗ trống: cần thêm ", "Not enough space: needs ") + Games.size(e.more) + Home.say("", " more"); }
      catch (Cloud.Busy e) { why = Home.say("Hôm nay file này được tải quá nhiều lần", "Google allows no more downloads of it today"); }
      catch (FileNotFoundException e) { why = Home.say("Không còn trong Google Drive, hoặc chưa chia sẻ", "No longer in Google Drive, or not shared"); looked = 0; }
      catch (IOException | RuntimeException e) { android.util.Log.w("Drive", g.path, e); why = Home.say("Mất kết nối, bấm để tải tiếp", "Connection lost, press to go on"); }
      now = null; stopped.remove(key);
      String said = why; boolean came = done;
      ui.post(() -> { if (said != null) told.failed(g, said); else if (came) told.came(key); else told.moved(); });
    });
  }

  static long free() { try { return new StatFs(Environment.getExternalStorageDirectory().getPath()).getAvailableBytes(); } catch (IllegalArgumentException e) { return 0; } }
  private static final class NoRoom extends IOException { final long more; NoRoom(long more) { this.more = more; } }

  /** How much fits in the second place. Android answers that with the room of the first, so it is found out by setting room aside. */
  private static long free(File extra) {
    File f = new File(extra, ".room");
    long n = 0;
    try (RandomAccessFile r = new RandomAccessFile(f, "rw")) {
      for (long s = 1L << 30; s >= 1 << 22; s >>= 1) try { while (n < 1L << 40) { android.system.Os.posix_fallocate(r.getFD(), n, s); n += s; } } catch (android.system.ErrnoException e) { /* less, then */ }
    } catch (IOException e) { android.util.Log.w("Drive", "extra", e); }
    Cloud.drop(f);
    return Math.max(0, n - (16 << 20)); // for its own bookkeeping
  }

  /** Where so many bytes go: the second place when there is one, else the first; begun is the one that has a part of it. When neither has the
   *  room, first what broken downloads left goes, then games. Nothing goes that is not still in the folder, was pinned, or was played last. */
  private File place(long need, Games.Game g, File part, File begun) throws NoRoom {
    File one = Games.root(), two = Games.extra();
    if (begun != null) { if (begun.equals(one)) two = null; else one = null; }
    if (two != null && free(two) >= need) return two;
    if (one != null) {
      if (free() >= need + SPARE) return one;
      told.tight();
      if (free() >= need + SPARE) return one;
    }
    for (File r : Games.roots()) for (Games.Sys s : Games.ALL) for (String d : s.dirs) {
      File[] left = new File(r, d).listFiles((in, n) -> n.startsWith(".") && n.endsWith(".part"));
      if (left != null) for (File f : left) if (!f.equals(part)) Cloud.drop(f);
    }
    long a = one == null ? 0 : free(), b = two == null ? 0 : free(two);
    List<Cloud.Old> inOne = one == null ? null : Cloud.clear(a, need, SPARE, can(one, g)), inTwo = two == null ? null : Cloud.clear(b, need, 0, can(two, g));
    if (inOne == null && inTwo == null) {
      long more = Long.MAX_VALUE;
      if (one != null) { for (Cloud.Old o : can(one, g)) a += o.size; more = need + SPARE - a; }
      if (two != null) { for (Cloud.Old o : can(two, g)) b += o.size; more = Math.min(more, need - b); }
      throw new NoRoom(more);
    }
    boolean second = inOne == null || inTwo != null && latest(inTwo) <= latest(inOne); // where what goes was unplayed the longest
    for (Cloud.Old o : second ? inTwo : inOne) {
      if (!Cloud.drop(new File(second ? two : one, o.path))) continue;
      brought.edit().remove(o.path).apply();
      String title = Match.title(new File(o.path).getName());
      ui.post(() -> told.cleared(title));
    }
    return second ? two : one;
  }
  private static long latest(List<Cloud.Old> l) { long t = 0; for (Cloud.Old o : l) t = Math.max(t, o.last); return t; }
  /** The games in one of the places that may go. */
  private List<Cloud.Old> can(File root, Games.Game forThis) {
    long latest = 0;
    Map<String, Long> there = new HashMap<>();
    for (Row r : rows()) there.put(r.path, r.size);
    String last = null;
    for (Map.Entry<String, ?> e : used.getAll().entrySet()) if (e.getKey().startsWith("game:") && (Long) e.getValue() > latest) { latest = (Long) e.getValue(); last = e.getKey().substring(5); }
    List<Cloud.Old> can = new ArrayList<>();
    for (Map.Entry<String, ?> e : brought.getAll().entrySet()) {
      String path = e.getKey();
      File f = new File(root, path);
      if (path.equals(forThis.path) || path.equals(last) || pins.contains("game:" + path) || !f.isFile() || there.getOrDefault(path, -1L) != f.length()) continue;
      can.add(new Cloud.Old(path, f.length(), Math.max((Long) e.getValue(), used.getLong("game:" + path, 0))));
    }
    return can;
  }

  /** Whether a game can leave the Portal and come again. */
  boolean canLeave(Games.Game g) { return g.here && g.id != null && brought.contains(g.path); }
  void leave(Games.Game g) { if (canLeave(g) && Cloud.drop(g.file)) brought.edit().remove(g.path).apply(); told.listed(); }
}
