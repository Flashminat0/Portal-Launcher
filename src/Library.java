package com.kyozx.portalhome;

import android.content.SharedPreferences;
import android.graphics.*;
import java.text.Collator;
import java.util.*;

/** All the games, of every console or of one, or all the apps: covers in rows of eight. */
final class Library extends Page {
  private static final int COLS = 8;
  private static final float TOP = 478, SIZE = 198, W = 219, H = 219, CLIP = 446;
  static final int ALL = 0, HERE = 1, AWAY = 2, LOVED = 3, LATER = 4; // what is shown
  static final int NAME = 0, RECENT = 1, LARGE = 2, RATED = 3;         // its order
  private final boolean games;
  private final List<App> all = new ArrayList<>();
  private final List<String> tabs = new ArrayList<>(); // all, and the consoles there are games of
  private final List<RectF> tabBox = new ArrayList<>();
  private final SharedPreferences kept;
  private String wanted, tab; private int show, order;
  private boolean inTabs; // the player is at the consoles, over the covers
  private int sel; private boolean held;
  private final Motion.Spring scroll = m.new Spring(15, 0.3f), lit = m.new Spring(20, 0.004f), tabLit = m.new Spring(20, 0.004f);
  private final Motion.Glide ring = m.new Glide(22, W * 2.4f), chip = m.new Glide(20, 2000);
  private final Motion.Swap list = m.new Swap(300, 70, 0);
  private final RectF b = new RectF();

  Library(Shelf s, boolean games) {
    super(s);
    this.games = games;
    kept = h.getSharedPreferences("library", 0);
    wanted = tab = kept.getString("tab", "all"); show = kept.getInt("show", ALL); order = kept.getInt("order", NAME);
  }

  @Override App current() { return inTabs || all.isEmpty() ? null : all.get(sel); }
  @Override App behind() { return all.isEmpty() ? null : all.get(sel); }
  @Override int place() { return sel * 2 + (inTabs ? 1 : 0); }
  @Override String spoken() { return Home.say("Thư viện", "Library"); }
  @Override boolean takesMenu() { return true; }
  @Override boolean still() { return super.still() && !inTabs; }
  private boolean consoles() { return games && tabs.size() > 2; }
  /** The consoles' row is only over the games: elsewhere everything stands higher. */
  private float up() { return consoles() ? 0 : 96; }
  private float gridUp() { return games ? up() : 212; }

  // The list
  @Override void fill() {
    App at = behind();
    tabs.clear(); all.clear();
    if (games) {
      tabs.add("all");
      for (Games.Sys y : Games.ALL) for (App a : h.apps) if (a.game != null && a.game.sys == y) { tabs.add(y.id); break; }
      tab = tabs.contains(wanted) ? wanted : "all"; // the one chosen last, once its games are there
    }
    for (App a : h.apps) if (games ? a.game != null && (tab.equals("all") || a.game.sys.id.equals(tab)) && shown(a, show) : a.cn != null) all.add(a);
    all.sort(by());
    if (all.isEmpty() && consoles()) inTabs = true;
    int i = -1;
    if (at != null) for (int n = 0; n < all.size(); n++) if (all.get(n).key.equals(at.key)) i = n;
    sel = i >= 0 ? i : clamp(sel, Math.max(1, all.size()));
  }
  private boolean shown(App a, int show) { return show == ALL || show == HERE && a.game.here || show == AWAY && !a.game.here || show == LOVED && a.pinned() || show == LATER && h.later.contains(a.key); }
  private Comparator<App> by() {
    Collator names = Collator.getInstance();
    Comparator<App> name = (a, z) -> names.compare(a.name, z.name);
    if (!games) return Comparator.comparingLong((App a) -> a.pin).thenComparing(name);
    switch (order) {
      case RECENT: return Comparator.comparingLong((App a) -> -a.used).thenComparing(name);
      case LARGE: return Comparator.comparingLong((App a) -> -a.game.size).thenComparing(name);
      case RATED: return Comparator.comparingDouble((App a) -> -worth(a.game)).thenComparing(name);
      default: return name;
    }
  }
  /** One number for the order: the critics' and the players' together; what nobody rated comes last. */
  private double worth(Games.Game g) { Ratings.Score r = h.ratings.have(g); return r == null || r.none() ? -1 : r.critics < 0 ? r.stars * 20 : r.votes == 0 ? r.critics : (r.critics + r.stars * 20) / 2; }
  /** The list from its start, after what is in it or its order is another. */
  private void again() { all.clear(); sel = 0; scroll.jump(0); fill(); come(); }
  void enter() { inTabs = false; again(); }

