package live.krikbuzz;

import java.util.List;
import java.util.regex.Pattern;

/** Pure game rules: easy to unit test. */
public final class Rules {
  public static final List<String> BUCKETS = List.of("0-5", "6-10", "11+");
  static final Pattern WORDS = Pattern.compile("(?i)\\b(fuck\\w*|bitch\\w*|asshole|bastard|cunt|slut|whore|nigg(?:er|a)s?|kys|kill yourself|go die|madarchod|behenchod|bhenchod|chutiya|gandu|randi|harami|bhosdike)\\b");
  static final List<String> COMPACT = List.of("fuck", "nigger", "nigga", "madarchod", "behenchod", "bhenchod", "chutiya"); // catches "f u c k", "f.u.c.k"
  static final Pattern SUSPECT = Pattern.compile("(?i)\\b(idiot|stupid|moron|retard\\w*|loser|trash|garbage|dumb|shut up|hate you|get lost|die)\\b");

  public static String bucket(int runs) { return runs <= 5 ? "0-5" : runs <= 10 ? "6-10" : "11+"; }
  /** 10 for the right bucket, 3 for the neighbouring one, else 0. */
  public static int points(String predicted, int actualRuns) {
    int a = BUCKETS.indexOf(predicted), b = BUCKETS.indexOf(bucket(actualRuns));
    return a == b ? 10 : Math.abs(a - b) == 1 ? 3 : 0;
  }
  public static String overs(int legal) { return legal / 6 + "." + legal % 6; }
  public static double runRate(int runs, int legal) { return legal == 0 ? 0 : Math.round(runs * 600.0 / legal) / 100.0; }
  static String norm(String t) {
    StringBuilder b = new StringBuilder();
    for (char c : t.toLowerCase().toCharArray()) b.append(switch (c) { case '0' -> 'o'; case '1', '!' -> 'i'; case '3' -> 'e'; case '4', '@' -> 'a'; case '5', '$' -> 's'; case '7' -> 't'; default -> c; });
    return b.toString();
  }
  /** Clear abuse, including leetspeak and spaced-out letters. */
  public static boolean blocked(String t) {
    String n = norm(t); if (WORDS.matcher(n).find()) return true;
    String compact = n.replaceAll("[^a-z]", ""); for (String w : COMPACT) if (compact.contains(w)) return true;
    return false;
  }
  /** Broader insults; only applied when the AI moderator is unavailable, so we never fail open on obvious hostility. */
  public static boolean suspect(String t) { return SUSPECT.matcher(norm(t)).find(); }
}
