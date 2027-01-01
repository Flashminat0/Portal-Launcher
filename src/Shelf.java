package com.kyozx.portalhome;

import android.graphics.*;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.*;
import java.util.*;

/** Everything on the home screen: the moving background, the bar with the three tabs, the page under it and what may lie over that. Here the presses
 *  come in and are handed on, and here the parts are put together. Sizes are the console's, for a picture 1920 wide, scaled by u. */
final class Shelf extends View {
  static final int YOU = 0, GAMES = 1, APPS = 2, PANEL = 3; // the bar: three tabs, and the sign of the quick controls
  final Home h; final Pen pen = new Pen(); final Motion motion = new Motion(); final Note note;
  Bitmap avatar;
  float tall = 1080; private float u = 1;
  private final You you; private final Library games, apps; private final Past past;
  private Page page;
  int tab, barAt = PANEL; boolean bar; // the player is in the bar
  private Sheet sheet, leaving; // what lies over the page; and the one before it, on its way out
  private boolean locked, dragging;

  Shelf(Home h) {
    super(h);
    this.h = h;
    avatar = h.avatar();
    note = new Note(this);
    page = you = new You(this); games = new Library(this, true); apps = new Library(this, false); past = new Past(this);
    pages.to(you, 0);
    setFocusable(true); setFocusableInTouchMode(true); setDefaultFocusHighlightEnabled(false); requestFocus();
  }

  // ---- Where the player is

  void woke() { touched = wokeAt = SystemClock.uptimeMillis(); invalidate(); }
  boolean locked() { return locked; }
  boolean atHome() { return !locked && page == you; }
  /** At once: this is the first picture after a wake. */
  void lock() { sheet = leaving = null; note.gone(); locked = true; h.remember(); Home.welcome.ready(this::invalidate); changed(); }
  /** The first place of the first page, with nothing over it. */
  void home() {
    if (locked) { locked = false; arrive(); }
    close(); bar = false; you.first();
    turn(you, page == past ? -2 : -1); tab = YOU;
    changed();
  }
  void back() {
    if (sheet != null) { h.feel.play(Feel.BACK); close(); changed(); return; }
    if (bar) bar = false;
    else if (!page.back()) {
      if (page == you) return;
      turn(you, page == past ? -2 : -1); tab = YOU;
    }
    h.feel.play(Feel.BACK);
    changed();
  }
  /** The lists again after the apps, their order or their place changed; what was picked stays picked. */
  void refresh() { pen.forget(); you.fill(); games.fill(); apps.fill(); past.fill(); changed(); }
  /** Whether the player is still at a game that has just come. */
  boolean waitsAt(App a) { App c = page.current(); return !locked && sheet == null && !bar && c != null && c.key.equals(a.key); }
  private void turn(Page to, int way) { if (to == page) return; page = to; pages.to(to, way); risen = motion.now; }
  private void tab(int t) {
    boolean same = t == tab && page != past;
    h.feel.play(same ? Feel.END : Feel.TAB);
    bar = false;
    if (!same) {
      Library l = t == GAMES ? games : t == APPS ? apps : null;
      if (l != null) l.enter();
      turn(l == null ? you : l, t == tab ? -2 : t > tab ? 1 : -1);
      tab = t;
      if (t == GAMES && h.online()) h.drive.look(60_000, false);
    }
    changed();
  }
  void openPast() { h.feel.play(Feel.OPEN); past.enter(); turn(past, 2); changed(); h.reread(); }

  /** Something else is shown: its colours behind it, and its name for who cannot see it. */
  void changed() {
    App a = sheet instanceof Menu && ((Menu) sheet).of != null ? ((Menu) sheet).of : page.behind();
    Bitmap want = locked ? Home.welcome.game() != null ? h.covers.back(Home.welcome.game()) : gold : h.walls.now != null ? h.walls.now : a == null ? blue : a.game != null ? h.covers.back(a.game) : a.back != null ? a.back : blue;
    if (want != back) { if (fade > 0.4f) before = back; back = want; turned = motion.now; fade = 0; }
    setContentDescription(locked ? Home.welcome.spoken() : sheet != null ? sheet.spoken() : bar ? barAt == PANEL ? Home.say("Điều khiển nhanh", "Quick controls") : name(barAt) : page.current() != null ? page.current().name : page.spoken());
    invalidate();
  }

  // ---- Over the page

