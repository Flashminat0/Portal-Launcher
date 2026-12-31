package com.kyozx.portalhome;

import java.util.regex.Pattern;

/** Vietnamese typed the Telex way. The whole word is worked out again from the letters pressed; one that is no Vietnamese syllable stays as pressed. */
final class Telex {
  private static final String[] TONES = {"aàáảãạ", "ăằắẳẵặ", "âầấẩẫậ", "eèéẻẽẹ", "êềếểễệ", "iìíỉĩị", "oòóỏõọ", "ôồốổỗộ", "ơờớởỡợ", "uùúủũụ", "ưừứửữự", "yỳýỷỹỵ"};
  private static final String VOWELS = "aăâeêioôơuưy";
  private static final Pattern WORD = Pattern.compile("(ngh|ng|nh|gh|gi|kh|ph|th|tr|ch|qu|[bcdđghklmnprstvx])?"
      + "(oai|oay|oeo|uây|uôi|ươi|ươu|iêu|yêu|uya|uyê|uyu|ai|ao|au|ay|âu|ây|eo|êu|ia|iê|yê|iu|oa|oă|oe|oi|ôi|ơi|ua|uâ|uê|ui|uô|uơ|uy|ưa|ưi|ươ|ưu|oo|[aăâeêioôơuưy])"
      + "(ch|ng|nh|[cmnpt])?");

  static String word(String raw) {
    StringBuilder b = new StringBuilder();
    int tone = 0; boolean changed = false;
    for (char c : raw.toLowerCase().toCharArray()) {
      int t = "zfsrxj".indexOf(c);
      if (t >= 0 && has(b)) {
        if (t == 0 && tone == 0) return raw;
        if (t == tone && t > 0) return undone(raw);
        tone = t; changed = true; continue;
      }
      if (c == 'd' && b.length() > 0 && b.charAt(0) == 'd') { b.setCharAt(0, 'đ'); changed = true; continue; }
      if (c == 'd' && b.length() > 0 && b.charAt(0) == 'đ') return undone(raw);
      if (c == 'w' && has(b)) { if (!hook(b)) return undone(raw); changed = true; continue; }
      int k = "aeo".indexOf(c);
      if (k >= 0) {
        int at = b.lastIndexOf("" + c);
        if (at >= 0 && at >= vowelStart(b)) { b.setCharAt(at, "âêô".charAt(k)); changed = true; continue; }
        if (b.indexOf("" + "âêô".charAt(k)) >= 0) return undone(raw);
      }
      b.append(c);
    }
    if (!changed) return raw;
    // "uơ" with an ending is always "ươ".
    int u = b.indexOf("uơ"); if (u >= 0 && u + 2 < b.length()) b.setCharAt(u, 'ư');
    if (!WORD.matcher(b).matches()) return raw;
    if (tone > 0) { int i = place(b); for (String s : TONES) if (s.charAt(0) == b.charAt(i)) { b.setCharAt(i, s.charAt(tone)); break; } }
    if (!raw.isEmpty() && raw.equals(raw.toUpperCase()) && raw.length() > 1) return b.toString().toUpperCase();
    if (Character.isUpperCase(raw.charAt(0))) b.setCharAt(0, Character.toUpperCase(b.charAt(0)));
    return b.toString();
  }

  /** The same mark pressed twice takes it off and leaves the letter itself: "ass" is "as". */
  private static String undone(String raw) {
    int n = raw.length();
    return n > 1 && Character.toLowerCase(raw.charAt(n - 1)) == Character.toLowerCase(raw.charAt(n - 2)) ? raw.substring(0, n - 1) : raw;
  }
  private static boolean has(StringBuilder b) { return b.length() > vowelStart(b); }
  private static int vowelStart(StringBuilder b) {
    int i = 0;
    while (i < b.length() && VOWELS.indexOf(b.charAt(i)) < 0) i++;
    if (i + 1 < b.length() && i == 1 && (b.charAt(0) == 'q' && b.charAt(1) == 'u' || b.charAt(0) == 'g' && b.charAt(1) == 'i' && VOWELS.indexOf(b.charAt(2 > b.length() - 1 ? b.length() - 1 : 2)) >= 0 && b.length() > 2)) i++;
    return i;
  }
  private static boolean hook(StringBuilder b) {
    int from = vowelStart(b), uo = b.indexOf("uo", from);
    if (uo >= 0) { b.setCharAt(uo + 1, 'ơ'); if (uo + 2 < b.length()) b.setCharAt(uo, 'ư'); return true; }
    int ua = b.indexOf("ua", from);
    if (ua >= 0) { b.setCharAt(ua, 'ư'); return true; }
    for (int i = b.length() - 1; i >= from; i--) { int k = "auo".indexOf(b.charAt(i)); if (k >= 0) {
      if (k == 1 && i > from && b.charAt(i - 1) == 'u') i--; // "uu" is "ưu"
      b.setCharAt(i, "ăươ".charAt(k)); return true; } }
    return false;
  }
  private static int place(StringBuilder b) {
    int s = vowelStart(b), e = s, marked = -1;
    while (e < b.length() && VOWELS.indexOf(b.charAt(e)) >= 0) { if ("ăâêôơư".indexOf(b.charAt(e)) >= 0) marked = e; e++; }
    if (marked >= 0) return marked;
    int n = e - s;
    return n == 1 ? s : e < b.length() ? e - 1 : n == 3 ? s + 1 : s;
  }

  public static void main(String[] a) {
    String[] t = {"vieetj", "việt", "Tieengs", "Tiếng", "dduwowcj", "được", "hoaf", "hòa", "toans", "toán", "quas", "quá", "giaf", "già", "gif", "gì", "nguowif", "người", "google", "google",
        "ass", "as", "muwa", "mưa", "muaw", "mưa", "khoong", "không", "ANHR", "ẢNH", "test", "tét", "windows", "windows", "thuyr", "thủy", "khuya", "khuya", "nuwowcs", "nước", "ddi", "đi", "chowi", "chơi",
        "huou", "huou", "huouw", "hươu", "cuwus", "cứu", "yeeu", "yêu", "x", "x", "ps5", "ps5", "youtube", "youtube", "quyeenf", "quyền", "ngoaif", "ngoài"};
    int bad = 0;
    for (int i = 0; i < t.length; i += 2) if (!word(t[i]).equals(t[i + 1])) { bad++; System.out.println(t[i] + " -> " + word(t[i]) + ", want " + t[i + 1]); }
    System.out.println(bad == 0 ? "telex ok " + t.length / 2 : "telex BAD " + bad);
  }
}
