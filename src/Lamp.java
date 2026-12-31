package com.kyozx.portalhome;

import android.content.Context;
import android.hardware.lights.Light;
import android.os.Build;
import android.view.InputDevice;

/** The colour of the controller's light, read only: this Android refuses the change to every app but its own quick-settings tile
 *  (the system's own write ends in "Permission denied"), so the panel shows the colour and opens the place where that tile is. */
final class Lamp {
  /** The colour now; null without a controller. */
  static Integer color() {
    if (Build.VERSION.SDK_INT < 31) return null;
    for (int id : InputDevice.getDeviceIds()) {
      InputDevice d = InputDevice.getDevice(id);
      if (d == null || !d.supportsSource(InputDevice.SOURCE_GAMEPAD)) continue;
      for (Light l : d.getLightsManager().getLights()) if (l.hasRgbControl()) return d.getLightsManager().getLightState(l).getColor();
    }
    return null;
  }
  /** Android's quick settings, pulled down. False when this Android does not let an app do it. */
  static boolean openTiles(Context c) {
    try { Class.forName("android.app.StatusBarManager").getMethod("expandSettingsPanel").invoke(c.getSystemService("statusbar")); return true; }
    catch (ReflectiveOperationException | RuntimeException e) { android.util.Log.w("Lamp", e); return false; }
  }
}
