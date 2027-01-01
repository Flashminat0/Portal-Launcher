package com.kyozx.portalhome;

import android.graphics.*;
import android.os.SystemClock;
import android.provider.Settings;

/** The quick controls: the two sliders, a tile for everything that is on or off, lit when it is on, and a row for everything that leads on. */
final class Panel extends Sheet {
  private static final float LEFT = 1244, RIGHT = 1864, TOP = 112, IN = 26, SLIDER = 66, TILE = 112, GAP = 12, ROW = 58, BAR_L = LEFT + IN + 62, BAR_R = RIGHT - IN - 92;
  private static final int COLS = 3;
  private static final float WIDE = (RIGHT - LEFT - 2 * IN - (COLS - 1) * GAP) / COLS;
  private static final int[] TILES = {Quick.WIFI, Quick.BLUETOOTH, Quick.LAMP, Quick.MUSIC, Quick.SOUND, Quick.TOUCH}, LIST = {Quick.LIGHT, Quick.HOLD, Quick.KEYS, Quick.WALL, Quick.SYNC, Quick.SETTINGS, Quick.ABOUT, Quick.SLEEP};
  private final Quick quick;
  private final int[] place = new int[Quick.ROWS]; private int tiles, rows, sliders; // which tile it is, and then which row; -1 when it is not there; how many there are
  private final String[] value = new String[Quick.ROWS]; private final float[] level = new float[Quick.ROWS]; private final boolean[] lit = new boolean[Quick.ROWS];
  private long read; // asking Android takes its time
  private final Motion.Spring[] go = new Motion.Spring[Quick.ROWS];
  private int col;
  Panel(Shelf s) { super(s); quick = h.quick; for (int i = 0; i < go.length; i++) go[i] = m.new Spring(22, 0.004f); at = Quick.VOLUME; look(); }

  /** Reads everything again. */
  void look() {
    read = SystemClock.uptimeMillis();
    sliders = quick.slider(Quick.LIGHT) ? 2 : 1; tiles = rows = 0;
    java.util.Arrays.fill(place, -1);
    for (int i : TILES) if (quick.has(i)) place[i] = tiles++;
    for (int i : LIST) if (quick.has(i) && !quick.slider(i)) place[i] = tiles + rows++;
    for (int i = 0; i < Quick.ROWS; i++) if (quick.has(i)) { if (quick.slider(i)) level[i] = quick.level(i); value[i] = words(i); lit[i] = quick.lit(i, h.wifi); }
    if (!has(at)) at = Quick.VOLUME;
  }
  private String words(int i) {
    if (i == Quick.LAMP) return h.lamp.name();
    if (i == Quick.SYNC) return h.drive.checking() ? "Checking…" : "";
    if (i == Quick.ABOUT) return h.updater.waiting() != null ? "New: " + h.updater.waiting() : "Version " + h.version();
    return quick.value(i, h.wifi);
  }

  @Override int count() { return Quick.ROWS; }
  @Override boolean has(int i) { return quick.slider(i) || place[i] >= 0; }
  @Override void box(int i, RectF to) {
    if (quick.slider(i)) { float t = TOP + IN - 6 + (i == Quick.VOLUME ? 0 : SLIDER); to.set(LEFT + IN, t, RIGHT - IN, t + SLIDER); return; }
    if (place[i] >= tiles) { float t = list() + (place[i] - tiles) * ROW; to.set(LEFT + IN, t, RIGHT - IN, t + ROW); return; }
    float x = LEFT + IN + place[i] % COLS * (WIDE + GAP), t = TOP + IN + sliders * SLIDER + 8 + place[i] / COLS * (TILE + GAP);
    to.set(x, t, x + WIDE, t + TILE);
  }
  /** Where the rows begin. */
  private float list() { return TOP + IN + sliders * SLIDER + 8 + (tiles + COLS - 1) / COLS * (TILE + GAP) + 2; }
  @Override void frame(RectF to) { to.set(LEFT, TOP, RIGHT, list() + rows * ROW + 14); }
  @Override int shade() { return 0x8C; }
  @Override float from() { return 0.93f; }
  @Override String spoken() { return quick.name(at) + " " + value[at]; }

