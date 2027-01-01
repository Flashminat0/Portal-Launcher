package com.kyozx.portalhome;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.util.LruCache;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/** The pictures of the games: the one chosen here, else the player's own in Google Drive, else the box from libretro's free collection, else
 *  the name on the console's colour; a hack has its own in the player's list of hacks. One is fetched when its game comes on the screen, and only
 *  once: then it stays. Only what failed is asked for again, after half an hour, and what was not there after a week, or when the player asks.
 *  Should there be more than 60 MB of them, or little room on the Portal, those not seen for the longest go; never the home screen's. */
final class Covers {
  private static final String FROM = "https://thumbnails.libretro.com/";
  private static final int TILE = 256, BIG = 640;
  private static final long MOST = 60_000_000L, WAIT = 30 * 60_000L; // room for some hundred games; until what failed is asked again
  private static final long DAY = 24 * 3600_000L;
  private final Context c;
  private final Runnable ready; // on the main thread, when a picture has come
  private final File dir;
  private final SharedPreferences kept; // games without a cover, with the day it was looked for, and the colours
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final ExecutorService disk = Executors.newSingleThreadExecutor(), net = Executors.newSingleThreadExecutor(), drive = Executors.newFixedThreadPool(4);
  private final java.util.function.Function<Games.Game, String> own; // the player's picture in Google Drive
  private final Hacks hacks;
  private final Set<String> asked = new HashSet<>();
  private final Map<String, Long> failed = new ConcurrentHashMap<>(); // no network, or no answer: when
  private final LruCache<String, Bitmap> tiles = new LruCache<String, Bitmap>(48 << 10) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount() >> 10; } };
  private final LruCache<Integer, Bitmap> backs = new LruCache<>(6);
  private String bigKey; private Bitmap big;

  Covers(Context c, java.util.function.Function<Games.Game, String> own, Hacks hacks, Runnable ready) {
    this.c = c; this.own = own; this.hacks = hacks; this.ready = ready;
    dir = new File(c.getFilesDir(), "covers"); dir.mkdirs();
    kept = c.getSharedPreferences("covers", 0);
    if (kept.getInt("asks", 0) < 2) { // what was noted as missing before the server was asked twice may well be there
      SharedPreferences.Editor e = kept.edit().putInt("asks", 2);
      for (Map.Entry<String, ?> x : kept.getAll().entrySet()) if (x.getValue() instanceof Long) e.remove(x.getKey());
      e.apply();
    }
  }

  /** The square picture of a game: at once the one in memory, else the name, and the cover as soon as it is read. */
  Bitmap tile(Games.Game g) {
    Bitmap b = tiles.get(g.key());
    if (b != null) return b;
    if (asked.add(g.key())) disk.execute(() -> read(g));
    b = tiles.get("name " + g.key());
    if (b == null) tiles.put("name " + g.key(), b = file(g).exists() ? plain(g.sys.color) : named(g.title, g.sys.name, g.sys.color)); // the name only where there may be no cover
    return b;
  }
  /** What stood in a cover's place, while it is still coming into view; else null. */
  Bitmap before(Games.Game g) {
    Long t = came.get(g.key());
    if (t == null) return null;
    if (SystemClock.uptimeMillis() - t > 400) { came.remove(g.key()); return null; }
    return tiles.get("name " + g.key());
  }
  /** Milliseconds since a cover came. */
  float age(Games.Game g) { Long t = came.get(g.key()); return t == null ? 1e6f : SystemClock.uptimeMillis() - t; }
  private final Map<String, Long> came = new HashMap<>();
  private static Bitmap plain(int color) { Bitmap b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888); b.eraseColor(Color.rgb(Color.red(color) * 2 / 5, Color.green(color) * 2 / 5, Color.blue(color) * 2 / 5)); return b; }
  /** What lies behind the home screen for a game, in its cover's colour. */
  Bitmap back(Games.Game g) {
    int color = g.tint != 0 ? g.tint : g.sys.color, other = g.tint != 0 ? g.other : 0, k = color * 31 + other;
    Bitmap b = backs.get(k);
    if (b == null) backs.put(k, b = other == 0 ? Tiles.backdrop(color) : Tiles.backdrop(color, other));
    return b;
  }
  /** The whole cover, kept for one game only; null until it is read or when there is none. */
  Bitmap big(Games.Game g) {
    if (g.key().equals(bigKey)) return big;
    bigKey = g.key(); big = null;
    disk.execute(() -> {
      Bitmap b = file(g).exists() ? BitmapFactory.decodeFile(file(g).getPath()) : null;
      ui.post(() -> { if (b != null && g.key().equals(bigKey)) { big = b; ready.run(); } });
    });
    return null;
  }

  private static String name(String key) { return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)) + ".jpg"; }
  private File file(Games.Game g) { return new File(dir, name(g.key())); }

  private void read(Games.Game g) {
    Bitmap b = file(g).exists() ? BitmapFactory.decodeFile(file(g).getPath()) : null;
    if (b != null) { file(g).setLastModified(System.currentTimeMillis()); show(g, b); } // seen today
    String mine = own.apply(g), from = kept.getString("from " + g.key(), null);
    Hacks.Hack h = mine == null ? hacks.of(g) : null;
    String id = h != null && h.coverSize > 0 ? h.id() : mine;
    if (id == null || CHOSEN.equals(from) || b != null && id.equals(from)) { if (b == null | afresh.remove(g.key())) look(g); return; }
    afresh.remove(g.key());
    if (waits(g.key())) return;
    drive.execute(() -> {
      try {
        byte[] p = mine == null ? Cloud.piece(h.pack, h.cover, h.coverSize) : Cloud.small(id, 12 << 20);
        Bitmap n = small(p);
        if (n == null) throw new IOException("not a picture");
        keep(g, n);
        kept.edit().putString("from " + g.key(), id).apply();
        show(g, n);
      } catch (IOException | RuntimeException | OutOfMemoryError e) { android.util.Log.i("Covers", g.title + " in Drive: " + e); if (b == null && h == null) look(g); else failed.put(g.key(), System.currentTimeMillis()); }
    });
  }
  private boolean waits(String what) { Long t = failed.get(what); return t != null && System.currentTimeMillis() - t < WAIT; }
  /** The player asks: what failed or was not there is asked for once more. */
  void retry() {
    failed.clear(); asked.clear();
    SharedPreferences.Editor e = kept.edit();
    for (Map.Entry<String, ?> x : kept.getAll().entrySet()) if (x.getValue() instanceof Long) e.remove(x.getKey());
    e.apply();
  }
  private final Set<String> afresh = ConcurrentHashMap.newKeySet();
  /** Everything of one game once more, also when it was all there, and instead of a picture chosen here. The old cover shows until the new one is in. */
  void refresh(Games.Game g) {
    afresh.add(g.key());
    disk.execute(() -> {
      Hacks.Hack h = hacks.of(g);
      for (String s : new String[] {"Titles", "Snaps", h == null ? "" : h.pack + h.scenes}) { Cloud.drop(new File(dir, name(g.key() + "#" + s))); failed.remove(s + " " + g.key()); failed.remove(name(g.key() + "#" + s)); }
      failed.remove(g.key());
      kept.edit().remove("from " + g.key()).remove(g.key()).remove("Titles " + g.key()).remove("Snaps " + g.key()).commit();
      ui.post(() -> { asked.remove(g.key()); tiles.remove(g.key()); ready.run(); });
    });
  }
  private static final String CHOSEN = "chosen";
  /** A picture of any size, no larger than is needed. */
  private static Bitmap small(byte[] p) {
    BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
    BitmapFactory.decodeByteArray(p, 0, p.length, o);
    o.inJustDecodeBounds = false; o.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.max(o.outWidth, o.outHeight) / BIG)));
    return BitmapFactory.decodeByteArray(p, 0, p.length, o);
  }
  private void show(Games.Game g, Bitmap cover) {
    Bitmap t = square(cover);
    int[] two = Tiles.ofCover(t, g.sys.color);
    ui.post(() -> {
      g.tint = two[0]; g.other = two[1]; if (tiles.get(g.key()) == null) came.put(g.key(), SystemClock.uptimeMillis()); tiles.put(g.key(), t); asked.remove(g.key()); // read again should memory let go of it
      if (g.key().equals(bigKey)) bigKey = null; // read again
      ready.run();
    });
  }

  /** Looks online when there is a network, and again after a week for a game that had none. */
  private void look(Games.Game g) {
    long last = kept.getLong(g.key(), 0), now = System.currentTimeMillis();
    if (last <= now && now - last < 7 * DAY || waits(g.key())) return;
    net.execute(() -> {
      try {
        String name = Match.best(g.file.getName(), list(g.art));
        if (name == null) { kept.edit().putLong(g.key(), now).apply(); return; }
        byte[] png = picture(g.art, "Boxarts", name);
        Bitmap b = BitmapFactory.decodeByteArray(png, 0, png.length);
        if (b == null) throw new IOException("not a picture: " + name);
        keep(g, b);
        show(g, b);
      } catch (IOException | RuntimeException e) {
        android.util.Log.i("Covers", g.title + ": " + e); failed.put(g.key(), System.currentTimeMillis());
      }
    });
  }
  /** The server may remember an address as missing for days although it has the picture. Asked with the day behind it, it looks again. */
  private static byte[] picture(String art, String kind, String name) throws IOException {
    String at = FROM + Uri.encode(art) + "/Named_" + kind + "/" + Uri.encode(name, ",") + ".png";
    for (String s : new String[] {at, at + "?" + System.currentTimeMillis() / DAY})
      try { return get(s, 8 << 20); } catch (FileNotFoundException e) { /* the next one */ }
    String first = name.replaceAll(" \\(Rev [^)]*\\)", ""); // a later printing looks like the first
    if (!first.equals(name)) return picture(art, kind, first);
    throw new FileNotFoundException(kind + ": " + name);
  }
  private final ExecutorService scene = Executors.newFixedThreadPool(2), second = Executors.newFixedThreadPool(2); // not in the covers' line: the player waits for these
  private final Map<String, List<java.util.function.Consumer<List<Bitmap>>>> looking = new HashMap<>();
  /** A game's title and a scene from it, for a look at it. What is found goes the way of the other covers. Told twice when the title is here first. */
  void stills(Games.Game g, java.util.function.Consumer<List<Bitmap>> then) {
    String key = g.key();
    synchronized (looking) {
      List<java.util.function.Consumer<List<Bitmap>>> w = looking.get(key);
      if (w != null) { w.add(then); return; } // on their way already
      looking.put(key, new ArrayList<>(Collections.singletonList(then)));
    }
    scene.execute(() -> {
      List<Bitmap> l = new ArrayList<>();
      try {
        Hacks.Hack h = hacks.of(g);
        if (h != null && h.count > 0) scenes(g, h, l);
        else {
          Future<Bitmap> snap = second.submit(() -> still(g, "Snaps"));
          Bitmap title = still(g, "Titles");
          if (title != null) { l.add(title); if (!snap.isDone()) tell(key, new ArrayList<>(l), false); }
          Bitmap b = snap.get();
          if (b != null) l.add(b);
        }
      } catch (InterruptedException | ExecutionException | RuntimeException e) { android.util.Log.i("Covers", g.title + ": " + e); }
      tell(key, l, true);
    });
  }
  private void tell(String key, List<Bitmap> l, boolean all) {
    ui.post(() -> {
      List<java.util.function.Consumer<List<Bitmap>>> w;
      synchronized (looking) { w = all ? looking.remove(key) : new ArrayList<>(looking.get(key)); }
      for (java.util.function.Consumer<List<Bitmap>> t : w) t.accept(l);
    });
  }
  private Bitmap still(Games.Game g, String kind) {
    try {
      File f = new File(dir, name(g.key() + "#" + kind));
      Bitmap b = f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
      if (b != null) f.setLastModified(System.currentTimeMillis());
      else {
        if (System.currentTimeMillis() - kept.getLong(kind + " " + g.key(), 0) < 7 * DAY || waits(kind + " " + g.key())) return null;
        String n = Match.best(g.file.getName(), list(g.art));
        byte[] p = n == null ? null : picture(g.art, kind, n);
        b = p == null ? null : BitmapFactory.decodeByteArray(p, 0, p.length);
        if (b == null) throw new FileNotFoundException(kind);
        write(f, p);
      }
      return b.getHeight() > b.getWidth() ? Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight() / 2) : b; // two screens, one over the other: the upper one
    }
    catch (FileNotFoundException e) { kept.edit().putLong(kind + " " + g.key(), System.currentTimeMillis()).apply(); }
    catch (IOException | RuntimeException e) { android.util.Log.i("Covers", g.title + " " + kind + ": " + e); failed.put(kind + " " + g.key(), System.currentTimeMillis()); }
    return null;
  }
  /** A hack's scenes, which are one picture with all of them one under the other. */
  private void scenes(Games.Game g, Hacks.Hack h, List<Bitmap> l) {
    File f = new File(dir, name(g.key() + "#" + h.pack + h.scenes));
    try {
      Bitmap b = f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
      if (b != null) f.setLastModified(System.currentTimeMillis());
      else {
        if (waits(f.getName())) return;
        byte[] p = Cloud.piece(h.pack, h.scenes, h.scenesSize);
        b = BitmapFactory.decodeByteArray(p, 0, p.length);
        if (b == null) throw new IOException("not a picture");
        write(f, p);
      }
      int tall = b.getHeight() / h.count;
      for (int i = 0; i < h.count; i++) l.add(Bitmap.createBitmap(b, 0, i * tall, b.getWidth(), tall));
    } catch (IOException | RuntimeException e) { android.util.Log.i("Covers", g.title + " scenes: " + e); failed.put(f.getName(), System.currentTimeMillis()); }
  }

  /** Looks again, now that there may be a network. */
  void again() { asked.clear(); }
  private volatile Set<String> stay = new HashSet<>(); // the files of the games on the home screen
  /** Which games keep their covers whatever happens; of the others the longest unseen go when there are too many. */
  void tidy(List<Games.Game> home) {
    Set<String> s = new HashSet<>();
    for (Games.Game g : home) s.add(file(g).getName());
    stay = s;
    disk.execute(() -> drop(0, MOST));
  }
  /** The Portal is short of room: everything that can come again goes. Not on the main thread. */
  void lighten() { drop(Long.MAX_VALUE, 0); }
  private synchronized void drop(long since, long most) {
    Set<String> chosen = new HashSet<>();
    for (Map.Entry<String, ?> e : kept.getAll().entrySet()) if (CHOSEN.equals(e.getValue()) && e.getKey().startsWith("from ")) chosen.add(name(e.getKey().substring(5)));
    File[] in = dir.listFiles((d, n) -> n.endsWith(".jpg"));
    if (in == null) return;
    List<Cloud.Old> l = new ArrayList<>();
    for (File f : in) if (!stay.contains(f.getName()) && !chosen.contains(f.getName())) l.add(new Cloud.Old(f.getName(), f.length(), f.lastModified()));
    for (Cloud.Old o : Cloud.stale(l, since, most)) Cloud.drop(new File(dir, o.path));
  }

  /** The pictures in Google Drive are others now: each is looked at once more when it is next on the screen. */
  void anew() { asked.clear(); tiles.evictAll(); bigKey = null; ready.run(); }

  private final Map<String, List<String>> lists = new HashMap<>();
  private List<String> list(String art) throws IOException { synchronized (lists) { return listed(art); } } // one asks, the others wait for it
  private List<String> listed(String art) throws IOException {
    List<String> l = lists.get(art);
    if (l != null) return l;
    File f = new File(dir, art + ".txt");
    if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 30 * DAY) {
      StringBuilder names = new StringBuilder();
      try {
        Matcher m = Pattern.compile("href=\"([^\"]+)\\.png\"").matcher(new String(get(FROM + Uri.encode(art) + "/Named_Boxarts/", 16 << 20), StandardCharsets.UTF_8));
        while (m.find()) names.append(Uri.decode(m.group(1))).append('\n');
        if (names.length() == 0) throw new IOException("no list of covers");
        write(f, names.toString().getBytes(StandardCharsets.UTF_8));
      } catch (IOException e) { if (!f.exists()) throw e; } // an old list is better than none
    }
    l = Arrays.asList(new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).split("\n"));
    lists.put(art, l);
    return l;
  }

  private static byte[] get(String from, int most) throws IOException {
    HttpURLConnection u = (HttpURLConnection) new URL(from).openConnection();
    u.setConnectTimeout(10000); u.setReadTimeout(20000);
    boolean whole = false;
    try {
      if (u.getResponseCode() == 404) throw new FileNotFoundException("HTTP 404");
      if (u.getResponseCode() != 200) throw new IOException("HTTP " + u.getResponseCode());
      ByteArrayOutputStream o = new ByteArrayOutputStream();
      try (InputStream in = u.getInputStream()) { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > most) throw new IOException("too big"); } }
      whole = true; return o.toByteArray();
    } finally { if (!whole) u.disconnect(); } // one read to its end serves the next picture too
  }
  private static void write(File to, byte[] b) throws IOException {
    File part = new File(to.getPath() + ".part");
    try (FileOutputStream o = new FileOutputStream(part)) { o.write(b); }
    if (!part.renameTo(to)) throw new IOException("not kept");
  }
  private void keep(Games.Game g, Bitmap b) throws IOException {
    float k = Math.min(1, BIG / (float) Math.max(b.getWidth(), b.getHeight()));
    Bitmap s = Bitmap.createBitmap(Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), Bitmap.Config.ARGB_8888);
    Canvas v = new Canvas(s);
    v.drawColor(0xFF1C1F2A); // a cover with see-through corners
    v.drawBitmap(b, null, new Rect(0, 0, s.getWidth(), s.getHeight()), new Paint(Paint.FILTER_BITMAP_FLAG));
    ByteArrayOutputStream o = new ByteArrayOutputStream();
    s.compress(Bitmap.CompressFormat.JPEG, 85, o);
    write(file(g), o.toByteArray());
  }

  /** A picture of the player's own for a game. Not on the main thread. */
  void take(Games.Game g, Uri from) throws IOException {
    Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), from), (d, info, s) -> {
      d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
      float k = BIG / (float) Math.max(info.getSize().getWidth(), info.getSize().getHeight());
      if (k < 1) d.setTargetSize(Math.max(1, Math.round(info.getSize().getWidth() * k)), Math.max(1, Math.round(info.getSize().getHeight() * k)));
    });
    keep(g, b);
    kept.edit().putString("from " + g.key(), CHOSEN).apply();
    show(g, b);
  }

  /** A cover filling a square: cut when it nearly is one, else whole over itself, large and dark. */
  static Bitmap square(Bitmap b) {
    Bitmap out = Bitmap.createBitmap(TILE, TILE, Bitmap.Config.ARGB_8888);
    Canvas v = new Canvas(out);
    Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    float w = b.getWidth(), h = b.getHeight(), fill = TILE / Math.min(w, h), fit = TILE / Math.max(w, h);
    boolean near = Math.max(w, h) / Math.min(w, h) < 1.28f;
    if (!near) { // blurred by going through a tiny picture
      Bitmap tiny = Bitmap.createScaledBitmap(b, 12, 12, true);
      v.drawBitmap(tiny, null, new RectF(0, 0, TILE, TILE), p);
      v.drawColor(0x66000008);
    }
    float k = near ? fill : fit;
    v.drawBitmap(b, null, new RectF((TILE - w * k) / 2, (TILE - h * k) / 2, (TILE + w * k) / 2, (TILE + h * k) / 2), p);
    return out;
  }
  /** A tile with words on a colour, for what has no picture. */
  static Bitmap named(String title, String under, int color) {
    Bitmap b = Bitmap.createBitmap(TILE, TILE, Bitmap.Config.ARGB_8888);
    Canvas v = new Canvas(b);
    Paint p = new Paint(); p.setDither(true);
    float[] h = new float[3]; Color.colorToHSV(color, h);
    p.setShader(new LinearGradient(0, 0, TILE, TILE, Color.HSVToColor(new float[] {h[0], h[1], Math.min(1, h[2] * 1.15f)}), Color.HSVToColor(new float[] {(h[0] + 20) % 360, h[1], h[2] * 0.45f}), Shader.TileMode.CLAMP));
    v.drawPaint(p);
    TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG); t.setColor(0xFFFFFFFF); t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    StaticLayout s = null;
    for (int size = 42; size >= 24; size -= 3) { // as large as fits
      t.setTextSize(size);
      s = StaticLayout.Builder.obtain(title, 0, title.length(), t, TILE - 40).setMaxLines(size > 24 ? 9 : 5).setEllipsize(TextUtils.TruncateAt.END).build();
      float widest = 0; for (String w : title.split(" ")) widest = Math.max(widest, t.measureText(w));
      if (s.getHeight() <= TILE - 84 && widest <= TILE - 40) break;
    }
    v.save(); v.translate(20, 22); s.draw(v); v.restore();
    t.setTextSize(21); t.setColor(0xB3FFFFFF); t.setTypeface(Typeface.DEFAULT);
    v.drawText(under, 20, TILE - 20, t);
    return b;
  }
}
