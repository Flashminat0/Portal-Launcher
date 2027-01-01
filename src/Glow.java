package com.kyozx.portalhome;

import android.graphics.*;

/** The colour of the controller's light, three ways: with the game, through all colours, or one. What belongs to a way opens under it, and each shows
 *  on the controller itself while the player is at it. */
final class Glow extends Sheet {
  private static final float LEFT = 480, RIGHT = 1440, IN = 44, CARD = 96, DOT = 104, STEP = 145;
  private static final int WITH = 0, ALL = 1, ONE = 2, CARDS = 3, OWN = CARDS + Lamp.COLORS.length, SPEED = OWN + 1;
  private static final String[] NAME = {"Automatic", "RGB", "One color"}, TOLD = {"With your game", "All colors in turn", "You choose"};
  private static final float[] HIGH = {306, 418, 716}; // with what belongs to each
  private final Lamp lamp; private float hue; // of a colour of the player's own
  private final Motion.Spring high = m.new Spring(18, 0.3f), fast = m.new Spring(20, 0.004f); private final Motion.Spring[] dot = {m.new Spring(24, 0.004f), m.new Spring(24, 0.004f), m.new Spring(24, 0.004f)};
  private String said = ""; private boolean asking;
  Glow(Shelf s) {
    super(s);
    lamp = h.lamp;
    lamp.look();
    hue = Tiles.hueOf(lamp.color());
    at = chosen() < 0 ? WITH : chosen();
    high.jump(HIGH[part()]);
  }
  /** Which of the three it is now; -1 when the system still decides. */
  private int chosen() { return lamp.mode() == Lamp.AUTO ? WITH : lamp.mode() == Lamp.RGB ? ALL : lamp.mode() == Lamp.LEFT ? -1 : ONE; }
  /** Which of them is open. */
  private int part() { return at < CARDS ? at : at == SPEED ? ALL : ONE; }
  private int way(int i) { return i == WITH ? Lamp.AUTO : i == ALL || i == SPEED ? Lamp.RGB : i == ONE ? lamp.color() : i < OWN ? Lamp.COLORS[i - CARDS] : Color.HSVToColor(new float[] {hue, 1, 1}); }
  private float top() { return (s.tall - high.at) / 2; }

  @Override int count() { return SPEED + 1; }
  @Override boolean has(int i) { return i < CARDS || (i == SPEED ? ALL : ONE) == part(); }
  @Override void box(int i, RectF to) {
    float t = top();
    if (i < CARDS) { float w = (RIGHT - LEFT - 2 * IN - (CARDS - 1) * 14) / CARDS, x = LEFT + IN + i * (w + 14); to.set(x, t + 152, x + w, t + 152 + CARD); }
    else if (i == SPEED) to.set(LEFT + IN, t + 276, RIGHT - IN, t + 340);
    else if (i == OWN) to.set(LEFT + IN, t + 548, RIGHT - IN, t + 612);
    else { float x = LEFT + IN + (i - CARDS) % 6 * STEP + (STEP - DOT) / 2, y = t + 286 + (i - CARDS) / 6 * 124; to.set(x, y, x + DOT, y + DOT); }
  }
  @Override void frame(RectF to) { to.set(LEFT, top(), RIGHT, top() + high.at); }
  @Override String spoken() { return at < CARDS ? NAME[at] : at == SPEED ? "Speed" : at == OWN ? "A color of your own" : Lamp.NAMES[at - CARDS]; }

  @Override boolean move(int dx, int dy) {
    int was = at, n = at - CARDS;
    if (dx != 0 && at == OWN) { hue = (hue + dx * 5 + 360) % 360; if (ready()) lamp.set(way(OWN)); return true; }
    if (dx != 0 && at == SPEED) { float v = lamp.speed(); lamp.speed(v + dx * 0.1f); return lamp.speed() != v; }
    if (at < CARDS) { if (dx != 0) at = Page.clamp(at + dx, CARDS); else if (dy > 0 && at != WITH) at = at == ALL ? SPEED : CARDS + 4; }
    else if (at == SPEED) { if (dy < 0) at = ALL; }
    else if (at == OWN) { if (dy < 0) at = CARDS + 6 + 2; }
    else if (dx != 0) { if (n % 6 + dx >= 0 && n % 6 + dx < 6) at += dx; }
    else at = dy < 0 ? n >= 6 ? at - 6 : ONE : n < 6 ? at + 6 : OWN;
    if (was != at && ready()) lamp.show(way(at));
    return was != at;
  }
  private boolean ready() { return lamp.able() && !asking; }
  /** Nothing was chosen: as it was. */
  @Override void gone() { if (lamp.able()) lamp.show(lamp.mode()); }
  @Override void slide(float x, float y) {
    if (part() == WITH || !ready()) return;
    int i = part() == ALL ? SPEED : OWN;
    box(i, b);
    if (!b.contains(x, y)) return;
    float k = Math.max(0, Math.min(1, (x - b.left - 26) / (b.width() - 52)));
    at = i;
    if (i == SPEED) { lamp.speed(k); if (lamp.mode() != Lamp.RGB) lamp.set(Lamp.RGB); } else { hue = Math.min(359, k * 360); lamp.set(way(OWN)); }
    s.invalidate();
  }
  @Override void tap(float x, float y) { slide(x, y); super.tap(x, y); }
  @Override void press(int i) {
    if (asking) return;
    h.feel.play(Feel.PRESS);
    int way = way(i);
    if (i >= CARDS && i < OWN) hue = Tiles.hueOf(way); // the slider goes where that color is
    if (lamp.able()) { lamp.set(way); s.changed(); return; }
    asking = true; said = "Android asks now. Choose \"Always allow\", then Allow.";
    lamp.allow(how -> s.post(() -> {
      asking = false;
      said = how == Admin.READY ? "" : how == Admin.NO_PORT ? "Turn on USB or wireless debugging in the developer options first." : how == Admin.NOT_ALLOWED ? "It was not allowed. Press again to be asked once more."
          : how == Admin.NO_ROOT ? "This system lets nobody change the light." : "That did not work. Press again to try once more.";
      if (how == Admin.READY) { lamp.set(way); h.admitted(); }
      s.changed();
    }));
    s.changed();
  }

