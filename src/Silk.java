package com.kyozx.portalhome;

import android.graphics.*;
import java.util.Random;

/** What moves behind everything: ribbons of silk, each a strip of fine threads that is bent anew for every picture, with a light wandering along
 *  it, and specks drifting over them. The strips are bent by the graphics chip, so they cost less than a picture as large as the screen. */
final class Silk {
  private static final int N = 56; // bends along a ribbon
  private static final double TURN = Math.PI * 2;
  private final Bitmap cloth = cloth();
  private final float[] at = new float[(N + 1) * 3 * 2];
  private final int[] light = new int[(N + 1) * 3];
  private static final int SPECKS = 46;
  private final float[] x0 = new float[SPECKS], y0 = new float[SPECKS], big = new float[SPECKS], shine = new float[SPECKS], pace = new float[SPECKS];

  Silk() {
    Random g = new Random(5);
    for (int i = 0; i < SPECKS; i++) { x0[i] = g.nextFloat(); y0[i] = g.nextFloat(); big[i] = 1 + g.nextFloat() * g.nextFloat() * 3; shine[i] = 0.18f + g.nextFloat() * 0.5f; pace[i] = 0.4f + g.nextFloat(); }
  }

  /** t in seconds; much from 0 to 1. For a picture 1920 wide. */
  void draw(Canvas c, Paint p, float tall, double t, float much) {
    p.setShader(null); p.setColor(0xFFFFFFFF);
    //           middle        height  how high it swings  how often along it   seconds for a swing  strength
    ribbon(c, p, tall * 0.70f, 250, 84, 34, 0.62, 1.45, 0.95, 13, 9, 11, 0.0, 0.62f * much, t);
    ribbon(c, p, tall * 0.76f, 190, 66, 40, 0.80, 1.90, 1.25, 17, 12, 9, 2.1, 0.50f * much, t);
    ribbon(c, p, tall * 0.64f, 130, 96, 26, 0.50, 1.15, 1.60, 21, 14, 13, 4.3, 0.36f * much, t);
    for (int i = 0; i < SPECKS; i++) {
      double x = (x0[i] * 1960 + t * 7 * pace[i] + 10 * Math.sin(t / 3 + i)) % 1960 - 20, y = ((y0[i] * (tall + 40) - t * 5 * pace[i]) % (tall + 40) + tall + 40) % (tall + 40) - 20;
      p.setAlpha((int) (255 * much * shine[i] * (0.65 + 0.35 * Math.sin(t * 0.9 * pace[i] + i * 1.7))));
      c.drawCircle((float) x, (float) y, big[i], p);
    }
    p.setAlpha(255);
  }
  private void ribbon(Canvas c, Paint p, float mid, float high, float swing, float ripple, double f1, double f2, double f3, double s1, double s2, double s3, double from, float much, double t) {
    for (int i = 0; i <= N; i++) {
      double k = (double) i / N, x = -40 + k * 2000;
      double y = mid + swing * Math.sin(TURN * (k * f1 - t / s1) + from) + ripple * Math.sin(TURN * (k * f2 + t / s2) + from * 2);
      double h = high * (0.34 + 0.66 * Math.sin(TURN * (k * f3 - t / s3) + from * 1.3)); // now and then the cloth turns over
      double fold = high * 0.10 * Math.sin(TURN * (k * f2 * 1.2 - t / s1) + from);
      double l = 0.5 + 0.5 * Math.sin(TURN * (k * 0.9 - t / (s2 * 0.9)) + from * 1.7); l = 0.22 + 0.78 * l * l;
      int a = (int) (255 * much * l) << 24 | 0xFFFFFF;
      for (int row = 0; row < 3; row++) {
        int n = row * (N + 1) + i;
        at[n * 2] = (float) x; at[n * 2 + 1] = (float) (y + h * (row - 1) * 0.5 + (row == 1 ? fold : 0)); light[n] = a;
      }
    }
    p.setAlpha(255);
    c.drawBitmapMesh(cloth, N, 2, at, 0, light, 0, p);
  }
  /** A cut through the cloth: a bright hem, a faint body, and its threads. */
  private static Bitmap cloth() {
    int h = 256;
    Bitmap b = Bitmap.createBitmap(4, h, Bitmap.Config.ARGB_8888);
    for (int y = 0; y < h; y++) {
      float v = y / (h - 1f), body = 0.17f * (1 - v) * (1 - v) + 0.02f;
      float thread = (float) Math.pow(0.5 + 0.5 * Math.cos(v * Math.PI * 2 * 15), 10) * 0.20f * (1 - 0.7f * v);
      float hem = (float) Math.exp(-Math.pow((v - 0.025) / 0.011, 2)) * 0.62f, low = (float) Math.exp(-Math.pow((v - 0.975) / 0.010, 2)) * 0.26f;
      float edge = Math.min(1, Math.min(v, 1 - v) / 0.014f); // nothing at the very edge, so it is smooth
      int a = Math.round(255 * Math.min(1, body + thread + hem + low) * edge);
      for (int x = 0; x < 4; x++) b.setPixel(x, y, a << 24 | 0xFFFFFF);
    }
    b.setHasMipMap(true);
    return b;
  }
}
