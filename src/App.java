package com.kyozx.portalhome;

import android.content.ComponentName;
import android.graphics.Bitmap;
import android.os.UserHandle;

/** A tile: an app, or a game, or something to do. */
final class App {
  static final long NO_PIN = Long.MAX_VALUE;
  String key, name; ComponentName cn; UserHandle user; Bitmap tile, back; int tint; long used, pin = NO_PIN; Games.Game game; Runnable act;
  boolean pinned() { return pin != NO_PIN; }
  /** Played once, and since taken out of the games. */
  boolean gone() { return game != null && !game.here && game.id == null; }
}