  void open(Sheet n) { if (sheet != null) leaving = sheet; sheet = n; changed(); }
  void close() { if (sheet == null) return; leaving = sheet; sheet = null; }
  /** Home pressed: at the start already it opens the quick controls, as the console's button does. */
  void homeKey(boolean here) { if (here && page == you && (sheet == null || sheet instanceof Panel)) panel(sheet == null); else home(); }
  private void panel(boolean open) { h.feel.play(open ? Feel.OPEN : Feel.BACK); if (open) { note.gone(); open(new Panel(this)); } else { close(); changed(); } }
  /** What this system can open may be another now. */
  void look() { h.quick.look(); if (sheet instanceof Panel) ((Panel) sheet).look(); }
  private void filters() { h.feel.play(Feel.OPEN); open(new Filters(this, games)); }
  private void menu(App a) { h.feel.play(Feel.OPEN); open(new Menu(this, a, a.name, () -> items(a))); }
  /** What can be done with an app, or a game. */
  private List<Menu.Item> items(App a) {
    List<Menu.Item> l = new ArrayList<>();
    Runnable open = () -> h.open(a);
    if (a.game == null) {
      l.add(item(Home.say("Mở", "Open"), open));
      if (a.act != null) return l;
      l.add(item(a.pinned() ? Home.say("Bỏ ghim", "Unpin") : Home.say("Ghim lên đầu", "Pin to the front"), () -> h.pin(a)));
      l.add(item(Home.say("Thông tin, gỡ app", "Info, uninstall"), () -> h.details(a)));
      return l;
    }
    l.add(item(a.game.here ? Home.say("Chơi", "Play") : Home.say("Tải về và chơi", "Download and play"), open));
    l.add(item(a.pinned() ? Home.say("Bỏ khỏi yêu thích", "Remove from favorites") : Home.say("Thêm vào yêu thích", "Add to favorites"), () -> h.pin(a)));
    l.add(item(h.later.contains(a.key) ? Home.say("Bỏ khỏi chơi sau", "Remove from play later") : Home.say("Để chơi sau", "Play later"), () -> h.playLater(a)));
    l.add(item(Home.say("Chọn ảnh bìa", "Choose a picture"), () -> h.pickCover(a.game)));
    l.add(item(Home.say("Tải lại hình ảnh", "Refresh artwork"), () -> h.refreshArt(a.game)));
    if (page == games) l.add(item(Home.say("Lọc và xếp…", "Filter and sort…"), this::filters));
    if (h.drive.state(a.key) != Drive.NO) l.add(item(Home.say("Dừng tải", "Stop the download"), () -> h.drive.stop(a.key)));
    else if (h.drive.canLeave(a.game)) l.add(item(Home.say("Xóa khỏi máy, vẫn còn trong Drive", "Remove from the Portal, keep in Drive"), () -> h.drive.leave(a.game)));
    return l;
  }
  private static Menu.Item item(String name, Runnable act) { return new Menu.Item(name, false, act); }

  // ---- The controller

