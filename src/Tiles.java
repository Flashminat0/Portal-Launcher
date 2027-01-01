package com.kyozx.portalhome;

import android.graphics.*;
import android.graphics.drawable.*;

/** Small pictures made once: the background for a colour, an app's icon as a square tile, and the colours of a picture. */
final class Tiles {
  private Tiles() {}
  static final int BLUE = 0xFF2A3FB0;

  /** The background for a colour, made once and small: drawing it is one stretched picture instead of two gradients. */
  static Bitmap backdrop(int color) { return backdrop(color, Color.HSVToColor(new float[] {(hueOf(color) + 28) % 360, 0.7f, 0.42f})); }
  static Bitmap backdrop(int color, int other) {
    Bitmap b = Bitmap.createBitmap(384, 216, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    Paint p = new Paint();
    p.setDither(true);
    c.drawColor(0xFF070813);
    p.setShader(new RadialGradient(70, 150, 190, other, other & 0xFFFFFF, Shader.TileMode.CLAMP)); c.drawPaint(p);
    p.setShader(new RadialGradient(235, 85, 215, color, color & 0xFFFFFF, Shader.TileMode.CLAMP)); c.drawPaint(p);
    p.setShader(new LinearGradient(0, 0, 0, 216, new int[] {0x66000008, 0, 0x66000008}, null, Shader.TileMode.CLAMP)); c.drawPaint(p);
    return b;
  }
  static float hueOf(int color) { float[] h = new float[3]; Color.colorToHSV(color, h); return h[0]; }

  /** The icon filling a square, as on the console: an adaptive icon without its mask, an old one on a dark tile. */
  static Bitmap tile(Drawable d) {
    int n = 256;
    Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    c.drawColor(0xFF1C1F2A);
    if (d instanceof AdaptiveIconDrawable) {
      int m = n / 4; // the layers are 108 units for the 72 that show
      for (Drawable l : new Drawable[] {((AdaptiveIconDrawable) d).getBackground(), ((AdaptiveIconDrawable) d).getForeground()})
        if (l != null) { l.setBounds(-m, -m, n + m, n + m); l.draw(c); }
    } else {
      int m = n / 8;
      d.setBounds(m, m, n - m, n - m);
      d.draw(c);
    }
    return b;
  }

  /** The icon's main colour, dark enough for white text; blue when the icon has none or many. */
  static int tint(Bitmap b) { return tints(b)[0]; }
  /** And the next one, a little darker, for the other side of the background. */
  static int[] tints(Bitmap b) {
    Bitmap s = Bitmap.createScaledBitmap(b, 16, 16, true);
    float[] h = new float[3];
    float[] parts = new float[12]; // of the colour wheel: the strongest one, not an average (Chrome's came out brown)
    float all = 0;
    for (int i = 0; i < 256; i++) {
      Color.colorToHSV(s.getPixel(i % 16, i / 16), h);
      float w = h[1] * h[2];
      parts[(int) (h[0] / 30) % 12] += w;
      all += w;
    }
    int best = 0;
    for (int i = 1; i < 12; i++) if (parts[i] > parts[best]) best = i;
    float hue = all < 20 || parts[best] < all / 2 ? 228 : best * 30 + 15; // blue for an icon of many colours
    int next = -1;
    for (int i = 0; i < 12; i++) if (i != best && Math.min((i - best + 12) % 12, (best - i + 12) % 12) > 1 && (next < 0 || parts[i] > parts[next])) next = i;
    float two = next >= 0 && parts[next] > all * 0.12f ? next * 30 + 15 : (hue + 28) % 360;
    return new int[] {Color.HSVToColor(new float[] {hue, 0.72f, 0.58f}), Color.HSVToColor(new float[] {two, 0.7f, 0.42f})};
  }
}
