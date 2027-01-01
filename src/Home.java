package com.kyozx.portalhome;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.*;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.*;
import android.widget.Toast;
import java.text.Collator;
import java.util.*;

/** The Portal's home screen, laid out as the console's: two tabs with a row of games and the chosen apps, last opened first, a library
 *  with a tab for each console and one for the apps, and a welcome screen when the Portal wakes on it. The background drifts slowly in the
 *  colours of the picked game while the player is there; left alone for three minutes it comes to rest, and then nothing is drawn. */
public class Home extends Activity {
  /** A tile: an app, or a game, or something to do. */
  static final class App { String key, name; ComponentName cn; UserHandle user; Bitmap tile, back; long used, pin; int place, usual; Games.Game game; Runnable act; }
  static final int HIDDEN = -1, GAMES = 0, MEDIA = 1;
  private static final int MOST = 10; // games played last on the home screen, besides the pinned ones; the library has them all

  /** Vietnamese on a Portal set to Vietnamese, English on any other. */
  static boolean vi() { return Locale.getDefault().getLanguage().equals("vi"); }
  /** Sony's own firmware has no Settings app: say so rather than do nothing. */
  static void missing(Context c) { Toast.makeText(c, say("Máy này không có mục cài đặt đó", "This system has no such settings screen"), Toast.LENGTH_SHORT).show(); }
  static String say(String vi, String en) { return vi() ? vi : en; }

  private final List<App> apps = new ArrayList<>(), installed = new ArrayList<>(), games = new ArrayList<>(); // the first is the other two together
  private final Handler ui = new Handler(Looper.getMainLooper());
  private SharedPreferences used, places, pins, later; // pins: the favorites too
  private Times times;
  private LauncherApps launcher;
  private Shelf shelf;
  private Feel feel;
  private Quick quick;
  private Walls walls;
  private Covers covers;
  private Drive drive;
  private Film film;
  private Ratings ratings;
  private boolean front;
  private int battery = -1, loads;
  private boolean charging, opened;

