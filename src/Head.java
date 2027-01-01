package com.kyozx.portalhome;

import android.graphics.*;
import java.util.Locale;

/** The top of a page: the name of what the player is at, large, with the little that matters under it. Another one takes its place softly. */
final class Head {
  private final Shelf s; private final Home h; private final Pen pen; private final Motion.Swap swap;
  Head(Shelf s) { this.s = s; h = s.h; pen = s.pen; swap = s.motion.new Swap(260, 0, 0); }

  /** up: how much higher than under the consoles' row; aside: some words at the right, or none. */
  void draw(Canvas c, String key, String name, String under, String aside, Games.Game g, float up) { draw(c, key, name, under, aside, g, up, 1); }
  /** seen: how much of it is to be seen. */
  void draw(Canvas c, String key, String name, String under, String aside, Games.Game g, float up, float seen) {
    swap.to(key, 0);
    swap.draw(c, s.tall, true, seen, k -> paint(k, name, under, aside, g, up));
  }
  private void paint(Canvas c, String name, String under, String aside, Games.Game g, float up) {
    boolean two = pen.wide(name, 58, Pen.MEDIUM) > 1180;
    pen.lines(c, name, Page.GX, (two ? 232 : 284) - up, two ? 48 : 58, Pen.MEDIUM, Pen.WHITE, 1180, 2, 56);
    float y = 338 - up;
    pen.text(c, under, Page.GX + 2, y, 28, Pen.PLAIN, 0xB3FFFFFF);
    if (!aside.isEmpty()) pen.lines(c, aside, 640, 328 - up, 27, Pen.PLAIN, 0xC8FFFFFF, 1100, 3, 38);
    if (g == null) return;
    boolean rated = score(c, g, Page.GX, y + 64);
    Ratings.Score r = h.ratings.of(g);
    if (r != null && !r.words.isEmpty()) pen.lines(c, r.words, rated ? 600 : Page.GX + 2, y + 54, 24, Pen.PLAIN, 0xA6FFFFFF, rated ? 880 : 1180, 2, 34);
    else if (h.ratings.waitsForWords(g)) { blank(c, 600, y + 38, 860); blank(c, 600, y + 72, 610); }
  }
  /** What others think of a game: the players' stars, and the critics' number in a ring that fills with it. What is still on its way has its place. */
  private boolean score(Canvas c, Games.Game g, float x, float y) {
    if (!h.ratings.on()) return false;
    Ratings.Score r = h.ratings.of(g);
    boolean waits = h.ratings.waits(g), stars = r != null && r.votes > 0, critics = r != null && r.critics >= 0;
    if (!waits && !stars && !critics) {
      if (r == null || r.by.isEmpty()) return false;
      pen.text(c, "No ratings found", x, y + 9, 25, Pen.PLAIN, 0x80FFFFFF);
      return true;
    }
    if (stars || waits) for (int i = 0; i < 5; i++) pen.star(c, x + 17 + i * 37, y - 12, 16, stars ? Math.max(0, Math.min(1, r.stars - i)) : 0);
    if (stars) {
      pen.text(c, String.format(Locale.ROOT, "%.1f", r.stars), x + 196, y - 2, 27, Pen.MEDIUM, Pen.WHITE);
      String who = (r.votes >= 1000 ? String.format(Locale.ROOT, "%.1fk", r.votes / 1000f) : r.votes) + (r.other ? " on other consoles" : (r.votes == 1 ? " player" : " players"));
      pen.text(c, who + "  ·  " + r.by, x + 2, y + 31, 22, Pen.PLAIN, 0x99FFFFFF);
    } else if (waits) blank(c, x + 2, y + 15, 190);
    if (critics) {
      float at = stars || waits ? x + 362 : x;
      int color = r.critics >= 75 ? 0xFF5FD068 : r.critics >= 50 ? 0xFFFFC14D : 0xFFFF6B5E; // as Metacritic paints them
      pen.gauge(c, at, y, 1, 0x33FFFFFF); pen.gauge(c, at, y, r.critics / 100f, color);
      pen.text(c, String.valueOf(r.critics), at + 38, y + 10, 29, Pen.MEDIUM, Pen.WHITE, Paint.Align.CENTER);
      pen.text(c, "META", at + 38, y + 36, 14, Pen.MEDIUM, 0xB3FFFFFF, Paint.Align.CENTER);
      if (!stars && !waits) pen.text(c, "Metacritic  ·  RAWG", at + 98, y + 9, 24, Pen.PLAIN, 0x99FFFFFF);
    } else if (waits) pen.gauge(c, x + 362, y, 1, s.breath());
    return true;
  }
  /** The place of something that is still coming: a bar that breathes. */
  private void blank(Canvas c, float x, float y, float wide) { pen.block(c, x, y, x + wide, y + 18, 9, s.breath()); }
}
