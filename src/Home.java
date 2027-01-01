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
 *  of covers and one of apps, and a welcome screen when the Portal wakes on it. The background drifts slowly in the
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
  private Notes notes;
  private Hacks hacks;
  static Welcome welcome; // also what Wake shows, over a game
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
      else if (Intent.ACTION_TIME_TICK.equals(i.getAction()) && front && online()) drive.look(600_000, false); // every ten minutes, while the home screen is looked at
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
    notes = new Notes(this);
    IntentFilter sleep = new IntentFilter(Intent.ACTION_SCREEN_OFF); sleep.addAction(Intent.ACTION_SCREEN_ON);
    getApplicationContext().registerReceiver(asleep, sleep);
    launcher = getSystemService(LauncherApps.class);
    feel = new Feel(this);
    quick = new Quick(this, feel);
    walls = new Walls(this);
    drive = new Drive(this, fromDrive);
    hacks = new Hacks(this);
    covers = new Covers(this, drive::picture, hacks, () -> shelf.pictures());
    welcome = new Welcome(this, covers, new Silk());
    shelf = new Shelf(this);
    ratings = new Ratings(this, drive::ratings, hacks, () -> shelf.invalidate(), () -> shelf.refresh());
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
    @Override public void onReceive(Context c, Intent i) {
      if (!Intent.ACTION_SCREEN_OFF.equals(i.getAction())) { times.wake(); return; }
      boolean in = times.playing() && !front && (Hold.front == null || Games.player(Hold.front));
      times.rest();
      remember();
      if (in && welcome.game() != null) Wake.over(Home.this); // the game is what the Portal wakes up to
    }
  };

  @Override protected void onDestroy() { getApplicationContext().unregisterReceiver(asleep); launcher.unregisterCallback(changes); feel.close(); welcome = null; super.onDestroy(); }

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
  /** The game played last is what the welcome screen shows, as long as it is on the Portal. */
  private void remember() {
    App last = null;
    for (App a : games) if (a.game != null && a.game.here && used.getLong(a.key, 0) > (last == null ? 0 : used.getLong(last.key, 0))) last = a;
    if (last == null) { welcome.game(null, null, null); return; }
    String day = android.text.format.DateUtils.getRelativeTimeSpanString(used.getLong(last.key, 0), System.currentTimeMillis(), android.text.format.DateUtils.DAY_IN_MILLIS).toString();
    long t = times.of(last.key);
    welcome.game(last.game, last.name, day.substring(0, 1).toUpperCase(Locale.getDefault()) + day.substring(1) + (t < 60_000 ? "" : say("  ·  đã chơi ", "  ·  ") + Times.words(t) + say("", " played")));
  }
  /** Asks Android to open its lock screen; one with a PIN asks for it first and the welcome screen stays until then. on: and on with the game. */
  private void unlock(boolean on) {
    KeyguardManager k = getSystemService(KeyguardManager.class);
    if (!k.isKeyguardLocked()) { unlocked(on); return; }
    k.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
      @Override public void onDismissSucceeded() { unlocked(on); }
    });
  }
  private void unlocked(boolean on) {
    Games.Game g = welcome.game();
    feel.play(Feel.PRESS); setShowWhenLocked(false); shelf.home(); welcome.done(); checkBattery(); shelf.postDelayed(tell, 1500);
    if (on && g != null) for (App a : games) if (a.key.equals(g.key())) { play(a); return; }
  }

  @Override public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    WindowInsetsController c = getWindow().getInsetsController();
    if (focus) shelf.invalidate(); // back from Android's tiles: the light or the network may have changed
    if (!focus || c == null) return;
    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    c.hide(WindowInsets.Type.systemBars());
  }

  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (shelf.locked()) { if (front) unlock(false); } else if (Hold.held()) shelf.home(); else shelf.homeKey(front); }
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

  private void rate() { List<Games.Game> l = new ArrayList<>(); for (App a : games) if (a.game != null) l.add(a.game); ratings.all(l); new Thread(() -> { if (hacks.look(drive.ratings("hacks"))) ui.post(() -> { covers.anew(); ratings.anew(); shelf.refresh(); }); }).start(); }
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
        rate();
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
    @Override public void pictured() { covers.anew(); rate(); }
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
    covers.retry(); ratings.retry();
    drive.look(0, true);
    tries = 0; ui.removeCallbacks(keepSaves); keepSaves.run();
  }
  private String trouble;
  private int tries; // of keeping the saves, since the player came back
  private final Runnable keepSaves = () -> { if (online()) { kept = SystemClock.uptimeMillis(); drive.saves(notes, times); } };
  private long kept; // when that was last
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
    static final int COLS = 8; static final float GX = 96, GY = 478, GS = 198, GW = 219, GH = 219, GTOP = 446; // the covers of a list
    static final int TABS = 0, GRID = 1; // the consoles over it, and the covers
    static final int LOCK = 0, HOME = 1, LIBRARY = 2, PAST = 3;
    static final int BAR = 0, ROW = 1, HUB = 2;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    static final int YOU = 0, PLAYED = 1, APPS = 2, PANEL = 3; // the bar: three tabs, and the sign of the quick controls
    private final RectF[] bar = {new RectF(), new RectF(), new RectF(), new RectF(1380, 24, 1456, 100)};
    private final Typeface light = Typeface.create("sans-serif-light", Typeface.NORMAL), medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Bitmap blue = backdrop(0xFF2A3FB0), gold = backdrop(0xFF4A3D3A);
    private Bitmap avatar = avatar();
    private final List<App> all = new ArrayList<>();
    private final Map<Bitmap, BitmapShader> shaders = new HashMap<>(); // rounded pictures without a clip each
    private final Matrix fit = new Matrix();
    private final GestureDetector touch;
    private float u = 1, tall = 1080, scroll, fade = 1;
    private int screen = HOME, tab, zone = ROW, barSel = PANEL, libSel, menuSel;
    private boolean view; // the menu is the list's: what it shows, its order, a look in Google Drive
    private App menu; // the app whose menu is open
    private final List<String> tabs = new ArrayList<>(); // of the library: all, a console's id, apps
    private final List<RectF> tabBox = new ArrayList<>();
    private String wanted = getSharedPreferences("library", 0).getString("tab", "all"), inTab = wanted;
    private int show = getSharedPreferences("library", 0).getInt("show", 0), order = getSharedPreferences("library", 0).getInt("order", 0); // all, here, in Google Drive; by name, last played, size
    private int libZone = GRID;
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
          else if (screen == PAST) { pastDrag += dy / u; int n = (int) (pastDrag / PH); if (n != 0) { pastDrag -= n * PH; pastSel = (int) clamp(pastSel + n, past.size() + 1); changed(); } }
          else if (Math.abs(dx) > Math.abs(dy)) { int q = lineAt(a.getY() / u); if (q >= 0) { youDrag = q + 1; lines.get(q).off = Math.max(0, lines.get(q).off + dx / u); } }
          invalidate();
          return true;
        }
        @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
          if (menu != null || panel || faces != null || about) return true;
          if (screen == LOCK) unlock(false);
          else if (screen == LIBRARY) libSel = clampLib(libSel + Math.round(-vy / u / 1500) * COLS);
          else if (screen == PAST) { zone = ROW; pastSel = (int) clamp(pastSel + Math.round(-vy / u / 900), past.size() + 1); changed(); }
          else if (Math.abs(vy) > Math.abs(vx)) { zone = ROW; youRow = (int) clamp(youRow - Math.signum(vy), lines.size()); changed(); }
          return true;
        }
        @Override public boolean onSingleTapUp(MotionEvent e) { tap(e.getX() / u, e.getY() / u); return true; }
        @Override public void onLongPress(MotionEvent e) {
          if (screen == LOCK || menu != null || panel || faces != null || about) return;
          if (screen == LIBRARY) { int i = at(e.getX() / u, e.getY() / u); if (i < 0) return; libSel = i; libZone = GRID; zone = ROW; }
          else if (screen == PAST ? !pastPick(e.getX() / u, e.getY() / u) : !youPick(e.getX() / u, e.getY() / u)) return;
          if (current() == null) return;
          performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
          menu(current());
        }
      });
    }

    void woke() { touched = wokeAt = SystemClock.uptimeMillis(); invalidate(); }
    boolean locked() { return screen == LOCK; }
    void lock() { menu = null; view = false; panel = false; faces = null; about = false; screen = LOCK; remember(); welcome.ready(this::invalidate); changed(); fade = 1; } // at once: the first picture after a wake
    void home() { menu = null; view = false; panel = false; faces = null; about = false; zone = ROW; youRow = 0; youCol = 0; if (tab != YOU) { tab = YOU; screen = HOME; refresh(); } screen = HOME; changed(); }
    void back() {
      if (faces != null) { feel.play(Feel.BACK); chooser(0); return; }
      if (about) { feel.play(Feel.BACK); about = false; changed(); return; }
      if (panel) { panel(false); return; }
      if (menu != null || view || screen != HOME || zone != ROW || youRow > 0) feel.play(Feel.BACK);
      if (menu != null || view) { menu = null; view = false; }
      else if (zone != ROW) zone = ROW;
      else if (screen == LIBRARY && libZone != GRID && !all.isEmpty()) libZone = GRID;
      else if (screen == LIBRARY) { tab = YOU; screen = HOME; refresh(); }
      else if (screen == PAST) screen = HOME;
      else { youRow = 0; youCol = 0; }
      changed();
    }
    /** The lists again after the apps, their order or their place changed; the picked app stays picked. */
    void refresh() {
      App at = libSel < all.size() ? all.get(libSel) : null;
      all.clear(); shaders.clear(); // a shader keeps its picture, and the old ones are gone
      fillYou();
      fillPast();
      fill();
      int i = find(all, at);
      libSel = i >= 0 ? i : clampLib(libSel);
      changed();
    }
    private int find(List<App> l, App a) { if (a != null) for (int i = 0; i < l.size(); i++) if (l.get(i).key.equals(a.key)) return i; return -1; }
    /** The games, of all consoles or of one, or the apps. */
    private void fill() {
      tabs.clear();
      if (haveGames()) { tabs.add("all"); for (Games.Sys s : Games.ALL) for (App a : apps) if (a.game != null && a.game.sys == s) { tabs.add(s.id); break; } }
      inTab = tabs.contains(wanted) ? wanted : "all"; // the one chosen last, once its games are there
      for (App a : apps) {
        if (tab == APPS) { if (a.cn != null) all.add(a); continue; }
        if (a.game == null || !inTab.equals("all") && !a.game.sys.id.equals(inTab)) continue;
        if (show == 1 && !a.game.here || show == 2 && a.game.here || show == 3 && a.pin == Long.MAX_VALUE || show == 4 && !later.contains(a.key)) continue;
        all.add(a);
      }
      Collator byName = Collator.getInstance();
      Comparator<App> name = (a, b) -> byName.compare(a.name, b.name);
      all.sort(tab == APPS ? Comparator.comparingLong((App a) -> a.pin).thenComparing(name) : order == 0 ? name : order == 3 ? Comparator.comparingDouble((App a) -> -worth(a.game)).thenComparing(name) : order == 1 ? Comparator.comparingLong((App a) -> -a.used).thenComparing(name) : Comparator.comparingLong((App a) -> -a.game.size).thenComparing(name));
      if (all.isEmpty() && libZone == GRID && tabs.size() > 2) libZone = TABS;
    }
    /** One number for the order: the critics' and the players' together; what nobody rated comes last. */
    private double worth(Games.Game g) { Ratings.Score s = ratings.have(g); return s == null || s.none() ? -1 : s.critics < 0 ? s.stars * 20 : s.votes == 0 ? s.critics : (s.critics + s.stars * 20) / 2; }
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
      if (id.equals("all")) return say("Tất cả", "All");
      for (Games.Sys s : Games.ALL) if (s.id.equals(id)) return s.brief;
      return id;
    }
    // The list's own menu: what is shown, its order, and a look in Google Drive.
    private String[] views() {
      String a = say("Hiện: ", "Show: ") + (show == 1 ? say("trong máy", "On this Portal") : show == 2 ? say("trong Drive", "In Google Drive") : show == 3 ? say("yêu thích", "Favorites") : show == 4 ? say("chơi sau", "Play later") : say("tất cả", "All games"));
      String b = say("Xếp: ", "Sort: ") + (order == 1 ? say("chơi gần đây", "Last played") : order == 3 ? say("đánh giá", "Rating") : order == 2 ? say("dung lượng", "Size") : say("tên", "Name"));
      return drive.linked() ? new String[] {a, b, say("Đồng bộ Drive ngay", "Sync Drive now")} : new String[] {a, b};
    }
    private void viewPress(int i) {
      if (i == 2) { view = false; syncNow(); changed(); return; }
      feel.play(Feel.PRESS);
      if (i == 0) { show = (show + 1) % 5; if (!drive.linked() && (show == 1 || show == 2)) show = 3; } else order = (order + 1) % (ratings.on() ? 4 : 3);
      kept().edit().putInt("show", show).putInt("order", order).apply();
      again();
    }
    boolean waitsAt(App a) { App c = current(); return menu == null && !view && !panel && faces == null && !about && screen != LOCK && zone == ROW && (screen != LIBRARY || libZone == GRID) && c != null && c.key.equals(a.key); }
    void pictures() { changed(); }

    /** What a tile shows. A game's cover is read when it is first on the screen. */
    private Bitmap face(App a) {
      if (a.game != null) return covers.tile(a.game);
      return a.tile;
    }
    private Bitmap behind(App a) { return a.game != null ? covers.back(a.game) : a.back != null ? a.back : blue; }

    private void changed() {
      App a = menu != null ? menu : current();
      Bitmap want = screen == LOCK ? welcome.game() != null ? covers.back(welcome.game()) : gold : walls.now != null ? walls.now : a == null ? blue : behind(a);
      if (want != back) { before = back; back = want; fade = 0; }
      setContentDescription(about ? aboutText(aboutSel) : faces != null ? faceName(faceSel) : panel ? quick.name(panelSel) + " " + quick.value(panelSel, online()) : menu != null || view ? items()[menuSel] : screen == LOCK ? welcome.spoken()
          : zone == BAR ? new String[] {say("Cho bạn", "For you"), say("Trò chơi", "Games"), say("Ứng dụng", "Apps"), say("Điều khiển nhanh", "Quick controls")}[barSel] : a != null ? a.name : screen == LIBRARY ? say("Thư viện", "Library") : say("Thời gian chơi", "Your play time") + (notes.hello().isEmpty() ? "" : ". " + notes.hello()));
      invalidate();
    }
    private App current() {
      if (screen == LIBRARY) return all.isEmpty() ? null : all.get(libSel);
      if (screen == PAST) return at(past, pastSel - 1);
      return youRow < lines.size() ? at(lines.get(youRow).apps, youCol) : null;
    }
    private float clamp(float v, int n) { return Math.max(0, Math.min(n - 1, v)); }
    private int clampLib(int i) { return (int) clamp(i, Math.max(1, all.size())); }
    /** The consoles' row is only over the games: elsewhere everything stands higher. */
    private float up() { return screen == LIBRARY && tab == PLAYED && tabs.size() > 2 ? 0 : 96; }
    private float gridUp() { return tab == APPS ? 212 : up(); }
    private float end() { return Math.max(0, GY - gridUp() + (float) ((all.size() + COLS - 1) / COLS) * GH - tall + 40); }
    private void tab(int t) {
      feel.play(t == tab ? Feel.END : Feel.TAB);
      zone = ROW;
      if (t == tab && screen != PAST) { changed(); return; }
      tab = t; screen = t == YOU ? HOME : LIBRARY; libZone = GRID;
      again();
      if (t == PLAYED && online()) drive.look(60_000, false);
    }
    private void menu(App a) { if (gone(a)) { feel.play(Feel.END); return; } feel.play(Feel.OPEN); menu = a; menuSel = 0; changed(); }

    // The menu of an app: open, the two places on the home screen (or away from it), Android's page for it. A game's: play, its place, its picture.
    private String[] items() {
      if (view) return views();
      if (menu.act != null) return new String[] {say("Mở", "Open")};
      if (menu.game == null) return new String[] {say("Mở", "Open"), menu.pin == Long.MAX_VALUE ? say("Ghim lên đầu", "Pin to the front") : say("Bỏ ghim", "Unpin"), say("Thông tin, gỡ app", "Info, uninstall")};
      List<String> l = new ArrayList<>(Arrays.asList(menu.game.here ? say("Chơi", "Play") : say("Tải về và chơi", "Download and play"), menu.pin == Long.MAX_VALUE ? say("Thêm vào yêu thích", "Add to favorites") : say("Bỏ khỏi yêu thích", "Remove from favorites"),
          later.contains(menu.key) ? say("Bỏ khỏi chơi sau", "Remove from play later") : say("Để chơi sau", "Play later"), say("Chọn ảnh bìa", "Choose a picture"), say("Tải lại hình ảnh", "Refresh artwork")));
      if (screen == LIBRARY) l.add(say("Lọc, xếp, đồng bộ…", "Filter, sort, sync…"));
      if (drive.state(menu.key) != Drive.NO) l.add(say("Dừng tải", "Stop the download")); else if (drive.canLeave(menu.game)) l.add(say("Xóa khỏi máy, vẫn còn trong Drive", "Remove from the Portal, keep in Drive"));
      return l.toArray(new String[0]);
    }
    private void choose(int i) {
      if (view) { viewPress(i); return; }
      feel.play(Feel.PRESS);
      App a = menu;
      menu = null;
      if (a.game != null && screen != LIBRARY && i > 4) i++; // the list's menu is not there
      if (i == 0) open(a);
      else if (i == 1) pin(a);
      else if (a.game == null) details(a);
      else if (i == 2) playLater(a);
      else if (i == 3) { dressing = a.game; pickPicture(COVER); }
      else if (i == 4) {
        if (!online()) { Toast.makeText(Home.this, say("Cần Wi-Fi để tải lại hình ảnh", "This needs Wi-Fi"), Toast.LENGTH_SHORT).show(); changed(); return; }
        covers.refresh(a.game); ratings.refresh(a.game); film.again();
      }
      else if (i == 5) { view = true; menuSel = 0; }
      else if (drive.state(a.key) != Drive.NO) drive.stop(a.key);
      else drive.leave(a.game);
      changed();
    }
    private void menuBox(int i) { float t = tall / 2 - items().length * 44 + 40 + i * 88; r.set(650, t, 1270, t + 80); }

    private void press() {
      if (screen == LOCK) { unlock(false); return; }
      if (menu != null || view) { choose(menuSel); return; }
      if (about) { aboutPress(aboutSel); return; }
      if (faces != null) { feel.play(Feel.PRESS); face(faceSel); return; }
      if (panel) { row(panelSel); return; }
      if (zone == BAR) {
        if (barSel < PANEL) { tab(barSel); return; }
        panel(true);
        return;
      }
      App a = current();
      if (screen == LIBRARY && libZone == TABS) { if (!all.isEmpty()) { feel.play(Feel.PRESS); libZone = GRID; changed(); } return; }
      if (a == null) { if (screen == HOME && youRow < lines.size() && lines.get(youRow).stats) openPast(); return; }
      if (gone(a)) { feel.play(Feel.END); Toast.makeText(getContext(), say("Không còn trong trò chơi của bạn", "No longer in your games"), Toast.LENGTH_SHORT).show(); return; }
      feel.play(Feel.PRESS);
      open(a);
      invalidate();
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
      if (!quick.has(panelSel)) panelSel = 0;
    }
    // Low rows, each with its sign, in four groups with a thin line between.
    private static final float PANEL_L = 1304, PANEL_R = 1864, PANEL_T = 118, BAR_L = 1394, BAR_R = 1742;
    private int group(int i) { return i <= Quick.LIGHT ? 0 : i <= Quick.WIFI ? 1 : i <= Quick.HOLD ? 2 : 3; }
    /** The top of a row; of the one after the last it is where the rows end. */
    private float rowTop(int row) {
      float t = PANEL_T + 26; int last = 0;
      for (int i = 0; i < Quick.ROWS; i++) {
        if (!quick.has(i)) { if (i == row) return t; continue; }
        if (group(i) != last) { t += 25; last = group(i); }
        if (i == row) return t;
        t += 58;
      }
      return t;
    }
    private void rowBox(int i) { if (!quick.has(i)) { r.setEmpty(); return; } float t = rowTop(i); r.set(PANEL_L + 14, t, PANEL_R - 14, t + 58); }
    private void row(int i) {
      feel.play(Feel.PRESS);
      if (i == Quick.WALL) chooser(WALL);
      else if (i == Quick.SYNC) { syncNow(); changed(); }
      else if (i == Quick.SETTINGS) { panel = false; settings(Settings.ACTION_SETTINGS); changed(); }
      else if (i == Quick.SLEEP) { panel = false; Sleep.now(Home.this); changed(); }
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
      if (screen == LOCK) { unlock(welcome.goesOn(x, y)); return; }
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
      if (menu != null || view) {
        for (int i = 0; i < items().length; i++) { menuBox(i); if (r.contains(x, y)) { choose(i); return; } }
        back();
        return;
      }
      for (int b = 0; b < bar.length; b++) if (bar[b].contains(x, y)) { if (b < PANEL) tab(b); else panel(true); return; }
      zone = ROW;
      if (screen == PAST) { int q = pastSel; if (pastPick(x, y)) { if (q == pastSel) press(); else feel.play(Feel.MOVE); } return; }
      if (screen == HOME) { int q = youRow, i = youCol; if (youPick(x, y)) { if (youRow == q && youCol == i) press(); else feel.play(Feel.MOVE); } return; }
      if (tab == PLAYED) for (int b = 0; b < tabBox.size() && b < tabs.size(); b++) if (tabBox.get(b).contains(x, y)) { libZone = GRID; libTab(tabs.get(b)); return; }
      int i = at(x, y); // the first touch picks, for a look at it; the second opens
      if (i >= 0) { boolean again = i == libSel && libZone == GRID; libSel = i; libZone = GRID; if (again) press(); else { feel.play(Feel.MOVE); changed(); } }
    }

    private int at(float x, float y) {
      int col = (int) ((x - GX) / GW), line = (int) Math.floor((y - GY + gridUp() + scroll) / GH), i = line * COLS + col;
      return x < GX || col >= COLS || y < GTOP - gridUp() || line < 0 || i >= all.size() ? -1 : i;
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

    private int lockKey = -1;
    /** The welcome screen goes when the button is let go, or the game it goes on with would take the rest of the press for its own. */
    @Override public boolean onKeyUp(int k, KeyEvent e) {
      boolean mine = k == lockKey;
      lockKey = -1;
      if (!mine || screen != LOCK) return super.onKeyUp(k, e);
      if (!e.isCanceled()) unlock(welcome.goesOn(k));
      return true;
    }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
      touched = SystemClock.uptimeMillis(); invalidate();
      if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE) return super.onKeyDown(k, e);
      if (screen == LOCK) { if (e.getRepeatCount() == 0) lockKey = k; return true; }
      int dx = k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
      int dy = k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0;
      if (dx != 0 || dy != 0) { move(dx, dy, e.getRepeatCount() > 0); return true; }
      boolean first = e.getRepeatCount() == 0;
      switch (k) {
        case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: if (first) press(); return true;
        case KeyEvent.KEYCODE_BUTTON_B: if (first) back(); return true;
        case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_MENU:
          if (!first || faces != null || about || panel) return true;
          if (menu != null || view) back(); else if (zone == ROW && current() != null && (screen != LIBRARY || libZone == GRID)) menu(current()); else if (tab == PLAYED) { feel.play(Feel.OPEN); view = true; menuSel = 0; changed(); }
          return true;
        case KeyEvent.KEYCODE_BUTTON_X: if (first && menu == null && !view && faces == null && !about && !panel) syncNow(); return true;
        case KeyEvent.KEYCODE_BUTTON_Y: if (first && menu == null && !view && faces == null && !about) panel(!panel); return true;
        case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_BUTTON_R1:
          if (first && menu == null && !view && faces == null && !about && !panel) tab(Math.max(YOU, Math.min(APPS, tab + (k == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1)))); return true;
        case KeyEvent.KEYCODE_BUTTON_L2: case KeyEvent.KEYCODE_BUTTON_R2: // the next console
          if (first && menu == null && !view && faces == null && !about && !panel && tab == PLAYED) { int to = tabs.indexOf(inTab) + (k == KeyEvent.KEYCODE_BUTTON_L2 ? -1 : 1); zone = ROW; libZone = GRID; libTab(to < 0 || to >= tabs.size() ? inTab : tabs.get(to)); } return true;
        default: return super.onKeyDown(k, e);
      }
    }
    private void move(int dx, int dy, boolean held) {
      int was = Objects.hash(menuSel, faceSel, panelSel, libSel, libZone, zone, barSel, youRow, youCol, pastSel);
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
      else if (menu != null || view) menuSel = (int) clamp(menuSel + dy, items().length);
      else if (zone == BAR) { if (dy > 0) zone = ROW; else barSel = (int) clamp(barSel + dx, bar.length); }
      else if (screen == LIBRARY && libZone == TABS) {
        if (dy < 0) { zone = BAR; barSel = tab; }
        else if (dy > 0) { if (!all.isEmpty()) libZone = GRID; }
        else { int to = tabs.indexOf(inTab) + dx; libTab(to < 0 || to >= tabs.size() ? inTab : tabs.get(to)); return; }
      }
      else if (screen == LIBRARY) {
        int to = libSel + dx + dy * COLS;
        if (dy < 0 && libSel < COLS) { if (tab == PLAYED && tabs.size() > 2) libZone = TABS; else { zone = BAR; barSel = tab; } }
        else {
          if (dy > 0 && to >= all.size() && libSel / COLS < (all.size() - 1) / COLS) to = all.size() - 1;
          if (to >= 0 && to < all.size()) libSel = to;
        }
      }
      else if (screen == PAST) { if (dy < 0 && pastSel == 0) { zone = BAR; barSel = tab; } else pastSel = (int) clamp(pastSel + dy, past.size() + 1); }
      else if (dy < 0 && youRow == 0) { zone = BAR; barSel = tab; }
      else if (dy != 0) { int to = (int) clamp(youRow + dy, lines.size()); if (to != youRow) { lines.get(youRow).at = youCol; youRow = to; youCol = (int) clamp(lines.get(to).at, lines.get(to).count()); } }
      else if (!lines.isEmpty()) youCol = (int) clamp(youCol + dx, lines.get(youRow).count());
      boolean moved = was != Objects.hash(menuSel, faceSel, panelSel, libSel, libZone, zone, barSel, youRow, youCol, pastSel);
      if (moved || !held) feel.play(moved ? Feel.MOVE : Feel.END); // held at the end: one bump, not a rattle
      if (!moved) return;
      picked = SystemClock.uptimeMillis();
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
    private double flow = 20; private long drawn; // how long the background has been moving, in seconds
    private long touched = SystemClock.uptimeMillis();
    /** 1 while the player is there; 0 when left alone, or not looked at, and then the background rests. */
    private float calm() { return screen != LOCK && front && SystemClock.uptimeMillis() - touched < 180_000 ? 1 : 0; }

    @Override protected void onDraw(Canvas c) {
      u = getWidth() / 1920f;
      tall = getHeight() / u;
      boolean moving = false;
      if (!drag && screen == LIBRARY) {
        float want = Math.max(0, Math.min(end(), (libSel / COLS) * GH - GH * 0.5f));
        if (Math.abs(want - scroll) > 0.5f) { scroll += (want - scroll) * 0.24f; moving = true; } else scroll = want;
      }
      if (fade < 1) { fade = Math.min(1, fade + 0.09f); moving = true; }

      long at = SystemClock.uptimeMillis();
      flow += Math.min(60, at - drawn) / 1000.0; drawn = at; // it goes on from where it rested
      c.save();
      c.scale(u, u);
      if (screen == LOCK) {
        float since = (at - wokeAt) / 1000f;
        film.at(null);
        welcome.draw(c, tall, since, flow, gold);
        c.restore();
        if (since < 2) postInvalidateOnAnimation(); else if (since < Welcome.LIVELY) soon(); // then still, should the screen be kept on
        return;
      }
      r.set(0, 0, 1920, tall);
      p.setColor(0xFFFFFFFF);
      float calm = calm();
      wide.set(-100 + 80 * (float) Math.sin(flow / 9), -60 + 45 * (float) Math.sin(flow / 7 + 1), 0, 0); wide.right = wide.left + 2120; wide.bottom = wide.top + tall + 120;
      film.draw(c, p, tall, u);
      if (film.shown() > 0) film.ground(c, p, back, tall, wide);
      else {
        if (fade < 1) c.drawBitmap(before, null, wide, p);
        p.setAlpha(Math.round(255 * fade));
        c.drawBitmap(back, null, wide, p);
        p.setAlpha(255);
      }
      if (walls.now == null) welcome.silk.draw(c, p, tall, flow, 1 - 0.45f * film.shown());
      if (screen == LIBRARY) drawLibrary(c); else if (screen == PAST) drawPast(c); else drawHome(c);
      if (menu != null || view) drawMenu(c);
      if (panel) drawPanel(c);
      if (faces != null) drawFaces(c);
      if (about) drawAbout(c);
      if (noteTitle != null) drawNotice(c);
      c.restore();
      boolean still = front && menu == null && !view && !panel && faces == null && !about && noteTitle == null && !drive.busy() && zone == ROW && (screen != LIBRARY || libZone == GRID);
      App on = still ? current() : null;
      film.at(on == null ? null : on.game);
      if (moving) postInvalidateOnAnimation(); else if (film.moving() || calm > 0) soon();
    }
    private final Runnable next = this::beat;
    private boolean passed;
    private void beat() { if (passed) invalidate(); else { passed = true; postOnAnimation(next); } }
    /** Every other picture of the screen is enough for what moves slowly; one at a time, however many were asked for. */
    private void soon() { removeCallbacks(next); passed = false; postOnAnimation(next); }

    private String clock() { return android.text.format.DateFormat.getTimeFormat(getContext()).format(new Date()); }

    private float ease(float k) { k = 1 - Math.max(0, Math.min(1, k)); return 1 - k * k * k; }

    private void drawHome(Canvas c) {
      drawBar(c);
      if (lines.isEmpty()) { head(c, say("Chào bạn", "Welcome"), say("Chưa có trò chơi nào.", "There are no games yet."), null); return; }
      Line l = lines.get(youRow);
      App a = current();
      if (l.stats) { long sum = 0; for (long d : week) sum += d; head(c, sum < 60_000 ? say("Dưới 1 phút", "Under a minute") : Times.words(sum), say("đã chơi trong 7 ngày qua", "played in the last 7 days"), null); if (!notes.hello().isEmpty()) lines(c, notes.hello(), 640, 232, 27, Typeface.DEFAULT, 0xC8FFFFFF, 1100, 3, 38); }
      else if (a != null) head(c, a.name, a.game != null ? about(a) : say("Bấm để cho phép", "Press to allow"), a.game);
      // the shelves: the one the player is at under the name, the next one looking in from below
      float want = youRow * YH;
      if (Math.abs(want - youScroll) > 0.5f) { youScroll += (want - youScroll) * 0.22f; postInvalidateOnAnimation(); } else youScroll = want;
      c.save(); c.clipRect(0, YT - 64, 1920, tall);
      for (int q = 0; q < lines.size(); q++) {
        float y = YT + q * YH - youScroll;
        if (y > tall + 40 || y + YH < YT - 64) continue;
        shelf(c, q, y);
      }
      c.restore();
    }
    /** The name of what the player is at, large, with the little that matters under it. The same on every page. */
    private void head(Canvas c, String name, String under, Games.Game g) {
      float size = 58, wide = 1180, up = up();
      p.setTypeface(medium); p.setTextSize(size);
      boolean two = p.measureText(name) > wide;
      if (two) { size = 48; }
      lines(c, name, GX, (two ? 232 : 284) - up, size, medium, 0xFFFFFFFF, wide, 2, 56);
      float y = 338 - up;
      text(c, under, GX + 2, y, 28, Typeface.DEFAULT, 0xB3FFFFFF, Paint.Align.LEFT);
      if (g == null) return;
      boolean rated = score(c, g, GX, y + 64);
      Ratings.Score s = ratings.of(g);
      if (ratings.waitsForWords(g) && (s == null || s.words.isEmpty())) { blank(c, 600, y + 38, 860); blank(c, 600, y + 72, 610); }
      else if (s != null && !s.words.isEmpty()) lines(c, s.words, rated ? 600 : GX + 2, y + 54, 24, Typeface.DEFAULT, 0xA6FFFFFF, rated ? 880 : 1180, 2, 34);
    }

    /** On a game that is not on the Portal: a cloud, or how much of it has come. */
    private void away(Canvas c, App a, float x, float y, float s, float round) {
      if (a.game == null || a.game.here) return;
      int st = drive.state(a.key);
      float k = s / 236;
      if (st == Drive.NO) { p.setShader(new RadialGradient(x + s, y + s, 92 * k, 0xA6000008, 8, Shader.TileMode.CLAMP)); r.set(x, y, x + s, y + s); c.drawRoundRect(r, round, round, p); p.setShader(null); cloud(c, x + s - 30 * k, y + s - 28 * k, 15 * k); return; }
      r.set(x, y, x + s, y + s); p.setColor(0x8C000010); c.drawRoundRect(r, round, round, p);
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
      Ratings.Score s = ratings.of(g);
      String played = when(a), what = s == null ? "" : (s.kind.isEmpty() ? "" : s.kind + "  ·  ") + (s.year == 0 ? "" : s.year + "  ·  ");
      if (times.of(a.key) >= 60_000) played += "  ·  " + Times.words(times.of(a.key));
      if (a.used > 0) return what + played + (g.size > 0 ? "  ·  " + Games.size(g.size) : "");
      return what + (g.size > 0 ? Games.size(g.size) + "  ·  " : "") + played;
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
      drawBar(c);
      // the consoles
      if (tab == PLAYED && tabs.size() > 2) {
        float x = GX;
        while (tabBox.size() < tabs.size()) tabBox.add(new RectF());
        for (int i = 0; i < tabs.size(); i++) {
          boolean on = tabs.get(i).equals(inTab);
          String s = tabName(tabs.get(i));
          int color = on ? 0xFFFFFFFF : 0x73FFFFFF;
          p.setTypeface(on ? medium : Typeface.DEFAULT); p.setTextSize(26);
          float w = p.measureText(s) + 42;
          tabBox.get(i).set(x - 18, 126, x + w + 18, 180);
          if (on) { p.setColor(0x24FFFFFF); c.drawRoundRect(tabBox.get(i), 27, 27, p); if (zone == ROW && libZone == TABS) { r.set(tabBox.get(i)); ring(c, 27); } }
          Signs.console(c, p, tabs.get(i), x + 15, 153, 32, color);
          text(c, s, x + 42, 162, 26, on ? medium : Typeface.DEFAULT, color, Paint.Align.LEFT);
          x += w + 52;
        }
      }
      App a = current();
      if (a != null) head(c, a.name, a.game != null ? about(a) : "", a.game);
      else head(c, show == 1 ? say("Chưa có trò chơi nào trong máy", "No games on this Portal yet") : show == 3 ? say("Chưa có trò chơi yêu thích", "No favorites yet") : show == 4 ? say("Chưa có gì để chơi sau", "Nothing for later yet") : say("Chưa có gì ở đây", "Nothing here yet"), show > 0 ? say("Bấm Options để xem trò chơi khác.", "Press Options to see other games.") : "", null);
      c.save(); c.clipRect(0, GTOP - gridUp(), 1920, tall);
      for (int pass = 0; pass < 2; pass++) for (int i = 0; i < all.size(); i++) { // the picked one last, over the others
        boolean on = i == libSel && libZone == GRID && zone == ROW;
        if (on != (pass == 1)) continue;
        float y = GY - gridUp() + i / COLS * GH - scroll, x = GX + i % COLS * GW;
        if (y > tall || y + GH < GTOP - gridUp()) continue;
        cover(c, all.get(i), x, y, GS, on);
      }
      c.restore();
    }
    /** One cover. The picked one comes forward a little. */
    private void cover(Canvas c, App a, float x, float y, float s, boolean on) {
      if (on) {
        float more = s * 0.045f * ease((SystemClock.uptimeMillis() - picked) / 160f);
        if (SystemClock.uptimeMillis() - picked < 160) postInvalidateOnAnimation();
        x -= more; y -= more; s += 2 * more;
        r.set(x - 10, y - 2, x + s + 10, y + s + 22); p.setColor(0x4D000008); c.drawRoundRect(r, 34, 34, p);
      }
      float round = s * 0.1f;
      r.set(x, y, x + s, y + s); picture(c, face(a), round);
      away(c, a, x, y, s, round);
      marks(c, a, x + s - 24, y + 24, 0.85f);
      if (on) { r.set(x, y, x + s, y + s); ring(c, round); }
    }
    private long picked; // when the player came to this one
    // The page for the player: shelves of what was played last, the favorites, what is for later and what is still new, and how much was played.
    private static final float YT = 446, YS = 250, YF = 306, YG = 22, YH = 412; // the top of the first shelf; a cover, the picked one, their gap; from shelf to shelf
    private final class Line {
      final String name; final List<App> apps; final boolean stats; int at; float off;
      Line(String name, List<App> apps, boolean stats) { this.name = name; this.apps = apps; this.stats = stats; }
      int count() { return stats ? 1 : apps.size(); }
    }
    private final List<Line> lines = new ArrayList<>();
    private App most;
    private int youRow, youCol, youDrag;
    private float youScroll;
    private long[] week = new long[7];
    private long ever;
    private App at(List<App> l, int i) { return i >= 0 && i < l.size() ? l.get(i) : null; }
    private void fillYou() {
      String was = youRow < lines.size() ? lines.get(youRow).name : null;
      App on = youRow < lines.size() ? at(lines.get(youRow).apps, youCol) : null;
      Map<String, Line> had = new HashMap<>();
      for (Line l : lines) had.put(l.name, l);
      List<App> back = new ArrayList<>(), loved = new ArrayList<>(), wished = new ArrayList<>(), fresh = new ArrayList<>(), ask = new ArrayList<>();
      most = null;
      for (App a : apps) {
        if (a.act != null) ask.add(a);
        if (a.game == null) continue;
        if (a.used > 0) back.add(a); else if (!later.contains(a.key)) fresh.add(a);
        if (a.pin != Long.MAX_VALUE) loved.add(a);
        if (later.contains(a.key)) wished.add(a);
        if (times.of(a.key) > 0 && (most == null || times.of(a.key) > times.of(most.key))) most = a;
      }
      back.sort((a, b) -> Long.compare(b.used, a.used));
      wished.sort((a, b) -> Long.compare(later.getLong(b.key, 0), later.getLong(a.key, 0)));
      fresh.sort((a, b) -> Long.compare(seen(b), seen(a)));
      week = times.week(); ever = times.all();
      lines.clear();
      if (!ask.isEmpty()) lines.add(new Line(say("Bắt đầu", "Start here"), ask, false));
      if (!back.isEmpty()) lines.add(new Line(say("Chơi tiếp", "Jump back in"), back.subList(0, Math.min(MOST, back.size())), false));
      if (!loved.isEmpty()) lines.add(new Line(say("Yêu thích", "Favorites"), loved, false));
      if (!wished.isEmpty()) lines.add(new Line(say("Chơi sau", "Play later"), wished, false));
      if (!fresh.isEmpty()) lines.add(new Line(say("Chưa chơi", "Not played yet"), fresh.subList(0, Math.min(16, fresh.size())), false));
      if (ever > 0 && !back.isEmpty()) lines.add(new Line(say("Thời gian chơi", "Your play time"), new ArrayList<>(), true));
      for (int q = 0; q < lines.size(); q++) {
        Line l = lines.get(q), o = had.get(l.name);
        if (o != null) { l.off = o.off; l.at = o.at; }
        if (l.name.equals(was)) youRow = q;
      }
      youRow = (int) clamp(youRow, Math.max(1, lines.size()));
      int i = lines.isEmpty() ? -1 : find(lines.get(youRow).apps, on);
      youCol = i >= 0 ? i : lines.isEmpty() ? 0 : (int) clamp(youCol, Math.max(1, lines.get(youRow).count()));
    }
    /** When a game first showed up here. */
    private long seen(App a) {
      SharedPreferences s = getSharedPreferences("seen", 0);
      long t = s.getLong(a.key, 0);
      if (t == 0) s.edit().putLong(a.key, t = System.currentTimeMillis()).apply();
      return t;
    }
    private int lineAt(float y) { int q = (int) Math.floor((y - YT + 50 + youScroll) / YH); return y < YT - 50 || q < 0 || q >= lines.size() ? -1 : q; }
    private boolean youPick(float x, float y) {
      int q = lineAt(y);
      if (q < 0) return false;
      Line l = lines.get(q);
      int i = 0;
      if (!l.stats) { i = -1; for (int n = 0; n < l.count(); n++) { float a = lineX(q, n); if (x >= a && x < a + (q == youRow && n == youCol ? YF : YS) + YG) i = n; } }
      if (i < 0) return false;
      youRow = q; youCol = i; zone = ROW;
      changed();
      return true;
    }
    private float lineX(int q, int i) { return GX - lines.get(q).off + i * (YS + YG) + (q == youRow && zone == ROW && i > youCol ? YF - YS : 0); }
    private void shelf(Canvas c, int q, float y) {
      Line l = lines.get(q);
      boolean here = q == youRow;
      text(c, l.name, GX + 2, y - 24, 27, medium, here ? 0xFFFFFFFF : 0x99FFFFFF, Paint.Align.LEFT);
      if (l.stats) { stats(c, y, here && zone == ROW); return; }
      float full = Math.max(0, l.count() * (YS + YG) + YF - YS - YG - 1728), want = here ? Math.max(0, Math.min(full, youCol * (YS + YG) - 560)) : Math.min(full, l.off);
      if (youDrag != q + 1 && Math.abs(want - l.off) > 0.5f) { l.off += (want - l.off) * 0.22f; postInvalidateOnAnimation(); } else if (youDrag == q + 1) l.off = Math.min(full, l.off);
      float grow = ease((SystemClock.uptimeMillis() - picked) / 180f);
      if (here && grow < 1) postInvalidateOnAnimation();
      for (int i = 0; i < l.count(); i++) {
        boolean on = here && zone == ROW && i == youCol;
        float s = on ? YS + (YF - YS) * grow : YS, x = lineX(q, i);
        if (x > 1920 || x + s < 0) continue;
        App a = l.apps.get(i);
        float top = y + (here ? YF - s : 0), round = s * 0.1f; // they stand on one line
        if (on) { r.set(x - 10, top - 2, x + s + 10, top + s + 22); p.setColor(0x4D000008); c.drawRoundRect(r, 36, 36, p); }
        r.set(x, top, x + s, top + s); picture(c, face(a), round);
        away(c, a, x, top, s, round);
        if (on) { r.set(x, top, x + s, top + s); ring(c, round); }
      }
    }
    /** The last seven days, the game played most, and everything together; without boxes. */
    private void stats(Canvas c, float y, boolean on) {
      long high = 1;
      for (long d : week) high = Math.max(high, d);
      r.set(GX, y, 1824, y + 236); p.setColor(0x40060814); c.drawRoundRect(r, 28, 28, p);
      if (on) { r.set(GX, y, 1824, y + 236); ring(c, 28); }
      Calendar day = Calendar.getInstance(); day.add(Calendar.DATE, -6);
      for (int i = 0; i < 7; i++) {
        float x = GX + 48 + i * 62, floor = y + 176;
        p.setColor(0x1FFFFFFF); c.drawRoundRect(x, floor - 128, x + 36, floor, 12, 12, p);
        if (week[i] > 0) { p.setColor(i == 6 ? 0xFFFFFFFF : 0xB3FFFFFF); c.drawRoundRect(x, floor - Math.max(14, 128f * week[i] / high), x + 36, floor, 12, 12, p); }
        text(c, new java.text.SimpleDateFormat("EEEEE", vi() ? new Locale("vi") : Locale.ENGLISH).format(day.getTime()), x + 18, floor + 36, 22, i == 6 ? medium : Typeface.DEFAULT, i == 6 ? 0xFFFFFFFF : 0x80FFFFFF, Paint.Align.CENTER);
        day.add(Calendar.DATE, 1);
      }
      if (most != null) {
        r.set(660, y + 40, 816, y + 196); picture(c, face(most), 16);
        text(c, say("Chơi nhiều nhất", "Most played"), 848, y + 82, 24, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT);
        short_(c, most.name, 848, y + 126, 32, 0xFFFFFFFF, 460, Paint.Align.LEFT);
        text(c, Times.words(times.of(most.key)), 848, y + 166, 26, Typeface.DEFAULT, 0xB3FFFFFF, Paint.Align.LEFT);
      }
      text(c, say("Tất cả", "All time"), 1400, y + 82, 24, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT);
      text(c, Times.words(ever), 1400, y + 126, 32, Typeface.DEFAULT, 0xFFFFFFFF, Paint.Align.LEFT);
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(on ? 0xFFFFFFFF : 0x80FFFFFF); // there is more behind it
      c.drawLine(1766, y + 104, 1780, y + 118, p); c.drawLine(1780, y + 118, 1766, y + 132, p);
      p.setStyle(Paint.Style.FILL);
    }

    // The page of play time: on the left everything together and each game that was played, the longest first; on the right more about the one picked.
    private static final float PT = 236, PH = 112, PX = 1000, PW = 824; // the first line, from line to line; the right side and its width
    private final List<App> past = new ArrayList<>();
    private int pastSel; // 0 is everything together
    private float pastScroll, pastDrag;
    private void fillPast() {
      App on = at(past, pastSel - 1);
      past.clear();
      Set<String> had = new HashSet<>();
      for (App a : apps) if (a.game != null && times.of(a.key) > 0) { past.add(a); had.add(a.key); }
      if (haveGames()) for (String k : times.keys()) if (!had.contains(k) && k.startsWith("game:")) { // played once, and since taken out of the games
        App a = new App(); a.key = k; a.game = Games.far(k.substring(5), null, 0); a.used = used.getLong(k, 0); a.pin = Long.MAX_VALUE;
        if (a.game != null) { a.name = a.game.title; past.add(a); }
      }
      past.sort((a, b) -> Long.compare(times.of(b.key), times.of(a.key)));
      int i = find(past, on);
      pastSel = i >= 0 ? i + 1 : (int) clamp(pastSel, past.size() + 1);
    }
    private boolean gone(App a) { return a.game != null && !a.game.here && a.game.id == null; }
    private void openPast() {
      feel.play(Feel.OPEN);
      screen = PAST; pastSel = 0; pastScroll = 0; picked = SystemClock.uptimeMillis();
      fillPast();
      changed();
      new Thread(() -> { notes.read(times); postInvalidate(); }).start();
      if (SystemClock.uptimeMillis() - kept > 300_000) keepSaves.run(); // perhaps there are newer words
    }
    private boolean pastPick(float x, float y) {
      int i = (int) Math.floor((y - PT + pastScroll) / PH);
      if (x < GX - 20 || x > 900 || y < PT - 20 || i < 0 || i > past.size()) return false;
      pastSel = i; zone = ROW; picked = SystemClock.uptimeMillis();
      changed();
      return true;
    }
    private void drawPast(Canvas c) {
      drawBar(c);
      text(c, say("Thời gian chơi", "Your play time"), GX + 2, 186, 40, medium, 0xFFFFFFFF, Paint.Align.LEFT);
      float want = Math.max(0, Math.min((past.size() + 1) * PH + PT + 40 - tall, pastSel * PH - PH * 3));
      if (Math.abs(want - pastScroll) > 0.5f) { pastScroll += (want - pastScroll) * 0.24f; postInvalidateOnAnimation(); } else pastScroll = want;
      long high = past.isEmpty() ? 1 : Math.max(1, times.of(past.get(0).key));
      c.save(); c.clipRect(0, PT - 22, 960, tall);
      for (int i = 0; i <= past.size(); i++) {
        float y = PT + i * PH - pastScroll;
        if (y > tall || y + PH < PT - 22) continue;
        boolean on = i == pastSel;
        App a = at(past, i - 1);
        long t = a == null ? ever : times.of(a.key);
        if (on) { r.set(GX - 12, y - 4, 900, y + 92); p.setColor(0x24FFFFFF); c.drawRoundRect(r, 22, 22, p); if (zone == ROW) ring(c, 22); }
        r.set(GX + 4, y + 4, GX + 84, y + 84);
        if (a == null) picture(c, avatar, 40); else { picture(c, face(a), 12); if (!gone(a)) away(c, a, GX + 4, y + 4, 80, 12); }
        short_(c, a == null ? say("Tất cả", "Everything") : a.name, GX + 108, y + 38, 29, on ? 0xFFFFFFFF : 0xD9FFFFFF, 470, Paint.Align.LEFT);
        text(c, Times.words(t), 872, y + 38, 27, medium, on ? 0xFFFFFFFF : 0xB3FFFFFF, Paint.Align.RIGHT);
        if (a == null) text(c, past.size() + say(" trò chơi", past.size() == 1 ? " game" : " games"), GX + 108, y + 70, 23, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT);
        else { // next to the others
          p.setColor(0x1FFFFFFF); c.drawRoundRect(GX + 108, y + 62, 872, y + 68, 3, 3, p);
          p.setColor(on ? 0xFFFFFFFF : 0x99FFFFFF); c.drawRoundRect(GX + 108, y + 62, GX + 108 + Math.max(6, (872 - GX - 108) * t / high), y + 68, 3, 3, p);
        }
      }
      c.restore();
      App a = current();
      if (a == null) pastAll(c); else pastOne(c, a);
    }
    /** What was written for the player, and who wrote it. */
    private float words(Canvas c, String s, float y, float size, int most) {
      if (s.isEmpty()) return y;
      y = lines(c, s, PX, y, size, Typeface.DEFAULT, 0xFFFFFFFF, PW, most, size * 1.42f);
      if (!notes.by().isEmpty()) text(c, notes.by(), PX, y += 44, 22, Typeface.DEFAULT, 0x80FFFFFF, Paint.Align.LEFT);
      return y + 96;
    }
    private void pastAll(Canvas c) {
      float y = words(c, notes.hello(), 272, 34, 6);
      if (y < 300) y = 262;
      long high = 1, sum = 0;
      for (long d : week) { high = Math.max(high, d); sum += d; }
      text(c, say("7 ngày qua", "Last 7 days"), PX, y, 24, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT);
      text(c, Times.words(sum), PX, y + 46, 36, medium, 0xFFFFFFFF, Paint.Align.LEFT);
      float floor = y + 330, step = PW / 7;
      Calendar day = Calendar.getInstance(); day.add(Calendar.DATE, -6);
      for (int i = 0; i < 7; i++) {
        float x = PX + i * step, top = floor - Math.max(8, 190f * week[i] / high);
        if (week[i] > 0) { p.setColor(i == 6 ? 0xFFFFFFFF : 0xA6FFFFFF); c.drawRoundRect(x, top, x + step - 34, floor, 12, 12, p); text(c, brief(week[i]), x + (step - 34) / 2, top - 14, 22, Typeface.DEFAULT, 0xD9FFFFFF, Paint.Align.CENTER); }
        else { p.setColor(0x1FFFFFFF); c.drawRoundRect(x, floor - 8, x + step - 34, floor, 4, 4, p); }
        text(c, new java.text.SimpleDateFormat("EEE", vi() ? new Locale("vi") : Locale.ENGLISH).format(day.getTime()), x + (step - 34) / 2, floor + 38, 22, i == 6 ? medium : Typeface.DEFAULT, i == 6 ? 0xFFFFFFFF : 0x80FFFFFF, Paint.Align.CENTER);
        day.add(Calendar.DATE, 1);
      }
    }
    /** A time over a bar: 45m, 2h 10. */
    private String brief(long ms) { long m = Math.max(1, ms / 60_000); return m < 60 ? m + say("ph", "m") : m / 60 + say("g", "h") + (m % 60 == 0 ? "" : " " + m % 60); }
    private void pastOne(Canvas c, App a) {
      float y = lines(c, a.name, PX, 276, 44, medium, 0xFFFFFFFF, PW, 2, 54) + 78;
      int days = times.days(a.key);
      String last = a.used == 0 ? "" : android.text.format.DateUtils.getRelativeTimeSpanString(a.used, System.currentTimeMillis(), android.text.format.DateUtils.DAY_IN_MILLIS).toString();
      fact(c, PX, y, say("Đã chơi", "Played"), Times.words(times.of(a.key)));
      if (days > 0) fact(c, PX + 300, y, say("Số ngày", "On"), days + say(" ngày", days == 1 ? " day" : " days"));
      if (a.used > 0) fact(c, PX + 540, y, say("Lần cuối", "Last played"), last);
      y += 118;
      if (gone(a)) { text(c, say("Không còn trong trò chơi của bạn", "No longer in your games"), PX, y, 26, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT); y += 72; }
      Progress s = notes.save(a.key);
      if (s != null && s.kind != Progress.NO_FILE) {
        fact(c, PX, y, say("Save trong game", "Saved in the game"), s.kind == Progress.NONE ? say("Chưa lưu gì", "Nothing yet") : s.kind == Progress.KNOWN ? s.who + "  ·  " + Times.words(s.minutes * 60_000L) + say(" trong game", " on its own clock")
            : android.text.format.DateUtils.formatDateTime(getContext(), s.when, android.text.format.DateUtils.FORMAT_SHOW_DATE | android.text.format.DateUtils.FORMAT_SHOW_TIME | android.text.format.DateUtils.FORMAT_ABBREV_MONTH));
        y += 118;
      }
      words(c, notes.tip(a.key), y + 12, 30, 7);
    }
    private void fact(Canvas c, float x, float y, String what, String is) {
      text(c, what, x, y, 24, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT);
      text(c, is, x, y + 42, 32, Typeface.DEFAULT, 0xFFFFFFFF, Paint.Align.LEFT);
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
    /** What others think of a game: the players' stars, and the critics' number in a ring that fills with it. What is still on its way has its place. */
    private boolean score(Canvas c, Games.Game g, float x, float y) {
      if (!ratings.on()) return false;
      Ratings.Score s = ratings.of(g);
      boolean waits = ratings.waits(g), stars = s != null && s.votes > 0, critics = s != null && s.critics >= 0;
      if (!waits && !stars && !critics) { if (s == null || s.by.isEmpty()) return false; text(c, say("Chưa có đánh giá", "No ratings found"), x, y + 9, 25, Typeface.DEFAULT, 0x80FFFFFF, Paint.Align.LEFT); return true; }
      if (stars) {
        for (int i = 0; i < 5; i++) star(c, x + 17 + i * 37, y - 12, 16, Math.max(0, Math.min(1, s.stars - i)));
        text(c, String.format(Locale.ROOT, "%.1f", s.stars), x + 196, y - 2, 27, medium, 0xFFFFFFFF, Paint.Align.LEFT);
        text(c, (s.votes >= 1000 ? String.format(Locale.ROOT, "%.1fk", s.votes / 1000f) : s.votes) + (s.other ? say(" trên máy khác", " on other consoles") : say(" người chơi", s.votes == 1 ? " player" : " players")) + "  ·  " + s.by, x + 2, y + 31, 22, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT);
      } else if (waits) { for (int i = 0; i < 5; i++) star(c, x + 17 + i * 37, y - 12, 16, 0); blank(c, x + 2, y + 15, 190); }
      if (critics) {
        float at = stars || waits ? x + 362 : x;
        int color = s.critics >= 75 ? 0xFF5FD068 : s.critics >= 50 ? 0xFFFFC14D : 0xFFFF6B5E; // as Metacritic paints them
        gauge(c, at, y, 1, 0x33FFFFFF); gauge(c, at, y, s.critics / 100f, color);
        text(c, String.valueOf(s.critics), at + 38, y + 10, 29, medium, 0xFFFFFFFF, Paint.Align.CENTER);
        text(c, "META", at + 38, y + 36, 14, medium, 0xB3FFFFFF, Paint.Align.CENTER);
        if (!stars && !waits) text(c, "Metacritic  ·  RAWG", at + 98, y + 9, 24, Typeface.DEFAULT, 0x99FFFFFF, Paint.Align.LEFT);
      } else if (waits) gauge(c, x + 362, y, 1, pulse());
      return true;
    }
    private void gauge(Canvas c, float x, float y, float full, int color) {
      r.set(x + 3, y - 35, x + 73, y + 35);
      p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(7); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(color);
      c.drawArc(r, 135, 270 * full, false, p);
      p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.BUTT);
    }
    /** The place of something that is still coming: a bar that breathes. */
    private void blank(Canvas c, float x, float y, float wide) { p.setShader(null); p.setColor(pulse()); c.drawRoundRect(x, y, x + wide, y + 18, 9, 9, p); }
    private int pulse() { return Math.round(30 + 22 * (float) Math.sin(flow * 3.6)) << 24 | 0xFFFFFF; }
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

    private void drawMenu(Canvas c) {
      p.setColor(0x99000000); c.drawRect(0, 0, 1920, tall, p);
      float half = items().length * 44;
      r.set(620, tall / 2 - half - 70, 1300, tall / 2 + half + 62); p.setColor(0xF21F2230); c.drawRoundRect(r, 28, 28, p);
      short_(c, view ? say("Danh sách trò chơi", "Your games") : menu.name, 680, tall / 2 - half + 4, 36, 0xFFFFFFFF, 560, Paint.Align.LEFT);
      String[] t = items();
      for (int i = 0; i < t.length; i++) {
        menuBox(i);
        float y = r.centerY();
        if (i == menuSel) { r.inset(6, 6); p.setColor(0x24FFFFFF); c.drawRoundRect(r, 16, 16, p); ring(c, 16); }
        text(c, t[i], 680, y + 11, 31, Typeface.DEFAULT, 0xFFFFFFFF, Paint.Align.LEFT);
      }
    }
  }
}
