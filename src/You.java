package com.kyozx.portalhome;

import android.graphics.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** The page for the player. On top the game they were playing, with a moment of it, their week, and one game for tonight; under it shelves that are
 *  put together for them: what was played last, what was put aside, and what they might like out of everything they have not tried. */
final class You extends Page {
  private static final float TOP = 446, SMALL = 250, LARGE = 306, GAP = 22, CARD_W = 548, CARD_H = 216, CARD_GAP = 26; // the top of a shelf under the name; a cover, the picked one, what is between; a wide card
  private static final float H_TOP = 124, H_HIGH = 436, MID = 1196, SIDE = 1220, RIGHT = 1824, HALF = (H_HIGH - 24) / 2; // the large card and the two beside it
  private static final int HERO = 0, COVERS = 1, CARDS = 2, MOST = 16, FEW = 3;
  private static final Set<String> SHORT = new HashSet<>(Arrays.asList("puzzle", "arcade", "racing", "sports", "fighting", "pinball", "card", "board game", "party", "shooter"));

  private final class Line {
    final int kind; final String name; final List<App> apps; int at; float y; // y: where it is on the page
    final Motion.Spring place = m.new Spring(20, 0.002f), off = m.new Spring(14, 0.3f), near = m.new Spring(18, 0.002f); // the picked one, how far it is moved, whether this is the shelf
    boolean held; // by a finger
    Line(int kind, String name, List<App> apps) { this.kind = kind; this.name = name; this.apps = apps; }
    int count() { return kind == HERO ? 3 : apps.size(); }
    App app(int i) { return kind == HERO ? i == 0 ? last : i == 2 ? tonight : null : i >= 0 && i < apps.size() ? apps.get(i) : null; }
    float high() { return kind == HERO ? H_HIGH + 84 : kind == CARDS ? CARD_H + 104 : SMALL + 100; }
    /** And what it needs more while the player is there. */
    float more() { return kind == COVERS ? (LARGE - SMALL) * near.at : 0; }
    /** How much of the larger size a cover has now. */
    float large(int i) { return near.at * Math.max(0, 1 - Math.abs(i - place.at)); }
    float size(int i) { return kind == CARDS ? CARD_W : SMALL + (LARGE - SMALL) * large(i); }
    float x(int i) { // those before it may be larger: only the two around the picked place are
      if (kind == CARDS) return GX - off.at + i * (CARD_W + CARD_GAP);
      int a = (int) Math.floor(place.at);
      return GX - off.at + i * (SMALL + GAP) + (LARGE - SMALL) * ((a < i ? large(a) : 0) + (a + 1 < i ? large(a + 1) : 0));
    }
    float over() { return Math.max(0, (kind == CARDS ? count() * (CARD_W + CARD_GAP) - CARD_GAP : count() * (SMALL + GAP) + LARGE - SMALL - GAP) - 1728); }
    float want(int i) { return Math.max(0, Math.min(over(), kind == CARDS ? i * (CARD_W + CARD_GAP) - 400 : i * (SMALL + GAP) - 560)); }
  }
  private final List<Line> lines = new ArrayList<>();
  private final Motion.Spring scroll = m.new Spring(14, 0.3f), ring = m.new Spring(20, 0.004f), up = m.new Spring(15, 0.004f); // up: 1 while the player is on top
  private final Motion.Glide mark = m.new Glide(20, 3000);
  private final Motion.Layer scene = new Motion.Layer(); private List<Bitmap> scenes = new ArrayList<>(); private String sceneOf; private long began; private float seen;
  private final RectF b = new RectF();
  private App last, tonight; private long[] week = new long[7]; private long ever;
  private int row, col; // where the player is
  You(Shelf s) { super(s); }

