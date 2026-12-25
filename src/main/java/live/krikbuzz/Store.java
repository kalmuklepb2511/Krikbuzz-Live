package live.krikbuzz;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import jakarta.annotation.PostConstruct;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionTemplate;

@Repository
public class Store {
  final JdbcTemplate j;
  final TransactionTemplate tx;

  Store(JdbcTemplate j, TransactionTemplate tx) {
    this.j = j;
    this.tx = tx;
  }

  @PostConstruct
  void ensureMatch() {
    try {
      j.update("insert into matches(id) select 'demo' where not exists (select 1 from matches where id='demo')");
    } catch (DuplicateKeyException ignored) {
    }
  }

  /**
   * Row lock per match: serialises "bowl a ball" and "place a prediction" across
   * threads AND app instances (closes the lock race).
   */
  void lock(String m) {
    j.queryForList("select id from matches where id=? for update", m);
  }

  static Map<String, Object> ball(ResultSet r, int i) throws SQLException {
    int tr = r.getInt("total_runs"), tl = r.getInt("total_legal");
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("type", "ball");
    m.put("matchId", r.getString("match_id"));
    m.put("seq", r.getLong("seq"));
    m.put("innings", r.getInt("innings"));
    m.put("over", r.getInt("over_no"));
    m.put("ball", r.getInt("ball_no"));
    m.put("legal", r.getBoolean("legal"));
    m.put("kind", r.getString("kind"));
    m.put("runs", r.getInt("runs"));
    m.put("batterRuns", r.getInt("batter_runs"));
    m.put("wicket", r.getBoolean("wicket"));
    m.put("batter", r.getString("batter"));
    m.put("bowler", r.getString("bowler"));
    m.put("totalRuns", tr);
    m.put("totalWickets", r.getInt("total_wkts"));
    m.put("totalLegalBalls", tl);
    m.put("overs", Rules.overs(tl));
    m.put("runRate", Rules.runRate(tr, tl));
    m.put("inningsEnd", r.getBoolean("innings_end"));
    m.put("commentary", r.getString("commentary"));
    m.put("ts", r.getLong("ts"));
    return m;
  }

  // ---- balls
  List<Map<String, Object>> ballsSince(String m, long since) {
    return j.query("select * from balls where match_id=? and seq>? order by seq", Store::ball, m, since);
  }

  Map<String, Object> lastBall(String m) {
    var l = j.query("select * from balls where match_id=? order by seq desc limit 1", Store::ball, m);
    return l.isEmpty() ? null : l.get(0);
  }

  long nextSeq(String m) {
    Long x = j.queryForObject("select max(seq) from balls where match_id=?", Long.class, m);
    return x == null ? 1 : x + 1;
  }

  /**
   * Assigns the next seq under the match lock, inserts the ball and returns the
   * seq.
   */
  long insertBall(String m, int inn, int over, int ball, boolean legal, String kind, int runs, int bat, boolean wk,
      String batter, String bowler, int tr, int tw, int tl, boolean end) {
    return tx.execute(st -> {
      lock(m);
      long seq = nextSeq(m);
      j.update(
          "insert into balls(match_id,seq,innings,over_no,ball_no,legal,kind,runs,batter_runs,wicket,batter,bowler,total_runs,total_wkts,total_legal,innings_end,ts) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
          m, seq, inn, over, ball, legal, kind, runs, bat, wk, batter, bowler, tr, tw, tl, end,
          System.currentTimeMillis());
      return seq;
    });
  }

  void setCommentary(String m, long seq, String t) {
    j.update("update balls set commentary=? where match_id=? and seq=?", t, m, seq);
  }

