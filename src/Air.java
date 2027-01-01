package com.kyozx.portalhome;

import java.util.Random;

/** Quiet music without an end, made while it plays: four wide chords that melt into each other, and now and then a small bell that is heard again
 *  from afar. Nothing is stored and nothing repeats exactly. Nothing of Android in here, so it can be tried on a computer. */
final class Air {
  static final int RATE = 32000;
  // D with a seventh and ninth, B minor, G, A: each from low to high, a step or none away from the one before
  private static final int[][] CHORDS = {{38, 45, 54, 61, 64}, {35, 42, 57, 62, 64}, {43, 50, 54, 59, 69}, {33, 45, 52, 59, 66}};
  private static final int[] BELLS = {74, 76, 78, 81, 83, 86, 88};
  private static final int LONG = 13 * RATE, MELT = 5 * RATE; // a chord, and how long the next one takes to come
  private static final int PARTS = 4, N = 4096;
  private static final float[] SINE = new float[N + 1];
  static { for (int i = 0; i <= N; i++) SINE[i] = (float) Math.sin(2 * Math.PI * i / N); }
  private static float sine(double phase) { double x = phase * N; int i = (int) x; float k = (float) (x - i); i &= N - 1; return SINE[i] + (SINE[i + 1] - SINE[i]) * k; }

  /** One chord: its tones, each a little apart at the left and at the right. */
  private static final class Chord {
    final double[] left, right, step; final double[] slow = new double[5]; final float[] loud;
    Chord(int[] tones, Random g) {
      int n = tones.length * PARTS;
      left = new double[n]; right = new double[n]; step = new double[n]; loud = new float[n];
      for (int i = 0; i < n; i++) {
        int part = i % PARTS + 1; double hz = 440 * Math.pow(2, (tones[i / PARTS] - 69) / 12.0);
        step[i] = hz * part / RATE; left[i] = g.nextDouble(); right[i] = g.nextDouble();
        loud[i] = (float) (Math.pow(part, -1.7) * (hz * part > 3200 ? 0.3 : 1) * (i / PARTS == 0 ? 0.45 : 1));
      }
      for (int i = 0; i < slow.length; i++) slow[i] = g.nextDouble();
    }
  }
  private static final class Bell { double a, b, step; float loud, side; }

  private final Random g;
  private Chord now, next; private int which, at;
  private final Bell[] bells = {new Bell(), new Bell(), new Bell()}; private int wait, bell;
  // a room: four echoes that feed each other, and a far one that goes from side to side
  private final float[][] room = {new float[1361], new float[1733], new float[2089], new float[2543]}; private final int[] r = new int[4]; private final float[] soft = new float[4];
  private final float[] farL = new float[(int) (0.46f * RATE)], farR = new float[(int) (0.46f * RATE)]; private int far;
  Air(long seed) { g = new Random(seed); which = g.nextInt(CHORDS.length); now = new Chord(CHORDS[which], g); wait = 4 * RATE; }

  /** Left and right in turn, from -1 to 1. */
  void fill(float[] out, int frames) {
    for (int f = 0; f < frames; f++) {
      if (at == LONG - MELT) next = new Chord(CHORDS[(which + 1) % CHORDS.length], g);
      float l = 0, rr = 0, come = next == null ? 0 : (at - (LONG - MELT)) / (float) MELT;
      for (int c = 0; c < 2; c++) {
        Chord h = c == 0 ? now : next;
        if (h == null) continue;
        float much = (float) Math.sqrt(c == 0 ? 1 - come : come); // together always as loud
        for (int i = 0; i < h.step.length; i++) {
          int tone = i / PARTS;
          if (i % PARTS == 0) h.slow[tone] += (0.05 + 0.013 * tone) / RATE;
          float w = h.loud[i] * much * (0.62f + 0.38f * sine(h.slow[tone] - Math.floor(h.slow[tone])));
          l += w * sine(h.left[i]); rr += w * sine(h.right[i]);
          h.left[i] += h.step[i] * 0.9988; if (h.left[i] >= 1) h.left[i] -= 1;
          h.right[i] += h.step[i] * 1.0012; if (h.right[i] >= 1) h.right[i] -= 1;
        }
      }
      if (++at >= LONG) { now = next; next = null; which = (which + 1) % CHORDS.length; at = 0; }
      l *= 0.016f; rr *= 0.016f;

      if (--wait <= 0) { // another bell
        Bell b = bells[bell = (bell + 1) % bells.length];
        b.step = 440 * Math.pow(2, (BELLS[g.nextInt(BELLS.length)] - 69) / 12.0) / RATE; b.a = b.b = 0; b.loud = 0.014f + 0.012f * g.nextFloat(); b.side = 0.2f + 0.6f * g.nextFloat();
        wait = (int) ((2.2 + 4.5 * g.nextDouble()) * RATE);
      }
      float bl = 0, br = 0;
      for (Bell b : bells) {
        if (b.loud < 1e-5f) continue;
        float rise = Math.min(1, (float) (b.a / (b.step * 0.006 * RATE))), v = b.loud * rise * (sine(b.a - Math.floor(b.a)) + 0.22f * sine(b.b - Math.floor(b.b)));
        b.a += b.step; b.b += b.step * 2.76; b.loud *= 0.999962f;
        bl += v * (1 - b.side); br += v * b.side;
      }
      float el = farL[far], er = farR[far];
      farL[far] = br + er * 0.46f; farR[far] = bl + el * 0.46f;
      if (++far == farL.length) far = 0;
      bl += el * 0.7f; br += er * 0.7f;

      float in = (l + rr) * 0.35f + (bl + br) * 0.6f, sum = 0;
      for (int i = 0; i < 4; i++) { soft[i] += (room[i][r[i]] - soft[i]) * 0.38f; sum += soft[i]; }
      for (int i = 0; i < 4; i++) { room[i][r[i]] = in + (soft[i] - sum * 0.5f) * 0.80f; if (++r[i] == room[i].length) r[i] = 0; }
      out[f * 2] = l + bl + (soft[0] + soft[2]) * 0.42f;
      out[f * 2 + 1] = rr + br + (soft[1] + soft[3]) * 0.42f;
    }
  }
}