  private Line line() { return row < lines.size() ? lines.get(row) : null; }
  @Override App current() { Line l = line(); return l == null ? null : l.app(col); }
  @Override int place() { return row * 10_000 + col; }
  @Override String spoken() { return "Your week"; }
  @Override boolean still() { return super.still() && (line() == null || line().kind != HERO || col == 2); } // the large card shows its own
  private boolean week() { return line() != null && line().kind == HERO && col == 1; }
  void first() { row = 0; col = 0; }

  // ---- What is on it

  @Override void fill() {
    Line was = line();
    App on = current();
    Map<String, Line> had = new HashMap<>();
    for (Line l : lines) had.put(l.name, l);
    week = h.times.week(); ever = h.times.all();
    lines.clear();
    choose();
    float y = H_TOP;
    for (int q = 0; q < lines.size(); q++) {
      Line l = lines.get(q), o = had.get(l.name);
      l.y = y; y += l.high();
      if (o != null) { l.at = Page.clamp(o.at, l.count()); l.off.jump(Math.min(l.over(), o.off.at)); l.near.jump(o.near.at); l.place.jump(Math.min(o.place.at, l.count() - 1)); }
      if (was != null && l.name.equals(was.name)) row = q;
    }
    row = clamp(row, Math.max(1, lines.size()));
    Line l = line();
    int i = -1;
    if (on != null && l != null && l.kind != HERO) for (int n = 0; n < l.count(); n++) if (l.app(n).key.equals(on.key)) i = n;
    col = i >= 0 ? i : l == null ? 0 : clamp(col, l.count());
    look();
  }
  private void choose() {
    List<App> ask = new ArrayList<>(), back = new ArrayList<>(), loved = new ArrayList<>(), wished = new ArrayList<>(), fresh = new ArrayList<>();
    for (App a : h.apps) {
      if (a.act != null) ask.add(a);
      if (a.game == null) continue;
      boolean later = h.later.contains(a.key);
      if (a.used > 0) back.add(a); else if (!later) fresh.add(a);
      if (a.pinned()) loved.add(a);
      if (later) wished.add(a);
    }
    back.sort((a, z) -> Long.compare(z.used, a.used));
    wished.sort((a, z) -> Long.compare(h.later.getLong(z.key, 0), h.later.getLong(a.key, 0)));
    List<App> best = new ArrayList<>(); // not tried yet, and rated by more than a few
    Map<App, Double> worth = new HashMap<>();
    for (App a : fresh) { double w = h.worth(a.game, 20); if (w > 0) { worth.put(a, w); best.add(a); } }
    best.sort((a, z) -> Double.compare(worth.get(z), worth.get(a)));
    String like = likes(back);
    last = back.isEmpty() ? null : back.get(0);
    tonight = pick(best, like);

    if (!ask.isEmpty()) lines.add(new Line(COVERS, "Start here", ask));
    if (last != null) lines.add(new Line(HERO, "", null));
    Set<App> had = new HashSet<>(); // one game is not offered twice
    if (tonight != null) had.add(tonight);
    if (back.size() > 1) lines.add(new Line(COVERS, "Recently played", cut(back.subList(1, back.size()), MOST - 6)));
    if (!wished.isEmpty()) lines.add(new Line(COVERS, "Play later", wished));
    if (!loved.isEmpty()) lines.add(new Line(COVERS, "Favorites", loved));
    offer(CARDS, "Loved by players, new to you", best, a -> true, 8, had);
    if (like != null) offer(COVERS, "More " + like.toLowerCase(Locale.ROOT) + " games", best, a -> like.equals(kind(a)), MOST, had);
    offer(COVERS, "For a short break", best, a -> SHORT.contains(kind(a).toLowerCase(Locale.ROOT)), MOST, had);
    offer(COVERS, "Made by fans", fresh, a -> h.hack(a.game), MOST, had);
    fresh.sort((a, z) -> Long.compare(h.seen(z), h.seen(a)));
    offer(COVERS, "New in your library", fresh, a -> true, MOST, had);
  }
  private void offer(int kind, String name, List<App> from, java.util.function.Predicate<App> fits, int most, Set<App> had) {
    List<App> l = new ArrayList<>();
    for (App a : from) if (l.size() < most && !had.contains(a) && fits.test(a)) l.add(a);
    if (l.size() < FEW) return;
    had.addAll(l);
    lines.add(new Line(kind, name, l));
  }
  private static List<App> cut(List<App> l, int n) { return new ArrayList<>(l.subList(0, Math.min(n, l.size()))); }
  private String kind(App a) { Ratings.Score r = h.ratings.have(a.game); return r == null || r.by.isEmpty() ? "" : r.kind; }
  /** The kind of game the player has spent the most time with. */
  private String likes(List<App> back) {
    Map<String, Long> sum = new HashMap<>();
    for (App a : back) if (!kind(a).isEmpty() && !h.hack(a.game)) sum.merge(kind(a), h.times.of(a.key), Long::sum);
    return sum.isEmpty() ? null : Collections.max(sum.entrySet(), Map.Entry.comparingByValue()).getKey();
  }
  /** One of the best for today, another one tomorrow; every other day of the kind the player likes. */
  private App pick(List<App> best, String like) {
    List<App> l = best.subList(0, Math.min(60, best.size())), liked = new ArrayList<>();
    for (App a : l) if (kind(a).equals(like)) liked.add(a);
    Calendar c = Calendar.getInstance(); int day = c.get(Calendar.YEAR) * 366 + c.get(Calendar.DAY_OF_YEAR);
    if (day % 2 == 0 && liked.size() >= FEW) l = liked;
    return l.isEmpty() ? null : l.get(new Random(day * 7919L).nextInt(l.size()));
  }

