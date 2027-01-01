package com.kyozx.portalhome;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/** Holding the PS button goes home, from any app. Android goes home with it only when the app in front has no use for the button, and an emulator
 *  takes it for its own menu. Only the PS button is looked at, and it always goes on to the app as well, so a single press does what it did. */
public final class Hold extends AccessibilityService {
  private static final long LONG = 500;
  static String front; // the app in front, as far as is known
  private static long went, left; // when a hold last went home, and when the button was let go after it
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final Runnable home = () -> { went = SystemClock.uptimeMillis(); left = 0; performGlobalAction(GLOBAL_ACTION_HOME); };

  @Override protected boolean onKeyEvent(KeyEvent e) {
    if (e.getKeyCode() != KeyEvent.KEYCODE_BUTTON_MODE) return false;
    if (e.getAction() == KeyEvent.ACTION_UP) { ui.removeCallbacks(home); if (went != 0 && left == 0) left = SystemClock.uptimeMillis(); }
    else if (e.getRepeatCount() == 0) { went = 0; ui.removeCallbacks(home); if (front == null || !front.startsWith("com.playstation.")) ui.postDelayed(home, LONG); } // in Sony's own app a hold is the PS5's
    return false;
  }
  /** Whether what just came home came by a hold: Android may send the same press home once more when the button is let go. */
  static boolean held() { long now = SystemClock.uptimeMillis(); return went != 0 && (left == 0 ? now - went < 15_000 : now - left < 700); }

  @Override public void onAccessibilityEvent(AccessibilityEvent e) {
    CharSequence pack = e.getPackageName(), name = e.getClassName();
    if (pack == null || name == null) return;
    try { getPackageManager().getActivityInfo(new ComponentName(pack.toString(), name.toString()), 0); front = pack.toString(); }
    catch (PackageManager.NameNotFoundException x) { /* a volume slider, a keyboard: the app under it is still the one */ }
  }
  @Override public void onInterrupt() {}
  @Override public boolean onUnbind(Intent i) { ui.removeCallbacks(home); front = null; return super.onUnbind(i); }

  static boolean on(Context c) {
    String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
    return s != null && (":" + s).contains(":" + c.getPackageName() + "/");
  }
}