  @Override void paint(Canvas c) {
    high.go(HIGH[part()]);
    frame(b); pen.block(c, b, 32, 0xF5181B26);
    c.save(); c.clipRect(b);
    float t = top();
    b.set(LEFT + IN, t + 36, RIGHT - IN, t + 124); // the light itself, as it is now
    pen.shine(c, b, 24, lamp.now(), s.flow(), 0.9f);
    pen.text(c, "Controller light", LEFT + 72, t + 92, 36, Pen.MEDIUM, Pen.WHITE);
    pen.text(c, at < CARDS ? lamp.name() : spoken(), RIGHT - 72, t + 91, 27, Pen.PLAIN, 0xD9FFFFFF, Paint.Align.RIGHT);
    for (int i = 0; i < CARDS; i++) {
      box(i, b);
      pen.block(c, b, 20, i == part() ? 0x26FFFFFF : 0x12FFFFFF);
      pen.choice(c, b.left + 32, b.centerY(), dot[i].go(chosen() == i ? 1 : 0));
      pen.text(c, NAME[i], b.left + 62, b.centerY() - 4, 26, Pen.MEDIUM, Pen.WHITE);
      pen.text(c, TOLD[i], b.left + 62, b.centerY() + 27, 20, Pen.PLAIN, 0x99FFFFFF);
    }
    if (part() == ALL) speed(c); else if (part() == ONE) colors(c);
    String hint = !said.isEmpty() ? said : !lamp.able() ? "To change the light, the launcher needs your OK once." : part() == WITH ? "The light takes the color of the game you are on." : at == SPEED ? "Left and right for slower and faster" : at == OWN ? "Left and right for any color" : "";
    pen.cut(c, hint, LEFT + IN + 2, t + high.at - 24, 22, asking ? 0xFFFFD27A : 0x80FFFFFF, RIGHT - LEFT - 2 * IN, Paint.Align.LEFT);
    mark(c, at < CARDS ? 0 : 4, at < CARDS ? 20 : at >= OWN ? 28 : 48, 0);
    c.restore();
  }
  private void speed(Canvas c) {
    box(SPEED, b);
    float y = b.centerY(), from = b.left + 110, to = b.right - 104, x = from + (to - from) * fast.go(lamp.speed());
    pen.text(c, "Slow", b.left + 26, y + 9, 25, Pen.PLAIN, 0xB3FFFFFF); pen.text(c, "Fast", b.right - 26, y + 9, 25, Pen.PLAIN, 0xB3FFFFFF, Paint.Align.RIGHT);
    pen.block(c, from, y - 6, to, y + 6, 6, 0x33FFFFFF);
    pen.rainbow(c, from, y - 6, x, y + 6, 6, lamp.hue());
    pen.dot(c, x, y, 16, Pen.WHITE);
  }
  private void colors(Canvas c) {
    for (int i = CARDS; i < OWN; i++) {
      box(i, b);
      int color = way(i); float x = b.centerX(), y = b.centerY(); boolean off = color == Color.BLACK;
      if (!off) pen.glow(c, x, y, 62, color);
      pen.dot(c, x, y, 38, off ? 0xFF2A2E3C : color);
      if (off) pen.stroke(c, x - 13, y + 13, x + 13, y - 13, 3.5f, 0xB3FFFFFF);
      if (lamp.mode() == color) { int ink = Color.luminance(color) > 0.45f ? 0xFF101218 : Pen.WHITE; pen.stroke(c, x - 13, y + 1, x - 3, y + 11, 5, ink); pen.stroke(c, x - 3, y + 11, x + 14, y - 10, 5, ink); }
    }
    box(OWN, b);
    float y = b.centerY(), x = b.left + 26 + (b.width() - 52) * hue / 360;
    pen.rainbow(c, b.left + 26, y - 7, b.right - 26, y + 7, 7, 0);
    pen.dot(c, x, y, 17, Pen.WHITE); pen.dot(c, x, y, 13, Color.HSVToColor(new float[] {hue, 1, 1}));
  }
}
