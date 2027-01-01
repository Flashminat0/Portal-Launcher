package com.kyozx.portalhome;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** A Google Drive folder shared with "anyone with the link", read with nothing but that link: no account, no key.
 *  Nothing of Android in here, so it can be tried on a computer. */
final class Cloud {
  private Cloud() {}
  static final class Item {
    final String id, name; final boolean folder;
    Item(String id, String name, boolean folder) { this.id = id; this.name = name; this.folder = folder; }
  }

  /** The folder a link leads to, or null. */
  static String folder(String link) {
    for (String p : new String[] {"/folders/([\\w-]{10,})", "[?&]id=([\\w-]{10,})", "^\\s*([\\w-]{20,})\\s*$"}) { Matcher m = Pattern.compile(p).matcher(link); if (m.find()) return m.group(1); }
    return null;
  }

  private static final Pattern WHERE = Pattern.compile("href=\"https://drive\\.google\\.com/(?:drive/(?:u/\\d+/)?(folders)/|file/d/)([\\w-]+)"), NAME = Pattern.compile("class=\"flip-entry-title\">(.*?)</div>", Pattern.DOTALL);
  static List<Item> list(String folder) throws IOException {
    HttpURLConnection c = open("https://drive.google.com/embeddedfolderview?id=" + folder);
    try {
      if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
      ByteArrayOutputStream o = new ByteArrayOutputStream();
      try (InputStream in = c.getInputStream()) { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); }
      return read(new String(o.toByteArray(), StandardCharsets.UTF_8));
    } finally { c.disconnect(); }
  }
  static List<Item> read(String page) {
    List<Item> l = new ArrayList<>();
    String[] parts = page.split("class=\"flip-entry\"");
    for (int i = 1; i < parts.length; i++) {
      Matcher w = WHERE.matcher(parts[i]), n = NAME.matcher(parts[i]);
      if (w.find() && n.find()) l.add(new Item(w.group(2), plain(n.group(1)), w.group(1) != null));
    }
    return l;
  }
  private static String plain(String html) {
    Matcher m = Pattern.compile("&(#x?[0-9A-Fa-f]+|amp|lt|gt|quot|apos|nbsp);").matcher(html);
    StringBuffer b = new StringBuffer();
    while (m.find()) {
      String e = m.group(1), s;
      switch (e) { case "amp": s = "&"; break; case "lt": s = "<"; break; case "gt": s = ">"; break; case "quot": s = "\""; break; case "apos": s = "'"; break; case "nbsp": s = " "; break;
        default: int code = e.startsWith("#x") ? Integer.parseInt(e.substring(2), 16) : Integer.parseInt(e.substring(1)); s = Character.isValidCodePoint(code) ? new String(Character.toChars(code)) : ""; }
      m.appendReplacement(b, Matcher.quoteReplacement(s));
    }
    return m.appendTail(b).toString();
  }
  /** A name from the folder as a file's name here; null for one that could lead anywhere else. */
  static String safe(String name) {
    String s = name.replaceAll("[\\x00-\\x1f\\x7f:*?\"<>|\\\\/]", "_").trim();
    return s.isEmpty() || s.startsWith(".") || s.length() > 180 ? null : s;
  }

  private static HttpURLConnection open(String u) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
    c.setConnectTimeout(10000); c.setReadTimeout(25000);
    return c;
  }
  static String FILES = "https://drive.usercontent.google.com/download"; // another place only when it is being tried
  static String address(String id) { return FILES + "?id=" + id + "&export=download&confirm=t"; }
  private static HttpURLConnection file(String id, String range) throws IOException {
    HttpURLConnection c = open(address(id));
    c.setRequestProperty("Range", range);
    c.setRequestProperty("Accept-Encoding", "identity");
    int code = c.getResponseCode();
    String type = String.valueOf(c.getContentType());
    if (code == 404 || code == 403) { c.disconnect(); throw new FileNotFoundException("HTTP " + code); }
    if (code != 206 && code != 200) { c.disconnect(); throw new IOException("HTTP " + code); }
    if (type.startsWith("text/html")) { c.disconnect(); throw new Busy(); } // a page instead of the file
    return c;
  }
  /** Google lets a shared file be fetched only so often in a day. */
  static final class Busy extends IOException { Busy() { super("too many downloads of this file today"); } }
  private static long whole(HttpURLConnection c) { String r = c.getHeaderField("Content-Range"); return r != null && r.matches(".*/\\d+") ? Long.parseLong(r.substring(r.lastIndexOf('/') + 1)) : c.getContentLengthLong(); }

  static long size(String id) throws IOException {
    HttpURLConnection c = file(id, "bytes=0-0");
    try { return whole(c); } finally { c.disconnect(); }
  }

  /** A small file, whole. */
  static byte[] small(String id, int most) throws IOException {
    HttpURLConnection c = file(id, "bytes=0-");
    try (InputStream in = c.getInputStream()) {
      ByteArrayOutputStream o = new ByteArrayOutputStream();
      byte[] b = new byte[16384]; int n;
      while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > most) throw new IOException("too big"); }
      return o.toByteArray();
    } finally { c.disconnect(); }
  }

  /** A piece out of a large file. */
  static byte[] piece(String id, long from, int size) throws IOException {
    HttpURLConnection c = file(id, "bytes=" + from + "-" + (from + size - 1));
    try (DataInputStream in = new DataInputStream(c.getInputStream())) {
      if (c.getResponseCode() == 200) for (long left = from; left > 0; ) { int n = in.skipBytes((int) Math.min(left, 1 << 20)); if (n <= 0) throw new EOFException("cut short"); left -= n; } // the whole file came
      byte[] b = new byte[size];
      in.readFully(b);
      return b;
    } finally { c.disconnect(); }
  }

  /** Deletes a file so that its room is free at once. Android on the Portal keeps the room of a file that an app has opened until the next
   *  restart, even when the file is gone; so it is emptied first. */
  static boolean drop(File f) {
    if (!f.isFile()) return false;
    try { new FileOutputStream(f).close(); } catch (IOException e) { /* then it only goes */ }
    return f.delete();
  }
  /** Told how far a download is; false stops it. */
  interface Watch { boolean go(long got); }
  /** Brings a file in, going on where an earlier try ended. True when it is all there, false when it was stopped. */
  static boolean fetch(String id, File part, long size, Watch w) throws IOException {
    for (int tries = 0; ; tries++) {
      long had = part.length();
      try { return once(id, part, size, w); }
      catch (FileNotFoundException | Busy e) { throw e; }
      catch (IOException e) {
        if (part.length() > had) tries = 0; // it did get further
        if (tries >= 4) throw e;
        try { Thread.sleep(1500); } catch (InterruptedException i) { throw e; }
        if (!w.go(part.length())) return false;
      }
    }
  }
  private static boolean once(String id, File part, long size, Watch w) throws IOException {
    long have = part.length();
    if (have > size) { if (!drop(part)) throw new IOException("cannot start again"); have = 0; }
    if (have == size && size > 0) return true;
    HttpURLConnection c = file(id, "bytes=" + have + "-");
    try {
      if (whole(c) != size) { drop(part); throw new FileNotFoundException("it changed in Google Drive"); }
      if (c.getResponseCode() == 200) have = 0;
      try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(part, have > 0)) {
        byte[] b = new byte[1 << 17]; int n;
        while ((n = in.read(b)) > 0) { out.write(b, 0, n); have += n; if (!w.go(have)) return false; }
        out.getFD().sync();
      }
      if (part.length() != size) throw new IOException("cut short");
      return true;
    } finally { c.disconnect(); }
  }

  /** A fetched game that may go to make room: what it frees, and when it was last of use. */
  static final class Old { final String path; final long size, last; Old(String path, long size, long last) { this.path = path; this.size = size; this.last = last; } }
  /** Which to clear so that need fits and spare stays free, the longest unplayed first. Null, and so nothing cleared, when not even all of them would do. */
  static List<Old> clear(long free, long need, long spare, List<Old> can) {
    List<Old> by = new ArrayList<>(can), out = new ArrayList<>();
    by.sort((a, b) -> Long.compare(a.last, b.last));
    for (Old o : by) { if (free >= need + spare) break; out.add(o); free += o.size; }
    return free >= need + spare ? out : null;
  }
  /** Which small things kept for a while have had their time: not looked at since then, and the oldest ones over so many bytes. */
  static List<Old> stale(List<Old> all, long since, long most) {
    List<Old> by = new ArrayList<>(all), out = new ArrayList<>();
    by.sort((a, b) -> Long.compare(a.last, b.last));
    long sum = 0;
    for (Old o : by) sum += o.size;
    for (Old o : by) if (o.last < since || sum > most) { out.add(o); sum -= o.size; }
    return out;
  }
}
