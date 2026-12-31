package com.kyozx.portalhome;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import java.io.*;
import java.util.Random;

/** What lies behind the home screen: the colour of the picked app, one of a few scenes, or a picture of the player's own.
 *  The scenes are drawn here, once, so the app carries no big pictures and nothing moves behind the apps. */
final class Walls {
  static final int AUTO = 0, SCENES = 5, OWN = SCENES + 1;
  private final Context c;
  private final SharedPreferences kept;
  private final File file;
  Bitmap now; // null: the colour of the picked app
  private int pick;

  Walls(Context c) {
    this.c = c;
    kept = c.getSharedPreferences("walls", 0);
    file = new File(c.getFilesDir(), "wall.jpg");
    show(kept.getInt("pick", AUTO));
  }
  int pick() { return pick; }
  private void show(int i) {
    now = i == AUTO ? null : i == OWN ? BitmapFactory.decodeFile(file.getPath()) : scene(i, 1280, 720);
    pick = now == null ? AUTO : i; // a picture that is gone: back to the colours
  }
  void choose(int i) { show(i); kept.edit().putInt("pick", pick).apply(); }

  /** Copies a picture in at the screen's size, darkened where the words go. Not on the main thread. */
  void take(Uri from) throws IOException {
    Bitmap in = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), from), (d, info, s) -> {
      d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
      float k = Math.max(1920f / info.getSize().getWidth(), 1080f / info.getSize().getHeight());
      if (k < 1) d.setTargetSize(Math.max(1, Math.round(info.getSize().getWidth() * k)), Math.max(1, Math.round(info.getSize().getHeight() * k)));
    });
    Bitmap out = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
    Canvas v = new Canvas(out);
    float k = Math.max(1920f / in.getWidth(), 1080f / in.getHeight()), w = in.getWidth() * k, h = in.getHeight() * k;
    v.drawBitmap(in, null, new RectF((1920 - w) / 2, (1080 - h) / 2, (1920 + w) / 2, (1080 + h) / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
    shade(v, 1920, 1080);
    File part = new File(c.getFilesDir(), "wall.tmp");
    try (FileOutputStream o = new FileOutputStream(part)) { out.compress(Bitmap.CompressFormat.JPEG, 88, o); }
    if (!part.renameTo(file)) throw new IOException("not kept");
  }

  private static void fill(Canvas c, Shader s) { Paint p = new Paint(); p.setDither(true); p.setShader(s); c.drawPaint(p); }
  private static void shade(Canvas c, int w, int h) {
    fill(c, new LinearGradient(0, 0, 0, h, new int[] {0xA8000008, 0x38000008, 0x14000008, 0x90000008}, new float[] {0, .27f, .5f, 1}, Shader.TileMode.CLAMP));
    fill(c, new LinearGradient(0, 0, w * .57f, 0, 0x70000008, 0x00000008, Shader.TileMode.CLAMP));
  }
  private static void sky(Canvas c, int h, int... colors) { fill(c, new LinearGradient(0, 0, 0, h, colors, null, Shader.TileMode.CLAMP)); }
  private static void glow(Canvas c, float x, float y, float r, int color) { fill(c, new RadialGradient(x, y, r, color, color & 0xFFFFFF, Shader.TileMode.CLAMP)); }
  private static void stars(Canvas c, int w, float to, int n, long seed) {
    Random g = new Random(seed);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(0xFFFFFFFF);
    for (int i = 0; i < n; i++) { p.setAlpha(40 + g.nextInt(190)); c.drawCircle(g.nextFloat() * w, g.nextFloat() * to, w * (.0003f + g.nextFloat() * g.nextFloat() * .0011f), p); }
  }
  /** A row of hills: a few waves of different length added up, rough for mountains and smooth for dunes. */
  private static void hills(Canvas c, int w, int h, float base, float high, float rough, long seed, int top, int bottom) {
    Random g = new Random(seed);
    float a = g.nextFloat() * 6, b = g.nextFloat() * 6, d = g.nextFloat() * 6;
    Path l = new Path(); l.moveTo(0, h);
    float step = w / 240f, jag = 0;
    for (int i = 0; i <= 240; i++) {
      float x = i / 240f;
      jag = jag * .8f + (g.nextFloat() - .5f) * rough;
      l.lineTo(i * step, h * (base - high * (float) (.5 * Math.sin(x * 5 + a) + .3 * Math.sin(x * 11 + b) + .2 * Math.sin(x * 23 + d)) - high * jag));
    }
    l.lineTo(w, h); l.close();
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setDither(true);
    p.setShader(new LinearGradient(0, h * (base - high), 0, h, top, bottom, Shader.TileMode.CLAMP));
    c.drawPath(l, p);
  }

  /** 1 night mountains, 2 sunset sea, 3 northern lights, 4 nebula, 5 plain dark. */
  static Bitmap scene(int i, int w, int h) {
    Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    switch (i) {
      case 1:
        sky(c, h, 0xFF070B22, 0xFF1B2A5C, 0xFF5A5C9A, 0xFF8E7FAE); stars(c, w, h * .55f, 170, 4);
        glow(c, w * .74f, h * .26f, h * .3f, 0x50DCE4FF); Paint moon = new Paint(Paint.ANTI_ALIAS_FLAG); moon.setColor(0xFFF1F3FF); c.drawCircle(w * .74f, h * .26f, h * .042f, moon);
        hills(c, w, h, .60f, .13f, .5f, 3, 0xFF4A4F8C, 0xFF3A3F78); hills(c, w, h, .71f, .12f, .45f, 8, 0xFF2A3166, 0xFF20264F); hills(c, w, h, .84f, .10f, .35f, 12, 0xFF121735, 0xFF080A1C);
        break;
      case 2:
        sky(c, h, 0xFF1A1440, 0xFF6B2C6E, 0xFFD9576B, 0xFFFFB26B); glow(c, w * .66f, h * .60f, h * .55f, 0x90FFD79A);
        Paint sun = new Paint(Paint.ANTI_ALIAS_FLAG); sun.setColor(0xFFFFE9C2); c.drawCircle(w * .66f, h * .58f, h * .085f, sun);
        Paint sea = new Paint(); sea.setDither(true); sea.setShader(new LinearGradient(0, h * .62f, 0, h, 0xFFB64C6C, 0xFF140F33, Shader.TileMode.CLAMP)); c.drawRect(0, h * .62f, w, h, sea);
        Random g = new Random(6); Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG); shine.setColor(0xFFFFDDA8);
        for (int n = 0; n < 60; n++) { float k = g.nextFloat(), y = h * (.63f + .33f * k), x = w * .66f + (float) g.nextGaussian() * w * (.02f + .07f * k), l = w * (.008f + .03f * g.nextFloat()); shine.setAlpha(Math.round(130 * (1 - k) + 14)); c.drawRoundRect(x - l, y, x + l, y + h * .003f, 2, 2, shine); }
        break;
      case 3:
        sky(c, h, 0xFF03101F, 0xFF06283A, 0xFF0B3F4A); stars(c, w, h * .7f, 190, 9);
        for (int n = 0; n < 3; n++) { // curtains of light: thin upright strips along a wave
          Paint q = new Paint();
          for (int x = 0; x < w; x += 2) {
            float k = x / (float) w, y = h * (.44f + .06f * n + .10f * (float) Math.sin(k * (4 + n) + n * 2) + .03f * (float) Math.sin(k * 17 + n)), tall = h * (.30f + .08f * (float) Math.sin(k * 9 + n));
            int a = Math.round(46 + 34 * (float) Math.sin(k * 31 + n * 3)); int color = n == 1 ? 0x7C5CFF : 0x37F0A8;
            q.setShader(new LinearGradient(0, y - tall, 0, y, new int[] {color, a << 24 | color, color}, new float[] {0, .82f, 1}, Shader.TileMode.CLAMP)); c.drawRect(x, y - tall, x + 2, y, q);
          }
        }
        hills(c, w, h, .80f, .09f, .5f, 21, 0xFF06202A, 0xFF020A10); hills(c, w, h, .90f, .06f, .4f, 27, 0xFF031017, 0xFF010508);
        break;
      case 4:
        c.drawColor(0xFF070512); glow(c, w * .30f, h * .62f, h * .75f, 0x8C3B1C8F); glow(c, w * .66f, h * .36f, h * .70f, 0x8CB0307C); glow(c, w * .82f, h * .66f, h * .5f, 0x7020589E); glow(c, w * .58f, h * .42f, h * .26f, 0x60FFB98A);
        stars(c, w, h, 420, 15);
        break;
      default:
        c.drawColor(0xFF0A0B10); glow(c, w * .5f, h * .35f, h * .9f, 0x401F2433);
    }
    shade(c, w, h);
    return b;
  }
}
