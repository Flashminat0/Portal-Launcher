package com.kyozx.portalhome;

import android.graphics.*;
import android.text.format.DateUtils;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.*;

/** The page of play time: on the left everything together and each game that was played, the longest first; on the right more about the one picked. */
final class Past extends Page {
  private static final float TOP = 236, H = 112, RIGHT = 1000, W = 824; // the first line, from line to line; the right side and its width
  private final List<App> all = new ArrayList<>();
  private int sel; // 0 is everything together
  private float dragged; private double came;
  private long[] week = new long[7]; private long ever;
  private final Motion.Spring scroll = m.new Spring(15, 0.3f), lit = m.new Spring(20, 0.004f);
  private final Motion.Glide mark = m.new Glide(22, 2000);
  private final Motion.Swap side = m.new Swap(260, 0, 0);
  private final RectF b = new RectF();
  Past(Shelf s) { super(s); }

  @Override App current() { return sel == 0 || sel > all.size() ? null : all.get(sel - 1); }
  @Override int place() { return sel; }
  @Override String spoken() { String o = h.notes.hello(); return Home.say("Thời gian chơi", "Your play time") + (o.isEmpty() ? "" : ". " + o); }
  void enter() { sel = 0; scroll.jump(0); came = m.now; fill(); come(); }

  @Override void fill() {
    App at = current();
    Set<String> had = new HashSet<>();
    all.clear();
    for (App a : h.apps) if (a.game != null && h.times.of(a.key) > 0) { all.add(a); had.add(a.key); }
    if (h.haveGames()) for (String k : h.times.keys()) { // played once, and since taken out of the games
      Games.Game g = had.contains(k) || !k.startsWith("game:") ? null : Games.far(k.substring(5), null, 0);
      if (g == null) continue;
      App a = new App(); a.key = k; a.game = g; a.name = g.title; a.used = h.used.getLong(k, 0);
      all.add(a);
    }
    all.sort((a, z) -> Long.compare(h.times.of(z.key), h.times.of(a.key)));
    week = h.times.week(); ever = h.times.all();
    int i = -1;
    if (at != null) for (int n = 0; n < all.size(); n++) if (all.get(n).key.equals(at.key)) i = n;
    sel = i >= 0 ? i + 1 : clamp(sel, all.size() + 1);
  }

  @Override int move(int dx, int dy) {
    int was = sel;
    if (dy < 0 && sel == 0) return toBar();
    sel = clamp(sel + dy, all.size() + 1);
    return was == sel ? Feel.END : Feel.MOVE;
  }
  @Override void press() {
    App a = current();
    if (sel == 0) { h.feel.play(Feel.PRESS); s.open(new Chooser(s, false)); return; } // the player's picture stands there
    if (!a.gone()) { super.press(); return; }
    h.feel.play(Feel.END);
    Toast.makeText(h, Home.say("Không còn trong trò chơi của bạn", "No longer in your games"), Toast.LENGTH_SHORT).show();
  }
  @Override boolean takesMenu() { App a = current(); return a != null && !a.gone(); }
  @Override boolean pick(float x, float y) {
    int i = (int) Math.floor((y - TOP + scroll.at) / H);
    if (x < GX - 20 || x > 900 || y < TOP - 20 || i < 0 || i > all.size()) return false;
    sel = i; s.bar = false;
    come();
    return true;
  }
  @Override void drag(float x, float y, float dx, float dy) { dragged += dy; int n = (int) (dragged / H); if (n == 0) return; dragged -= n * H; sel = clamp(sel + n, all.size() + 1); come(); }
  @Override void fling(float vx, float vy) { s.bar = false; sel = clamp(sel + Math.round(-vy / 900), all.size() + 1); come(); }

