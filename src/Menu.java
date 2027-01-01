package com.kyozx.portalhome;

import android.graphics.*;
import java.util.*;
import java.util.function.Supplier;

/** A short list of things to do, in the middle of the screen. */
final class Menu extends Sheet {
  /** stays: the menu is still there after it, with what it says now. */
  static final class Item { final String name; final boolean stays; final Runnable act; Item(String name, boolean stays, Runnable act) { this.name = name; this.stays = stays; this.act = act; } }
  final App of; // whose menu it is, or null
  private final String title; private final Supplier<List<Item>> from; private List<Item> items;
  Menu(Shelf s, App of, String title, Supplier<List<Item>> from) { super(s); this.of = of; this.title = title; this.from = from; items = from.get(); }

  @Override int count() { return items.size(); }
  @Override void box(int i, RectF to) { float t = s.tall / 2 - count() * 44 + 40 + i * 88; to.set(650, t, 1270, t + 80); }
  @Override void frame(RectF to) { float half = count() * 44; to.set(620, s.tall / 2 - half - 70, 1300, s.tall / 2 + half + 62); }
  @Override String spoken() { return items.get(at).name; }
  @Override void press(int i) {
    Item it = items.get(i);
    h.feel.play(Feel.PRESS);
    if (!it.stays) s.close();
    it.act.run();
    if (it.stays) { items = from.get(); at = Math.min(at, count() - 1); }
    s.changed();
  }
  @Override void paint(Canvas c) {
    frame(b); pen.block(c, b, 28, 0xF21F2230);
    pen.cut(c, title, 680, s.tall / 2 - count() * 44 + 4, 36, Pen.WHITE, 560, Paint.Align.LEFT);
    mark(c, 6, 16, 0x24FFFFFF);
    for (int i = 0; i < count(); i++) { box(i, b); pen.text(c, items.get(i).name, 680, b.centerY() + 11, 31, Pen.PLAIN, Pen.WHITE); }
  }
}