  static List<Map<String, Object>> low(List<Map<String, Object>> rows) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (var r : rows) {
      Map<String, Object> m = new LinkedHashMap<>();
      r.forEach((k, v) -> m.put(k.toLowerCase(), v));
      out.add(m);
    }
    return out;
  }

  // ---- users
  Map<String, Object> userByEmail(String e) {
    var l = j.queryForList("select * from users where lower(email)=?", e.toLowerCase());
    return l.isEmpty() ? null : l.get(0);
  }

  void addUser(String e, String n, String hash, String role) {
    j.update("insert into users(email,name,pass,role) values(?,?,?,?)", e, n, hash, role);
  }

  String newToken(long uid) {
    byte[] b = new byte[24];
    new SecureRandom().nextBytes(b);
    String t = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    j.update("insert into tokens(token,user_id) values(?,?)", t, uid);
    return t;
  }

  Map<String, Object> userByToken(String t) {
    var l = j.queryForList("select u.* from users u join tokens k on k.user_id=u.id where k.token=?", t);
    return l.isEmpty() ? null : l.get(0);
  }

  // ---- predictions
  /**
   * Same match lock as insertBall: only the exact next unopened over can be
   * predicted.
   */
  boolean addPredictionIfOpen(String m, long uid, int inn, int over, String bucket) {
    return tx.execute(st -> {
      // This is the same match-row lock used by insertBall(), so a delivery and a
      // prediction cannot cross the over-start boundary on concurrent requests.
      lock(m);
      var latest = lastBall(m);
      int expectedInn = 1, expectedOver = 0;
      if (latest != null) {
        expectedInn = ((Number) latest.get("innings")).intValue();
        expectedOver = ((Number) latest.get("over")).intValue() + 1;
        if (Boolean.TRUE.equals(latest.get("inningsEnd"))) {
          expectedInn++;
          expectedOver = 0;
        }
      }
      if (inn != expectedInn || over != expectedOver)
        return false;
      return j.update("insert into predictions(match_id,user_id,innings,over_no,bucket) values(?,?,?,?,?)",
          m, uid, inn, over, bucket) == 1;
    });
  }

  Map<String, Object> predictionForUser(String m, long uid, int inn, int over) {
    var rows = j.queryForList(
        "select innings, over_no, bucket, points from predictions where match_id=? and user_id=? and innings=? and over_no=?",
        m, uid, inn, over);
    return rows.isEmpty() ? null : low(rows).get(0);
  }

  int overRuns(String m, int inn, int over) {
    return j.queryForObject("select coalesce(sum(runs),0) from balls where match_id=? and innings=? and over_no=?",
        Integer.class, m, inn, over);
  }

  int scoreOver(String m, int inn, int over) {
    int actual = overRuns(m, inn, over);
    var ps = j.queryForList(
        "select id,bucket from predictions where match_id=? and innings=? and over_no=? and points is null", m, inn,
        over);
    for (var p : ps)
      j.update("update predictions set points=? where id=? and points is null",
          Rules.points((String) p.get("bucket"), actual), ((Number) p.get("id")).longValue());
    return ps.size();
  }

  List<Map<String, Object>> leaderboard(String m) {
    return low(j.queryForList(
        "select u.id as user_id, u.name, coalesce(sum(p.points),0) as points, count(p.id) as predictions from predictions p join users u on u.id=p.user_id where p.match_id=? group by u.id, u.name order by points desc, predictions desc, u.name limit 50",
        m));
  }

  // ---- innings summaries (G2): highlights are computed in SQL, so every name
  // and number is real
  List<String> highlights(String m, int inn) {
    var t = j.queryForList(
        "select max(total_runs) r, max(total_wkts) w, max(total_legal) l, sum(case when batter_runs=4 then 1 else 0 end) f, sum(case when batter_runs=6 then 1 else 0 end) s from balls where match_id=? and innings=?",
        m, inn).get(0);
    /*
     * var bt = j.queryForList(
     * "select batter, sum(batter_runs) rr from balls where match_id=? and innings=? group by batter order by rr desc limit 1"
     * ,
     * m, inn).get(0);
     */
    var bt = j.queryForList(
        "select batter, sum(batter_runs) rr " +
            "from balls " +
            "where match_id=? and innings=? " +
            "group by batter " +
            "order by rr desc, batter asc limit 1",
        m, inn).get(0);
    var bw = j.queryForList(
        "select bowler, sum(case when wicket then 1 else 0 end) wk, sum(runs) rc from balls where match_id=? and innings=? group by bowler order by wk desc, rc asc limit 1",
        m, inn).get(0);
    int r = ((Number) t.get("r")).intValue(), l = ((Number) t.get("l")).intValue();
    return List.of(
        "Innings " + inn + " ended on " + r + "/" + t.get("w") + " after " + Rules.overs(l) + " overs (run rate "
            + Rules.runRate(r, l) + "), with " + t.get("f") + " fours and " + t.get("s") + " sixes.",
        "Top scorer: " + bt.get("batter") + " with " + bt.get("rr") + " runs.",
        "Best bowler: " + bw.get("bowler") + " took " + bw.get("wk") + " wicket(s) for " + bw.get("rc") + " runs.");
  }

  /*
   * void saveSummary(String m, int inn, String text) {
   * try {
   * j.update("insert into summaries(match_id,innings,text) values(?,?,?)", m,
   * inn, text);
   * } catch (org.springframework.dao.DuplicateKeyException ignored) {
   * }
   * }
   */
  void saveSummary(String m, int inn, String text) {

    int updated = j.update(
        "update summaries set text=? where match_id=? and innings=?",
        text, m, inn);

    if (updated == 0) {
      try {
        j.update(
            "insert into summaries(match_id, innings, text) values(?,?,?)",
            m, inn, text);
      } catch (DuplicateKeyException e) {
        // Another instance inserted the summary concurrently.
        j.update(
            "update summaries set text=? where match_id=? and innings=?",
            text, m, inn);
      }
    }
  }

  List<Map<String, Object>> summaries(String m) {
    return low(j.queryForList("select innings, text from summaries where match_id=? order by innings desc limit 5", m));
  }

  // ---- chat
  void addChat(String m, long uid, String name, String msg, long ts) {
    j.update("insert into chat(match_id,user_id,name,msg,ts) values(?,?,?,?,?)", m, uid, name, msg, ts);
  }

  List<Map<String, Object>> chat(String m) {
    return low(j.queryForList(
        "select * from (select name, msg as text, ts from chat where match_id=? order by id desc limit 50) x order by ts",
        m));
  }

  // ---- facts for "Ask the match" (scope: last two innings; every number comes
  // from SQL)
  String facts(String m) {
    var lb = lastBall(m);
    if (lb == null)
      return "No balls bowled yet.";
    int from = Math.max(1, (int) lb.get("innings") - 1);
    var tot = j.queryForList(
        "select innings, max(total_runs) runs, max(total_wkts) wickets, max(total_legal) legal_balls from balls where match_id=? and innings>=? group by innings order by innings",
        m, from);
    var bat = j.queryForList(
        "select innings, batter, sum(batter_runs) runs, sum(case when legal then 1 else 0 end) balls_faced, sum(case when batter_runs=4 then 1 else 0 end) fours, sum(case when batter_runs=6 then 1 else 0 end) sixes from balls where match_id=? and innings>=? group by innings, batter order by innings, runs desc",
        m, from);
    var bowl = j.queryForList(
        "select innings, bowler, sum(runs) runs_conceded, sum(case when wicket then 1 else 0 end) wickets, sum(case when legal then 1 else 0 end) legal_balls from balls where match_id=? and innings>=? group by innings, bowler order by innings, wickets desc",
        m, from);
    tot = low(tot);
    bat = low(bat);
    bowl = low(bowl);
    for (var t : tot) {
      int l = ((Number) t.get("legal_balls")).intValue(), r = ((Number) t.get("runs")).intValue();
      t.put("overs", Rules.overs(l));
      t.put("run_rate", Rules.runRate(r, l));
    }

    return "Scope: innings " + from + " to " + lb.get("innings")
        + " of the demo match (older innings are not available).\nINNINGS TOTALS: " + tot + "\nBATTING: " + bat
        + "\nBOWLING: " + bowl;
  }

  // ---- direct answers (no LLM involved)
  Map<String, Object> topScorer(String m, int inn) {
    var l = j.queryForList(
        "select batter, sum(batter_runs) r from balls where match_id=? and innings=? group by batter order by r desc, batter limit 1",
        m, inn);
    return l.isEmpty() ? null : l.get(0);
  }

  Map<String, Object> bestBowler(String m, int inn) {
    var l = j.queryForList(
        "select bowler, sum(case when wicket then 1 else 0 end) wk, sum(runs) rc from balls where match_id=? and innings=? group by bowler order by wk desc, rc asc, bowler limit 1",
        m, inn);
    return l.isEmpty() ? null : l.get(0);
  }

  int boundaries(String m, int inn, int runs) {
    return j.queryForObject(
        "select count(*) from balls where match_id=? and innings=? and batter_runs=? and kind<>'wide'", Integer.class,
        m, inn, runs);
  }
}
