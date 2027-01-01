package com.kyozx.portalhome;

import android.content.Context;
import android.graphics.*;
import android.view.KeyEvent;
import java.util.*;

/** What the Portal wakes up to: the time and the day, and the game that was being played, with a moment of it behind. Any button goes home,
 *  and Cross goes on with the game. Drawn for the home screen and for Wake. */
final class Welcome {
  static final float BEAT = 2.1f, LIVELY = 25 * BEAT; // seconds
  final Silk silk;
  private final Context context;
  private final Covers covers;
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final RectF r = new RectF(), box = new RectF(), card = new RectF();
  private final Typeface light = Typeface.create("sans-serif-light", Typeface.NORMAL), medium = Typeface.create("sans-serif-medium", Typeface.NORMAL), thin = Typeface.create("sans-serif-thin", Typeface.NORMAL);
  private final Bitmap logo;
  private Games.Game game;
  private String name, played;
  private List<Bitmap> scenes = new ArrayList<>();

  Welcome(Context c, Covers covers, Silk silk) { context = c; this.covers = covers; this.silk = silk; logo = BitmapFactory.decodeResource(c.getResources(), R.drawable.mark); }

  /** The game that was played last, or null. */
  void game(Games.Game g, String name, String played) {
    this.name = name; this.played = played;
    if (Objects.equals(g == null ? null : g.key(), game == null ? null : game.key())) { game = g; return; }
    game = g; scenes = new ArrayList<>();
  }
  Games.Game game() { return game; }
  /** Its pictures, read only when the screen is about to be needed. */
  void ready(Runnable redraw) { Games.Game g = game; if (g != null && scenes.isEmpty()) covers.stills(g, l -> { if (g == game) { scenes = l; redraw.run(); } }); }
  /** They take room that a game may want. */
  void done() { scenes = new ArrayList<>(); }
  boolean goesOn(int key) { return game != null && (key == KeyEvent.KEYCODE_BUTTON_A || key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER); }
  boolean goesOn(float x, float y) { return game != null && card.contains(x, y); }
  String spoken() { return game == null ? Home.say("Nhấn nút bất kỳ để bắt đầu", "Press any button to start") : Home.say("Bạn đang chơi ", "You were playing ") + name + Home.say(". Nhấn X để chơi tiếp, nút khác để về màn hình chính", ". Press Cross to continue, any other button for home"); }

