package com.kyozx.portalhome;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.widget.Toast;

/** What the app is and who made it, and its updates. */
final class About extends Sheet {
  private static final String PAGE = "https://github.com/Flashminat0/Portal-Launcher";
  About(Shelf s) { super(s); h.updater.reset(); }

  @Override int count() { return 3; } // the update button, whether it looks by itself, the page
  @Override void box(int i, RectF to) { float t = s.tall / 2 + 60 + i * 98; to.set(530, t, 1390, t + 80); }
  @Override void frame(RectF to) { to.set(460, s.tall / 2 - 370, 1460, s.tall / 2 + 370); }
  private String name(int i) { return i == 0 ? h.updater.label : i == 2 ? PAGE.substring(8) : "Check once a day: " + (h.updater.daily() ? "On" : "Off"); }
  @Override String spoken() { return name(at); }
  @Override void press(int i) {
    h.feel.play(Feel.PRESS);
    if (i == 0) h.updater.press();
    else if (i == 1) h.updater.daily(!h.updater.daily());
    else try { h.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(PAGE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (ActivityNotFoundException e) { Toast.makeText(h, PAGE, Toast.LENGTH_LONG).show(); }
    s.changed();
  }
  @Override void paint(Canvas c) {
    frame(b); pen.block(c, b, 32, 0xF21F2230);
    float y = s.tall / 2 - 280, wide = 860;
    pen.text(c, h.getString(R.string.app), 530, y, 52, Pen.LIGHT, Pen.WHITE);
    pen.text(c, "Version " + h.version(), 1390, y, 27, Pen.PLAIN, 0xB3FFFFFF, Paint.Align.RIGHT);
    String[] l = new String[] {"Your games first, with your library in Google Drive. Free and open source.", "Made from Portal Launcher by Kyozx", "For devices with Q-HEN by Andy Nguyen (TheOfficialFloW).",
            "No ads, no account, nothing collected.", "A personal project, not affiliated with Sony."};
    for (String one : l) wide = Math.max(wide, pen.wide(one, 28, Pen.PLAIN)); // all smaller together when one is too long for the box
    for (int i = 0; i < l.length; i++) pen.text(c, l[i], 530, y + 76 + i * 54, 28 * 860 / wide, Pen.PLAIN, i == 1 ? Pen.WHITE : 0xCCFFFFFF);
    for (int i = 0; i < 3; i++) { box(i, b); pen.block(c, b, 18, 0x24FFFFFF); pen.text(c, name(i), 960, b.centerY() + 10, 29, Pen.MEDIUM, Pen.WHITE, Paint.Align.CENTER); }
    mark(c, 0, 18, 0);
  }
}
