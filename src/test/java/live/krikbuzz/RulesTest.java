package live.krikbuzz;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RulesTest {
  @Test void buckets() { assertEquals("0-5", Rules.bucket(5)); assertEquals("6-10", Rules.bucket(6)); assertEquals("6-10", Rules.bucket(10)); assertEquals("11+", Rules.bucket(11)); }
  @Test void scoring() { assertEquals(10, Rules.points("6-10", 8)); assertEquals(3, Rules.points("0-5", 8)); assertEquals(3, Rules.points("11+", 8)); assertEquals(0, Rules.points("11+", 2)); }
  @Test void oversAndRate() { assertEquals("2.3", Rules.overs(15)); assertEquals(8.0, Rules.runRate(16, 12)); assertEquals(0, Rules.runRate(0, 0)); }
  @Test void widesAndNoBallsDoNotAdvanceLegalBallSlot() {
    assertEquals(1, Sim.legalBallSlot(0)); // first delivery, including an extra
    assertEquals(2, Sim.legalBallSlot(1));
    assertEquals(6, Sim.legalBallSlot(5));
    assertEquals(1, Sim.legalBallSlot(6)); // next over
  }
  @Test void moderation() { assertTrue(Rules.blocked("you are a bitch")); assertFalse(Rules.blocked("what a shot, brilliant six")); }
  @Test void fallbackCommentaryUsesOnlyBallData() {
    String t = Sim.fallback(java.util.Map.of("kind", "wicket", "batter", "A. Test", "bowler", "B. Test", "batterRuns", 0));
    assertEquals("B. Test strikes! A. Test is out.", t);
    assertEquals("A. Test launches B. Test for SIX!", Sim.fallback(java.util.Map.of("kind", "run", "batter", "A. Test", "bowler", "B. Test", "batterRuns", 6)));
  }
  @Test void moderationSeesThroughObfuscation() {
    assertTrue(Rules.blocked("f u c k")); assertTrue(Rules.blocked("what a b1tch")); assertTrue(Rules.blocked("MADARCHOD"));
    assertFalse(Rules.blocked("Scunthorpe fans love a bit chilly class")); assertFalse(Rules.blocked("brilliant bowling"));
    assertTrue(Rules.suspect("you stupid idiot")); assertFalse(Rules.suspect("brilliant bowling"));
  }
}
