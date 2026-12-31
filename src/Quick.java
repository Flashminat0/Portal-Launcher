package com.kyozx.portalhome;

import android.app.Activity;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.provider.Settings;

/** What the quick panel reads and changes. Nothing is changed unless its row is moved or pressed. */
final class Quick {
  static final int VOLUME = 0, LIGHT = 1, BLUETOOTH = 2, WIFI = 3, SOUND = 4, TOUCH = 5, LAMP = 6, WALL = 7, ABOUT = 8, ROWS = 9;
  private final Activity a;
  private final AudioManager audio;
  private final Feel feel;

  Quick(Activity a, Feel feel) { this.a = a; this.feel = feel; audio = a.getSystemService(AudioManager.class); }

  String name(int row) {
    switch (row) {
      case VOLUME: return Home.say("Âm lượng", "Volume");
      case LIGHT: return Home.say("Độ sáng", "Brightness");
      case BLUETOOTH: return Home.say("Tai nghe Bluetooth", "Bluetooth headphones");
      case WIFI: return "Wi-Fi";
      case SOUND: return Home.say("Tiếng khi bấm", "Button sounds");
      case WALL: return Home.say("Ảnh nền", "Background");
      case ABOUT: return Home.say("Thông tin", "About");
      case LAMP: return Home.say("Đèn tay cầm", "Controller light");
      default: return Home.say("Rung tay cầm", "Controller rumble");
    }
  }
  boolean slider(int row) { return row == VOLUME || row == LIGHT && light(); }
  boolean toggle(int row) { return row == SOUND || row == TOUCH; }
  boolean on(int row) { return row == SOUND ? feel.sound : feel.touch; }

  /** Words at the right of a row. */
  String value(int row, boolean online) {
    if (slider(row)) return Math.round(level(row) * 100) + "%";
    if (row == LIGHT) return Home.say("Bấm để cấp quyền", "Press to allow");
    if (row == WIFI) return online ? Home.say("Đã nối", "Connected") : Home.say("Chưa nối", "Not connected");
    if (row == LAMP) return Home.say("Đổi ở thanh công cụ", "Change in the tiles");
    if (row == WALL || row == ABOUT) return "›";
    if (row != BLUETOOTH) return "";
    for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
      if (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || d.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET) return d.getProductName().toString();
    return Home.say("Chưa nối", "Not connected");
  }

  private final boolean[] has = new boolean[ROWS];
  /** Looks again at which rows this system can serve: Sony's own firmware has no Settings app. */
  void look() {
    java.util.Arrays.fill(has, true);
    has[LIGHT] = light() || opens(a, brightness());
    has[BLUETOOTH] = opens(a, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    has[WIFI] = opens(a, new Intent(Settings.ACTION_WIFI_SETTINGS));
  }
  boolean has(int row) { return has[row]; }
  int hidden(int before) { int n = 0; for (int i = 0; i < before; i++) if (!has[i]) n++; return n; }
  /** The same question startActivity asks, so nothing that would open is left out. */
  static boolean opens(Context c, Intent i) { return c.getPackageManager().resolveActivity(i, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY) != null; }
  private Intent brightness() { return new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + a.getPackageName())); }

  private boolean light() { return Settings.System.canWrite(a); }

  /** 0..1. Brightness is squared, so each step looks alike to the eye. */
  float level(int row) {
    if (row == VOLUME) return audio.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
    return (float) Math.sqrt(Settings.System.getInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128) / 255f);
  }
  void set(int row, float to) {
    to = Math.max(0, Math.min(1, to));
    if (row == VOLUME) { audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(to * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0); return; }
    if (!light()) return;
    ContentResolver c = a.getContentResolver();
    if (Settings.System.getInt(c, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) != 0) Settings.System.putInt(c, Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
    Settings.System.putInt(c, Settings.System.SCREEN_BRIGHTNESS, Math.max(4, Math.round(to * to * 255))); // never fully dark
  }
  /** One press left or right. */
  void step(int row, int by) {
    float one = row == VOLUME ? 1f / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) : 0.05f;
    set(row, level(row) + by * one);
  }

  void press(int row) {
    if (row == SOUND) feel.set(!feel.sound, feel.touch);
    else if (row == TOUCH) feel.set(feel.sound, !feel.touch);
    else if (row == LAMP && !Lamp.openTiles(a))
      android.widget.Toast.makeText(a, Home.say("Vuốt từ mép trên xuống để thấy nút đèn", "Swipe down from the top for the light tile"), android.widget.Toast.LENGTH_LONG).show();
    else if (row == WIFI) go(new Intent(Settings.ACTION_WIFI_SETTINGS));
    else if (row == BLUETOOTH) go(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    else if (row == LIGHT && !light()) go(brightness());
  }
  private void go(Intent i) { try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (ActivityNotFoundException e) { Home.missing(a); } }
}