  /** The scenes of the large card, when it is about another game. */
  private void look() {
    String key = last == null ? null : last.key;
    if (Objects.equals(key, sceneOf)) return;
    sceneOf = key; scenes = new ArrayList<>();
    if (last != null) h.covers.tile(last.game); // its cover is not on the card, but its colours are
    if (last != null) h.covers.stills(last.game, l -> { if (Objects.equals(key, sceneOf)) { if (scenes.isEmpty()) began = android.os.SystemClock.uptimeMillis(); scenes = l; s.invalidate(); } });
  }

  // ---- Steps

  @Override int move(int dx, int dy) {
    int was = place();
    Line l = line();
    if (l == null) return dy < 0 ? toBar() : Feel.END;
    if (l.kind == HERO) {
      if (dx > 0 && col == 0) col = 1;
      else if (dx < 0) col = 0;
      else if (dy > 0 && col == 1 && tonight != null) col = 2;
      else if (dy < 0 && col == 2) col = 1;
      else if (dy != 0) return step(dy, was);
    } else if (dy != 0) return step(dy, was);
    else col = clamp(col + dx, l.count());
    return was == place() ? Feel.END : Feel.MOVE;
  }
  private int step(int dy, int was) {
    if (dy < 0 && row == 0) return toBar();
    int to = clamp(row + dy, lines.size());
    if (to != row) { line().at = col; row = to; col = line().kind == HERO ? 0 : clamp(line().at, line().count()); }
    return was == place() ? Feel.END : Feel.MOVE;
  }
  @Override void press() { if (week()) s.openPast(); else super.press(); }
  @Override boolean back() { if (row == 0 && col == 0) return false; if (row == 0) col = 0; else first(); return true; }

