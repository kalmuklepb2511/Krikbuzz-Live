package live.krikbuzz;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.concurrent.*;

/** Always-live demo match: a ball every 2.5s, 5-over innings, loops forever (innings number keeps increasing). */
@Component
public class Sim {
  public static final String M = "demo";
  static final int OVERS = 5;
  static final String[] A = {"R. Verma", "S. Iyer", "K. Menon", "A. Patel", "D. Rao", "M. Nair", "T. Singh", "V. Joshi", "P. Desai", "N. Kulkarni", "H. Bhatt"};
  static final String[] B = {"J. Carter", "L. Smith", "O. Brown", "E. Clarke", "B. Hughes", "C. Walker", "G. Young", "I. Scott", "F. Adams", "W. Taylor", "Z. Reid"};
  /** State of the UPCOMING delivery: innings, over (0-based), deliveries already started in the over, innings totals. */
  record St(int inn, int over, int inOver, int runs, int wkts, int legal, boolean flip) {}
  static int legalBallSlot(int totalLegalBalls) { return (totalLegalBalls % 6) + 1; }

  final Store store; final Bus bus; final Gemini ai; final ObjectMapper om;
  final Random rnd = new Random();
  final Semaphore aiSlots = new Semaphore(2);
  final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
  @Value("${sim.enabled:true}") boolean enabled;
  volatile St st;
  Sim(Store s, Bus b, Gemini g, ObjectMapper om) { store = s; bus = b; ai = g; this.om = om; }

  @PostConstruct void init() { st = fromDb(); }
  St fromDb() {
    var b = store.lastBall(M);
    if (b == null) return new St(1, 0, 0, 0, 0, 0, false);
    int inn = (int) b.get("innings"), over = (int) b.get("over"), tl = (int) b.get("totalLegalBalls");
    if ((boolean) b.get("inningsEnd")) return new St(inn + 1, 0, 0, 0, 0, 0, false);
    boolean done = (boolean) b.get("legal") && tl % 6 == 0;
    return new St(inn, done ? over + 1 : over, done ? 0 : (int) b.get("ball"), (int) b.get("totalRuns"), (int) b.get("totalWickets"), tl, false);
  }
  /** With several instances the DB is the source of truth; with one, memory is. */
  St cur() { return bus.enabled() ? fromDb() : st; }

  /** Predictions are open for an over only until its first delivery is bowled (the DB insert re-checks atomically). */
  public boolean canPredict(int inn, int over) {
    int[] open = nextOpen();
    return inn == open[0] && over == open[1] && over >= 0 && over < OVERS;
  }
  public int[] nextOpen() { St s = cur(); if (s.inOver == 0) return new int[]{s.inn, s.over}; return s.over + 1 >= OVERS ? new int[]{s.inn + 1, 0} : new int[]{s.inn, s.over + 1}; }

  @Scheduled(initialDelay = 2000, fixedDelay = 2500)
  void tick() {
    if (!enabled || !bus.leader()) return;
    try {
      var lb = store.lastBall(M); // fencing: never bowl twice within 2s even if leadership flaps between instances
      if (lb != null && System.currentTimeMillis() - (long) lb.get("ts") < 2000) return;
      bowl();
    } catch (Exception e) { e.printStackTrace(); }
  }

