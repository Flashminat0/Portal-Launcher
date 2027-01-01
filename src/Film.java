package com.kyozx.portalhome;

import android.graphics.*;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import java.util.*;
import java.util.concurrent.*;

/** A moment of the picked game, faintly behind the home screen once the player has stayed on it for two seconds: a clip streamed from the
 *  player's Google Drive, else its title and a scene from it, slowly moving. Nothing of a clip is kept on the Portal. */
final class Film implements TextureView.SurfaceTextureListener {
  private static final long EARLY = 450, WAIT = 1300, EACH = 4500; // before its pictures are fetched; before it starts; for one picture
  private final TextureView view;
  private final Covers covers;
  private final Drive drive;
  private final Feel feel;
  private final Runnable redraw;
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final ExecutorService find = Executors.newSingleThreadExecutor();
  private final Runnable begin = this::begin, early = this::early;
  private static final Matrix m = new Matrix();
  private final RectF box = new RectF();
  private Games.Game game;
  private String key;
  private List<Bitmap> stills;
  private MediaPlayer player;
  private String clip; // waits for the view to be ready
  private long since; // when it came on, 0 before
  private float ratio = 1.5f;

  Film(TextureView view, Covers covers, Drive drive, Feel feel, Runnable redraw) {
    this.view = view; this.covers = covers; this.drive = drive; this.feel = feel; this.redraw = redraw;
    view.setOpaque(false); view.setAlpha(0); view.setVisibility(View.GONE); view.setSurfaceTextureListener(this);
  }

  /** The game the player is at now, or null for none. */
  void at(Games.Game g) {
    String k = g == null ? null : g.key();
    if (Objects.equals(k, key)) { if (player != null && drive.busy()) { end(); since = 0; still(g); } return; } // a clip is streamed: a game on its way needs the line more
    stop();
    key = k; game = g;
    if (g != null) { ui.postDelayed(early, EARLY); ui.postDelayed(begin, WAIT); }
  }
  /** Gets the pictures here while the player looks at the name, so that they are there in time. */
  private void early() { Games.Game g = game; if (g != null) find.execute(() -> { if (drive.clip(g) == null) covers.stills(g, l -> {}); }); }
  private void begin() {
    Games.Game g = game;
    if (g == null) return;
    find.execute(() -> {
      String id = drive.clip(g);
      ui.post(() -> { if (g.key().equals(key)) { if (id != null && !drive.busy()) play(id); else still(g); } });
    });
  }
  private void still(Games.Game g) {
    covers.stills(g, l -> { if (g.key().equals(key) && since != 0 && stills != null && l.size() > stills.size()) stills = l; else if (g.key().equals(key) && !l.isEmpty() && since == 0) { stills = l; ratio = l.get(0).getWidth() / (float) l.get(0).getHeight(); since = SystemClock.uptimeMillis(); redraw.run(); } });
  }
  private void play(String id) {
    clip = id;
    view.setVisibility(View.VISIBLE);
    redraw.run(); // gives it its place
    if (view.isAvailable()) open();
  }
  private void open() {
    String id = clip; Games.Game g = game;
    clip = null;
    if (id == null || g == null) return;
    MediaPlayer p = player = new MediaPlayer();
    try {
      p.setSurface(new Surface(view.getSurfaceTexture()));
      p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
      p.setDataSource(Cloud.address(id));
      p.setLooping(true);
      float v = feel.sound ? 0.35f : 0;
      p.setVolume(v, v);
      p.setOnVideoSizeChangedListener((q, w, h) -> { if (q == player && w > 0 && h > 0) { ratio = w / (float) h; redraw.run(); } });
      p.setOnPreparedListener(q -> { if (q == player) q.start(); });
      p.setOnInfoListener((q, what, x) -> { if (q == player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) { since = SystemClock.uptimeMillis(); view.setAlpha(1); redraw.run(); } return false; });
      p.setOnErrorListener((q, what, x) -> { android.util.Log.i("Film", g.title + ": " + what + " " + x); if (q == player) { end(); still(g); } return true; });
      p.prepareAsync();
    } catch (java.io.IOException | RuntimeException e) { android.util.Log.i("Film", g.title + ": " + e); end(); still(g); }
  }
  private void end() {
    MediaPlayer p = player;
    player = null; clip = null;
    view.setAlpha(0); view.setVisibility(View.GONE);
    if (p != null) { p.setOnErrorListener(null); new Thread(p::release).start(); } // it may take its time
  }
  /** From the start, with what is there now. */
  void again() { Games.Game g = game; stop(); at(g); }
  void stop() { ui.removeCallbacks(early); ui.removeCallbacks(begin); end(); key = null; game = null; stills = null; since = 0; }