  private int nth(int n) { for (int i = 0; i < Quick.ROWS; i++) if (place[i] == n) return i; return at; }
  @Override boolean move(int dx, int dy) {
    int was = at, n = place[at];
    if (quick.slider(at)) {
      if (dx != 0) { float l = level[at]; quick.step(at, dx); look(); return level[at] != l; }
      if (dy < 0) at = Quick.VOLUME; else at = at == Quick.VOLUME && sliders == 2 ? Quick.LIGHT : nth(Math.min(col, tiles - 1));
    } else if (n >= tiles) { // in the rows
      if (dy > 0) at = nth(Math.min(n + 1, tiles + rows - 1));
      else if (dy < 0) at = nth(n > tiles ? n - 1 : Math.min((tiles - 1) / COLS * COLS + col, tiles - 1));
    } else if (dx != 0) { if (n % COLS + dx >= 0 && n % COLS + dx < COLS && n + dx < tiles) at = nth(n + dx); col = place[at] % COLS; }
    else if (dy < 0) at = n >= COLS ? nth(n - COLS) : sliders == 2 ? Quick.LIGHT : Quick.VOLUME;
    else at = n / COLS < (tiles - 1) / COLS ? nth(Math.min(n + COLS, tiles - 1)) : rows > 0 ? nth(tiles) : at;
    return at != was;
  }
  /** A finger on a slider's row sets it. */
  @Override void slide(float x, float y) {
    for (int i : new int[] {Quick.VOLUME, Quick.LIGHT}) {
      if (!quick.slider(i)) continue;
      box(i, b);
      if (b.contains(x, y)) { at = i; quick.set(i, (x - BAR_L) / (BAR_R - BAR_L)); look(); s.invalidate(); return; }
    }
  }
  @Override void tap(float x, float y) { slide(x, y); box(at, b); if (!quick.slider(at) || !b.contains(x, y)) super.tap(x, y); }
  @Override void press(int i) {
    if (quick.slider(i)) return;
    h.feel.play(Feel.PRESS);
    switch (i) {
      case Quick.WALL: s.open(new Chooser(s, true)); return;
      case Quick.LAMP: s.open(new Glow(s)); return;
      case Quick.ABOUT: s.open(new About(s)); return;
      case Quick.SYNC: h.syncNow(); break;
      case Quick.SETTINGS: s.close(); h.settings(Settings.ACTION_SETTINGS); break;
      case Quick.SLEEP: s.close(); Sleep.now(h); break;
      default: quick.press(i);
    }
    look(); s.changed();
  }

  @Override void paint(Canvas c) {
    if (SystemClock.uptimeMillis() - read > 900) look(); // something may have been connected meanwhile
    frame(b); pen.block(c, b, 30, 0xF5181B26);
    for (int i = 0; i < Quick.ROWS; i++) if (has(i)) { box(i, b); if (quick.slider(i)) slider(c, i); else if (place[i] < tiles) tile(c, i); else row(c, i); }
    boolean tile = place[at] >= 0 && place[at] < tiles;
    mark(c, tile ? 0 : 4, tile ? 20 : 14, 0x14FFFFFF);
  }
  private void slider(Canvas c, int i) {
    float y = b.centerY(), x = BAR_L + (BAR_R - BAR_L) * go[i].go(level[i]);
    Signs.draw(c, pen.p, i, LEFT + IN + 32, y, 34);
    pen.block(c, BAR_L, y - 5, BAR_R, y + 5, 5, 0x33FFFFFF); pen.block(c, BAR_L, y - 5, x, y + 5, 5, Pen.WHITE); pen.dot(c, x, y, 13, Pen.WHITE);
    pen.text(c, value[i], RIGHT - IN - 16, y + 9, 24, Pen.PLAIN, 0xB3FFFFFF, Paint.Align.RIGHT);
  }
  private void tile(Canvas c, int i) {
    float on = go[i].go(lit[i] ? 1 : 0), x = b.left, y = b.top;
    if (i == Quick.LAMP) { pen.block(c, b, 20, 0x0FFFFFFF); pen.shine(c, b, 20, h.lamp.now(), s.flow(), 0.85f); Signs.draw(c, pen.p, i, x + 36, y + 32, 28); }
    else pen.block(c, b, 20, Pen.white(Pen.mix(0.06f, 0.15f, on)));
    if (on > 0) pen.dot(c, x + 36, y + 32, 15 + 7 * on, Math.round(255 * on) << 24 | 0x3B82F6);
    if (i != Quick.LAMP) Signs.draw(c, pen.p, i, x + 36, y + 32, 28);
    pen.cut(c, quick.brief(i), x + 18, y + 77, 24, Pen.WHITE, WIDE - 30, Paint.Align.LEFT);
    pen.cut(c, value[i], x + 18, y + 100, 19, i == Quick.LAMP ? 0xD9FFFFFF : 0x99FFFFFF, WIDE - 30, Paint.Align.LEFT);
  }
  private void row(Canvas c, int i) {
    float y = b.centerY(), right = RIGHT - IN - 18;
    boolean fresh = i == Quick.ABOUT && h.updater.waiting() != null, leads = i != Quick.SYNC && i != Quick.SLEEP;
    Signs.draw(c, pen.p, i, LEFT + IN + 32, y, 32);
    if (fresh) pen.dot(c, LEFT + IN + 48, y - 13, 7, 0xFFFF4D4D);
    pen.text(c, quick.name(i), LEFT + IN + 68, y + 9, 26, Pen.PLAIN, Pen.WHITE);
    if (leads) { pen.stroke(c, right - 7, y - 7, right, y, 3, 0x80FFFFFF); pen.stroke(c, right, y, right - 7, y + 7, 3, 0x80FFFFFF); right -= 24; }
    pen.cut(c, value[i], right, y + 9, 22, fresh ? Pen.WHITE : 0x99FFFFFF, right - LEFT - IN - 88 - pen.wide(quick.name(i), 26, Pen.PLAIN), Paint.Align.RIGHT);
  }
}
