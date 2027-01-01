package com.kyozx.portalhome;

import android.graphics.*;
import java.util.*;

/** What the library shows and its order, at the side of it: every choice is there to be seen, and the list beside it follows at once. */
final class Filters extends Sheet {
  private static final float LEFT = 1330, X = 1378, RIGHT = 1872, H = 64;
  private static final int SHOW = 0, ORDER = 1, SYNC = 2;
  private static final class Row { final int kind, value; final String name; final float y; Row(int kind, int value, String name, float y) { this.kind = kind; this.value = value; this.name = name; this.y = y; } }
  private final Library of; private final List<Row> rows = new ArrayList<>(); private final Map<Row, Motion.Spring> dots = new HashMap<>();
  private float second; // where the second part begins
  Filters(Shelf s, Library of) {
    super(s);
    this.of = of;
    float y = 212;
    for (int i : new int[] {Library.ALL, Library.HERE, Library.AWAY, Library.LOVED, Library.LATER}) if (h.drive.linked() || i != Library.HERE && i != Library.AWAY) { rows.add(new Row(SHOW, i, Library.shows(i), y)); y += H; }
    second = y += 74;
    for (int i : new int[] {Library.NAME, Library.RECENT, Library.RATED, Library.LARGE}) if (i != Library.RATED || h.ratings.on()) { rows.add(new Row(ORDER, i, Library.orders(i), y)); y += H; }
    if (h.drive.linked()) rows.add(new Row(SYNC, 0, Home.say("Đồng bộ Drive ngay", "Sync Drive now"), y + 34));
    for (Row r : rows) { dots.put(r, m.new Spring(24, 0.004f)); if (chosen(r) && r.kind == SHOW) at = rows.indexOf(r); }
  }
  private boolean chosen(Row r) { return r.kind == SHOW ? r.value == of.show() : r.kind == ORDER && r.value == of.order(); }

  @Override int count() { return rows.size(); }
  @Override void box(int i, RectF to) { float y = rows.get(i).y; to.set(X - 24, y, RIGHT + 24, y + H); }
  @Override void frame(RectF to) { to.set(LEFT, 0, 1920, s.tall); }
  @Override int shade() { return 0x38; } // the list stays to be seen
  @Override float slides() { return 1920 - LEFT; }
  @Override String spoken() { Row r = rows.get(at); return r.name + (chosen(r) ? Home.say(", đang chọn", ", chosen") : ""); }
  @Override void press(int i) {
    Row r = rows.get(i);
    if (r.kind == SYNC) { s.close(); h.syncNow(); s.changed(); return; }
    h.feel.play(chosen(r) ? Feel.END : Feel.PRESS);
    of.view(r.kind == SHOW ? r.value : of.show(), r.kind == ORDER ? r.value : of.order());
    s.changed();
  }
  @Override void paint(Canvas c) {
    pen.block(c, LEFT, -40, 1980, s.tall + 40, 36, 0xF5181B26);
    pen.text(c, Home.say("Lọc và xếp", "Filter and sort"), X, 104, 38, Pen.MEDIUM, Pen.WHITE);
    pen.text(c, Home.say("Hiện", "Show"), X, 190, 24, Pen.PLAIN, 0x99FFFFFF);
    pen.text(c, Home.say("Xếp theo", "Sort by"), X, second - 22, 24, Pen.PLAIN, 0x99FFFFFF);
    mark(c, 4, 14, 0x1FFFFFFF);
    for (int i = 0; i < rows.size(); i++) {
      Row r = rows.get(i);
      float y = r.y + H / 2, on = dots.get(r).go(chosen(r) ? 1 : 0);
      if (r.kind == SYNC) { pen.block(c, X, r.y - 18, RIGHT, r.y - 17, 0, 0x1FFFFFFF); Signs.draw(c, pen.p, Quick.SYNC, X + 14, y, 32); }
      else pen.choice(c, X + 14, y, on);
      pen.text(c, r.name, X + 50, y + 10, 29, on > 0.5f ? Pen.MEDIUM : Pen.PLAIN, Pen.white(Pen.mix(0.82f, 1, Math.max(on, i == at ? 1 : 0))));
      if (r.kind == SHOW) pen.text(c, String.valueOf(of.count(r.value)), RIGHT, y + 9, 25, Pen.PLAIN, Pen.white(Pen.mix(0.45f, 0.9f, on)), Paint.Align.RIGHT);
    }
  }
}
