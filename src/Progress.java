package com.kyozx.portalhome;

import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.*;

/** What a game's save says. Only what is known for sure: that there is none, which some games never have; that nothing is saved in it yet, or for the Pokémon games of the Game Boy Advance whose
 *  it is and how long the game itself has counted. Of any other save, just when it was written. Nothing of Android in here. */
final class Progress {
  static final int NONE = 0, SOME = 1, KNOWN = 2, NO_FILE = 3;
  final int kind; final long when; final String who; final int minutes;
  private Progress(int kind, long when, String who, int minutes) { this.kind = kind; this.when = when; this.who = who; this.minutes = minutes; }

  /** RetroArch's save of a game, in its folder of saves or in the core's own folder there; null when there is none. */
  static File file(File saves, String game) {
    int dot = game.lastIndexOf('.');
    String n = (dot > 0 ? game.substring(0, dot) : game) + ".srm";
    File best = null;
    File[] in = saves.listFiles(File::isDirectory);
    List<File> at = new ArrayList<>(); at.add(saves); if (in != null) at.addAll(Arrays.asList(in));
    for (File d : at) { File f = new File(d, n); if (f.isFile() && f.length() > 0 && (best == null || f.lastModified() > best.lastModified())) best = f; }
    return best;
  }
  static Progress of(File save) {
    if (save == null) return new Progress(NO_FILE, 0, null, 0);
    try { return of(Files.readAllBytes(save.toPath()), save.lastModified()); } catch (IOException | RuntimeException e) { return new Progress(SOME, save.lastModified(), null, 0); }
  }
  static Progress of(byte[] b, long when) {
    if (empty(b)) return new Progress(NONE, when, null, 0);
    Progress p = pokemon(b, when);
    return p != null ? p : new Progress(SOME, when, null, 0);
  }

  private static boolean has(byte[] b, int at, String s) { for (int i = 0; i < s.length(); i++) if (at + i >= b.length || b[at + i] != s.charAt(i)) return false; return true; }
  private static boolean same(byte[] b, int size, int... at) { for (int i = 1; i < at.length; i++) for (int n = 0; n < size; n++) if (b[at[0] + n] != b[at[i] + n]) return false; return true; }
  /** Made by a game that was opened but never saved in. */
  private static boolean empty(byte[] b) {
    boolean large = b.length >= 32768; // such a one may begin with the game's own mark, and have a setting or two in it
    int n = 0;
    for (int i = large ? 32 : 0; i < b.length; i++) if (b[i] != 0 && b[i] != -1) n++;
    if (n <= (large ? 3 : 0)) return true;
    if (b.length >= 0x880 && has(b, 2, "Mario2d")) return same(b, 0x280, 0x100, 0x380, 0x600);      // New Super Mario Bros.: its three files, all still as new
    if (b.length >= 0x580 && has(b, 0x80, "0EWM2AMS")) return same(b, 0x180, 0x100, 0x280, 0x400);  // Super Mario Advance 2, the same way
    return false;
  }

  /** Two copies of fourteen parts each; the newer one counts. Its first part begins with the player's name and the game's clock. */
  private static Progress pokemon(byte[] b, long when) {
    if (b.length < 0x1C000) return null;
    ByteBuffer d = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
    int first = -1; long most = -1;
    for (int s = 0; s < 28; s++) {
      int at = s * 0x1000, mark = d.getInt(at + 0xFF8);
      if (mark != 0x08012025 && mark != 0x01121999 || d.getShort(at + 0xFF4) != 0) continue; // the second is Unbound's
      long count = d.getInt(at + 0xFFC) & 0xFFFFFFFFL;
      if (count > most) { most = count; first = at; }
    }
    if (first < 0) return null;
    StringBuilder n = new StringBuilder();
    boolean ends = false;
    for (int i = 0; i < 8 && !ends; i++) {
      int c = b[first + i] & 255;
      if (c == 0xFF) ends = true;
      else if (c >= 0xBB && c <= 0xD4) n.append((char) ('A' + c - 0xBB)); else if (c >= 0xD5 && c <= 0xEE) n.append((char) ('a' + c - 0xD5));
      else if (c >= 0xA1 && c <= 0xAA) n.append((char) ('0' + c - 0xA1)); else if (c == 0) n.append(' '); else n.append('?');
    }
    int h = d.getShort(first + 14) & 0xFFFF, m = b[first + 16] & 255, s = b[first + 17] & 255;
    return !ends || n.length() == 0 || h > 999 || m > 59 || s > 59 ? null : new Progress(KNOWN, when, n.toString().trim(), h * 60 + m);
  }
}
