package com.kyozx.portalhome;

import android.app.Activity;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.provider.Settings;

/** What the quick panel reads and changes. Nothing is changed unless its row is moved or pressed. */
final class Quick {
  static final int VOLUME = 0, LIGHT = 1, BLUETOOTH = 2, WIFI = 3, MUSIC = 4, SOUND = 5, TOUCH = 6, LAMP = 7, KEYS = 8, HOLD = 9, WALL = 10, SYNC = 11, SETTINGS = 12, SLEEP = 13, ABOUT = 14, ROWS = 15;
  private final Activity a;
  private final AudioManager audio;
  private final Feel feel;
  private final Tune tune;

  Quick(Activity a, Feel feel, Tune tune) { this.a = a; this.feel = feel; this.tune = tune; audio = a.getSystemService(AudioManager.class); }

  String name(int row) {
    switch (row) {
      case VOLUME: return "Volume";
      case LIGHT: return "Brightness";
      case BLUETOOTH: return "Bluetooth";
      case WIFI: return "Wi-Fi";
      case MUSIC: return "Background music";
      case SOUND: return "Button sounds";
      case WALL: return "Background";
      case SYNC: return "Sync Google Drive";
      case SETTINGS: return "Settings";
      case SLEEP: return "Turn screen off";
      case ABOUT: return "Updates & about";
      case KEYS: return "Controller keyboard";
      case LAMP: return "Controller light";
      case HOLD: return "Hold PS for home";
      default: return "Controller rumble";
    }
  }
  /** The same, short enough for a tile. */
  String brief(int row) {
    switch (row) {
      case MUSIC: return "Music";
      case SOUND: return "Sounds";
      case TOUCH: return "Rumble";
      case LAMP: return "Light";
      case KEYS: return "Keyboard";
      default: return name(row);
    }
  }
  /** Whether a tile shines: what it stands for is on. */
  boolean lit(int row, boolean online) { return toggle(row) ? on(row) : row == WIFI ? online : row == BLUETOOTH ? speaker() != null : row == KEYS && keysChosen(); }
  private String speaker() {
    for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
      if (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || d.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET) return d.getProductName().toString();
    return null;
  }
  boolean slider(int row) { return row == VOLUME || row == LIGHT && light(); }
  private boolean toggle(int row) { return row == SOUND || row == TOUCH || row == MUSIC; }
  private boolean on(int row) { return row == SOUND ? feel.sound : row == MUSIC ? tune.on : feel.touch; }

  /** Words at the right of a row. */
  String value(int row, boolean online) {
    if (slider(row)) return Math.round(level(row) * 100) + "%";
    if (row == LIGHT) return "Press to allow";
    if (row == WIFI) return online ? "Connected" : "Not connected";
    if (row == KEYS) return keysChosen() ? "In use" : keysOn() ? "Press to choose" : "Off";
    if (row == HOLD) return "Press to turn on";
    if (toggle(row)) return on(row) ? "On" : "Off";
    if (row != BLUETOOTH) return "";
    String s = speaker();
    return s != null ? s : "Not connected";
  }

  private final boolean[] has = new boolean[ROWS];
  boolean drive; // whether there is a folder to look in
  /** Looks again at which rows this system can serve: Sony's own firmware has no Settings app. */
  void look() {
    java.util.Arrays.fill(has, true);
    has[SYNC] = drive;
    has[HOLD] = !Hold.on(a) && opens(a, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); // once it is on there is nothing to choose
    has[SETTINGS] = opens(a, new Intent(Settings.ACTION_SETTINGS));
    has[SLEEP] = Sleep.can(a);
    has[LIGHT] = light() || opens(a, brightness());
    has[BLUETOOTH] = opens(a, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    has[WIFI] = opens(a, new Intent(Settings.ACTION_WIFI_SETTINGS));
    has[KEYS] = keysOn() || opens(a, new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
    if (turning && keysOn()) { turning = false; if (!keysChosen()) a.getWindow().getDecorView().postDelayed(this::pick, 700); } // back from turning it on: the choice is all that is left
  }
  boolean has(int row) { return has[row]; }
  /** The same question startActivity asks, so nothing that would open is left out. */
  static boolean opens(Context c, Intent i) { return c.getPackageManager().resolveActivity(i, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY) != null; }
  // Android lets only the player turn a keyboard on and choose it, in its own two screens.
  private boolean turning;
  private android.view.inputmethod.InputMethodManager ways() { return a.getSystemService(android.view.inputmethod.InputMethodManager.class); }
  boolean keysOn() { for (android.view.inputmethod.InputMethodInfo i : ways().getEnabledInputMethodList()) if (i.getPackageName().equals(a.getPackageName())) return true; return false; }
  private boolean keysChosen() { String s = Settings.Secure.getString(a.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD); return s != null && s.startsWith(a.getPackageName() + "/"); }
  private void pick() { ways().showInputMethodPicker(); }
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
    if (row == MUSIC) tune.set(!tune.on);
    else if (row == SOUND) feel.set(!feel.sound, feel.touch);
    else if (row == TOUCH) feel.set(feel.sound, !feel.touch);
    else if (row == KEYS && keysOn()) pick();
    else if (row == KEYS) {
      turning = true; go(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
      android.widget.Toast.makeText(a, "Turn on \"Portal Keyboard\", then go back", android.widget.Toast.LENGTH_LONG).show();
    }
    else if (row == HOLD) {
      go(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
      android.widget.Toast.makeText(a, "Turn on \"Hold PS for home\", then go back", android.widget.Toast.LENGTH_LONG).show();
    }
    else if (row == WIFI) go(new Intent(Settings.ACTION_WIFI_SETTINGS));
    else if (row == BLUETOOTH) go(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    else if (row == LIGHT && !light()) go(brightness());
  }
  private void go(Intent i) { try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (ActivityNotFoundException e) { Home.missing(a); } }
}