  private int lockKey = -1;
  /** The welcome screen goes when the button is let go, or the game it goes on with would take the rest of the press for its own. */
  @Override public boolean onKeyUp(int k, KeyEvent e) {
    boolean mine = k == lockKey;
    lockKey = -1;
    if (!mine || !locked) return super.onKeyUp(k, e);
    if (!e.isCanceled()) h.unlock(Home.welcome.goesOn(k));
    return true;
  }
  @Override public boolean onKeyDown(int k, KeyEvent e) {
    touched = SystemClock.uptimeMillis(); invalidate();
    if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE) return super.onKeyDown(k, e);
    boolean first = e.getRepeatCount() == 0;
    if (locked) { if (first) lockKey = k; return true; }
    switch (k) {
      case KeyEvent.KEYCODE_DPAD_LEFT: step(-1, 0, !first); return true;
      case KeyEvent.KEYCODE_DPAD_RIGHT: step(1, 0, !first); return true;
      case KeyEvent.KEYCODE_DPAD_UP: step(0, -1, !first); return true;
      case KeyEvent.KEYCODE_DPAD_DOWN: step(0, 1, !first); return true;
      case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: if (first) press(); return true;
      case KeyEvent.KEYCODE_BUTTON_B: if (first) back(); return true;
      case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_MENU: if (first) options(); return true;
      case KeyEvent.KEYCODE_BUTTON_X: if (first && sheet == null) h.syncNow(); return true;
      case KeyEvent.KEYCODE_BUTTON_Y: if (first && (sheet == null || sheet instanceof Panel)) panel(sheet == null); return true;
      case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_BUTTON_R1: if (first && sheet == null) tab(Page.clamp(tab + (k == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1), PANEL)); return true;
      case KeyEvent.KEYCODE_BUTTON_L2: case KeyEvent.KEYCODE_BUTTON_R2: if (first && sheet == null && page == games) games.console(k == KeyEvent.KEYCODE_BUTTON_L2 ? -1 : 1); return true; // the next console
      case KeyEvent.KEYCODE_BUTTON_THUMBL: case KeyEvent.KEYCODE_BUTTON_THUMBR: if (first && sheet == null && page == games) filters(); return true; // the short way
      default: return super.onKeyDown(k, e);
    }
  }
  private void options() {
    if (sheet instanceof Menu || sheet instanceof Filters) { back(); return; }
    if (sheet != null) return;
    App a = bar ? null : page.current();
    if (a != null && page.takesMenu()) menu(a); else if (page == games) filters();
  }
  private void step(int dx, int dy, boolean held) {
    int sound;
    if (sheet != null) sound = sheet.move(dx, dy) ? Feel.MOVE : Feel.END;
    else if (!bar) sound = page.move(dx, dy);
    else {
      int to = dy == 0 ? Page.clamp(barAt + dx, PANEL + 1) : barAt;
      sound = dy > 0 || to != barAt ? Feel.MOVE : Feel.END;
      bar = dy <= 0; barAt = to;
    }
    if (sound == Page.NOTHING) return;
    if (sound == Feel.MOVE || !held) h.feel.play(sound); // held at the end: one bump, not a rattle
    if (sound == Feel.MOVE) changed();
  }
  private void press() {
    pushed = motion.now; pushedOn = sheet;
    if (sheet != null) sheet.press(sheet.at);
    else if (!bar) page.press();
    else if (barAt < PANEL) tab(barAt);
    else panel(true);
    invalidate();
  }
  void open(App a) { h.feel.play(Feel.PRESS); h.open(a); }

  // ---- A finger

  private final GestureDetector touch = new GestureDetector(getContext(), new GestureDetector.SimpleOnGestureListener() {
    @Override public boolean onDown(MotionEvent e) { return true; }
    @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
      if (locked) return true;
      if (sheet != null) { sheet.slide(b.getX() / u, b.getY() / u); return true; }
      dragging = true;
      page.drag(a.getX() / u, a.getY() / u, dx / u, dy / u);
      invalidate();
      return true;
    }
    @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
      if (locked) h.unlock(false); else if (sheet == null) page.fling(vx / u, vy / u);
      return true;
    }
    @Override public boolean onSingleTapUp(MotionEvent e) { tap(e.getX() / u, e.getY() / u); return true; }
    @Override public void onLongPress(MotionEvent e) {
      if (locked || sheet != null || !page.pick(e.getX() / u, e.getY() / u) || page.current() == null || !page.takesMenu()) return;
      performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
      menu(page.current());
    }
  });
  @Override public boolean onTouchEvent(MotionEvent e) {
    touched = SystemClock.uptimeMillis();
    boolean done = touch.onTouchEvent(e);
    if (dragging && (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL)) { dragging = false; page.drop(); changed(); }
    return done;
  }
  private void tap(float x, float y) {
    if (locked) { h.unlock(Home.welcome.goesOn(x, y)); return; }
    if (sheet != null) { sheet.tap(x, y); return; }
    for (int i = 0; i < box.length; i++) if (box[i].contains(x, y)) { if (i < PANEL) tab(i); else panel(true); return; }
    page.tap(x, y);
  }

  // ---- The picture

  private final Motion.Swap pages = motion.new Swap(340, 90, 0.05f);
  private final Motion.Layer top = new Motion.Layer();
  private final Motion.Spring away = motion.new Spring(13, 0.004f); // 1 when a game or an app has the screen
  private double risen, pushed, turned; private Sheet pushedOn;
  private boolean leaves; private long left;
  private boolean stale = true, restless; // something is another than in the last picture; something in it moves by itself
  private final Bitmap blue = Tiles.backdrop(Tiles.BLUE), gold = Tiles.backdrop(0xFF4A3D3A);
  private Bitmap back = blue, before = blue; private float fade = 1;
  private final Paint p = pen.p; private final RectF r = new RectF(), wide = new RectF();
  private double flow = 20; private long drawn, wokeAt, touched = SystemClock.uptimeMillis(); // flow: how long the background has been moving, in seconds

  /** A game or an app opens: the page makes way for it. */
  void leave() { leaves = true; left = SystemClock.uptimeMillis(); invalidate(); }
  /** The player is here again. */
  void arrive() { leaves = false; away.jump(Math.max(0.55f, Math.min(0.9f, away.at))); risen = motion.now; invalidate(); }
  boolean leaves() { return leaves; }
  /** How much lower a row still is, as the rows come in one after the other. */
  float rise(int row) { return 44 * (1 - motion.since(risen + Math.min(row, 6) * 45, 460)); }
  /** What is pressed gives way for a moment. on: what it lies on, null for the page. */
  float push(Sheet on) {
    float k = (float) (motion.now - pushed) / 230;
    if (pushed <= 0 || pushedOn != on || k >= 1) return 0;
    motion.more();
    return 0.04f * (float) Math.sin(Math.PI * k);
  }
  /** The colour of what is still to come: it breathes. */
  int breath() { restless = true; return Math.round(30 + 22 * (float) Math.sin(flow * 3.6)) << 24 | 0xFFFFFF; }

  Bitmap face(App a) { return a.game != null ? h.covers.tile(a.game) : a.tile; }
  /** A cover or an app's picture. One that has just come shows little by little. */
  void tile(Canvas c, App a, RectF b, float round) {
    Bitmap is = face(a), had = a.game == null ? null : h.covers.before(a.game);
    float k = had == null ? 1 : h.covers.age(a.game) / 260;
    if (k < 1) { motion.more(); pen.picture(c, had, b, round, 1); }
    pen.picture(c, is, b, round, Motion.ease(k));
    if (a.game == null || a.game.here || a.gone()) return;
    int st = h.drive.state(a.key); float z = b.width() / 236;
    if (st == Drive.NO) pen.far(c, b, round, z); else pen.part(c, b, round, z, st == Drive.COMES ? h.drive.part() : -1);
  }
  /** A heart on a favorite, a clock on what is for later, a pin on an app in front. */
  void marks(Canvas c, App a, float x, float y, float k) {
    if (a.game == null) { if (a.pinned()) pen.pin(c, x, y - 3); return; }
    if (a.pinned()) { pen.heart(c, x, y, k); x -= 44 * k; }
    if (h.later.contains(a.key)) pen.clock(c, x, y, k);
  }

  @Override public void invalidate() { stale = true; super.invalidate(); }
  private final Runnable next = this::beat;
  private boolean passed;
  private void beat() { if (passed) super.invalidate(); else { passed = true; postOnAnimation(next); } }
  /** Every other picture of the screen is enough for what moves slowly; one at a time, however many were asked for. Only the background is drawn anew. */
  private void soon() { removeCallbacks(next); passed = false; postOnAnimation(next); }
  /** Whether the player is there. Left alone for three minutes, or not looked at, the background rests. */
  private boolean calm() { return h.front && SystemClock.uptimeMillis() - touched < 180_000; }

  @Override protected void onDraw(Canvas c) {
    u = getWidth() / 1920f; tall = getHeight() / u;
    boolean anew = stale || restless;
    stale = restless = false;
    motion.begin();
    long at = SystemClock.uptimeMillis();
    flow += Math.min(60, at - drawn) / 1000.0; drawn = at; // it goes on from where it rested
    c.save(); c.scale(u, u);
    if (locked) {
      float since = (at - wokeAt) / 1000f;
      h.film.at(null); h.tune.want(false);
      Home.welcome.draw(c, tall, since, flow, gold);
      c.restore();
      if (since < 2) postInvalidateOnAnimation(); else if (since < Welcome.LIVELY) soon(); // then still, should the screen be kept on
      return;
    }
    if (leaves && h.front && at - left > 4000) arrive(); // it did not open after all
    float gone = away.go(leaves ? 1 : 0);
    ground(c);
    if (gone > 0) c.drawColor(Math.round(0xE6 * gone) << 24);
    c.save(); c.scale(1 + 0.06f * gone, 1 + 0.06f * gone, 960, tall / 2);
    shown = 1 - gone;
    pages.draw(c, tall, anew, shown, k -> page.draw(k));
    c.restore();
    top.look(shown, 0, 1); top.draw(c, tall, anew, this::bar);
    if (leaving != null) { leaving.draw(c, anew, true); if (leaving.in.at <= 0) leaving = null; }
    if (sheet != null) sheet.draw(c, anew, false);
    note.draw(c);
    c.restore();
    h.film.at(h.front && !leaves && sheet == null && !note.there() && !h.drive.busy() && page.still() && page.current() != null ? page.current().game : null);
    h.tune.want(h.awake && !leaves && calm() && !h.film.loud());
    if (motion.goes()) postInvalidateOnAnimation(); else if (h.film.moving() || calm()) soon();
  }
  private float shown = 1;
  /** The picture or the colours behind everything, drifting slowly, with the game's scenes and the silk over it. */
  private void ground(Canvas c) {
    fade = motion.since(turned, 480);
    wide.set(-100 + 80 * (float) Math.sin(flow / 9), -60 + 45 * (float) Math.sin(flow / 7 + 1), 0, 0); wide.right = wide.left + 2120; wide.bottom = wide.top + tall + 120;
    p.setShader(null); p.setColor(Pen.WHITE);
    h.film.draw(c, p, tall, u);
    float seen = h.film.shown();
    if (seen > 0) h.film.ground(c, p, back, tall, wide);
    else {
      if (fade < 1) c.drawBitmap(before, null, wide, p);
      p.setAlpha(Math.round(255 * fade)); c.drawBitmap(back, null, wide, p); p.setAlpha(255);
    }
    if (h.walls.now == null) Home.welcome.silk.draw(c, p, tall, flow, 1 - 0.45f * seen);
  }

  // ---- The bar

  private final RectF[] box = {new RectF(), new RectF(), new RectF(), new RectF(1380, 24, 1456, 100)};
  private final Motion.Spring[] near = {motion.new Spring(18, 0.004f), motion.new Spring(18, 0.004f), motion.new Spring(18, 0.004f)};
  private final Motion.Spring lit = motion.new Spring(20, 0.004f);
  private final Motion.Glide mark = motion.new Glide(22, 2000);
  private String clock = ""; private long minute;
  private static String name(int tab) { return tab == YOU ? Home.say("Cho bạn", "For you") : tab == GAMES ? Home.say("Trò chơi", "Games") : Home.say("Ứng dụng", "Apps"); }
  private void bar(Canvas c) {
    float x = 95;
    for (int i = 0; i < PANEL; i++) { float w = pen.wide(name(i), 36, Pen.MEDIUM); box[i].set(x - 24, 24, x + w + 24, 100); x += w + 76; } // each tab as wide as its word
    r.set(box[barAt]); r.inset(6, 6);
    float on = lit.go(bar ? 1 : 0);
    if (on == 0) mark.jump(r); else { RectF m = mark.go(r); pen.block(c, m, 32, Pen.white(0.15f * on)); pen.ring(c, m, 32, on); }
    for (int i = 0; i < PANEL; i++) { float k = near[i].go(tab == i ? 1 : 0); pen.text(c, name(i), box[i].left + 24, 73, 36, k > 0.5f ? Pen.MEDIUM : Pen.PLAIN, Pen.white(Pen.mix(0.5f, 1, k))); }
    // the quick controls: two sliders
    x = box[PANEL].centerX();
    pen.stroke(c, x - 18, 53, x + 18, 53, 4, Pen.WHITE); pen.stroke(c, x - 18, 71, x + 18, 71, 4, Pen.WHITE);
    pen.dot(c, x + 7, 53, 7, Pen.WHITE); pen.dot(c, x - 7, 71, 7, Pen.WHITE);
    if (h.updater.waiting() != null) pen.dot(c, x + 24, 44, 8, 0xFFFF4D4D); // a newer launcher waits in there
    long now = System.currentTimeMillis();
    if (now / 60_000 != minute || clock.isEmpty()) { minute = now / 60_000; clock = DateFormat.getTimeFormat(getContext()).format(new Date(now)); }
    float end = 1838 - pen.wide(clock, 37, Pen.LIGHT) - 44; // the battery ends here
    pen.wifi(c, end - 96 - pen.wide(h.battery + "%", 27, Pen.PLAIN), 73, h.wifi ? Pen.WHITE : 0x55FFFFFF); // faint without a network
    if (h.battery >= 0) pen.battery(c, end, h.battery, h.charging);
    pen.text(c, clock, 1838, 74, 37, Pen.LIGHT, Pen.WHITE, Paint.Align.RIGHT);
  }
  /** The hour may be written another way now. */
  void clockAgain() { clock = ""; }
}