  void console(int by) { int to = tabs.indexOf(tab) + by; s.bar = false; inTabs = false; console(to < 0 || to >= tabs.size() ? tab : tabs.get(to)); }
  private void console(String id) {
    h.feel.play(id.equals(tab) ? Feel.END : Feel.TAB);
    if (id.equals(tab)) return;
    list.to(id + show + order, tabs.indexOf(id) > tabs.indexOf(tab) ? 1 : -1);
    wanted = id; kept.edit().putString("tab", id).apply();
    again();
  }
  static String shows(int i) { return new String[] {Home.say("Tất cả trò chơi", "All games"), Home.say("Trong máy", "On this Portal"), Home.say("Trong Google Drive", "In Google Drive"), Home.say("Yêu thích", "Favorites"), Home.say("Chơi sau", "Play later")}[i]; }
  static String orders(int i) { return new String[] {Home.say("Tên", "Name"), Home.say("Chơi gần đây", "Last played"), Home.say("Dung lượng", "Size"), Home.say("Đánh giá", "Rating")}[i]; }
  int show() { return show; }
  int order() { return order; }
  /** How many games of this console there would be. */
  int count(int show) { int n = 0; for (App a : h.apps) if (a.game != null && (tab.equals("all") || a.game.sys.id.equals(tab)) && shown(a, show)) n++; return n; }
  void view(int show, int order) {
    if (show == this.show && order == this.order) return;
    this.show = show; this.order = order;
    kept.edit().putInt("show", show).putInt("order", order).apply();
    again();
  }

  // Steps
  @Override int move(int dx, int dy) {
    int was = place();
    if (inTabs) {
      if (dy < 0) return toBar();
      if (dy == 0) { int to = tabs.indexOf(tab) + dx; console(to < 0 || to >= tabs.size() ? tab : tabs.get(to)); inTabs = true; return NOTHING; }
      if (!all.isEmpty()) inTabs = false;
    } else if (dy < 0 && sel < COLS) { if (!consoles()) return toBar(); inTabs = true; }
    else {
      int to = sel + dx + dy * COLS;
      if (dy > 0 && to >= all.size() && sel / COLS < (all.size() - 1) / COLS) to = all.size() - 1;
      if (to >= 0 && to < all.size()) sel = to;
    }
    return was == place() ? Feel.END : Feel.MOVE;
  }
  @Override void press() { if (!inTabs) super.press(); else if (!all.isEmpty()) { h.feel.play(Feel.PRESS); inTabs = false; s.changed(); } }
  @Override boolean back() { if (!inTabs || all.isEmpty()) return false; inTabs = false; return true; }
  @Override boolean pick(float x, float y) {
    int col = (int) ((x - GX) / W), line = (int) Math.floor((y - TOP + gridUp() + scroll.at) / H), i = line * COLS + col;
    if (x < GX || col >= COLS || y < CLIP - gridUp() || line < 0 || i >= all.size()) return false;
    sel = i; inTabs = s.bar = false;
    come();
    return true;
  }
  @Override void tap(float x, float y) {
    if (consoles()) for (int i = 0; i < tabBox.size() && i < tabs.size(); i++) if (tabBox.get(i).contains(x, y)) { s.bar = false; inTabs = false; console(tabs.get(i)); return; }
    super.tap(x, y);
  }
  private float end() { return Math.max(0, TOP - gridUp() + (float) ((all.size() + COLS - 1) / COLS) * H - s.tall + 40); }
  @Override void drag(float x, float y, float dx, float dy) { held = true; scroll.jump(Math.max(0, Math.min(end(), scroll.at + dy))); }
  /** The picked one follows the finger, so the list stays where it was left. */
  @Override void drop() {
    if (!held) return;
    held = false;
    int line = Math.round(scroll.at / H);
    if (sel / COLS < line || sel / COLS > line + 1) sel = clamp(line * COLS + sel % COLS, Math.max(1, all.size()));
    come();
  }
  @Override void fling(float vx, float vy) { sel = clamp(sel + Math.round(-vy / 1500) * COLS, Math.max(1, all.size())); come(); }