  /** 0 before it is there, 1 when it is all there; the cover makes way by as much. */
  float shown() { return since == 0 ? 0 : Math.min(1, (SystemClock.uptimeMillis() - since) / 900f); }
  /** Whether a clip with its own sound is on. */
  boolean loud() { return player != null && feel.sound; }
  /** Whether the next picture is wanted soon. */
  boolean moving() { return since != 0 && (stills != null || shown() < 1); }
  /** Lays it behind the home screen, against the right edge and as tall as that is. u is the screen's scale. Under what ground() draws. */
  void draw(Canvas c, Paint p, float tall, float u) {
    if (!on()) return;
    float w = Math.max(1180, tall * ratio), h = w / ratio;
    box.set(1920 - w, (tall - h) / 2, 1920, (tall + h) / 2);
    if (stills == null) {
      FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) view.getLayoutParams();
      int a = Math.round(box.left * u), b = Math.round(box.top * u), d = Math.round(w * u), e = Math.round(h * u);
      if (l.leftMargin != a || l.topMargin != b || l.width != d || l.height != e) { l.leftMargin = a; l.topMargin = b; l.width = d; l.height = e; ui.post(() -> view.setLayoutParams(l)); }
      return;
    }
    scenes(c, p, stills, SystemClock.uptimeMillis() - since, box);
  }
  /** Pictures one after the other, filling a place on the screen and slowly growing; t since the first. */
  static void scenes(Canvas c, Paint p, List<Bitmap> l, long t, RectF box) {
    int n = l.size(), at = (int) (t / EACH % n);
    float in = (t % EACH) / (float) EACH;
    if (n > 1 && in < 0.15f && t > EACH) one(c, p, l.get((at + n - 1) % n), 1, 1 + in, box); // the one before, under the new one
    one(c, p, l.get(at), n > 1 && t > EACH ? Math.min(1, in / 0.15f) : 1, in, box);
  }
  private static void one(Canvas c, Paint p, Bitmap b, float alpha, float in, RectF box) {
    float k = Math.max(box.width() / b.getWidth(), box.height() / b.getHeight()) * (1.01f + 0.04f * in);
    float w = b.getWidth() * k, h = b.getHeight() * k;
    to.set(box.right - w, box.centerY() - h / 2, box.right, box.centerY() + h / 2); // it grows away from the edge
    p.setShader(null); p.setColor(0xFFFFFFFF); p.setAlpha(Math.round(255 * alpha));
    c.drawBitmap(b, null, to, p);
    p.setAlpha(255);
  }
  private static final RectF to = new RectF();
  /** The background over it: whole at the left, so that words are read, and thinner to the right, where the game comes through. */
  void ground(Canvas c, Paint p, Bitmap back, float tall, RectF at) { ground(c, p, back, tall, at, Math.max(0, box.left), shown()); }
  static void ground(Canvas c, Paint p, Bitmap back, float tall, RectF at, float from, float s) {
    int[] a = {alpha(1, s), alpha(0.96f, s), alpha(0.78f, s), alpha(0.5f, s), alpha(0.36f, s)};
    BitmapShader b = new BitmapShader(back, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    m.setScale(at.width() / back.getWidth(), at.height() / back.getHeight()); m.postTranslate(at.left, at.top); b.setLocalMatrix(m);
    p.setColor(0xFFFFFFFF);
    p.setShader(new ComposeShader(b, new LinearGradient(from, 0, 1920, 0, a, new float[] {0, 0.16f, 0.45f, 0.78f, 1}, Shader.TileMode.CLAMP), PorterDuff.Mode.DST_IN));
    c.drawRect(0, 0, 1920, tall, p);
    // darker along the top and the bottom, where the small words are
    p.setShader(new LinearGradient(0, 0, 0, tall, new int[] {Math.round(0x8C * s) << 24 | 8, 8, 8, Math.round(0xA6 * s) << 24 | 8}, new float[] {0, 0.2f, 0.5f, 1}, Shader.TileMode.CLAMP));
    c.drawRect(0, 0, 1920, tall, p);
    p.setShader(null);
  }
  private static int alpha(float of, float s) { return Math.round(255 * (1 - (1 - of) * s)) << 24 | 0xFFFFFF; }
  /** Whether there is, or soon will be, something behind the background. */
  boolean on() { return since != 0 || player != null || clip != null; }

  @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { open(); }
  @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
  @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
  @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {}
}
