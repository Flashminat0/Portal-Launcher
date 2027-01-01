package com.kyozx.portalhome;

import android.graphics.*;
import java.util.*;

/** What the home screen is drawn with: words, frames, pictures with round corners, and the small signs. For a picture 1920 wide. */
final class Pen {
  static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL), MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL), PLAIN = Typeface.DEFAULT;
  static final int WHITE = 0xFFFFFFFF;
  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final RectF r = new RectF(), one = new RectF();
  private final Path path = new Path();
  private final Matrix m = new Matrix();
  private final Map<Bitmap, BitmapShader> shaders = new HashMap<>(); // rounded pictures without a clip each

  /** White, seen through by so much. */
  static int white(float a) { return Math.round(255 * Math.max(0, Math.min(1, a))) << 24 | 0xFFFFFF; }
  static float mix(float a, float b, float k) { return a + (b - a) * k; }
  private Paint fill(int color) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(color); return p; }
  private Paint line(int color, float wide) { p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(wide); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(color); return p; }

  // Words
  void text(Canvas c, String s, float x, float y, float size, Typeface f, int color, Paint.Align side) {
    fill(color); p.setTypeface(f); p.setTextSize(size); p.setTextAlign(side);
    c.drawText(s, x, y, p);
  }
  void text(Canvas c, String s, float x, float y, float size, Typeface f, int color) { text(c, s, x, y, size, f, color, Paint.Align.LEFT); }
  float wide(String s, float size, Typeface f) { p.setTypeface(f); p.setTextSize(size); return p.measureText(s); }
  /** In one line, cut off with dots when it is too long. */
  void cut(Canvas c, String s, float x, float y, float size, int color, float wide, Paint.Align side) {
    p.setTypeface(PLAIN); p.setTextSize(size);
    int n = p.breakText(s, true, wide, null);
    text(c, n < s.length() ? s.substring(0, Math.max(0, n - 1)).trim() + "…" : s, x, y, size, PLAIN, color, side);
  }
  /** Over as many lines as are allowed; returns where the last one is. */
  float lines(Canvas c, String s, float x, float y, float size, Typeface f, int color, float wide, int most, float step) {
    String l = "";
    int n = 1;
    for (String w : s.split(" ")) {
      String more = l.isEmpty() ? w : l + " " + w;
      if (l.isEmpty() || wide(more, size, f) <= wide) { l = more; continue; }
      if (n == most) { while (!l.isEmpty() && wide(l + "…", size, f) > wide) l = l.substring(0, l.length() - 1); l += "…"; break; }
      text(c, l, x, y, size, f, color);
      y += step; n++; l = w;
    }
    text(c, l, x, y, size, f, color);
    return y;
  }

  // Shapes
  void block(Canvas c, float left, float top, float right, float bottom, float round, int color) { c.drawRoundRect(left, top, right, bottom, round, round, fill(color)); }
  void block(Canvas c, RectF b, float round, int color) { c.drawRoundRect(b, round, round, fill(color)); }
  void dot(Canvas c, float x, float y, float big, int color) { c.drawCircle(x, y, big, fill(color)); }
  void stroke(Canvas c, float x, float y, float x2, float y2, float wide, int color) { c.drawLine(x, y, x2, y2, line(color, wide)); }
  /** The console's ring: a thin bright line a little off what it goes around, white above and warm below. */
  void ring(Canvas c, RectF b, float round, float alpha) {
    if (alpha <= 0.01f) return;
    line(WHITE, 3.5f);
    p.setShader(new LinearGradient(0, b.top, 0, b.bottom, WHITE, 0xFFE3C4C8, Shader.TileMode.CLAMP)); p.setAlpha(Math.round(255 * Math.min(1, alpha)));
    c.drawRoundRect(b.left - 6, b.top - 6, b.right + 6, b.bottom + 6, round + 6, round + 6, p);
    fill(WHITE);
  }
  void picture(Canvas c, Bitmap b, RectF to, float round, float alpha) {
    if (alpha <= 0) return;
    if (shaders.size() > 150) shaders.clear(); // a long library: let go of the covers that went by
    BitmapShader s = shaders.computeIfAbsent(b, x -> new BitmapShader(x, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
    m.setScale(to.width() / b.getWidth(), to.height() / b.getHeight()); m.postTranslate(to.left, to.top);
    s.setLocalMatrix(m);
    fill(WHITE); p.setShader(s); p.setAlpha(Math.round(255 * Math.min(1, alpha)));
    c.drawRoundRect(to, round, round, p);
    fill(WHITE);
  }
  /** A shader keeps its picture, and the old ones may be gone. */
  void forget() { shaders.clear(); }
  void shadow(Canvas c, float x, float y, float s, float alpha) { block(c, x - 10, y - 2, x + s + 10, y + s + 22, 36, Math.round(0x4D * alpha) << 24 | 8); }

  // Signs
  /** A small cloud, w from its middle to its side. */
  void cloud(Canvas c, float x, float y, float w) {
    fill(WHITE);
    c.drawCircle(x - w * 0.52f, y + w * 0.18f, w * 0.46f, p); c.drawCircle(x + w * 0.02f, y - w * 0.18f, w * 0.58f, p); c.drawCircle(x + w * 0.58f, y + w * 0.22f, w * 0.42f, p);
    c.drawRoundRect(x - w * 0.55f, y + w * 0.1f, x + w * 0.6f, y + w * 0.64f, w * 0.27f, w * 0.27f, p);
  }
  /** On a picture that is not on the Portal. */
  void far(Canvas c, RectF b, float round, float k) {
    fill(WHITE); p.setShader(new RadialGradient(b.right, b.bottom, 92 * k, 0xA6000008, 8, Shader.TileMode.CLAMP));
    c.drawRoundRect(b, round, round, p);
    cloud(c, b.right - 30 * k, b.bottom - 28 * k, 15 * k);
  }
  /** How much of something has come: a ring that fills; below 0 it only waits. */
  void part(Canvas c, RectF b, float round, float k, float done) {
    block(c, b, round, 0x8C000010);
    float x = b.centerX(), y = b.centerY(), w = 42 * k;
    one.set(x - w, y - w, x + w, y + w);
    c.drawArc(one, 0, 360, false, line(0x4DFFFFFF, 9 * k));
    if (done < 0) return;
    c.drawArc(one, -90, Math.max(3, 360 * done), false, line(WHITE, 9 * k));
    if (b.width() > 120) text(c, Math.round(done * 100) + "%", x, y + 9 * k, 26 * k, MEDIUM, WHITE, Paint.Align.CENTER);
  }
  void heart(Canvas c, float x, float y, float k) {
    dot(c, x, y, 19 * k, 0xCC101425);
    float s = 9.5f * k;
    path.rewind(); path.moveTo(x, y + s); path.cubicTo(x - 2.1f * s, y - 0.4f * s, x - 0.9f * s, y - 1.5f * s, x, y - 0.45f * s); path.cubicTo(x + 0.9f * s, y - 1.5f * s, x + 2.1f * s, y - 0.4f * s, x, y + s); path.close();
    c.drawPath(path, fill(0xFFFF5C7A));
  }
  void clock(Canvas c, float x, float y, float k) {
    dot(c, x, y, 19 * k, 0xCC101425);
    line(WHITE, 2.6f * k); c.drawCircle(x, y, 9.5f * k, p); c.drawLine(x, y, x, y - 6 * k, p); c.drawLine(x, y, x + 4.4f * k, y + 2 * k, p);
  }
  void pin(Canvas c, float x, float y) { dot(c, x, y + 3, 16, 0xB3101425); dot(c, x, y - 1, 6, WHITE); c.drawRect(x - 1.5f, y, x + 1.5f, y + 13, p); }
  void star(Canvas c, float x, float y, float big, float full) {
    path.rewind();
    for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + i * Math.PI / 5; float d = i % 2 == 0 ? big : big * 0.44f, px = x + d * (float) Math.cos(a), py = y + d * (float) Math.sin(a); if (i == 0) path.moveTo(px, py); else path.lineTo(px, py); }
    path.close();
    c.drawPath(path, fill(0x40FFFFFF));
    if (full <= 0) return;
    c.save(); c.clipRect(x - big, y - big, x - big + 2 * big * full, y + big); c.drawPath(path, fill(0xFFFFC83D)); c.restore();
  }
  /** A ring open below, filled so far. */
  void gauge(Canvas c, float x, float y, float full, int color) { c.drawArc(x + 3, y - 35, x + 73, y + 35, 135, 270 * full, false, line(color, 7)); }
  /** Light around a place. */
  void glow(Canvas c, float x, float y, float big, int color) {
    if (big <= 0) return;
    fill(WHITE); p.setShader(new RadialGradient(x, y, big, new int[] {color & 0xFFFFFF | 0x80000000, color & 0xFFFFFF | 0x38000000, color & 0xFFFFFF}, new float[] {0.45f, 0.7f, 1}, Shader.TileMode.CLAMP));
    c.drawCircle(x, y, big, p);
    fill(WHITE);
  }
  /** A surface that shines in a colour, with two brighter places wandering in it. t in seconds. */
  void shine(Canvas c, RectF b, float round, int color, double t, float much) {
    float w = b.width(), h = b.height(), big = Math.max(w * 0.55f, h);
    block(c, b, round, color & 0xFFFFFF | Math.round(0x52 * much) << 24);
    for (int i = 0; i < 2; i++) {
      float x = b.left + w * (0.5f + 0.46f * (float) Math.sin(t * (0.55 + 0.21 * i) + i * 2.4)), y = b.top + h * (0.5f + 0.5f * (float) Math.cos(t * (0.43 + 0.17 * i) + i));
      fill(WHITE); p.setShader(new RadialGradient(x, y, big, color & 0xFFFFFF | Math.round((i == 0 ? 0xB0 : 0x70) * much) << 24, color & 0xFFFFFF, Shader.TileMode.CLAMP));
      c.drawRoundRect(b, round, round, p);
    }
    fill(WHITE);
  }
  /** All colours side by side, the first one being from. */
  void rainbow(Canvas c, float left, float top, float right, float bottom, float round, float from) {
    int[] l = new int[13];
    for (int i = 0; i < l.length; i++) l[i] = Color.HSVToColor(new float[] {(from + i * 30) % 360, 1, 1});
    fill(WHITE); p.setShader(new LinearGradient(left, 0, right, 0, l, null, Shader.TileMode.CLAMP));
    c.drawRoundRect(left, top, right, bottom, round, round, p);
    fill(WHITE);
  }
  /** One of several to choose from: an open ring, or a blue one with a tick. */
  void choice(Canvas c, float x, float y, float on) {
    c.drawCircle(x, y, 12, line(0x66FFFFFF, 2.6f));
    if (on <= 0) return;
    dot(c, x, y, 14 * on, 0xFF3B82F6);
    line(white(on), 3.2f); c.drawLine(x - 5.5f, y + 0.5f, x - 1.5f, y + 4.5f, p); c.drawLine(x - 1.5f, y + 4.5f, x + 6, y - 4.5f, p);
  }
  /** What is in the layer comes out of nothing at its left, and is a little darker at its foot. k: how far across it is whole. */
  void melt(Canvas c, RectF b, float k) {
    fill(0xFF000000); p.setShader(new LinearGradient(0, b.top + b.height() * 0.5f, 0, b.bottom, 8, 0x8C000008, Shader.TileMode.CLAMP)); c.drawRect(b, p);
    p.setShader(new LinearGradient(b.left, 0, b.left + b.width() * k, 0, new int[] {0, 0x66000000, 0xFF000000}, new float[] {0, 0.5f, 1}, Shader.TileMode.CLAMP));
    p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN)); c.drawRect(b.left - 200, b.top, b.right, b.bottom, p); p.setXfermode(null);
    fill(WHITE);
  }
  /** The console's button that says yes. */
  void cross(Canvas c, float x, float y, int color) { line(color, 3.4f); c.drawCircle(x, y, 15, p); c.drawLine(x - 5.5f, y - 5.5f, x + 5.5f, y + 5.5f, p); c.drawLine(x + 5.5f, y - 5.5f, x - 5.5f, y + 5.5f, p); }
  void chevron(Canvas c, float x, float y, int color) { line(color, 4); c.drawLine(x, y - 14, x + 14, y, p); c.drawLine(x + 14, y, x, y + 14, p); }
  void wifi(Canvas c, float x, float y, int color) { line(color, 4); for (int i = 1; i <= 3; i++) c.drawArc(x - i * 7, y - i * 7, x + i * 7, y + i * 7, 225, 90, false, p); dot(c, x, y - 1, 3, color); }
  /** The percent and a battery filled to it, ending at x. */
  void battery(Canvas c, float x, int full, boolean charging) {
    c.drawRoundRect(x - 46, 50, x - 5, 73, 6, 6, line(WHITE, 3));
    c.drawRect(x - 2, 57, x + 2, 66, fill(WHITE));
    block(c, x - 41, 55, x - 41 + 31 * full / 100f, 68, 2, charging ? 0xFF5FE08A : full <= 15 ? 0xFFFF6B5E : WHITE);
    text(c, full + "%", x - 56, 72, 27, PLAIN, WHITE, Paint.Align.RIGHT);
  }
}
