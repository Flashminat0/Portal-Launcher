package com.kyozx.portalhome;

import android.content.*;
import android.graphics.Color;
import android.system.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** The light of the controller. It can go with what the player is at, flow through all colours, have one, or be left to the system. Whatever it
 *  changes to, it glides there. Android lets no app do this, so the numbers go to a helper (see Admin); without it the light stays as it is. */
final class Lamp {
  static final int AUTO = 1, LEFT = 2, RGB = 3; // instead of a colour: with the game; to the system; through all of them
  static final int[] COLORS = {0xFFFFFFFF, 0xFFFF1A1A, 0xFFFF5A00, 0xFFFFB400, 0xFF30FF20, 0xFF00FFA0, 0xFF00D8FF, 0xFF0060FF, 0xFF2010FF, 0xFF8A10FF, 0xFFFF18B0, 0xFF000000};
  static final String[] NAMES = {"White", "Red", "Orange", "Yellow", "Green", "Mint", "Cyan", "Sky blue", "Blue", "Purple", "Pink", "Off"};
  private static final int STEP = 33; private static final float SLOW = 210, LONGEST = 30_000, SHORTEST = 1500; // milliseconds: from step to step; how long it takes for most of the way; once through all colours
  private final SharedPreferences kept; private final File pipe; final Admin admin;
  private final ScheduledExecutorService one = Executors.newSingleThreadScheduledExecutor();
  private FileDescriptor to; private ScheduledFuture<?> going; private int sent = -1; // on that thread only
  private final float[] is = new float[3]; private volatile int goal = 0xFF0F0F0F, seen; private int game = 0xFF2A3FB0;
  private volatile boolean able, flows, rests; private volatile float speed, hue; private int mode, color; private boolean trying;

  Lamp(Context c) {
    kept = c.getSharedPreferences("lamp", 0); pipe = new File(c.getFilesDir(), "light"); admin = new Admin(c);
    mode = kept.getInt("mode", LEFT); color = kept.getInt("color", 0xFF0060FF); speed = kept.getFloat("speed", 0.4f); seen = kept.getInt("seen", 0xFF0F0F0F);
    is[0] = Color.red(seen); is[1] = Color.green(seen); is[2] = Color.blue(seen);
  }
  int mode() { return mode; }
  /** The one the player chose last. */
  int color() { return color; }
  /** From 0 to 1, how fast all the colours go by, and where among them it is. */
  float speed() { return speed; }
  float hue() { return hue; }
  void speed(float to) { speed = Math.max(0, Math.min(1, Math.round(to * 20) / 20f)); kept.edit().putFloat("speed", speed).apply(); }
  boolean able() { return able; }
  /** The colour it has now, on its way too. */
  int now() { return seen; }
  String name() { if (mode == AUTO) return "Automatic"; if (mode == LEFT) return "Not changed"; if (mode == RGB) return "RGB"; for (int i = 0; i < COLORS.length; i++) if (COLORS[i] == mode) return NAMES[i]; return "Your own"; }

  void set(int mode) { this.mode = mode; if (mode != AUTO && mode != LEFT && mode != RGB) color = mode; kept.edit().putInt("mode", mode).putInt("color", color).apply(); show(mode); }
  /** As it would be in this way; not kept. */
  void show(int mode) { flows = mode == RGB; if (mode == LEFT) one.execute(() -> { stop(); write("back\n"); }); else aim(mode == AUTO ? game : mode == RGB ? goal : mode); }
  /** The Portal sleeps: nothing needs to flow. */
  void rest(boolean on) { rests = on; if (!on) show(mode); }
  /** What the player is at has this colour. */
  void game(int tint) {
    float[] h = new float[3]; Color.colorToHSV(tint, h);
    int c = Color.HSVToColor(new float[] {h[0], h[1] < 0.15f ? h[1] : 0.94f, 0.9f}); // the light itself is pale, so a full colour
    if (c == game) return;
    game = c;
    if (mode == AUTO && !flows) aim(c);
  }
  /** Once the launcher is there: the helper may have gone with a restart. */
  void begin(Runnable started) {
    if (trying || !kept.getBoolean("allowed", false)) return;
    trying = true;
    one.execute(() -> { if (!open() && admin.start(false) == Admin.READY) started.run(); if (open() && mode != LEFT) { sent = -1; show(mode); } trying = false; });
  }
  /** The player wants it and is there to allow it; then says how that went, on another thread. */
  void allow(java.util.function.IntConsumer then) {
    one.execute(() -> { int how = open() ? Admin.READY : admin.start(true); if (how == Admin.READY && open()) kept.edit().putBoolean("allowed", true).apply(); then.accept(able ? Admin.READY : how); });
  }
  void look() { one.execute(this::open); }

  private void aim(int color) { goal = color; one.execute(() -> { if (able && going == null) going = one.scheduleWithFixedDelay(this::step, 0, STEP, TimeUnit.MILLISECONDS); }); }
  private void stop() { if (going != null) { going.cancel(false); going = null; } }
  private void step() {
    boolean flow = flows && !rests;
    if (flow) goal = Color.HSVToColor(new float[] {hue = (hue + 360 * STEP / (LONGEST * (float) Math.pow(SHORTEST / LONGEST, speed))) % 360, 1, 0.9f});
    int g = goal; float k = 1 - (float) Math.exp(-STEP / (flow ? 90 : SLOW)), far = 0; float[] want = {Color.red(g), Color.green(g), Color.blue(g)};
    for (int i = 0; i < 3; i++) { is[i] += (want[i] - is[i]) * k; far = Math.max(far, Math.abs(want[i] - is[i])); if (far < 1.5f) is[i] = want[i]; }
    seen = Color.rgb(Math.round(is[0]), Math.round(is[1]), Math.round(is[2]));
    if (seen != sent && write(Color.red(seen) + "," + Color.green(seen) + "," + Color.blue(seen) + "\n")) sent = seen;
    if (!flow && far < 1.5f || !able) { stop(); kept.edit().putInt("seen", seen).apply(); }
  }
  /** Whether the helper is listening. */
  private boolean open() {
    if (to == null) try { if (pipe.exists()) to = Os.open(pipe.getPath(), OsConstants.O_WRONLY | OsConstants.O_NONBLOCK, 0); } catch (ErrnoException e) { /* nobody listens */ }
    return able = to != null;
  }
  private boolean write(String s) {
    if (!open()) return false;
    byte[] b = s.getBytes(StandardCharsets.US_ASCII);
    try { return Os.write(to, b, 0, b.length) == b.length; }
    catch (ErrnoException | InterruptedIOException e) { try { Os.close(to); } catch (ErrnoException x) { /* gone already */ } to = null; able = false; return false; }
  }
  void close() { one.execute(this::stop); one.shutdown(); }
}
