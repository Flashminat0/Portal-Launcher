package com.kyozx.portalhome;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.net.*;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.Collator;
import java.util.*;

/** The Portal's home screen: what there is to play and to open, and what happens when it is. How it looks is Shelf's. */
public class Home extends Activity {
  private static final int KEPT = 10; // games played last whose covers stay, besides the favorites'

  /** Sony's own firmware has no Settings app: say so rather than do nothing. */
  static void missing(Context c) { Toast.makeText(c, "This system has no such settings screen", Toast.LENGTH_SHORT).show(); }
  /** Today, yesterday, 3 days ago. */
  static String day(long t) { return DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString(); }

  final List<App> apps = new ArrayList<>(); // the two below together
  private final List<App> installed = new ArrayList<>(), games = new ArrayList<>();
  private final Handler ui = new Handler(Looper.getMainLooper());
  SharedPreferences used, later; private SharedPreferences pins; // pins: the favorites too
  Times times; Notes notes; Feel feel; Tune tune; Lamp lamp; Quick quick; Walls walls; Covers covers; Drive drive; Film film; Ratings ratings;
  final Updater updater = new Updater(this);
  private Hacks hacks; private LauncherApps launcher; private Shelf shelf;
  static Welcome welcome; // also what Wake shows, over a game
  boolean front, awake, charging, wifi; int battery = -1;
  private int loads; private boolean opened;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    used = getSharedPreferences("used", MODE_PRIVATE); pins = getSharedPreferences("pins", MODE_PRIVATE); later = getSharedPreferences("later", MODE_PRIVATE);
    times = new Times(this); notes = new Notes(this);
    IntentFilter sleep = new IntentFilter(Intent.ACTION_SCREEN_OFF); sleep.addAction(Intent.ACTION_SCREEN_ON);
    getApplicationContext().registerReceiver(asleep, sleep);
    launcher = getSystemService(LauncherApps.class);
    feel = new Feel(this); tune = new Tune(this); lamp = new Lamp(this); quick = new Quick(this, feel, tune); walls = new Walls(this); hacks = new Hacks(this);
    drive = new Drive(this, fromDrive);
    covers = new Covers(this, drive::picture, hacks, () -> shelf.changed());
    welcome = new Welcome(this, covers, new Silk());
    ratings = new Ratings(this, drive::ratings, hacks, () -> shelf.invalidate(), () -> shelf.refresh());
    TextureView clip = new TextureView(this);
    film = new Film(clip, covers, drive, feel, () -> shelf.invalidate());
    shelf = new Shelf(this);
    FrameLayout root = new FrameLayout(this);
    root.addView(clip, new FrameLayout.LayoutParams(2, 2)); // behind: the shelf lets it through
    root.addView(shelf);
    setContentView(root);
    shelf.requestFocus();
    getWindow().setBackgroundDrawable(null); // the shelf covers it all
    getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
    getWindow().setDecorFitsSystemWindows(false);
    launcher.registerCallback(changes, ui);
    load();
  }
  @Override protected void onDestroy() { getApplicationContext().unregisterReceiver(asleep); launcher.unregisterCallback(changes); feel.close(); tune.close(); lamp.close(); welcome = null; super.onDestroy(); }

  // ---- Coming and going

  @Override protected void onStart() {
    super.onStart();
    IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
    for (String s : new String[] {Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BATTERY_CHANGED}) f.addAction(s);
    registerReceiver(ticks, f);
    wifi = online(); getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(network, ui);
    covers.again(); ratings.again(); times.back();
    sort();
    findGames();
    tries = 0; ui.removeCallbacks(keepSaves); ui.postDelayed(keepSaves, 12_000); // RetroArch writes a game's save within ten seconds
    shelf.woke(); shelf.clockAgain(); lamp.begin(this::admitted);
    if (opened) { opened = false; shelf.home(); }
    if (!sending()) shelf.arrive();
  }
  @Override protected void onStop() {
    unregisterReceiver(ticks); getSystemService(ConnectivityManager.class).unregisterNetworkCallback(network);
    // Gone to sleep on this screen: the welcome screen is what comes up, over Android's own lock screen.
    if (!getSystemService(PowerManager.class).isInteractive()) { setShowWhenLocked(true); shelf.lock(); }
    super.onStop();
  }
  @Override protected void onResume() {
    super.onResume();
    awake = true;
    if (shelf.leaves() && !sending()) shelf.arrive();
    playAgain();
    ui.postDelayed(shown, 400);
    shelf.look(); shelf.invalidate();
    shelf.removeCallbacks(tell); shelf.postDelayed(tell, 1500);
    // The welcome screen stands in for a swipe lock, so Android's own goes at once: anything Android asks at a wake (which app takes the
    // controller's USB signal) was closed behind it before it could be read. A PIN is still asked for when the player presses a button.
    KeyguardManager k = getSystemService(KeyguardManager.class);
    if (shelf.locked() && k.isKeyguardLocked() && !k.isKeyguardSecure() && getSystemService(PowerManager.class).isInteractive()) k.requestDismissKeyguard(this, null);
  }
  @Override protected void onPause() { awake = false; tune.want(false); film.stop(); ui.removeCallbacks(shown); ui.postDelayed(gone, 400); super.onPause(); }
  private final Runnable shown = () -> { front = true; shelf.invalidate(); }, gone = () -> { if (!hasWindowFocus()) front = false; };

  @Override public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    if (!focus) return;
    shelf.look(); shelf.invalidate(); // back from Android's tiles: the light or the network may have changed
    WindowInsetsController c = getWindow().getInsetsController();
    if (c == null) return;
    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    c.hide(WindowInsets.Type.systemBars());
  }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); again = null; /* the player wants to be here */ if (shelf.locked()) { if (front) unlock(false); } else if (Hold.held()) shelf.home(); else shelf.homeKey(front); }
  @Override public void onBackPressed() { shelf.back(); }

  /** Asks Android to open its lock screen; one with a PIN asks for it first and the welcome screen stays until then. on: and on with the game. */
  void unlock(boolean on) {
    KeyguardManager k = getSystemService(KeyguardManager.class);
    if (!k.isKeyguardLocked()) { unlocked(on); return; }
    k.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() { @Override public void onDismissSucceeded() { unlocked(on); } });
  }
  private void unlocked(boolean on) {
    Games.Game g = welcome.game();
    feel.play(Feel.PRESS);
    setShowWhenLocked(false);
    shelf.home(); welcome.done(); checkBattery(); shelf.postDelayed(tell, 1500);
    if (on && g != null) for (App a : games) if (a.key.equals(g.key())) { play(a); return; }
  }
  /** The game played last is what the welcome screen shows, as long as it is on the Portal. */
  void remember() {
    App last = null;
    for (App a : games) if (a.game != null && a.game.here && used.getLong(a.key, 0) > (last == null ? 0 : used.getLong(last.key, 0))) last = a;
    if (last == null) { welcome.game(null, null, null); return; }
    String day = day(used.getLong(last.key, 0)); long t = times.of(last.key);
    welcome.game(last.game, last.name, day.substring(0, 1).toUpperCase(Locale.getDefault()) + day.substring(1) + (t < 60_000 ? "" : "  ·  " + Times.words(t) + " played"));
  }

  private final BroadcastReceiver asleep = new BroadcastReceiver() { // a game does not count while the Portal sleeps
    @Override public void onReceive(Context c, Intent i) {
      boolean off = Intent.ACTION_SCREEN_OFF.equals(i.getAction());
      lamp.rest(off);
      if (!off) { times.wake(); return; }
      boolean in = times.playing() && !front && (Hold.front == null || Games.player(Hold.front));
      times.rest();
      remember();
      if (in && welcome.game() != null) Wake.over(Home.this); // the game is what the Portal wakes up to
    }
  };
  private final BroadcastReceiver ticks = new BroadcastReceiver() {
    @Override public void onReceive(Context c, Intent i) {
      switch (String.valueOf(i.getAction())) {
        case Intent.ACTION_BATTERY_CHANGED:
          battery = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
          charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
          checkBattery();
          break;
        case Intent.ACTION_TIME_TICK: if (front && online()) drive.look(600_000, false); break; // every ten minutes, while the home screen is looked at
        default: shelf.clockAgain();
      }
      shelf.invalidate();
    }
  };
  private final ConnectivityManager.NetworkCallback network = new ConnectivityManager.NetworkCallback() {
    @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) { set(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)); }
    @Override public void onLost(Network n) { set(false); }
    private void set(boolean on) { if (on != wifi) { wifi = on; shelf.look(); shelf.invalidate(); } }
  };
  boolean online() {
    ConnectivityManager m = getSystemService(ConnectivityManager.class);
    NetworkCapabilities n = m.getNetworkCapabilities(m.getActiveNetwork());
    return n != null && n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
  }

  private boolean toldLow, toldFull;
  /** Says once that the battery is down to 20%, and once that it is full; again only after it has left that state. */
  private void checkBattery() {
    if (battery < 0 || shelf.locked()) return; // said after the welcome screen instead
    if (charging || battery > 25) toldLow = false;
    if (!charging || battery < 97) toldFull = false;
    if (!charging && battery <= 20 && !toldLow) { toldLow = true; shelf.note.show("Battery low, " + battery + "%", "Plug in to keep playing", Note.POWER); }
    if (charging && battery == 100 && !toldFull) { toldFull = true; shelf.note.show("Fully charged", "You can unplug now", Note.POWER); }
  }
  /** Once, for whoever has not found the keyboard yet. */
  private final Runnable tell = this::tellKeys;
  private void tellKeys() {
    if (!shelf.locked() && online()) updater.look();
    SharedPreferences k = getSharedPreferences("keys", MODE_PRIVATE);
    if (!shelf.atHome() || k.getBoolean("told", false) || !quick.has(Quick.KEYS)) return;
    if (shelf.note.there()) { shelf.postDelayed(tell, 7000); return; } // one notice at a time
    k.edit().putBoolean("told", true).apply();
    if (!quick.keysOn()) shelf.note.show("Type with the controller", "Press △, then Controller keyboard", Note.KEYS);
  }

  // ---- Pictures of the player's own

  static final int FACE = 1, WALL = 2; private static final int COVER = 3;
  private Games.Game dressing; // the game a picture is being chosen for
  private File face() { return new File(getFilesDir(), "avatar.png"); }
  /** The player's picture: the one chosen here, else the one the app came with. */
  Bitmap avatar() { Bitmap b = BitmapFactory.decodeFile(face().getPath()); return b != null ? b : BitmapFactory.decodeResource(getResources(), R.drawable.avatar); }
  /** null for the app's own. */
  void keepAvatar(Bitmap b) throws IOException {
    if (b == null) { face().delete(); return; }
    try (FileOutputStream o = new FileOutputStream(face())) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
  }
  void pickCover(Games.Game g) { dressing = g; pickPicture(COVER); }
  /** Android's own picker: it hands over the one picture chosen, so no permission is asked. */
  void pickPicture(int what) {
    Intent i = new Intent(Build.VERSION.SDK_INT >= 33 ? MediaStore.ACTION_PICK_IMAGES : Intent.ACTION_GET_CONTENT).setType("image/*");
    try { startActivityForResult(i, what); }
    catch (ActivityNotFoundException e) { Toast.makeText(this, "Could not open the picture picker", Toast.LENGTH_SHORT).show(); }
  }
  @Override protected void onActivityResult(int what, int result, Intent d) {
    super.onActivityResult(what, result, d);
    if (result != RESULT_OK || d == null || d.getData() == null) return;
    Uri from = d.getData(); Games.Game g = dressing;
    if (what == WALL) take(() -> { walls.take(from); return () -> { walls.choose(Walls.OWN); shelf.changed(); }; });
    else if (what == FACE) take(() -> { Bitmap b = square(from, 160); keepAvatar(b); return () -> { shelf.avatar = b; shelf.invalidate(); }; }); // small: it is drawn 80 wide
    else if (g != null) take(() -> { covers.take(g, from); return () -> {}; });
  }
  /** Reads a picture, and gives what is to be done then on the main thread. */
  private interface Taking { Runnable take() throws IOException; }
  private void take(Taking t) {
    new Thread(() -> {
      Runnable then = () -> Toast.makeText(this, "Could not read this picture", Toast.LENGTH_SHORT).show();
      try { then = t.take(); } catch (IOException | RuntimeException | OutOfMemoryError e) { android.util.Log.w("Home", e); }
      ui.post(then);
    }).start();
  }
  /** The middle of a picture, n wide and high. */
  private Bitmap square(Uri from, int n) throws IOException {
    return ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), from), (d, info, s) -> {
      float k = n / (float) Math.min(info.getSize().getWidth(), info.getSize().getHeight());
      int w = Math.max(n, Math.round(info.getSize().getWidth() * k)), h = Math.max(n, Math.round(info.getSize().getHeight() * k));
      d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
      d.setTargetSize(w, h);
      d.setCrop(new Rect((w - n) / 2, (h - n) / 2, (w - n) / 2 + n, (h - n) / 2 + n));
    });
  }

  // ---- What there is

  private final LauncherApps.Callback changes = new LauncherApps.Callback() {
    @Override public void onPackageRemoved(String p, UserHandle u) { load(); }
    @Override public void onPackageAdded(String p, UserHandle u) { load(); }
    @Override public void onPackageChanged(String p, UserHandle u) { load(); }
    @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { load(); }
    @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { load(); }
  };
  /** Reads the apps off the main thread; only the newest reading is shown. */
  private void load() {
    final int mine = ++loads;
    new Thread(() -> {
      List<App> found = new ArrayList<>();
      for (LauncherActivityInfo i : launcher.getActivityList(null, android.os.Process.myUserHandle())) {
        if (i.getComponentName().getPackageName().equals(getPackageName())) continue;
        App a = new App();
        a.cn = i.getComponentName(); a.key = a.cn.flattenToString(); a.user = i.getUser(); a.name = i.getLabel().toString();
        a.tile = Tiles.tile(i.getIcon(480)); a.back = Tiles.backdrop(a.tint = Tiles.tint(a.tile));
        found.add(a);
      }
      ui.post(() -> { if (mine != loads) return; installed.clear(); installed.addAll(found); sort(); });
    }).start();
  }
  private int finds;
  /** Looks through the games' folders, off the main thread; what was there keeps its tile. */
  private void findGames() {
    final int mine = ++finds;
    new Thread(() -> {
      boolean allowed = Games.allowed();
      List<Games.Game> found = allowed ? drive.merge(Games.scan()) : new ArrayList<>();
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
          games.add(a);
        }
        if (!allowed) games.add(asking());
        ratings.key(rawg);
        sort(); rate(); tidy();
        quick.drive = drive.linked(); shelf.look();
        drive.look(60_000, false);
        arrived();
      });
    }).start();
  }
  /** Until Android lets the launcher see the games' folders, a tile that asks for it. */
  private App asking() {
    App a = new App();
    a.key = "ask"; a.name = "Show my games";
    a.tile = Covers.named(a.name, "Press to allow", 0xFF2A55B8); a.back = Tiles.backdrop(0xFF2A55B8);
    a.act = () -> {
      try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))); }
      catch (ActivityNotFoundException e) { settings(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION); }
    };
    return a;
  }
  boolean haveGames() { for (App a : games) if (a.game != null) return true; return false; }
  private void sort() {
    apps.clear(); apps.addAll(games); apps.addAll(installed);
    for (App a : apps) { a.used = used.getLong(a.key, 0); a.pin = pins.getLong(a.key, App.NO_PIN); }
    Collator byName = Collator.getInstance();
    apps.sort((a, b) -> a.pin != b.pin ? Long.compare(a.pin, b.pin) : a.used != b.used ? Long.compare(b.used, a.used)
        : (a.cn == null) != (b.cn == null) ? (a.cn == null ? -1 : 1) : byName.compare(a.name, b.name)); // games before apps never opened
    shelf.refresh();
  }
  /** When a game first showed up here. */
  long seen(App a) {
    SharedPreferences s = getSharedPreferences("seen", 0);
    long t = s.getLong(a.key, 0);
    if (t == 0) s.edit().putLong(a.key, t = System.currentTimeMillis()).apply();
    return t;
  }
  boolean hack(Games.Game g) { return hacks.of(g) != null; }
  /** One number for how good a game is, the critics' and the players' together; -1 for what nobody rated, or fewer players than that and no critic. */
  double worth(Games.Game g, int least) { Ratings.Score r = ratings.have(g); return r == null || r.none() || r.critics < 0 && r.votes < least ? -1 : r.critics < 0 ? r.stars * 20 : r.votes == 0 ? r.critics : (r.critics + r.stars * 20) / 2; }
  /** What is known of a game, under its name. */
  String about(App a) {
    Games.Game g = a.game;
    int st = g.here ? Drive.NO : drive.state(a.key);
    if (st == Drive.COMES && drive.all() > 0) return Games.size(drive.got()) + " of " + Games.size(drive.all());
    if (st != Drive.NO) return "Waiting to download…";
    List<String> l = new ArrayList<>();
    Ratings.Score s = ratings.of(g);
    if (s != null && !s.kind.isEmpty()) l.add(s.kind);
    if (s != null && s.year != 0) l.add(String.valueOf(s.year));
    String size = g.size > 0 ? Games.size(g.size) : null, played = a.used == 0 ? "Not played yet" : "Played " + day(a.used).toLowerCase(Locale.getDefault());
    if (a.used == 0 && size != null) l.add(size);
    l.add(played);
    if (times.of(a.key) >= 60_000) l.add(Times.words(times.of(a.key)));
    if (a.used > 0 && size != null) l.add(size);
    return String.join("  ·  ", l);
  }

  private void rate() {
    List<Games.Game> l = new ArrayList<>();
    for (App a : games) if (a.game != null) l.add(a.game);
    ratings.all(l);
    new Thread(() -> { if (hacks.look(drive.ratings("hacks"))) ui.post(() -> { covers.anew(); ratings.anew(); shelf.refresh(); }); }).start();
  }
  /** The covers that stay whatever happens: of the favorites, and of what was played last. */
  private void tidy() {
    List<Games.Game> home = new ArrayList<>();
    int n = 0;
    for (App a : apps) if (a.game != null && (a.pinned() || a.used > 0 && n++ < KEPT)) home.add(a.game); // in the home screen's order
    covers.tidy(home);
  }

  // ---- Google Drive

  private String wanted, came, trouble; // the game the player pressed and waits for; the one that has come; what went wrong the last time
  private int tries; // of keeping the saves, since the player came back
  private long kept; // when that was last
  private final Runnable keepSaves = () -> { if (online()) { kept = SystemClock.uptimeMillis(); drive.saves(notes, times); } };
  private final Drive.Told fromDrive = new Drive.Told() {
    @Override public void listed() { findGames(); }
    @Override public void checked(int fresh, boolean reached, boolean asked) {
      shelf.look(); shelf.invalidate();
      if (fresh > 0) tell("Google Drive", fresh + (fresh == 1 ? " new game" : " new games"));
      else if (asked) tell("Google Drive", reached ? "Nothing new, all up to date" : "Could not reach it, check the Wi-Fi");
    }
    @Override public void pictured() { covers.anew(); rate(); }
    @Override public void tight() { covers.lighten(); }
    @Override public void moved() { shelf.setKeepScreenOn(drive.busy()); shelf.invalidate(); } // asleep, the Wi-Fi would go too
    @Override public void came(String key) { came = key; moved(); findGames(); }
    @Override public void failed(Games.Game g, String why) { moved(); tell(g.title, why); }
    @Override public void cleared(String title) { findGames(); tell(title, "Removed from the Portal to make room"); }
    @Override public void saved(int down, String failed) {
      if (failed != null) {
        if (++tries < 3) { ui.removeCallbacks(keepSaves); ui.postDelayed(keepSaves, 20_000); return; } // most often the Wi-Fi, just for a moment
        if (trouble == null) tell("Saves not synced", "Will try again after you play"); // told once
      }
      else if (down > 0) tell("Saves updated", down + (down == 1 ? " save from Google Drive" : " saves from Google Drive"));
      trouble = failed;
    }
    private void tell(String title, String text) { shelf.note.show(title, text, Note.GAME); }
  };
  /** The sync button: what is new in Google Drive, and the saves, now. */
  void syncNow() {
    if (!drive.linked() || drive.checking()) return;
    feel.play(Feel.PRESS);
    if (!online()) { fromDrive.checked(0, false, true); return; }
    covers.retry(); ratings.retry();
    drive.look(0, true);
    tries = 0; ui.removeCallbacks(keepSaves); keepSaves.run();
  }
  /** What the page of play time shows besides the times: the saves are read, and there may be newer words. */
  void reread() {
    new Thread(() -> { notes.read(times); shelf.post(shelf::invalidate); }).start();
    if (SystemClock.uptimeMillis() - kept > 300_000) keepSaves.run();
  }
  /** A game has come in: it opens if the player is still waiting at it. */
  private void arrived() {
    String key = came;
    came = null;
    if (key == null) return;
    for (App a : games) if (a.key.equals(key) && a.game != null && a.game.here) {
      if (key.equals(wanted) && front && shelf.waitsAt(a)) play(a); else shelf.note.show(a.name, "Downloaded and ready to play", Note.GAME);
    }
  }

  // ---- What can be done

  /** A pinned app stays in front of the others, in the order they were pinned; of the games they are the favorites. */
  void pin(App a) { if (a.pinned()) pins.edit().remove(a.key).apply(); else pins.edit().putLong(a.key, System.currentTimeMillis()).apply(); sort(); }
  void playLater(App a) { if (later.contains(a.key)) later.edit().remove(a.key).apply(); else later.edit().putLong(a.key, System.currentTimeMillis()).apply(); shelf.refresh(); }
  void refreshArt(Games.Game g) {
    if (!online()) { Toast.makeText(this, "This needs Wi-Fi", Toast.LENGTH_SHORT).show(); return; }
    covers.refresh(g); ratings.refresh(g); film.again();
  }
  void details(App a) {
    try { launcher.startAppDetailsActivity(a.cn, a.user, null, null); }
    catch (RuntimeException e) { Toast.makeText(this, "Could not open the app's page", Toast.LENGTH_SHORT).show(); }
  }
  void settings(String action) {
    try { startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
    catch (ActivityNotFoundException e) { missing(this); }
  }
  void open(App a) {
    if (a.act != null) { a.act.run(); return; }
    if (a.game != null) { play(a); return; }
    try { launcher.startMainActivity(a.cn, a.user, null, android.app.ActivityOptions.makeCustomAnimation(this, R.anim.come, R.anim.stay).toBundle()); overridePendingTransition(R.anim.come, R.anim.stay); went(a); }
    catch (RuntimeException e) { Toast.makeText(this, "Could not open " + a.name, Toast.LENGTH_SHORT).show(); }
  }
  /** Starts it without Android's own slide, which has a grey edge: the page fades to the dark here, and out of that it comes. */
  private void softly(Intent i) { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION), android.app.ActivityOptions.makeCustomAnimation(this, R.anim.come, R.anim.stay).toBundle()); overridePendingTransition(R.anim.come, R.anim.stay); }
  private void went(App a) { opened = true; used.edit().putLong(a.key, System.currentTimeMillis()).apply(); shelf.leave(); }

  private Intent again; // the game just sent to RetroArch
  private long sent;
  private void play(App a) {
    if (a.game.here && !a.game.file.exists()) { findGames(); return; } // gone since it was last looked at
    if (!a.game.here) {
      if (drive.state(a.key) != Drive.NO) return;
      if (!online()) { Toast.makeText(this, "This game needs Wi-Fi to download", Toast.LENGTH_LONG).show(); return; }
      wanted = a.key;
      drive.fetch(a.game);
      return;
    }
    wanted = null;
    Intent i = Games.intent(this, a.game);
    if (i == null) { Toast.makeText(this, "Install " + Games.needs(a.game) + " first", Toast.LENGTH_LONG).show(); return; }
    try {
      softly(i);
      again = a.game.sys.core != null ? i : null; sent = SystemClock.uptimeMillis();
      went(a);
      times.begin(a.key);
      if (later.contains(a.key)) later.edit().remove(a.key).apply(); // that is done
    } catch (RuntimeException e) {
      android.util.Log.w("Home", e);
      Toast.makeText(this, "Could not open " + a.name, Toast.LENGTH_SHORT).show();
    }
  }
  private boolean sending() { return again != null && SystemClock.uptimeMillis() - sent < 3000; }
  /** RetroArch with another game still open only closes itself when it is sent a new one, and counts on being asked twice. */
  private void playAgain() {
    Intent i = sending() ? again : null;
    again = null;
    if (i != null) ui.postDelayed(() -> { try { softly(i); } catch (RuntimeException e) { android.util.Log.w("Home", e); shelf.arrive(); } }, 350);
  }

  /** The helper has just been started, and with it the extra storage may have come back. */
  void admitted() { ui.postDelayed(this::findGames, 800); }
  void redraw() { shelf.look(); shelf.changed(); }
  private String version; // asked once
  String version() {
    if (version == null) try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { version = "0"; }
    return version;
  }
}
