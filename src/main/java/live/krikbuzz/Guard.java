package live.krikbuzz;

import java.util.*;
import java.util.regex.*;

/** Independent, code-level checks on AI output. The LLM is never trusted: its text must pass these before anyone sees it. */
public final class Guard {
  static final Pattern NUM = Pattern.compile("\\d+(?:\\.\\d+)?");
  static final Pattern INITIAL_NAME = Pattern.compile("\\b[A-Z]\\. [A-Z][a-z]+\\b");
  static final Pattern FULL_NAME = Pattern.compile("\\b[A-Z][a-z]{2,} [A-Z][a-z]{2,}\\b");
  static final Set<String> NON_NAMES = Set.of("Top Scorer", "Best Bowler", "Innings Summary", "Run Rate", "India Australia");
  static List<String> all(Pattern p, String s) { List<String> o = new ArrayList<>(); var m = p.matcher(s); while (m.find()) o.add(m.group()); return o; }

  /** An answer is grounded only if every number and every player name it mentions appears in the facts it was given. */
  public static boolean grounded(String answer, String facts) {
    Set<String> nums = new HashSet<>(all(NUM, facts));
    for (String n : all(NUM, answer)) if (!nums.contains(n)) return false;
    Set<String> names = new HashSet<>(all(INITIAL_NAME, answer));
    for (String n : all(FULL_NAME, answer)) if (!NON_NAMES.contains(n)) names.add(n);
    for (String n : names) if (!facts.contains(n)) return false;
    return true;
  }

  static Set<String> names(String text) {
    Set<String> out = new HashSet<>(all(INITIAL_NAME, text));
    for (String n : all(FULL_NAME, text)) if (!NON_NAMES.contains(n)) out.add(n);
    return out;
  }

  /** G2: a rewrite is accepted only if it has the same number of lines and each line keeps exactly the numbers and names of its source line. */
  public static boolean sameFacts(List<String> base, List<String> out) {
    if (base.size() != out.size()) return false;
    for (int i = 0; i < base.size(); i++) {
      var a = all(NUM, base.get(i)); var b = all(NUM, out.get(i)); Collections.sort(a); Collections.sort(b);
      if (!a.equals(b) || !names(base.get(i)).equals(names(out.get(i)))) return false;
    }
    return true;
  }
}