  private void hero(int i, RectF to) { if (i == 0) to.set(GX, H_TOP, MID, H_TOP + H_HIGH); else if (i == 1) to.set(SIDE, H_TOP, RIGHT, H_TOP + HALF); else to.set(SIDE, H_TOP + HALF + 24, RIGHT, H_TOP + H_HIGH); }
  @Override boolean pick(float x, float y) {
    float py = y + scroll.at;
    if (row > 0 && y < TOP - 60) return false;
    for (int q = 0; q < lines.size(); q++) {
      Line l = lines.get(q);
      float y0 = l.y + (q > row && line().kind == COVERS ? LARGE - SMALL : 0);
      if (py < y0 - 50 || py >= y0 + l.high() + l.more() - 50) continue;
      for (int i = 0; i < l.count(); i++) {
        if (l.kind == HERO) { hero(i, b); if (!b.contains(x, py)) continue; } else if (x < l.x(i) || x >= l.x(i) + l.size(i) + GAP) continue;
        row = q; col = i; s.bar = false;
        come();
        return true;
      }
    }
    return false;
  }
  @Override void drag(float x, float y, float dx, float dy) {
    if (Math.abs(dx) <= Math.abs(dy)) return;
    for (Line l : lines) if (l.kind != HERO && y + scroll.at >= l.y - 50 && y + scroll.at < l.y + l.high() - 50) { l.held = true; l.off.jump(Math.max(0, Math.min(l.over(), l.off.at + dx))); }
  }
  @Override void drop() { for (Line l : lines) l.held = false; }
  @Override void fling(float vx, float vy) {
    if (Math.abs(vy) <= Math.abs(vx) || lines.isEmpty()) return;
    s.bar = false; row = clamp(row - (int) Math.signum(vy), lines.size()); col = line().kind == HERO ? 0 : clamp(line().at, line().count());
    come();
  }

  // ---- The picture

  @Override void draw(Canvas c) {
    Line l = line();
    if (l == null) { head.draw(c, "", "Welcome", "There are no games yet.", "", null, 96); return; }
    boolean high = l.kind == HERO;
    float on = up.go(high ? 1 : 0);
    ring.go(s.bar ? 0 : 1);
    scroll.go(high ? 0 : l.y - TOP);
    App a = current();
    if (!high && a != null) head.draw(c, a.key, a.name, a.game != null ? h.about(a) : "Press to allow", "", a.game, 96, 1 - on);
    c.save(); c.clipRect(0, Pen.mix(TOP - 64, 0, on), 1920, s.tall);
    c.translate(0, -scroll.at);
    float more = 0; // the shelf the player is at pushes those under it down a little
    for (int q = 0; q < lines.size(); q++) {
      Line o = lines.get(q);
      float near = o.near.go(q == row ? 1 : 0), y = o.y + more + s.rise(q);
      more += o.more();
      if (q == row) o.place.go(col); else if (near == 0) o.place.jump(o.at);
      if (o.kind != HERO && !o.held) o.off.go(q == row ? o.want(col) : Math.min(o.over(), o.off.at));
      if (y - scroll.at > s.tall + 40 || y + o.high() - scroll.at < (on > 0 ? 0 : TOP - 64)) continue;
      if (o.kind == HERO) hero(c, s.rise(q), near); else shelf(c, o, q == row, y, near);
    }
    c.restore();
  }
  private void shelf(Canvas c, Line l, boolean here, float y, float near) {
    pen.text(c, l.name, GX + 2, y - 24, 27, Pen.MEDIUM, Pen.white(Pen.mix(0.6f, 1, near)));
    for (int i = 0; i < l.count(); i++) {
      float large = l.large(i), z = l.size(i), x = l.x(i);
      if (x > 1920 || x + z < 0) continue;
      if (l.kind == CARDS) { float push = here && i == col ? s.push(null) * 200 : -5 * large; b.set(x + push, y + push * 0.5f, x + z - push, y + CARD_H - push * 0.5f); card(c, l.app(i), large); continue; }
      float top = y + (LARGE - z) * near; // they stand on one line
      if (here && i == col) { float push = s.push(null) * z; x += push; top += push; z -= 2 * push; }
      if (large > 0.05f) pen.shadow(c, x, top, z, large);
      b.set(x, top, x + z, top + z);
      s.tile(c, l.app(i), b, z * 0.1f);
    }
    // the ring goes from one to the next between them
    int i = (int) Math.floor(l.place.at); float k = l.place.at - i, x = Pen.mix(l.x(i), l.x(i + 1), k), z = Pen.mix(l.size(i), l.size(i + 1), k);
    if (l.kind == CARDS) { float p = here ? s.push(null) * 200 - 5 * near : 0; b.set(x + p, y + p * 0.5f, x + z - p, y + CARD_H - p * 0.5f); pen.ring(c, b, 26, near * ring.at); return; }
    float push = here ? s.push(null) * z : 0;
    b.set(x + push, y + (LARGE - z) * near + push, x + z - push, y + (LARGE - z) * near + z - push);
    pen.ring(c, b, z * 0.1f, near * ring.at);
  }
  /** A game on a surface of its own colours, in b. */
  private void card(Canvas c, App a, float near) {
    float x = b.left, y = b.top, high = b.height(), z = high - 48;
    pen.picture(c, h.covers.back(a.game), b, 26, 1); pen.block(c, b, 26, Pen.white(0.05f + 0.06f * near));
    b.set(x + 24, y + 24, x + 24 + z, y + 24 + z);
    s.tile(c, a, b, 14);
    x += z + 50;
    float w = CARD_W - z - 74, at = pen.lines(c, a.name, x, y + 62, 27, Pen.MEDIUM, Pen.WHITE, w, 2, 34);
    b.set(x, at, x + w, y + high); rated(c, a.game, x, at + 42);
  }
  /** Its stars, and under them the kind and the year. */
  private void rated(Canvas c, Games.Game g, float x, float y) {
    Ratings.Score r = h.ratings.of(g);
    if (r == null) return;
    if (r.votes > 0) {
      for (int i = 0; i < 5; i++) pen.star(c, x + 11 + i * 26, y - 7, 11, Math.max(0, Math.min(1, r.stars - i)));
      pen.text(c, String.format(Locale.ROOT, "%.1f", r.stars), x + 138, y, 22, Pen.MEDIUM, Pen.WHITE);
      y += 34;
    }
    pen.text(c, r.kind + (r.year > 0 ? (r.kind.isEmpty() ? "" : "  ·  ") + r.year : ""), x, y, 21, Pen.PLAIN, 0xB3FFFFFF);
  }

