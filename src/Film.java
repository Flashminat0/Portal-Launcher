package com.kyozx.portalhome;

import android.graphics.*;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;
import java.util.*;
import java.util.concurrent.*;

/** A moment of the picked game, played where its cover is once the player has stayed on it for two seconds: a clip streamed from the
 *  player's Google Drive, else its title and a scene from it, slowly moving. Nothing of a clip is kept on the Portal. */
final class Film implements TextureView.SurfaceTextureListener {
  private static final long WAIT = 2000, EACH = 4500; // before it starts; for one picture
  private final TextureView view;
  private final Covers covers;
  private final Drive drive;
  private final Feel feel;
  private final Runnable redraw;
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final ExecutorService find = Executors.newSingleThreadExecutor();
  private final Runnable begin = this::begin;
  private final Matrix m = new Matrix();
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
    view.setClipToOutline(true);
    view.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getWidth() / 24f); } });
  }

  /** The game the player is at now, or null for none. */
  void at(Games.Game g) {
    String k = g == null ? null : g.key();
    if (Objects.equals(k, key)) return;
    stop();
    key = k; game = g;
    if (g != null) ui.postDelayed(begin, WAIT);
  }
  private void begin() {
    Games.Game g = game;
    if (g == null) return;
    find.execute(() -> {
      String id = drive.clip(g);
      ui.post(() -> { if (g.key().equals(key)) { if (id != null) play(id); else still(g); } });
    });
  }
  private void still(Games.Game g) {
    covers.stills(g, l -> { if (g.key().equals(key) && !l.isEmpty() && since == 0) { stills = l; ratio = l.get(0).getWidth() / (float) l.get(0).getHeight(); since = SystemClock.uptimeMillis(); redraw.run(); } });
  }
  private void play(String id) {
    clip = id;
    view.setVisibility(View.VISIBLE);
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
      p.setOnInfoListener((q, what, x) -> { if (q == player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) { since = SystemClock.uptimeMillis(); view.animate().alpha(1).setDuration(350); redraw.run(); } return false; });
      p.setOnErrorListener((q, what, x) -> { android.util.Log.i("Film", g.title + ": " + what + " " + x); if (q == player) { end(); still(g); } return true; });
      p.prepareAsync();
    } catch (java.io.IOException | RuntimeException e) { android.util.Log.i("Film", g.title + ": " + e); end(); still(g); }
  }
  private void end() {
    MediaPlayer p = player;
    player = null; clip = null;
    view.animate().cancel(); view.setAlpha(0); view.setVisibility(View.GONE);
    if (p != null) { p.setOnErrorListener(null); new Thread(p::release).start(); } // it may take its time
  }
  void stop() { ui.removeCallbacks(begin); end(); key = null; game = null; stills = null; since = 0; }

  /** 0 before it is there, 1 when it is all there; the cover makes way by as much. */
  float shown() { return since == 0 ? 0 : Math.min(1, (SystemClock.uptimeMillis() - since) / 350f); }
  /** Whether the next picture is wanted soon. */
  boolean moving() { return since != 0 && (stills != null || shown() < 1); }
  /** Puts it in the middle of the place of the cover, as wide as that is. u is the screen's scale. */
  void draw(Canvas c, Paint p, float x, float y, float w, float h, float u) {
    if (since == 0 && player == null) return;
    float fw = Math.min(w, h * ratio), fh = fw / ratio;
    box.set(x + (w - fw) / 2, y + (h - fh) / 2, x + (w + fw) / 2, y + (h + fh) / 2);
    if (stills == null) {
      FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) view.getLayoutParams();
      int a = Math.round(box.left * u), b = Math.round(box.top * u), d = Math.round(box.width() * u), e = Math.round(box.height() * u);
      if (l.leftMargin != a || l.topMargin != b || l.width != d || l.height != e) { l.leftMargin = a; l.topMargin = b; l.width = d; l.height = e; ui.post(() -> { view.setLayoutParams(l); view.invalidateOutline(); }); }
      return;
    }
    long t = SystemClock.uptimeMillis() - since;
    int n = stills.size(), i = (int) (t / EACH % n);
    float in = (t % EACH) / (float) EACH;
    if (n > 1 && in < 0.12f && t > EACH) one(c, p, stills.get((i + n - 1) % n), 1, 1 + in); // the one before, under the new one
    one(c, p, stills.get(i), n > 1 && t > EACH ? Math.min(1, in / 0.12f) : shown(), in);
  }
  private void one(Canvas c, Paint p, Bitmap b, float alpha, float in) {
    float k = Math.max(box.width() / b.getWidth(), box.height() / b.getHeight()) * (1.02f + 0.05f * in);
    BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    m.setScale(k, k); m.postTranslate(box.centerX() - b.getWidth() * k / 2, box.centerY() - b.getHeight() * k / 2);
    s.setLocalMatrix(m);
    p.setColor(0xFFFFFFFF); p.setAlpha(Math.round(255 * alpha)); p.setShader(s);
    c.drawRoundRect(box, box.width() / 24, box.width() / 24, p);
    p.setShader(null); p.setAlpha(255);
  }

  @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { open(); }
  @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
  @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
  @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {}
}