  public synchronized Map<String, Object> bowl() {
    if (bus.enabled()) st = fromDb();
    St s = st; double r = rnd.nextDouble();
    String kind = "run"; int bat = 0, runs; boolean legal = true, wk = false;
    if (r < .03) { kind = "wide"; legal = false; runs = 1; }
    else if (r < .05) { kind = "noball"; legal = false; bat = new int[]{0, 1, 4}[rnd.nextInt(3)]; runs = 1 + bat; }
    else if (r < .10) { kind = "wicket"; wk = true; runs = 0; }
    else { double q = rnd.nextDouble(); bat = q < .38 ? 0 : q < .68 ? 1 : q < .76 ? 2 : q < .78 ? 3 : q < .90 ? 4 : 6; runs = bat; }
    boolean top = s.inn % 2 == 1; String[] bt = top ? A : B, bw = top ? B : A;
    int tr = s.runs + runs, tw = s.wkts + (wk ? 1 : 0), tl = s.legal + (legal ? 1 : 0), inOver = s.inOver + 1;
    // Display the legal-ball position, not the raw delivery count: wides/no-balls do not advance 0.1, 0.2...
    int displayedBall = legalBallSlot(s.legal);
    boolean overDone = legal && tl % 6 == 0, end = tw >= 10 || (legal && tl >= OVERS * 6);
    store.insertBall(M, s.inn, s.over, displayedBall, legal, kind, runs, bat, wk, bt[Math.min(10, s.wkts + (s.flip ? 1 : 0))], bw[6 + s.over % 5], tr, tw, tl, end);
    st = end ? new St(s.inn + 1, 0, 0, 0, 0, 0, false)
             : new St(s.inn, overDone ? s.over + 1 : s.over, overDone ? 0 : inOver, tr, tw, tl, s.flip ^ (bat % 2 == 1) ^ overDone);
    var ball = store.lastBall(M);
    bus.publish(ball);
    if (overDone || end) { store.scoreOver(M, s.inn, s.over); bus.publish(Map.of("type", "leaderboard", "matchId", M)); }
    if (end) { int inn = s.inn; pool.execute(() -> summarize(inn)); }
    pool.execute(() -> commentate(ball));
    return ball;
  }

  /** Never on the live path: runs after the ball is stored and broadcast. Grounded in this ball's data only. */
  void commentate(Map<String, Object> b) {
    String text = null;
    if (aiSlots.tryAcquire()) {
      try {
        var facts = new LinkedHashMap<String, Object>();
        for (var k : List.of("over", "ball", "kind", "runs", "batterRuns", "wicket", "batter", "bowler", "totalRuns", "totalWickets", "overs")) facts.put(k, b.get(k));
        text = ai.ask("You are a cricket commentator. Write ONE vivid line (max 20 words) about this single delivery. "
            + "Use ONLY the facts in this JSON. Do not invent names, numbers, scores or history. Output only the line.\n" + om.writeValueAsString(facts), 0.7)
            .map(t -> t.replace("\n", " ")).orElse(null);
      } catch (Exception ignored) {} finally { aiSlots.release(); }
    }
    if (text == null) text = fallback(b);
    long seq = (long) b.get("seq");
    store.setCommentary(M, seq, text);
    bus.publish(Map.of("type", "commentary", "matchId", M, "seq", seq, "text", text));
  }

  /** G2: 3 highlights computed from SQL; the LLM may only reword them, and is rejected if any digit changes. */
  void summarize(int inn) {
    try {
      var lines = store.highlights(M, inn); String base = String.join("\n", lines), out = base;
      var pol = ai.ask("Rewrite each of these 3 cricket highlights as one short punchy line. Keep every name and number EXACTLY as given and add no new facts. Output exactly 3 lines, no numbering.\n" + base, 0.3).map(String::trim);
      if (pol.isPresent()) { var cand = List.of(pol.get().split("\\n+")); if (Guard.sameFacts(lines, cand)) out = String.join("\n", cand); }
      store.saveSummary(M, inn, out);
      bus.publish(Map.of("type", "summary", "matchId", M, "innings", inn, "highlights", List.of(out.split("\n"))));
    } catch (Exception e) { e.printStackTrace(); }
  }

  static String fallback(Map<String, Object> b) {
    String bat = (String) b.get("batter"), bowl = (String) b.get("bowler"); int br = (int) b.get("batterRuns");
    return switch ((String) b.get("kind")) {
      case "wicket" -> bowl + " strikes! " + bat + " is out.";
      case "wide" -> "Wide from " + bowl + ", an extra run.";
      case "noball" -> "No-ball from " + bowl + (br > 0 ? ", " + bat + " takes " + br + "." : ".");
      default -> br == 6 ? bat + " launches " + bowl + " for SIX!" : br == 4 ? bat + " finds the fence off " + bowl + ", FOUR!"
          : br == 0 ? "Dot ball from " + bowl + "." : bat + " takes " + br + " run" + (br > 1 ? "s" : "") + ".";
    };
  }
}
