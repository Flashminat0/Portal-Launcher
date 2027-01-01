package com.kyozx.portalhome;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Keeps the games' saves here and in the player's Google Drive the same, both ways. Nothing is ever deleted: what changed on one side goes to
 *  the other, and when both changed the newer one wins and the other is put away first. Nothing of Android in here, so it can be tried on a computer. */
final class Saves {
  private static final long MOST = 20_000_000L;
  /** One save: a file, or a folder of files that belong together. */
  static final class One { final String path; final File at; One(String path, File at) { this.path = path; this.at = at; } }
  static final class There { final String id, sum; final long time; There(String id, String sum, long time) { this.id = id; this.sum = sum; this.time = time; } }
  /** The other side. */
  interface Far { Map<String, There> list() throws IOException; byte[] get(String id) throws IOException; void put(String path, String sum, byte[] b) throws IOException; }

  /** RetroArch's saves, the 3DS ones inside its Azahar folder game by game, and PPSSPP's, a folder each. */
  static List<One> find(File retroarch, File... psp) {
    List<One> l = new ArrayList<>();
    files(retroarch, "RetroArch", 0, l);
    titles(azahar(retroarch), "sdmc/Nintendo 3DS", 0, l);
    Set<String> had = new HashSet<>();
    for (File p : psp) { File[] in = new File(p, "SAVEDATA").listFiles(File::isDirectory); if (in != null) for (File f : in) if (had.add(f.getName())) l.add(new One("PSP/" + f.getName(), f)); }
    return l;
  }
  /** One deeper when RetroArch sorts its saves by core. */
  private static File azahar(File retroarch) { File a = new File(retroarch, "Azahar"), in = new File(a, "Azahar"); return in.isDirectory() ? in : a; }
  private static void files(File at, String path, int deep, List<One> l) {
    File[] in = at.listFiles();
    if (in != null) for (File f : in) {
      String n = f.getName();
      if (n.startsWith(".") || n.endsWith(".part")) continue;
      if (f.isDirectory()) { if (deep < 3 && !(deep < 2 && n.equals("Azahar"))) files(f, path + "/" + n, deep + 1, l); }
      else if (f.length() > 0) l.add(new One(path + "/" + n, f));
    }
  }
  private static void titles(File azahar, String path, int deep, List<One> l) { // <id>/<id>/title/<kind>/<game>/data
    File[] in = new File(azahar, path).listFiles(File::isDirectory);
    if (in != null) for (File f : in) {
      String p = path + "/" + f.getName();
      if (deep == 5) { if (f.getName().equals("data")) l.add(new One("3DS/" + p, f)); }
      else if (deep != 2 || f.getName().equals("title")) titles(azahar, p, deep + 1, l);
    }
  }
  /** Where a save that is only in Google Drive belongs; null for a path that leads anywhere else. */
  static One place(String path, File retroarch, File psp) {
    for (String s : path.split("/", -1)) if (s.isEmpty() || s.startsWith(".") || s.indexOf('\\') >= 0) return null; // what starts with a dot is no save
    if (path.startsWith("RetroArch/")) return new One(path, new File(retroarch, path.substring(10)));
    if (path.startsWith("3DS/sdmc/Nintendo 3DS/") && path.endsWith("/data")) return new One(path, new File(azahar(retroarch), path.substring(4)));
    if (path.matches("PSP/[^/]+")) return new One(path, new File(psp, "SAVEDATA/" + path.substring(4)));
    return null;
  }