  @Override void draw(Canvas c) {
    pen.text(c, Home.say("Thời gian chơi", "Your play time"), GX + 2, 186, 40, Pen.MEDIUM, Pen.WHITE);
    scroll.go(Math.max(0, Math.min((all.size() + 1) * H + TOP + 40 - s.tall, sel * H - H * 3)));
    long high = all.isEmpty() ? 1 : Math.max(1, h.times.of(all.get(0).key));
    c.save(); c.clipRect(0, TOP - 22, 960, s.tall);
    b.set(GX - 12, sel * H, 900, sel * H + 96);
    RectF at = mark.go(b);
    b.set(at); b.offset(0, TOP - 4 - scroll.at);
    float cy = at.top;
    pen.block(c, b, 22, 0x24FFFFFF); pen.ring(c, b, 22, lit.go(s.bar ? 0 : 1));
    for (int i = 0; i <= all.size(); i++) {
      float y = TOP + i * H - scroll.at + s.rise(i);
      if (y > s.tall || y + H < TOP - 22) continue;
      line(c, i == 0 ? null : all.get(i - 1), y, Math.max(0, 1 - Math.abs(cy - i * H) / H), high, m.since(came + i * 40, 600));
    }
    c.restore();
    App a = current();
    side.to(a == null ? "" : a.key, 0);
    side.draw(c, s.tall, true, k -> { if (a == null) everything(k); else one(k, a); });
  }
  /** near: how much the mark is on it; grown: how far its bar has come. */
  private void line(Canvas c, App a, float y, float near, long high, float grown) {
    long t = a == null ? ever : h.times.of(a.key);
    b.set(GX + 4, y + 4, GX + 84, y + 84);
    if (a == null) pen.picture(c, s.avatar, b, 40, 1); else s.tile(c, a, b, 12);
    pen.cut(c, a == null ? Home.say("Tất cả", "Everything") : a.name, GX + 108, y + 38, 29, Pen.white(Pen.mix(0.85f, 1, near)), 470, Paint.Align.LEFT);
    pen.text(c, Times.words(t), 872, y + 38, 27, Pen.MEDIUM, Pen.white(Pen.mix(0.7f, 1, near)), Paint.Align.RIGHT);
    if (a == null) { pen.text(c, all.size() + Home.say(" trò chơi", all.size() == 1 ? " game" : " games"), GX + 108, y + 70, 23, Pen.PLAIN, 0x99FFFFFF); return; }
    pen.block(c, GX + 108, y + 62, 872, y + 68, 3, 0x1FFFFFFF); // next to the others
    pen.block(c, GX + 108, y + 62, GX + 108 + Math.max(6, (872 - GX - 108) * t / high * grown), y + 68, 3, Pen.white(Pen.mix(0.6f, 1, near)));
  }
  /** What was written for the player, and who wrote it. */
  private float words(Canvas c, String w, float y, float size, int most) {
    if (w.isEmpty()) return y;
    y = pen.lines(c, w, RIGHT, y, size, Pen.PLAIN, Pen.WHITE, W, most, size * 1.42f);
    if (!h.notes.by().isEmpty()) pen.text(c, h.notes.by(), RIGHT, y += 44, 22, Pen.PLAIN, 0x80FFFFFF);
    return y + 96;
  }
  private void everything(Canvas c) {
    float y = Math.max(262, words(c, h.notes.hello(), 272, 34, 6));
    long high = 1, sum = 0;
    for (long d : week) { high = Math.max(high, d); sum += d; }
    pen.text(c, Home.say("7 ngày qua", "Last 7 days"), RIGHT, y, 24, Pen.PLAIN, 0x99FFFFFF);
    pen.text(c, Times.words(sum), RIGHT, y + 46, 36, Pen.MEDIUM, Pen.WHITE);
    float floor = y + 330, step = W / 7, w = step - 34;
    Calendar day = Calendar.getInstance(); day.add(Calendar.DATE, -6);
    SimpleDateFormat name = new SimpleDateFormat("EEE", Home.vi() ? new Locale("vi") : Locale.ENGLISH);
    for (int i = 0; i < 7; i++) {
      float x = RIGHT + i * step, grown = m.since(came + i * 50, 600), top = floor - Math.max(8, 190f * week[i] / high * grown);
      if (week[i] > 0) { pen.block(c, x, top, x + w, floor, 12, i == 6 ? Pen.WHITE : 0xA6FFFFFF); pen.text(c, brief(week[i]), x + w / 2, top - 14, 22, Pen.PLAIN, 0xD9FFFFFF, Paint.Align.CENTER); }
      else pen.block(c, x, floor - 8, x + w, floor, 4, 0x1FFFFFFF);
      pen.text(c, name.format(day.getTime()), x + w / 2, floor + 38, 22, i == 6 ? Pen.MEDIUM : Pen.PLAIN, i == 6 ? Pen.WHITE : 0x80FFFFFF, Paint.Align.CENTER);
      day.add(Calendar.DATE, 1);
    }
  }
  /** A time over a bar: 45m, 2h 10. */
  private static String brief(long ms) { long n = Math.max(1, ms / 60_000); return n < 60 ? n + Home.say("ph", "m") : n / 60 + Home.say("g", "h") + (n % 60 == 0 ? "" : " " + n % 60); }
  private void one(Canvas c, App a) {
    float y = pen.lines(c, a.name, RIGHT, 276, 44, Pen.MEDIUM, Pen.WHITE, W, 2, 54) + 78;
    int days = h.times.days(a.key);
    fact(c, RIGHT, y, Home.say("Đã chơi", "Played"), Times.words(h.times.of(a.key)));
    if (days > 0) fact(c, RIGHT + 300, y, Home.say("Số ngày", "On"), days + Home.say(" ngày", days == 1 ? " day" : " days"));
    if (a.used > 0) fact(c, RIGHT + 540, y, Home.say("Lần cuối", "Last played"), Home.day(a.used));
    y += 118;
    if (a.gone()) { pen.text(c, Home.say("Không còn trong trò chơi của bạn", "No longer in your games"), RIGHT, y, 26, Pen.PLAIN, 0x99FFFFFF); y += 72; }
    Progress p = h.notes.save(a.key);
    if (p != null && p.kind != Progress.NO_FILE) {
      fact(c, RIGHT, y, Home.say("Save trong game", "Saved in the game"), p.kind == Progress.NONE ? Home.say("Chưa lưu gì", "Nothing yet") : p.kind == Progress.KNOWN ? p.who + "  ·  " + Times.words(p.minutes * 60_000L) + Home.say(" trong game", " on its own clock")
          : DateUtils.formatDateTime(h, p.when, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH));
      y += 118;
    }
    words(c, h.notes.tip(a.key), y + 12, 30, 7);
  }
  private void fact(Canvas c, float x, float y, String what, String is) { pen.text(c, what, x, y, 24, Pen.PLAIN, 0x99FFFFFF); pen.text(c, is, x, y + 42, 32, Pen.PLAIN, Pen.WHITE); }
}
