package com.kyozx.portalhome;

import android.graphics.*;

/** One of the home screen's pages: what the player is at on it, where a step leads, and how it is drawn. */
abstract class Page {
  static final float GX = 96; // where everything begins at the left
  static final int NOTHING = -1; // in place of a sound
  final Shelf s; final Home h; final Pen pen; final Motion m; final Head head;
  Page(Shelf s) { this.s = s; h = s.h; pen = s.pen; m = s.motion; head = new Head(s); }

  abstract void draw(Canvas c);
  /** The app or game the player is at, or null. */
  abstract App current();
  /** The one whose colours lie behind the page: the same, or the one it would go back to. */
  App behind() { return current(); }
  /** One step, and what it sounds like: Feel.MOVE, Feel.END where there is no way on, or NOTHING when it made its own. */
  abstract int move(int dx, int dy);
  void press() { App a = current(); if (a != null) s.open(a); }
  /** Goes to what is under a finger; false when there is nothing. */
  abstract boolean pick(float x, float y);
  /** A finger there, short: the first time picks, for a look at it, and the second opens. */
  void tap(float x, float y) { int was = place(); if (!pick(x, y)) return; if (was == place()) press(); else h.feel.play(Feel.MOVE); }
  /** Tells one place on the page from another. */
  abstract int place();
  void drag(float x, float y, float dx, float dy) {}
  void drop() {}
  void fling(float vx, float vy) {}
  /** The lists again, after the apps, their order or their place changed. */
  abstract void fill();
  /** Goes back a step inside the page; false when there is none. */
  boolean back() { return false; }
  abstract String spoken();
  boolean takesMenu() { return current() != null; }
  /** Whether what is picked may show itself moving behind the page. */
  boolean still() { return !s.bar; }
  /** Once for every picture: what moves by itself on it. anew: the whole page is drawn anyway. */
  void still(boolean anew) {}
  /** The top of a page leads to the bar. */
  final int toBar() { s.bar = true; s.barAt = s.tab; return Feel.MOVE; }
  final void come() { s.changed(); }
  static int clamp(int i, int n) { return Math.max(0, Math.min(n - 1, i)); }
}