  static String sum(byte[] b) { try { StringBuilder s = new StringBuilder(); for (byte x : MessageDigest.getInstance("MD5").digest(b)) s.append(String.format("%02x", x)); return s.toString(); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); } }
  private static void walk(File at, String path, SortedMap<String, File> out) { File[] in = at.listFiles(); if (in != null) for (File f : in) { String p = path.isEmpty() ? f.getName() : path + "/" + f.getName(); if (f.isDirectory()) walk(f, p, out); else out.put(p, f); } }
  /** A file as it is; a folder as a zip that is the same for the same files. Null for an empty or a huge one. */
  static byte[] pack(File at) throws IOException {
    if (at.isFile()) return at.length() == 0 || at.length() > MOST ? null : Files.readAllBytes(at.toPath());
    SortedMap<String, File> in = new TreeMap<>();
    walk(at, "", in);
    long all = 0;
    for (File f : in.values()) all += f.length();
    if (in.isEmpty() || all > MOST) return null;
    ByteArrayOutputStream o = new ByteArrayOutputStream();
    try (ZipOutputStream z = new ZipOutputStream(o)) {
      z.setMethod(ZipOutputStream.STORED); // not pressed: that may differ from one Android to the next
      for (Map.Entry<String, File> f : in.entrySet()) {
        byte[] b = Files.readAllBytes(f.getValue().toPath());
        CRC32 c = new CRC32(); c.update(b);
        ZipEntry e = new ZipEntry(f.getKey()); e.setTime(new GregorianCalendar(2000, 0, 1, 12, 0, 0).getTimeInMillis()); // written as local time: noon everywhere
         e.setSize(b.length); e.setCompressedSize(b.length); e.setCrc(c.getValue());
        z.putNextEntry(e); z.write(b); z.closeEntry();
      }
    }
    return o.toByteArray();
  }
  /** Puts a save in its place, whole or not at all. */
  static void unpack(byte[] b, One to, boolean folder) throws IOException {
    File up = to.at.getParentFile(), part = new File(up, "." + to.at.getName() + ".part"), old = new File(up, "." + to.at.getName() + ".old.part");
    up.mkdirs(); wipe(part); wipe(old);
    if (!folder) try (FileOutputStream o = new FileOutputStream(part)) { o.write(b); o.getFD().sync(); }
    else {
      if (!part.mkdirs()) throw new IOException("no folder for it");
      String root = part.getCanonicalPath() + File.separator;
      int n = 0;
      try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(b))) {
        for (ZipEntry e; (e = z.getNextEntry()) != null; n++) {
          File f = new File(part, e.getName());
          if (e.isDirectory() || !f.getCanonicalPath().startsWith(root)) throw new IOException("not a save: " + e.getName());
          f.getParentFile().mkdirs();
          try (FileOutputStream o = new FileOutputStream(f)) { byte[] c = new byte[16384]; int k; while ((k = z.read(c)) > 0) o.write(c, 0, k); }
        }
      }
      if (n == 0) throw new IOException("an empty save");
    }
    if (to.at.exists() && !to.at.renameTo(old)) throw new IOException("the old one stays");
    if (!part.renameTo(to.at)) { old.renameTo(to.at); throw new IOException("not put in place"); }
    wipe(old);
  }
  private static void wipe(File f) { File[] in = f.listFiles(); if (in != null) for (File x : in) wipe(x); f.delete(); }
  private static long time(File f) { long t = f.lastModified(); if (f.isDirectory()) { SortedMap<String, File> in = new TreeMap<>(); walk(f, "", in); for (File x : in.values()) t = Math.max(t, x.lastModified()); } return t; }

  /** What a sync did. */
  static final class Did { int up, down; final List<String> failed = new ArrayList<>(); }
  /** last: what both sides had the last time, path to sum. away: where a save that gives way is kept. quiet: saves that must not change here now, since a game has them open. */
  static Did sync(List<One> here, Far far, Map<String, String> last, File away, File retroarch, File psp, java.util.function.Predicate<String> quiet) throws IOException {
    Did d = new Did();
    Map<String, There> there = far.list();
    Map<String, One> all = new TreeMap<>();
    for (One o : here) all.put(o.path, o);
    for (String p : there.keySet()) if (!all.containsKey(p)) { One o = place(p, retroarch, psp); if (o != null) all.put(p, o); }
    for (One o : all.values()) try {
      There t = there.get(o.path);
      byte[] mine = o.at.exists() ? pack(o.at) : null;
      if (o.at.exists() && mine == null) continue; // empty or too big
      if (o.at.isFile() && blank(mine)) { if (t == null) continue; mine = null; } // just made by a game never saved in: it must not win over a real one
      String m = mine == null ? null : sum(mine), base = last.get(o.path);
      if (t != null && t.sum.equals(m)) { last.put(o.path, m); continue; }
      boolean up = t == null || m != null && t.sum.equals(base);          // only this side changed
      if (!up && m != null && !m.equals(base)) up = time(o.at) >= t.time; // both did: the newer
      if (up) { if (m == null) continue; far.put(o.path, m, mine); last.put(o.path, m); d.up++; continue; }
      if (quiet.test(o.path)) continue;
      byte[] theirs = far.get(t.id);
      if (!sum(theirs).equals(t.sum)) throw new IOException("it came broken");
      if (mine != null) { File k = new File(away, o.path.replace('/', '~') + "." + System.currentTimeMillis()); away.mkdirs(); Files.write(k.toPath(), mine); trim(away, o.path.replace('/', '~') + "."); }
      unpack(theirs, o, !o.path.startsWith("RetroArch/"));
      last.put(o.path, t.sum); d.down++;
    } catch (IOException | RuntimeException e) { d.failed.add(o.path + ": " + e.getMessage()); }
    return d;
  }
  private static boolean blank(byte[] b) { for (byte x : b) if (x != b[0]) return false; return true; }
  private static void trim(File away, String start) { File[] l = away.listFiles((x, n) -> n.startsWith(start)); if (l == null || l.length <= 5) return; Arrays.sort(l, Comparator.comparing(File::getName)); for (int i = 0; i < l.length - 5; i++) l[i].delete(); }

  /** The player's own script at Google, which alone may write in the folder (see docs/drive-saves.gs). */
  static final class Script implements Far {
    private final String url;
    Script(String url) { this.url = url; }
    private String ask(String more, byte[] body) throws IOException {
      HttpURLConnection c = (HttpURLConnection) new URL(url + (url.indexOf('?') < 0 ? "?" : "&") + more).openConnection();
      c.setConnectTimeout(15000); c.setReadTimeout(60000);
      if (body != null) { c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type", "text/plain"); c.setFixedLengthStreamingMode(body.length); try (OutputStream o = c.getOutputStream()) { o.write(body); } }
      try {
        for (int i = 0; i < 4 && c.getResponseCode() / 100 == 3; i++) { // the answer is at another address, for a plain question
          String to = c.getHeaderField("Location");
          c.disconnect();
          if (to == null || !to.startsWith(url.startsWith("https:") ? "https://" : "http")) throw new IOException("led astray");
          c = (HttpURLConnection) new URL(to).openConnection(); c.setConnectTimeout(15000); c.setReadTimeout(60000);
        }
        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); }
        String s = new String(o.toByteArray(), StandardCharsets.UTF_8);
        if (!s.startsWith("ok\n")) throw new IOException(s.startsWith("no\n") ? s.substring(3) : "not the script's answer");
        return s.substring(3);
      } finally { c.disconnect(); }
    }
    private static String e(String s) throws IOException { return URLEncoder.encode(s, "UTF-8"); }
    @Override public Map<String, There> list() throws IOException {
      Map<String, There> m = new TreeMap<>();
      for (String l : ask("do=list", null).split("\n")) { String[] p = l.split("\t"); if (p.length == 4 && p[2].matches("[0-9a-f]{32}")) m.put(p[0], new There(p[1], p[2], Long.parseLong(p[3]))); }
      return m;
    }
    @Override public byte[] get(String id) throws IOException { return Base64.getMimeDecoder().decode(ask("do=get&id=" + e(id), null)); }
    @Override public void put(String path, String sum, byte[] b) throws IOException { ask("do=put&path=" + e(path) + "&sum=" + sum, Base64.getEncoder().encode(b)); }
  }
}
