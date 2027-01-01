package com.kyozx.portalhome;

import android.graphics.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** The page for the player: shelves of what was played last, the favorites, what is for later and what is still new, and how much was played. */
final class You extends Page {
  private static final float TOP = 446, SMALL = 250, LARGE = 306, GAP = 22, ROW = 412; // the top of the first shelf; a cover, the picked one, what is between; from shelf to shelf
  private static final int LAST = 10, NEW = 16; // on a shelf
  private final class Line {
    final String name; final List<App> apps; int at; // where the player was on it
    final Motion.Spring place = m.new Spring(20, 0.002f), off = m.new Spring(14, 0.3f), near = m.new Spring(18, 0.002f); // the picked one, how far it is moved, whether this is the shelf
    boolean held; // by a finger
    Line(String name, List<App> apps) { this.name = name; this.apps = apps; }
    /** The strip with the play time has nothing to step through. */
    boolean strip() { return apps == null; }
    int count() { return strip() ? 1 : apps.size(); }
    App app(int i) { return !strip() && i >= 0 && i < apps.size() ? apps.get(i) : null; }
    /** How much of the larger size a cover has now. */
    float large(int i) { return near.at * Math.max(0, 1 - Math.abs(i - place.at)); }
    float size(int i) { return SMALL + (LARGE - SMALL) * large(i); }
    float x(int i) { // those before it may be larger: only the two around the picked place are
      int a = (int) Math.floor(place.at);
      return GX - off.at + i * (SMALL + GAP) + (LARGE - SMALL) * ((a < i ? large(a) : 0) + (a + 1 < i ? large(a + 1) : 0));
    }
  }
  private final List<Line> lines = new ArrayList<>();
  private final Motion.Spring scroll = m.new Spring(15, 0.3f), ring = m.new Spring(20, 0.004f);
  private final RectF b = new RectF();
  private App most; private long[] week = new long[7]; private long ever;
  private int row, col; // where the player is
  You(Shelf s) { super(s); }

  private Line line() { return row < lines.size() ? lines.get(row) : null; }
  @Override App current() { Line l = line(); return l == null ? null : l.app(col); }
  @Override int place() { return row * 10_000 + col; }
  @Override String spoken() { return Home.say("Thời gian chơi", "Your play time"); }
  void first() { row = 0; col = 0; }

  @Override void fill() {
    Line was = line();
    App on = current();
    Map<String, Line> had = new HashMap<>();
    for (Line l : lines) had.put(l.name, l);
    List<App> back = new ArrayList<>(), loved = new ArrayList<>(), wished = new ArrayList<>(), fresh = new ArrayList<>(), ask = new ArrayList<>();
    most = null;
    for (App a : h.apps) {
      if (a.act != null) ask.add(a);
      if (a.game == null) continue;
      boolean later = h.later.contains(a.key);
      if (a.used > 0) back.add(a); else if (!later) fresh.add(a);
      if (a.pinned()) loved.add(a);
      if (later) wished.add(a);
      if (h.times.of(a.key) > (most == null ? 0 : h.times.of(most.key))) most = a;
    }
    back.sort((a, z) -> Long.compare(z.used, a.used));
    wished.sort((a, z) -> Long.compare(h.later.getLong(z.key, 0), h.later.getLong(a.key, 0)));
    fresh.sort((a, z) -> Long.compare(h.seen(z), h.seen(a)));
    week = h.times.week(); ever = h.times.all();
    lines.clear();
    add(Home.say("Bắt đầu", "Start here"), ask, ask.size());
    add(Home.say("Chơi tiếp", "Jump back in"), back, LAST);
    add(Home.say("Yêu thích", "Favorites"), loved, loved.size());
    add(Home.say("Chơi sau", "Play later"), wished, wished.size());
    add(Home.say("Chưa chơi", "Not played yet"), fresh, NEW);
    if (ever > 0 && !back.isEmpty()) lines.add(new Line(spoken(), null));
    for (int q = 0; q < lines.size(); q++) {
      Line l = lines.get(q), o = had.get(l.name);
      if (o != null) { l.at = o.at; l.off.jump(o.off.at); l.near.jump(o.near.at); l.place.jump(o.place.at); }
      if (was != null && l.name.equals(was.name)) row = q;
    }
    row = clamp(row, Math.max(1, lines.size()));
    int i = -1;
    Line l = line();
    if (on != null && l != null && !l.strip()) for (int n = 0; n < l.count(); n++) if (l.app(n).key.equals(on.key)) i = n;
    col = i >= 0 ? i : l == null ? 0 : clamp(col, l.count());
  }
  private void add(String name, List<App> apps, int most) { if (!apps.isEmpty()) lines.add(new Line(name, new ArrayList<>(apps.subList(0, Math.min(most, apps.size()))))); }

