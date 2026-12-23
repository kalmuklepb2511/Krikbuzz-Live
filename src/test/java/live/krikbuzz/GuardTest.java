package live.krikbuzz;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class GuardTest {
  static final String FACTS = "INNINGS TOTALS: [{innings=3, runs=42, wickets=2, legal_balls=26, overs=4.2}] BATTING: [{batter=R. Verma, runs=30}]";

  @Test void groundedAnswersPass() {
    assertTrue(Guard.grounded("R. Verma top-scored with 30 runs.", FACTS));
    assertTrue(Guard.grounded("Innings 3 is 42/2 after 4.2 overs.", FACTS));
  }
  @Test void inventedNumbersOrNamesAreRejected() {
    assertFalse(Guard.grounded("R. Verma scored 57 runs.", FACTS));
    assertFalse(Guard.grounded("K. Menon scored 30 runs.", FACTS));
    assertFalse(Guard.grounded("John Smith scored 30 runs.", FACTS));
  }
  @Test void summaryRewriteMustKeepEveryNumberAndName() {
    var base = List.of("Innings 3 ended on 42/2 after 4.2 overs.", "Top scorer: R. Verma with 30 runs.");
    assertTrue(Guard.sameFacts(base, List.of("Innings 3 finished 42/2 in 4.2 overs.", "R. Verma top-scored with 30 runs.")));
    assertFalse(Guard.sameFacts(base, List.of("Innings 3 finished 43/2 in 4.2 overs.", "R. Verma top-scored with 30 runs.")));
    assertFalse(Guard.sameFacts(base, List.of("Innings 3 finished 42/2 in 4.2 overs.", "K. Menon top-scored with 30 runs.")));
    assertFalse(Guard.sameFacts(base, List.of("only one line")));
  }
}