  private final BroadcastReceiver ticks = new BroadcastReceiver() {
    @Override public void onReceive(Context c, Intent i) {
      if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
        battery = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        checkBattery();
      }
      else if (Intent.ACTION_TIME_TICK.equals(i.getAction()) && front && online()) drive.look(110_000, false); // every other minute, while the home screen is looked at
      shelf.invalidate();
    }
  };
  private boolean toldLow, toldFull;
  /** Says once that the battery is down to 20%, and once that it is full; again only after it has left that state. */
  private void checkBattery() {
    if (battery < 0 || shelf.locked()) return; // said after the welcome screen instead
    if (charging || battery > 25) toldLow = false;
    if (!charging || battery < 97) toldFull = false;
    if (!charging && battery <= 20 && !toldLow) { toldLow = true; shelf.notice(say("Pin yếu, còn ", "Battery low, ") + battery + "%", say("Cắm sạc để chơi tiếp", "Plug in to keep playing")); }
    if (charging && battery == 100 && !toldFull) { toldFull = true; shelf.notice(say("Đã sạc đầy", "Fully charged"), say("Rút sạc được rồi", "You can unplug now")); }
  }
  private final LauncherApps.Callback changes = new LauncherApps.Callback() {
    @Override public void onPackageRemoved(String p, UserHandle u) { load(); }
    @Override public void onPackageAdded(String p, UserHandle u) { load(); }
    @Override public void onPackageChanged(String p, UserHandle u) { load(); }
    @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { load(); }
    @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { load(); }
  };

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    used = getSharedPreferences("used", MODE_PRIVATE);
    places = getSharedPreferences("places", MODE_PRIVATE);
    pins = getSharedPreferences("pins", MODE_PRIVATE);
    later = getSharedPreferences("later", MODE_PRIVATE);
    times = new Times(this);
    IntentFilter sleep = new IntentFilter(Intent.ACTION_SCREEN_OFF); sleep.addAction(Intent.ACTION_SCREEN_ON);
    getApplicationContext().registerReceiver(asleep, sleep);
    launcher = getSystemService(LauncherApps.class);
    feel = new Feel(this);
    quick = new Quick(this, feel);
    walls = new Walls(this);
    drive = new Drive(this, fromDrive);
    covers = new Covers(this, drive::picture, () -> shelf.pictures());
    shelf = new Shelf(this);
    ratings = new Ratings(this, () -> shelf.rated());
    TextureView clip = new TextureView(this);
    film = new Film(clip, covers, drive, feel, () -> shelf.invalidate());
    android.widget.FrameLayout root = new android.widget.FrameLayout(this);
    root.addView(clip, new android.widget.FrameLayout.LayoutParams(2, 2)); // behind: the shelf lets it through
    root.addView(shelf);
    setContentView(root);
    shelf.requestFocus();
    getWindow().setBackgroundDrawable(null); // the shelf covers it all
    getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
    getWindow().setDecorFitsSystemWindows(false);
    launcher.registerCallback(changes, ui);
    load();
  }

  private final BroadcastReceiver asleep = new BroadcastReceiver() { // a game does not count while the Portal sleeps
    @Override public void onReceive(Context c, Intent i) { if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) times.rest(); else times.wake(); }
  };

  @Override protected void onDestroy() { getApplicationContext().unregisterReceiver(asleep); launcher.unregisterCallback(changes); feel.close(); super.onDestroy(); }

  @Override protected void onStart() {
    super.onStart();
    IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
    f.addAction(Intent.ACTION_TIME_CHANGED);
    f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
    f.addAction(Intent.ACTION_BATTERY_CHANGED);
    registerReceiver(ticks, f);
    covers.again(); ratings.again(); times.back();
    sort();
    findGames();
    tries = 0; ui.removeCallbacks(keepSaves); ui.postDelayed(keepSaves, 12_000); // RetroArch writes a game's save within ten seconds
    shelf.woke();
    if (opened) { opened = false; shelf.home(); }
  }

  @Override protected void onStop() {
    unregisterReceiver(ticks);
    // Gone to sleep on this screen: the welcome screen is what comes up, over Android's own lock screen.
    if (!getSystemService(PowerManager.class).isInteractive()) { setShowWhenLocked(true); shelf.lock(); }
    super.onStop();
  }

  /** Once, for whoever has not found the keyboard yet. */
  private final Runnable tell = this::tellKeys;
  private void tellKeys() {
    if (shelf.screen != shelf.LOCK && online()) updater.look();
    SharedPreferences k = getSharedPreferences("keys", MODE_PRIVATE);
    if (shelf.screen != shelf.HOME || k.getBoolean("told", false) || !quick.has(Quick.KEYS)) return;
    if (shelf.noteTitle != null) { shelf.postDelayed(tell, 7000); return; } // one notice at a time
    k.edit().putBoolean("told", true).apply();
    if (!quick.keysOn()) shelf.notice(say("Gõ chữ bằng tay cầm", "Type with the controller"), say("Bấm △, chọn Bàn phím tay cầm", "Press △, then Controller keyboard"), Shelf.NOTE_KEYS);
  }
  /** Asks Android to open its lock screen; one with a PIN asks for it first and the welcome screen stays until then. */
  private void unlock() {
    KeyguardManager k = getSystemService(KeyguardManager.class);
    if (!k.isKeyguardLocked()) { unlocked(); return; }
    k.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
      @Override public void onDismissSucceeded() { unlocked(); }
    });
  }
  private void unlocked() {
    feel.play(Feel.PRESS); setShowWhenLocked(false); shelf.home(); checkBattery(); shelf.postDelayed(tell, 1500);
  }

  @Override public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    WindowInsetsController c = getWindow().getInsetsController();
    if (focus) shelf.invalidate(); // back from Android's tiles: the light or the network may have changed
    if (!focus || c == null) return;
    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    c.hide(WindowInsets.Type.systemBars());
  }

  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (!shelf.locked()) shelf.homeKey(front); else if (front) unlock(); }
  @Override protected void onResume() {
    super.onResume(); playAgain(); ui.postDelayed(shown, 400); shelf.look(); shelf.invalidate(); shelf.removeCallbacks(tell); shelf.postDelayed(tell, 1500);
    // The welcome screen stands in for a swipe lock, so Android's own goes at once: anything Android asks at a wake (which app takes the
    // controller's USB signal) was closed behind it before it could be read. A PIN is still asked for when the player presses a button.
    KeyguardManager k = getSystemService(KeyguardManager.class);
    if (shelf.locked() && k.isKeyguardLocked() && !k.isKeyguardSecure() && getSystemService(PowerManager.class).isInteractive()) k.requestDismissKeyguard(this, null);
  }
  @Override protected void onPause() { film.stop(); ui.removeCallbacks(shown); ui.postDelayed(gone, 400); super.onPause(); }
  private final Runnable shown = () -> { front = true; shelf.invalidate(); }, gone = () -> { if (!hasWindowFocus()) front = false; };
  /** The player's picture: the one chosen here, else the one the app came with. */
  private Bitmap avatar() {
    Bitmap b = BitmapFactory.decodeFile(new java.io.File(getFilesDir(), "avatar.png").getPath());
    return b != null ? b : BitmapFactory.decodeResource(getResources(), R.drawable.avatar);
  }
  private static final int FACE = 1, WALL = 2, COVER = 3;
  private Games.Game dressing; // the game a picture is being chosen for
  private final Updater updater = new Updater(this);
  void redraw() { shelf.changed(); }
  private String version; // asked once: the red dot needs it at every frame
  String version() {
    if (version == null) try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { version = "0"; }
    return version;
  }
  static final String PAGE = "https://github.com/kyozxx/Portal-Launcher";
  private void keepAvatar(Bitmap b) throws java.io.IOException {
    try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "avatar.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
  }
  /** Android's own picker: it hands over the one picture chosen, so no permission is asked. */
  private void pickPicture(int what) {
    Intent i = new Intent(Build.VERSION.SDK_INT >= 33 ? MediaStore.ACTION_PICK_IMAGES : Intent.ACTION_GET_CONTENT).setType("image/*");
    try { startActivityForResult(i, what); }
    catch (ActivityNotFoundException e) { Toast.makeText(this, say("Không mở được bộ chọn ảnh", "Could not open the picture picker"), Toast.LENGTH_SHORT).show(); }
  }
  @Override protected void onActivityResult(int what, int result, Intent d) {
    super.onActivityResult(what, result, d);
    if (result != RESULT_OK || d == null || d.getData() == null) return;
    if (what == COVER) {
      Games.Game g = dressing;
      if (g != null) new Thread(() -> {
        try { covers.take(g, d.getData()); }
        catch (java.io.IOException | RuntimeException | OutOfMemoryError e) {
          android.util.Log.w("Home", e);
          ui.post(() -> Toast.makeText(this, say("Không đọc được ảnh này", "Could not read this picture"), Toast.LENGTH_SHORT).show());
        }
      }).start();
      return;
    }
    if (what == WALL) { new Thread(() -> {
      boolean ok = false;
      try { walls.take(d.getData()); ok = true; } catch (java.io.IOException | RuntimeException | OutOfMemoryError e) { android.util.Log.w("Home", e); }
      boolean fine = ok;
      ui.post(() -> {
        if (fine) { walls.choose(Walls.OWN); shelf.changed(); }
        else Toast.makeText(this, say("Không đọc được ảnh này", "Could not read this picture"), Toast.LENGTH_SHORT).show();
      });
    }).start(); return; }
    new Thread(() -> {
      Bitmap got = null;
      try {
        got = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), d.getData()), (dec, info, src) -> {
          int w = info.getSize().getWidth(), h = info.getSize().getHeight(), n = 160; // its middle, small: it is drawn 48 wide
          float k = n / (float) Math.min(w, h);
          w = Math.max(n, Math.round(w * k)); h = Math.max(n, Math.round(h * k));
          dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
          dec.setTargetSize(w, h);
          dec.setCrop(new Rect((w - n) / 2, (h - n) / 2, (w - n) / 2 + n, (h - n) / 2 + n));
        });
        keepAvatar(got);
      } catch (java.io.IOException | RuntimeException e) { android.util.Log.w("Home", e); }
      Bitmap b = got;
      ui.post(() -> {
        if (b == null) Toast.makeText(this, say("Không đọc được ảnh này", "Could not read this picture"), Toast.LENGTH_SHORT).show();
        else { shelf.avatar = b; shelf.invalidate(); }
      });
    }).start();
  }

  @Override public void onBackPressed() { shelf.back(); }

  /** Reads the apps off the main thread; only the newest reading is shown. */
  private void load() {
    final int mine = ++loads;
    new Thread(() -> {
      List<App> found = new ArrayList<>();
      for (LauncherActivityInfo i : launcher.getActivityList(null, android.os.Process.myUserHandle())) {
        if (i.getComponentName().getPackageName().equals(getPackageName())) continue;
        App a = new App();
        a.cn = i.getComponentName();
        a.key = a.cn.flattenToString();
        a.user = i.getUser();
        a.name = i.getLabel().toString();
        a.tile = tile(i.getIcon(480));
        a.back = backdrop(tint(a.tile));
        a.place = places.getInt(a.key, a.usual = usual(i.getApplicationInfo()));
        found.add(a);
      }
      ui.post(() -> {
        if (mine != loads) return;
        installed.clear();
        installed.addAll(found);
        sort();
      });
    }).start();
  }

  private int finds;
  /** Looks through the games' folders, off the main thread; what was there keeps its tile. */
  private void findGames() {
    final int mine = ++finds;
    new Thread(() -> {
      boolean allowed = Games.allowed();
      List<Games.Game> found = allowed ? drive.merge(Games.scan()) : new ArrayList<>();
      long room = Drive.free();
      String rawg = allowed ? Drive.rawg() : null;
      ui.post(() -> {
        if (mine != finds) return;
        Map<String, App> had = new HashMap<>();
        for (App a : games) had.put(a.key, a);
        games.clear();
        for (Games.Game g : found) {
          App a = had.get(g.key());
          if (a == null || a.game == null) { a = new App(); a.key = g.key(); a.name = g.title; } else { g.tint = a.game.tint; g.other = a.game.other; }
          a.game = g;
          a.place = places.getInt(a.key, GAMES);
          games.add(a);
        }
        if (!allowed) games.add(asking());
        free = room;
        ratings.key(rawg);
        sort();
        tidy();
        quick.drive = drive.linked(); quick.look();
        drive.look(60_000, false);
        arrived();
      });
    }).start();
  }
  private long free;
  private String wanted, came; // the game to open as soon as it is here; the one that just came
  private final Drive.Told fromDrive = new Drive.Told() {
    @Override public void listed() { findGames(); }
    @Override public void checked(int fresh, boolean reached, boolean asked) {
      shelf.invalidate();
      if (fresh > 0) shelf.notice("Google Drive", fresh + say(" trò chơi mới", fresh == 1 ? " new game" : " new games"), Shelf.NOTE_GAME);
      else if (asked) shelf.notice("Google Drive", reached ? say("Không có gì mới", "Nothing new, all up to date") : say("Không kết nối được", "Could not reach it, check the Wi-Fi"), Shelf.NOTE_GAME);
    }
    @Override public void pictured() { covers.anew(); }
    @Override public void tight() { covers.lighten(); }
    @Override public void moved() { shelf.setKeepScreenOn(drive.busy()); shelf.invalidate(); } // asleep, the Wi-Fi would go too
    @Override public void came(String key) { came = key; moved(); findGames(); }
    @Override public void failed(Games.Game g, String why) { moved(); shelf.notice(g.title, why, Shelf.NOTE_GAME); }
    @Override public void cleared(String title) { findGames(); shelf.notice(title, say("Đã xóa khỏi máy để lấy chỗ", "Removed from the Portal to make room"), Shelf.NOTE_GAME); }
    @Override public void saved(int down, String failed) {
      if (failed != null) {
        if (++tries < 3) { ui.removeCallbacks(keepSaves); ui.postDelayed(keepSaves, 20_000); return; } // most often the Wi-Fi, just for a moment
        if (trouble == null) shelf.notice(say("Chưa đồng bộ được save", "Saves not synced"), say("Sẽ thử lại sau khi bạn chơi", "Will try again after you play"), Shelf.NOTE_GAME); // told once
      }
      else if (down > 0) shelf.notice(say("Save đã cập nhật", "Saves updated"), down + say(" save từ Google Drive", down == 1 ? " save from Google Drive" : " saves from Google Drive"), Shelf.NOTE_GAME);
      trouble = failed;
    }
  };
  /** What is only kept to be at hand goes in time: the covers of games that are not on the home screen. */
  private void tidy() {
    List<Games.Game> home = new ArrayList<>();
    int n = 0;
    for (App a : apps) if (a.game != null && (a.pin != Long.MAX_VALUE || a.used > 0 && n++ < MOST)) home.add(a.game); // in the home screen's order
    covers.tidy(home);
  }
  /** The sync button: what is new in Google Drive, and the saves, now. */
  private void syncNow() {
    if (!drive.linked() || drive.checking()) return;
    feel.play(Feel.PRESS);
    if (!online()) { fromDrive.checked(0, false, true); return; }
    drive.look(0, true);
    tries = 0; ui.removeCallbacks(keepSaves); keepSaves.run();
  }
  private String trouble;
  private int tries; // of keeping the saves, since the player came back
  private final Runnable keepSaves = () -> { if (online()) drive.saves(); };
  /** A game has come in: it opens if the player is still waiting at it. */
  private void arrived() {
    String key = came;
    came = null;
    if (key == null) return;
    for (App a : games) if (a.key.equals(key) && a.game != null && a.game.here) {
      if (key.equals(wanted) && front && shelf.waitsAt(a)) play(a); else shelf.notice(a.name, say("Đã tải xong, chơi được rồi", "Downloaded and ready to play"), Shelf.NOTE_GAME);
    }
  }
  /** Until Android lets the launcher see the games' folders, a tile that asks for it. */
  private App asking() {
    App a = new App();
    a.key = "ask"; a.name = say("Hiện trò chơi của tôi", "Show my games");
    a.tile = Covers.named(a.name, say("Bấm để cho phép", "Press to allow"), 0xFF2A55B8);
    a.back = backdrop(0xFF2A55B8);
    a.place = places.getInt(a.key, GAMES);
    a.act = () -> {
      try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, android.net.Uri.parse("package:" + getPackageName()))); }
      catch (ActivityNotFoundException e) { settings(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION); }
    };
    return a;
  }
  private boolean haveGames() { for (App a : games) if (a.game != null) return true; return false; }

  private boolean played; // any game yet
  private void sort() {
    boolean direct = haveGames(); // then what only plays them is in the library, unless the player gave it a place
    for (App a : installed) if (a.usual == GAMES && !places.contains(a.key)) a.place = direct && Games.player(a.cn.getPackageName()) ? HIDDEN : GAMES;
    apps.clear(); apps.addAll(games); apps.addAll(installed);
    for (App a : apps) { a.used = used.getLong(a.key, 0); a.pin = pins.getLong(a.key, Long.MAX_VALUE); }
    Collator byName = Collator.getInstance();
    apps.sort((a, b) -> a.pin != b.pin ? Long.compare(a.pin, b.pin) : a.used != b.used ? Long.compare(b.used, a.used)
        : (a.cn == null) != (b.cn == null) ? (a.cn == null ? -1 : 1) : byName.compare(a.name, b.name)); // games before apps never opened
    played = false;
    for (App a : games) if (a.game != null && a.used > 0) played = true;
    shelf.refresh();
  }


  /** Where an app sits until the player says: what came with Android only in the library, players and pictures under Đa phương tiện. */
  static int usual(ApplicationInfo a) {
    if ((a.flags & ApplicationInfo.FLAG_SYSTEM) != 0) return HIDDEN;
    boolean media = a.category == ApplicationInfo.CATEGORY_VIDEO || a.category == ApplicationInfo.CATEGORY_AUDIO
        || a.category == ApplicationInfo.CATEGORY_IMAGE || a.packageName.matches(".*(tube|photo|music|video|netflix).*");
    return media ? MEDIA : GAMES;
  }

  /** A pinned app stays in front of the others, in the order they were pinned; one that was only in the library comes out. */
  private void pin(App a) {
    boolean on = a.pin == Long.MAX_VALUE;
    if (on) pins.edit().putLong(a.key, System.currentTimeMillis()).apply(); else pins.edit().remove(a.key).apply();
    if (on && a.game == null && a.place == HIDDEN) place(a, GAMES);
    sort();
  }
  private void playLater(App a) { if (later.contains(a.key)) later.edit().remove(a.key).apply(); else later.edit().putLong(a.key, System.currentTimeMillis()).apply(); shelf.refresh(); }
  private void place(App a, int where) {
    if (where == HIDDEN && a.game == null && a.pin != Long.MAX_VALUE) pin(a);
    a.place = where;
    places.edit().putInt(a.key, where).apply();
    shelf.refresh();
  }

  /** The background for a colour, made once and small: drawing it is one stretched picture instead of two gradients. */
  static Bitmap backdrop(int color) { return backdrop(color, Color.HSVToColor(new float[] {(hueOf(color) + 28) % 360, 0.7f, 0.42f})); }
  static Bitmap backdrop(int color, int other) {
    Bitmap b = Bitmap.createBitmap(384, 216, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    Paint p = new Paint();
    p.setDither(true);
    c.drawColor(0xFF070813);
    p.setShader(new RadialGradient(70, 150, 190, other, other & 0xFFFFFF, Shader.TileMode.CLAMP)); c.drawPaint(p);
    p.setShader(new RadialGradient(235, 85, 215, color, color & 0xFFFFFF, Shader.TileMode.CLAMP)); c.drawPaint(p);
    p.setShader(new LinearGradient(0, 0, 0, 216, new int[] {0x66000008, 0, 0x66000008}, null, Shader.TileMode.CLAMP)); c.drawPaint(p);
    return b;
  }
  static float hueOf(int color) { float[] h = new float[3]; Color.colorToHSV(color, h); return h[0]; }

  /** The icon filling a square, as on the console: an adaptive icon without its mask, an old one on a dark tile. */
  static Bitmap tile(Drawable d) {
    int n = 256;
    Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    c.drawColor(0xFF1C1F2A);
    if (d instanceof AdaptiveIconDrawable) {
      int m = n / 4; // the layers are 108 units for the 72 that show
      for (Drawable l : new Drawable[] {((AdaptiveIconDrawable) d).getBackground(), ((AdaptiveIconDrawable) d).getForeground()})
        if (l != null) { l.setBounds(-m, -m, n + m, n + m); l.draw(c); }
    } else {
      int m = n / 8;
      d.setBounds(m, m, n - m, n - m);
      d.draw(c);
    }
    return b;
  }

  /** The icon's main colour, dark enough for white text; blue when the icon has none or many. */
  static int tint(Bitmap b) { return tints(b)[0]; }
  /** And the next one, a little darker, for the other side of the background. */
  static int[] tints(Bitmap b) {
    Bitmap s = Bitmap.createScaledBitmap(b, 16, 16, true);
    float[] h = new float[3];
    float[] parts = new float[12]; // of the colour wheel: the strongest one, not an average (Chrome's came out brown)
    float all = 0;
    for (int i = 0; i < 256; i++) {
      Color.colorToHSV(s.getPixel(i % 16, i / 16), h);
      float w = h[1] * h[2];
      parts[(int) (h[0] / 30) % 12] += w;
      all += w;
    }
    int best = 0;
    for (int i = 1; i < 12; i++) if (parts[i] > parts[best]) best = i;
    float hue = all < 20 || parts[best] < all / 2 ? 228 : best * 30 + 15; // blue for an icon of many colours
    int next = -1;
    for (int i = 0; i < 12; i++) if (i != best && Math.min((i - best + 12) % 12, (best - i + 12) % 12) > 1 && (next < 0 || parts[i] > parts[next])) next = i;
    float two = next >= 0 && parts[next] > all * 0.12f ? next * 30 + 15 : (hue + 28) % 360;
    return new int[] {Color.HSVToColor(new float[] {hue, 0.72f, 0.58f}), Color.HSVToColor(new float[] {two, 0.7f, 0.42f})};
  }

  private Intent again; // the game just sent to RetroArch
  private long sent;
  private void play(App a) {
    if (a.game.here && !a.game.file.exists()) { findGames(); return; } // gone since it was last looked at
    if (!a.game.here) {
      if (drive.state(a.key) != Drive.NO) return;
      if (!online()) { Toast.makeText(this, say("Cần Wi-Fi để tải trò chơi này", "This game needs Wi-Fi to download"), Toast.LENGTH_LONG).show(); return; }
      wanted = a.key;
      drive.fetch(a.game);
      return;
    }
    wanted = null;
    Intent i = Games.intent(this, a.game);
    if (i == null) { Toast.makeText(this, say("Hãy cài ", "Install ") + Games.needs(a.game) + say(" trước", " first"), Toast.LENGTH_LONG).show(); return; }
    try {
      startActivity(i);
      opened = true;
      again = a.game.sys.core != null ? i : null; sent = SystemClock.uptimeMillis();
      used.edit().putLong(a.key, System.currentTimeMillis()).apply();
      times.begin(a.key);
      if (later.contains(a.key)) later.edit().remove(a.key).apply(); // that is done
    } catch (RuntimeException e) {
      android.util.Log.w("Home", e);
      Toast.makeText(this, say("Không mở được ", "Could not open ") + a.name, Toast.LENGTH_SHORT).show();
    }
  }
  /** RetroArch with another game still open only closes itself when it is sent a new one, and counts on being asked twice. */
  private void playAgain() {
    Intent i = again;
    again = null;
    if (i != null && SystemClock.uptimeMillis() - sent < 3000) ui.postDelayed(() -> { try { startActivity(i); } catch (RuntimeException e) { android.util.Log.w("Home", e); } }, 350);
  }

  private void open(App a) {
    if (a.act != null) { a.act.run(); return; }
    if (a.game != null) { play(a); return; }
    try {
      launcher.startMainActivity(a.cn, a.user, null, null);
      opened = true;
      used.edit().putLong(a.key, System.currentTimeMillis()).apply();
    } catch (RuntimeException e) {
      Toast.makeText(this, say("Không mở được ", "Could not open ") + a.name, Toast.LENGTH_SHORT).show();
    }
  }

  private void details(App a) {
    try { launcher.startAppDetailsActivity(a.cn, a.user, null, null); }
    catch (RuntimeException e) { Toast.makeText(this, say("Không mở được thông tin app", "Could not open the app's page"), Toast.LENGTH_SHORT).show(); }
  }

  private void settings(String action) {
    try { startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
    catch (ActivityNotFoundException e) { missing(this); }
  }

  private boolean online() {
    ConnectivityManager m = getSystemService(ConnectivityManager.class);
    NetworkCapabilities n = m.getNetworkCapabilities(m.getActiveNetwork());
    return n != null && n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
  }

  /** Everything on the screen. Sizes are the console's, for a 1920-wide picture, scaled by u. */
  final class Shelf extends View {
    static final float LEFT = 174, TOP = 126, SMALL = 106, BIG = 168, GAP = 8;             // the row
    static final int COLS = 5; static final float GX = 96, GY = 238, GS = 224, GW = 250, GH = 316, GTOP = 212, FOOT = 66, DX = 1410, DW = 414; // the library: its tiles, where they begin and end, what is known of the picked one
    static final int TABS = 0, CHIPS = 1, GRID = 2; // its zones
    static final int LOCK = 0, HOME = 1, LIBRARY = 2;
    static final int BAR = 0, ROW = 1, HUB = 2;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF(), openBox = new RectF(), moreBox = new RectF();
    static final int YOU = 0, PLAYED = 1, APPS = 2, PANEL = 3, GEAR = 4, AVATAR = 5, POWER = 6; // the bar: three tabs and four signs
    private final RectF[] bar = {new RectF(78, 24, 240, 100), new RectF(282, 24, 462, 100), new RectF(500, 24, 640, 100), new RectF(1032, 24, 1108, 100), new RectF(1136, 24, 1212, 100), new RectF(1224, 24, 1300, 100), new RectF(1312, 24, 1388, 100)};
    private final Typeface light = Typeface.create("sans-serif-light", Typeface.NORMAL), medium = Typeface.create("sans-serif-medium", Typeface.NORMAL), thin = Typeface.create("sans-serif-thin", Typeface.NORMAL);
    private final Bitmap waves = waves(), dust = dust(), blue = backdrop(0xFF2A3FB0), gold = backdrop(0xFF4A3D3A);
    private final Bitmap logo = BitmapFactory.decodeResource(getResources(), R.drawable.mark);
    private Bitmap avatar = avatar();
    private final List<App> row = new ArrayList<>(), all = new ArrayList<>();
    private final Map<Bitmap, BitmapShader> shaders = new HashMap<>(); // rounded pictures without a clip each
    private final Matrix fit = new Matrix();
    private final GestureDetector touch;
    private float u = 1, tall = 1080, pos, scroll, fade = 1;
    private int screen = HOME, tab, zone = ROW, sel, barSel = PANEL, hubSel, libSel, menuSel;
    private App menu; // the app whose menu is open
    private final List<String> tabs = new ArrayList<>(); // of the library: all, a console's id, apps
    private final List<RectF> tabBox = new ArrayList<>(), chipBox = new ArrayList<>();
    private String wanted = getSharedPreferences("library", 0).getString("tab", "all"), inTab = wanted;
    private int show = getSharedPreferences("library", 0).getInt("show", 0), order = getSharedPreferences("library", 0).getInt("order", 0); // all, here, in Google Drive; by name, last played, size
    private int libZone = GRID, chip, many, near; // games in this tab, and those on the Portal
    private final RectF goBox = new RectF();
    private static final float BEAT = 2.1f, LIVELY = 25 * BEAT; // seconds
    private long wokeAt;
    private Bitmap back = blue, before = blue;
    private boolean drag, panel;
    private Bitmap[] faces; // the pictures to choose from, in memory only while they are shown
    private int faceSel, choosing;
    private boolean about;
    private int aboutSel; // the update button, the page
    private static final int FACES = 9; // cats in faces.jpg, 160 wide each, side by side
    private int panelSel;

    Shelf(Context c) {
      super(c);
      setFocusable(true);
      setFocusableInTouchMode(true);
      setDefaultFocusHighlightEnabled(false);
      requestFocus();
      touch = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
        @Override public boolean onDown(MotionEvent e) { return true; }
        @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
          if (screen == LOCK || menu != null || faces != null || about) return true;
          if (panel) { slide(b.getX() / u, b.getY() / u); return true; }
          drag = true;
          if (screen == LIBRARY) scroll = Math.max(0, Math.min(end(), scroll + dy / u));
          else if (tab == YOU) { int q = youAt(b.getY() / u); if (q > 0) { youOff[q] = Math.max(0, youOff[q] + dx / u); youDrag = q; } }
          else { pos = clamp(pos + dx / u / (SMALL + GAP), row.size() + 1); int s = Math.round(pos); if (s != sel) feel.play(Feel.MOVE); sel = s; zone = ROW; }
          invalidate();
          return true;
        }
        @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
          if (menu != null || panel || faces != null || about) return true;
          if (screen == LOCK) unlock();
          else if (screen == LIBRARY) libSel = clampLib(libSel + Math.round(-vy / u / 1500) * COLS);
          else if (tab != YOU) sel = Math.round(clamp(pos - vx / u / 1800, row.size() + 1));
          return true;
        }
        @Override public boolean onSingleTapUp(MotionEvent e) { tap(e.getX() / u, e.getY() / u); return true; }
        @Override public void onLongPress(MotionEvent e) {
          if (screen == LOCK || menu != null || panel || faces != null || about) return;
          if (screen == HOME && tab == YOU) { youPick(e.getX() / u, e.getY() / u); App a = current(); if (a != null) { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); menu(a); } return; }
          int i = at(e.getX() / u, e.getY() / u);
          List<App> l = screen == LIBRARY ? all : row;
          if (i < 0 || i >= l.size()) return;
          performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
          if (screen == LIBRARY) { libSel = i; libZone = GRID; } else { sel = i; zone = ROW; }
          menu(l.get(i));
        }
      });
    }

    void woke() { touched = wokeAt = SystemClock.uptimeMillis(); invalidate(); }
    boolean locked() { return screen == LOCK; }
    void lock() { menu = null; panel = false; faces = null; about = false; screen = LOCK; changed(); fade = 1; } // at once: the first picture after a wake
    void home() { menu = null; panel = false; faces = null; about = false; screen = HOME; zone = ROW; sel = 0; pos = 0; youRow = 0; youCol = 0; if (tab != YOU && haveGames()) { tab = YOU; refresh(); } changed(); }
    void back() {
      if (faces != null) { feel.play(Feel.BACK); chooser(0); return; }
      if (about) { feel.play(Feel.BACK); about = false; changed(); return; }
      if (panel) { panel(false); return; }
      if (menu != null || screen == LIBRARY || screen == HOME && zone != ROW) feel.play(Feel.BACK);
      if (menu != null) menu = null;
      else if (screen == LIBRARY && libZone != GRID && !all.isEmpty()) libZone = GRID;
      else if (screen == LIBRARY) { screen = HOME; zone = ROW; }
      else if (screen == HOME && zone != ROW) zone = ROW;
      changed();
    }
    /** The lists again after the apps, their order or their place changed; the picked app stays picked. */
    void refresh() {
      App was = sel < row.size() ? row.get(sel) : null, at = libSel < all.size() ? all.get(libSel) : null;
      row.clear(); all.clear(); shaders.clear(); // a shader keeps its picture, and the old ones are gone
      if (tab == APPS) { for (App a : apps) if (a.cn != null && a.place != HIDDEN) row.add(a); }
      else if (tab == PLAYED) {
        for (App a : apps) if (a.cn == null && a.place != HIDDEN && (a.game == null || (played ? a.used > 0 : a.game.here))) row.add(a); // before the first is played, some that are here
        row.sort((a, b) -> Long.compare(b.used, a.used));
        while (row.size() > MOST) row.remove(row.size() - 1);
      }
      fillYou();
      fill();
      int i = find(row, was);
      sel = i >= 0 ? i : Math.min(sel, row.size());
      i = find(all, at);
      libSel = i >= 0 ? i : clampLib(libSel);
      changed();
    }
    private int find(List<App> l, App a) { if (a != null) for (int i = 0; i < l.size(); i++) if (l.get(i).key.equals(a.key)) return i; return -1; }
    /** The library: a tab with all games, one for each console that has any, and one for the apps. Without games, just the apps. */
    private void fill() {
      tabs.clear();
      if (haveGames()) { tabs.add("all"); for (Games.Sys s : Games.ALL) for (App a : apps) if (a.game != null && a.game.sys == s) { tabs.add(s.id); break; } }
      tabs.add("apps");
      inTab = tabs.contains(wanted) ? wanted : tabs.get(0); // the one chosen last, once its games are there
      boolean only = inTab.equals("apps");
      many = near = 0;
      for (App a : apps) {
        if (only != (a.game == null)) continue;
        if (!only) {
          if (!inTab.equals("all") && !a.game.sys.id.equals(inTab)) continue;
          many++; if (a.game.here) near++;
          if (show == 1 && !a.game.here || show == 2 && a.game.here || show == 3 && a.pin == Long.MAX_VALUE || show == 4 && !later.contains(a.key)) continue;
        }
        all.add(a);
      }
      Collator byName = Collator.getInstance();
      Comparator<App> name = (a, b) -> byName.compare(a.name, b.name);
      all.sort(only || order == 0 ? name : order == 3 ? Comparator.comparingDouble((App a) -> -worth(a.game)).thenComparing(name) : order == 1 ? Comparator.comparingLong((App a) -> -a.used).thenComparing(name) : Comparator.comparingLong((App a) -> -a.game.size).thenComparing(name));
      if (all.isEmpty() && libZone == GRID) libZone = TABS;
    }
    /** One number for the order: the critics' and the players' together; what nobody rated comes last. */
    private double worth(Games.Game g) { Ratings.Score s = ratings.of(g); return s == null || s.none() ? -1 : s.critics < 0 ? s.stars * 20 : s.votes == 0 ? s.critics : (s.critics + s.stars * 20) / 2; }
    private void libTab(String id) {
      feel.play(id.equals(inTab) ? Feel.END : Feel.TAB);
      if (id.equals(inTab)) return;
      wanted = id; kept().edit().putString("tab", id).apply();
      again();
    }
    /** The list from its start, after the tab, what is shown or the order is another. */
    private void again() { all.clear(); libSel = 0; scroll = 0; refresh(); }
    private SharedPreferences kept() { return getSharedPreferences("library", 0); }
    private String tabName(String id) {
      if (id.equals("all")) return say("Tất cả", "All games");
      if (id.equals("apps")) return say("Ứng dụng", "Apps");
      for (Games.Sys s : Games.ALL) if (s.id.equals(id)) return s.brief;
      return id;
    }
    // The chips under the tabs: what is shown, its order, and a look in Google Drive.
    private static final int SHOW = 0, ORDER = 1, LOOK = 2;
    private int[] chips() { boolean g = !inTab.equals("apps"), d = drive.linked(); return g ? d ? new int[] {SHOW, ORDER, LOOK} : new int[] {SHOW, ORDER} : d ? new int[] {LOOK} : new int[0]; }
    private String chipText(int c) {
      if (c == SHOW) return say("Hiện: ", "Show: ") + (show == 1 ? say("trong máy", "On this Portal") : show == 2 ? say("trong Drive", "In Google Drive") : show == 3 ? say("yêu thích", "Favorites") : show == 4 ? say("chơi sau", "Play later") : say("tất cả", "All"));
      if (c == ORDER) return say("Xếp: ", "Sort: ") + (order == 1 ? say("chơi gần đây", "Last played") : order == 3 ? say("đánh giá", "Rating") : order == 2 ? say("dung lượng", "Size") : say("tên", "Name"));
      return drive.checking() ? say("Đang xem…", "Checking…") : say("Đồng bộ Drive", "Sync Drive");
    }
    private void chipPress(int c) {
      if (c == LOOK) { syncNow(); return; }
      feel.play(Feel.PRESS);
      if (c == SHOW) { show = (show + 1) % 5; if (!drive.linked() && (show == 1 || show == 2)) show = 3; } else order = (order + 1) % (ratings.on() ? 4 : 3);
      kept().edit().putInt("show", show).putInt("order", order).apply();
      again();
    }
    boolean waitsAt(App a) { App c = current(); return menu == null && !panel && faces == null && !about && screen != LOCK && (screen == LIBRARY ? libZone == GRID : zone == ROW) && c != null && c.key.equals(a.key); }
    void pictures() { changed(); }

    /** What a tile shows. A game's cover is read when it is first on the screen. */
    private Bitmap face(App a) {
      if (a.game != null) return covers.tile(a.game);
      return a.tile;
    }
    private Bitmap behind(App a) { return a.game != null ? covers.back(a.game) : a.back != null ? a.back : blue; }

    private void changed() {
      App a = menu != null ? menu : current();
      Bitmap want = screen == LOCK ? gold : walls.now != null ? walls.now : a == null ? blue : behind(a);
      if (want != back) { before = back; back = want; fade = 0; }
      setContentDescription(about ? aboutText(aboutSel) : faces != null ? faceName(faceSel) : panel ? quick.name(panelSel) + " " + quick.value(panelSel, online()) : menu != null ? items()[menuSel] : screen == LOCK ? say("Nhấn nút bất kỳ để bắt đầu", "Press any button to start")
          : zone == BAR && screen == HOME ? new String[] {say("Cho bạn", "For you"), say("Trò chơi", "Games"), say("Ứng dụng", "Apps"), say("Điều khiển nhanh", "Quick controls"), say("Cài đặt", "Settings"), say("Đổi ảnh đại diện", "Change the picture"), say("Tắt màn hình", "Turn screen off")}[barSel] : a == null ? say("Thư viện", "Library") : a.name);
      invalidate();
    }
    private App current() {
      if (screen != LIBRARY && tab == YOU) return youRow == 0 ? last : youRow == 1 ? at(loved, youCol) : at(wished, youCol);
      if (screen == LIBRARY) return all.isEmpty() ? null : all.get(libSel);
      return sel < row.size() ? row.get(sel) : null;
    }
    private float clamp(float v, int n) { return Math.max(0, Math.min(n - 1, v)); }
    private int clampLib(int i) { return (int) clamp(i, Math.max(1, all.size())); }
    private float end() { return Math.max(0, GY + (float) ((all.size() + COLS - 1) / COLS) * GH - tall + FOOT + 6); }
    private void tab(int t) { feel.play(t == tab ? Feel.END : Feel.TAB); tab = t; sel = 0; pos = 0; refresh(); }
    private void menu(App a) { feel.play(Feel.OPEN); menu = a; menuSel = 0; changed(); }

    // The menu of an app: open, the two places on the home screen (or away from it), Android's page for it. A game's: play, its place, its picture.
    private String[] items() {
      String here = (menu.place == GAMES ? "✓  " : "") + say("Hiện ở màn chính", "Show on the home screen");
      if (menu.act != null) return new String[] {say("Mở", "Open"), here};
      if (menu.game != null) {
        List<String> l = new ArrayList<>(Arrays.asList(menu.game.here ? say("Chơi", "Play") : say("Tải về và chơi", "Download and play"), menu.pin == Long.MAX_VALUE ? say("Thêm vào yêu thích", "Add to favorites") : say("Bỏ khỏi yêu thích", "Remove from favorites"),
            later.contains(menu.key) ? say("Bỏ khỏi chơi sau", "Remove from play later") : say("Để chơi sau", "Play later"), here, say("Chọn ảnh bìa", "Choose a picture")));
        if (drive.state(menu.key) != Drive.NO) l.add(say("Dừng tải", "Stop the download")); else if (drive.canLeave(menu.game)) l.add(say("Xóa khỏi máy, vẫn còn trong Drive", "Remove from the Portal, keep in Drive"));
        return l.toArray(new String[0]);
      }
      return new String[] {say("Mở", "Open"), menu.pin == Long.MAX_VALUE ? say("Ghim lên đầu", "Pin to the front") : say("Bỏ ghim", "Unpin"), (menu.place != HIDDEN ? "✓  " : "") + say("Hiện ở màn chính", "Show on the home screen"), say("Thông tin, gỡ app", "Info, uninstall")};
    }
    private void choose(int i) {
      feel.play(Feel.PRESS);
      App a = menu;
      menu = null;
      if (i == 0) open(a);
      else if (a.act != null) place(a, a.place == HIDDEN ? GAMES : HIDDEN);
      else if (i == 1) pin(a);
      else if (a.game == null) { if (i == 2) place(a, a.place == HIDDEN ? GAMES : HIDDEN); else details(a); }
      else if (i == 2) playLater(a);
      else if (i == 3) place(a, a.place == HIDDEN ? GAMES : HIDDEN);
      else if (i == 4) { dressing = a.game; pickPicture(COVER); }
      else if (drive.state(a.key) != Drive.NO) drive.stop(a.key);
      else drive.leave(a.game);
      changed();
    }
    private void menuBox(int i) { float t = tall / 2 - items().length * 44 + 40 + i * 88; r.set(650, t, 1270, t + 80); }

    private void press() {
      if (screen == LOCK) { unlock(); return; }
      if (menu != null) { choose(menuSel); return; }
      if (about) { aboutPress(aboutSel); return; }
      if (faces != null) { feel.play(Feel.PRESS); face(faceSel); return; }
      if (panel) { row(panelSel); return; }
      App a = current();
      if (screen == LIBRARY) {
        if (libZone == CHIPS) { int[] c = chips(); if (chip < c.length) chipPress(c[chip]); }
        else if (libZone == TABS) { if (!all.isEmpty()) { feel.play(Feel.PRESS); libZone = GRID; changed(); } }
        else if (a != null) { feel.play(Feel.PRESS); open(a); invalidate(); }
        return;
      }
      if (zone == BAR) {
        if (barSel < PANEL) { tab(barSel); return; }
        if (barSel == PANEL) { panel(true); return; }
        feel.play(Feel.PRESS);
        if (barSel == POWER) Sleep.now(Home.this); else if (barSel == AVATAR) chooser(FACE); else settings(Settings.ACTION_SETTINGS);
      } else if (a == null || tab == YOU && youRow == 1 && youCol == loved.size()) { feel.play(Feel.OPEN); screen = LIBRARY; libZone = GRID; again(); if (online()) drive.look(15_000, false); }
      else if (zone == HUB && hubSel == 1) menu(a);
      else { feel.play(Feel.PRESS); open(a); }
    }

    // Choosing a picture, for the player (the app's own and a few cats) or for the background; the last place is one from the Portal.
    private void chooser(int what) {
      faceSel = what == WALL ? walls.pick() : 0; // the last place stands for a picture of one's own
      choosing = what;
      shaders.clear(); // a shader keeps its picture
      if (what == 0) { faces = null; changed(); return; }
      panel = false;
      Bitmap[] l = new Bitmap[what == WALL ? Walls.SCENES + 1 : FACES + 1];
      if (what == WALL) { l[0] = backdrop(0xFF2A3FB0); for (int i = 1; i < l.length; i++) l[i] = Walls.scene(i, 320, 180); }
      else {
        l[0] = BitmapFactory.decodeResource(getResources(), R.drawable.avatar);
        Bitmap all = BitmapFactory.decodeResource(getResources(), R.drawable.faces);
        for (int i = 0; i < FACES; i++) l[i + 1] = Bitmap.createBitmap(all, i * 160, 0, 160, 160);
      }
      faces = l;
      changed();
    }
    private void face(int i) {
      int what = choosing;
      if (i == faces.length) { chooser(0); pickPicture(what); return; }
      if (what == WALL) walls.choose(i);
      else {
        avatar = faces[i];
        try { if (i == 0) new java.io.File(getFilesDir(), "avatar.png").delete(); else keepAvatar(avatar); }
        catch (java.io.IOException e) { android.util.Log.w("Home", e); }
      }
      chooser(0);
    }
    private void faceBox(int i) {
      if (choosing == WALL) { float x = 386 + i % 4 * 292, y = tall / 2 - 128 + i / 4 * 208; r.set(x, y, x + 272, y + 153); }
      else { float x = 588 + i % 4 * 196, y = tall / 2 - 233 + i / 4 * 190; r.set(x, y, x + 156, y + 156); }
    }
    private void chooserBox() { if (choosing == WALL) r.set(330, tall / 2 - 262, 1590, tall / 2 + 300); else r.set(530, tall / 2 - 359, 1390, tall / 2 + 357); }
    private String faceName(int i) {
      if (i == faces.length) return say("Trong máy", "On device");
      if (choosing != WALL) return say("Ảnh ", "Picture ") + (i + 1);
      return (vi() ? new String[] {"Theo app", "Núi đêm", "Hoàng hôn", "Cực quang", "Tinh vân", "Tối giản"}
          : new String[] {"App colour", "Night mountains", "Sunset", "Northern lights", "Nebula", "Plain dark"})[i];
    }
    private void drawFaces(Canvas c) {
      boolean wall = choosing == WALL;
      float round = wall ? 18 : 78;
      p.setColor(0x99000000); c.drawRect(0, 0, 1920, tall, p);
      chooserBox(); p.setColor(0xF21F2230); c.drawRoundRect(r, 32, 32, p);
      text(c, wall ? say("Chọn ảnh nền", "Choose a background") : say("Chọn ảnh đại diện", "Choose your picture"), r.left + 58, r.top + 76, 38, light, 0xFFFFFFFF, Paint.Align.LEFT);
      for (int i = 0; i <= faces.length; i++) {
        faceBox(i);
        if (i < faces.length) picture(c, faces[i], round);
        else {
          p.setColor(0x26FFFFFF); c.drawRoundRect(r, round, round, p);
          p.setColor(0xFFFFFFFF); float x = r.centerX(), y = r.centerY() - (wall ? 0 : 16);
          c.drawRoundRect(x - 20, y - 3, x + 20, y + 3, 3, 3, p); c.drawRoundRect(x - 3, y - 20, x + 3, y + 20, 3, 3, p);
          if (!wall) text(c, faceName(i), x, y + 52, 22, Typeface.DEFAULT, 0xFFFFFFFF, Paint.Align.CENTER);
        }
        if (wall) { faceBox(i); text(c, faceName(i), r.left + 4, r.bottom + 34, 23, Typeface.DEFAULT, i == faceSel ? 0xFFFFFFFF : 0xB3FFFFFF, Paint.Align.LEFT); }
        if (i == faceSel) { faceBox(i); ring(c, round); }
      }
    }

    private void drawAbout(Canvas c) {
      p.setColor(0x99000000); c.drawRect(0, 0, 1920, tall, p);
      r.set(460, tall / 2 - 370, 1460, tall / 2 + 370); p.setColor(0xF21F2230); c.drawRoundRect(r, 32, 32, p);
      float y = tall / 2 - 280;
      text(c, "Portal Launcher", 530, y, 52, light, 0xFFFFFFFF, Paint.Align.LEFT);
      text(c, say("Phiên bản ", "Version ") + version(), 1390, y, 27, Typeface.DEFAULT, 0xB3FFFFFF, Paint.Align.RIGHT);
      String[] l = vi() ? new String[] {"Màn hình chính nhẹ cho Portal chạy Android, miễn phí, mã nguồn mở.", "Người làm: Kyozx", "Dành cho máy đã cài Q-HEN của Andy Nguyen (TheOfficialFloW).",
              "Không quảng cáo, không lấy dữ liệu, chỉ lên mạng xem bản mới.", "Dự án cá nhân, không liên quan tới Sony."}
          : new String[] {"A light home screen for a Portal that runs Android. Free and open source.", "Made by Kyozx", "For devices with Q-HEN by Andy Nguyen (TheOfficialFloW).",
              "No ads, nothing collected, online only to check for updates.", "A personal project, not affiliated with Sony."};
      p.setTypeface(Typeface.DEFAULT); p.setTextSize(28);
      float wide = 860; for (String one : l) wide = Math.max(wide, p.measureText(one)); // all smaller together when one is too long for the box
      for (int i = 0; i < l.length; i++) text(c, l[i], 530, y + 76 + i * 54, 28 * 860 / wide, Typeface.DEFAULT, i == 1 ? 0xFFFFFFFF : 0xCCFFFFFF, Paint.Align.LEFT);
      for (int i = 0; i < 3; i++) {
        aboutBox(i); p.setColor(0x24FFFFFF); c.drawRoundRect(r, 18, 18, p);
        if (i == aboutSel) ring(c, 18);
        aboutBox(i);
        text(c, aboutText(i), 960, r.centerY() + 10, 29, medium, 0xFFFFFFFF, Paint.Align.CENTER);
      }
    }
    private void aboutBox(int i) { float t = tall / 2 + 60 + i * 98; r.set(530, t, 1390, t + 80); }
    private String aboutText(int i) { return i == 0 ? updater.label : i == 2 ? PAGE.substring(8) : say("Tự kiểm tra mỗi ngày: ", "Check once a day: ") + (updater.daily() ? say("Bật", "On") : say("Tắt", "Off")); }
    private void aboutPress(int i) { feel.play(Feel.PRESS); aboutSel = i; if (i == 0) updater.press(); else if (i == 1) updater.daily(!updater.daily()); else openPage(); changed(); }
    private void openPage() {
      try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(PAGE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
      catch (ActivityNotFoundException e) { Toast.makeText(Home.this, PAGE, Toast.LENGTH_LONG).show(); }
    }

    /** Home pressed: on the home screen already it opens the quick panel, as the console's button does. */
    void homeKey(boolean here) { if (here && screen == HOME && menu == null && faces == null && !about) panel(!panel); else { panel = false; home(); } }
    private void panel(boolean open) { feel.play(open ? Feel.OPEN : Feel.BACK); panel = open; panelSel = 0; if (open) noteTitle = null; changed(); }
    /** Only what this system can open is shown. */
    void look() {
      quick.look();
      boolean gear = Quick.opens(Home.this, new Intent(Settings.ACTION_SETTINGS));
      bar[PANEL].offsetTo(gear ? 1032 : 1136, 24);
      if (gear) bar[GEAR].set(1136, 24, 1212, 100); else bar[GEAR].setEmpty();
      if (Sleep.can(Home.this)) bar[POWER].set(1312, 24, 1388, 100); else bar[POWER].setEmpty();
      if (bar[barSel].isEmpty()) barSel = barSel == POWER ? AVATAR : PANEL;
      if (!quick.has(panelSel)) panelSel = 0;
    }
    // Low rows, each with its sign, in four groups with a thin line between.
    private static final float PANEL_L = 1304, PANEL_R = 1864, PANEL_T = 118, BAR_L = 1394, BAR_R = 1742;
    private int group(int i) { return i <= Quick.LIGHT ? 0 : i <= Quick.WIFI ? 1 : i <= Quick.KEYS ? 2 : 3; }
    /** The top of a row; of the one after the last it is where the rows end. */
    private float rowTop(int row) {
      float t = PANEL_T + 26; int last = 0;
      for (int i = 0; i < Quick.ROWS; i++) {
        if (!quick.has(i)) { if (i == row) return t; continue; }
        if (group(i) != last) { t += 25; last = group(i); }
        if (i == row) return t;
        t += 64;
      }
      return t;
    }
    private void rowBox(int i) { if (!quick.has(i)) { r.setEmpty(); return; } float t = rowTop(i); r.set(PANEL_L + 14, t, PANEL_R - 14, t + 64); }
    private void row(int i) {
      feel.play(Feel.PRESS);
      if (i == Quick.WALL) chooser(WALL);
      else if (i == Quick.SYNC) { syncNow(); changed(); }
      else if (i == Quick.ABOUT) { panel = false; about = true; aboutSel = 0; updater.reset(); changed(); }
      else { quick.press(i); changed(); }
    }
    /** A finger on a slider's row sets it. */
    private boolean slide(float x, float y) {
      for (int i = 0; i < Quick.ROWS; i++) {
        rowBox(i);
        if (quick.slider(i) && r.contains(x, y)) { panelSel = i; quick.set(i, (x - BAR_L) / (BAR_R - BAR_L)); invalidate(); return true; }
      }
      return false;
    }
    private void drawPanel(Canvas c) {
      p.setColor(0x8C000000); c.drawRect(0, 0, 1920, tall, p);
      r.set(PANEL_L, PANEL_T, PANEL_R, rowTop(Quick.ROWS) + 26); p.setColor(0xF7181B26); c.drawRoundRect(r, 22, 22, p);
      int last = 0;
      for (int i = 0; i < Quick.ROWS; i++) {
        if (!quick.has(i)) continue;
        rowBox(i);
        float y = r.centerY(), right = PANEL_R - 34;
        if (group(i) != last) { last = group(i); p.setColor(0x1FFFFFFF); c.drawRect(PANEL_L + 34, r.top - 13, right, r.top - 12, p); }
        if (i == panelSel) { r.inset(3, 3); p.setColor(0x1AFFFFFF); c.drawRoundRect(r, 12, 12, p); r.inset(6, 6); ring(c, 8); }
        Signs.draw(c, p, i, PANEL_L + 50, y, 33);
        if (quick.slider(i)) {
          float at = BAR_L + (BAR_R - BAR_L) * quick.level(i);
          r.set(BAR_L, y - 4, BAR_R, y + 4); p.setColor(0x40FFFFFF); c.drawRoundRect(r, 4, 4, p);
          r.set(BAR_L, y - 4, at, y + 4); p.setColor(0xFFFFFFFF); c.drawRoundRect(r, 4, 4, p);
          c.drawCircle(at, y, 12, p);
        } else text(c, quick.name(i), PANEL_L + 88, y + 10, 27, Typeface.DEFAULT, 0xFFFFFFFF, Paint.Align.LEFT);
        boolean fresh = i == Quick.ABOUT && updater.waiting() != null;
        if (fresh) { p.setColor(0xFFFF4D4D); c.drawCircle(PANEL_L + 67, y - 14, 7, p); }
        p.setTypeface(Typeface.DEFAULT); p.setTextSize(27);
        float room = right - PANEL_L - 88 - (quick.slider(i) ? 0 : p.measureText(quick.name(i))) - 20;
        short_(c, fresh ? say("Có bản ", "New: ") + updater.waiting() : i == Quick.SYNC ? drive.checking() ? say("Đang kiểm tra…", "Checking…") : "" : i == Quick.ABOUT ? say("Bản ", "Version ") + version() : quick.value(i, online()), right, y + 9, 24, fresh ? 0xFFFFFFFF : 0x99FFFFFF, room, Paint.Align.RIGHT);
        Integer lamp = i == Quick.LAMP ? Lamp.color() : null; // the colour it has now
        if (lamp != null) { p.setColor(0xFF000000 | lamp); c.drawCircle(right - 34, y, 11, p); }
      }
    }

    // A notice like the console's: slides in at the top right, stays a few seconds, slides out.
    private String noteTitle, noteText;
    private long noteAt;
    static final int NOTE_POWER = 0, NOTE_KEYS = 1, NOTE_GAME = 2;
    private int noteKind;
    void notice(String title, String text) { notice(title, text, NOTE_POWER); }
    void notice(String title, String text, int kind) {
      noteKind = kind;
      noteTitle = title; noteText = text; noteAt = SystemClock.uptimeMillis();
      feel.play(Feel.OPEN);
      announceForAccessibility(title);
      invalidate();
    }
    private void drawNotice(Canvas c) {
      float t = (SystemClock.uptimeMillis() - noteAt) / 1000f, stay = 6;
      if (t > stay + 0.4f) { noteTitle = null; return; }
      float in = ease(t / 0.4f) * (1 - ease((t - stay) / 0.4f)), x = 1920 - 640 * in;
      c.save(); c.translate(0, 52); // Android says 20% too, in a strip just above
      r.set(x, 124, x + 600, 244); p.setColor(0xF5262A38); c.drawRoundRect(r, 24, 24, p);
      boolean low = noteKind == NOTE_POWER && !charging && battery <= 20;
      p.setColor(noteKind != NOTE_POWER ? 0xFF3B82F6 : low ? 0xFFFF6B5E : 0xFF5FE08A); c.drawCircle(x + 66, 184, 34, p);
      if (noteKind == NOTE_GAME) cloud(c, x + 66, 184, 21);
      else {
      p.setColor(0xFFFFFFFF); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3.5f);
      r.set(x + 47, 173, x + 81, 195); c.drawRoundRect(r, 5, 5, p);
      p.setStyle(Paint.Style.FILL);
      if (noteKind == NOTE_KEYS) { for (int i = 0; i < 4; i++) c.drawRect(x + 52 + i * 7, 178, x + 55 + i * 7, 181, p); c.drawRect(x + 56, 187, x + 72, 190, p); }
      else { c.drawRect(x + 83, 180, x + 87, 188, p); c.drawRect(x + 51, 177, x + 51 + 26 * Math.max(0.15f, battery / 100f), 191, p); }
      }
      short_(c, noteTitle, x + 122, 176, 32, 0xFFFFFFFF, 456, Paint.Align.LEFT);
      short_(c, noteText, x + 122, 216, 25, 0xB3FFFFFF, 462, Paint.Align.LEFT);
      c.restore();
      if (t < 0.4f || t > stay) postInvalidateOnAnimation(); else postInvalidateDelayed(Math.round((stay - t) * 1000) + 1);
    }

    private void tap(float x, float y) {
      if (screen == LOCK) { unlock(); return; }
      if (about) { for (int i = 0; i < 3; i++) { aboutBox(i); if (r.contains(x, y)) { aboutPress(i); return; } } back(); return; }
      if (faces != null) {
        for (int i = 0; i <= faces.length; i++) { faceBox(i); if (r.contains(x, y)) { feel.play(Feel.PRESS); face(i); return; } }
        chooserBox();
        if (!r.contains(x, y)) back();
        return;
      }
      if (panel) {
        r.set(PANEL_L, PANEL_T, PANEL_R, rowTop(Quick.ROWS) + 26);
        if (!r.contains(x, y)) { panel(false); return; }
        if (slide(x, y)) return;
        for (int i = 0; i < Quick.ROWS; i++) { rowBox(i); if (r.contains(x, y)) { panelSel = i; row(i); return; } }
        return;
      }
      if (menu != null) {
        for (int i = 0; i < items().length; i++) { menuBox(i); if (r.contains(x, y)) { choose(i); return; } }
        back();
        return;
      }
      if (screen == LIBRARY) {
        for (int b = 0; b < tabBox.size() && b < tabs.size(); b++) if (tabBox.get(b).contains(x, y)) { libZone = GRID; libTab(tabs.get(b)); return; }
        int[] c = chips();
        for (int b = 0; b < chipBox.size() && b < c.length; b++) if (chipBox.get(b).contains(x, y)) { chipPress(c[b]); return; }
        if (x < 96 && y < 120) { libZone = GRID; back(); return; }
        if (current() != null && goBox.contains(x, y)) { feel.play(Feel.PRESS); open(current()); invalidate(); return; }
        int i = at(x, y); // the first touch picks, for a look at it; the second opens
        if (i >= 0) { boolean again = i == libSel && libZone == GRID; libSel = i; libZone = GRID; if (again) press(); else { feel.play(Feel.MOVE); changed(); } }
        return;
      }
      int i = at(x, y);
      for (int b = 0; b < bar.length; b++) if (bar[b].contains(x, y)) { zone = b < PANEL ? ROW : BAR; barSel = b; if (b < PANEL) tab(b); else press(); return; }
      if (tab == YOU) { youTap(x, y); return; }
      if (i >= 0) { sel = i; zone = ROW; changed(); press(); }
      else if (current() != null && openBox.contains(x, y)) { feel.play(Feel.PRESS); open(current()); }
      else if (current() != null && moreBox.contains(x, y)) menu(current());
    }

    private float size(float d) { return SMALL + (BIG - SMALL) * Math.max(0, 1 - Math.abs(d)); }
    private float left(float d) { return LEFT + d * (SMALL + GAP) + (d < 0 ? -9 * Math.min(1, -d) : (BIG - SMALL + 9) * Math.min(1, d)); }
    private int at(float x, float y) {
      if (screen == LIBRARY) {
        int col = (int) ((x - GX) / GW), line = (int) Math.floor((y - GY + scroll) / GH), i = line * COLS + col;
        return x < GX || col >= COLS || y < GTOP || y > tall - FOOT || line < 0 || i >= all.size() ? -1 : i;
      }
      for (int i = 0; i <= row.size(); i++) {
        float d = i - pos, s = size(d), l = left(d);
        if (x >= l && x <= l + s && y >= TOP - 6 && y <= TOP + s + 6) return i;
      }
      return -1;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
      touched = SystemClock.uptimeMillis();
      boolean done = touch.onTouchEvent(e);
      int a = e.getActionMasked();
      if (drag && (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)) {
        drag = false; youDrag = 0;
        if (screen == LIBRARY) { // the picked app follows the finger, so the list stays where it was left
          int line = Math.round(scroll / GH);
          if (libSel / COLS < line || libSel / COLS > line + 1) libSel = clampLib(line * COLS + libSel % COLS);
        }
        changed();
      }
      return done;
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
      touched = SystemClock.uptimeMillis(); invalidate();
      if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE) return super.onKeyDown(k, e);
      if (screen == LOCK) { if (e.getRepeatCount() == 0) unlock(); return true; }
      int dx = k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
      int dy = k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0;
      if (dx != 0 || dy != 0) { move(dx, dy, e.getRepeatCount() > 0); return true; }
      boolean first = e.getRepeatCount() == 0;
      switch (k) {
        case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: if (first) press(); return true;
        case KeyEvent.KEYCODE_BUTTON_B: if (first) back(); return true;
        case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_MENU:
          if (first && menu == null && faces == null && !about && !panel && current() != null) menu(current()); return true;
        case KeyEvent.KEYCODE_BUTTON_X: if (first && menu == null && faces == null && !about && !panel) syncNow(); return true;
        case KeyEvent.KEYCODE_BUTTON_Y: if (first && screen == LIBRARY && menu == null && libZone == GRID && current() != null && current().game != null) { feel.play(Feel.PRESS); pin(current()); return true; }
          if (first && menu == null && faces == null && !about && screen == HOME) panel(!panel); return true;
        case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_BUTTON_R1:
          if (first && menu == null && faces == null && !about && !panel && screen == HOME) { zone = ROW; tab(Math.max(YOU, Math.min(APPS, tab + (k == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1)))); }
          else if (first && menu == null && screen == LIBRARY) { int to = tabs.indexOf(inTab) + (k == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1); libZone = GRID; libTab(to < 0 || to >= tabs.size() ? inTab : tabs.get(to)); } return true;
        case KeyEvent.KEYCODE_BUTTON_L2: case KeyEvent.KEYCODE_BUTTON_R2: // a page of a long library
          if (menu == null && screen == LIBRARY && libZone == GRID) { int to = clampLib(libSel + (k == KeyEvent.KEYCODE_BUTTON_L2 ? -2 : 2) * COLS); feel.play(to == libSel ? Feel.END : Feel.MOVE); libSel = to; changed(); } return true;
        default: return super.onKeyDown(k, e);
      }
    }
    private void move(int dx, int dy, boolean held) {
      int was = Objects.hash(menuSel, faceSel, panelSel, libSel, libZone, chip, zone, barSel, hubSel, sel, youRow, youCol);
      if (panel && dx != 0 && quick.slider(panelSel)) {
        float old = quick.level(panelSel);
        quick.step(panelSel, dx);
        feel.play(quick.level(panelSel) == old ? Feel.END : Feel.MOVE);
        invalidate();
        return;
      }
      if (about) { int n = dy != 0 ? Math.max(0, Math.min(2, aboutSel + dy)) : aboutSel; if (n != aboutSel) { aboutSel = n; feel.play(Feel.MOVE); changed(); } return; }
      if (faces != null) { int to = faceSel + dx + dy * 4, last = faces.length; if (dy > 0 && to > last && faceSel / 4 < last / 4) to = last; if (to >= 0 && to <= last) faceSel = to; }
      else if (panel) { do panelSel = (int) clamp(panelSel + dy, Quick.ROWS); while (!quick.has(panelSel)); } // the first and the last are always there
      else if (menu != null) menuSel = (int) clamp(menuSel + dy, items().length);
      else if (screen == LIBRARY && libZone != GRID) {
        int n = chips().length;
        if (dy < 0) libZone = TABS;
        else if (dy > 0) { if (libZone == TABS && n > 0) { libZone = CHIPS; chip = Math.min(chip, n - 1); } else if (!all.isEmpty()) libZone = GRID; }
        else if (libZone == CHIPS) chip = (int) clamp(chip + dx, n);
        else { int to = tabs.indexOf(inTab) + dx; libTab(to < 0 || to >= tabs.size() ? inTab : tabs.get(to)); return; }
      }
      else if (screen == LIBRARY && dy < 0 && libSel < COLS) { libZone = chips().length > 0 ? CHIPS : TABS; chip = 0; }
      else if (screen == LIBRARY) {
        int to = libSel + dx + dy * COLS;
        if (dy > 0 && to >= all.size() && libSel / COLS < (all.size() - 1) / COLS) to = all.size() - 1;
        if (to >= 0 && to < all.size()) libSel = to;
      } else if (tab == YOU && zone != BAR) {
        if (dy < 0 && youRow == 0) zone = BAR;
        else if (dy != 0) { int to = youRow + dy; if (to == 2 && wished.isEmpty()) to = youRow; youRow = Math.max(0, Math.min(2, to)); youCol = (int) clamp(youCol, youCount(youRow)); }
        else youCol = (int) clamp(youCol + dx, youCount(youRow));
      } else if (dy != 0) {
        int to = zone + dy;
        if (to == HUB && current() == null) to = ROW;
        zone = Math.max(BAR, Math.min(HUB, to));
        if (zone == HUB) hubSel = 0;
      } else if (zone == BAR) { int b = barSel + dx; while (b >= 0 && b < bar.length && bar[b].isEmpty()) b += dx; if (b >= 0 && b < bar.length) barSel = b; }
      else if (zone == HUB) hubSel = (int) clamp(hubSel + dx, 2);
      else sel = (int) clamp(sel + dx, row.size() + 1);
      boolean moved = was != Objects.hash(menuSel, faceSel, panelSel, libSel, libZone, chip, zone, barSel, hubSel, sel, youRow, youCol);
      if (moved || !held) feel.play(moved ? Feel.MOVE : Feel.END); // held at the end: one bump, not a rattle
      if (!moved) return;
      changed();
    }

    private void text(Canvas c, String s, float x, float y, float size, Typeface f, int color, Paint.Align a) {
      p.setShader(null); p.setStyle(Paint.Style.FILL); p.setTypeface(f); p.setTextSize(size); p.setColor(color); p.setTextAlign(a);
      c.drawText(s, x, y, p);
    }
    private void short_(Canvas c, String s, float x, float y, float size, int color, float wide, Paint.Align a) {
      p.setTypeface(Typeface.DEFAULT); p.setTextSize(size);
      int n = p.breakText(s, true, wide, null);
      text(c, n < s.length() ? s.substring(0, Math.max(0, n - 1)).trim() + "…" : s, x, y, size, Typeface.DEFAULT, color, a);
    }
    /** The console's ring: a thin bright line a little off what it goes around, white above and warm below. */
    private void ring(Canvas c, float round) {
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3.5f); p.setColor(0xFFFFFFFF);
      p.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0xFFFFFFFF, 0xFFE3C4C8, Shader.TileMode.CLAMP));
      r.inset(-6, -6);
      c.drawRoundRect(r, round + 6, round + 6, p);
      p.setShader(null); p.setStyle(Paint.Style.FILL);
    }
    private void picture(Canvas c, Bitmap b, float round) { picture(c, b, round, 1); }
    private void picture(Canvas c, Bitmap b, float round, float alpha) {
      if (alpha <= 0) return;
      if (shaders.size() > 150) shaders.clear(); // a long library: let go of the covers that went by
      BitmapShader t = shaders.computeIfAbsent(b, x -> new BitmapShader(x, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
      fit.setScale(r.width() / b.getWidth(), r.height() / b.getHeight());
      fit.postTranslate(r.left, r.top);
      t.setLocalMatrix(fit);
      p.setColor(0xFFFFFFFF); p.setAlpha(Math.round(255 * alpha)); p.setShader(t);
      c.drawRoundRect(r, round, round, p);
      p.setShader(null); p.setAlpha(255);
    }

    private final RectF wide = new RectF();
    private long touched = SystemClock.uptimeMillis();
    /** 1 while the player is there; 0 when left alone, or not looked at, and then the background rests. */
    private float calm() { return screen != LOCK && front && SystemClock.uptimeMillis() - touched < 180_000 ? 1 : 0; }
    void rated() { if (order == 3) refresh(); else invalidate(); }

    @Override protected void onDraw(Canvas c) {
      u = getWidth() / 1920f;
      tall = getHeight() / u;
      boolean moving = false;
      if (!drag && screen == HOME) { if (Math.abs(sel - pos) > 0.002f) { pos += (sel - pos) * 0.26f; moving = true; } else pos = sel; }
      if (!drag && screen == LIBRARY) {
        float want = Math.max(0, Math.min(end(), (libSel / COLS) * GH - GH * 0.35f));
        if (Math.abs(want - scroll) > 0.5f) { scroll += (want - scroll) * 0.24f; moving = true; } else scroll = want;
      }
      if (fade < 1) { fade = Math.min(1, fade + 0.09f); moving = true; }

      c.save();
      c.scale(u, u);
      r.set(0, 0, 1920, tall);
      p.setColor(0xFFFFFFFF);
      float now = SystemClock.uptimeMillis() / 1000f, calm = calm();
      wide.set(-100 + 80 * (float) Math.sin(now / 9), -60 + 45 * (float) Math.sin(now / 7 + 1), 0, 0); wide.right = wide.left + 2120; wide.bottom = wide.top + tall + 120;
      film.draw(c, p, tall, u);
      if (film.shown() > 0) film.ground(c, p, back, tall, wide);
      else {
        if (screen == LOCK) wide.set(r);
        if (fade < 1) c.drawBitmap(before, null, wide, p);
        p.setAlpha(Math.round(255 * fade));
        c.drawBitmap(back, null, wide, p);
        p.setAlpha(255);
      }
      if (screen == LOCK) c.drawBitmap(dust, null, r, p);
      else if (walls.now == null) { // the waves roll past each other
        wide.set(-90 + 70 * (float) Math.sin(now / 6), -20 + 22 * (float) Math.sin(now / 4.3f), 0, 0); wide.right = wide.left + 2100; wide.bottom = wide.top + tall + 40;
        p.setAlpha(170); c.drawBitmap(waves, null, wide, p);
        c.save(); c.scale(-1, 1, 960, 0); wide.offset(60 * (float) Math.cos(now / 7.7f), 46); p.setAlpha(95); c.drawBitmap(waves, null, wide, p); c.restore();
        p.setAlpha(255);
      }
      if (screen == LOCK) drawLock(c); else if (screen == LIBRARY) drawLibrary(c); else drawHome(c);
      if (menu != null) drawMenu(c);
      if (panel) drawPanel(c);
      if (faces != null) drawFaces(c);
      if (about) drawAbout(c);
      if (noteTitle != null && screen != LOCK) drawNotice(c);
      c.restore();
      boolean still = front && menu == null && !panel && faces == null && !about && noteTitle == null && !drive.busy() && (screen == LIBRARY ? libZone == GRID : screen == HOME && zone != BAR);
      App at = still ? current() : null;
      film.at(at == null ? null : at.game);
      if (moving) postInvalidateOnAnimation(); else if (film.moving() || calm > 0) postInvalidateDelayed(33);
    }

    private String clock() { return android.text.format.DateFormat.getTimeFormat(getContext()).format(new Date()); }

    /** The welcome screen: the time and day on top, the logo beating in the middle, everything rising into place at a wake. */
    private void drawLock(Canvas c) {
      float now = (SystemClock.uptimeMillis() - wokeAt) / 1000f;
      float in = ease(now / 0.7f), late = ease((now - 0.25f) / 0.7f);

      String t = clock();
      p.setShader(null); p.setTypeface(thin); p.setTextSize(230); p.setTextAlign(Paint.Align.CENTER); p.setLetterSpacing(-0.03f);
      p.setColor(0xFFFFFFFF);
      p.setShader(new LinearGradient(0, 170, 0, 350, 0xFFFFFFFF, 0xFFE9CFA6, Shader.TileMode.CLAMP));
      p.setAlpha(Math.round(255 * in));
      c.drawText(t, 960, 345 + 26 * (1 - in), p);
      p.setShader(null); p.setLetterSpacing(0.16f); p.setTypeface(medium); p.setTextSize(27);
      String day = new java.text.SimpleDateFormat(say("EEEE  ·  d 'tháng' M", "EEEE  ·  d MMMM"), vi() ? new Locale("vi") : Locale.ENGLISH).format(new Date()).toUpperCase(Locale.ROOT);
      float half = p.measureText(day) / 2, y = 430 + 26 * (1 - late);
      p.setColor(0xFFF1E4D0); p.setAlpha(Math.round(225 * late));
      c.drawText(day, 960, y, p);
      p.setLetterSpacing(0);
      for (int i = -1; i < 2; i += 2) { // a hairline on each side, fading outwards
        float x0 = 960 + i * (half + 30), x1 = x0 + i * 150 * late;
        p.setShader(new LinearGradient(x0, 0, x1 + i, 0, 0xB3E9CFA6, 0x00E9CFA6, Shader.TileMode.CLAMP));
        c.drawRect(Math.min(x0, x1), y - 11, Math.max(x0, x1), y - 9, p);
      }
      p.setShader(null);

      // The beat: up fast, a small second one, then rest. A ring of light leaves the logo with each.
      float turn = now % BEAT / BEAT, x = 960; y = 700;
      float beat = bump(turn, 0.08f, 0.09f) + 0.45f * bump(turn, 0.26f, 0.08f), grow = (0.8f + 0.2f * late) * (1 + 0.10f * beat);
      p.setStyle(Paint.Style.STROKE); p.setColor(0xFFFFFFFF);
      for (int i = 0; i < 2; i++) {
        float k = turn - 0.08f - i * 0.18f;
        if (k <= 0 || k > 0.75f) continue;
        k /= 0.75f;
        float out = 1 - (1 - k) * (1 - k);
        p.setStrokeWidth(5 - 4 * k); p.setAlpha(Math.round((i == 0 ? 130 : 70) * (1 - k) * (1 - k) * late));
        c.drawCircle(x, y, 78 + 120 * out, p);
      }
      p.setStyle(Paint.Style.FILL);
      p.setShader(new RadialGradient(x, y, 190, 0x66FFE9C8, 0x00FFE9C8, Shader.TileMode.CLAMP));
      p.setAlpha(Math.round((90 + 165 * Math.min(1, beat)) * late));
      c.drawCircle(x, y, 190, p);
      p.setShader(null);
      c.save(); c.scale(grow, grow, x, y);
      p.setColor(0xFFFFFFFF); p.setAlpha(Math.round(255 * late));
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(7); c.drawCircle(x, y, 76, p);
      p.setStyle(Paint.Style.FILL); c.drawCircle(x, y, 57, p);
      r.set(x - 40, y - 31, x + 40, y + 31); // the logo is white: painted dark on the white disc
      p.setColorFilter(new PorterDuffColorFilter(0xFF14151C, PorterDuff.Mode.SRC_IN));
      c.drawBitmap(logo, null, r, p);
      p.setColorFilter(null);
      c.restore();
      p.setAlpha(255);
      text(c, say("Nhấn nút bất kỳ để bắt đầu", "Press any button to start"), x, 890, 30, Typeface.DEFAULT, Math.round(200 * late) << 24 | 0xFFFFFF, Paint.Align.CENTER);
      if (now < LIVELY) postInvalidateOnAnimation(); // then still, should the screen be kept on
    }
    private float ease(float k) { k = 1 - Math.max(0, Math.min(1, k)); return 1 - k * k * k; }
    private float bump(float at, float mid, float wide) { float k = (at - mid) / wide; return (float) Math.exp(-k * k * 2.5f); }

    private void drawHome(Canvas c) {
      drawBar(c);
      if (tab == YOU) { drawYou(c); return; }
      for (int i = 0; i <= row.size(); i++) if (i != sel) drawTile(c, i);
      drawTile(c, sel);
      App a = current();
      short_(c, a == null ? say("Thư viện", "Library") : a.name, LEFT + BIG + 24, TOP + BIG - 13, 30, 0xFFFFFFFF, 900, Paint.Align.LEFT);
      text(c, a == null ? say("Thư viện", "Library") : a.name, LEFT, tall - 366, 56, light, 0xFFFFFFFF, Paint.Align.LEFT);
      if (a == null) { text(c, haveGames() ? say("Tất cả trò chơi và app trên máy.", "Every game and app on the Portal.") : say("Tất cả app trên máy. Chọn app nào hiện ở màn chính tại đây.", "Every app on the Portal. Choose here which ones the home screen shows."), LEFT, tall - 304, 30, Typeface.DEFAULT, 0xB3FFFFFF, Paint.Align.LEFT); return; }
      if (a.game != null) {
        text(c, about(a), LEFT, tall - 304, 30, Typeface.DEFAULT, 0xB3FFFFFF, Paint.Align.LEFT);
        score(c, a.game, LEFT + 470, tall - 224);
        Bitmap b = covers.big(a.game);
        if (b != null) { // the whole cover at the right
          float k = Math.min(520f / b.getWidth(), (tall - 490) / b.getHeight()), w = b.getWidth() * k, h = b.getHeight() * k, x = 1746 - w, y = 350 + (tall - 490 - h) / 2;
          float s = 1 - 0.46f * ease(film.shown()); // while the game plays behind it, smaller and down in the corner
          x += w * (1 - s); y += (h * (1 - s)) + (tall - 176 - (y + h)) * ease(film.shown()); w *= s; h *= s;
          r.set(x - 14 * s, y - 6, x + w + 14 * s, y + h + 24 * s); p.setColor(0x40000000); c.drawRoundRect(r, 34 * s, 34 * s, p);
          r.set(x, y, x + w, y + h); picture(c, b, 20 * s);
        }
      }
      openBox.set(LEFT, tall - 260, LEFT + 330, tall - 188);
      moreBox.set(LEFT + 348, tall - 260, LEFT + 420, tall - 188);
      p.setColor(0x2EFFFFFF);
      c.drawRoundRect(openBox, 36, 36, p); c.drawRoundRect(moreBox, 36, 36, p);
      text(c, a.game == null ? say("Mở", "Open") : a.game.here ? say("Chơi", "Play") : drive.state(a.key) != Drive.NO ? Math.round(drive.part() * 100) + "%" : say("Tải về", "Download"), openBox.centerX(), openBox.centerY() + 10, 29, medium, 0xFFFFFFFF, Paint.Align.CENTER);
      for (int i = -1; i < 2; i++) c.drawCircle(moreBox.centerX() + i * 10, moreBox.centerY(), 3, p);
      if (zone == HUB) { r.set(hubSel == 0 ? openBox : moreBox); ring(c, 36); }
    }

    private void drawTile(Canvas c, int i) {
      float d = i - pos, s = size(d), l = left(d), round = 25;
      if (l > 1920 || l + s < 0) return;
      r.set(l, TOP, l + s, TOP + s);
      if (i < row.size()) {
        picture(c, face(row.get(i)), round);
        away(c, row.get(i), l, TOP, s, round);
        if (row.get(i).game != null) marks(c, row.get(i), l + s - 20 * s / BIG, TOP + 20 * s / BIG, 0.8f * s / BIG);
        else if (row.get(i).pin != Long.MAX_VALUE) { // a pin in the corner
          float x = l + s - 22, y = TOP + 20;
          p.setColor(0xB3101425); c.drawCircle(x, y + 3, 15, p);
          p.setColor(0xFFFFFFFF); c.drawCircle(x, y - 1, 6, p); c.drawRect(x - 1.5f, y, x + 1.5f, y + 13, p);
        }
      }
      else { // the library: six squares
        p.setColor(0xB3101425); c.drawRoundRect(r, round, round, p);
        p.setColor(0xFFFFFFFF);
        float q = s * 0.13f, g = s * 0.05f, x = r.centerX() - q * 1.5f - g, y = r.centerY() - q * 1.5f - g;
        for (int n = 0; n < 9; n++) { float a = x + n % 3 * (q + g), b = y + n / 3 * (q + g); c.drawRoundRect(a, b, a + q, b + q, 3, 3, p); }
      }
      if (i == sel) {
        if (zone == ROW) { r.set(l, TOP, l + s, TOP + s); ring(c, round); }
      }
    }

    /** On a game that is not on the Portal: a cloud, or how much of it has come. */
    private void away(Canvas c, App a, float x, float y, float s, float round) {
      if (a.game == null || a.game.here) return;
      int st = drive.state(a.key);
      r.set(x, y, x + s, y + s); p.setColor(st == Drive.NO ? 0x40000010 : 0x8C000010); c.drawRoundRect(r, round, round, p);
      float k = s / 236, cx = x + s - 34 * k, cy = y + s - 34 * k;
      if (st == Drive.NO) { p.setColor(0xCC101425); c.drawCircle(cx, cy, 24 * k, p); cloud(c, cx, cy, 15 * k); return; }
      r.set(x + s / 2 - 42 * k, y + s / 2 - 42 * k, x + s / 2 + 42 * k, y + s / 2 + 42 * k); // a ring that fills
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(9 * k); p.setStrokeCap(Paint.Cap.ROUND);
      p.setColor(0x4DFFFFFF); c.drawArc(r, 0, 360, false, p);
      if (st == Drive.COMES) { p.setColor(0xFFFFFFFF); c.drawArc(r, -90, Math.max(3, 360 * drive.part()), false, p); }
      p.setStyle(Paint.Style.FILL);
      if (st == Drive.COMES && s > 120) text(c, Math.round(drive.part() * 100) + "%", x + s / 2, y + s / 2 + 9 * k, 26 * k, medium, 0xFFFFFFFF, Paint.Align.CENTER);
    }
    /** A small white cloud, w from its middle to its side. */
    private void cloud(Canvas c, float x, float y, float w) {
      p.setColor(0xFFFFFFFF);
      c.drawCircle(x - w * 0.52f, y + w * 0.18f, w * 0.46f, p); c.drawCircle(x + w * 0.02f, y - w * 0.18f, w * 0.58f, p); c.drawCircle(x + w * 0.58f, y + w * 0.22f, w * 0.42f, p);
      c.drawRoundRect(x - w * 0.55f, y + w * 0.1f, x + w * 0.6f, y + w * 0.64f, w * 0.27f, w * 0.27f, p);
    }
    /** What is known of a game, under its name. */
    private String about(App a) {
      Games.Game g = a.game;
      int st = g.here ? Drive.NO : drive.state(a.key);
      if (st == Drive.COMES && drive.all() > 0) return Games.size(drive.got()) + say(" trên ", " of ") + Games.size(drive.all());
      if (st != Drive.NO) return say("Đang chờ tải…", "Waiting to download…");
      String played = when(a);
      return (g.size > 0 ? Games.size(g.size) + "  ·  " : "") + played;
    }

    private void drawBar(Canvas c) {
      float x = 95;
      for (int i = 0; i < PANEL; i++) { // each tab as wide as its word
        String name = i == YOU ? say("Cho bạn", "For you") : i == PLAYED ? say("Trò chơi", "Games") : say("Ứng dụng", "Apps");
        text(c, name, x, 73, 36, tab == i ? medium : Typeface.DEFAULT, tab == i ? 0xFFFFFFFF : 0x80FFFFFF, Paint.Align.LEFT);
        float wide = p.measureText(name);
        bar[i].set(x - 24, 24, x + wide + 24, 100);
        x += wide + 76;
      }
      if (zone == BAR) { r.set(bar[barSel]); r.inset(6, 6); p.setColor(0x26FFFFFF); c.drawRoundRect(r, 32, 32, p); ring(c, 32); }
      // The quick panel: two sliders.
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(0xFFFFFFFF);
      x = bar[PANEL].centerX();
      c.drawLine(x - 18, 53, x + 18, 53, p); c.drawLine(x - 18, 71, x + 18, 71, p);
      p.setStyle(Paint.Style.FILL); c.drawCircle(x + 7, 53, 7, p); c.drawCircle(x - 7, 71, 7, p);
      if (updater.waiting() != null) { p.setColor(0xFFFF4D4D); c.drawCircle(x + 24, 44, 8, p); } // a newer launcher waits in there
      // Wi-Fi: three arcs over a dot, faint without a network.
      p.setStyle(Paint.Style.STROKE); p.setColor(online() ? 0xFFFFFFFF : 0x55FFFFFF);
      p.setTypeface(light); p.setTextSize(37);
      float end = 1838 - p.measureText(clock()) - 44; // the battery ends here
      p.setTypeface(Typeface.DEFAULT); p.setTextSize(27);
      x = end - 56 - p.measureText(battery + "%") - 40;
      float y = 73;
      for (int i = 1; i <= 3; i++) { r.set(x - i * 7, y - i * 7, x + i * 7, y + i * 7); c.drawArc(r, 225, 90, false, p); }
      p.setStyle(Paint.Style.FILL); c.drawCircle(x, y - 1, 3, p);
      // Settings: a ring with eight teeth.
      p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.BUTT); p.setColor(0xFFFFFFFF); p.setStrokeWidth(8);
      x = bar[GEAR].centerX(); y = 62;
      if (!bar[GEAR].isEmpty()) c.drawCircle(x, y, 10, p);
      for (int i = 0; i < 8 && !bar[GEAR].isEmpty(); i++) {
        float a = (float) Math.cos(Math.PI * i / 4), b = (float) Math.sin(Math.PI * i / 4);
        c.drawLine(x + 11 * a, y + 11 * b, x + 18 * a, y + 18 * b, p);
      }
      p.setStyle(Paint.Style.FILL);
      r.set(1238, 38, 1286, 86); picture(c, avatar, 24);
      p.setColor(0xFF43C463); c.drawCircle(1278, 80, 7, p);
      // Screen off: the power sign.
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(0xFFFFFFFF);
      x = bar[POWER].centerX(); r.set(x - 16, 48, x + 16, 80);
      if (!bar[POWER].isEmpty()) { c.drawArc(r, -55, 290, false, p); c.drawLine(x, 44, x, 62, p); }
      p.setStyle(Paint.Style.FILL);
      if (battery >= 0) battery(c, end);
      text(c, clock(), 1838, 74, 37, light, 0xFFFFFFFF, Paint.Align.RIGHT);
    }

    /** The percent and a battery filled to it, ending at x. */
    private void battery(Canvas c, float x) {
      p.setColor(0xFFFFFFFF); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3);
      r.set(x - 46, 50, x - 5, 73); c.drawRoundRect(r, 6, 6, p);
      p.setStyle(Paint.Style.FILL); c.drawRect(x - 2, 57, x + 2, 66, p);
      p.setColor(charging ? 0xFF5FE08A : battery <= 15 ? 0xFFFF6B5E : 0xFFFFFFFF);
      c.drawRoundRect(x - 41, 55, x - 41 + 31 * battery / 100f, 68, 2, 2, p);
      text(c, battery + "%", x - 56, 72, 27, Typeface.DEFAULT, 0xFFFFFFFF, Paint.Align.RIGHT);
    }

    /** Words over as many lines as are allowed; returns where the last one is. */
    private float lines(Canvas c, String s, float x, float y, float size, Typeface f, int color, float wide, int most, float step) {
      p.setTypeface(f); p.setTextSize(size);
      String[] w = s.split(" ");
      String l = "";
      int n = 1;
      for (int i = 0; i < w.length; i++) {
        String more = l.isEmpty() ? w[i] : l + " " + w[i];
        if (p.measureText(more) <= wide || l.isEmpty()) { l = more; continue; }
        if (n == most) { while (!l.isEmpty() && p.measureText(l + "…") > wide) l = l.substring(0, l.length() - 1); l += "…"; break; }
        text(c, l, x, y, size, f, color, Paint.Align.LEFT); y += step; n++; l = w[i];
      }
      text(c, l, x, y, size, f, color, Paint.Align.LEFT);
      return y;
    }
    private void drawLibrary(Canvas c) {
      // the tabs, with the way back in front
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(0xFFFFFFFF);
      c.drawLine(62, 48, 48, 62, p); c.drawLine(48, 62, 62, 76, p); p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.BUTT);
      float x = GX + 4;
      while (tabBox.size() < tabs.size()) tabBox.add(new RectF());
      for (int i = 0; i < tabs.size(); i++) {
        boolean on = tabs.get(i).equals(inTab);
        String s = tabName(tabs.get(i));
        p.setTypeface(on ? medium : Typeface.DEFAULT); p.setTextSize(35);
        float w = p.measureText(s) + 54;
        tabBox.get(i).set(x - 22, 26, x + w + 22, 98);
        if (on && libZone == TABS) { r.set(tabBox.get(i)); r.inset(4, 6); p.setColor(0x26FFFFFF); c.drawRoundRect(r, 30, 30, p); ring(c, 30); }
        Signs.console(c, p, tabs.get(i), x + 20, 62, 42, on ? 0xFFFFFFFF : 0x80FFFFFF);
        text(c, s, x + 54, 74, 35, on ? medium : Typeface.DEFAULT, on ? 0xFFFFFFFF : 0x80FFFFFF, Paint.Align.LEFT);
        if (on && libZone != TABS) { p.setColor(0xFFFFFFFF); c.drawRoundRect(x, 90, x + w, 94, 2, 2, p); }
        x += w + 54;
      }
      text(c, clock(), 1838, 74, 37, light, 0xFFFFFFFF, Paint.Align.RIGHT);
      // the chips, and what there is at the right of them
      int[] ch = chips();
      x = GX;
      while (chipBox.size() < ch.length) chipBox.add(new RectF());
      for (int i = 0; i < ch.length; i++) {
        String s = chipText(ch[i]);
        boolean sync = ch[i] == LOOK;
        p.setTypeface(medium); p.setTextSize(27);
        float w = p.measureText(s) + (sync ? 100 : 56);
        RectF b = chipBox.get(i);
        b.set(x, 126, x + w, 186);
        p.setColor(sync ? 0xFF2F6BFF : 0x2EFFFFFF); if (sync && drive.checking()) p.setColor(0x662F6BFF);
        c.drawRoundRect(b, 30, 30, p);
        if (sync) Signs.draw(c, p, Quick.SYNC, x + 42, b.centerY(), 34);
        text(c, s, x + (sync ? 72 : 28), b.centerY() + 10, 27, medium, 0xFFFFFFFF, Paint.Align.LEFT);
        if (libZone == CHIPS && i == chip) { r.set(b); ring(c, 30); }
        x += w + 20;
      }
      boolean only = inTab.equals("apps");
      String s = only ? all.size() + say(" app", all.size() == 1 ? " app" : " apps") : many + (many == 1 ? say(" trò chơi", " game") : say(" trò chơi", " games")) + (near == many ? "" : say(", trong máy có ", ", ") + near + say("", " on this Portal"));
      text(c, s + "   ·   " + say("còn trống ", "") + Games.size(free) + say("", " free"), 1838, 166, 26, Typeface.DEFAULT, 0xA6FFFFFF, Paint.Align.RIGHT);
      // the tiles
      c.save(); c.clipRect(0, GTOP, DX - 24, tall - FOOT);
      for (int i = 0; i < all.size(); i++) {
        App a = all.get(i);
        float y = GY + i / COLS * GH - scroll; x = GX + i % COLS * GW;
        if (y > tall || y + GH < GTOP) continue;
        boolean on = i == libSel && libZone == GRID;
        r.set(x, y, x + GS, y + GS); picture(c, face(a), 26);
        away(c, a, x, y, GS, 26);
        marks(c, a, x + GS - 26, y + 26, 1);
        if (on) { r.set(x, y, x + GS, y + GS); ring(c, 26); }
        float room = a.game != null ? GS - 4 : GS - 34;
        short_(c, a.name, x + 2, y + GS + 38, 26, on ? 0xFFFFFFFF : 0xCCFFFFFF, room, Paint.Align.LEFT);
        if (a.game != null && inTab.equals("all")) { Signs.console(c, p, a.game.sys.id, x + 15, y + GS + 61, 25, 0x99FFFFFF); text(c, a.game.size > 0 ? Games.size(a.game.size) : "", x + 38, y + GS + 69, 21, Typeface.DEFAULT, 0x80FFFFFF, Paint.Align.LEFT); }
        else if (a.game != null) text(c, a.game.size > 0 ? Games.size(a.game.size) : "", x + 2, y + GS + 69, 21, Typeface.DEFAULT, 0x80FFFFFF, Paint.Align.LEFT);
        else if (a.place != HIDDEN) { // a small house: on the home screen
          p.setColor(0xCCFFFFFF); float hx = x + GS - 14, hy = y + GS + 30;
          path.rewind(); path.moveTo(hx - 13, hy); path.lineTo(hx, hy - 12); path.lineTo(hx + 13, hy); path.lineTo(hx + 8, hy); path.lineTo(hx + 8, hy + 11); path.lineTo(hx - 8, hy + 11); path.lineTo(hx - 8, hy); path.close();
          c.drawPath(path, p);
        }
      }
      c.restore();
      if (all.isEmpty()) {
        text(c, show == 1 ? say("Chưa có trò chơi nào trong máy", "No games on this Portal yet") : show == 2 ? say("Mọi trò chơi đều đã ở trong máy", "Every game is already on this Portal") : show == 3 ? say("Chưa có trò chơi yêu thích", "No favorites yet") : show == 4 ? say("Chưa có trò chơi để chơi sau", "Nothing saved for later yet") : say("Chưa có gì ở đây", "Nothing here yet"), GX, 330, 40, light, 0xFFFFFFFF, Paint.Align.LEFT);
        text(c, say("Đổi mục Hiện ở trên để xem trò chơi khác.", "Change Show above to see the others."), GX, 384, 28, Typeface.DEFAULT, 0xA6FFFFFF, Paint.Align.LEFT);
      }
      else if (end() > 0) { // how far down
        float high = tall - FOOT - GTOP - 30, part = high * high / (high + end()), at = GTOP + 14 + (high - part) * scroll / end();
        p.setColor(0x1FFFFFFF); c.drawRoundRect(DX - 42, GTOP + 14, DX - 37, GTOP + 14 + high, 3, 3, p); p.setColor(0x99FFFFFF); c.drawRoundRect(DX - 42, at, DX - 37, at + part, 3, 3, p);
      }
      App a = current();
      goBox.setEmpty();
      if (a != null) drawPicked(c, a);
      drawFoot(c, a);
    }
    // The page for the player: the game played last, how much was played, the favorites and what is kept for later.
    private static final float YX = 96, YT = 124, YH = 388, YR = 168, YG = 18, Y1 = 590, Y2 = 850; // the cards; a tile and its gap; the two rows
    private final List<App> loved = new ArrayList<>(), wished = new ArrayList<>();
    private App last, most;
    private int youRow, youCol, youDrag;
    private final float[] youOff = new float[3];
    private long[] week = new long[7];
    private long ever;
    private App at(List<App> l, int i) { return i >= 0 && i < l.size() ? l.get(i) : null; }
    private int youCount(int q) { return q == 0 ? 1 : q == 1 ? loved.size() + 1 : Math.max(1, wished.size()); } // the library is after the favorites
    private void fillYou() {
      loved.clear(); wished.clear(); last = most = null;
      for (App a : apps) {
        if (a.game == null) continue;
        if (a.pin != Long.MAX_VALUE) loved.add(a);
        if (later.contains(a.key)) wished.add(a);
        if (a.used > 0 && (last == null || a.used > last.used)) last = a;
        if (times.of(a.key) > 0 && (most == null || times.of(a.key) > times.of(most.key))) most = a;
      }
      wished.sort((a, b) -> Long.compare(later.getLong(b.key, 0), later.getLong(a.key, 0)));
      week = times.week(); ever = times.all();
      if (youRow == 2 && wished.isEmpty()) youRow = 1;
      youCol = (int) clamp(youCol, youCount(youRow));
    }
    private int youAt(float y) { return y >= Y1 - 40 && y < Y1 + YR + 20 ? 1 : y >= Y2 - 40 && y < Y2 + YR + 20 ? 2 : y >= YT && y < YT + YH ? 0 : -1; }
    private boolean youPick(float x, float y) {
      int q = youAt(y);
      if (q < 0 || q == 2 && wished.isEmpty()) return false;
      int i = q == 0 ? 0 : (int) Math.floor((x - YX + youOff[q]) / (YR + YG));
      if (q == 0 && x > 1060 || i < 0 || i >= youCount(q)) return false;
      youRow = q; youCol = i; zone = ROW;
      changed();
      return true;
    }
    private void youTap(float x, float y) { int q = youRow, i = youCol; if (youPick(x, y)) { if (youRow == q && youCol == i || youRow == 1 && youCol == loved.size()) press(); else feel.play(Feel.MOVE); } }
    private void drawYou(Canvas c) {
      // the game played last
      r.set(YX, YT, 1060, YT + YH); p.setColor(0x59060814); c.drawRoundRect(r, 32, 32, p);
      if (youRow == 0 && zone == ROW) { r.set(YX, YT, 1060, YT + YH); ring(c, 32); }
      if (last == null) {
        text(c, say("Chào bạn", "Welcome"), YX + 48, YT + 150, 56, light, 0xFFFFFFFF, Paint.Align.LEFT);
        text(c, say("Bấm để chọn trò chơi trong Thư viện.", "Press to pick a game in the library."), YX + 48, YT + 210, 29, Typeface.DEFAULT, 0xB3FFFFFF, Paint.Align.LEFT);
      } else {
        Bitmap b = covers.big(last.game);
        if (b == null) b = face(last);
        float k = Math.min(320f / b.getWidth(), 316f / b.getHeight()), w = b.getWidth() * k, h = b.getHeight() * k, x = YX + 36, y = YT + (YH - h) / 2;
        r.set(x, y, x + w, y + h); picture(c, b, 20);
        away(c, last, x, y, Math.min(w, h), 20);
        x += w + 40;
        float wide = 1060 - 36 - x;
        text(c, say("CHƠI GẦN ĐÂY NHẤT", "LAST PLAYED"), x, YT + 66, 22, medium, 0x99FFFFFF, Paint.Align.LEFT);
        y = lines(c, last.name, x, YT + 122, 44, medium, 0xFFFFFFFF, wide, 2, 52);
        long t = times.of(last.key);
        short_(c, drive.state(last.key) != Drive.NO ? about(last) : when(last) + (t > 0 ? "  ·  " + Times.words(t) + say("", " in all") : ""), x, y + 44, 27, 0xB3FFFFFF, wide, Paint.Align.LEFT);
        if (y < YT + 150) score(c, last.game, x, y + 104);
        float top = YT + YH - 36 - 66;
        p.setColor(0xFFFFFFFF); c.drawRoundRect(x, top, x + 250, top + 66, 33, 33, p);
        text(c, last.game.here ? say("Chơi tiếp", "Continue") : drive.state(last.key) != Drive.NO ? Math.round(drive.part() * 100) + "%" : say("Tải về", "Download"), x + 125, top + 43, 28, medium, 0xFF11131C, Paint.Align.CENTER);
      }
      // how much was played
      r.set(1084, YT, 1824, YT + YH); p.setColor(0x59060814); c.drawRoundRect(r, 32, 32, p);
      long sum = 0, high = 0;
      for (long d : week) { sum += d; high = Math.max(high, d); }
      text(c, say("7 NGÀY QUA", "LAST 7 DAYS"), 1124, YT + 66, 22, medium, 0x99FFFFFF, Paint.Align.LEFT);
      text(c, sum == 0 ? say("Chưa chơi gì", "Nothing played yet") : sum < 60_000 ? say("Dưới 1 phút", "Under a minute") : Times.words(sum), 1124, YT + 122, 44, medium, 0xFFFFFFFF, Paint.Align.LEFT);
      Calendar day = Calendar.getInstance(); day.add(Calendar.DATE, -6);
      for (int i = 0; i < 7; i++) {
        float x = 1124 + i * 52, floor = YT + YH - 76, tallest = 128, h = high == 0 ? 0 : tallest * week[i] / high;
        p.setColor(0x26FFFFFF); c.drawRoundRect(x, floor - tallest, x + 32, floor, 10, 10, p);
        if (week[i] > 0) { p.setColor(i == 6 ? 0xFFFFFFFF : 0xFF8FB0FF); c.drawRoundRect(x, floor - Math.max(12, h), x + 32, floor, 10, 10, p); }
        text(c, new java.text.SimpleDateFormat("EEEEE", vi() ? new Locale("vi") : Locale.ENGLISH).format(day.getTime()), x + 16, floor + 34, 21, i == 6 ? medium : Typeface.DEFAULT, i == 6 ? 0xFFFFFFFF : 0x99FFFFFF, Paint.Align.CENTER);
        day.add(Calendar.DATE, 1);
      }
      if (most != null) {
        float x = 1524;
        text(c, say("CHƠI NHIỀU NHẤT", "MOST PLAYED"), x, YT + 66, 22, medium, 0x99FFFFFF, Paint.Align.LEFT);
        r.set(x, YT + 88, x + 130, YT + 218); picture(c, face(most), 16);
        float y = lines(c, most.name, x, YT + 256, 25, medium, 0xFFFFFFFF, 264, 2, 30);
        text(c, Times.words(times.of(most.key)), x, y + 32, 23, Typeface.DEFAULT, 0xB3FFFFFF, Paint.Align.LEFT);
        text(c, say("Tất cả: ", "All games: ") + Times.words(ever), x, YT + YH - 42, 21, Typeface.DEFAULT, 0x80FFFFFF, Paint.Align.LEFT);
      }
      youLine(c, 1, loved, Y1, say("Yêu thích", "Favorites"), say("Bấm △ trên một trò chơi trong Thư viện để thêm vào đây.", "Press △ on a game in the library to add it here."));
      youLine(c, 2, wished, Y2, say("Chơi sau", "Play later"), say("Bấm Options trên một trò chơi, rồi chọn Để chơi sau.", "Press Options on a game, then choose Play later."));
    }
    private void youLine(Canvas c, int q, List<App> l, float y, String name, String empty) {
      text(c, name, YX + 2, y - 22, 30, medium, 0xFFFFFFFF, Paint.Align.LEFT);
      boolean here = youRow == q && zone == ROW;
      App on = here ? current() : null;
      if (here) { p.setTypeface(medium); p.setTextSize(30); float w = p.measureText(name); short_(c, on != null ? on.name : q == 1 ? say("Thư viện", "Library") : "", YX + w + 30, y - 22, 27, 0xB3FFFFFF, 900, Paint.Align.LEFT); }
      int n = l.size() + (q == 1 ? 1 : 0);
      float full = Math.max(0, n * (YR + YG) - YG - 1728), want = here ? Math.max(0, Math.min(full, youCol * (YR + YG) - 1728 / 2f + YR / 2)) : Math.min(full, youOff[q]);
      if (youDrag != q && Math.abs(want - youOff[q]) > 0.5f) { youOff[q] += (want - youOff[q]) * 0.25f; postInvalidateOnAnimation(); } else if (youDrag == q) youOff[q] = Math.min(full, youOff[q]);
      for (int i = 0; i < n; i++) {
        float x = YX + i * (YR + YG) - youOff[q];
        if (x > 1920 || x + YR < 0) continue;
        r.set(x, y, x + YR, y + YR);
        if (i < l.size()) { picture(c, face(l.get(i)), 24); away(c, l.get(i), x, y, YR, 24); }
        else { // the library
          p.setColor(0xB3101425); c.drawRoundRect(r, 24, 24, p); p.setColor(0xFFFFFFFF);
          float a = YR * 0.13f, g = YR * 0.05f, px = x + YR / 2 - a * 1.5f - g, py = y + YR / 2 - a * 1.5f - g;
          for (int m = 0; m < 9; m++) { float ax = px + m % 3 * (a + g), ay = py + m / 3 * (a + g); c.drawRoundRect(ax, ay, ax + a, ay + a, 3, 3, p); }
        }
        if (here && i == youCol) { r.set(x, y, x + YR, y + YR); ring(c, 24); }
      }
      if (l.isEmpty()) text(c, empty, YX + (q == 1 ? YR + YG + 20 : 2), y + (q == 1 ? YR / 2 + 10 : 34), 27, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT);
    }
    private String when(App a) { return a.used == 0 ? say("Chưa chơi", "Not played yet") : say("Chơi ", "Played ") + android.text.format.DateUtils.getRelativeTimeSpanString(a.used, System.currentTimeMillis(), android.text.format.DateUtils.DAY_IN_MILLIS).toString().toLowerCase(Locale.getDefault()); }
    /** A heart on a favorite, a clock on what is for later. */
    private void marks(Canvas c, App a, float x, float y, float k) {
      if (a.pin != Long.MAX_VALUE && a.game != null) {
        p.setColor(0xCC101425); c.drawCircle(x, y, 19 * k, p);
        float s = 9.5f * k;
        path.rewind(); path.moveTo(x, y + s); path.cubicTo(x - 2.1f * s, y - 0.4f * s, x - 0.9f * s, y - 1.5f * s, x, y - 0.45f * s); path.cubicTo(x + 0.9f * s, y - 1.5f * s, x + 2.1f * s, y - 0.4f * s, x, y + s); path.close();
        p.setColor(0xFFFF5C7A); c.drawPath(path, p);
        x -= 44 * k;
      } else if (a.pin != Long.MAX_VALUE) { pinned(c, x, y - 3); return; }
      if (a.game != null && later.contains(a.key)) {
        p.setColor(0xCC101425); c.drawCircle(x, y, 19 * k, p);
        p.setColor(0xFFFFFFFF); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.6f * k); c.drawCircle(x, y, 9.5f * k, p); c.drawLine(x, y, x, y - 6 * k, p); c.drawLine(x, y, x + 4.4f * k, y + 2 * k, p); p.setStyle(Paint.Style.FILL);
      }
    }
    /** What others think of a game: the critics' number in a ring that fills with it, and the players' stars. False when nothing is known. */
    private boolean score(Canvas c, Games.Game g, float x, float y) {
      if (!ratings.on()) return false;
      Ratings.Score s = ratings.of(g);
      if (s == null) return false;
      if (s.none()) { text(c, say("Chưa có đánh giá", "No ratings found"), x, y + 9, 25, Typeface.DEFAULT, 0x80FFFFFF, Paint.Align.LEFT); return true; }
      if (s.critics >= 0) {
        int color = s.critics >= 75 ? 0xFF5FD068 : s.critics >= 50 ? 0xFFFFC14D : 0xFFFF6B5E; // as Metacritic paints them
        r.set(x + 3, y - 35, x + 73, y + 35);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(7); p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0x33FFFFFF); c.drawArc(r, 135, 270, false, p);
        p.setColor(color); c.drawArc(r, 135, 270 * s.critics / 100f, false, p);
        p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.BUTT);
        text(c, String.valueOf(s.critics), x + 38, y + 10, 29, medium, 0xFFFFFFFF, Paint.Align.CENTER);
        text(c, "META", x + 38, y + 36, 14, medium, 0xB3FFFFFF, Paint.Align.CENTER);
        x += 98;
      }
      if (s.votes > 0) {
        for (int i = 0; i < 5; i++) star(c, x + 17 + i * 37, y - 12, 16, Math.max(0, Math.min(1, s.stars - i)));
        text(c, String.format(Locale.ROOT, "%.1f", s.stars), x + 196, y - 2, 27, medium, 0xFFFFFFFF, Paint.Align.LEFT);
        text(c, (s.votes >= 1000 ? String.format(Locale.ROOT, "%.1fk", s.votes / 1000f) : s.votes) + (s.other ? say(" trên máy khác  ·  RAWG", " on other consoles  ·  RAWG") : say(" người chơi  ·  RAWG", s.votes == 1 ? " player  ·  RAWG" : " players  ·  RAWG")), x + 2, y + 31, 22, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT);
      } else text(c, s.other ? say("Trên máy khác  ·  RAWG", "On other consoles  ·  RAWG") : "Metacritic  ·  RAWG", x, y + 9, 24, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT);
      return true;
    }
    private void star(Canvas c, float x, float y, float big, float full) {
      path.rewind();
      for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + i * Math.PI / 5; float d = i % 2 == 0 ? big : big * 0.44f, px = x + d * (float) Math.cos(a), py = y + d * (float) Math.sin(a); if (i == 0) path.moveTo(px, py); else path.lineTo(px, py); }
      path.close();
      p.setColor(0x40FFFFFF); c.drawPath(path, p);
      if (full <= 0) return;
      c.save(); c.clipRect(x - big, y - big, x - big + 2 * big * full, y + big); p.setColor(0xFFFFC83D); c.drawPath(path, p); c.restore();
    }
    private void pinned(Canvas c, float x, float y) {
      p.setColor(0xB3101425); c.drawCircle(x, y + 3, 16, p);
      p.setColor(0xFFFFFFFF); c.drawCircle(x, y - 1, 6, p); c.drawRect(x - 1.5f, y, x + 1.5f, y + 13, p);
    }
    /** What is known of the picked one, at the right: its whole cover, where it is, when it was played, and the button. */
    private void drawPicked(Canvas c, App a) {
      float y = GY;
      Bitmap b = a.game != null ? covers.big(a.game) : null;
      if (b == null) b = face(a);
      float k = Math.min(DW / b.getWidth(), 400f / b.getHeight()), w = b.getWidth() * k, h = b.getHeight() * k;
      if (a.game == null) { w = h = 260; }
      if (film.shown() > 0) { // the words stay readable over the game
        int dark = Math.round(0xB8 * film.shown()) << 24 | 8;
        p.setShader(new RadialGradient(DX + 190, y + h + 130, 470, new int[] {dark, dark, 8}, new float[] {0, 0.45f, 1}, Shader.TileMode.CLAMP)); c.drawRect(DX - 300, y, 1920, tall, p); p.setShader(null);
      }
      r.set(DX - 10, y - 4, DX + w + 10, y + h + 18); p.setColor(0x40000000); c.drawRoundRect(r, 30, 30, p);
      r.set(DX, y, DX + w, y + h); picture(c, b, 20);
      y = lines(c, a.name, DX, y + h + 62, 36, medium, 0xFFFFFFFF, DW, 2, 44);
      if (a.game == null) { text(c, a.place == HIDDEN ? say("Chỉ trong Thư viện", "Only in the library") : say("Đang hiện ở màn chính", "On the home screen"), DX, y + 44, 26, Typeface.DEFAULT, 0xB3FFFFFF, Paint.Align.LEFT); y += 44; }
      else {
        Games.Game g = a.game;
        short_(c, about(a), DX, y + 44, 27, 0xB3FFFFFF, DW, Paint.Align.LEFT);
        y += 44;
        if (score(c, a.game, DX, y + 62)) y += 96;
      }
      float top = Math.min(y + 30, tall - FOOT - 86);
      goBox.set(DX, top, DX + 300, top + 68);
      p.setColor(0xFFFFFFFF); c.drawRoundRect(goBox, 34, 34, p);
      int st = a.game == null ? Drive.NO : drive.state(a.key);
      text(c, a.game == null ? say("Mở", "Open") : a.game.here ? say("Chơi", "Play") : st != Drive.NO ? Math.round(drive.part() * 100) + "%" : say("Tải về", "Download"), goBox.centerX(), goBox.centerY() + 10, 29, medium, 0xFF11131C, Paint.Align.CENTER);
    }
    /** What the buttons do, along the bottom. */
    private void drawFoot(Canvas c, App a) {
      float y = tall - FOOT;
      p.setShader(new LinearGradient(0, y - 40, 0, y + 10, 0, 0x99000008, Shader.TileMode.CLAMP)); c.drawRect(0, y - 40, 1920, tall, p); p.setShader(null);
      y = tall - 32;
      float x = GX;
      if (tabs.size() > 1) x = hint(c, x, y, 4, say("Đổi máy", "Console"));
      if (a != null && libZone == GRID) {
        x = hint(c, x, y, 0, a.game == null ? say("Mở", "Open") : a.game.here ? say("Chơi", "Play") : say("Tải về", "Download"));
        x = hint(c, x, y, 2, say("Tùy chọn", "Options"));
      } else x = hint(c, x, y, 0, say("Chọn", "Select"));
      if (a != null && a.game != null && libZone == GRID) x = hint(c, x, y, 5, a.pin == Long.MAX_VALUE ? say("Yêu thích", "Favorite") : say("Bỏ yêu thích", "Unfavorite"));
      if (drive.linked()) x = hint(c, x, y, 1, say("Đồng bộ Drive", "Sync Drive"));
      hint(c, x, y, 3, say("Quay lại", "Back"));
    }
    private float hint(Canvas c, float x, float y, int sign, String s) {
      float w = sign == 4 ? 92 : 36;
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.5f); p.setColor(0xE6FFFFFF);
      float m = x + 18;
      if (sign == 4) { for (int i = 0; i < 2; i++) { r.set(x + i * 48, y - 16, x + 42 + i * 48, y + 16); c.drawRoundRect(r, 9, 9, p); } p.setStyle(Paint.Style.FILL); text(c, "L1", x + 21, y + 8, 21, medium, 0xFFFFFFFF, Paint.Align.CENTER); text(c, "R1", x + 69, y + 8, 21, medium, 0xFFFFFFFF, Paint.Align.CENTER); }
      else if (sign == 2) { for (int i = -1; i < 2; i++) c.drawLine(m - 9, y + i * 7, m + 9, y + i * 7, p); }
      else {
        c.drawCircle(m, y, 17, p);
        if (sign == 0) { c.drawLine(m - 7, y - 7, m + 7, y + 7, p); c.drawLine(m + 7, y - 7, m - 7, y + 7, p); }
        else if (sign == 1) c.drawRect(m - 7, y - 7, m + 7, y + 7, p);
        else if (sign == 5) { path.rewind(); path.moveTo(m, y - 9); path.lineTo(m + 9, y + 6); path.lineTo(m - 9, y + 6); path.close(); c.drawPath(path, p); }
        else c.drawCircle(m, y, 8, p);
      }
      p.setStyle(Paint.Style.FILL);
      text(c, s, x + w + 12, y + 9, 26, Typeface.DEFAULT, 0xCCFFFFFF, Paint.Align.LEFT);
      return x + w + 12 + p.measureText(s) + 44;
    }

    private void drawMenu(Canvas c) {
      p.setColor(0x99000000); c.drawRect(0, 0, 1920, tall, p);
      float half = items().length * 44;
      r.set(620, tall / 2 - half - 70, 1300, tall / 2 + half + 62); p.setColor(0xF21F2230); c.drawRoundRect(r, 28, 28, p);
      short_(c, menu.name, 680, tall / 2 - half + 4, 36, 0xFFFFFFFF, 560, Paint.Align.LEFT);
      String[] t = items();
      for (int i = 0; i < t.length; i++) {
        menuBox(i);
        float y = r.centerY();
        if (i == menuSel) { r.inset(6, 6); p.setColor(0x24FFFFFF); c.drawRoundRect(r, 16, 16, p); ring(c, 16); }
        text(c, t[i], 680, y + 11, 31, Typeface.DEFAULT, 0xFFFFFFFF, Paint.Align.LEFT);
      }
    }

    /** The console's thin waves and a few specks, drawn once into a picture. */
    private Bitmap waves() {
      Bitmap b = Bitmap.createBitmap(1440, 810, Bitmap.Config.ALPHA_8);
      Canvas c = new Canvas(b);
      c.scale(0.75f, 0.75f);
      Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(1.3f);
      Path w = new Path();
      for (int band = 0; band < 2; band++) for (int n = 0; n < 22; n++) {
        float t = n / 21f;
        w.rewind();
        for (int x = 0; x <= 1920; x += 24) {
          float k = x / 1920f, y = band == 0 ? 785 - 220 * (float) Math.sin(k * 2.6 - 0.35) * (1 - t * 0.72f) - 30 * k
              : 850 - 120 * (float) Math.sin(k * 2.2 - 0.5) * (1 - t * 0.6f) + 26 * (float) Math.sin(k * 7);
          if (x == 0) w.moveTo(x, y); else w.lineTo(x, y);
        }
        q.setAlpha(Math.round((band == 0 ? 14 : 9) + 40 * t * t * t));
        c.drawPath(w, q);
      }
      specks(c, new Random(5), 70, 3, 0, 1080, 150);
      return b;
    }
    /** The welcome screen's warm lights along the bottom. */
    private Bitmap dust() {
      Bitmap b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888); // soft lights: half size is enough
      Canvas c = new Canvas(b);
      c.scale(0.5f, 0.5f);
      Paint q = new Paint();
      q.setShader(new LinearGradient(0, 0, 620, 700, 0x5CE8D2C0, 0, Shader.TileMode.CLAMP));
      c.drawPaint(q);
      specks(c, new Random(11), 60, 3, 0, 1080, 170);
      Random g = new Random(3);
      q = new Paint(Paint.ANTI_ALIAS_FLAG);
      for (int i = 0; i < 90; i++) {
        float x = g.nextFloat() * 1920, y = 1080 - (float) Math.abs(g.nextGaussian()) * 170 - 20, s = 3 + g.nextFloat() * g.nextFloat() * 17;
        int col = Color.HSVToColor(40 + g.nextInt(150), new float[] {28 + g.nextFloat() * 14, 0.45f, 1});
        q.setShader(new RadialGradient(x, y, s, new int[] {col, col, col & 0xFFFFFF}, new float[] {0, 0.6f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, s, q);
      }
      return b;
    }
    private void specks(Canvas c, Random g, int n, float big, float from, float to, int most) {
      Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); q.setColor(0xFFFFFFFF);
      for (int i = 0; i < n; i++) { q.setAlpha(20 + g.nextInt(most)); c.drawCircle(g.nextFloat() * 1920, from + g.nextFloat() * (to - from), 0.8f + g.nextFloat() * big, q); }
    }
  }
}
