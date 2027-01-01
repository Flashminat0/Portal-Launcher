package com.kyozx.portalhome;

import android.graphics.*;
import android.os.SystemClock;

/** A notice like the console's: slides in at the top right, stays a few seconds, slides out. */
final class Note {
  static final int POWER = 0, KEYS = 1, GAME = 2;
  private static final float STAY = 6000, SLIDE = 420;
  private final Shelf s; private final Pen pen; private final Motion m;
  private String title, text; private int kind; private long at;
  Note(Shelf s) { this.s = s; pen = s.pen; m = s.motion; }
  boolean there() { return title != null; }
  void show(String title, String text, int kind) { this.title = title; this.text = text; this.kind = kind; at = SystemClock.uptimeMillis(); s.h.feel.play(Feel.OPEN); s.announceForAccessibility(title); s.invalidate(); }
  void gone() { title = null; }

  void draw(Canvas c) {
    if (title == null) return;
    float t = SystemClock.uptimeMillis() - at;
    if (t > STAY + SLIDE) { title = null; return; }
    float x = 1920 - 640 * Motion.ease(t / SLIDE) * (1 - Motion.ease((t - STAY) / SLIDE));
    if (t > STAY || t < SLIDE) m.more(); else s.postInvalidateDelayed(Math.round(STAY - t) + 1);
    c.save(); c.translate(x, 52); // Android says 20% too, in a strip just above
    pen.block(c, 0, 124, 600, 244, 24, 0xF5262A38);
    int full = s.h.battery; boolean low = kind == POWER && !s.h.charging && full <= 20;
    pen.dot(c, 66, 184, 34, kind != POWER ? 0xFF3B82F6 : low ? 0xFFFF6B5E : 0xFF5FE08A);
    if (kind == GAME) pen.cloud(c, 66, 184, 21);
    else {
      pen.p.setStyle(Paint.Style.STROKE); pen.p.setStrokeWidth(3.5f); pen.p.setColor(Pen.WHITE); c.drawRoundRect(47, 173, 81, 195, 5, 5, pen.p);
      if (kind == KEYS) { for (int i = 0; i < 4; i++) pen.block(c, 52 + i * 7, 178, 55 + i * 7, 181, 0, Pen.WHITE); pen.block(c, 56, 187, 72, 190, 0, Pen.WHITE); }
      else { pen.block(c, 83, 180, 87, 188, 0, Pen.WHITE); pen.block(c, 51, 177, 51 + 26 * Math.max(0.15f, full / 100f), 191, 0, Pen.WHITE); }
    }
    pen.cut(c, title, 122, 176, 32, Pen.WHITE, 456, Paint.Align.LEFT);
    pen.cut(c, text, 122, 216, 25, 0xB3FFFFFF, 462, Paint.Align.LEFT);
    c.restore();
  }
}