  @Override int move(int dx, int dy) {
    int was = place();
    if (dy < 0 && row == 0) return toBar();
    if (lines.isEmpty()) return Feel.END;
    if (dy != 0) { int to = clamp(row + dy, lines.size()); if (to != row) { line().at = col; row = to; col = clamp(line().at, line().count()); } }
    else col = clamp(col + dx, line().count());
    return was == place() ? Feel.END : Feel.MOVE;
  }
  @Override void press() { Line l = line(); if (l != null && l.strip()) s.openPast(); else super.press(); }
  @Override boolean back() { if (row == 0 && col == 0) return false; if (row == 0) col = 0; else first(); return true; }

  private int lineAt(float y) { int q = (int) Math.floor((y - TOP + 50 + row * ROW) / ROW); return y < TOP - 50 || q < 0 || q >= lines.size() ? -1 : q; }
  @Override boolean pick(float x, float y) {
    int q = lineAt(y), i = 0;
    if (q < 0) return false;
    Line l = lines.get(q);
    if (!l.strip()) { i = -1; for (int n = 0; n < l.count(); n++) if (x >= l.x(n) && x < l.x(n) + l.size(n) + GAP) i = n; }
    if (i < 0) return false;
    row = q; col = i; s.bar = false;
    come();
    return true;
  }
  @Override void drag(float x, float y, float dx, float dy) {
    if (Math.abs(dx) <= Math.abs(dy)) return;
    int q = lineAt(y);
    if (q >= 0 && !lines.get(q).strip()) { Line l = lines.get(q); l.held = true; l.off.jump(Math.max(0, Math.min(over(l), l.off.at + dx))); }
  }
  @Override void drop() { for (Line l : lines) l.held = false; }
  @Override void fling(float vx, float vy) {
    if (Math.abs(vy) <= Math.abs(vx) || lines.isEmpty()) return;
    s.bar = false; row = clamp(row - (int) Math.signum(vy), lines.size()); col = clamp(line().at, line().count());
    come();
  }
  private static float over(Line l) { return Math.max(0, l.count() * (SMALL + GAP) + LARGE - SMALL - GAP - 1728); }