  // ---- The top

  private void hero(Canvas c, float down, float near) {
    c.save(); c.translate(0, down);
    hero(0, b); large(c);
    hero(1, b); days(c);
    hero(2, b); if (tonight != null) tonight(c);
    hero(row < lines.size() && line().kind == HERO ? col : 0, b);
    RectF at = mark.go(b);
    float push = s.push(null) * 160;
    b.set(at.left + push, at.top + push * 0.5f, at.right - push, at.bottom - push * 0.5f);
    pen.ring(c, b, 30, near * ring.at);
    c.restore();
  }
  private void large(Canvas c) {
    Games.Game g = last.game; float x = b.left + 48, y = b.top;
    pen.picture(c, h.covers.back(g), b, 30, 1);
    paint();
    scene.show(c);
    boolean on = line().kind == HERO && col == 0 && !s.bar;
    pen.text(c, "Jump back in", x, y + 66, 25, Pen.PLAIN, 0xCCFFFFFF);
    float at = pen.lines(c, last.name, x, y + 124, 46, Pen.MEDIUM, Pen.WHITE, 560, 2, 54);
    pen.text(c, h.about(last), x, at += 44, 24, Pen.PLAIN, 0xCCFFFFFF);
    String tip = h.notes.tip(last.key);
    Ratings.Score r = h.ratings.of(g);
    String words = !tip.isEmpty() ? tip : r == null ? "" : r.words;
    if (!words.isEmpty()) pen.lines(c, words, x, at + 46, 23, Pen.PLAIN, 0xB3FFFFFF, 560, 3, 31);
    // what Cross does
    float w = pen.wide(g.here ? "Continue" : "Download and play", 26, Pen.MEDIUM) + 96, t = b.bottom - 88;
    pen.block(c, x, t, x + w, t + 56, 28, on ? Pen.WHITE : 0x33FFFFFF);
    int ink = on ? 0xFF14161F : Pen.WHITE;
    pen.cross(c, x + 36, t + 28, ink); pen.text(c, g.here ? "Continue" : "Download and play", x + 64, t + 37, 26, Pen.MEDIUM, ink);
  }
  /** The moment of the game at the right of the large card; drawn by itself, since it moves while nothing else does. */
  private void paint() {
    hero(0, b);
    Outline o = new Outline(); o.setRoundRect(Math.round(b.left), Math.round(b.top), Math.round(b.right), Math.round(b.bottom), 30);
    scene.node.setOutline(o); scene.node.setClipToOutline(true);
    long t = android.os.SystemClock.uptimeMillis() - began; seen = scenes.isEmpty() ? 0 : Motion.ease(t / 700f);
    scene.look(seen, 0, 1);
    scene.record(s.tall, k -> {
      if (scenes.isEmpty()) return;
      Bitmap one = scenes.get(0); float w = Math.min(780, H_HIGH * one.getWidth() / one.getHeight()), left = MID - w; RectF to = new RectF(left, H_TOP, MID, H_TOP + H_HIGH);
      k.saveLayer(left, H_TOP, MID, H_TOP + H_HIGH, null);
      Film.scenes(k, pen.p, scenes, t, to);
      pen.melt(k, to, 0.6f);
      k.restore();
    });
  }
  /** The next moment of it, while the rest of the page stands still. */
  @Override void still(boolean anew) { if (!anew && last != null && up.at > 0 && scenes.size() > 0) { RectF was = new RectF(b); paint(); b.set(was); } }

