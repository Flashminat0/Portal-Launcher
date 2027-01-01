package com.kyozx.portalhome;

import android.graphics.*;
import java.io.IOException;

/** Choosing a picture, for the player (the app's own and a few cats) or for the background; the last place is one from the Portal. */
final class Chooser extends Sheet {
  private static final int FACES = 9; // cats in faces.jpg, 160 wide each, side by side
  private final boolean wall; private final Bitmap[] l;
  Chooser(Shelf s, boolean wall) {
    super(s);
    this.wall = wall;
    l = new Bitmap[wall ? Walls.SCENES + 1 : FACES + 1];
    if (wall) { l[0] = Tiles.backdrop(Tiles.BLUE); for (int i = 1; i < l.length; i++) l[i] = Walls.scene(i, 320, 180); at = h.walls.pick(); } // the last place stands for a picture of one's own
    else {
      l[0] = BitmapFactory.decodeResource(h.getResources(), R.drawable.avatar);
      Bitmap all = BitmapFactory.decodeResource(h.getResources(), R.drawable.faces);
      for (int i = 0; i < FACES; i++) l[i + 1] = Bitmap.createBitmap(all, i * 160, 0, 160, 160);
    }
  }

  @Override int count() { return l.length + 1; }
  @Override void box(int i, RectF to) {
    if (wall) { float x = 386 + i % 4 * 292, y = s.tall / 2 - 128 + i / 4 * 208; to.set(x, y, x + 272, y + 153); }
    else { float x = 588 + i % 4 * 196, y = s.tall / 2 - 233 + i / 4 * 190; to.set(x, y, x + 156, y + 156); }
  }
  @Override void frame(RectF to) { if (wall) to.set(330, s.tall / 2 - 262, 1590, s.tall / 2 + 300); else to.set(530, s.tall / 2 - 359, 1390, s.tall / 2 + 357); }
  @Override boolean move(int dx, int dy) {
    int to = at + dx + dy * 4, last = count() - 1;
    if (dy > 0 && to > last && at / 4 < last / 4) to = last;
    if (to < 0 || to > last) return false;
    at = to;
    return true;
  }
  private String name(int i) {
    if (i == l.length) return Home.say("Trong máy", "On device");
    if (!wall) return Home.say("Ảnh ", "Picture ") + (i + 1);
    return (Home.vi() ? new String[] {"Theo app", "Núi đêm", "Hoàng hôn", "Cực quang", "Tinh vân", "Tối giản"}
        : new String[] {"App colour", "Night mountains", "Sunset", "Northern lights", "Nebula", "Plain dark"})[i];
  }
  @Override String spoken() { return name(at); }
  @Override void press(int i) {
    h.feel.play(Feel.PRESS);
    s.close();
    if (i == l.length) h.pickPicture(wall ? Home.WALL : Home.FACE);
    else if (wall) h.walls.choose(i);
    else try { s.avatar = l[i]; h.keepAvatar(i == 0 ? null : l[i]); } catch (IOException e) { android.util.Log.w("Home", e); }
    s.changed();
  }
  @Override void paint(Canvas c) {
    float round = wall ? 18 : 78;
    frame(b); pen.block(c, b, 32, 0xF21F2230);
    pen.text(c, wall ? Home.say("Chọn ảnh nền", "Choose a background") : Home.say("Chọn ảnh đại diện", "Choose your picture"), b.left + 58, b.top + 76, 38, Pen.LIGHT, Pen.WHITE);
    for (int i = 0; i < count(); i++) {
      box(i, b);
      if (i < l.length) pen.picture(c, l[i], b, round, 1);
      else {
        float x = b.centerX(), y = b.centerY() - (wall ? 0 : 16);
        pen.block(c, b, round, 0x26FFFFFF); pen.block(c, x - 20, y - 3, x + 20, y + 3, 3, Pen.WHITE); pen.block(c, x - 3, y - 20, x + 3, y + 20, 3, Pen.WHITE);
        if (!wall) pen.text(c, name(i), x, y + 52, 22, Pen.PLAIN, Pen.WHITE, Paint.Align.CENTER);
      }
      if (wall) pen.text(c, name(i), b.left + 4, b.bottom + 34, 23, Pen.PLAIN, i == at ? Pen.WHITE : 0xB3FFFFFF);
    }
    mark(c, 0, round, 0);
  }
}
