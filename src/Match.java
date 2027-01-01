package com.kyozx.portalhome;

import java.text.Normalizer;
import java.util.*;

/** From a game's file name to the name to show and to its cover in a list of covers. Nothing of Android in here, so it can be tried on a computer. */
final class Match {
  private Match() {}

  /** "1636 - Pokemon Fire Red (U)(Squirrels).gba" reads "Pokémon Fire Red". */
  static String title(String file) {
    String t = bare(file).replaceFirst("^(.*?), (The|A|An)\\b", "$2 $1").replaceAll("\\bPokemon\\b", "Pokémon").trim();
    return t.isEmpty() ? file : t;
  }
  /** Without the ending, the words in brackets, a list's number in front and a version behind. */
  private static String bare(String file) {
    return file.replaceFirst("\\.[A-Za-z0-9]{1,6}$", "").replace('_', ' ').replaceAll("\\s*[\\[(][^\\])]*[\\])]", " ")
        .replaceFirst("^\\d{4}\\s*-\\s*", "").replaceFirst("(?i)\\s+v\\d[\\d.]*[a-z]?\\s*$", "").replaceAll("\\s+", " ").trim();
  }

  private static final Set<String> SMALL = new HashSet<>(Arrays.asList("the", "a", "an", "of", "and", "version", "edition"));
  /** The words that tell a game from another, without accents, signs or capitals. */
  static List<String> words(String file) {
    String s = Normalizer.normalize(bare(file), Normalizer.Form.NFD).replaceAll("\\p{M}+", "").replace("'", "").replace("&", " ")
        .replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT); // FireRed and Fire Red are one
    List<String> w = new ArrayList<>();
    for (String one : s.split("[^\\p{L}\\p{N}]+")) if (!one.isEmpty() && !SMALL.contains(one)) w.add(one);
    return w;
  }

  /** The cover that fits a file best, or null. The same words win, then nearly the same; a 2 is never taken for a 1. */
  static String best(String file, Collection<String> covers) {
    List<String> mine = words(file);
    if (mine.isEmpty()) return null;
    Set<String> set = new HashSet<>(mine);
    String joined = String.join("", mine), found = null;
    double top = 0;
    for (String c : covers) {
      if (!shares(c.toLowerCase(Locale.ROOT), mine)) continue; // most of a long list, without taking it apart
      List<String> theirs = words(c);
      if (theirs.isEmpty()) continue;
      Set<String> other = new HashSet<>(theirs);
      double like;
      if (String.join("", theirs).equals(joined)) like = 2;
      else if (other.equals(set)) like = 1.9;
      else {
        if (!numbers(set).equals(numbers(other))) continue;
        int both = 0;
        for (String w : set) if (other.contains(w)) both++;
        like = both / (double) (set.size() + other.size() - both);
        if (like < 0.75) continue;
      }
      like = like * 100 + side(file, c);
      if (like > top) { top = like; found = c; }
    }
    return found;
  }
  static boolean picture(String file) { return file.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|webp)"); }
  static boolean clip(String file) { return file.toLowerCase(Locale.ROOT).matches(".*\\.(mp4|m4v|webm|mkv)"); }
  /** The player's own picture for a game: the one named as its file, else the one that fits best. Pictures go by console/name, or a star for the console when it is for any. */
  static String own(String console, String file, Collection<String> pictures) {
    String name = file.replaceFirst("\\.[^.]+$", "");
    List<String> mine = new ArrayList<>(), any = new ArrayList<>();
    for (String p : pictures) if (p.startsWith(console + "/")) mine.add(p); else if (p.startsWith("*/")) any.add(p);
    for (List<String> l : Arrays.asList(mine, any)) for (String p : l) if (p.substring(p.indexOf('/') + 1).replaceFirst("\\.[^.]+$", "").equalsIgnoreCase(name)) return p;
    for (List<String> l : Arrays.asList(mine, any)) {
      Map<String, String> by = new LinkedHashMap<>();
      for (String p : l) by.put(p.substring(p.indexOf('/') + 1), p);
      String best = best(file, by.keySet());
      if (best != null) return by.get(best);
    }
    return null;
  }

  /** The start of what is told about a game: its first real sentences, in one line. */
  static String brief(String told) {
    StringBuilder b = new StringBuilder();
    for (String l : told.replace("\r", "").split("\n")) {
      l = l.trim();
      if (l.startsWith("#") || l.length() < 30 && b.length() == 0) continue; // a heading
      if (l.isEmpty()) { if (b.length() > 120) break; continue; }
      if (l.matches("(?i)espa[nñ]ol.*")) break;
      b.append(b.length() == 0 ? "" : " ").append(l);
      if (b.length() > 320) break;
    }
    String s = b.toString().replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
    if (s.length() <= 320) return s;
    int end = Math.max(s.lastIndexOf(". ", 320), Math.max(s.lastIndexOf("! ", 320), s.lastIndexOf("? ", 320)));
    return end > 80 ? s.substring(0, end + 1) : s.substring(0, s.lastIndexOf(' ', 320)) + "…";
  }

  /** Which of the rated games a file is, or -1. The same words, when somebody rated it; else the best known one that has all its words and
   *  few more, since two versions of a game often share an entry ("FireRed, LeafGreen"). weight: how many rated each. */
  static int rated(String file, List<String> names, List<Integer> weight) { return new Names(names, weight).of(file); }
  /** Many names taken apart once, for many files. */
  static final class Names {
    private final List<Integer> weight;
    private final List<Set<String>> sets = new ArrayList<>();
    private final List<String> joined = new ArrayList<>();
    Names(List<String> names, List<Integer> weight) { this.weight = weight; for (String n : names) { List<String> w = words(n + ".x"); /* the end of "Vol.1" is no file's ending */ sets.add(new HashSet<>(w)); joined.add(String.join("", w)); } }
    int of(String file) {
      List<String> one = words(file);
      Set<String> mine = new HashSet<>(one);
      if (mine.isEmpty()) return -1;
      String whole = String.join("", one);
      int same = -1, wide = -1;
      for (int i = 0; i < sets.size(); i++) {
        Set<String> w = sets.get(i);
        boolean equal = !w.isEmpty() && (w.equals(mine) || joined.get(i).equals(whole));
        if (!equal && (mine.size() < 2 || w.size() > mine.size() + 2 || !w.containsAll(mine)) || !numbers(mine).equals(numbers(w))) continue;
        if (equal) { if (same < 0 || weight.get(i) > weight.get(same)) same = i; }
        else if (wide < 0 || weight.get(i) > weight.get(wide)) wide = i;
      }
      return same >= 0 && (weight.get(same) >= 5 || wide < 0 || weight.get(wide) < 5) ? same : wide >= 0 ? wide : same;
    }
  }

  /** Names of games made out of others, and which of them a file is. Their files are called all sorts of things, with a version, "final" or "by
   *  somebody" behind; but a hack must not be taken for the game it was made of, or for its second part. */
  static final class Made {
    private static final Set<String> NOISE = new HashSet<>(Arrays.asList("pokemon", "complete", "completed", "final", "beta", "fixed", "english", "eng", "patched", "hack", "romhack", "rom", "gba", "gbc", "nds", "ds", "update", "chapter", "project", "demo"));
    private final List<Set<String>> sets = new ArrayList<>(); private final List<String> joined = new ArrayList<>(); private final List<Integer> which = new ArrayList<>();
    private static List<String> core(String name) {
      List<String> w = words(name.replaceAll("(?i)[\\s_-]+\\(?v?\\d+(\\.\\d+)+[a-z]?\\)?(?![a-z0-9])", " ").replaceAll("(?i)(?<![a-z0-9])(v|beta\\s*)\\d+[a-z]?(?![a-z0-9])", " "));
      List<String> l = new ArrayList<>(w);
      l.removeAll(NOISE);
      return l.isEmpty() ? w : l;
    }
    void add(String[] names, int of) { for (String n : names) { List<String> w = core(n + ".x"); sets.add(new HashSet<>(w)); joined.add(String.join("", w)); which.add(of); } }
    int of(String file) {
      List<String> w = core(file);
      if (w.isEmpty()) return -1;
      Set<String> mine = new HashSet<>(w);
      String whole = String.join("", w);
      boolean sure = words(file).contains("pokemon");
      int best = -1, most = 0;
      for (int i = 0; i < sets.size(); i++) {
        if (joined.get(i).equals(whole)) return which.get(i);
        Set<String> s = sets.get(i);
        if (sure && s.size() > most && mine.size() <= s.size() + 3 && mine.containsAll(s) && numbers(mine).equals(numbers(s))) { most = s.size(); best = which.get(i); }
      }
      return best;
    }
  }

  private static boolean shares(String cover, List<String> words) {
    boolean any = false;
    for (String w : words) if (w.length() > 2) { any = true; if (cover.contains(w)) return true; }
    return !any;
  }
  private static Set<String> numbers(Set<String> words) {
    Set<String> n = new HashSet<>();
    for (String w : words) if (w.matches("\\d+|i{2,3}|iv|vi{0,3}|ix|x")) n.add(w);
    return n;
  }

  /** Among covers of one game: the file's own region, then an ordinary release over a demo or a second printing. */
  private static double side(String file, String cover) {
    double s = 0;
    String f = file.toLowerCase(Locale.ROOT), c = cover.toLowerCase(Locale.ROOT);
    boolean japan = f.matches(".*[(\\[](j|japan)[)\\],].*"), europe = f.matches(".*[(\\[](e|europe)[)\\],].*");
    if (c.contains("japan")) s += japan ? 6 : -2;
    if (c.contains("europe")) s += europe ? 6 : 1;
    if (c.contains("usa") || c.contains("world")) s += japan || europe ? 1 : 4;
    boolean hack = c.contains("(hack");
    if (hack) s -= f.contains("hack") ? -3 : 3;
    for (String odd : new String[] {"alternate", "(demo", "(beta", "(proto", "(kiosk", "(pirate", "(unl", "switch", "virtual console", "(rev", "(aftermarket", "(sample"}) if (c.contains(odd) && !f.contains(odd)) s -= 3;
    return s;
  }
}
