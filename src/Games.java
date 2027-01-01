package com.kyozx.portalhome;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Environment;
import java.io.File;
import java.util.*;

/** The games on the Portal: files under ROMs/<system>, the folders other launchers use too. Each opens straight in its emulator. */
final class Games {
  /** A console: its folders, the files it takes, and RetroArch's core for it. Without a core it is PPSSPP's. */
  static final class Sys {
    final String id, name, brief, core; final int color; final String[] dirs, ends, art; // art: its lists of covers, one for each folder
    Sys(String id, String name, String brief, String core, int color, String[] dirs, String[] art, String... ends) { this.id = id; this.name = name; this.brief = brief; this.core = core; this.color = color; this.dirs = dirs; this.art = art; this.ends = ends; }
    boolean takes(String file) { String f = file.toLowerCase(Locale.ROOT); for (String e : ends) if (f.endsWith("." + e)) return true; return false; }
  }
  private static String[] l(String... s) { return s; }
  static final Sys[] ALL = {
    new Sys("gb", "Game Boy", "GB", "gambatte", 0xFF5B7F2B, l("gb"), l("Nintendo - Game Boy"), "gb", "gbc", "zip", "7z"),
    new Sys("gbc", "Game Boy Color", "GBC", "gambatte", 0xFF7A3F9E, l("gbc"), l("Nintendo - Game Boy Color"), "gbc", "gb", "zip", "7z"),
    new Sys("gba", "Game Boy Advance", "GBA", "mgba", 0xFF4B3FA8, l("gba"), l("Nintendo - Game Boy Advance"), "gba", "zip", "7z"),
    new Sys("nds", "Nintendo DS", "DS", "melondsds", 0xFF3E6C8F, l("nds"), l("Nintendo - Nintendo DS"), "nds", "zip", "7z"),
    new Sys("n3ds", "Nintendo 3DS", "3DS", "azahar", 0xFFA8323E, l("n3ds", "3ds"), l("Nintendo - Nintendo 3DS", "Nintendo - Nintendo 3DS"), "3ds", "cci", "cxi", "3dsx", "zcci", "zcxi"),
    new Sys("nes", "Nintendo (NES)", "NES", "fceumm", 0xFF8E3232, l("nes"), l("Nintendo - Nintendo Entertainment System"), "nes", "unf", "unif", "fds", "zip", "7z"),
    new Sys("snes", "Super Nintendo", "SNES", "snes9x", 0xFF5B4E9E, l("snes"), l("Nintendo - Super Nintendo Entertainment System"), "sfc", "smc", "swc", "fig", "zip", "7z"),
    new Sys("n64", "Nintendo 64", "N64", "mupen64plus_next_gles3", 0xFF2C7A50, l("n64"), l("Nintendo - Nintendo 64"), "z64", "n64", "v64", "zip", "7z"),
    new Sys("virtualboy", "Virtual Boy", "VB", "mednafen_vb", 0xFFA0222C, l("virtualboy"), l("Nintendo - Virtual Boy"), "vb", "vboy", "zip", "7z"),
    new Sys("pokemini", "Pokémon Mini", "Mini", "pokemini", 0xFF35789A, l("pokemini"), l("Nintendo - Pokemon Mini"), "min", "zip", "7z"),
    new Sys("psp", "PSP", "PSP", null, 0xFF2D5FA8, l("psp"), l("Sony - PlayStation Portable"), "iso", "cso", "chd", "pbp"),
  };

  static final class Game {
    final Sys sys; final String path, title, art; final File file; final long size; final boolean here;
    String id; // in Google Drive, when it is there
    int tint, other; // the cover's two colours, once they are known
    Game(Sys sys, String path, File file, String art, long size, boolean here) { this.sys = sys; this.path = path; this.file = file; this.art = art; this.size = size; this.here = here; title = Match.title(file.getName()); }
    String key() { return "game:" + path; }
  }

  static File root() { return new File(Environment.getExternalStorageDirectory(), "ROMs"); }
  /** A second place for games, or null: ROMs in Extra, the storage Q-HEN can add. That folder is only there while the storage is, so nothing
   *  is put in the empty stand-in Android has without it. */
  static File extra() { File f = new File(Environment.getExternalStorageDirectory(), "Extra/ROMs"); return f.isDirectory() ? f : null; }
  static List<File> roots() { File e = extra(); return e == null ? Collections.singletonList(root()) : Arrays.asList(root(), e); }
  /** Where a game is, in either place; else where it would be. */
  static File at(String path) { for (File r : roots()) { File f = new File(r, path); if (f.isFile() && f.length() > 0) return f; } return new File(root(), path); }
  /** Files that are not pictures or music are only seen with Android's "All files access". */
  static boolean allowed() { return Environment.isExternalStorageManager(); }