  @Override void draw(Canvas c) {
    Line l = line();
    if (l == null) { head.draw(c, "", Home.say("Chào bạn", "Welcome"), Home.say("Chưa có trò chơi nào.", "There are no games yet."), "", null, 96); return; }
    App a = current();
    if (l.strip()) { long sum = 0; for (long d : week) sum += d; head.draw(c, "time", sum < 60_000 ? Home.say("Dưới 1 phút", "Under a minute") : Times.words(sum), Home.say("đã chơi trong 7 ngày qua", "played in the last 7 days"), h.notes.hello(), null, 96); }
    else if (a != null) head.draw(c, a.key, a.name, a.game != null ? h.about(a) : Home.say("Bấm để cho phép", "Press to allow"), "", a.game, 96);
    // the shelves: the one the player is at under the name, the next one looking in from below
    scroll.go(row * ROW); ring.go(s.bar ? 0 : 1);
    c.save(); c.clipRect(0, TOP - 64, 1920, s.tall);
    for (int q = 0; q < lines.size(); q++) {
      float y = TOP + q * ROW - scroll.at + s.rise(q); // on the way in, each a little after the one over it
      shelf(c, lines.get(q), q == row, y);
    }
    c.restore();
  }
  private void shelf(Canvas c, Line l, boolean here, float y) {
    float near = l.near.go(here ? 1 : 0);
    if (here) l.place.go(col); else if (near == 0) l.place.jump(l.at);
    if (!l.held) l.off.go(here ? Math.max(0, Math.min(over(l), col * (SMALL + GAP) - 560)) : Math.min(over(l), l.off.at));
    if (y > s.tall + 40 || y + ROW < TOP - 64) return;
    pen.text(c, l.name, GX + 2, y - 24, 27, Pen.MEDIUM, Pen.white(Pen.mix(0.6f, 1, near)));
    if (l.strip()) { strip(c, y, near * ring.at); return; }
    for (int i = 0; i < l.count(); i++) {
      float large = l.large(i), z = l.size(i), x = l.x(i);
      if (x > 1920 || x + z < 0) continue;
      float top = y + (LARGE - z) * near; // they stand on one line
      if (here && i == col) { float push = s.push(null) * z; x += push; top += push; z -= 2 * push; }
      if (large > 0.05f) pen.shadow(c, x, top, z, large);
      b.set(x, top, x + z, top + z);
      s.tile(c, l.app(i), b, z * 0.1f);
    }
    // the ring goes from one to the next between them
    int i = (int) Math.floor(l.place.at); float k = l.place.at - i, x = Pen.mix(l.x(i), l.x(i + 1), k), z = Pen.mix(l.size(i), l.size(i + 1), k), push = here ? s.push(null) * z : 0;
    b.set(x + push, y + (LARGE - z) * near + push, x + z - push, y + (LARGE - z) * near + z - push);
    pen.ring(c, b, z * 0.1f, near * ring.at);
  }
  /** The last seven days, the game played most, and everything together; there is more behind it. */
  private void strip(Canvas c, float y, float on) {
    long high = 1;
    for (long d : week) high = Math.max(high, d);
    b.set(GX, y, 1824, y + 236);
    pen.block(c, b, 28, 0x40060814); pen.ring(c, b, 28, on);
    Calendar day = Calendar.getInstance(); day.add(Calendar.DATE, -6);
    SimpleDateFormat letter = new SimpleDateFormat("EEEEE", Home.vi() ? new Locale("vi") : Locale.ENGLISH);
    for (int i = 0; i < 7; i++) {
      float x = GX + 48 + i * 62, floor = y + 176;
      pen.block(c, x, floor - 128, x + 36, floor, 12, 0x1FFFFFFF);
      if (week[i] > 0) pen.block(c, x, floor - Math.max(14, 128f * week[i] / high), x + 36, floor, 12, i == 6 ? Pen.WHITE : 0xB3FFFFFF);
      pen.text(c, letter.format(day.getTime()), x + 18, floor + 36, 22, i == 6 ? Pen.MEDIUM : Pen.PLAIN, i == 6 ? Pen.WHITE : 0x80FFFFFF, Paint.Align.CENTER);
      day.add(Calendar.DATE, 1);
    }
    if (most != null) {
      b.set(660, y + 40, 816, y + 196); pen.picture(c, s.face(most), b, 16, 1);
      pen.text(c, Home.say("Chơi nhiều nhất", "Most played"), 848, y + 82, 24, Pen.PLAIN, 0x99FFFFFF);
      pen.cut(c, most.name, 848, y + 126, 32, Pen.WHITE, 460, Paint.Align.LEFT);
      pen.text(c, Times.words(h.times.of(most.key)), 848, y + 166, 26, Pen.PLAIN, 0xB3FFFFFF);
    }
    pen.text(c, Home.say("Tất cả", "All time"), 1400, y + 82, 24, Pen.PLAIN, 0x99FFFFFF);
    pen.text(c, Times.words(ever), 1400, y + 126, 32, Pen.PLAIN, Pen.WHITE);
    pen.chevron(c, 1766 + 6 * on, y + 118, Pen.white(Pen.mix(0.5f, 1, on)));
  }
}