  // The picture
  @Override void draw(Canvas c) {
    if (consoles()) tabs(c);
    App a = behind();
    if (a != null) head.draw(c, a.key, a.name, a.game != null ? h.about(a) : "", "", a.game, up());
    else head.draw(c, "", show == HERE ? Home.say("Chưa có trò chơi nào trong máy", "No games on this Portal yet") : show == LOVED ? Home.say("Chưa có trò chơi yêu thích", "No favorites yet") : show == LATER ? Home.say("Chưa có gì để chơi sau", "Nothing for later yet") : Home.say("Chưa có gì ở đây", "Nothing here yet"),
        games && show != ALL ? Home.say("Bấm Options để xem trò chơi khác.", "Press Options to see other games.") : "", "", null, up());
    if (!held) scroll.go(Math.max(0, Math.min(end(), (sel / COLS) * H - H * 0.5f)));
    lit.go(s.bar || inTabs ? 0 : 1);
    c.save(); c.clipRect(0, CLIP - gridUp(), 1920, s.tall);
    list.to(tab + show + order, 0);
    list.draw(c, s.tall, true, this::covers);
    c.restore();
  }
  private void covers(Canvas c) {
    if (all.isEmpty()) return;
    b.set(GX + sel % COLS * W, sel / COLS * H, 0, 0); b.right = b.left + SIZE; b.bottom = b.top + SIZE;
    RectF at = ring.go(b); // as it glides over them, the covers come forward a little
    float cx = at.left, cy = at.top;
    for (int pass = 0; pass < 2; pass++) for (int i = 0; i < all.size(); i++) { // the near ones last, over the others
      float x = GX + i % COLS * W, line = i / COLS * H, y = TOP - gridUp() + line - scroll.at + s.rise(i / COLS);
      float near = lit.at * Math.max(0, 1 - Math.max(Math.abs(cx - x) / W, Math.abs(cy - line) / H));
      if (near > 0 != (pass == 1) || y > s.tall || y + H < CLIP - gridUp()) continue;
      float more = SIZE * 0.045f * near - (i == sel ? s.push(null) * SIZE : 0), z = SIZE + 2 * more;
      x -= more; y -= more;
      if (near > 0.05f) pen.shadow(c, x, y, z, near);
      App a = all.get(i);
      b.set(x, y, x + z, y + z);
      s.tile(c, a, b, z * 0.1f);
      s.marks(c, a, x + z - 24, y + 24, 0.85f);
    }
    float more = SIZE * 0.045f * lit.at - s.push(null) * SIZE, y = TOP - gridUp() - scroll.at + s.rise(sel / COLS);
    b.set(cx - more, cy + y - more, cx + SIZE + more, cy + y + SIZE + more);
    pen.ring(c, b, b.width() * 0.1f, lit.at);
  }
  private void tabs(Canvas c) {
    float x = GX;
    while (tabBox.size() < tabs.size()) tabBox.add(new RectF());
    for (int i = 0; i < tabs.size(); i++) { // measured first: the mark lies under the words
      float w = pen.wide(name(tabs.get(i)), 26, Pen.MEDIUM) + 42;
      tabBox.get(i).set(x - 18, 126, x + w + 18, 180);
      x += w + 52;
    }
    RectF at = chip.go(tabBox.get(Math.max(0, tabs.indexOf(tab))));
    pen.block(c, at, 27, 0x24FFFFFF); pen.ring(c, at, 27, tabLit.go(inTabs && !s.bar ? 1 : 0));
    for (int i = 0; i < tabs.size(); i++) {
      RectF t = tabBox.get(i);
      float near = Math.max(0, 1 - Math.abs(at.centerX() - t.centerX()) / t.width());
      int color = Pen.white(Pen.mix(0.45f, 1, near));
      Signs.console(c, pen.p, tabs.get(i), t.left + 33, 153, 32, color);
      pen.text(c, name(tabs.get(i)), t.left + 60, 162, 26, near > 0.5f ? Pen.MEDIUM : Pen.PLAIN, color);
    }
    if (show != ALL) pen.text(c, shows(show), 1824, 162, 24, Pen.PLAIN, 0x99FFFFFF, Paint.Align.RIGHT); // why some are not here
  }
  private static String name(String id) {
    for (Games.Sys y : Games.ALL) if (y.id.equals(id)) return y.brief;
    return Home.say("Tất cả", "All");
  }
}
