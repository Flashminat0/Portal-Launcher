package com.kyozx.portalhome;

import android.graphics.*;

/** Something that lies over the page: a menu, the quick controls, a choice of pictures, the page about the app. There is one at a time, and while it
 *  is there every press is for it. What is pressed counts at once; only the picture takes its time to come and to go. */
abstract class Sheet {
  final Shelf s; final Home h; final Pen pen; final Motion m;
  final Motion.Spring in; private final Motion.Glide mark; final Motion.Layer layer = new Motion.Layer();
  final RectF b = new RectF();
  int at; // the place the player is at
  Sheet(Shelf s) { this.s = s; h = s.h; pen = s.pen; m = s.motion; in = m.new Spring(22, 0.004f); in.jump(0); mark = m.new Glide(26, 2000); }

  abstract int count();
  /** Where a place is once everything has come to rest: what a finger goes by. */
  abstract void box(int i, RectF to);
  abstract void frame(RectF to);
  abstract void paint(Canvas c);
  abstract void press(int i);
  abstract String spoken();
  boolean has(int i) { return true; }
  /** How dark the page behind gets, and the corner it opens from. */
  int shade() { return 0x99; }
  float from() { return 0.5f; }
  /** How far it comes in from the side; 0 when it opens in its place. */
  float slides() { return 0; }

  /** False when there is no way on. */
  boolean move(int dx, int dy) {
    int to = at + dy;
    while (to > 0 && to < count() && !has(to)) to += dy;
    if (dy == 0 || to < 0 || to >= count() || !has(to)) return false;
    at = to;
    return true;
  }
  void tap(float x, float y) {
    for (int i = 0; i < count(); i++) if (has(i)) { box(i, b); if (b.contains(x, y)) { at = i; press(i); return; } }
    frame(b);
    if (!b.contains(x, y)) s.back();
  }
  /** It is closed, by whatever way. */
  void gone() {}
  /** A finger drawn over it. */
  void slide(float x, float y) {}

  /** The light place under what the player is at; it glides from one to the next. */
  final void mark(Canvas c, float inset, float round, int color) {
    box(at, b); b.inset(inset, inset);
    RectF r = mark.go(b); float push = s.push(this) * 150;
    b.set(r.left + push, r.top + push * 0.3f, r.right - push, r.bottom - push * 0.3f);
    if (color != 0) pen.block(c, b, round, color);
    pen.ring(c, b, round, 1);
  }
  final void draw(Canvas c, boolean anew, boolean leaves) {
    float k = in.go(leaves ? 0 : 1);
    c.drawColor(Math.round(shade() * k) << 24);
    layer.node.setPivotX(1920 * from()); layer.node.setPivotY(from() == 0.5f ? s.tall / 2 : 110);
    if (slides() > 0) layer.look(1, slides() * (1 - k), 1); else layer.look(k, 0, 0.94f + 0.06f * k);
    layer.draw(c, s.tall, anew && !leaves, this::paint);
  }
}
