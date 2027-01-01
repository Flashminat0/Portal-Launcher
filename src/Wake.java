package com.kyozx.portalhome;

import android.app.*;
import android.content.*;
import android.graphics.Canvas;
import android.os.*;
import android.view.*;

/** The welcome screen over a game the Portal went to sleep in. The game waits under it just as it was left: this only steps aside. */
public final class Wake extends Activity {
  private Face face;
  private boolean leaving;

  /** As the screen goes off. */
  static void over(Context c) {
    try { c.startActivity(new Intent(c, Wake.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); }
    catch (RuntimeException e) { android.util.Log.w("Wake", e); } // then Android's own lock screen is there
  }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    setShowWhenLocked(true);
    if (Home.welcome == null || Home.welcome.game() == null) { finish(); return; }
    face = new Face(this);
    setContentView(face);
    face.requestFocus();
    getWindow().setBackgroundDrawable(null);
    getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
    getWindow().setDecorFitsSystemWindows(false);
    Home.welcome.ready(face::invalidate);
  }
  @Override public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    WindowInsetsController c = getWindow().getInsetsController();
    if (!focus || c == null) return;
    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    c.hide(WindowInsets.Type.systemBars());
  }
  private boolean awake() { return getSystemService(PowerManager.class).isInteractive(); }
  @Override protected void onResume() {
    super.onResume();
    if (face == null || !awake()) return;
    face.woke = SystemClock.uptimeMillis(); face.invalidate();
    KeyguardManager k = getSystemService(KeyguardManager.class); // a swipe is not asked for; a PIN is, once a button is pressed
    if (k.isKeyguardLocked() && !k.isKeyguardSecure()) k.requestDismissKeyguard(this, null);
  }
  @Override protected void onStop() { super.onStop(); if (awake()) finish(); } // left for something else
  @Override protected void onDestroy() { if (Home.welcome != null) Home.welcome.done(); super.onDestroy(); }

  /** On with the game, or to the home screen. */
  private void leave(boolean on) {
    if (leaving) return;
    KeyguardManager k = getSystemService(KeyguardManager.class);
    if (!k.isKeyguardLocked()) { left(on); return; }
    k.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() { @Override public void onDismissSucceeded() { left(on); } });
  }
  private void left(boolean on) {
    leaving = true;
    if (!on) startActivity(new Intent(this, Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    finish();
  }

  private final class Face extends View {
    long woke = SystemClock.uptimeMillis();
    private int down = -1;
    private final Runnable next = this::beat;
    private boolean passed;
    private void beat() { if (passed) invalidate(); else { passed = true; postOnAnimation(next); } }
    Face(Context c) { super(c); setFocusable(true); setFocusableInTouchMode(true); setDefaultFocusHighlightEnabled(false); setContentDescription(Home.welcome.spoken()); }
    @Override protected void onDraw(Canvas c) {
      if (Home.welcome == null || Home.welcome.game() == null) return;
      float u = getWidth() / 1920f, now = (SystemClock.uptimeMillis() - woke) / 1000f;
      c.save(); c.scale(u, u); Home.welcome.draw(c, getHeight() / u, now, SystemClock.uptimeMillis() / 1000.0, null); c.restore();
      if (now < 2) postInvalidateOnAnimation(); else if (now < Welcome.LIVELY && hasWindowFocus()) { removeCallbacks(next); passed = false; postOnAnimation(next); } // every other picture of the screen
    }
    private boolean sound(int k) { return k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE; }
    // When the button is let go: the game would take the rest of the press for its own.
    @Override public boolean onKeyDown(int k, KeyEvent e) { if (sound(k)) return super.onKeyDown(k, e); if (e.getRepeatCount() == 0) down = k; return true; }
    @Override public boolean onKeyUp(int k, KeyEvent e) {
      if (sound(k)) return super.onKeyUp(k, e);
      if (k == down && !e.isCanceled()) leave(Home.welcome != null && Home.welcome.goesOn(k));
      down = -1;
      return true;
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
      float u = getWidth() / 1920f;
      if (e.getAction() == MotionEvent.ACTION_UP) leave(Home.welcome != null && Home.welcome.goesOn(e.getX() / u, e.getY() / u));
      return true;
    }
  }
}