  private void days(Canvas c) {
    float x = b.left + 34, y = b.top; long sum = 0, high = 1;
    for (long d : week) { sum += d; high = Math.max(high, d); }
    pen.block(c, b, 30, 0x66101424);
    pen.text(c, "Your week", x, y + 54, 24, Pen.PLAIN, 0xB3FFFFFF);
    pen.text(c, sum < 60_000 ? "Nothing yet" : Times.words(sum), x, y + 112, 44, Pen.MEDIUM, Pen.WHITE);
    pen.text(c, "All time  " + Times.words(ever), x, y + 158, 22, Pen.PLAIN, 0x99FFFFFF);
    Calendar day = Calendar.getInstance(); day.add(Calendar.DATE, -6);
    SimpleDateFormat letter = new SimpleDateFormat("EEEEE", Locale.ENGLISH);
    for (int i = 0; i < 7; i++) {
      float l = b.right - 292 + i * 36, floor = y + 146;
      pen.block(c, l, floor - 98, l + 22, floor, 8, 0x1FFFFFFF);
      if (week[i] > 0) pen.block(c, l, floor - Math.max(12, 98f * week[i] / high), l + 22, floor, 8, i == 6 ? Pen.WHITE : 0xB3FFFFFF);
      pen.text(c, letter.format(day.getTime()), l + 11, floor + 28, 18, i == 6 ? Pen.MEDIUM : Pen.PLAIN, i == 6 ? Pen.WHITE : 0x80FFFFFF, Paint.Align.CENTER);
      day.add(Calendar.DATE, 1);
    }
    pen.chevron(c, b.right - 34, y + 102, 0x80FFFFFF);
  }
  private void tonight(Canvas c) {
    float x = b.left + 26, y = b.top, z = b.height() - 52;
    pen.picture(c, h.covers.back(tonight.game), b, 30, 1); pen.block(c, b, 30, 0x0FFFFFFF);
    RectF to = new RectF(x, y + 26, x + z, y + 26 + z);
    s.tile(c, tonight, to, 15);
    x += z + 28;
    pen.text(c, "A game for tonight", x, y + 46, 22, Pen.PLAIN, 0xCCFFFFFF);
    float at = pen.lines(c, tonight.name, x, y + 84, 27, Pen.MEDIUM, Pen.WHITE, b.right - x - 26, 2, 32);
    rated(c, tonight.game, x, at + 34);
  }
}