  /** For a picture 1920 wide, now seconds after the wake. plain is what lies behind when there is no game. */
  void draw(Canvas c, float tall, float now, double clock, Bitmap plain) {
    float in = ease(now / 0.7f), late = ease((now - 0.25f) / 0.7f);
    Bitmap back = game == null ? plain : covers.back(game);
    r.set(0, 0, 1920, tall);
    p.setShader(null); p.setColor(0xFFFFFFFF);
    float seen = scenes.isEmpty() ? 0 : ease((now - 0.15f) / 1.2f);
    if (seen > 0) { box.set(1920 - tall * 1.5f, 0, 1920, tall); Film.scenes(c, p, scenes, (long) (now * 1000), box); Film.ground(c, p, back, tall, r, box.left, seen); }
    else c.drawBitmap(back, null, r, p);
    silk.draw(c, p, tall, clock, 1 - 0.35f * seen);
    time(c, in, late);
    if (game == null) { logo(c, 960, tall - 300, 1, now, late); text(c, Home.say("Nhấn nút bất kỳ để bắt đầu", "Press any button to start"), 960, tall - 130, 30, Typeface.DEFAULT, 0xC8, late, Paint.Align.CENTER); return; }

    float s = 248, x = 96, y = tall - 96 - s + 30 * (1 - late);
    card.set(x - 30, y - 30, 1300, tall - 60);
    r.set(x, y, x + s, y + s);
    Bitmap b = covers.tile(game);
    p.setColor(0x4D000008); p.setAlpha(Math.round(0x4D * late)); c.drawRoundRect(x - 8, y, x + s + 8, y + s + 20, 34, 34, p);
    BitmapShader art = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    Matrix m = new Matrix(); m.setRectToRect(new RectF(0, 0, b.getWidth(), b.getHeight()), r, Matrix.ScaleToFit.FILL); art.setLocalMatrix(m);
    p.setColor(0xFFFFFFFF); p.setShader(art); p.setAlpha(Math.round(255 * late)); c.drawRoundRect(r, 25, 25, p); p.setShader(null);
    x += s + 44;
    text(c, Home.say("Bạn đang chơi", "You were playing"), x, y + 46, 28, Typeface.DEFAULT, 0xB3, late, Paint.Align.LEFT);
    p.setTypeface(medium); p.setTextSize(54);
    String n = name; while (n.length() > 4 && p.measureText(n) > 1130) n = n.substring(0, n.length() - 2).trim() + "…";
    text(c, n, x, y + 108, 54, medium, 0xFF, late, Paint.Align.LEFT);
    text(c, played, x, y + 156, 28, Typeface.DEFAULT, 0xB3, late, Paint.Align.LEFT);
    // what Cross does
    float cy = y + s - 24;
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3.4f); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(0xFFFFFFFF); p.setAlpha(Math.round(255 * late));
    c.drawCircle(x + 22, cy, 21, p); c.drawLine(x + 14.5f, cy - 7.5f, x + 29.5f, cy + 7.5f, p); c.drawLine(x + 29.5f, cy - 7.5f, x + 14.5f, cy + 7.5f, p);
    p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.BUTT);
    text(c, Home.say("Chơi tiếp", "Continue"), x + 58, cy + 10, 30, medium, 0xFF, late, Paint.Align.LEFT);
    // and the PS button, beating
    logo(c, 1764, tall - 158, 0.62f, now, late);
    text(c, Home.say("Màn hình chính", "Home"), 1764, tall - 66, 26, Typeface.DEFAULT, 0xC8, late, Paint.Align.CENTER);
  }
  /** At the left over a game, else in the middle. */
  private void time(Canvas c, float in, float late) {
    String t = android.text.format.DateFormat.getTimeFormat(context).format(new Date()), half = "";
    int cut = t.lastIndexOf(' '); if (cut < 0) cut = t.lastIndexOf('\u202f');
    if (cut > 0) { half = t.substring(cut + 1); t = t.substring(0, cut); }
    String day = new java.text.SimpleDateFormat(Home.say("EEEE, d 'tháng' M", "EEEE, d MMMM"), Home.vi() ? new Locale("vi") : Locale.ENGLISH).format(new Date());
    boolean mid = game == null;
    p.setTypeface(thin); p.setTextSize(210); p.setLetterSpacing(-0.03f); p.setTextAlign(Paint.Align.LEFT);
    float w = p.measureText(t), small = 0;
    p.setTextSize(64); p.setLetterSpacing(0); p.setTypeface(light); if (!half.isEmpty()) small = 18 + p.measureText(half);
    float x = mid ? 960 - (w + small) / 2 : 88, y = (mid ? 330 : 262) + 26 * (1 - in);
    p.setTypeface(thin); p.setTextSize(210); p.setLetterSpacing(-0.03f); p.setColor(0xFFFFFFFF); p.setAlpha(Math.round(255 * in));
    c.drawText(t, x, y, p); p.setLetterSpacing(0);
    if (!half.isEmpty()) text(c, half, x + w + 18, y, 64, light, 0xCC, in, Paint.Align.LEFT);
    text(c, day, mid ? 960 : 98, y + 74 + 10 * (1 - late), 36, Typeface.DEFAULT, 0xD9, late, mid ? Paint.Align.CENTER : Paint.Align.LEFT);
  }
  /** The beat: up fast, a small second one, then rest. A ring of light leaves the logo with each. */
  private void logo(Canvas c, float x, float y, float size, float now, float late) {
    c.save(); c.scale(size, size, x, y);
    float turn = now % BEAT / BEAT, beat = now > LIVELY ? 0 : bump(turn, 0.08f, 0.09f) + 0.45f * bump(turn, 0.26f, 0.08f), grow = (0.8f + 0.2f * late) * (1 + 0.10f * beat);
    p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setColor(0xFFFFFFFF);
    for (int i = 0; i < 2 && now <= LIVELY; i++) {
      float k = turn - 0.08f - i * 0.18f;
      if (k <= 0 || k > 0.75f) continue;
      k /= 0.75f;
      float out = 1 - (1 - k) * (1 - k);
      p.setStrokeWidth(5 - 4 * k); p.setAlpha(Math.round((i == 0 ? 130 : 70) * (1 - k) * (1 - k) * late));
      c.drawCircle(x, y, 78 + 120 * out, p);
    }
    p.setStyle(Paint.Style.FILL);
    c.scale(grow, grow, x, y);
    p.setColor(0xFFFFFFFF); p.setAlpha(Math.round(255 * late));
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(7); c.drawCircle(x, y, 76, p);
    p.setStyle(Paint.Style.FILL); c.drawCircle(x, y, 57, p);
    r.set(x - 40, y - 31, x + 40, y + 31); // the logo is white: painted dark on the white disc
    p.setColorFilter(new PorterDuffColorFilter(0xFF14151C, PorterDuff.Mode.SRC_IN)); c.drawBitmap(logo, null, r, p); p.setColorFilter(null);
    c.restore(); p.setAlpha(255);
  }
  private void text(Canvas c, String s, float x, float y, float size, Typeface f, int alpha, float late, Paint.Align side) {
    p.setShader(null); p.setStyle(Paint.Style.FILL); p.setTypeface(f); p.setTextSize(size); p.setTextAlign(side); p.setColor(0xFFFFFFFF); p.setAlpha(Math.round(alpha * late));
    c.drawText(s, x, y, p); p.setAlpha(255);
  }
  private static float ease(float k) { k = 1 - Math.max(0, Math.min(1, k)); return 1 - k * k * k; }
  private static float bump(float at, float mid, float wide) { float k = (at - mid) / wide; return (float) Math.exp(-k * k * 2.5f); }
}