  /** Not on the main thread. */
  static List<Game> scan() {
    List<Game> out = new ArrayList<>();
    if (allowed()) for (File r : roots()) for (Sys s : ALL) for (int i = 0; i < s.dirs.length; i++) walk(new File(r, s.dirs[i]), s.dirs[i], s, s.art[i], 0, out);
    Set<String> had = new HashSet<>();
    out.removeIf(g -> !had.add(g.path)); // in both places: once
    return out;
  }
  private static void walk(File at, String path, Sys s, String art, int deep, List<Game> out) {
    File[] in = at.listFiles();
    if (in == null) return;
    for (File f : in) {
      String n = f.getName();
      if (n.startsWith(".") || s.core == null && n.equals("PSP") && f.isDirectory()) continue; // PPSSPP's own folder, should it be kept here
      if (f.isDirectory()) { if (deep < 2) walk(f, path + "/" + n, s, art, deep + 1, out); }
      else if (s.takes(n) && f.length() > 0) out.add(new Game(s, path + "/" + n, f, art(n, art), f.length(), true));
    }
  }
  private static String art(String file, String usual) { return file.toLowerCase(Locale.ROOT).endsWith(".gbc") ? "Nintendo - Game Boy Color" : usual; }
  /** A game that is only in Google Drive, with the place it will have here. */
  static Game far(String path, String id, long size) {
    for (Sys s : ALL) for (int i = 0; i < s.dirs.length; i++) if (path.startsWith(s.dirs[i] + "/")) {
      Game g = new Game(s, path, at(path), art(path, s.art[i]), size, false);
      g.id = id;
      return g;
    }
    return null;
  }

  private static final String[] RETROARCH = {"com.retroarch.aarch64", "com.retroarch", "com.retroarch.ra32"}, PPSSPP = {"org.ppsspp.ppssppgold", "org.ppsspp.ppsspp"};
  /** Apps with no need of a place on the home screen once their games are there. */
  static boolean player(String pack) { return pack.startsWith("com.retroarch") || pack.startsWith("org.ppsspp.") || pack.startsWith("org.es_de."); }
  static String needs(Game g) { return g.sys.core != null ? "RetroArch" : "PPSSPP"; }
  private static ApplicationInfo first(Context c, String[] packs) {
    for (String p : packs) try { return c.getPackageManager().getApplicationInfo(p, 0); } catch (PackageManager.NameNotFoundException e) { /* the next one */ }
    return null;
  }

  /** What opens a game, or null without its emulator. */
  static Intent intent(Context c, Game g) {
    if (g.sys.core == null) {
      ApplicationInfo a = first(c, PPSSPP);
      if (a == null) return null;
      return new Intent(Intent.ACTION_VIEW).setData(Hand.uri(c, g)).addCategory(Intent.CATEGORY_DEFAULT).setClassName(a.packageName, "org.ppsspp.ppsspp.PpssppActivity")
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
    ApplicationInfo a = first(c, RETROARCH);
    if (a == null) return null;
    String shared = Environment.getExternalStorageDirectory().getPath(), own = shared + "/Android/data/" + a.packageName + "/files";
    // What RetroArch's own menu hands to its player. The same game again goes on where it was.
    return new Intent(Intent.ACTION_MAIN).setClassName(a.packageName, "com.retroarch.browser.retroactivity.RetroActivityFuture").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra("ROM", g.file.getPath()).putExtra("LIBRETRO", a.dataDir + "/cores/" + core(g.sys.core)).putExtra("CONFIGFILE", own + "/retroarch.cfg")
        .putExtra("DATADIR", a.dataDir).putExtra("APK", a.sourceDir).putExtra("SDCARD", shared).putExtra("EXTERNAL", own);
  }
  private static String core(String name) { return name + (name.equals("azahar") ? "_libretro.so" : "_libretro_android.so"); }

  static String size(long n) { return n >= 1000_000_000L ? String.format(Locale.ROOT, "%.1f GB", n / 1e9) : n >= 1000_000L ? Math.round(n / 1e6) + " MB" : Math.max(1, Math.round(n / 1e3)) + " KB"; }
}
